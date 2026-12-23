package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.home.ResumeTarget
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SXtreamTheme
import com.saile.sxtream.ui.design.SxColors
import com.saile.sxtream.ui.design.SxIcons
import kotlinx.coroutines.launch

/**
 * Interface do sXtream para celular, tablet e desktop.
 * - Até 600 dp: barra superior (marca, busca, perfil) e barra inferior.
 * - Acima disso: trilho lateral e categorias em coluna.
 *
 * As abas guardam rolagem e seleção ao ir para os detalhes ou para o player e voltar.
 */
@Composable
fun AdaptiveApp(
    deps: AdaptiveDependencies,
    versionName: String,
) {
    val activeProfile by deps.session.activeProfile.collectAsState()
    val scope = rememberCoroutineScope()
    val savedScreens = rememberSaveableStateHolder()

    var darkTheme by remember { mutableStateOf(true) }
    var route by remember {
        mutableStateOf(
            when {
                deps.session.account.value == null -> AdaptiveRoute.Onboarding
                deps.session.profiles.value.size > 1 -> AdaptiveRoute.Profiles
                else -> AdaptiveRoute.Main()
            },
        )
    }

    /** O player abre na hora; a programação e o próximo episódio chegam com ele já na tela. */
    fun play(start: suspend () -> Unit) {
        route = AdaptiveRoute.Player(returnRoute = route)
        scope.launch { start() }
    }

    fun open(item: MediaItem, from: AdaptiveSection) {
        when (item) {
            is LiveChannel -> play { deps.player.playLive(item, emptyList()) }
            is Movie, is Series -> route = AdaptiveRoute.Details(item, from)
        }
    }

    fun resume(progress: PlaybackProgress) {
        when (val target = deps.home.resumeTarget(progress)) {
            is ResumeTarget.OfMovie -> play { deps.player.playMovie(target.movie, target.positionMs) }
            is ResumeTarget.OfEpisode -> play { deps.player.playEpisode(target.series, target.episode, target.positionMs) }
            null -> Unit
        }
    }

    fun seeAll(kind: MediaKind, categoryId: String) {
        when (kind) {
            MediaKind.LIVE -> deps.live.selectCategory(categoryId)
            MediaKind.VOD -> deps.movies.selectCategory(categoryId)
            MediaKind.SERIES -> deps.series.selectCategory(categoryId)
        }
        route = AdaptiveRoute.Main(sectionOf(kind))
    }

    SXtreamTheme(darkTheme = darkTheme) {
        AdaptiveSystemBars(dark = darkTheme)
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowSize = classifyWindowWidth(maxWidth.value.toInt())

                when (val current = route) {
                    AdaptiveRoute.Onboarding -> AdaptiveOnboardingScreen(
                        vm = deps.onboarding,
                        updates = deps.updates,
                        versionName = versionName,
                        onAuthenticated = { route = AdaptiveRoute.Profiles },
                    )

                    AdaptiveRoute.Profiles -> AdaptiveProfilesScreen(
                        vm = deps.profiles,
                        onProfileSelected = {
                            AdaptiveSection.entries.forEach(savedScreens::removeState)
                            route = AdaptiveRoute.Main()
                        },
                    )

                    is AdaptiveRoute.Details -> {
                        val item = current.item
                        savedScreens.SaveableStateProvider(item.key) {
                            AdaptiveDetailsScreen(
                                vm = deps.details,
                                item = item,
                                onPlayMovie = { movie, resumeMs -> play { deps.player.playMovie(movie, resumeMs) } },
                                onPlayEpisode = { series, episode, resumeMs ->
                                    play { deps.player.playEpisode(series, episode, resumeMs) }
                                },
                                onBack = {
                                    savedScreens.removeState(item.key)
                                    route = AdaptiveRoute.Main(current.returnSection)
                                },
                            )
                        }
                    }

                    is AdaptiveRoute.Player -> AdaptivePlayerScreen(
                        vm = deps.player,
                        controller = deps.playerController,
                        onClose = { route = current.returnRoute },
                    )

                    is AdaptiveRoute.Main -> {
                        val section = current.section
                        AdaptiveBackHandler(enabled = section != AdaptiveSection.HOME) { route = AdaptiveRoute.Main() }

                        AdaptiveMainShell(
                            section = section,
                            compact = windowSize == AdaptiveWindowSize.COMPACT,
                            profile = activeProfile,
                            updateAvailable = deps.updates?.available?.collectAsState(false)?.value == true,
                            onSelectSection = { route = AdaptiveRoute.Main(it) },
                            onOpenProfiles = { route = AdaptiveRoute.Profiles },
                        ) {
                            savedScreens.SaveableStateProvider(section) {
                                when (section) {
                                    AdaptiveSection.HOME -> AdaptiveHomeScreen(
                                        vm = deps.home,
                                        onOpen = { open(it, section) },
                                        onResume = ::resume,
                                        onSeeAll = ::seeAll,
                                    )

                                    AdaptiveSection.LIVE -> AdaptiveLiveScreen(
                                        vm = deps.live,
                                        windowSize = windowSize,
                                        onPlayChannel = { channel, list -> play { deps.player.playLive(channel, list) } },
                                    )

                                    AdaptiveSection.MOVIES -> AdaptiveCatalogScreen(deps.movies, windowSize) { open(it, section) }
                                    AdaptiveSection.SERIES -> AdaptiveCatalogScreen(deps.series, windowSize) { open(it, section) }

                                    AdaptiveSection.SEARCH -> AdaptiveSearchScreen(
                                        vm = deps.search,
                                        onOpen = { open(it, section) },
                                        onBack = { route = AdaptiveRoute.Main() },
                                    )

                                    AdaptiveSection.ACCOUNT -> AdaptiveSettingsScreen(
                                        vm = deps.settings,
                                        updates = deps.updates,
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
    compact: Boolean,
    profile: Profile,
    updateAvailable: Boolean,
    onSelectSection: (AdaptiveSection) -> Unit,
    onOpenProfiles: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (compact) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // A busca usa o topo inteiro para o campo de texto.
            if (section != AdaptiveSection.SEARCH) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AdaptiveBrand(Modifier.weight(1f))
                    IconButton(onClick = { onSelectSection(AdaptiveSection.SEARCH) }) {
                        Icon(SxIcons.Search, "Buscar", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    AdaptiveProfileButton(profile, onOpenProfiles)
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .height(60.dp),
            ) {
                AdaptiveSection.entries.filter { it != AdaptiveSection.SEARCH }.forEach { item ->
                    AdaptiveNavItem(item, item == section, updateAvailable && item == AdaptiveSection.ACCOUNT, Modifier.weight(1f).fillMaxHeight()) { onSelectSection(item) }
                }
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier
                    .width(88.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AdaptiveProfileButton(profile, onOpenProfiles)
                AdaptiveSection.entries.forEach { item ->
                    // Com o aparelho deitado sobra pouca altura: os itens encolhem em vez de sumir.
                    AdaptiveNavItem(
                        item,
                        item == section,
                        updateAvailable && item == AdaptiveSection.ACCOUNT,
                        Modifier.fillMaxWidth().weight(1f, fill = false).height(64.dp),
                    ) {
                        onSelectSection(item)
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight().navigationBarsPadding()) { content() }
        }
    }
}

@Composable
fun AdaptiveBrand(modifier: Modifier = Modifier) {
    Text(
        text = "sXtream",
        style = TextStyle(brush = SxColors.BrandBrush, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
        modifier = modifier,
    )
}

@Composable
private fun AdaptiveProfileButton(profile: Profile, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = "Trocar de perfil", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AvatarImage(
            avatar = profile.avatar,
            contentDescription = "Perfil ${profile.name}",
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
        )
    }
}

@Composable
private fun AdaptiveNavItem(
    section: AdaptiveSection,
    selected: Boolean,
    notice: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)) {
        if (selected) {
            Box(Modifier.align(Alignment.TopCenter).size(width = 28.dp, height = 3.dp).background(color, CircleShape))
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box {
                Icon(section.icon, if (notice) "Atualização disponível" else null, tint = color, modifier = Modifier.size(22.dp))
                if (notice) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
            }
            Text(section.label, color = color, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}
