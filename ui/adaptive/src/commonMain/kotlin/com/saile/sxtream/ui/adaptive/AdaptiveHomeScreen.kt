package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.home.HomeViewModel
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.launch

@Composable
fun AdaptiveHomeScreen(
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

    if (state.loading && state.shelves.isEmpty() && state.featured.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Carregando catálogo...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    if (state.error != null && state.shelves.isEmpty() && state.featured.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(state.error.orEmpty(), color = SlatePalette.Danger)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { scope.launch { vm.load(true) } }) { Text("Tentar novamente") }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "home_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Catálogo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                OutlinedButton(
                    onClick = { scope.launch { vm.load(true) } },
                    enabled = !state.loading,
                ) {
                    Text(if (state.loading) "Atualizando..." else "Atualizar")
                }
            }
        }

        if (state.featured.isNotEmpty()) {
            item(key = "row_featured") {
                AdaptiveSectionHeader("Destaques")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.featured, key = { "feat_${it.key}" }) { item ->
                        AdaptiveMediaCard(
                            item = item,
                            cardWidth = 148.dp,
                            posterHeight = 196.dp,
                            onClick = {
                                when (item) {
                                    is LiveChannel -> onOpenLive(item, state.allLiveChannels)
                                    is Movie -> onOpenMovie(item)
                                    is Series -> onOpenSeries(item)
                                }
                            },
                        )
                    }
                }
            }
        }

        if (state.gamesOfDay.isNotEmpty()) {
            item(key = "row_games") {
                AdaptiveSectionHeader("Jogos do Dia")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.gamesOfDay, key = { "game_${it.channel.id}" }) { g ->
                        Card(
                            modifier = Modifier
                                .width(240.dp)
                                .clickable { onOpenLive(g.channel, state.allLiveChannels) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = g.game.championship.ifBlank { "Ao vivo" },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (g.game.hour.isNotBlank()) {
                                        Text(
                                            text = g.game.hour,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Text(
                                    text = "${g.game.homeTeam} x ${g.game.awayTeam}",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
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

        if (state.continueWatching.isNotEmpty()) {
            item(key = "row_continue") {
                AdaptiveSectionHeader("Continuar assistindo")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.continueWatching, key = { "cw_${it.itemKey}" }) { prog ->
                        val frac = if (prog.durationMs > 0L) (prog.positionMs.toFloat() / prog.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        Card(
                            modifier = Modifier
                                .width(164.dp)
                                .clickable {
                                    when (val resolved = vm.resolveMediaItem(prog.kind, prog.itemId)) {
                                        is Movie -> onOpenMovie(resolved)
                                        is Series -> onOpenSeries(resolved)
                                        is LiveChannel -> onOpenLive(resolved, state.allLiveChannels)
                                        null -> Unit
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                AdaptivePoster(
                                    url = prog.iconUrl,
                                    title = prog.title,
                                    modifier = Modifier.fillMaxWidth().height(104.dp),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = prog.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                prog.episode?.let { ep ->
                                    Text(
                                        text = "T${ep.season} E${ep.number}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth().height(4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.favorites.isNotEmpty()) {
            item(key = "row_favorites") {
                AdaptiveSectionHeader("Favoritos")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.favorites, key = { "fav_${it.itemKey}" }) { fav ->
                        Card(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable {
                                    when (val resolved = vm.resolveMediaItem(fav.kind, fav.itemId)) {
                                        is Movie -> onOpenMovie(resolved)
                                        is Series -> onOpenSeries(resolved)
                                        is LiveChannel -> onOpenLive(resolved, state.allLiveChannels)
                                        null -> Unit
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                AdaptivePoster(
                                    url = fav.iconUrl,
                                    title = fav.title,
                                    modifier = Modifier.fillMaxWidth().height(160.dp),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = fav.title,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        items(state.shelves, key = { it.id }) { shelf ->
            Column {
                AdaptiveSectionHeader(shelf.title)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(shelf.items, key = { "${shelf.id}_${it.key}" }) { item ->
                        AdaptiveMediaCard(
                            item = item,
                            onClick = {
                                when (item) {
                                    is LiveChannel -> onOpenLive(item, state.allLiveChannels)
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
}
