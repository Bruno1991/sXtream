package com.saile.sxtream.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.saile.sxtream.ui.adaptive.AdaptiveApp

fun main() = application {
    val state = rememberWindowState(width = 1120.dp, height = 720.dp)
    Window(
        onCloseRequest = ::exitApplication,
        title = "sXtream",
        state = state,
    ) {
        AdaptiveApp(platformLabel = "Desktop", versionName = "1.0.0")
    }
}
