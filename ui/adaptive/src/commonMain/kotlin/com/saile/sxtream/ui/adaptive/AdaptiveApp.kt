package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SXtreamTheme
import kotlinx.coroutines.launch

/**
 * Interface adaptativa completa do sXtream para Celular, Tablet e Desktop (Compose Multiplatform).
 * - Compact (< 600 dp): NavigationBar inferior + chips de categoria + barra superior enxuta.
 * - Medium / Expanded (>= 600 dp): NavigationRail lateral + layout em 2 painéis.
 */
@Composable
fun AdaptiveApp(
    deps: AdaptiveDependencies,
    platformLabel: String,
    versionName: String,
) {
    val account by deps.session.account.collectAsState()
    val activeProfile by deps.session.activeProfile.collectAsState()
    val scope = rememberCoroutineScope()

    var darkTheme by remember { mutableStateOf(true) }
    var route by remember {
        mutableStateOf<AdaptiveRoute>(
            if (account == null) AdaptiveRoute.Onboarding else AdaptiveRoute.Profiles,
        )
    }

    SXtreamTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowSize = classifyWindowWidth(maxWidth.value.toInt())

                when (val current = route) {
                    AdaptiveRoute.Onboarding -> {
                        AdaptiveOnboardingScreen(
                            vm = deps.onboarding,
                            onAuthenticated = { route = AdaptiveRoute.Profiles },
                        )
                    }

                    AdaptiveRoute.Profiles -> {
                        AdaptiveProfilesScreen(
                            vm = deps.profiles,
                            onProfileSelected = { route = AdaptiveRoute.Main(AdaptiveSection.HOME) },
                        )
                    }

                    is AdaptiveRoute.MovieDetails -> {
                        LaunchedEffect(current.movie.id) { deps.details.openMovie(current.movie) }
                        AdaptiveDetailsScreen(
                            vm = deps.details,
                            onPlayMovie = { movie, resumeMs ->
                                deps.player.playMovie(movie, resumeMs)
                                route = AdaptiveRoute.Player(returnRoute = current)
                            },
                            onPlayEpisode = { _, _, _, _ -> },
                            onBack = { route = AdaptiveRoute.Main(current.returnSection) },
                        )
                    }

                    is AdaptiveRoute.SeriesDetails -> {
                        LaunchedEffect(current.series.id) { deps.details.openSeries(current.series) }
                        AdaptiveDetailsScreen(
                            vm = deps.details,
                            onPlayMovie = { _, _ -> },
                            onPlayEpisode = { series, ep, nextEp, resumeMs ->
                                deps.player.playEpisode(series, ep, nextEp, resumeMs)
                                route = AdaptiveRoute.Player(returnRoute = current)
                            },
                            onBack = { route = AdaptiveRoute.Main(current.returnSection) },
                        )
                    }

                    is AdaptiveRoute.Player -> {
                        AdaptivePlayerScreen(
                            vm = deps.player,
                            controller = deps.playerController,
                            onClose = { route = current.returnRoute },
                        )
                    }

                    is AdaptiveRoute.Main -> {
                        AdaptiveMainShell(
                            section = current.section,
                            windowSize = windowSize,
                            activeProfileName = activeProfile.name,
                            activeProfileAvatar = activeProfile.avatar,
                            onSelectSection = { route = AdaptiveRoute.Main(it) },
                            onOpenProfiles = { route = AdaptiveRoute.Profiles },
                            onBrandHome = { route = AdaptiveRoute.Main(AdaptiveSection.HOME) },
                        ) {
                            when (current.section) {
                                AdaptiveSection.HOME -> {
                                    AdaptiveHomeScreen(
                                        vm = deps.home,
                                        onOpenLive = { ch, list ->
                                            scope.launch {
                                                deps.player.playLive(ch, list)
                                                route = AdaptiveRoute.Player(returnRoute = current)
                                            }
                                        },
                                        onOpenMovie = { route = AdaptiveRoute.MovieDetails(it, AdaptiveSection.HOME) },
                                        onOpenSeries = { route = AdaptiveRoute.SeriesDetails(it, AdaptiveSection.HOME) },
                                    )
                                }

                                AdaptiveSection.LIVE -> {
                                    AdaptiveLiveScreen(
                                        vm = deps.live,
                                        windowSize = windowSize,
                                        onPlayChannel = { ch, list ->
                                            scope.launch {
                                                deps.player.playLive(ch, list)
                                                route = AdaptiveRoute.Player(returnRoute = current)
                                            }
                                        },
                                    )
                                }

                                AdaptiveSection.MOVIES -> {
                                    AdaptiveMoviesScreen(
                                        vm = deps.movies,
                                        windowSize = windowSize,
                                        onOpenMovie = { route = AdaptiveRoute.MovieDetails(it, AdaptiveSection.MOVIES) },
                                    )
                                }

                                AdaptiveSection.SERIES -> {
                                    AdaptiveSeriesScreen(
                                        vm = deps.series,
                                        windowSize = windowSize,
                                        onOpenSeries = { route = AdaptiveRoute.SeriesDetails(it, AdaptiveSection.SERIES) },
                                    )
                                }

                                AdaptiveSection.FAVORITES -> {
                                    val favs = remember(activeProfile.id, current) {
                                        deps.session.userData.getFavorites(activeProfile.id)
                                    }
                                    AdaptiveFavoritesScreen(
                                        favorites = favs,
                                        onOpenFavorite = { fav ->
                                            when (val resolved = deps.home.resolveMediaItem(fav.kind, fav.itemId)) {
                                                is Movie -> route = AdaptiveRoute.MovieDetails(resolved, AdaptiveSection.FAVORITES)
                                                is Series -> route = AdaptiveRoute.SeriesDetails(resolved, AdaptiveSection.FAVORITES)
                                                is LiveChannel -> scope.launch {
                                                    deps.player.playLive(resolved, listOf(resolved))
                                                    route = AdaptiveRoute.Player(returnRoute = current)
                                                }
                                                null -> Unit
                                            }
                                        },
                                    )
                                }

                                AdaptiveSection.SEARCH -> {
                                    AdaptiveSearchScreen(
                                        vm = deps.search,
                                        onOpenLive = { ch ->
                                            scope.launch {
                                                deps.player.playLive(ch, listOf(ch))
                                                route = AdaptiveRoute.Player(returnRoute = current)
                                            }
                                        },
                                        onOpenMovie = { route = AdaptiveRoute.MovieDetails(it, AdaptiveSection.SEARCH) },
                                        onOpenSeries = { route = AdaptiveRoute.SeriesDetails(it, AdaptiveSection.SEARCH) },
                                    )
                                }

                                AdaptiveSection.SETTINGS -> {
                                    AdaptiveSettingsScreen(
                                        vm = deps.settings,
                                        versionName = versionName,
                                        darkTheme = darkTheme,
                                        onToggleTheme = { darkTheme = !darkTheme },
                                        onOpenProfiles = { route = AdaptiveRoute.Profiles },
                                        onLoggedOut = { route = AdaptiveRoute.Onboarding },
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

@Composable
private fun AdaptiveMainShell(
    section: AdaptiveSection,
    windowSize: AdaptiveWindowSize,
    activeProfileName: String,
    activeProfileAvatar: AvatarId,
    onSelectSection: (AdaptiveSection) -> Unit,
    onOpenProfiles: () -> Unit,
    onBrandHome: () -> Unit,
    content: @Composable () -> Unit,
) {
    val compactBottomItems = listOf(
        AdaptiveSection.HOME,
        AdaptiveSection.LIVE,
        AdaptiveSection.MOVIES,
        AdaptiveSection.SERIES,
        AdaptiveSection.FAVORITES,
    )

    if (windowSize == AdaptiveWindowSize.COMPACT) {
        Scaffold(
            topBar = {
                AdaptiveTopHeader(
                    activeProfileName = activeProfileName,
                    activeProfileAvatar = activeProfileAvatar,
                    section = section,
                    showCompactActions = true,
                    onOpenProfiles = onOpenProfiles,
                    onBrandHome = onBrandHome,
                    onSelectSection = onSelectSection,
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    compactBottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = item == section,
                            onClick = { onSelectSection(item) },
                            icon = { Text(sectionGlyph(item), fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                            label = { Text(item.shortLabel, fontSize = 11.sp) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                content()
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxHeight().statusBarsPadding(),
            ) {
                AdaptiveSection.entries.forEach { item ->
                    NavigationRailItem(
                        selected = item == section,
                        onClick = { onSelectSection(item) },
                        icon = { Text(sectionGlyph(item), fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                        label = { Text(item.shortLabel, fontSize = 11.sp) },
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                AdaptiveTopHeader(
                    activeProfileName = activeProfileName,
                    activeProfileAvatar = activeProfileAvatar,
                    section = section,
                    showCompactActions = false,
                    onOpenProfiles = onOpenProfiles,
                    onBrandHome = onBrandHome,
                    onSelectSection = onSelectSection,
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun AdaptiveTopHeader(
    activeProfileName: String,
    activeProfileAvatar: AvatarId,
    section: AdaptiveSection,
    showCompactActions: Boolean,
    onOpenProfiles: () -> Unit,
    onBrandHome: () -> Unit,
    onSelectSection: (AdaptiveSection) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Avatar à esquerda (leva para Perfis) + texto sXtream (leva para Início), sem logo de imagem
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AvatarImage(
                    avatar = activeProfileAvatar,
                    contentDescription = activeProfileName,
                    modifier = Modifier.size(34.dp).clickable(onClick = onOpenProfiles),
                )
                Text(
                    text = "sXtream",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable(onClick = onBrandHome),
                )
                if (!showCompactActions) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = section.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            }

            if (showCompactActions) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdaptiveChipButton(
                        label = "Busca",
                        selected = section == AdaptiveSection.SEARCH,
                        onClick = { onSelectSection(AdaptiveSection.SEARCH) },
                    )
                    AdaptiveChipButton(
                        label = "Ajustes",
                        selected = section == AdaptiveSection.SETTINGS,
                        onClick = { onSelectSection(AdaptiveSection.SETTINGS) },
                    )
                }
            }
        }
    }
}

private fun sectionGlyph(section: AdaptiveSection): String = when (section) {
    AdaptiveSection.HOME -> "⌂"
    AdaptiveSection.LIVE -> "TV"
    AdaptiveSection.MOVIES -> "▶"
    AdaptiveSection.SERIES -> "▤"
    AdaptiveSection.FAVORITES -> "★"
    AdaptiveSection.SEARCH -> "⌕"
    AdaptiveSection.SETTINGS -> "⚙"
}

/** Sobrecarga leve mantida para o bootstrap Desktop antes da integração VLCJ/DPAPI na Fase 4. */
@Composable
fun AdaptiveApp(platformLabel: String, versionName: String) {
    var darkTheme by remember { mutableStateOf(true) }
    SXtreamTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(SXtreamSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(SXtreamSpacing.Md, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "sXtream",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "$platformLabel · v$versionName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card {
                    Column(
                        modifier = Modifier.padding(SXtreamSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(SXtreamSpacing.Sm),
                    ) {
                        Text("Pronto para integração Desktop (Fase 4)", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { darkTheme = !darkTheme }) {
                            Text(if (darkTheme) "Alternar para claro" else "Alternar para escuro")
                        }
                    }
                }
            }
        }
    }
}
