package com.saile.sxtream.ui.adaptive

import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.feature.details.DetailsViewModel
import com.saile.sxtream.feature.home.HomeViewModel
import com.saile.sxtream.feature.live.LiveViewModel
import com.saile.sxtream.feature.movies.MoviesViewModel
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.feature.player.PlayerViewModel
import com.saile.sxtream.feature.profiles.ProfilesViewModel
import com.saile.sxtream.feature.search.SearchViewModel
import com.saile.sxtream.feature.series.SeriesViewModel
import com.saile.sxtream.feature.settings.SettingsViewModel

/** Dependências compartilhadas pelos alvos adaptativos (Celular, Tablet e Desktop). */
data class AdaptiveDependencies(
    val session: SXtreamSession,
    val onboarding: OnboardingViewModel,
    val profiles: ProfilesViewModel,
    val home: HomeViewModel,
    val live: LiveViewModel,
    val movies: MoviesViewModel,
    val series: SeriesViewModel,
    val details: DetailsViewModel,
    val search: SearchViewModel,
    val settings: SettingsViewModel,
    val player: PlayerViewModel,
    val playerController: PlayerController,
)

enum class AdaptiveWindowSize { COMPACT, MEDIUM, EXPANDED }

fun classifyWindowWidth(widthDp: Int): AdaptiveWindowSize = when {
    widthDp < 600 -> AdaptiveWindowSize.COMPACT
    widthDp < 840 -> AdaptiveWindowSize.MEDIUM
    else -> AdaptiveWindowSize.EXPANDED
}

enum class AdaptiveSection(val label: String, val shortLabel: String) {
    HOME("Início", "Início"),
    LIVE("Canais", "Canais"),
    MOVIES("Filmes", "Filmes"),
    SERIES("Séries", "Séries"),
    FAVORITES("Favoritos", "Favs"),
    SEARCH("Busca", "Busca"),
    SETTINGS("Ajustes", "Ajustes"),
}

sealed interface AdaptiveRoute {
    data object Onboarding : AdaptiveRoute
    data object Profiles : AdaptiveRoute
    data class Main(val section: AdaptiveSection = AdaptiveSection.HOME) : AdaptiveRoute
    data class MovieDetails(val movie: Movie, val returnSection: AdaptiveSection) : AdaptiveRoute
    data class SeriesDetails(val series: Series, val returnSection: AdaptiveSection) : AdaptiveRoute
    data class Player(val returnRoute: AdaptiveRoute) : AdaptiveRoute
}
