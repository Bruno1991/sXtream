@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.details.DetailsViewModel
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette

@Composable
fun TvDetailsScreen(
    vm: DetailsViewModel,
    onPlayMovie: (Movie, Long) -> Unit,
    onPlayEpisode: (Series, Episode, Long) -> Unit,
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
        if (rating != null) add("★ ${String.format("%.1f", rating)}")
    }.joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlatePalette.Slate900)
            .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = SXtreamSpacing.TvSafeVertical),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxWidth()) {
            MediaPosterImage(
                url = poster,
                title = title,
                modifier = Modifier.width(190.dp).height(270.dp),
                cornerRadius = 14.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = title, color = SlatePalette.Slate50, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                if (meta.isNotBlank()) {
                    Text(text = meta, color = SlatePalette.Slate100, fontSize = 14.sp)
                }
                if (plot.isNotBlank()) {
                    Text(
                        text = plot,
                        color = SlatePalette.Slate100,
                        fontSize = 15.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (movie != null) {
                        if (state.resumeMs > 0L) {
                            TvButton(label = "Retomar", primary = true, modifier = Modifier.initialFocus(), onClick = { onPlayMovie(movie, state.resumeMs) })
                            TvButton(label = "Do início", onClick = { onPlayMovie(movie, 0L) })
                        } else {
                            TvButton(label = "Assistir", primary = true, modifier = Modifier.initialFocus(), onClick = { onPlayMovie(movie, 0L) })
                        }
                    }
                    TvButton(
                        label = if (state.isFavorite) "Remover favorito" else "Favoritar",
                        modifier = Modifier.initialFocus(series != null),
                        selected = state.isFavorite,
                        onClick = vm::toggleFavorite,
                    )
                    TvButton(label = "Voltar", onClick = onBack)
                }
            }
        }

        if (series != null) {
            if (state.seasons.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.seasons, key = { "season_$it" }) { s ->
                        TvButton(
                            label = "Temporada $s",
                            selected = state.selectedSeason == s,
                            onClick = { vm.selectSeason(s) },
                        )
                    }
                }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
                LazyColumn(
                    modifier = Modifier.weight(1f).dpadRepeatThrottle().focusRestorer(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(state.currentEpisodes, key = { it.key }) { ep ->
                        val prog = state.episodeProgress[ep.id]
                        TvCardSurface(
                            onClick = { onPlayEpisode(series, ep, prog?.resumeMs ?: 0L) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "T${ep.season} E${ep.number} · ${ep.title}",
                                        color = SlatePalette.Slate50,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (ep.plot.isNotBlank()) {
                                        Text(
                                            text = ep.plot,
                                            color = SlatePalette.Slate100,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (prog != null) {
                                    Text(
                                        text = if (prog.completed) "Assistido" else "Em andamento",
                                        color = SlatePalette.Slate100,
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .background(SlatePalette.Slate700, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
