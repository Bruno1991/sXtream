package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.details.DetailsUiState
import com.saile.sxtream.feature.details.DetailsViewModel
import com.saile.sxtream.ui.design.SxColors
import com.saile.sxtream.ui.design.SxIcons

/** Textos da ficha, iguais para filme e série. */
private data class Sheet(
    val backdropUrl: String,
    val meta: String,
    val rating: Double,
    val plot: String,
    val cast: String,
    val director: String,
)

private fun sheetOf(item: MediaItem, state: DetailsUiState): Sheet = when (item) {
    is Movie -> state.movieDetails.let { d ->
        Sheet(
            backdropUrl = d?.backdropUrl.orEmpty(),
            meta = joinMeta(d?.year.orEmpty().ifBlank { item.year }, durationLabel(d?.durationSecs ?: 0), d?.genre.orEmpty()),
            rating = d?.rating?.takeIf { it > 0.0 } ?: item.rating,
            plot = d?.plot.orEmpty(),
            cast = d?.cast.orEmpty(),
            director = d?.director.orEmpty(),
        )
    }
    is Series -> state.seriesDetails.let { d ->
        Sheet(
            backdropUrl = d?.backdropUrl.orEmpty().ifBlank { item.backdropUrl },
            meta = joinMeta(item.year, seasonsLabel(state.seasons.size), d?.genre.orEmpty()),
            rating = d?.rating?.takeIf { it > 0.0 } ?: item.rating,
            plot = d?.plot.orEmpty().ifBlank { item.plot },
            cast = d?.cast.orEmpty(),
            director = d?.director.orEmpty(),
        )
    }
    else -> Sheet("", "", 0.0, "", "", "")
}

private fun joinMeta(vararg parts: String) = parts.filter { it.isNotBlank() }.joinToString(" · ")

private fun seasonsLabel(count: Int) = when (count) {
    0 -> ""
    1 -> "1 temporada"
    else -> "$count temporadas"
}

internal fun durationLabel(seconds: Int): String {
    val minutes = seconds / 60
    return when {
        minutes <= 0 -> ""
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}"
    }
}

@Composable
fun AdaptiveDetailsScreen(
    vm: DetailsViewModel,
    item: MediaItem,
    onPlayMovie: (Movie, Long) -> Unit,
    onPlayEpisode: (Series, Episode, Episode?, Long) -> Unit,
    onBack: () -> Unit,
) {
    val loaded by vm.state.collectAsState()
    // Até a ficha deste título chegar, vale o que a lista já sabia (nunca a ficha aberta antes).
    val state = if ((loaded.movie ?: loaded.series)?.key == item.key) loaded else DetailsUiState(loading = true)
    val sheet = sheetOf(item, state)

    LaunchedEffect(item.key) {
        when (item) {
            is Movie -> vm.openMovie(item)
            is Series -> vm.openSeries(item)
            else -> Unit
        }
    }
    AdaptiveBackHandler(onBack = onBack)

    val playEpisode = { episode: Episode ->
        val progress = state.episodeProgress[episode.id]
        val resumeMs = if (progress != null && !progress.completed) progress.positionMs else 0L
        onPlayEpisode(item as Series, episode, vm.findNextEpisode(episode), resumeMs)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header", contentType = "header") { DetailsHeader(item, sheet) }

            item(key = "actions", contentType = "actions") {
                DetailsActions(
                    state = state,
                    onPlayMovie = { resumeMs -> onPlayMovie(item as Movie, resumeMs) },
                    onPlayEpisode = playEpisode,
                    onToggleFavorite = vm::toggleFavorite,
                )
            }

            item(key = "text", contentType = "text") { DetailsText(sheet, state) }

            if (item is Series) {
                if (state.seasons.size > 1) {
                    item(key = "seasons", contentType = "seasons") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.seasons, key = { it }) { season ->
                                AdaptiveChipButton("Temporada $season", state.selectedSeason == season, { vm.selectSeason(season) })
                            }
                        }
                    }
                }
                items(state.currentEpisodes, key = { it.key }, contentType = { "episode" }) { episode ->
                    EpisodeRow(episode, item.iconUrl, state.episodeProgress[episode.id]) { playEpisode(episode) }
                }
            }
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier.statusBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape),
        ) { Icon(SxIcons.Back, "Voltar", tint = Color.White) }
    }
}

@Composable
private fun DetailsHeader(item: MediaItem, sheet: Sheet) {
    val background = MaterialTheme.colorScheme.background
    Box {
        Box(Modifier.heightIn(max = 380.dp).fillMaxWidth().aspectRatio(16f / 10f)) {
            AdaptivePoster(sheet.backdropUrl.ifBlank { item.iconUrl }, "", Modifier.matchParentSize(), cornerRadius = 0.dp)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.4f to Color.Transparent, 1f to background),
                ),
            )
        }
        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, top = 120.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AdaptivePoster(item.iconUrl, item.title, Modifier.width(104.dp).aspectRatio(2f / 3f), cornerRadius = 12.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 21.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sheet.meta.isNotBlank()) {
                    Text(sheet.meta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                if (sheet.rating > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(SxIcons.StarFilled, "Nota", tint = SxColors.Star, modifier = Modifier.size(14.dp))
                        Text(
                            "${(sheet.rating * 10).toInt() / 10.0}".replace('.', ','),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsActions(
    state: DetailsUiState,
    onPlayMovie: (Long) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (state.movie != null) {
            val resuming = state.resumeMs > 0L
            Button(onClick = { onPlayMovie(state.resumeMs) }) {
                IconLabel(SxIcons.Play, if (resuming) "Continuar de ${formatTime(state.resumeMs)}" else "Assistir")
            }
            if (resuming) OutlinedButton(onClick = { onPlayMovie(0L) }) { Text("Do início") }
        }
        val episode = state.continueEpisode ?: state.currentEpisodes.firstOrNull()
        if (episode != null) {
            Button(onClick = { onPlayEpisode(episode) }) {
                val verb = if (state.continueEpisode != null) "Continuar" else "Assistir"
                IconLabel(SxIcons.Play, "$verb T${episode.season} E${episode.number}")
            }
        }
        if (state.movie != null || state.series != null) {
            OutlinedButton(onClick = onToggleFavorite) {
                IconLabel(if (state.isFavorite) SxIcons.Check else SxIcons.Plus, "Minha lista")
            }
        }
    }
}

@Composable
private fun IconLabel(icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label)
    }
}

@Composable
private fun DetailsText(sheet: Sheet, state: DetailsUiState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sheet.plot.isNotBlank()) {
            Text(sheet.plot, color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp, lineHeight = 20.sp)
        } else if (state.loading) {
            Column(Modifier.skeletonPulse(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { AdaptiveSkeleton(Modifier.fillMaxWidth().aspectRatio(26f), cornerRadius = 6.dp) }
            }
        }
        if (sheet.cast.isNotBlank()) {
            Text("Elenco: ${sheet.cast}", color = muted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (sheet.director.isNotBlank()) Text("Direção: ${sheet.director}", color = muted, fontSize = 12.sp, maxLines = 1)
        val error = state.error
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
    }
}

@Composable
private fun EpisodeRow(episode: Episode, fallbackIcon: String, progress: PlaybackProgress?, onClick: () -> Unit) {
    val fraction = when {
        progress == null || progress.durationMs <= 0L -> 0f
        else -> (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    }
    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
            AdaptivePoster(episode.iconUrl.ifBlank { fallbackIcon }, episode.title, Modifier.matchParentSize(), cornerRadius = 0.dp)
            Icon(
                if (progress?.completed == true) SxIcons.Check else SxIcons.Play,
                if (progress?.completed == true) "Assistido" else null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    .padding(6.dp)
                    .size(18.dp),
            )
            if (fraction > 0f && progress?.completed == false) AdaptiveProgressBar(fraction, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${episode.number}. ${episode.title}",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = episode.plot.ifBlank { durationLabel(episode.durationSecs) }
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
