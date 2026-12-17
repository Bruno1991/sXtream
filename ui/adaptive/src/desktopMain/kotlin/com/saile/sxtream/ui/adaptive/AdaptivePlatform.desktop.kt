package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.ui.design.SlatePalette

@Composable
actual fun AdaptivePlayerSurface(
    controller: PlayerController,
    modifier: Modifier,
) {
    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        Text(
            text = "Superfície de vídeo Desktop (VLCJ — Fase 4)",
            color = SlatePalette.Slate100,
        )
    }
}

@Composable
actual fun AdaptiveBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // No Desktop o retorno é tratado pelos botões da interface ou tecla Esc.
}

@Composable
actual fun AdaptivePlayerFullscreenEffect(fullscreen: Boolean) = Unit
