package com.saile.sxtream.core.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.saile.sxtream.core.common.redact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy

/**
 * Implementação Android (Media3 ExoPlayer) do contrato [PlayerController].
 * - Usa DefaultHttpDataSource com User-Agent, Accept, cookies e redirecionamento cross-protocol.
 * - Fallback automático (ex.: TS <-> HLS ou streamBase) + retry controlado em 401/403 e erros transitórios.
 * - Audio focus, handleAudioBecomingNoisy e wake lock de rede.
 */
@OptIn(UnstableApi::class)
class Media3PlayerController(
    private val context: Context,
) : PlayerController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var attachedView: PlayerView? = null
    private var currentRequest: PlayRequest? = null
    private var usingFallback: Boolean = false

    /** O que a pessoa quer: uma nova tentativa após falha de rede não pode tocar o que ela pausou. */
    private var wantsToPlay: Boolean = false
    private var authRetryCount: Int = 0
    private var networkRetryCount: Int = 0
    private var pendingRetryRunnable: Runnable? = null

    private val positionTicker = object : Runnable {
        override fun run() {
            val p = player ?: return
            val pos = p.currentPosition.coerceAtLeast(0L)
            val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            _state.update { it.copy(positionMs = pos, durationMs = dur) }
            if (p.isPlaying) {
                mainHandler.postDelayed(this, 1_000L)
            }
        }
    }

    init {
        if (CookieHandler.getDefault() == null) {
            CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ALL))
        }
    }

    fun attachView(view: PlayerView) {
        runOnMain {
            attachedView = view
            view.useController = false
            view.player = player
            applyAspectToView(view, _state.value.aspectMode)
        }
    }

    fun detachView(view: PlayerView) {
        runOnMain {
            if (attachedView === view) {
                view.player = null
                attachedView = null
            }
        }
    }

    override fun load(request: PlayRequest) {
        runOnMain {
            cancelPendingRetry()
            currentRequest = request
            wantsToPlay = true
            usingFallback = false
            authRetryCount = 0
            networkRetryCount = 0
            _state.update {
                it.copy(
                    status = PlayerStatus.BUFFERING,
                    positionMs = request.resumeMs,
                    durationMs = 0L,
                    audioTracks = emptyList(),
                    subtitleTracks = emptyList(),
                    error = null,
                )
            }
            prepareUrl(request.url, request.userAgent, request.resumeMs)
        }
    }

    private fun prepareUrl(url: String, userAgent: String, resumeMs: Long) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)

        val exo = player ?: createPlayer().also { created ->
            player = created
            attachedView?.player = created
        }

        exo.stop()
        exo.clearMediaItems()
        val mediaSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(url))
        exo.setMediaSource(mediaSource)
        if (resumeMs > 0L) {
            exo.seekTo(resumeMs)
        }
        exo.prepare()
        exo.playWhenReady = wantsToPlay
    }

    private fun createPlayer(): ExoPlayer {
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                addListener(playerListener)
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val p = player ?: return
            val status = when (playbackState) {
                Player.STATE_IDLE -> if (_state.value.error != null) PlayerStatus.ERROR else PlayerStatus.IDLE
                Player.STATE_BUFFERING -> PlayerStatus.BUFFERING
                Player.STATE_READY -> if (p.playWhenReady) PlayerStatus.READY else PlayerStatus.PAUSED
                Player.STATE_ENDED -> PlayerStatus.ENDED
                else -> PlayerStatus.IDLE
            }
            _state.update { it.copy(status = status) }
            if (playbackState == Player.STATE_READY) {
                authRetryCount = 0
                networkRetryCount = 0
                startTicker()
            } else {
                stopTicker()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val p = player ?: return
            if (p.playbackState == Player.STATE_READY) {
                _state.update { it.copy(status = if (isPlaying) PlayerStatus.READY else PlayerStatus.PAUSED) }
            }
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val audio = mutableListOf<TrackInfo>()
            val subs = mutableListOf<TrackInfo>()
            tracks.groups.forEachIndexed { gIdx, group ->
                val type = group.type
                if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) return@forEachIndexed
                for (tIdx in 0 until group.length) {
                    if (!group.isTrackSupported(tIdx)) continue
                    val fmt = group.getTrackFormat(tIdx)
                    val lang = fmt.language.orEmpty()
                    val label = fmt.label?.takeIf { it.isNotBlank() }
                        ?: lang.takeIf { it.isNotBlank() }?.uppercase()
                        ?: if (type == C.TRACK_TYPE_AUDIO) "Áudio ${audio.size + 1}" else "Legenda ${subs.size + 1}"
                    val info = TrackInfo(
                        id = "$gIdx:$tIdx",
                        label = label,
                        language = lang,
                        selected = group.isTrackSelected(tIdx),
                    )
                    if (type == C.TRACK_TYPE_AUDIO) audio += info else subs += info
                }
            }
            _state.update { it.copy(audioTracks = audio, subtitleTracks = subs) }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError(error)
        }
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val req = currentRequest ?: return
        val httpCause = findHttpCodeException(error)
        val statusCode = httpCause?.responseCode

        // Mantém a posição: um erro no meio de um filme não pode recomeçar do zero.
        val resumeAt = if (req.live) 0L else _state.value.positionMs.takeIf { it > 0L } ?: req.resumeMs

        // 1. Live window expirada -> volta para o ponto ao vivo
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && networkRetryCount < 3) {
            networkRetryCount++
            player?.seekToDefaultPosition()
            player?.prepare()
            return
        }

        // 2. HTTP 401/403 -> 1 retry com backoff de 1.2s, depois fallbackUrl se disponível
        if (statusCode == 401 || statusCode == 403) {
            if (authRetryCount < 1) {
                authRetryCount++
                val activeUrl = if (usingFallback && req.fallbackUrl != null) req.fallbackUrl else req.url
                scheduleRetry(1_200L) { prepareUrl(activeUrl, req.userAgent, resumeAt) }
                return
            }
            if (!usingFallback && !req.fallbackUrl.isNullOrBlank()) {
                usingFallback = true
                authRetryCount = 0
                prepareUrl(req.fallbackUrl, req.userAgent, resumeAt)
                return
            }
        }

        // 3. Erro transitório de rede/IO -> tenta fallback primeiro ou até 3 retries
        if (!usingFallback && !req.fallbackUrl.isNullOrBlank()) {
            usingFallback = true
            prepareUrl(req.fallbackUrl, req.userAgent, resumeAt)
            return
        }
        if (networkRetryCount < 3 && (statusCode == null || statusCode >= 500)) {
            networkRetryCount++
            val activeUrl = if (usingFallback && !req.fallbackUrl.isNullOrBlank()) req.fallbackUrl else req.url
            scheduleRetry(1_500L * networkRetryCount) {
                prepareUrl(activeUrl, req.userAgent, resumeAt)
            }
            return
        }

        // 4. Erro final (sanitizado)
        val safeDetail = redact(error.message.orEmpty())
        val mapped = when {
            statusCode == 401 || statusCode == 403 ->
                PlayerError.HttpAuth(statusCode, "Servidor recusou o stream (HTTP $statusCode). Verifique o User-Agent ou limites de conexão.")
            statusCode != null ->
                PlayerError.Http(statusCode, "Erro HTTP $statusCode ao abrir o stream.")
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                PlayerError.UnsupportedFormat("Formato de vídeo ou áudio não suportado neste aparelho.")
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                PlayerError.Network("Falha de rede ao conectar no servidor.")
            else ->
                PlayerError.Generic(safeDetail.ifBlank { "Erro ao reproduzir o conteúdo." })
        }
        _state.update { it.copy(status = PlayerStatus.ERROR, error = mapped) }
    }

    private fun findHttpCodeException(error: Throwable?): HttpDataSource.InvalidResponseCodeException? {
        var cur: Throwable? = error
        while (cur != null) {
            if (cur is HttpDataSource.InvalidResponseCodeException) return cur
            cur = cur.cause
        }
        return null
    }

    private fun scheduleRetry(delayMs: Long, action: () -> Unit) {
        cancelPendingRetry()
        _state.update { it.copy(status = PlayerStatus.BUFFERING) }
        val r = Runnable { action() }
        pendingRetryRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun cancelPendingRetry() {
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    override fun play() {
        runOnMain {
            wantsToPlay = true
            player?.play()
        }
    }

    override fun pause() {
        runOnMain {
            wantsToPlay = false
            player?.pause()
        }
    }

    override fun stop() {
        runOnMain {
            cancelPendingRetry()
            stopTicker()
            wantsToPlay = false
            currentRequest = null
            player?.stop()
            player?.clearMediaItems()
            _state.update { PlayerState(aspectMode = it.aspectMode) }
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMain {
            player?.seekTo(positionMs.coerceAtLeast(0L))
            _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    override fun selectAudio(trackId: String) {
        runOnMain { applyTrackSelection(C.TRACK_TYPE_AUDIO, trackId) }
    }

    override fun selectSubtitle(trackId: String?) {
        runOnMain {
            val p = player ?: return@runOnMain
            if (trackId == null) {
                p.trackSelectionParameters = p.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .build()
            } else {
                applyTrackSelection(C.TRACK_TYPE_TEXT, trackId)
            }
        }
    }

    private fun applyTrackSelection(trackType: Int, trackId: String) {
        val p = player ?: return
        val parts = trackId.split(':')
        val gIdx = parts.getOrNull(0)?.toIntOrNull() ?: return
        val tIdx = parts.getOrNull(1)?.toIntOrNull() ?: return
        val groups = p.currentTracks.groups
        if (gIdx !in groups.indices) return
        val group = groups[gIdx]
        if (group.type != trackType || tIdx !in 0 until group.length) return
        p.trackSelectionParameters = p.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(tIdx)))
            .build()
    }

    override fun setAspect(mode: AspectMode) {
        runOnMain {
            _state.update { it.copy(aspectMode = mode) }
            attachedView?.let { applyAspectToView(it, mode) }
        }
    }

    private fun applyAspectToView(view: PlayerView, mode: AspectMode) {
        view.resizeMode = when (mode) {
            AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
    }

    override fun release() {
        runOnMain {
            cancelPendingRetry()
            stopTicker()
            attachedView?.player = null
            attachedView = null
            player?.removeListener(playerListener)
            player?.release()
            player = null
            _state.value = PlayerState()
        }
    }

    private fun startTicker() {
        mainHandler.removeCallbacks(positionTicker)
        mainHandler.post(positionTicker)
    }

    private fun stopTicker() {
        mainHandler.removeCallbacks(positionTicker)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
