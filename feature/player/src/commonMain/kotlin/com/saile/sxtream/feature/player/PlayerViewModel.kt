package com.saile.sxtream.feature.player

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.epg.epgNowNext
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerState
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.core.xtream.withVariant
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Item bloqueado pelo controle parental: o player pede o PIN antes de tocar. */
data class LockedPlayback(val title: String, val pinInput: String = "", val error: String? = null)

data class PlayerUiState(
    val locked: LockedPlayback? = null,
    val request: PlayRequest? = null,
    val liveChannel: LiveChannel? = null,
    val channelList: List<LiveChannel> = emptyList(),
    val currentChannelIndex: Int = -1,
    val movie: Movie? = null,
    val series: Series? = null,
    val episode: Episode? = null,
    val nextEpisode: Episode? = null,
    val epgNowNext: EpgNowNext = EpgNowNext(),
    val overlayVisible: Boolean = true,
    val trackDialogOpen: Boolean = false,
    val qualityDialogOpen: Boolean = false,
    val numericBuffer: String = "",
    val liveFormat: LiveFormat = LiveFormat.TS,
) {
    val isLive: Boolean get() = request?.live == true
    val dialogOpen: Boolean get() = trackDialogOpen || qualityDialogOpen

    /** As transmissões do canal atual, quando há mais de uma para escolher. */
    val qualities: List<LiveChannel> get() = liveChannel?.variants.orEmpty().takeIf { it.size > 1 }.orEmpty()
}

class PlayerViewModel(
    private val session: SXtreamSession,
    val controller: PlayerController,
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val playerState: StateFlow<PlayerState> = controller.state

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    private var lockedPlayback: (suspend () -> Unit)? = null

    /** Único ponto por onde tudo toca (Início, Busca, grades, retomada): o bloqueio por PIN é conferido aqui. */
    private fun heldByPin(item: MediaItem, play: suspend () -> Unit): Boolean {
        if (!session.parentalPolicy.isItemLocked(item, session.parental.value)) return false
        controller.stop()
        lockedPlayback = play
        _ui.value = PlayerUiState(locked = LockedPlayback(item.title))
        return true
    }

    fun onPinChange(value: String) = _ui.update {
        it.copy(locked = it.locked?.copy(pinInput = value.filter(Char::isDigit).take(8), error = null))
    }

    suspend fun submitPin() {
        val pin = _ui.value.locked?.pinInput ?: return
        when (val res = session.verifyPin(pin)) {
            is AppResult.Ok -> lockedPlayback?.let { play ->
                lockedPlayback = null
                play()
            }
            is AppResult.Err -> _ui.update { it.copy(locked = it.locked?.copy(pinInput = "", error = res.error.message)) }
        }
    }

    suspend fun playLive(channel: LiveChannel, channelList: List<LiveChannel>) {
        if (heldByPin(channel) { playLive(channel, channelList) }) return
        val req = session.buildLivePlayRequest(channel) ?: return
        val idx = channelList.indexOfFirst { it.withVariant(channel.id) != null }
        _ui.value = PlayerUiState(
            request = req,
            liveChannel = channel,
            channelList = channelList,
            currentChannelIndex = idx,
            overlayVisible = true,
            liveFormat = session.prefs.value.liveFormat,
        )
        controller.load(req)
        controller.play()
        loadLiveExtras(channel, channelList)
    }

    /** Programação e lista para o zapping chegam depois, cada uma no seu tempo: o vídeo não espera por elas. */
    private suspend fun loadLiveExtras(channel: LiveChannel, channelList: List<LiveChannel>) = coroutineScope {
        if (channelList.size <= 1) launch { loadSiblings(channel) }
        val (entries, nowNext) = session.channelEpg(channel)
        _ui.update {
            if (it.liveChannel?.id == channel.id) it.copy(request = it.request?.copy(epg = entries), epgNowNext = nowNext) else it
        }
    }

    private suspend fun loadSiblings(channel: LiveChannel) {
        val categoryId = channel.categoryIds.firstOrNull() ?: return
        val siblings = session.categoryItems(MediaKind.LIVE, categoryId).filterIsInstance<LiveChannel>()
        val index = siblings.indexOfFirst { it.withVariant(channel.id) != null }
        if (index < 0) return
        // Aberto por um favorito ou pela busca, o canal chega sem as outras qualidades.
        val complete = siblings[index].withVariant(channel.id)
        _ui.update {
            if (it.liveChannel?.id == channel.id) {
                it.copy(liveChannel = complete, channelList = siblings, currentChannelIndex = index)
            } else {
                it
            }
        }
    }

    /** Troca a transmissão do canal atual; o canal seguinte volta a seguir o limite de qualidade. */
    suspend fun playQuality(channelId: String) {
        val current = _ui.value
        val chosen = current.liveChannel?.withVariant(channelId) ?: return
        if (chosen.id == current.liveChannel.id) closeQualityDialog() else playLive(chosen, current.channelList)
    }

    fun openQualityDialog() = _ui.update { it.copy(qualityDialogOpen = true, overlayVisible = true) }
    fun closeQualityDialog() = _ui.update { it.copy(qualityDialogOpen = false) }

    fun playMovie(movie: Movie, resumeMs: Long = 0L) {
        if (heldByPin(movie) { playMovie(movie, resumeMs) }) return
        val req = session.buildMoviePlayRequest(movie, resumeMs) ?: return
        _ui.value = PlayerUiState(
            request = req,
            movie = movie,
            overlayVisible = true,
        )
        controller.load(req)
        controller.play()
    }

    /** Toca na hora; o episódio seguinte é descoberto depois, pela ficha da série. */
    suspend fun playEpisode(series: Series, episode: Episode, resumeMs: Long = 0L) {
        if (heldByPin(series) { playEpisode(series, episode, resumeMs) }) return
        val req = session.buildEpisodePlayRequest(series, episode, resumeMs) ?: return
        _ui.value = PlayerUiState(
            request = req,
            series = series,
            episode = episode,
            overlayVisible = true,
        )
        controller.load(req)
        controller.play()
        val details = (session.seriesInfo(series.id) as? AppResult.Ok)?.value ?: return
        val next = details.episodeAfter(episode.id)
        _ui.update { if (it.episode?.id == episode.id) it.copy(nextEpisode = next) else it }
    }

    suspend fun playNextEpisode() {
        val current = _ui.value
        val series = current.series ?: return
        val next = current.nextEpisode ?: return
        saveProgressSnapshot()
        playEpisode(series, next)
    }

    /**
     * Zapping CH+ / CH- pulando automaticamente canais bloqueados pelo controle parental.
     */
    suspend fun zap(direction: Int) {
        val list = _ui.value.channelList
        if (list.isEmpty()) return
        val cfg = session.parental.value
        val size = list.size
        var idx = _ui.value.currentChannelIndex
        repeat(size) {
            idx = ((idx + direction) % size + size) % size
            val candidate = list[idx]
            if (!session.parentalPolicy.isItemLocked(candidate, cfg)) {
                playLive(candidate, list)
                return
            }
        }
    }

    fun appendNumericDigit(digit: Char) {
        if (!digit.isDigit()) return
        _ui.update { it.copy(numericBuffer = (it.numericBuffer + digit).take(4), overlayVisible = true) }
    }

    suspend fun commitNumericChannel(): Boolean {
        val num = _ui.value.numericBuffer.toIntOrNull()
        _ui.update { it.copy(numericBuffer = "") }
        if (num == null) return false
        val list = _ui.value.channelList
        // O número pode ser o de uma transmissão que ficou dentro do cartão do canal.
        val target = list.firstOrNull { it.num == num }
            ?: list.firstNotNullOfOrNull { card -> card.variants.firstOrNull { it.num == num }?.let { card.withVariant(it.id) } }
            ?: return false
        if (session.parentalPolicy.isItemLocked(target, session.parental.value)) return false
        playLive(target, _ui.value.channelList)
        return true
    }

    fun togglePlayPause() {
        when (controller.state.value.status) {
            PlayerStatus.READY, PlayerStatus.BUFFERING -> controller.pause()
            PlayerStatus.PAUSED, PlayerStatus.ENDED -> controller.play()
            else -> Unit
        }
        showOverlay()
    }

    fun seekRelative(deltaMs: Long) {
        val st = controller.state.value
        val target = (st.positionMs + deltaMs)
            .coerceAtLeast(0L)
            .let { if (st.durationMs > 0L) it.coerceAtMost(st.durationMs) else it }
        controller.seekTo(target)
        showOverlay()
    }

    fun selectAudioTrack(id: String) {
        controller.selectAudio(id)
    }

    fun selectSubtitleTrack(id: String?) {
        controller.selectSubtitle(id)
    }

    fun cycleAspectMode() {
        val modes = AspectMode.entries
        val current = controller.state.value.aspectMode
        val next = modes[(modes.indexOf(current) + 1) % modes.size]
        controller.setAspect(next)
    }

    /** Alterna rapidamente entre TS e HLS (m3u8) no canal ao vivo atual, persistindo a preferência. */
    suspend fun toggleLiveFormat() {
        val current = _ui.value
        val channel = current.liveChannel ?: return
        val nextFmt = if (session.prefs.value.liveFormat == LiveFormat.TS) LiveFormat.M3U8 else LiveFormat.TS
        session.updatePrefs { it.copy(liveFormat = nextFmt) }
        playLive(channel, current.channelList)
    }

    fun showOverlay() = _ui.update { it.copy(overlayVisible = true) }
    fun hideOverlay() = _ui.update { it.copy(overlayVisible = false) }
    fun openTrackDialog() = _ui.update { it.copy(trackDialogOpen = true, overlayVisible = true) }
    fun closeTrackDialog() = _ui.update { it.copy(trackDialogOpen = false) }

    fun refreshEpgNowNext() {
        val entries = _ui.value.request?.epg.orEmpty()
        if (entries.isNotEmpty()) {
            _ui.update { it.copy(epgNowNext = epgNowNext(entries, session.clock.nowEpochMillis())) }
        }
    }

    /** Fora da thread da interface: a gravação espera se o catálogo estiver sendo atualizado. */
    suspend fun saveProgressSnapshot() = withContext(Dispatchers.IO) { saveProgress() }

    private fun saveProgress() {
        val current = _ui.value
        if (current.isLive) return
        val item: MediaItem = current.movie ?: current.series ?: return
        val st = controller.state.value
        if (st.positionMs < 5_000L) return
        val completed = st.durationMs > 0L && st.positionMs >= (st.durationMs * 92L / 100L)
        session.recordPlayback(item, st.positionMs, st.durationMs, completed, current.episode?.toRef())
    }

    /** Sai do player. O estado volta ao vazio para atalhos de teclado não trocarem de canal com a tela fechada. */
    fun stop() {
        val current = _ui.value
        val st = controller.state.value
        val item: MediaItem? = if (current.isLive) null else (current.movie ?: current.series)
        val epRef = current.episode?.toRef()
        if (item != null && st.positionMs >= 5_000L) {
            val completed = st.durationMs > 0L && st.positionMs >= (st.durationMs * 92L / 100L)
            ioScope.launch {
                session.recordPlayback(item, st.positionMs, st.durationMs, completed, epRef)
            }
        }
        controller.stop()
        lockedPlayback = null
        _ui.value = PlayerUiState()
    }
}
