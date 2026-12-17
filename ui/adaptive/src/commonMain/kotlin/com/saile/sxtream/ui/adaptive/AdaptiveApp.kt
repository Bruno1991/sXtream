package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SXtreamTheme

/** Tela inicial da Fase 0 para celular, tablet e PC (Compose Multiplatform). */
@Composable
fun AdaptiveApp(platformLabel: String, versionName: String) {
    var darkTheme by remember { mutableStateOf(false) }
    SXtreamTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(SXtreamSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(SXtreamSpacing.Md, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "sXtream",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Fundação Kotlin Multiplatform · $platformLabel · v$versionName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card {
                    Column(
                        modifier = Modifier.padding(SXtreamSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(SXtreamSpacing.Sm),
                    ) {
                        Text(
                            text = "Fase 0 concluída",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Tema Slate ativo, módulos core/feature/ui/apps prontos e mock-xtream em Ktor operacional.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(SXtreamSpacing.Sm)) {
                            Button(onClick = { darkTheme = !darkTheme }) {
                                Text(if (darkTheme) "Alternar para claro" else "Alternar para escuro")
                            }
                        }
                    }
                }
            }
        }
    }
}
