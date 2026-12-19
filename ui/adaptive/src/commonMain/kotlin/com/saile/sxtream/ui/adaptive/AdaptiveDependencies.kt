package com.saile.sxtream.ui.adaptive

import androidx.compose.ui.graphics.vector.ImageVector
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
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
import com.saile.sxtream.feature.settings.UpdateViewModel
import com.saile.sxtream.ui.design.SxIcons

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
    /** null quando esta instalação não se atualiza pelo GitHub (PC, prévia e debug). */
    val updates: UpdateViewModel? = null,
)

enum class AdaptiveWindowSize { COMPACT, MEDIUM, EXPANDED }

fun classifyWindowWidth(widthDp: Int): AdaptiveWindowSize = when {
    widthDp < 600 -> AdaptiveWindowSize.COMPACT
    widthDp < 840 -> AdaptiveWindowSize.MEDIUM
    else -> AdaptiveWindowSize.EXPANDED
}

enum class AdaptiveSection(val label: String, val icon: ImageVector) {
    HOME("Início", SxIcons.Home),
    LIVE("Ao vivo", SxIcons.Live),
    MOVIES("Filmes", SxIcons.Movies),
    SERIES("Séries", SxIcons.Series),
    ACCOUNT("Conta", SxIcons.Person),
    SEARCH("Busca", SxIcons.Search),
}

/** Aba onde mora a lista completa de cada tipo. */
fun sectionOf(kind: MediaKind): AdaptiveSection = when (kind) {
    MediaKind.LIVE -> AdaptiveSection.LIVE
    MediaKind.VOD -> AdaptiveSection.MOVIES
    MediaKind.SERIES -> AdaptiveSection.SERIES
}

sealed interface AdaptiveRoute {
    data object Onboarding : AdaptiveRoute
    data object Profiles : AdaptiveRoute
    data class Main(val section: AdaptiveSection = AdaptiveSection.HOME) : AdaptiveRoute
    data class Details(val item: MediaItem, val returnSection: AdaptiveSection) : AdaptiveRoute
    data class Player(val returnRoute: AdaptiveRoute) : AdaptiveRoute
}
