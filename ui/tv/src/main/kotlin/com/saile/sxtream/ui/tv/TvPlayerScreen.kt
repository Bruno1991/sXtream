package com.saile.sxtream.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.Media3PlayerController
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.feature.player.PlayerViewModel
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Menor que o padrão: ao vivo, são oito botões em uma linha de 960 dp. */
private val BAR_PADDING = PaddingValues(horizontal = 14.dp, vertical = 10.dp)

/** Segurar CH+/CH− dispara KeyDown repetido; cada um abriria um stream. Só o primeiro toque troca. */
internal fun shouldHandleZap(repeatCount: Int): Boolean = repeatCount == 0

@Composable
fun TvPlayerScreen(
    vm: PlayerViewModel,
    media3: Media3PlayerController,
    onClose: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val pState by vm.playerState.collectAsState()
    val scope = rememberCoroutineScope()
    val rootFocus = remember { FocusRequester() }

    // Sem foco no Box raiz, CH+/CH−, números e Menu não chegam ao onPreviewKeyEvent.
    // Pede o foco ao abrir e sempre que overlay e diálogo fecham (os botões deles somem).
    LaunchedEffect(ui.overlayVisible, ui.dialogOpen, ui.locked == null) {
        if (!ui.dialogOpen && !ui.overlayVisible) runCatching { rootFocus.requestFocus() }
    }

    // Auto-ocultar overlay após 5s durante reprodução
    LaunchedEffect(ui.overlayVisible, ui.dialogOpen, pState.status) {
        if (ui.overlayVisible && !ui.dialogOpen && pState.status == PlayerStatus.READY) {
            delay(5_000L)
            vm.hideOverlay()
        }
    }

    // Entrada numérica de canal (confirma após 1,5s)
    LaunchedEffect(ui.numericBuffer) {
        if (ui.numericBuffer.isNotEmpty()) {
            delay(1_500L)
            vm.commitNumericChannel()
        }
    }

    // Salva progresso periodicamente em VOD/Séries
    LaunchedEffect(ui.request?.url) {
        while (true) {
            delay(10_000L)
            vm.saveProgressSnapshot()
            vm.refreshEpgNowNext()
        }
    }

    DisposableEffect(Unit) {
        onDispose { vm.stop() }
    }

    BackHandler {
        when {
            ui.trackDialogOpen -> vm.closeTrackDialog()
            ui.qualityDialogOpen -> vm.closeQualityDialog()
            ui.overlayVisible && ui.locked == null -> vm.hideOverlay()
            else -> {
                vm.stop()
                onClose()
            }
        }
    }

    ui.locked?.let { locked ->
        TvPinDialog(
            title = "PIN para assistir ${locked.title}",
            pin = locked.pinInput,
            error = locked.error,
            onPinChange = vm::onPinChange,
            onConfirm = { scope.launch { vm.submitPin() } },
            onDismiss = {
                vm.stop()
                onClose()
            },
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            // Com botões na tela o fundo não recebe foco: senão Voltar só levaria o foco do botão para ele.
            .focusable(enabled = !ui.overlayVisible)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.ChannelUp, Key.PageUp -> {
                        if (ui.isLive && shouldHandleZap(event.nativeKeyEvent.repeatCount)) scope.launch { vm.zap(+1) }
                        true
                    }
                    Key.ChannelDown, Key.PageDown -> {
                        if (ui.isLive && shouldHandleZap(event.nativeKeyEvent.repeatCount)) scope.launch { vm.zap(-1) }
                        true
                    }
                    Key.MediaPlayPause, Key.Spacebar -> {
                        vm.togglePlayPause()
                        true
                    }
                    Key.Info, Key.Menu -> {
                        if (ui.overlayVisible) vm.hideOverlay() else vm.showOverlay()
                        true
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (!ui.overlayVisible) {
                            vm.showOverlay()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionLeft -> {
                        if (!ui.overlayVisible && !ui.isLive) {
                            vm.seekRelative(-15_000L)
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (!ui.overlayVisible && !ui.isLive) {
                            vm.seekRelative(+15_000L)
                            true
                        } else {
                            false
                        }
                    }
                    else -> {
                        val digit = keyToDigit(event.key)
                        if (digit != null && ui.isLive) {
                            vm.appendNumericDigit(digit)
                            true
                        } else {
                            false
                        }
                    }
                }
            },
    ) {
        // Superfície Media3 PlayerView
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    media3.attachView(this)
                }
            },
            onRelease = { view -> media3.detachView(view) },
            modifier = Modifier.fillMaxSize(),
        )

        // Indicador de canal digitado no controle numérico
        if (ui.numericBuffer.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(SXtreamSpacing.TvSafeHorizontal)
                    .background(SlatePalette.Slate900.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Canal ${ui.numericBuffer}",
                    color = SlatePalette.Slate50,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        // Buffering
        if (pState.status == PlayerStatus.BUFFERING) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(SlatePalette.Slate900.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text("Carregando stream...", color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Erro de reprodução
        if (pState.status == PlayerStatus.ERROR && pState.error != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(SlatePalette.Slate900.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .background(SlatePalette.Slate800, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("Falha na reprodução", color = SlatePalette.Slate50, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(pState.error?.message.orEmpty(), color = SlatePalette.Slate100, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvButton(
                            label = "Tentar novamente",
                            modifier = Modifier.initialFocus(),
                            primary = true,
                            onClick = { ui.request?.let { media3.load(it); media3.play() } },
                        )
                        TvButton(label = "Voltar", onClick = { vm.stop(); onClose() })
                    }
                }
            }
        }

        // Overlay de controles e EPG
        if (ui.overlayVisible && pState.status != PlayerStatus.ERROR) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, SlatePalette.Slate900.copy(alpha = 0.92f)),
                        ),
                    )
                    .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = ui.request?.title.orEmpty(),
                    color = SlatePalette.Slate50,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (ui.isLive) {
                    val now = ui.epgNowNext.current
                    val next = ui.epgNowNext.next
                    if (now != null) {
                        Text(
                            text = "Agora: ${now.title}",
                            color = SlatePalette.Slate50,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (next != null) {
                        Text(
                            text = "A seguir: ${next.title}",
                            color = SlatePalette.Slate100,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    if (!ui.request?.subtitle.isNullOrBlank()) {
                        Text(ui.request?.subtitle.orEmpty(), color = SlatePalette.Slate100, fontSize = 15.sp)
                    }
                    val frac = if (pState.durationMs > 0L) (pState.positionMs.toFloat() / pState.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = SlatePalette.Slate50,
                        trackColor = SlatePalette.Slate700,
                    )
                    Text(
                        text = "${formatDuration(pState.positionMs)} / ${formatDuration(pState.durationMs)}",
                        color = SlatePalette.Slate100,
                        fontSize = 13.sp,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(
                        padding = BAR_PADDING,
                        label = if (pState.status == PlayerStatus.PAUSED) "Continuar" else "Pausar",
                        modifier = Modifier.initialFocus(),
                        primary = true,
                        onClick = vm::togglePlayPause,
                    )
                    if (ui.isLive) {
                        TvButton(padding = BAR_PADDING, label = "CH -", onClick = { scope.launch { vm.zap(-1) } })
                        TvButton(padding = BAR_PADDING, label = "CH +", onClick = { scope.launch { vm.zap(+1) } })
                        if (ui.qualities.isNotEmpty()) TvButton(padding = BAR_PADDING, label = "Qualidade", onClick = vm::openQualityDialog)
                        TvButton(
                            padding = BAR_PADDING,
                            label = "Formato: ${if (ui.liveFormat == LiveFormat.TS) "TS" else "HLS"}",
                            onClick = { scope.launch { vm.toggleLiveFormat() } },
                        )
                    } else {
                        TvButton(padding = BAR_PADDING, label = "-15s", onClick = { vm.seekRelative(-15_000L) })
                        TvButton(padding = BAR_PADDING, label = "+15s", onClick = { vm.seekRelative(+15_000L) })
                    }
                    TvButton(padding = BAR_PADDING, label = "Áudio / Legendas", onClick = vm::openTrackDialog)
                    TvButton(padding = BAR_PADDING, label = "Tela: ${aspectLabel(pState.aspectMode)}", onClick = vm::cycleAspectMode)
                    ui.nextEpisode?.let { next ->
                        TvButton(
                            padding = BAR_PADDING,
                            label = "Próximo: T${next.season}E${next.number}",
                            onClick = { scope.launch { vm.playNextEpisode() } },
                        )
                    }
                    TvButton(padding = BAR_PADDING, label = "Sair", onClick = { vm.stop(); onClose() })
                }
            }
        }

        if (ui.qualityDialogOpen) {
            TvQualityDialog(
                title = ui.liveChannel?.title.orEmpty(),
                qualities = ui.qualities,
                currentId = ui.liveChannel?.id,
                onSelect = { scope.launch { vm.playQuality(it) } },
                onDismiss = vm::closeQualityDialog,
            )
        }

        // Diálogo de faixas de áudio e legendas
        if (ui.trackDialogOpen) {
            TvDialog(onDismiss = vm::closeTrackDialog, maxWidth = 540.dp) {
                Text("Áudio e Legendas", color = SlatePalette.Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)

                Text("Faixas de áudio", color = SlatePalette.Slate100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (pState.audioTracks.isEmpty()) {
                    Text("Apenas faixa padrão disponível.", color = SlatePalette.Slate500, fontSize = 13.sp)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pState.audioTracks.forEach { t ->
                            TvButton(
                                label = t.label,
                                selected = t.selected,
                                onClick = { vm.selectAudioTrack(t.id) },
                            )
                        }
                    }
                }

                Text("Legendas", color = SlatePalette.Slate100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(
                        label = "Desligada",
                        selected = pState.subtitleTracks.none { it.selected },
                        onClick = { vm.selectSubtitleTrack(null) },
                    )
                    pState.subtitleTracks.forEach { t ->
                        TvButton(
                            label = t.label,
                            selected = t.selected,
                            onClick = { vm.selectSubtitleTrack(t.id) },
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TvButton(label = "Fechar", primary = true, modifier = Modifier.initialFocus(), onClick = vm::closeTrackDialog)
                }
            }
        }
    }
}

private fun aspectLabel(mode: AspectMode): String = when (mode) {
    AspectMode.FIT -> "Ajustar"
    AspectMode.ZOOM -> "Zoom"
    AspectMode.FILL -> "Preencher"
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun keyToDigit(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}
