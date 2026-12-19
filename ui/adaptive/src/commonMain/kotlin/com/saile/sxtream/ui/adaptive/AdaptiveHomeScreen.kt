package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.GameState
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.xtream.teamInitials
import com.saile.sxtream.feature.home.GameOfDayItem
import com.saile.sxtream.feature.home.HomeBanner
import com.saile.sxtream.feature.home.HomeShelf
import com.saile.sxtream.feature.home.HomeViewModel
import com.saile.sxtream.feature.onboarding.MY_LIST_CATEGORY
import com.saile.sxtream.ui.design.SxColors
import com.saile.sxtream.ui.design.SxIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private val ScreenPadding = 16.dp
private val RowSpacing = Arrangement.spacedBy(10.dp)
private const val BANNER_INTERVAL_MS = 5_000L

@Composable
fun AdaptiveHomeScreen(
    vm: HomeViewModel,
    onOpen: (MediaItem) -> Unit,
    onResume: (PlaybackProgress) -> Unit,
    onSeeAll: (MediaKind, String) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load()
        vm.keepUpdated()
    }

    val error = state.error
    if (error != null && state.isEmpty) {
        AdaptiveMessage(error, actionLabel = "Tentar novamente") { scope.launch { vm.load(true) } }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.banners.isNotEmpty()) {
            item(key = "banners", contentType = "banners") { HomeBanners(state.banners, onOpen) }
        } else if (state.loading) {
            item(key = "banners_loading") {
                AdaptiveSkeleton(
                    Modifier.padding(horizontal = ScreenPadding).skeletonPulse().heightIn(max = 340.dp).fillMaxWidth().aspectRatio(16f / 10f),
                    cornerRadius = 18.dp,
                )
            }
        }

        if (state.gamesOfDay.isNotEmpty()) {
            item(key = "games", contentType = "games") {
                HomeRow("Jogos do dia") {
                    items(state.gamesOfDay, key = { it.channel.key }) { game -> HomeGameCard(game) { onOpen(game.channel) } }
                }
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "continue", contentType = "continue") {
                HomeRow("Continuar assistindo") {
                    items(state.continueWatching, key = { it.itemKey }) { progress ->
                        HomeContinueCard(progress) { onResume(progress) }
                    }
                }
            }
        }

        if (state.favorites.isNotEmpty()) {
            item(key = "favorites", contentType = "shelf") {
                HomeFavorites(state.favorites, onSeeAll) { favorite ->
                    vm.resolveMediaItem(favorite.kind, favorite.itemId)?.let(onOpen)
                }
            }
        }

        items(state.shelves, key = { it.id }, contentType = { "shelf" }) { shelf -> HomeShelfRow(shelf, onOpen, onSeeAll) }

        if (state.loading && state.shelves.isEmpty()) {
            items(3, key = { "shelf_loading_$it" }) {
                Column(Modifier.padding(horizontal = ScreenPadding).skeletonPulse(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdaptiveSkeleton(Modifier.size(width = 150.dp, height = 18.dp), cornerRadius = 6.dp)
                    Row(horizontalArrangement = RowSpacing) {
                        repeat(3) { AdaptiveSkeleton(Modifier.weight(1f).aspectRatio(2f / 3f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeRow(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column {
        AdaptiveSectionHeader(title, Modifier.padding(horizontal = ScreenPadding), onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = ScreenPadding),
            horizontalArrangement = RowSpacing,
            content = content,
        )
    }
}

@Composable
private fun HomeShelfRow(shelf: HomeShelf, onOpen: (MediaItem) -> Unit, onSeeAll: (MediaKind, String) -> Unit) {
    HomeRow(shelf.title, onSeeAll = { onSeeAll(shelf.kind, shelf.categoryId) }) {
        items(shelf.items, key = { it.key }) { item ->
            AdaptiveMediaCard(item.title, item.iconUrl, item.kind, onClick = { onOpen(item) }, modifier = Modifier.width(112.dp))
        }
    }
}

@Composable
private fun HomeFavorites(
    favorites: List<Favorite>,
    onSeeAll: (MediaKind, String) -> Unit,
    onOpen: (Favorite) -> Unit,
) {
    // "Minha lista" é separada por tipo; abre a do favorito mais recente.
    HomeRow("Minha lista", onSeeAll = { onSeeAll(favorites.first().kind, MY_LIST_CATEGORY) }) {
        items(favorites, key = { it.itemKey }) { favorite ->
            AdaptiveMediaCard(
                favorite.title,
                favorite.iconUrl,
                favorite.kind,
                onClick = { onOpen(favorite) },
                modifier = Modifier.width(112.dp),
            )
        }
    }
}

@Composable
private fun HomeBanners(banners: List<HomeBanner>, onOpen: (MediaItem) -> Unit) {
    val pager = rememberPagerState { banners.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(pager.settledPage, dragged, banners.size) {
        if (!dragged && banners.size > 1) {
            delay(BANNER_INTERVAL_MS)
            pager.animateScrollToPage((pager.settledPage + 1) % banners.size)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = ScreenPadding),
            pageSpacing = 10.dp,
            key = { banners.getOrNull(it)?.item?.key ?: it },
        ) { page ->
            banners.getOrNull(page)?.let { HomeBannerPage(it) { onOpen(it.item) } }
        }
        if (banners.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                banners.indices.forEach { index ->
                    val active = index == pager.currentPage
                    Box(
                        Modifier
                            .size(width = if (active) 18.dp else 6.dp, height = 6.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeBannerPage(banner: HomeBanner, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(max = 340.dp)
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        AdaptivePoster(
            url = banner.backdropUrl.ifBlank { banner.item.iconUrl },
            title = banner.item.title,
            modifier = Modifier.matchParentSize(),
            cornerRadius = 0.dp,
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f)),
            ),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = banner.tag.uppercase(),
                color = SxColors.Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = banner.item.title,
                color = Color.White,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (banner.plot.isNotBlank()) {
                Text(
                    text = banner.plot,
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HomeGameCard(item: GameOfDayItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = item.game.championship.ifBlank { "Futebol" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val (label, color) = when (item.state) {
                GameState.LIVE -> "AO VIVO" to SxColors.Live
                GameState.ENDED -> "Encerrado" to MaterialTheme.colorScheme.surfaceVariant
                GameState.UPCOMING -> item.game.hour to MaterialTheme.colorScheme.surfaceVariant
            }
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    color = if (item.state == GameState.LIVE) Color.White else MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            HomeTeam(item.game.homeTeam, Modifier.weight(1f))
            Text("VS", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            HomeTeam(item.game.awayTeam, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HomeTeam(name: String, modifier: Modifier) {
    // Cor estável por time, já que a lista não traz escudo.
    val color = Color.hsl(hue = (name.hashCode() % 360).absoluteValue.toFloat(), saturation = 0.45f, lightness = 0.36f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(42.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Text(teamInitials(name), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            text = name,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeContinueCard(progress: PlaybackProgress, onClick: () -> Unit) {
    val fraction = if (progress.durationMs > 0L) (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f) else 0f
    val minutesLeft = ((progress.durationMs - progress.positionMs) / 60_000L).coerceAtLeast(0L)
    val detail = listOfNotNull(
        progress.episode?.let { "T${it.season} E${it.number}" },
        if (minutesLeft > 0L) "faltam $minutesLeft min" else null,
    ).joinToString(" · ")

    Column(modifier = Modifier.width(188.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            AdaptivePoster(progress.iconUrl, progress.title, Modifier.matchParentSize(), cornerRadius = 0.dp)
            Icon(
                SxIcons.Play,
                "Continuar ${progress.title}",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(9.dp)
                    .size(22.dp),
            )
            AdaptiveProgressBar(fraction, Modifier.align(Alignment.BottomCenter))
        }
        Text(
            text = progress.title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, top = 6.dp),
        )
        Text(
            text = detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
        )
    }
}
