package com.saile.sxtream.ui.tv

import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.player.Media3PlayerController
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

/** Dependências injetadas via Koin na camada Compose for TV. */
data class TvDependencies(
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
    val media3: Media3PlayerController,
    /** null quando esta instalação não se atualiza pelo GitHub (prévia e debug). */
    val updates: UpdateViewModel? = null,
)

enum class TvSection(val label: String) {
    HOME("Início"),
    LIVE("Canais"),
    MOVIES("Filmes"),
    SERIES("Séries"),
    FAVORITES("Favoritos"),
    SEARCH("Busca"),
    SETTINGS("Configurações"),
}

sealed interface TvRoute {
    data object Onboarding : TvRoute
    data object Profiles : TvRoute
    data class Main(val section: TvSection = TvSection.HOME) : TvRoute
    data class MovieDetails(val movie: Movie, val returnSection: TvSection) : TvRoute
    data class SeriesDetails(val series: Series, val returnSection: TvSection) : TvRoute
    data class Player(val returnRoute: TvRoute) : TvRoute
}

/**
 * Para onde o Voltar do controle leva. `null` deixa o sistema tratar (sair do app no Início, em Perfis e no
 * Onboarding). O player tem o próprio BackHandler (fecha diálogo e overlay antes de sair).
 */
fun tvBackTarget(route: TvRoute): TvRoute? = when (route) {
    is TvRoute.MovieDetails -> TvRoute.Main(route.returnSection)
    is TvRoute.SeriesDetails -> TvRoute.Main(route.returnSection)
    is TvRoute.Main -> if (route.section != TvSection.HOME) TvRoute.Main(TvSection.HOME) else null
    is TvRoute.Player -> route.returnRoute
    TvRoute.Profiles, TvRoute.Onboarding -> null
}
