package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.DisplayPrefs
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Categoria virtual com os favoritos do perfil. */
const val MY_LIST_CATEGORY = "minha-lista"

data class CategoryGridState<T : MediaItem>(
    val loading: Boolean = false,
    /** Trocou de categoria e os itens ainda não chegaram. */
    val itemsLoading: Boolean = false,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    /** `null` é "Todos"; [MY_LIST_CATEGORY] são os favoritos. */
    val selectedCategoryId: String? = null,
    val visibleItems: List<T> = emptyList(),
    val layoutMode: ViewMode = ViewMode.GRID,
    val sortOrder: SortOrder = SortOrder.PANEL,
)

/**
 * Grade de filmes ou séries por categoria. Lê do banco só a categoria aberta, guarda as últimas em memória e
 * não recarrega ao voltar para a aba se nada mudou.
 */
open class CategoryGridViewModel<T : MediaItem>(
    private val session: SXtreamSession,
    private val kind: MediaKind,
    private val viewMode: (DisplayPrefs) -> ViewMode,
    private val withViewMode: DisplayPrefs.(ViewMode) -> DisplayPrefs,
) {
    private val _state = MutableStateFlow(
        CategoryGridState<T>(
            loading = true,
            layoutMode = viewMode(session.prefs.value),
            sortOrder = session.prefs.value.sortOrder,
        ),
    )
    val state: StateFlow<CategoryGridState<T>> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val loadMutex = Mutex()
    private var itemsJob: Job? = null
    private var shown: CatalogViewKey? = null

    private val recent = object : LinkedHashMap<String, List<T>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<T>>?) = size > 6
    }

    suspend fun load(forceRefresh: Boolean = false) = loadMutex.withLock {
        if (shown?.sameViewer(session.viewKey(kind)) == false) {
            // Outro perfil: nada do anterior pode continuar na tela.
            itemsJob?.cancel()
            shown = null
            _state.value = CategoryGridState(loading = true)
        }
        if (forceRefresh || shown != session.viewKey(kind)) {
            _state.update { it.copy(loading = forceRefresh || it.categories.isEmpty(), error = null) }
            show(forceRefresh)
        } else {
            val mode = viewMode(session.prefs.value)
            if (_state.value.layoutMode != mode) _state.update { it.copy(layoutMode = mode) }
            if (_state.value.selectedCategoryId == MY_LIST_CATEGORY) openItems(MY_LIST_CATEGORY)
        }
    }

    /** Enquanto a tela estiver aberta, troca a lista sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = session.catalogVersions.collect {
        loadMutex.withLock { if (shown != null && shown != session.viewKey(kind)) show(forceRefresh = false) }
    }

    private suspend fun show(forceRefresh: Boolean) {
        val res = session.openCatalog(kind, forceRefresh)
        if (res is AppResult.Err) {
            _state.update { it.copy(loading = false, error = res.error.message) }
            return
        }
        val key = session.viewKey(kind)
        val cats = (res as AppResult.Ok).value
        synchronized(recent) { recent.clear() }

        val chosen = _state.value.selectedCategoryId
        val current = if (shown == null) chosen ?: session.lastCategory(kind) ?: cats.firstOrNull()?.id else chosen
        val selected = when {
            current.isNullOrEmpty() -> null
            current == MY_LIST_CATEGORY || cats.any { it.id == current } -> current
            else -> cats.firstOrNull()?.id
        }
        val items = itemsOf(selected)
        shown = key
        _state.update {
            // Se a pessoa já trocou de categoria durante a carga, vale a escolha dela.
            val keepItems = it.selectedCategoryId != current && it.categories.isNotEmpty()
            it.copy(
                loading = false,
                error = null,
                categories = cats,
                selectedCategoryId = if (keepItems) it.selectedCategoryId else selected,
                visibleItems = if (keepItems) it.visibleItems else items,
                layoutMode = viewMode(session.prefs.value),
                sortOrder = key.sortOrder,
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun itemsOf(categoryId: String?): List<T> {
        if (categoryId == MY_LIST_CATEGORY) {
            val favorites = session.userData.getFavorites(session.activeProfile.value.id).filter { it.kind == kind }
            return session.filterAndSortItems(
                favorites.mapNotNull { session.catalog.getMediaItem(kind, it.itemId) },
                SortOrder.PANEL,
            ) as List<T>
        }
        if (categoryId == null) {
            return ((session.loadCatalog(kind) as? AppResult.Ok)?.value?.items.orEmpty()) as List<T>
        }
        synchronized(recent) { recent[categoryId] }?.let { return it }
        return (session.categoryItems(kind, categoryId) as List<T>).also { synchronized(recent) { recent[categoryId] = it } }
    }

    fun selectCategory(categoryId: String?) {
        if (_state.value.selectedCategoryId == categoryId) return
        openItems(categoryId)
    }

    private fun openItems(categoryId: String?) {
        itemsJob?.cancel()
        val ready = categoryId?.let { id -> synchronized(recent) { recent[id] } }
        _state.update {
            it.copy(
                selectedCategoryId = categoryId,
                itemsLoading = ready == null && it.selectedCategoryId != categoryId,
                visibleItems = ready ?: if (it.selectedCategoryId == categoryId) it.visibleItems else emptyList(),
            )
        }
        itemsJob = scope.launch {
            val items = ready ?: itemsOf(categoryId)
            _state.update { if (it.selectedCategoryId == categoryId) it.copy(itemsLoading = false, visibleItems = items) else it }
            session.rememberCategory(kind, categoryId.orEmpty())
        }
    }

    fun toggleLayout() {
        val next = if (_state.value.layoutMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
        session.updatePrefs { it.withViewMode(next) }
        _state.update { it.copy(layoutMode = next) }
    }

    fun setSortOrder(order: SortOrder) {
        session.updatePrefs { it.copy(sortOrder = order) }
        scope.launch { load() }
    }
}
