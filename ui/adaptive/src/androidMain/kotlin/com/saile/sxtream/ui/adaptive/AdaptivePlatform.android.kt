package com.saile.sxtream.ui.adaptive

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.PlayerView
import com.saile.sxtream.core.player.Media3PlayerController
import com.saile.sxtream.core.player.PlayerController

@Composable
actual fun AdaptivePlayerSurface(
    controller: PlayerController,
    modifier: Modifier,
) {
    val media3 = controller as? Media3PlayerController
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                keepScreenOn = true
                media3?.attachView(this)
            }
        },
        onRelease = { view -> media3?.detachView(view) },
        modifier = modifier,
    )
}

@Composable
actual fun AdaptiveBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun AdaptivePlayerFullscreenEffect(fullscreen: Boolean) {
    val context = LocalContext.current
    DisposableEffect(fullscreen) {
        val activity = context.findActivity()
        val window = activity?.window
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (fullscreen && activity != null && window != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val insets = WindowCompat.getInsetsController(window, window.decorView)
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen && activity != null && window != null) {
                val insets = WindowCompat.getInsetsController(window, window.decorView)
                insets.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = prevOrientation
            }
        }
    }
}

@Composable
actual fun AdaptiveSystemBars(dark: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    LaunchedEffect(dark) {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).run {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
