package com.saile.sxtream.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.saile.sxtream.core.player.PlayerController

@Composable
expect fun AdaptivePlayerSurface(
    controller: PlayerController,
    modifier: Modifier = Modifier,
)

@Composable
expect fun AdaptiveBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
)

@Composable
expect fun AdaptivePlayerFullscreenEffect(fullscreen: Boolean)

/** Ícones das barras do sistema legíveis sobre o tema atual. */
@Composable
expect fun AdaptiveSystemBars(dark: Boolean)
