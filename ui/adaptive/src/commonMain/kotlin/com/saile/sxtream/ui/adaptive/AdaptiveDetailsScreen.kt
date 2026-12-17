package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.details.DetailsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveDetailsScreen(
    vm: DetailsViewModel,
    onPlayMovie: (Movie, Long) -> Unit,
    onPlayEpisode: (Series, Episode, Episode?, Long) -> Unit,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val movie = state.movie
    val series = state.series

    val title = movie?.title ?: series?.title.orEmpty()
    val poster = movie?.iconUrl ?: series?.iconUrl.orEmpty()
    val plot = state.movieDetails?.plot?.ifBlank { null }
        ?: state.seriesDetails?.plot?.ifBlank { null }
        ?: series?.plot.orEmpty()
    val meta = buildList {
        val year = state.movieDetails?.year?.ifBlank { movie?.year.orEmpty() } ?: series?.year.orEmpty()
        if (year.isNotBlank()) add(year)
        val genre = state.movieDetails?.genre ?: state.seriesDetails?.genre.orEmpty()
        if (genre.isNotBlank()) add(genre)
        val rating = state.movieDetails?.rating?.takeIf { it > 0.0 }
            ?: state.seriesDetails?.rating?.takeIf { it > 0.0 }
            ?: movie?.rating?.takeIf { it > 0.0 }
            ?: series?.rating?.takeIf { it > 0.0 }
        if (rating != null) add("★ ${(rating * 10).toInt() / 10.0}")
    }.joinToString(" · ")

    AdaptiveBackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "details_header") {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                AdaptivePoster(
                    url = poster,
                    title = title,
                    modifier = Modifier.width(120.dp).height(174.dp),
                    cornerRadius = 12.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    if (meta.isNotBlank()) {
                        Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (movie != null) {
                            if (state.resumeMs > 0L) {
                                Button(onClick = { onPlayMovie(movie, state.resumeMs) }) { Text("Retomar") }
                                OutlinedButton(onClick = { onPlayMovie(movie, 0L) }) { Text("Do início") }
                            } else {
                                Button(onClick = { onPlayMovie(movie, 0L) }) { Text("Assistir") }
                            }
                        }
                        OutlinedButton(onClick = vm::toggleFavorite) {
                            Text(if (state.isFavorite) "★ Favorito" else "☆ Favoritar")
                        }
                        OutlinedButton(onClick = onBack) { Text("Voltar") }
                    }
                }
            }
        }

        if (plot.isNotBlank()) {
            item(key = "details_plot") {
                Text(plot, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (series != null && state.seasons.isNotEmpty()) {
            item(key = "details_seasons") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.seasons, key = { "season_$it" }) { s ->
                        AdaptiveChipButton(
                            label = "Temporada $s",
                            selected = state.selectedSeason == s,
                            onClick = { vm.selectSeason(s) },
                        )
                    }
                }
            }

            items(state.currentEpisodes, key = { it.key }) { ep ->
                val prog = state.episodeProgress[ep.id]
                val resumeMs = if (prog != null && !prog.completed) prog.positionMs else 0L
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayEpisode(series, ep, vm.findNextEpisode(ep), resumeMs) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "T${ep.season} E${ep.number} · ${ep.title}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            if (ep.plot.isNotBlank()) {
                                Text(
                                    text = ep.plot,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (prog != null) {
                            Text(
                                text = if (prog.completed) "Assistido" else "Em andamento",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
