package com.saile.sxtream.core.player

import com.saile.sxtream.core.model.EpgEntry
import kotlinx.coroutines.flow.StateFlow

enum class AspectMode { FIT, ZOOM, FILL }

enum class PlayerStatus { IDLE, BUFFERING, READY, PAUSED, ENDED, ERROR }

data class TrackInfo(
    val id: String,
    val label: String,
    val language: String = "",
    val selected: Boolean = false,
)

data class PlayRequest(
    val url: String,
    val fallbackUrl: String? = null,
    val title: String,
    val subtitle: String = "",
    val resumeMs: Long = 0L,
    val userAgent: String,
    val live: Boolean = false,
    val epg: List<EpgEntry> = emptyList(),
)

sealed interface PlayerError {
    val message: String

    data class HttpAuth(val code: Int, override val message: String) : PlayerError
    data class Http(val code: Int, override val message: String) : PlayerError
    data class Network(override val message: String) : PlayerError
    data class UnsupportedFormat(override val message: String) : PlayerError
    data class Generic(override val message: String) : PlayerError
}

data class PlayerState(
    val status: PlayerStatus = PlayerStatus.IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val audioTracks: List<TrackInfo> = emptyList(),
    val subtitleTracks: List<TrackInfo> = emptyList(),
    val aspectMode: AspectMode = AspectMode.FIT,
    val error: PlayerError? = null,
)

/** Contrato comum de reprodução: implementado por Media3Player (Android) e VlcjPlayer (Desktop). */
interface PlayerController {
    val state: StateFlow<PlayerState>

    fun load(request: PlayRequest)
    fun play()
    fun pause()

    /** Encerra a reprodução e fecha a conexão com o servidor (há painéis que só aceitam uma). */
    fun stop()
    fun seekTo(positionMs: Long)
    fun selectAudio(trackId: String)
    fun selectSubtitle(trackId: String?)
    fun setAspect(mode: AspectMode)
    fun release()
}
