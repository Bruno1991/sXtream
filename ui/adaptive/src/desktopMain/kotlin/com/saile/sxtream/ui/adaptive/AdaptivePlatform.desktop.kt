package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.VlcjPlayerController
import com.saile.sxtream.ui.design.SlatePalette

@Composable
actual fun AdaptivePlayerSurface(
    controller: PlayerController,
    modifier: Modifier,
) {
    val vlcj = controller as? VlcjPlayerController
    val videoComponent = remember(vlcj) { vlcj?.getOrCreateVideoComponent() }
    if (videoComponent != null) {
        SwingPanel(
            background = Color.Black,
            factory = { videoComponent },
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            Text(
                text = "LibVLC não encontrado. Instale o VLC Media Player (64-bit) para reproduzir vídeos no Desktop.",
                color = SlatePalette.Slate100,
            )
        }
    }
}

@Composable
actual fun AdaptiveBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // No Desktop o retorno é tratado pelos botões da interface e atalhos de teclado da janela.
}

@Composable
actual fun AdaptivePlayerFullscreenEffect(fullscreen: Boolean) = Unit

@Composable
actual fun AdaptiveSystemBars(dark: Boolean) = Unit
