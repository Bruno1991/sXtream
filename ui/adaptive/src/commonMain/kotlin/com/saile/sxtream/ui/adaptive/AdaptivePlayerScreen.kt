package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.feature.player.PlayerViewModel
import com.saile.sxtream.ui.design.SlatePalette
import com.saile.sxtream.ui.design.SxColors
import com.saile.sxtream.ui.design.SxIcons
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
    var dragged by remember { mutableStateOf<Float?>(null) }

    AdaptivePlayerFullscreenEffect(fullscreen = ui.locked == null)

    LaunchedEffect(ui.overlayVisible, ui.dialogOpen, pState.status, dragged != null) {
        if (dragged == null && ui.overlayVisible && !ui.dialogOpen && pState.status == PlayerStatus.READY) {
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
            ui.qualityDialogOpen -> vm.closeQualityDialog()
            ui.overlayVisible && ui.locked == null -> vm.hideOverlay()
            else -> {
                vm.stop()
                onClose()
            }
        }
    }

    ui.locked?.let { locked ->
        AdaptivePinDialog(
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
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(84.dp), color = SxColors.Accent)
        }

        if (pState.status == PlayerStatus.ERROR && pState.error != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier.padding(20.dp).widthIn(max = 460.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SxColors.Surface),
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
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = { vm.stop(); onClose() }) { Icon(SxIcons.Back, "Voltar", tint = Color.White) }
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

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                if (ui.isLive) {
                    PlayerRoundButton("CH −", "Canal anterior") { scope.launch { vm.zap(-1) } }
                } else {
                    PlayerRoundButton("−10", "Voltar 10 segundos") { vm.seekRelative(-10_000L) }
                }
                IconButton(
                    onClick = vm::togglePlayPause,
                    modifier = Modifier.size(68.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                ) {
                    val paused = pState.status == PlayerStatus.PAUSED
                    Icon(
                        if (paused) SxIcons.Play else SxIcons.Pause,
                        if (paused) "Continuar" else "Pausar",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
                if (ui.isLive) {
                    PlayerRoundButton("CH +", "Próximo canal") { scope.launch { vm.zap(+1) } }
                } else {
                    PlayerRoundButton("+10", "Avançar 10 segundos") { vm.seekRelative(+10_000L) }
                }
            }

            // Base: EPG / barra de progresso + botões
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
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
                        // Arrastar só move o marcador; o vídeo salta uma vez, ao soltar.
                        Slider(
                            value = dragged ?: (pState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { dragged = it },
                            onValueChangeFinished = {
                                dragged?.let { controller.seekTo((it * dur).toLong()) }
                                dragged = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = "${formatTime(dragged?.let { (it * dur).toLong() } ?: pState.positionMs)} / ${formatTime(pState.durationMs)}",
                        color = SlatePalette.Slate100,
                        fontSize = 12.sp,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ui.qualities.isNotEmpty()) {
                        OutlinedButton(onClick = vm::openQualityDialog) { Text("Qualidade", color = SlatePalette.Slate50) }
                    }
                    if (ui.isLive) {
                        OutlinedButton(onClick = { scope.launch { vm.toggleLiveFormat() } }) {
                            Text(
                                "Formato: ${if (ui.liveFormat == LiveFormat.TS) "TS" else "HLS"}",
                                color = SlatePalette.Slate50,
                            )
                        }
                    }
                    OutlinedButton(onClick = vm::openTrackDialog) { Text("Áudio / Legendas", color = SlatePalette.Slate50) }
                    OutlinedButton(onClick = vm::cycleAspectMode) {
                        Text("Tela: ${adaptiveAspectLabel(pState.aspectMode)}", color = SlatePalette.Slate50)
                    }
                    ui.nextEpisode?.let { next ->
                        Button(onClick = { scope.launch { vm.playNextEpisode() } }) {
                            Text("Próximo: T${next.season}E${next.number}")
                        }
                    }
                }
            }
        }

        if (ui.qualityDialogOpen) {
            AdaptiveQualityDialog(
                title = ui.liveChannel?.title.orEmpty(),
                qualities = ui.qualities,
                currentId = ui.liveChannel?.id,
                onSelect = { scope.launch { vm.playQuality(it) } },
                onDismiss = vm::closeQualityDialog,
            )
        }

        if (ui.trackDialogOpen) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier.padding(20.dp).widthIn(max = 480.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SxColors.Surface),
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

@Composable
private fun PlayerRoundButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

private fun adaptiveAspectLabel(mode: AspectMode): String = when (mode) {
    AspectMode.FIT -> "Ajustar"
    AspectMode.ZOOM -> "Zoom"
    AspectMode.FILL -> "Preencher"
}

internal fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0L) "$h:$mm:$ss" else "$mm:$ss"
}
