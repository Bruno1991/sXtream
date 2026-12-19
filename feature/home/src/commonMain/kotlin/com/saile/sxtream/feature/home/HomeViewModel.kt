package com.saile.sxtream.feature.home

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.GameEvent
import com.saile.sxtream.core.xtream.isGamesCategory
import com.saile.sxtream.core.xtream.parseGame
import com.saile.sxtream.feature.onboarding.CatalogSnapshot
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class GameOfDayItem(
    val channel: LiveChannel,
    val game: GameEvent,
)

data class HomeShelf(
    val id: String,
    val title: String,
    val kind: MediaKind,
    val items: List<MediaItem>,
)

data class HomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val featured: List<MediaItem> = emptyList(),
    val gamesOfDay: List<GameOfDayItem> = emptyList(),
    val continueWatching: List<PlaybackProgress> = emptyList(),
    val favorites: List<Favorite> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
    val allLiveChannels: List<LiveChannel> = emptyList(),
)

class HomeViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private var shownVersions: Map<MediaKind, Long> = emptyMap()

    suspend fun load(forceRefresh: Boolean = false) = loadMutex.withLock {
        _state.update { it.copy(loading = true, error = null) }
        show(forceRefresh)
    }

    /** Enquanto a tela estiver aberta, troca as prateleiras sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = session.catalogVersions.collect { versions ->
        loadMutex.withLock {
            if (versions.any { (kind, version) -> version > (shownVersions[kind] ?: 0L) }) show(forceRefresh = false)
        }
    }

    /** Monta as prateleiras fora da thread da interface (são dezenas de milhares de itens). */
    private suspend fun show(forceRefresh: Boolean) = withContext(Dispatchers.Default) {
        val profileId = session.activeProfile.value.id

        val (liveRes, moviesRes, seriesRes) = coroutineScope {
            val live = async { session.loadCatalog(MediaKind.LIVE, forceRefresh) }
            val movies = async { session.loadCatalog(MediaKind.VOD, forceRefresh) }
            val series = async { session.loadCatalog(MediaKind.SERIES, forceRefresh) }
            Triple(live.await(), movies.await(), series.await())
        }

        val live = (liveRes as? AppResult.Ok)?.value ?: EMPTY
        val movies = (moviesRes as? AppResult.Ok)?.value ?: EMPTY
        val series = (seriesRes as? AppResult.Ok)?.value ?: EMPTY
        shownVersions = mapOf(
            MediaKind.LIVE to live.version,
            MediaKind.VOD to movies.version,
            MediaKind.SERIES to series.version,
        )

        val firstError = listOf(liveRes, moviesRes, seriesRes)
            .filterIsInstance<AppResult.Err>()
            .firstOrNull()
            ?.error
            ?.message

        val liveChannels = live.items.filterIsInstance<LiveChannel>()
        val gamesCatIds = live.categories.filter { isGamesCategory(it.title) }.map { it.id }.toSet()
        val gamesOfDay = liveChannels
            .filter { ch -> ch.categoryIds.any { it in gamesCatIds } }
            .mapNotNull { ch -> parseGame(ch.rawName)?.let { GameOfDayItem(ch, it) } }
            .take(20)

        val featured = (movies.items.take(6) + series.items.take(6))
            .filter { it.iconUrl.isNotBlank() }
            .ifEmpty { (movies.items + series.items + live.items).take(8) }
            .take(10)

        val shelves = buildList {
            for (cat in movies.categories.take(3)) {
                val items = movies.items.filter { cat.id in it.categoryIds }.take(15)
                if (items.isNotEmpty()) add(HomeShelf("movie_${cat.id}", cat.title, MediaKind.VOD, items))
            }
            for (cat in series.categories.take(3)) {
                val items = series.items.filter { cat.id in it.categoryIds }.take(15)
                if (items.isNotEmpty()) add(HomeShelf("series_${cat.id}", cat.title, MediaKind.SERIES, items))
            }
            for (cat in live.categories.filterNot { it.id in gamesCatIds }.take(2)) {
                val items = liveChannels.filter { cat.id in it.categoryIds }.take(15)
                if (items.isNotEmpty()) add(HomeShelf("live_${cat.id}", cat.title, MediaKind.LIVE, items))
            }
        }

        val favorites = session.userData.getFavorites(profileId)
        val progress = session.userData.getProgress(profileId).filterNot { it.completed }.take(20)

        val hasAnyData = liveChannels.isNotEmpty() || movies.items.isNotEmpty() || series.items.isNotEmpty()
        _state.update {
            it.copy(
                loading = false,
                error = if (hasAnyData) null else firstError,
                featured = featured,
                gamesOfDay = gamesOfDay,
                continueWatching = progress,
                favorites = favorites,
                shelves = shelves,
                allLiveChannels = liveChannels,
            )
        }
    }

    fun refreshLocalUserLists() {
        val profileId = session.activeProfile.value.id
        _state.update {
            it.copy(
                favorites = session.userData.getFavorites(profileId),
                continueWatching = session.userData.getProgress(profileId).filterNot { p -> p.completed }.take(20),
            )
        }
    }

    fun resolveMediaItem(kind: MediaKind, itemId: String): MediaItem? =
        session.catalog.getMediaItem(kind, itemId)

    private companion object {
        val EMPTY = CatalogSnapshot(emptyList(), emptyList(), version = 0L)
    }
}
