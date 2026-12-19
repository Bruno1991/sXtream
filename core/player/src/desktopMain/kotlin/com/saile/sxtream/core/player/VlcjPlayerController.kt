package com.saile.sxtream.core.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import java.awt.Component
import javax.swing.SwingUtilities

/**
 * Implementação Desktop (Windows e Linux) do contrato [PlayerController] usando VLCJ (LibVLC).
 * - Descobre o LibVLC nativo via [NativeDiscovery]; caso ausente, informa o usuário sem crashar.
 * - Suporta User-Agent personalizado, reconexão HTTP, fallback automático para `fallbackUrl`,
 *   seleção de faixas de áudio/legenda e modos de proporção.
 */
class VlcjPlayerController : PlayerController {

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var component: EmbeddedMediaPlayerComponent? = null
    private var currentRequest: PlayRequest? = null
    private var usingFallback: Boolean = false
    @Volatile
    private var pendingSeekMs: Long = 0L

    @Volatile
    var isLibVlcAvailable: Boolean = false
        private set

    /**
     * Inicializa (sob demanda) o componente Swing do VLCJ e retorna o [Component] para o `SwingPanel`.
     * Retorna `null` se LibVLC não estiver instalado no computador.
     */
    fun getOrCreateVideoComponent(): Component? {
        component?.let { return it }
        val found = runCatching { NativeDiscovery().discover() }.getOrDefault(false)
        isLibVlcAvailable = found
        if (!found) {
            _state.update {
                it.copy(
                    status = PlayerStatus.ERROR,
                    error = PlayerError.Generic(
                        "LibVLC não encontrado neste computador. Instale o VLC Media Player (64-bit) para reproduzir vídeos no Desktop.",
                    ),
                )
            }
            return null
        }
        return runCatching {
            val comp = EmbeddedMediaPlayerComponent()
            comp.mediaPlayer().events().addMediaPlayerEventListener(eventListener)
            component = comp
            comp
        }.onFailure {
            _state.update {
                it.copy(
                    status = PlayerStatus.ERROR,
                    error = PlayerError.Generic("Não foi possível inicializar o motor LibVLC neste sistema."),
                )
            }
        }.getOrNull()
    }

    override fun load(request: PlayRequest) {
        currentRequest = request
        usingFallback = false
        pendingSeekMs = request.resumeMs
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
        startMedia(request.url, request.userAgent)
    }

    private fun startMedia(url: String, userAgent: String) {
        runOnEdt {
            val comp = getOrCreateVideoComponent() as? EmbeddedMediaPlayerComponent ?: return@runOnEdt
            val options = arrayOf(
                ":http-user-agent=$userAgent",
                ":http-reconnect",
                ":network-caching=1500",
            )
            comp.mediaPlayer().media().play(url, *options)
        }
    }

    override fun play() {
        runOnEdt { component?.mediaPlayer()?.controls()?.play() }
    }

    override fun pause() {
        // controls().pause() alterna: pausar o que já estava pausado voltaria a tocar.
        runOnEdt { component?.mediaPlayer()?.controls()?.setPause(true) }
    }

    override fun stop() {
        currentRequest = null
        runOnEdt {
            component?.mediaPlayer()?.controls()?.stop()
            _state.update { PlayerState(aspectMode = it.aspectMode) }
        }
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        runOnEdt {
            component?.mediaPlayer()?.controls()?.setTime(target)
            _state.update { it.copy(positionMs = target) }
        }
    }

    override fun selectAudio(trackId: String) {
        val id = trackId.toIntOrNull() ?: return
        runOnEdt {
            component?.mediaPlayer()?.audio()?.setTrack(id)
            refreshTracks()
        }
    }

    override fun selectSubtitle(trackId: String?) {
        val id = trackId?.toIntOrNull() ?: -1
        runOnEdt {
            component?.mediaPlayer()?.subpictures()?.setTrack(id)
            refreshTracks()
        }
    }

    override fun setAspect(mode: AspectMode) {
        _state.update { it.copy(aspectMode = mode) }
        runOnEdt {
            val video = component?.mediaPlayer()?.video() ?: return@runOnEdt
            when (mode) {
                AspectMode.FIT -> {
                    video.setCropGeometry(null)
                    video.setAspectRatio(null)
                }
                AspectMode.ZOOM -> {
                    video.setAspectRatio(null)
                    video.setCropGeometry("16:9")
                }
                AspectMode.FILL -> {
                    video.setCropGeometry(null)
                    video.setAspectRatio("16:9")
                }
            }
        }
    }

    override fun release() {
        runOnEdt {
            runCatching {
                component?.mediaPlayer()?.controls()?.stop()
                component?.release()
            }
            component = null
            _state.value = PlayerState()
        }
    }

    private val eventListener = object : MediaPlayerEventAdapter() {
        override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
            if (newCache < 100f) {
                _state.update { it.copy(status = PlayerStatus.BUFFERING) }
            }
        }

        override fun playing(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(status = PlayerStatus.READY, error = null) }
            // Chamar o LibVLC de dentro do próprio evento pode travar: submit executa fora dele.
            mediaPlayer.submit {
                if (pendingSeekMs > 0L) {
                    val seek = pendingSeekMs
                    pendingSeekMs = 0L
                    mediaPlayer.controls().setTime(seek)
                }
                refreshTracks()
            }
        }

        override fun paused(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(status = PlayerStatus.PAUSED) }
        }

        override fun finished(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(status = PlayerStatus.ENDED) }
        }

        override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
            _state.update { it.copy(positionMs = newTime.coerceAtLeast(0L)) }
        }

        override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
            _state.update { it.copy(durationMs = newLength.coerceAtLeast(0L)) }
        }

        override fun error(mediaPlayer: MediaPlayer) {
            val req = currentRequest
            if (req != null && !usingFallback && !req.fallbackUrl.isNullOrBlank()) {
                usingFallback = true
                startMedia(req.fallbackUrl, req.userAgent)
                return
            }
            _state.update {
                it.copy(
                    status = PlayerStatus.ERROR,
                    error = PlayerError.Network("Falha ao reproduzir o stream no LibVLC. Verifique a conexão ou o User-Agent."),
                )
            }
        }
    }

    private fun refreshTracks() {
        val mp = component?.mediaPlayer() ?: return
        val currentAudio = runCatching { mp.audio().track() }.getOrDefault(-1)
        val audio = runCatching { mp.audio().trackDescriptions() }.getOrDefault(emptyList())
            .filter { it.id() >= 0 }
            .map { d ->
                TrackInfo(
                    id = d.id().toString(),
                    label = d.description().orEmpty().ifBlank { "Áudio ${d.id()}" },
                    selected = d.id() == currentAudio,
                )
            }
        val currentSub = runCatching { mp.subpictures().track() }.getOrDefault(-1)
        val subs = runCatching { mp.subpictures().trackDescriptions() }.getOrDefault(emptyList())
            .filter { it.id() >= 0 }
            .map { d ->
                TrackInfo(
                    id = d.id().toString(),
                    label = d.description().orEmpty().ifBlank { "Legenda ${d.id()}" },
                    selected = d.id() == currentSub,
                )
            }
        _state.update { it.copy(audioTracks = audio, subtitleTracks = subs) }
    }

    private fun runOnEdt(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            SwingUtilities.invokeLater(block)
        }
    }
}
