package com.saile.sxtream.feature.search

import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val selectedKind: MediaKind? = null,
    val allResults: List<MediaItem> = emptyList(),
    val visibleResults: List<MediaItem> = emptyList(),
)

class SearchViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var searchJob: Job? = null

    /** O texto aparece na hora; a busca roda fora da thread da interface e cancela a anterior. */
    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = scope.launch {
            val results = if (query.trim().length >= 2) session.searchGlobal(query) else emptyList()
            _state.update {
                if (it.query != query) {
                    it
                } else {
                    it.copy(allResults = results, visibleResults = filterByKind(results, it.selectedKind))
                }
            }
        }
    }

    fun selectKind(kind: MediaKind?) {
        _state.update {
            it.copy(
                selectedKind = kind,
                visibleResults = filterByKind(it.allResults, kind),
            )
        }
    }

    fun clear() {
        searchJob?.cancel()
        _state.value = SearchUiState()
    }

    private fun filterByKind(items: List<MediaItem>, kind: MediaKind?): List<MediaItem> =
        if (kind == null) items else items.filter { it.kind == kind }
}
