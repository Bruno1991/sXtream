@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.search.SearchViewModel
import com.saile.sxtream.ui.design.SlatePalette

@Composable
fun TvSearchScreen(
    vm: SearchViewModel,
    onOpenLive: (LiveChannel) -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onOpenSeries: (Series) -> Unit,
) {
    val state by vm.state.collectAsState()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TvTextField(
            value = state.query,
            onValueChange = vm::onQueryChange,
            label = "Buscar canais, filmes e séries (sem precisar de acentos)",
            placeholder = "Ex.: esporte, acao, desenho...",
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TvButton(label = "Todos", selected = state.selectedKind == null, onClick = { vm.selectKind(null) })
            TvButton(label = "Canais", selected = state.selectedKind == MediaKind.LIVE, onClick = { vm.selectKind(MediaKind.LIVE) })
            TvButton(label = "Filmes", selected = state.selectedKind == MediaKind.VOD, onClick = { vm.selectKind(MediaKind.VOD) })
            TvButton(label = "Séries", selected = state.selectedKind == MediaKind.SERIES, onClick = { vm.selectKind(MediaKind.SERIES) })
            if (state.query.isNotEmpty()) {
                TvButton(label = "Limpar", onClick = vm::clear)
            }
        }

        if (state.query.trim().length < 2) {
            Text("Digite ao menos 2 caracteres para pesquisar no catálogo local.", color = SlatePalette.Slate100, fontSize = 15.sp)
        } else if (state.visibleResults.isEmpty()) {
            Text("Nenhum resultado encontrado para \"${state.query}\".", color = SlatePalette.Slate100, fontSize = 15.sp)
        } else {
            CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 132.dp),
                    modifier = Modifier.weight(1f).dpadRepeatThrottle().focusRestorer(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(state.visibleResults, key = { it.key }) { item: MediaItem ->
                        TvMediaCard(item = item, modifier = Modifier.fillMaxWidth(), onClick = {
                            when (item) {
                                is LiveChannel -> onOpenLive(item)
                                is Movie -> onOpenMovie(item)
                                is Series -> onOpenSeries(item)
                            }
                        })
                    }
                }
            }
        }
    }
}
