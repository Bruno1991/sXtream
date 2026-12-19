package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.feature.live.LiveViewModel
import com.saile.sxtream.feature.movies.MoviesViewModel
import com.saile.sxtream.feature.series.SeriesViewModel
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.launch

@Composable
fun AdaptiveLiveScreen(
    vm: LiveViewModel,
    windowSize: AdaptiveWindowSize,
    onPlayChannel: (LiveChannel, List<LiveChannel>) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Barra de controles + EPG ao vivo
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val now = state.focusedEpg.current
                val next = state.focusedEpg.next
                Text(
                    text = now?.title?.let { "Agora: $it" } ?: "Canais ao vivo (${state.visibleItems.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (next != null) {
                    Text(
                        text = "A seguir: ${next.title}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdaptiveChipButton(
                        label = if (state.layoutMode == ViewMode.GRID) "Lista" else "Grade",
                        selected = false,
                        onClick = vm::toggleLayout,
                    )
                    AdaptiveChipButton(
                        label = adaptiveSortLabel(state.sortOrder),
                        selected = false,
                        onClick = { vm.setSortOrder(nextAdaptiveSort(state.sortOrder)) },
                    )
                    AdaptiveChipButton(
                        label = "Atualizar",
                        selected = false,
                        onClick = { scope.launch { vm.load(true) } },
                    )
                }
            }
        }

        if (windowSize == AdaptiveWindowSize.COMPACT) {
            AdaptiveCategoryChipsRow(
                categories = state.categories,
                selectedId = state.selectedCategoryId,
                onSelect = vm::selectCategory,
            )
            AdaptiveLiveContent(
                items = state.visibleItems,
                layoutMode = state.layoutMode,
                favoriteKeys = state.favoriteKeys,
                isLocked = vm::isChannelLocked,
                onToggleFavorite = vm::toggleFavorite,
                onPlay = { ch ->
                    scope.launch { vm.onFocusChannel(ch) }
                    onPlayChannel(ch, state.visibleItems)
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AdaptiveCategoryRail(
                    categories = state.categories,
                    selectedId = state.selectedCategoryId,
                    onSelect = vm::selectCategory,
                    modifier = Modifier.width(220.dp).fillMaxHeight(),
                )
                AdaptiveLiveContent(
                    items = state.visibleItems,
                    layoutMode = state.layoutMode,
                    favoriteKeys = state.favoriteKeys,
                    isLocked = vm::isChannelLocked,
                    onToggleFavorite = vm::toggleFavorite,
                    onPlay = { ch ->
                        scope.launch { vm.onFocusChannel(ch) }
                        onPlayChannel(ch, state.visibleItems)
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun AdaptiveLiveContent(
    items: List<LiveChannel>,
    layoutMode: ViewMode,
    favoriteKeys: Set<String>,
    isLocked: (LiveChannel) -> Boolean,
    onToggleFavorite: (LiveChannel) -> Unit,
    onPlay: (LiveChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (layoutMode == ViewMode.LIST) {
        LazyColumn(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(items, key = { it.key }) { ch ->
                val locked = isLocked(ch)
                val fav = ch.key in favoriteKeys
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { if (!locked) onPlay(ch) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AdaptivePoster(
                            url = ch.iconUrl,
                            title = ch.title,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 8.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (ch.num > 0) "${ch.num} · ${ch.title}" else ch.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (locked) {
                                Text("Bloqueado pelo controle parental", color = SlatePalette.Danger, fontSize = 12.sp)
                            } else if (ch.quality.name != "NONE") {
                                Text(ch.quality.name.replace("_", " "), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                        AdaptiveChipButton(
                            label = if (fav) "★" else "☆",
                            selected = fav,
                            onClick = { onToggleFavorite(ch) },
                        )
                    }
                }
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 136.dp),
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(items, key = { it.key }) { ch ->
                val locked = isLocked(ch)
                AdaptiveMediaCard(
                    item = ch,
                    onClick = { if (!locked) onPlay(ch) },
                )
            }
        }
    }
}

@Composable
fun AdaptiveMoviesScreen(
    vm: MoviesViewModel,
    windowSize: AdaptiveWindowSize,
    onOpenMovie: (Movie) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }

    AdaptiveCatalogScaffold(
        title = "Filmes (${state.visibleItems.size})",
        windowSize = windowSize,
        categories = state.categories,
        selectedCategoryId = state.selectedCategoryId,
        layoutMode = state.layoutMode,
        sortOrder = state.sortOrder,
        onSelectCategory = vm::selectCategory,
        onToggleLayout = vm::toggleLayout,
        onCycleSort = { vm.setSortOrder(nextAdaptiveSort(state.sortOrder)) },
        onRefresh = { scope.launch { vm.load(true) } },
        items = state.visibleItems,
        onItemClick = onOpenMovie,
    )
}

@Composable
fun AdaptiveSeriesScreen(
    vm: SeriesViewModel,
    windowSize: AdaptiveWindowSize,
    onOpenSeries: (Series) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }

    AdaptiveCatalogScaffold(
        title = "Séries (${state.visibleItems.size})",
        windowSize = windowSize,
        categories = state.categories,
        selectedCategoryId = state.selectedCategoryId,
        layoutMode = state.layoutMode,
        sortOrder = state.sortOrder,
        onSelectCategory = vm::selectCategory,
        onToggleLayout = vm::toggleLayout,
        onCycleSort = { vm.setSortOrder(nextAdaptiveSort(state.sortOrder)) },
        onRefresh = { scope.launch { vm.load(true) } },
        items = state.visibleItems,
        onItemClick = onOpenSeries,
    )
}

@Composable
fun AdaptiveFavoritesScreen(
    favorites: List<Favorite>,
    onOpenFavorite: (Favorite) -> Unit,
) {
    if (favorites.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Nenhum favorito salvo neste perfil.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 132.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(favorites, key = { it.itemKey }) { fav ->
            Card(
                modifier = Modifier.clickable { onOpenFavorite(fav) },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    AdaptivePoster(
                        url = fav.iconUrl,
                        title = fav.title,
                        modifier = Modifier.fillMaxWidth().height(166.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = fav.title,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun <T : MediaItem> AdaptiveCatalogScaffold(
    title: String,
    windowSize: AdaptiveWindowSize,
    categories: List<Category>,
    selectedCategoryId: String?,
    layoutMode: ViewMode,
    sortOrder: SortOrder,
    onSelectCategory: (String?) -> Unit,
    onToggleLayout: () -> Unit,
    onCycleSort: () -> Unit,
    onRefresh: () -> Unit,
    items: List<T>,
    onItemClick: (T) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AdaptiveChipButton(label = if (layoutMode == ViewMode.GRID) "Lista" else "Grade", selected = false, onClick = onToggleLayout)
                AdaptiveChipButton(label = adaptiveSortLabel(sortOrder), selected = false, onClick = onCycleSort)
                AdaptiveChipButton(label = "Atualizar", selected = false, onClick = onRefresh)
            }
        }

        if (windowSize == AdaptiveWindowSize.COMPACT) {
            AdaptiveCategoryChipsRow(categories, selectedCategoryId, onSelectCategory)
            AdaptiveCatalogItems(items, layoutMode, onItemClick, Modifier.weight(1f))
        } else {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AdaptiveCategoryRail(categories, selectedCategoryId, onSelectCategory, Modifier.width(220.dp).fillMaxHeight())
                AdaptiveCatalogItems(items, layoutMode, onItemClick, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun <T : MediaItem> AdaptiveCatalogItems(
    items: List<T>,
    layoutMode: ViewMode,
    onItemClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (layoutMode == ViewMode.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 132.dp),
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(items, key = { it.key }) { item ->
                AdaptiveMediaCard(item = item, onClick = { onItemClick(item) })
            }
        }
    } else {
        LazyColumn(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(items, key = { it.key }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onItemClick(item) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AdaptivePoster(
                            url = item.iconUrl,
                            title = item.title,
                            modifier = Modifier.size(width = 48.dp, height = 68.dp),
                            cornerRadius = 8.dp,
                        )
                        Text(
                            text = item.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveCategoryChipsRow(
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "cat_all") {
            AdaptiveChipButton(label = "Todos", selected = selectedId == null, onClick = { onSelect(null) })
        }
        items(categories, key = { "cat_${it.id}" }) { cat ->
            AdaptiveChipButton(label = cat.title, selected = selectedId == cat.id, onClick = { onSelect(cat.id) })
        }
    }
}

@Composable
private fun AdaptiveCategoryRail(
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item(key = "cat_all") {
            AdaptiveChipButton(
                label = "Todos",
                selected = selectedId == null,
                onClick = { onSelect(null) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        items(categories, key = { "cat_${it.id}" }) { cat ->
            AdaptiveChipButton(
                label = cat.title,
                selected = selectedId == cat.id,
                onClick = { onSelect(cat.id) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun adaptiveSortLabel(order: SortOrder): String = when (order) {
    SortOrder.PANEL -> "Painel"
    SortOrder.NAME -> "A–Z"
    SortOrder.RECENT -> "Recentes"
}

private fun nextAdaptiveSort(order: SortOrder): SortOrder {
    val list = SortOrder.entries
    return list[(list.indexOf(order) + 1) % list.size]
}
