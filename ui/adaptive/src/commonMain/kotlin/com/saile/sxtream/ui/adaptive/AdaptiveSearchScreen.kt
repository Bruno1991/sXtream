package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.search.SearchViewModel

@Composable
fun AdaptiveSearchScreen(
    vm: SearchViewModel,
    onOpenLive: (LiveChannel) -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onOpenSeries: (Series) -> Unit,
) {
    val state by vm.state.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AdaptiveTextField(
            value = state.query,
            onValueChange = vm::onQueryChange,
            label = "Buscar canais, filmes e séries",
            placeholder = "Digite sem precisar de acentos...",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AdaptiveChipButton("Todos", selected = state.selectedKind == null, onClick = { vm.selectKind(null) })
            AdaptiveChipButton("Canais", selected = state.selectedKind == MediaKind.LIVE, onClick = { vm.selectKind(MediaKind.LIVE) })
            AdaptiveChipButton("Filmes", selected = state.selectedKind == MediaKind.VOD, onClick = { vm.selectKind(MediaKind.VOD) })
            AdaptiveChipButton("Séries", selected = state.selectedKind == MediaKind.SERIES, onClick = { vm.selectKind(MediaKind.SERIES) })
        }

        if (state.query.trim().length < 2) {
            Text(
                text = "Digite ao menos 2 caracteres para pesquisar no catálogo local.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (state.visibleResults.isEmpty()) {
            Text(
                text = "Nenhum resultado encontrado para \"${state.query}\".",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 132.dp),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(state.visibleResults, key = { it.key }) { item: MediaItem ->
                    AdaptiveMediaCard(
                        item = item,
                        onClick = {
                            when (item) {
                                is LiveChannel -> onOpenLive(item)
                                is Movie -> onOpenMovie(item)
                                is Series -> onOpenSeries(item)
                            }
                        },
                    )
                }
            }
        }
    }
}
