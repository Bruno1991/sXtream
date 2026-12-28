package com.saile.sxtream.feature.live

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.core.xtream.searchKey
import com.saile.sxtream.feature.onboarding.CatalogViewKey
import com.saile.sxtream.feature.onboarding.CatalogViewModel
import com.saile.sxtream.feature.onboarding.MY_LIST_CATEGORY
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Programação e qualidades de um canal, abertas pelo menu do cartão. */
data class ChannelDetails(
    val channel: LiveChannel,
    val nowMillis: Long,
    val loading: Boolean = true,
    val schedule: List<EpgEntry> = emptyList(),
)

data class ScheduleLine(val time: String, val title: String, val description: String, val onAir: Boolean)

fun ChannelDetails.scheduleLines(): List<ScheduleLine> {
    val clock = SimpleDateFormat("HH:mm", Locale.ROOT)
    return schedule.map { ScheduleLine(clock.format(Date(it.startMillis)), it.title, it.description, onAir = nowMillis in it.startMillis until it.endMillis) }
}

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
    /** Programa no ar por chave de canal; vazio enquanto não há guia salvo. */
    val guide: Map<String, EpgNowNext> = emptyMap(),
    val details: ChannelDetails? = null,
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
    session: SXtreamSession,
) : CatalogViewModel(session, MediaKind.LIVE) {
    private val _state = MutableStateFlow(
        LiveUiState(
            loading = true,
            layoutMode = session.prefs.value.liveViewMode,
            sortOrder = session.prefs.value.sortOrder,
        ),
    )
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private var queryJob: Job? = null

    override fun reset() {
        _state.value = LiveUiState(loading = true)
    }

    override fun onLoading(forceRefresh: Boolean) =
        _state.update { it.copy(loading = forceRefresh || it.allItems.isEmpty(), error = null) }

    override fun onUnchanged() {
        val favorites = favoriteKeys(_state.value.allItems)
        val mode = session.prefs.value.liveViewMode
        _state.update {
            if (it.favoriteKeys == favorites && it.layoutMode == mode) {
                it
            } else {
                it.copy(favoriteKeys = favorites, layoutMode = mode).filtered()
            }
        }
    }

    override suspend fun show(forceRefresh: Boolean, opening: Boolean): CatalogViewKey? {
        val key = currentKey()
        return when (val res = session.loadCatalog(MediaKind.LIVE, forceRefresh)) {
            is AppResult.Ok -> {
                val channels = res.value.items.filterIsInstance<LiveChannel>()
                val categories = res.value.categories
                val parental = session.parental.value
                val locked = channels.filter { session.parentalPolicy.isItemLocked(it, parental) }.mapTo(HashSet()) { it.key }
                val chosen = _state.value.selectedCategoryId
                val remembered = if (opening) chosen ?: session.lastCategory(MediaKind.LIVE) else chosen
                _state.update { current ->
                    current.copy(
                        loading = false,
                        error = null,
                        categories = categories,
                        selectedCategoryId = remembered?.takeIf { id -> id == MY_LIST_CATEGORY || categories.any { it.id == id } },
                        allItems = channels,
                        lockedKeys = locked,
                        favoriteKeys = favoriteKeys(channels),
                        layoutMode = session.prefs.value.liveViewMode,
                        sortOrder = key.sortOrder,
                    ).filtered()
                }
                key.copy(versions = listOf(res.value.version))
            }
            is AppResult.Err -> {
                _state.update { it.copy(loading = false, error = res.error.message) }
                null
            }
        }
    }

    /** Cartões favoritos: basta uma das qualidades do canal estar na lista. */
    private fun favoriteKeys(cards: List<LiveChannel>): Set<String> {
        val saved = session.userData.getFavorites(session.activeProfile.value.id).mapTo(HashSet()) { it.itemKey }
        return cards.filter { card -> card.key in saved || card.variants.any { it.key in saved } }.mapTo(HashSet()) { it.key }
    }

    /** Enquanto a tela estiver aberta, mantém "Agora" em dia: a cada minuto, com guia novo ou com outra lista. */
    suspend fun keepGuideUpdated(): Unit = withContext(Dispatchers.Default) {
        val channels = _state.map { it.allItems }.distinctUntilChanged { old, new -> old === new }
        combine(channels, session.guide.version, session.prefs.map { it.guideEnabled }.distinctUntilChanged()) { list, _, _ -> list }
            .collectLatest { list ->
                val keys = session.guideKeys(list)
                while (true) {
                    val guide = session.guideNowNext(keys)
                    _state.update { if (it.guide == guide) it else it.copy(guide = guide) }
                    delay(GUIDE_TICK_MS)
                }
            }
    }

    fun openDetails(channel: LiveChannel) {
        _state.update { it.copy(details = ChannelDetails(channel, session.clock.nowEpochMillis())) }
        scope.launch {
            // Canal bloqueado não mostra o que está passando.
            val schedule = if (channel.key in _state.value.lockedKeys) emptyList() else session.channelEpg(channel, SCHEDULE_ITEMS).first
            _state.update {
                if (it.details?.channel?.key == channel.key) it.copy(details = it.details.copy(loading = false, schedule = schedule)) else it
            }
        }
    }

    fun closeDetails() = _state.update { it.copy(details = null) }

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
        val (_, nowNext) = session.channelEpg(channel)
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
        val favorites = favoriteKeys(_state.value.allItems)
        _state.update {
            val next = it.copy(favoriteKeys = favorites)
            if (it.selectedCategoryId == MY_LIST_CATEGORY) next.filtered() else next
        }
    }

    private companion object {
        const val QUERY_DELAY_MS = 150L
        const val GUIDE_TICK_MS = 60_000L
        const val SCHEDULE_ITEMS = 12
    }
}
