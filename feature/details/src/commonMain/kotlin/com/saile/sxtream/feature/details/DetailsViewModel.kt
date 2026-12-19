package com.saile.sxtream.feature.details

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.MovieDetails
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.model.SeriesDetails
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DetailsUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val movie: Movie? = null,
    val movieDetails: MovieDetails? = null,
    val series: Series? = null,
    val seriesDetails: SeriesDetails? = null,
    val selectedSeason: Int = 1,
    val isFavorite: Boolean = false,
    val resumeMs: Long = 0L,
    val episodeProgress: Map<String, PlaybackProgress> = emptyMap(),
    /** Próximo episódio a ver: o que ficou pela metade ou o seguinte ao último concluído. */
    val continueEpisode: Episode? = null,
) {
    val seasons: List<Int>
        get() = seriesDetails?.seasons?.map { it.number }?.sorted().orEmpty()

    val currentEpisodes: List<Episode>
        get() = seriesDetails?.seasons?.firstOrNull { it.number == selectedSeason }?.episodes.orEmpty()
}

class DetailsViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    suspend fun openMovie(movie: Movie) {
        val profileId = session.activeProfile.value.id
        val isFav = session.userData.isFavorite(profileId, movie.key)
        val prog = session.userData.getProgressItem(profileId, movie.key)
        val resume = if (prog != null && !prog.completed) prog.positionMs else 0L

        _state.update {
            val base = if (it.movie?.key == movie.key) it else DetailsUiState(loading = true, movie = movie)
            base.copy(isFavorite = isFav, resumeMs = resume)
        }

        when (val res = session.movieInfo(movie.id)) {
            is AppResult.Ok -> _state.update { if (it.movie?.key == movie.key) it.copy(loading = false, movieDetails = res.value, error = null) else it }
            is AppResult.Err -> _state.update { if (it.movie?.key == movie.key) it.copy(loading = false, error = res.error.message) else it }
        }
    }

    suspend fun openSeries(series: Series) {
        val profileId = session.activeProfile.value.id
        val isFav = session.userData.isFavorite(profileId, series.key)
        val progressMap = session.userData.getProgress(profileId)
            .filter { it.itemId == series.id && it.episode != null }
            .associateBy { it.episode!!.id }

        _state.update {
            val base = if (it.series?.key == series.key) it else DetailsUiState(loading = true, series = series)
            base.copy(isFavorite = isFav, episodeProgress = progressMap)
        }

        when (val res = session.seriesInfo(series.id)) {
            is AppResult.Ok -> {
                val continueEpisode = findContinueEpisode(res.value, progressMap.values)
                val firstSeason = continueEpisode?.season ?: res.value.seasons.minOfOrNull { it.number } ?: 1
                _state.update {
                    if (it.series?.key != series.key) return@update it
                    it.copy(
                        loading = false,
                        seriesDetails = res.value,
                        selectedSeason = firstSeason,
                        continueEpisode = continueEpisode,
                        error = null,
                    )
                }
            }
            is AppResult.Err -> _state.update { if (it.series?.key == series.key) it.copy(loading = false, error = res.error.message) else it }
        }
    }

    private fun findContinueEpisode(details: SeriesDetails, progress: Collection<PlaybackProgress>): Episode? {
        val last = progress.maxByOrNull { it.updatedAtMillis } ?: return null
        val ordered = details.seasons.sortedBy { it.number }.flatMap { it.episodes }
        val index = ordered.indexOfFirst { it.id == last.episode?.id }
        if (index < 0) return null
        return if (last.completed) ordered.getOrNull(index + 1) else ordered[index]
    }

    fun selectSeason(season: Int) {
        _state.update { it.copy(selectedSeason = season) }
    }

    fun toggleFavorite() {
        val item = _state.value.movie ?: _state.value.series ?: return
        val added = session.toggleFavorite(item)
        _state.update { it.copy(isFavorite = added) }
    }

    fun buildMoviePlayRequest(fromStart: Boolean = false): PlayRequest? {
        val movie = _state.value.movie ?: return null
        val resume = if (fromStart) 0L else _state.value.resumeMs
        return session.buildMoviePlayRequest(movie, resumeMs = resume)
    }

    fun buildEpisodePlayRequest(episode: Episode, fromStart: Boolean = false): PlayRequest? {
        val series = _state.value.series ?: return null
        val prog = _state.value.episodeProgress[episode.id]
        val resume = if (fromStart || prog == null || prog.completed) 0L else prog.positionMs
        return session.buildEpisodePlayRequest(series, episode, resumeMs = resume)
    }

    fun findNextEpisode(current: Episode): Episode? {
        val ordered = _state.value.seriesDetails?.seasons?.sortedBy { it.number }?.flatMap { it.episodes } ?: return null
        val idx = ordered.indexOfFirst { it.id == current.id }
        return if (idx >= 0 && idx + 1 < ordered.size) ordered[idx + 1] else null
    }
}
