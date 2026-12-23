package com.saile.sxtream.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.NavigationDrawer
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SXtreamTheme
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Interface Compose for TV oficial do sXtream (Android TV, TV Box e Fire Stick).
 */
@Composable
fun TvApp(
    deps: TvDependencies,
    versionName: String,
) {
    val account by deps.session.account.collectAsState()
    val activeProfile by deps.session.activeProfile.collectAsState()
    val scope = rememberCoroutineScope()

    var route by remember {
        mutableStateOf<TvRoute>(
            if (account == null) TvRoute.Onboarding else TvRoute.Profiles,
        )
    }

    SXtreamTheme(darkTheme = true) {
        val backTarget = tvBackTarget(route)
        BackHandler(enabled = backTarget != null) { backTarget?.let { route = it } }

        when (val current = route) {
            TvRoute.Onboarding -> {
                TvOnboardingScreen(
                    vm = deps.onboarding,
                    updates = deps.updates,
                    versionName = versionName,
                    onAuthenticated = { route = TvRoute.Profiles },
                )
            }

            TvRoute.Profiles -> {
                TvProfilesScreen(
                    vm = deps.profiles,
                    onProfileSelected = { route = TvRoute.Main(TvSection.HOME) },
                )
            }

            is TvRoute.MovieDetails -> {
                LaunchedEffect(current.movie.id) { deps.details.openMovie(current.movie) }
                TvDetailsScreen(
                    vm = deps.details,
                    onPlayMovie = { movie, resumeMs ->
                        deps.player.playMovie(movie, resumeMs)
                        route = TvRoute.Player(returnRoute = current)
                    },
                    onPlayEpisode = { _, _, _ -> },
                    onBack = { route = TvRoute.Main(current.returnSection) },
                )
            }

            is TvRoute.SeriesDetails -> {
                LaunchedEffect(current.series.id) { deps.details.openSeries(current.series) }
                TvDetailsScreen(
                    vm = deps.details,
                    onPlayMovie = { _, _ -> },
                    onPlayEpisode = { series, ep, resumeMs ->
                        route = TvRoute.Player(returnRoute = current)
                        scope.launch { deps.player.playEpisode(series, ep, resumeMs) }
                    },
                    onBack = { route = TvRoute.Main(current.returnSection) },
                )
            }

            is TvRoute.Player -> {
                TvPlayerScreen(
                    vm = deps.player,
                    media3 = deps.media3,
                    onClose = { route = current.returnRoute },
                )
            }

            is TvRoute.Main -> {
                TvMainShell(
                    section = current.section,
                    updateAvailable = deps.updates?.available?.collectAsState(false)?.value == true,
                    activeProfileName = activeProfile.name,
                    activeProfileAvatar = activeProfile.avatar,
                    onSelectSection = { route = TvRoute.Main(it) },
                    onOpenProfiles = { route = TvRoute.Profiles },
                    onBrandHome = { route = TvRoute.Main(TvSection.HOME) },
                ) {
                    when (current.section) {
                        TvSection.HOME -> {
                            TvHomeScreen(
                                vm = deps.home,
                                onOpenLive = { ch, list ->
                                    scope.launch {
                                        route = TvRoute.Player(returnRoute = current)
                                        deps.player.playLive(ch, list)
                                    }
                                },
                                onOpenMovie = { route = TvRoute.MovieDetails(it, TvSection.HOME) },
                                onOpenSeries = { route = TvRoute.SeriesDetails(it, TvSection.HOME) },
                            )
                        }

                        TvSection.LIVE -> {
                            TvLiveScreen(
                                vm = deps.live,
                                onPlayChannel = { ch, list ->
                                    scope.launch {
                                        route = TvRoute.Player(returnRoute = current)
                                        deps.player.playLive(ch, list)
                                    }
                                },
                            )
                        }

                        TvSection.MOVIES -> {
                            TvMoviesScreen(
                                vm = deps.movies,
                                onOpenMovie = { route = TvRoute.MovieDetails(it, TvSection.MOVIES) },
                            )
                        }

                        TvSection.SERIES -> {
                            TvSeriesScreen(
                                vm = deps.series,
                                onOpenSeries = { route = TvRoute.SeriesDetails(it, TvSection.SERIES) },
                            )
                        }

                        TvSection.FAVORITES -> {
                            val homeState by deps.home.state.collectAsState()
                            LaunchedEffect(activeProfile.id, current) {
                                deps.home.refreshLocalUserLists()
                            }
                            TvFavoritesScreen(
                                favorites = homeState.favorites,
                                onOpenFavorite = { fav ->
                                    val resolved = deps.home.resolveMediaItem(fav.kind, fav.itemId)
                                    when (resolved) {
                                        is Movie -> route = TvRoute.MovieDetails(resolved, TvSection.FAVORITES)
                                        is Series -> route = TvRoute.SeriesDetails(resolved, TvSection.FAVORITES)
                                        is LiveChannel -> scope.launch {
                                            route = TvRoute.Player(returnRoute = current)
                                            deps.player.playLive(resolved, listOf(resolved))
                                        }
                                        null -> Unit
                                    }
                                },
                            )
                        }

                        TvSection.SEARCH -> {
                            TvSearchScreen(
                                vm = deps.search,
                                onOpenLive = { ch ->
                                    scope.launch {
                                        route = TvRoute.Player(returnRoute = current)
                                        deps.player.playLive(ch, listOf(ch))
                                    }
                                },
                                onOpenMovie = { route = TvRoute.MovieDetails(it, TvSection.SEARCH) },
                                onOpenSeries = { route = TvRoute.SeriesDetails(it, TvSection.SEARCH) },
                            )
                        }

                        TvSection.SETTINGS -> {
                            TvSettingsScreen(
                                vm = deps.settings,
                                updates = deps.updates,
                                versionName = versionName,
                                onOpenProfiles = { route = TvRoute.Profiles },
                                onLoggedOut = { route = TvRoute.Onboarding },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvMainShell(
    section: TvSection,
    updateAvailable: Boolean,
    activeProfileName: String,
    activeProfileAvatar: com.saile.sxtream.core.model.AvatarId,
    onSelectSection: (TvSection) -> Unit,
    onOpenProfiles: () -> Unit,
    onBrandHome: () -> Unit,
    content: @Composable () -> Unit,
) {
    var clockText by remember { mutableStateOf(currentClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = currentClock()
            delay(30_000L)
        }
    }

    NavigationDrawer(
        modifier = Modifier.fillMaxSize().background(SlatePalette.Slate900),
        drawerContent = {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(SlatePalette.Slate800)
                    .padding(horizontal = 12.dp, vertical = SXtreamSpacing.TvSafeVertical),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvSection.entries.forEach { item ->
                    TvButton(
                        label = if (updateAvailable && item == TvSection.SETTINGS) "● ${item.label}" else item.label,
                        selected = item == section,
                        primary = item == section,
                        onClick = { onSelectSection(item) },
                        modifier = Modifier.width(156.dp).initialFocus(item == section),
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SlatePalette.Slate900)
                .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = SXtreamSpacing.TvSafeVertical),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Cabeçalho: avatar à esquerda (vai para Perfis) + texto sXtream (vai para Início) + relógio à direita
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TvCardSurface(
                        onClick = onOpenProfiles,
                        cornerRadius = 10.dp,
                        containerColor = SlatePalette.Slate900,
                    ) {
                        AvatarImage(
                            avatar = activeProfileAvatar,
                            contentDescription = activeProfileName,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    TvCardSurface(
                        onClick = onBrandHome,
                        cornerRadius = 10.dp,
                        containerColor = SlatePalette.Slate900,
                    ) {
                        Text(
                            text = "sXtream",
                            color = SlatePalette.Slate50,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = section.label,
                        color = SlatePalette.Slate100,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Text(
                    text = clockText,
                    color = SlatePalette.Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

private fun currentClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
