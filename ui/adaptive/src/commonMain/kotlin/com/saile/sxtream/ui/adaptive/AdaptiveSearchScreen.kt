package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.feature.search.SearchViewModel
import com.saile.sxtream.ui.design.SxIcons

private val Sections = listOf(MediaKind.VOD to "Filmes", MediaKind.SERIES to "Séries", MediaKind.LIVE to "Canais")

/** Busca no catálogo salvo, separada em filmes, séries e canais. */
@Composable
fun AdaptiveSearchScreen(
    vm: SearchViewModel,
    onOpen: (MediaItem) -> Unit,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val focus = remember { FocusRequester() }
    // Teclado só ao entrar com o campo vazio; voltando de um resultado, a lista fica visível.
    LaunchedEffect(Unit) { if (state.query.isEmpty()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(SxIcons.Back, "Voltar", tint = MaterialTheme.colorScheme.onBackground) }
            AdaptiveSearchField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                placeholder = "Filmes, séries e canais",
                modifier = Modifier.weight(1f),
                inputModifier = Modifier.focusRequester(focus),
            )
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AdaptiveChipButton("Tudo", state.selectedKind == null, { vm.selectKind(null) }) }
            items(Sections) { (kind, label) -> AdaptiveChipButton(label, state.selectedKind == kind, { vm.selectKind(kind) }) }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.query.trim().length < 2 -> AdaptiveMessage("Digite pelo menos 2 letras. Não precisa de acentos.")
                state.visibleResults.isEmpty() ->
                    AdaptiveMessage(if (state.searching) "Buscando…" else "Nada encontrado para “${state.query.trim()}”.")
                state.selectedKind == null -> {
                    val groups = remember(state.allResults) { state.allResults.groupBy { it.kind } }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        Sections.forEach { (kind, label) ->
                            val results = groups[kind].orEmpty()
                            if (results.isNotEmpty()) item(key = kind) { ResultRow(label, results, onOpen) { vm.selectKind(kind) } }
                        }
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.visibleResults, key = { it.key }) { item ->
                        AdaptiveMediaCard(item.title, item.iconUrl, item.kind, onClick = { onOpen(item) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(label: String, results: List<MediaItem>, onOpen: (MediaItem) -> Unit, onSeeAll: () -> Unit) {
    Column {
        AdaptiveSectionHeader("$label (${results.size})", Modifier.padding(horizontal = 16.dp), onSeeAll)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(results, key = { it.key }) { item ->
                AdaptiveMediaCard(item.title, item.iconUrl, item.kind, onClick = { onOpen(item) }, modifier = Modifier.width(112.dp))
            }
        }
    }
}
