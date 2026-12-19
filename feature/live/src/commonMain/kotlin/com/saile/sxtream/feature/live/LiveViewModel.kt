package com.saile.sxtream.feature.live

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.core.xtream.searchKey
import com.saile.sxtream.feature.onboarding.CatalogViewKey
import com.saile.sxtream.feature.onboarding.MY_LIST_CATEGORY
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LiveUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    /** `null` é "Todos"; [MY_LIST_CATEGORY] são os favoritos. */
    val selectedCategoryId: String? = null,
    val query: String = "",
    val allItems: List<LiveChannel> = emptyList(),
    val visibleItems: List<LiveChannel> = emptyList(),
    val layoutMode: ViewMode = ViewMode.LIST,
    val sortOrder: SortOrder = SortOrder.PANEL,
    val favoriteKeys: Set<String> = emptySet(),
    val lockedKeys: Set<String> = emptySet(),
    val focusedChannelId: String? = null,
    val focusedEpg: EpgNowNext = EpgNowNext(),
) {
    /** Recalcula a lista visível a partir da categoria, dos favoritos e do texto digitado. */
    fun filtered(): LiveUiState {
        val term = searchKey(query)
        return copy(
            visibleItems = allItems.filter { channel ->
                val inCategory = when (selectedCategoryId) {
                    null -> true
                    MY_LIST_CATEGORY -> channel.key in favoriteKeys
                    else -> selectedCategoryId in channel.categoryIds
                }
                inCategory && (term.isEmpty() || term in channel.searchText)
            },
        )
    }
}

class LiveViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(
        LiveUiState(
            loading = true,
            layoutMode = session.prefs.value.liveViewMode,
            sortOrder = session.prefs.value.sortOrder,
        ),
    )
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val loadMutex = Mutex()
    private var queryJob: Job? = null
    private var shown: CatalogViewKey? = null

    suspend fun load(forceRefresh: Boolean = false) = loadMutex.withLock {
        if (shown?.sameViewer(session.viewKey(MediaKind.LIVE)) == false) {
            // Outro perfil: nada do anterior pode continuar na tela.
            shown = null
            _state.value = LiveUiState(loading = true)
        }
        if (forceRefresh || shown != session.viewKey(MediaKind.LIVE)) {
            _state.update { it.copy(loading = forceRefresh || it.allItems.isEmpty(), error = null) }
            show(forceRefresh)
        } else {
            val favorites = favoriteKeys()
            val mode = session.prefs.value.liveViewMode
            _state.update {
                if (it.favoriteKeys == favorites && it.layoutMode == mode) {
                    it
                } else {
                    it.copy(favoriteKeys = favorites, layoutMode = mode).filtered()
                }
            }
        }
    }

    /** Enquanto a tela estiver aberta, troca a lista sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = session.catalogVersions.collect {
        loadMutex.withLock { if (shown != null && shown != session.viewKey(MediaKind.LIVE)) show(forceRefresh = false) }
    }

    private suspend fun show(forceRefresh: Boolean) {
        val key = session.viewKey(MediaKind.LIVE)
        when (val res = session.loadCatalog(MediaKind.LIVE, forceRefresh)) {
            is AppResult.Ok -> {
                val channels = res.value.items.filterIsInstance<LiveChannel>()
                val categories = res.value.categories
                val parental = session.parental.value
                val locked = channels.filter { session.parentalPolicy.isItemLocked(it, parental) }.mapTo(HashSet()) { it.key }
                val chosen = _state.value.selectedCategoryId
                val remembered = if (shown == null) chosen ?: session.lastCategory(MediaKind.LIVE) else chosen
                shown = key.copy(versions = listOf(res.value.version))
                _state.update { current ->
                    current.copy(
                        loading = false,
                        error = null,
                        categories = categories,
                        selectedCategoryId = remembered?.takeIf { id -> id == MY_LIST_CATEGORY || categories.any { it.id == id } },
                        allItems = channels,
                        lockedKeys = locked,
                        favoriteKeys = favoriteKeys(),
                        layoutMode = session.prefs.value.liveViewMode,
                        sortOrder = key.sortOrder,
                    ).filtered()
                }
            }
            is AppResult.Err -> _state.update { it.copy(loading = false, error = res.error.message) }
        }
    }

    private fun favoriteKeys(): Set<String> =
        session.userData.getFavorites(session.activeProfile.value.id).mapTo(HashSet()) { it.itemKey }

    fun selectCategory(categoryId: String?) {
        _state.update { it.copy(selectedCategoryId = categoryId).filtered() }
        scope.launch { session.rememberCategory(MediaKind.LIVE, categoryId.orEmpty()) }
    }

    /** O texto aparece na hora; a lista é filtrada fora da thread da interface, após uma pausa na digitação. */
    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        queryJob?.cancel()
        queryJob = scope.launch {
            delay(QUERY_DELAY_MS)
            _state.update { it.filtered() }
        }
    }

    suspend fun onFocusChannel(channel: LiveChannel) {
        if (_state.value.focusedChannelId == channel.id) return
        _state.update { it.copy(focusedChannelId = channel.id, focusedEpg = EpgNowNext()) }
        val (_, nowNext) = session.loadShortEpg(channel)
        _state.update { if (it.focusedChannelId == channel.id) it.copy(focusedEpg = nowNext) else it }
    }

    fun toggleLayout() {
        val next = if (_state.value.layoutMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
        session.updatePrefs { it.copy(liveViewMode = next) }
        _state.update { it.copy(layoutMode = next) }
    }

    fun setSortOrder(order: SortOrder) {
        session.updatePrefs { it.copy(sortOrder = order) }
        scope.launch { load() }
    }

    fun toggleFavorite(channel: LiveChannel) {
        session.toggleFavorite(channel)
        val favorites = favoriteKeys()
        _state.update {
            val next = it.copy(favoriteKeys = favorites)
            if (it.selectedCategoryId == MY_LIST_CATEGORY) next.filtered() else next
        }
    }

    fun isChannelLocked(channel: LiveChannel): Boolean = channel.key in _state.value.lockedKeys

    private companion object {
        const val QUERY_DELAY_MS = 150L
    }
}
