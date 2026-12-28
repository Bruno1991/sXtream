@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.GameState
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.home.HomeViewModel
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.launch

@Composable
fun TvHomeScreen(
    vm: HomeViewModel,
    onOpenLive: (LiveChannel, List<LiveChannel>) -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onOpenSeries: (Series) -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.load(forceRefresh = false)
        vm.keepUpdated()
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
        if (state.loading && state.shelves.isEmpty() && state.featured.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Carregando catálogo...", color = SlatePalette.Slate100, fontSize = 18.sp)
            }
            return@CompositionLocalProvider
        }

        if (state.error != null && state.shelves.isEmpty() && state.featured.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.error.orEmpty(), color = SlatePalette.Danger, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                TvButton(label = "Tentar novamente", primary = true, onClick = { scope.launch { vm.load(true) } })
            }
            return@CompositionLocalProvider
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dpadRepeatThrottle()
                .focusRestorer(),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Destaques
            if (state.featured.isNotEmpty()) {
                item(key = "row_featured") {
                    TvShelfTitle("Destaques")
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(state.featured, key = { "feat_${it.key}" }) { item ->
                            TvMediaCard(item = item, onClick = {
                                when (item) {
                                    is LiveChannel -> onOpenLive(item, emptyList())
                                    is Movie -> onOpenMovie(item)
                                    is Series -> onOpenSeries(item)
                                }
                            })
                        }
                    }
                }
            }

            // Jogos do Dia
            if (state.gamesOfDay.isNotEmpty()) {
                item(key = "row_games") {
                    TvShelfTitle("Jogos do Dia")
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(state.gamesOfDay, key = { "game_${it.channel.id}" }) { g ->
                            val statusLabel = when (g.state) {
                                GameState.LIVE -> "AO VIVO"
                                GameState.ENDED -> "Encerrado"
                                GameState.UPCOMING -> g.game.hour.ifBlank { "Hoje" }
                            }
                            val statusColor = when (g.state) {
                                GameState.LIVE -> SlatePalette.Success
                                GameState.ENDED -> SlatePalette.Slate500
                                GameState.UPCOMING -> SlatePalette.Slate50
                            }
                            TvCardSurface(onClick = { onOpenLive(g.channel, emptyList()) }) {
                                Column(
                                    modifier = Modifier.width(272.dp).padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = g.game.championship.ifBlank { "Esportes" },
                                            color = SlatePalette.Slate100,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = statusLabel,
                                            color = statusColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = "${g.game.homeTeam} x ${g.game.awayTeam}",
                                        color = SlatePalette.Slate50,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top 10
            if (state.topTen.isNotEmpty()) {
                item(key = "row_top_ten") {
                    TvShelfTitle("Top 10")
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(state.topTen.withIndex().toList(), key = { "tv_top_${it.value.key}" }) { (index, item) ->
                            TvMediaCard(
                                item = item,
                                onClick = {
                                    when (item) {
                                        is LiveChannel -> onOpenLive(item, emptyList())
                                        is Movie -> onOpenMovie(item)
                                        is Series -> onOpenSeries(item)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Continuar assistindo
            if (state.continueWatching.isNotEmpty()) {
                item(key = "row_continue") {
                    TvShelfTitle("Continuar assistindo")
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(state.continueWatching, key = { "cw_${it.itemKey}" }) { prog ->
                            TvCardSurface(onClick = {
                                val resolved = vm.resolveMediaItem(prog.kind, prog.itemId)
                                when (resolved) {
                                    is Movie -> onOpenMovie(resolved)
                                    is Series -> onOpenSeries(resolved)
                                    is LiveChannel -> onOpenLive(resolved, emptyList())
                                    null -> Unit
                                }
                            }) {
                                Column(modifier = Modifier.width(170.dp).padding(10.dp)) {
                                    MediaPosterImage(
                                        url = prog.iconUrl,
                                        title = prog.title,
                                        modifier = Modifier.fillMaxWidth().height(110.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = prog.title,
                                        color = SlatePalette.Slate50,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    prog.episode?.let { ep ->
                                        Text(
                                            text = "T${ep.season} E${ep.number}",
                                            color = SlatePalette.Slate100,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { prog.fraction },
                                        modifier = Modifier.fillMaxWidth().height(4.dp),
                                        color = SlatePalette.Slate50,
                                        trackColor = SlatePalette.Slate700,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Favoritos
            if (state.favorites.isNotEmpty()) {
                item(key = "row_favorites") {
                    TvShelfTitle("Favoritos")
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(state.favorites, key = { "fav_${it.itemKey}" }) { fav ->
                            TvCardSurface(onClick = {
                                val resolved = vm.resolveMediaItem(fav.kind, fav.itemId)
                                when (resolved) {
                                    is Movie -> onOpenMovie(resolved)
                                    is Series -> onOpenSeries(resolved)
                                    is LiveChannel -> onOpenLive(resolved, emptyList())
                                    null -> Unit
                                }
                            }) {
                                Column(modifier = Modifier.width(148.dp).padding(10.dp)) {
                                    MediaPosterImage(
                                        url = fav.iconUrl,
                                        title = fav.title,
                                        modifier = Modifier.fillMaxWidth().height(160.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = fav.title,
                                        color = SlatePalette.Slate50,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Fileiras automáticas por categoria
            items(state.shelves, key = { it.id }) { shelf ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvShelfTitle(shelf.title)
                    LazyRow(
                        modifier = Modifier.focusRestorer(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        items(shelf.items, key = { "${shelf.id}_${it.key}" }) { item ->
                            TvMediaCard(item = item, onClick = {
                                when (item) {
                                    is LiveChannel -> onOpenLive(item, emptyList())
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
}

@Composable
internal fun TvShelfTitle(text: String) {
    Text(
        text = text,
        color = SlatePalette.Slate50,
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
internal fun TvMediaCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(152.dp),
    onLongClick: (() -> Unit)? = null,
) {
    TvCardSurface(onClick = onClick, modifier = modifier, onLongClick = onLongClick) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            MediaPosterImage(
                url = item.iconUrl,
                title = item.title,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.73f),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.title,
                color = SlatePalette.Slate50,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
