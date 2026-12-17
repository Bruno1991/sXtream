package com.saile.sxtream.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette

/** Tela inicial da Fase 0 para TV Box, Android TV e Fire Stick (Compose for TV). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvApp(versionName: String) {
    val firstFocus = remember { FocusRequester() }
    var selecionado by remember { mutableStateOf("Início") }

    val tvColors = darkColorScheme(
        primary = SlatePalette.Slate50,
        onPrimary = SlatePalette.Slate900,
        background = SlatePalette.Slate900,
        onBackground = SlatePalette.Slate50,
        surface = SlatePalette.Slate800,
        onSurface = SlatePalette.Slate50,
        surfaceVariant = SlatePalette.Slate700,
        onSurfaceVariant = SlatePalette.Slate100,
    )

    LaunchedEffect(Unit) {
        firstFocus.requestFocus()
    }

    MaterialTheme(colorScheme = tvColors) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = SXtreamSpacing.TvSafeHorizontal,
                        vertical = SXtreamSpacing.TvSafeVertical,
                    ),
                verticalArrangement = Arrangement.spacedBy(SXtreamSpacing.Lg),
            ) {
                Text(
                    text = "sXtream TV · v$versionName",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    text = "Fase 0 (Compose for TV) · Seção ativa: $selecionado",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SXtreamSpacing.Md)) {
                    listOf("Início", "Canais", "Filmes", "Séries", "Ajustes").forEachIndexed { index, label ->
                        Button(
                            onClick = { selecionado = label },
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }
    }
}
