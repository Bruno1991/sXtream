package com.saile.sxtream.feature.home

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.GameEvent
import com.saile.sxtream.core.model.GameState
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.xtream.gameState
import com.saile.sxtream.core.xtream.isGamesCategory
import com.saile.sxtream.core.xtream.isGamesOfDayCategory
import com.saile.sxtream.core.xtream.parseGame
import com.saile.sxtream.feature.onboarding.CatalogViewKey
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar

data class GameOfDayItem(
    val channel: LiveChannel,
    val game: GameEvent,
    val state: GameState = GameState.UPCOMING,
)

data class HomeShelf(
    val id: String,
    val title: String,
    val kind: MediaKind,
    val categoryId: String,
    val items: List<MediaItem>,
)

/** Destaque do topo; a imagem larga e a sinopse chegam depois, da ficha do título. */
data class HomeBanner(
    val item: MediaItem,
    val tag: String,
    val backdropUrl: String = "",
    val plot: String = "",
)

data class HomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val banners: List<HomeBanner> = emptyList(),
    val gamesOfDay: List<GameOfDayItem> = emptyList(),
    val continueWatching: List<PlaybackProgress> = emptyList(),
    val favorites: List<Favorite> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
) {
    val featured: List<MediaItem> get() = banners.map { it.item }
    val isEmpty: Boolean get() = banners.isEmpty() && shelves.isEmpty()
}

/** O que tocar ao escolher um cartão de "Continuar assistindo". */
sealed interface ResumeTarget {
    data class OfMovie(val movie: Movie, val positionMs: Long) : ResumeTarget
    data class OfEpisode(val series: Series, val episode: Episode, val positionMs: Long) : ResumeTarget
}

class HomeViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(HomeUiState(loading = true))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val loadMutex = Mutex()
    private var bannersJob: Job? = null
    private var shown: CatalogViewKey? = null

    suspend fun load(forceRefresh: Boolean = false) = loadMutex.withLock {
        if (shown?.sameViewer(currentKey()) == false) {
            // Outro perfil: nada do anterior pode continuar na tela.
            bannersJob?.cancel()
            shown = null
            _state.value = HomeUiState(loading = true)
        }
        withContext(Dispatchers.Default) { refreshLocalUserLists() }
        if (forceRefresh || shown != currentKey()) {
            _state.update { it.copy(loading = forceRefresh || it.isEmpty, error = null) }
            show(forceRefresh)
        }
    }

    /** Enquanto a tela estiver aberta, troca as prateleiras sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = session.catalogVersions.collect {
        loadMutex.withLock { if (shown != null && shown != currentKey()) show(forceRefresh = false) }
    }

    private fun currentKey() = session.viewKey(MediaKind.LIVE, MediaKind.VOD, MediaKind.SERIES)

    /** Lê só as poucas categorias que a tela mostra, nunca o catálogo inteiro. */
    private suspend fun show(forceRefresh: Boolean) = withContext(Dispatchers.Default) {
        coroutineScope {
            val results = MediaKind.entries.map { kind -> async { kind to session.openCatalog(kind, forceRefresh) } }.awaitAll().toMap()
            val key = currentKey()
            fun categories(kind: MediaKind): List<Category> =
                (results.getValue(kind) as? AppResult.Ok)?.value.orEmpty().filterNot { it.adult }

            val live = categories(MediaKind.LIVE)
            val gameCategories = live.filter { isGamesOfDayCategory(it.title) }
                .ifEmpty { live.filter { isGamesCategory(it.title) } }
                .take(MAX_GAME_CATEGORIES)
            val games = async { loadGames(gameCategories) }
            val shelves = listOf(
                categories(MediaKind.VOD).take(MOVIE_SHELVES),
                categories(MediaKind.SERIES).take(SERIES_SHELVES),
                live.filterNot { it in gameCategories }.take(LIVE_SHELVES),
            ).flatten().map { category -> async { loadShelf(category) } }.awaitAll().filterNotNull()

            val banners = shelves.filter { it.kind != MediaKind.LIVE }
                .mapNotNull { shelf -> shelf.items.firstOrNull { it.iconUrl.isNotBlank() }?.let { HomeBanner(it, shelf.title) } }
                .distinctBy { it.item.key }
                .take(MAX_BANNERS)
            val error = results.values.filterIsInstance<AppResult.Err>().firstOrNull()?.error?.message
            val gameItems = games.await()

            shown = key
            _state.update { old ->
                val known = old.banners.associateBy { it.item.key }
                old.copy(
                    loading = false,
                    error = if (shelves.isEmpty()) error else null,
                    banners = banners.map { b -> known[b.item.key]?.let { b.copy(backdropUrl = it.backdropUrl, plot = it.plot) } ?: b },
                    gamesOfDay = gameItems,
                    shelves = shelves,
                )
            }
            loadBannerDetails()
        }
    }

    private suspend fun loadShelf(category: Category): HomeShelf? {
        val items = session.categoryItems(category.kind, category.id, limit = SHELF_ITEMS, newestFirst = category.kind != MediaKind.LIVE)
        if (items.isEmpty()) return null
        return HomeShelf("${category.kind.name}_${category.id}", category.title, category.kind, category.id, items)
    }

    private suspend fun loadGames(categories: List<Category>): List<GameOfDayItem> {
        val now = Calendar.getInstance()
        return categories.flatMap { session.categoryItems(MediaKind.LIVE, it.id) }
            .filterIsInstance<LiveChannel>()
            .distinctBy { it.key }
            .mapNotNull { channel ->
                parseGame(channel.rawName)?.let { game ->
                    GameOfDayItem(channel, game, gameState(game.hour, now[Calendar.HOUR_OF_DAY], now[Calendar.MINUTE]))
                }
            }
            .sortedWith(compareBy({ it.state == GameState.ENDED }, { it.game.hour }))
            .take(MAX_GAMES)
    }

    private fun loadBannerDetails() {
        bannersJob?.cancel()
        bannersJob = scope.launch {
            for (banner in _state.value.banners.filter { it.backdropUrl.isBlank() }) {
                val (backdrop, plot) = when (val item = banner.item) {
                    is Movie -> (session.movieInfo(item.id) as? AppResult.Ok)?.value?.let { it.backdropUrl to it.plot }
                    is Series -> (session.seriesInfo(item.id) as? AppResult.Ok)?.value
                        ?.let { it.backdropUrl.ifBlank { item.backdropUrl } to it.plot }
                    is LiveChannel -> null
                } ?: continue
                _state.update { state ->
                    state.copy(
                        banners = state.banners.map {
                            if (it.item.key == banner.item.key) it.copy(backdropUrl = backdrop, plot = plot) else it
                        },
                    )
                }
            }
        }
    }

    fun refreshLocalUserLists() {
        val profileId = session.activeProfile.value.id
        val favorites = session.userData.getFavorites(profileId)
        // Um cartão por título: de uma série, só o episódio mais recente.
        val progress = session.userData.getProgress(profileId)
            .distinctBy { it.kind to it.itemId }
            .filterNot { it.completed }
            .take(MAX_CONTINUE)
        _state.update { it.copy(favorites = favorites, continueWatching = progress) }
    }

    fun resolveMediaItem(kind: MediaKind, itemId: String): MediaItem? =
        session.catalog.getMediaItem(kind, itemId)

    /** `null` se o título saiu do catálogo. */
    fun resumeTarget(progress: PlaybackProgress): ResumeTarget? =
        when (val item = resolveMediaItem(progress.kind, progress.itemId)) {
            is Movie -> ResumeTarget.OfMovie(item, progress.positionMs)
            is Series -> progress.episode?.let { ref ->
                ResumeTarget.OfEpisode(
                    series = item,
                    episode = Episode(
                        key = "episode:${ref.id}",
                        id = ref.id,
                        season = ref.season,
                        number = ref.number,
                        title = ref.title,
                        extension = ref.extension,
                    ),
                    positionMs = progress.positionMs,
                )
            }
            is LiveChannel, null -> null
        }

    private companion object {
        const val MOVIE_SHELVES = 5
        const val SERIES_SHELVES = 4
        const val LIVE_SHELVES = 1
        const val SHELF_ITEMS = 24
        const val MAX_BANNERS = 5
        const val MAX_GAMES = 30
        const val MAX_GAME_CATEGORIES = 2
        const val MAX_CONTINUE = 15
    }
}
