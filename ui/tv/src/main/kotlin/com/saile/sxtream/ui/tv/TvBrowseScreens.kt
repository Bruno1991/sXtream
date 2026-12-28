@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.LiveChannel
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
fun TvLiveScreen(
    vm: LiveViewModel,
    onPlayChannel: (LiveChannel, List<LiveChannel>) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }
    LaunchedEffect(Unit) { vm.keepGuideUpdated() }

    state.details?.let { details ->
        TvChannelDialog(
            details = details,
            favorite = details.channel.key in state.favoriteKeys,
            onPlay = { channel ->
                vm.closeDetails()
                onPlayChannel(channel, state.visibleItems)
            },
            onToggleFavorite = { vm.toggleFavorite(details.channel) },
            onDismiss = vm::closeDetails,
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Barra de controles + EPG ao vivo do canal focado
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlatePalette.Slate800, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val now = state.focusedEpg.current
                val next = state.focusedEpg.next
                Text(
                    text = now?.title?.let { "Agora: $it" } ?: "Canais ao vivo (${state.visibleItems.size})",
                    color = SlatePalette.Slate50,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.visibleItems.isNotEmpty() || next != null) {
                    Text(
                        text = next?.let { "A seguir: ${it.title}" } ?: "Segure OK no canal: programação e qualidade",
                        color = SlatePalette.Slate100,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton(
                    label = if (state.layoutMode == ViewMode.GRID) "Lista" else "Grade",
                    onClick = vm::toggleLayout,
                )
                TvButton(
                    label = sortLabel(state.sortOrder),
                    onClick = { vm.setSortOrder(nextSort(state.sortOrder)) },
                )
                TvButton(
                    label = "Atualizar",
                    onClick = { scope.launch { vm.load(true) } },
                )
            }
        }

        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvCategoryRail(
                categories = state.categories,
                selectedId = state.selectedCategoryId,
                onSelect = vm::selectCategory,
                modifier = Modifier.width(230.dp).fillMaxHeight(),
            )

            CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
                if (state.layoutMode == ViewMode.LIST) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight().dpadRepeatThrottle().focusRestorer(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(state.visibleItems, key = { it.key }) { ch ->
                            val locked = ch.key in state.lockedKeys
                            val fav = ch.key in state.favoriteKeys
                            TvCardSurface(
                                onClick = { onPlayChannel(ch, state.visibleItems) },
                                onLongClick = { vm.openDetails(ch) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { if (it.isFocused) scope.launch { vm.onFocusChannel(ch) } },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    MediaPosterImage(
                                        url = ch.iconUrl,
                                        title = ch.title,
                                        modifier = Modifier.size(56.dp),
                                        cornerRadius = 8.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (ch.num > 0) "${ch.num} · ${ch.title}" else ch.title,
                                            color = SlatePalette.Slate50,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (locked) {
                                            Text("Pede o PIN parental", color = SlatePalette.Danger, fontSize = 12.sp)
                                        } else {
                                            val detail = state.guide[ch.key]?.current?.title ?: ch.quality.label
                                            if (detail.isNotEmpty()) {
                                                Text(
                                                    detail,
                                                    color = SlatePalette.Slate100,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    if (fav) {
                                        Text("★", color = SlatePalette.Slate50, fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 132.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight().dpadRepeatThrottle().focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(state.visibleItems, key = { it.key }) { ch ->
                            TvMediaCard(
                                item = ch,
                                onClick = { onPlayChannel(ch, state.visibleItems) },
                                onLongClick = { vm.openDetails(ch) },
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) scope.launch { vm.onFocusChannel(ch) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TvMoviesScreen(
    vm: MoviesViewModel,
    onOpenMovie: (Movie) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }

    TvCatalogScaffold(
        title = "Filmes (${state.visibleItems.size}${if (state.hasMore) "+" else ""})",
        categories = state.categories,
        selectedCategoryId = state.selectedCategoryId,
        layoutMode = state.layoutMode,
        sortOrder = state.sortOrder,
        onSelectCategory = vm::selectCategory,
        onToggleLayout = vm::toggleLayout,
        onCycleSort = { vm.setSortOrder(nextSort(state.sortOrder)) },
        onRefresh = { scope.launch { vm.load(true) } },
        items = state.visibleItems,
        hasMore = state.hasMore,
        loadingMore = state.loadingMore,
        onLoadMore = vm::loadMore,
        onItemClick = onOpenMovie,
    )
}

@Composable
fun TvSeriesScreen(
    vm: SeriesViewModel,
    onOpenSeries: (Series) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load(false)
        vm.keepUpdated()
    }

    TvCatalogScaffold(
        title = "Séries (${state.visibleItems.size}${if (state.hasMore) "+" else ""})",
        categories = state.categories,
        selectedCategoryId = state.selectedCategoryId,
        layoutMode = state.layoutMode,
        sortOrder = state.sortOrder,
        onSelectCategory = vm::selectCategory,
        onToggleLayout = vm::toggleLayout,
        onCycleSort = { vm.setSortOrder(nextSort(state.sortOrder)) },
        onRefresh = { scope.launch { vm.load(true) } },
        items = state.visibleItems,
        hasMore = state.hasMore,
        loadingMore = state.loadingMore,
        onLoadMore = vm::loadMore,
        onItemClick = onOpenSeries,
    )
}

@Composable
fun TvFavoritesScreen(
    favorites: List<Favorite>,
    onOpenFavorite: (Favorite) -> Unit,
) {
    if (favorites.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Nenhum favorito salvo neste perfil.", color = SlatePalette.Slate100, fontSize = 18.sp)
        }
        return
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            modifier = Modifier.fillMaxSize().dpadRepeatThrottle().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
        ) {
            items(favorites, key = { it.itemKey }) { fav ->
                TvCardSurface(onClick = { onOpenFavorite(fav) }) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        MediaPosterImage(
                            url = fav.iconUrl,
                            title = fav.title,
                            modifier = Modifier.fillMaxWidth().height(176.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = fav.title,
                            color = SlatePalette.Slate50,
                            fontSize = 14.sp,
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
private fun <T : com.saile.sxtream.core.model.MediaItem> TvCatalogScaffold(
    title: String,
    categories: List<Category>,
    selectedCategoryId: String?,
    layoutMode: ViewMode,
    sortOrder: SortOrder,
    onSelectCategory: (String?) -> Unit,
    onToggleLayout: () -> Unit,
    onCycleSort: () -> Unit,
    onRefresh: () -> Unit,
    items: List<T>,
    hasMore: Boolean = false,
    loadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onItemClick: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlatePalette.Slate800, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = SlatePalette.Slate50, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton(label = if (layoutMode == ViewMode.GRID) "Lista" else "Grade", onClick = onToggleLayout)
                TvButton(label = sortLabel(sortOrder), onClick = onCycleSort)
                TvButton(label = "Atualizar", onClick = onRefresh)
            }
        }

        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvCategoryRail(
                categories = categories,
                selectedId = selectedCategoryId,
                onSelect = onSelectCategory,
                modifier = Modifier.width(230.dp).fillMaxHeight(),
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
                if (layoutMode == ViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 132.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight().dpadRepeatThrottle().focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(items, key = { it.key }) { item ->
                            TvMediaCard(item = item, modifier = Modifier.fillMaxWidth(), onClick = { onItemClick(item) })
                        }
                        if (hasMore) {
                            item(key = "tv_load_more") {
                                TvButton(
                                    label = if (loadingMore) "Carregando..." else "Carregar mais",
                                    enabled = !loadingMore,
                                    onClick = onLoadMore,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight().dpadRepeatThrottle().focusRestorer(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(items, key = { it.key }) { item ->
                            TvCardSurface(onClick = { onItemClick(item) }, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    MediaPosterImage(
                                        url = item.iconUrl,
                                        title = item.title,
                                        modifier = Modifier.size(width = 52.dp, height = 72.dp),
                                        cornerRadius = 8.dp,
                                    )
                                    Text(
                                        text = item.title,
                                        color = SlatePalette.Slate50,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (hasMore) {
                            item(key = "tv_load_more_list") {
                                TvButton(
                                    label = if (loadingMore) "Carregando..." else "Carregar mais",
                                    enabled = !loadingMore,
                                    onClick = onLoadMore,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvCategoryRail(
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
        LazyColumn(
            modifier = modifier.dpadRepeatThrottle().focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            item(key = "cat_all") {
                TvCardSurface(
                    onClick = { onSelect(null) },
                    selected = selectedId == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Todos",
                        color = SlatePalette.Slate50,
                        fontSize = 15.sp,
                        fontWeight = if (selectedId == null) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
            items(categories, key = { "cat_${it.id}" }) { cat ->
                TvCardSurface(
                    onClick = { onSelect(cat.id) },
                    selected = selectedId == cat.id,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = cat.title,
                        color = SlatePalette.Slate50,
                        fontSize = 15.sp,
                        fontWeight = if (selectedId == cat.id) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

private fun sortLabel(order: SortOrder): String = when (order) {
    SortOrder.PANEL -> "Ordem: Painel"
    SortOrder.NAME -> "Ordem: A–Z"
    SortOrder.RECENT -> "Ordem: Recentes"
}

private fun nextSort(order: SortOrder): SortOrder {
    val list = SortOrder.entries
    return list[(list.indexOf(order) + 1) % list.size]
}
