package com.saile.sxtream.feature.player

import com.saile.sxtream.core.epg.epgNowNext
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.EpisodeRef
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerState
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayerUiState(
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
    val numericBuffer: String = "",
) {
    val isLive: Boolean get() = request?.live == true
}

class PlayerViewModel(
    private val session: SXtreamSession,
    val controller: PlayerController,
) {
    val playerState: StateFlow<PlayerState> = controller.state

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    suspend fun playLive(channel: LiveChannel, channelList: List<LiveChannel>) {
        val req = session.buildLivePlayRequest(channel) ?: return
        val idx = channelList.indexOfFirst { it.id == channel.id }
        _ui.value = PlayerUiState(
            request = req,
            liveChannel = channel,
            channelList = channelList,
            currentChannelIndex = idx,
            overlayVisible = true,
        )
        controller.load(req)
        controller.play()
        loadLiveExtras(channel, channelList)
    }

    /** Programação e lista para o zapping chegam depois: o vídeo não espera por elas. */
    private suspend fun loadLiveExtras(channel: LiveChannel, channelList: List<LiveChannel>) {
        if (channelList.size <= 1) {
            val siblings = channel.categoryIds.firstOrNull()
                ?.let { session.categoryItems(MediaKind.LIVE, it) }
                .orEmpty()
                .filterIsInstance<LiveChannel>()
            val index = siblings.indexOfFirst { it.id == channel.id }
            if (index >= 0) {
                _ui.update { if (it.liveChannel?.id == channel.id) it.copy(channelList = siblings, currentChannelIndex = index) else it }
            }
        }
        val (entries, nowNext) = session.loadShortEpg(channel)
        _ui.update {
            if (it.liveChannel?.id == channel.id) it.copy(request = it.request?.copy(epg = entries), epgNowNext = nowNext) else it
        }
    }

    /** Descobre o episódio seguinte quando quem abriu o player não sabia (retomada direta do Início). */
    suspend fun resolveNextEpisode() {
        val current = _ui.value
        val series = current.series ?: return
        val episode = current.episode ?: return
        if (current.nextEpisode != null) return
        val details = (session.seriesInfo(series.id) as? AppResult.Ok)?.value ?: return
        val ordered = details.seasons.sortedBy { it.number }.flatMap { it.episodes }
        val index = ordered.indexOfFirst { it.id == episode.id }
        val next = if (index >= 0) ordered.getOrNull(index + 1) else null
        _ui.update { if (it.episode?.id == episode.id) it.copy(nextEpisode = next) else it }
    }

    fun playMovie(movie: Movie, resumeMs: Long = 0L) {
        val req = session.buildMoviePlayRequest(movie, resumeMs) ?: return
        _ui.value = PlayerUiState(
            request = req,
            movie = movie,
            overlayVisible = true,
        )
        controller.load(req)
        controller.play()
    }

    fun playEpisode(series: Series, episode: Episode, nextEpisode: Episode?, resumeMs: Long = 0L) {
        val req = session.buildEpisodePlayRequest(series, episode, resumeMs) ?: return
        _ui.value = PlayerUiState(
            request = req,
            series = series,
            episode = episode,
            nextEpisode = nextEpisode,
            overlayVisible = true,
        )
        controller.load(req)
        controller.play()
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
        val target = _ui.value.channelList.firstOrNull { it.num == num } ?: return false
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

    fun saveProgressSnapshot() {
        val current = _ui.value
        if (current.isLive) return
        val item: MediaItem = current.movie ?: current.series ?: return
        val st = controller.state.value
        if (st.positionMs < 5_000L) return
        val completed = st.durationMs > 0L && st.positionMs >= (st.durationMs * 92L / 100L)
        val epRef = current.episode?.let { EpisodeRef(it.id, it.extension, it.season, it.number, it.title) }
        session.recordPlayback(item, st.positionMs, st.durationMs, completed, epRef)
    }

    fun stop() {
        saveProgressSnapshot()
        controller.pause()
    }
}
