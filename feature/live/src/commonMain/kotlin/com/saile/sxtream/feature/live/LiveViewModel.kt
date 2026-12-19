package com.saile.sxtream.feature.live

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LiveUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val allItems: List<LiveChannel> = emptyList(),
    val visibleItems: List<LiveChannel> = emptyList(),
    val layoutMode: ViewMode = ViewMode.LIST,
    val sortOrder: SortOrder = SortOrder.PANEL,
    val favoriteKeys: Set<String> = emptySet(),
    val focusedChannelId: String? = null,
    val focusedEpg: EpgNowNext = EpgNowNext(),
)

class LiveViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(
        LiveUiState(
            layoutMode = session.prefs.value.liveViewMode,
            sortOrder = session.prefs.value.sortOrder,
        ),
    )
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private var shownVersion = 0L

    suspend fun load(forceRefresh: Boolean = false) = loadMutex.withLock {
        _state.update { it.copy(loading = true, error = null) }
        show(forceRefresh)
    }

    /** Enquanto a tela estiver aberta, troca a lista sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = session.catalogVersions.collect { versions ->
        loadMutex.withLock { if ((versions[MediaKind.LIVE] ?: 0L) > shownVersion) show(forceRefresh = false) }
    }

    private suspend fun show(forceRefresh: Boolean) {
        val favKeys = session.userData.getFavorites(session.activeProfile.value.id).map { it.itemKey }.toSet()
        when (val res = session.loadCatalog(MediaKind.LIVE, forceRefresh)) {
            is AppResult.Ok -> {
                val (cats, rawItems, version) = res.value
                shownVersion = version
                val channels = rawItems.filterIsInstance<LiveChannel>()
                val selected = _state.value.selectedCategoryId?.takeIf { id -> cats.any { it.id == id } }
                _state.update {
                    it.copy(
                        loading = false,
                        error = null,
                        categories = cats,
                        selectedCategoryId = selected,
                        allItems = channels,
                        visibleItems = filterByCategory(channels, selected),
                        favoriteKeys = favKeys,
                        layoutMode = session.prefs.value.liveViewMode,
                        sortOrder = session.prefs.value.sortOrder,
                    )
                }
            }
            is AppResult.Err -> {
                _state.update { it.copy(loading = false, error = res.error.message, favoriteKeys = favKeys) }
            }
        }
    }

    fun selectCategory(categoryId: String?) {
        _state.update {
            it.copy(
                selectedCategoryId = categoryId,
                visibleItems = filterByCategory(it.allItems, categoryId),
            )
        }
    }

    suspend fun onFocusChannel(channel: LiveChannel) {
        if (_state.value.focusedChannelId == channel.id) return
        _state.update { it.copy(focusedChannelId = channel.id, focusedEpg = EpgNowNext()) }
        val (_, nowNext) = session.loadShortEpg(channel)
        if (_state.value.focusedChannelId == channel.id) {
            _state.update { it.copy(focusedEpg = nowNext) }
        }
    }

    fun toggleLayout() {
        val next = if (_state.value.layoutMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
        session.savePrefs(session.prefs.value.copy(liveViewMode = next))
        _state.update { it.copy(layoutMode = next) }
    }

    fun setSortOrder(order: SortOrder) {
        session.savePrefs(session.prefs.value.copy(sortOrder = order))
        val reordered = session.filterAndSortItems(_state.value.allItems, order).filterIsInstance<LiveChannel>()
        _state.update {
            it.copy(
                sortOrder = order,
                allItems = reordered,
                visibleItems = filterByCategory(reordered, it.selectedCategoryId),
            )
        }
    }

    fun toggleFavorite(channel: LiveChannel) {
        session.toggleFavorite(channel)
        val favKeys = session.userData.getFavorites(session.activeProfile.value.id).map { it.itemKey }.toSet()
        _state.update { it.copy(favoriteKeys = favKeys) }
    }

    fun isChannelLocked(channel: LiveChannel): Boolean =
        session.parentalPolicy.isItemLocked(channel, session.parental.value)

    private fun filterByCategory(items: List<LiveChannel>, categoryId: String?): List<LiveChannel> =
        if (categoryId == null) items else items.filter { categoryId in it.categoryIds }
}
