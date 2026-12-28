package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.feature.live.LiveUiState
import com.saile.sxtream.feature.live.LiveViewModel
import com.saile.sxtream.feature.onboarding.CategoryGridState
import com.saile.sxtream.feature.onboarding.CategoryGridViewModel
import com.saile.sxtream.feature.onboarding.MY_LIST_CATEGORY
import com.saile.sxtream.ui.design.SxColors
import com.saile.sxtream.ui.design.SxIcons
import kotlinx.coroutines.launch

private val ListPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp)
private val ItemSpacing = Arrangement.spacedBy(10.dp)

/** Canais: lista inteira em memória, com filtro por categoria e texto na própria tela. */
@Composable
fun AdaptiveLiveScreen(
    vm: LiveViewModel,
    windowSize: AdaptiveWindowSize,
    onPlayChannel: (LiveChannel, List<LiveChannel>) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load()
        vm.keepUpdated()
    }
    LaunchedEffect(Unit) { vm.keepGuideUpdated() }

    state.details?.let { details ->
        AdaptiveChannelDialog(
            details = details,
            onPlay = { channel ->
                vm.closeDetails()
                onPlayChannel(channel, state.visibleItems)
            },
            onDismiss = vm::closeDetails,
        )
    }

    CategoryLayout(windowSize, state.categories, state.selectedCategoryId, vm::selectCategory) {
        Column(Modifier.fillMaxSize()) {
            AdaptiveSearchField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                placeholder = "Buscar canal",
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            ListToolbar(
                count = if (state.allItems.isEmpty()) "" else "${state.visibleItems.size} canais",
                sortOrder = state.sortOrder,
                layoutMode = state.layoutMode,
                onSort = vm::setSortOrder,
                onToggleLayout = vm::toggleLayout,
            )
            val error = state.error
            when {
                state.loading && state.allItems.isEmpty() -> RowsSkeleton()
                error != null && state.allItems.isEmpty() ->
                    AdaptiveMessage(error, actionLabel = "Tentar novamente") { scope.launch { vm.load(true) } }
                state.visibleItems.isEmpty() -> AdaptiveMessage(
                    if (state.selectedCategoryId == MY_LIST_CATEGORY && state.query.isBlank()) {
                        "Toque na estrela de um canal para guardá-lo aqui."
                    } else {
                        "Nenhum canal encontrado."
                    },
                )
                else -> key(state.selectedCategoryId) {
                    LiveItems(state, vm::toggleFavorite, vm::openDetails) { onPlayChannel(it, state.visibleItems) }
                }
            }
        }
    }
}

@Composable
private fun LiveItems(
    state: LiveUiState,
    onToggleFavorite: (LiveChannel) -> Unit,
    onDetails: (LiveChannel) -> Unit,
    onPlay: (LiveChannel) -> Unit,
) {
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var lastQuery by rememberSaveable { mutableStateOf(state.query) }
    // Texto novo começa do topo; voltar do player mantém a posição.
    LaunchedEffect(state.query) {
        if (state.query != lastQuery) {
            lastQuery = state.query
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }

    if (state.layoutMode == ViewMode.LIST) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = ListPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.visibleItems, key = { it.key }, contentType = { "canal" }) { channel ->
                LiveRow(
                    channel = channel,
                    favorite = channel.key in state.favoriteKeys,
                    locked = channel.key in state.lockedKeys,
                    nowNext = state.guide[channel.key],
                    onToggleFavorite = { onToggleFavorite(channel) },
                    onDetails = { onDetails(channel) },
                    onClick = { onPlay(channel) },
                )
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = ListPadding,
            horizontalArrangement = ItemSpacing,
            verticalArrangement = ItemSpacing,
        ) {
            items(state.visibleItems, key = { it.key }, contentType = { "canal" }) { channel ->
                AdaptiveMediaCard(
                    title = channel.title,
                    iconUrl = channel.iconUrl,
                    kind = channel.kind,
                    locked = channel.key in state.lockedKeys,
                    onLongClick = { onDetails(channel) },
                    onClick = { onPlay(channel) },
                )
            }
        }
    }
}

@Composable
private fun LiveRow(
    channel: LiveChannel,
    favorite: Boolean,
    locked: Boolean,
    nowNext: EpgNowNext?,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit,
    onClick: () -> Unit,
) {
    val detail = when {
        locked -> "Pede o PIN parental"
        else -> nowNext?.current?.title ?: listOfNotNull(
            if (channel.num > 0) "Canal ${channel.num}" else null,
            channel.quality.label.ifEmpty { null },
        ).joinToString(" · ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onLongClickLabel = "Programação e qualidade", onLongClick = onDetails, onClick = onClick)
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AdaptivePoster(channel.iconUrl, channel.title, Modifier.size(48.dp), contentScale = ContentScale.Fit)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TitleAndDetail(channel.title, detail, Modifier.fillMaxWidth())
            if (!locked && nowNext?.current != null) AdaptiveProgressBar(nowNext.progress)
        }
        IconButton(onClick = onDetails) {
            Icon(SxIcons.More, "Programação e qualidade de ${channel.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (locked) {
            Icon(SxIcons.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        } else {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) SxIcons.StarFilled else SxIcons.Star,
                    if (favorite) "Tirar ${channel.title} da minha lista" else "Pôr ${channel.title} na minha lista",
                    tint = if (favorite) SxColors.Star else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Filmes ou séries: só os títulos da categoria aberta são lidos do banco. */
@Composable
fun <T : MediaItem> AdaptiveCatalogScreen(
    vm: CategoryGridViewModel<T>,
    windowSize: AdaptiveWindowSize,
    onOpen: (T) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load()
        vm.keepUpdated()
    }

    CategoryLayout(windowSize, state.categories, state.selectedCategoryId, vm::selectCategory) {
        Column(Modifier.fillMaxSize()) {
            ListToolbar(
                count = if (state.visibleItems.isEmpty()) "" else "${state.visibleItems.size} títulos",
                sortOrder = state.sortOrder,
                layoutMode = state.layoutMode,
                onSort = vm::setSortOrder,
                onToggleLayout = vm::toggleLayout,
            )
            val error = state.error
            val columns = if (windowSize == AdaptiveWindowSize.COMPACT) GridCells.Fixed(3) else GridCells.Adaptive(140.dp)
            when {
                state.itemsLoading || (state.loading && state.visibleItems.isEmpty()) -> GridSkeleton(columns)
                error != null && state.visibleItems.isEmpty() ->
                    AdaptiveMessage(error, actionLabel = "Tentar novamente") { scope.launch { vm.load(true) } }
                state.visibleItems.isEmpty() -> AdaptiveMessage(
                    if (state.selectedCategoryId == MY_LIST_CATEGORY) {
                        "Sua lista está vazia. Abra um título e toque em Minha lista."
                    } else {
                        "Nada nesta categoria."
                    },
                )
                else -> key(state.selectedCategoryId) { CatalogItems(state, columns, onOpen, vm::loadMore) }
            }
        }
    }
}

@Composable
private fun <T : MediaItem> CatalogItems(
    state: CategoryGridState<T>,
    columns: GridCells,
    onOpen: (T) -> Unit,
    onLoadMore: () -> Unit,
) {
    if (state.layoutMode == ViewMode.GRID) {
        LazyVerticalGrid(
            columns = columns,
            state = rememberLazyGridState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = ListPadding,
            horizontalArrangement = ItemSpacing,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.visibleItems, key = { it.key }, contentType = { "capa" }) { item ->
                AdaptiveMediaCard(item.title, item.iconUrl, item.kind, onClick = { onOpen(item) })
            }
            if (state.hasMore) {
                item(key = "load_more") {
                    LaunchedEffect(state.visibleItems.size) { onLoadMore() }
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (state.loadingMore) "Carregando mais..." else "Carregar mais",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = ListPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.visibleItems, key = { it.key }, contentType = { "linha" }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onOpen(item) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AdaptivePoster(item.iconUrl, item.title, Modifier.size(width = 46.dp, height = 68.dp), cornerRadius = 8.dp)
                    TitleAndDetail(item.title, "", Modifier.weight(1f))
                }
            }
            if (state.hasMore) {
                item(key = "load_more") {
                    LaunchedEffect(state.visibleItems.size) { onLoadMore() }
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (state.loadingMore) "Carregando mais..." else "Carregar mais",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleAndDetail(title: String, detail: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = if (detail.isEmpty()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail.isNotEmpty()) {
            Text(
                detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Categorias em fita (celular) ou em coluna (telas largas). */
@Composable
private fun CategoryLayout(
    windowSize: AdaptiveWindowSize,
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    content: @Composable () -> Unit,
) {
    val entries: List<Pair<String?, String>> = remember(categories) {
        listOf(MY_LIST_CATEGORY to "★ Minha lista", null to "Todos") + categories.map { it.id to it.title }
    }
    val listState = rememberLazyListState()
    val selectedIndex = remember(entries, selectedId) { entries.indexOfFirst { it.first == selectedId } }
    // Ao abrir (ou vir de "Ver tudo"), a categoria atual aparece na fita.
    LaunchedEffect(selectedIndex, entries.size) {
        val visible = listState.layoutInfo.visibleItemsInfo
        val fullyVisible = visible.any {
            it.index == selectedIndex && it.offset >= 0 && it.offset + it.size <= listState.layoutInfo.viewportEndOffset
        }
        if (selectedIndex >= 0 && !fullyVisible) listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }

    if (windowSize == AdaptiveWindowSize.COMPACT) {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.first.orEmpty() }) { (id, label) ->
                    AdaptiveChipButton(label, selected = id == selectedId, onClick = { onSelect(id) })
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    } else {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.width(220.dp).fillMaxHeight(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.first.orEmpty() }) { (id, label) ->
                    AdaptiveChipButton(label, selected = id == selectedId, onClick = { onSelect(id) }, modifier = Modifier.fillMaxWidth())
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp)) { content() }
        }
    }
}

@Composable
private fun ListToolbar(
    count: String,
    sortOrder: SortOrder,
    layoutMode: ViewMode,
    onSort: (SortOrder) -> Unit,
    onToggleLayout: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(count, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.weight(1f))
        val orders = SortOrder.entries
        TextButton(onClick = { onSort(orders[(sortOrder.ordinal + 1) % orders.size]) }) {
            Text("Ordem: ${sortLabel(sortOrder)}", fontSize = 12.sp)
        }
        IconButton(onClick = onToggleLayout) {
            Icon(
                if (layoutMode == ViewMode.GRID) SxIcons.Rows else SxIcons.Grid,
                if (layoutMode == ViewMode.GRID) "Ver em lista" else "Ver em grade",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

fun sortLabel(order: SortOrder): String = when (order) {
    SortOrder.PANEL -> "Painel"
    SortOrder.NAME -> "A–Z"
    SortOrder.RECENT -> "Recentes"
}

/** Campo de busca em pílula; [modifier] vale para o campo inteiro e [inputModifier] para o texto (foco). */
@Composable
fun AdaptiveSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    inputModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surface)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(SxIcons.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(colors.primary),
            modifier = inputModifier.weight(1f).padding(vertical = 14.dp),
            decorationBox = { field ->
                if (value.isEmpty()) Text(placeholder, color = colors.onSurfaceVariant, fontSize = 15.sp, maxLines = 1)
                field()
            },
        )
        // Espaço sempre reservado: o campo não muda de tamanho ao digitar.
        Box(Modifier.size(48.dp)) {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(SxIcons.Close, "Limpar busca", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun RowsSkeleton() {
    Column(Modifier.padding(horizontal = 14.dp).skeletonPulse(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(8) { AdaptiveSkeleton(Modifier.fillMaxWidth().aspectRatio(6f)) }
    }
}

@Composable
private fun GridSkeleton(columns: GridCells) {
    LazyVerticalGrid(
        columns = columns,
        modifier = Modifier.fillMaxSize().skeletonPulse(),
        contentPadding = ListPadding,
        horizontalArrangement = ItemSpacing,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false,
    ) {
        items(12) { AdaptiveSkeleton(Modifier.aspectRatio(2f / 3f)) }
    }
}
