package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.feature.player.PlayerViewModel
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptivePlayerScreen(
    vm: PlayerViewModel,
    controller: PlayerController,
    onClose: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val pState by vm.playerState.collectAsState()
    val scope = rememberCoroutineScope()

    AdaptivePlayerFullscreenEffect(fullscreen = true)

    LaunchedEffect(ui.overlayVisible, ui.trackDialogOpen, pState.status) {
        if (ui.overlayVisible && !ui.trackDialogOpen && pState.status == PlayerStatus.READY) {
            delay(4_500L)
            vm.hideOverlay()
        }
    }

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

    AdaptiveBackHandler {
        when {
            ui.trackDialogOpen -> vm.closeTrackDialog()
            ui.overlayVisible -> vm.hideOverlay()
            else -> {
                vm.stop()
                onClose()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(ui.isLive) {
                detectTapGestures(
                    onTap = { if (ui.overlayVisible) vm.hideOverlay() else vm.showOverlay() },
                    onDoubleTap = { offset ->
                        if (!ui.isLive) {
                            val delta = if (offset.x < size.width / 2f) -10_000L else +10_000L
                            vm.seekRelative(delta)
                        }
                    },
                )
            },
    ) {
        AdaptivePlayerSurface(
            controller = controller,
            modifier = Modifier.fillMaxSize(),
        )

        if (pState.status == PlayerStatus.BUFFERING) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(SlatePalette.Slate900.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text("Carregando stream...", color = SlatePalette.Slate50, fontWeight = FontWeight.SemiBold)
            }
        }

        if (pState.status == PlayerStatus.ERROR && pState.error != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(SlatePalette.Slate900.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier.padding(20.dp).widthIn(max = 460.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SlatePalette.Slate800),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Falha na reprodução", color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(pState.error?.message.orEmpty(), color = SlatePalette.Slate100, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { ui.request?.let { controller.load(it); controller.play() } }) {
                                Text("Tentar novamente")
                            }
                            OutlinedButton(onClick = { vm.stop(); onClose() }) { Text("Voltar") }
                        }
                    }
                }
            }
        }

        if (ui.overlayVisible && pState.status != PlayerStatus.ERROR) {
            // Topo: botão voltar + título
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(SlatePalette.Slate900.copy(alpha = 0.85f), Color.Transparent)))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = { vm.stop(); onClose() }) { Text("Voltar", color = SlatePalette.Slate50) }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ui.request?.title.orEmpty(),
                        color = SlatePalette.Slate50,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!ui.request?.subtitle.isNullOrBlank()) {
                        Text(
                            text = ui.request?.subtitle.orEmpty(),
                            color = SlatePalette.Slate100,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Base: EPG / barra de progresso + botões
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, SlatePalette.Slate900.copy(alpha = 0.92f))))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ui.isLive) {
                    ui.epgNowNext.current?.let { now ->
                        Text("Agora: ${now.title}", color = SlatePalette.Slate50, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    ui.epgNowNext.next?.let { next ->
                        Text("A seguir: ${next.title}", color = SlatePalette.Slate100, fontSize = 12.sp)
                    }
                } else {
                    val dur = pState.durationMs.coerceAtLeast(1L)
                    if (pState.durationMs > 0L) {
                        Slider(
                            value = (pState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac -> controller.seekTo((frac * dur).toLong()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = "${formatTime(pState.positionMs)} / ${formatTime(pState.durationMs)}",
                        color = SlatePalette.Slate100,
                        fontSize = 12.sp,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = vm::togglePlayPause) {
                        Text(if (pState.status == PlayerStatus.PAUSED) "Continuar" else "Pausar")
                    }
                    if (ui.isLive) {
                        OutlinedButton(onClick = { scope.launch { vm.zap(-1) } }) { Text("CH −", color = SlatePalette.Slate50) }
                        OutlinedButton(onClick = { scope.launch { vm.zap(+1) } }) { Text("CH +", color = SlatePalette.Slate50) }
                    } else {
                        OutlinedButton(onClick = { vm.seekRelative(-10_000L) }) { Text("-10s", color = SlatePalette.Slate50) }
                        OutlinedButton(onClick = { vm.seekRelative(+10_000L) }) { Text("+10s", color = SlatePalette.Slate50) }
                    }
                    OutlinedButton(onClick = vm::openTrackDialog) { Text("Áudio / Legendas", color = SlatePalette.Slate50) }
                    OutlinedButton(onClick = vm::cycleAspectMode) {
                        Text("Tela: ${adaptiveAspectLabel(pState.aspectMode)}", color = SlatePalette.Slate50)
                    }
                    if (ui.nextEpisode != null && ui.series != null) {
                        val nextEp = ui.nextEpisode!!
                        val series = ui.series!!
                        Button(onClick = { vm.playEpisode(series, nextEp, null, 0L) }) {
                            Text("Próximo: T${nextEp.season}E${nextEp.number}")
                        }
                    }
                }
            }
        }

        if (ui.trackDialogOpen) {
            Box(
                modifier = Modifier.fillMaxSize().background(SlatePalette.Slate900.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier.padding(20.dp).widthIn(max = 480.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SlatePalette.Slate800),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Áudio e Legendas", color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Faixas de áudio", color = SlatePalette.Slate100, fontSize = 13.sp)
                        if (pState.audioTracks.isEmpty()) {
                            Text("Apenas faixa padrão disponível.", color = SlatePalette.Slate500, fontSize = 12.sp)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pState.audioTracks.forEach { t ->
                                    AdaptiveChipButton(t.label, t.selected, { vm.selectAudioTrack(t.id) })
                                }
                            }
                        }
                        Text("Legendas", color = SlatePalette.Slate100, fontSize = 13.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveChipButton(
                                "Desligada",
                                pState.subtitleTracks.none { it.selected },
                                { vm.selectSubtitleTrack(null) },
                            )
                            pState.subtitleTracks.forEach { t ->
                                AdaptiveChipButton(t.label, t.selected, { vm.selectSubtitleTrack(t.id) })
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(onClick = vm::closeTrackDialog) { Text("Fechar") }
                        }
                    }
                }
            }
        }
    }
}

private fun adaptiveAspectLabel(mode: AspectMode): String = when (mode) {
    AspectMode.FIT -> "Ajustar"
    AspectMode.ZOOM -> "Zoom"
    AspectMode.FILL -> "Preencher"
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0L) "$h:$mm:$ss" else "$mm:$ss"
}
