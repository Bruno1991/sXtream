package com.saile.sxtream.desktop

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.saile.sxtream.core.player.VlcjPlayerController
import com.saile.sxtream.feature.sync.LanSyncController
import com.saile.sxtream.ui.adaptive.AdaptiveApp
import com.saile.sxtream.ui.adaptive.AdaptiveDependencies
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import javax.imageio.ImageIO

fun main() {
    val koin = startKoin { modules(desktopAppModule) }.koin
    val deps = koin.get<AdaptiveDependencies>()
    val vlcj = koin.get<VlcjPlayerController>()
    val lanSync = koin.get<LanSyncController>().apply { startListening() }
    val versionName = System.getProperty("sxtream.version") ?: "1.0.0"

    application {
        val windowState = rememberWindowState(width = 1180.dp, height = 740.dp)
        val scope = rememberCoroutineScope()
        val windowIcon = remember {
            runCatching {
                Thread.currentThread().contextClassLoader
                    ?.getResourceAsStream("icon.png")
                    ?.use { ImageIO.read(it) }
                    ?.toPainter()
            }.getOrNull()
        }

        Window(
            onCloseRequest = {
                lanSync.stop()
                vlcj.release()
                stopKoin()
                exitApplication()
            },
            title = "sXtream",
            icon = windowIcon,
            state = windowState,
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                when {
                    event.key == Key.F11 || (event.key == Key.Enter && event.isAltPressed) -> {
                        windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
                            WindowPlacement.Floating
                        } else {
                            WindowPlacement.Fullscreen
                        }
                        true
                    }
                    event.key == Key.Escape && windowState.placement == WindowPlacement.Fullscreen -> {
                        windowState.placement = WindowPlacement.Floating
                        true
                    }
                    event.key == Key.PageUp && deps.player.ui.value.isLive -> {
                        scope.launch { deps.player.zap(+1) }
                        true
                    }
                    event.key == Key.PageDown && deps.player.ui.value.isLive -> {
                        scope.launch { deps.player.zap(-1) }
                        true
                    }
                    else -> false
                }
            },
        ) {
            AdaptiveApp(
                deps = deps,
                platformLabel = "Desktop",
                versionName = versionName,
            )
        }
    }
}
