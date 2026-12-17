package com.saile.sxtream.feature.movies

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MoviesUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val allItems: List<Movie> = emptyList(),
    val visibleItems: List<Movie> = emptyList(),
    val layoutMode: ViewMode = ViewMode.GRID,
    val sortOrder: SortOrder = SortOrder.PANEL,
    val favoriteKeys: Set<String> = emptySet(),
)

class MoviesViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(
        MoviesUiState(
            layoutMode = session.prefs.value.vodViewMode,
            sortOrder = session.prefs.value.sortOrder,
        ),
    )
    val state: StateFlow<MoviesUiState> = _state.asStateFlow()

    suspend fun load(forceRefresh: Boolean = false) {
        _state.update { it.copy(loading = true, error = null) }
        val favKeys = session.userData.getFavorites(session.activeProfile.value.id).map { it.itemKey }.toSet()
        when (val res = session.loadCatalog(MediaKind.VOD, forceRefresh)) {
            is AppResult.Ok -> {
                val (cats, rawItems) = res.value
                val movies = rawItems.filterIsInstance<Movie>()
                val selected = _state.value.selectedCategoryId?.takeIf { id -> cats.any { it.id == id } }
                _state.update {
                    it.copy(
                        loading = false,
                        error = null,
                        categories = cats,
                        selectedCategoryId = selected,
                        allItems = movies,
                        visibleItems = filterByCategory(movies, selected),
                        favoriteKeys = favKeys,
                        layoutMode = session.prefs.value.vodViewMode,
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

    fun toggleLayout() {
        val next = if (_state.value.layoutMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
        session.savePrefs(session.prefs.value.copy(vodViewMode = next))
        _state.update { it.copy(layoutMode = next) }
    }

    fun setSortOrder(order: SortOrder) {
        session.savePrefs(session.prefs.value.copy(sortOrder = order))
        val reordered = session.filterAndSortItems(_state.value.allItems, order).filterIsInstance<Movie>()
        _state.update {
            it.copy(
                sortOrder = order,
                allItems = reordered,
                visibleItems = filterByCategory(reordered, it.selectedCategoryId),
            )
        }
    }

    fun toggleFavorite(movie: Movie) {
        session.toggleFavorite(movie)
        val favKeys = session.userData.getFavorites(session.activeProfile.value.id).map { it.itemKey }.toSet()
        _state.update { it.copy(favoriteKeys = favKeys) }
    }

    private fun filterByCategory(items: List<Movie>, categoryId: String?): List<Movie> =
        if (categoryId == null) items else items.filter { categoryId in it.categoryIds }
}
