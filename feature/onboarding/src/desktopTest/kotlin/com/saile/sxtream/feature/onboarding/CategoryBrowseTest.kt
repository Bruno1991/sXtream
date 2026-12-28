package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.DisplayPrefs
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CategoryBrowseTest {
    private val panel = FakePanel().apply {
        vodCategories = """[{"category_id":"1","category_name":"Ação"},{"category_id":"2","category_name":"Drama"}]"""
        vodStreams = "[${movie(1, "1")},${movie(2, "2")},${movie(3, "2")}]"
    }
    private val session = createDatabase(DatabaseDriverFactory().createDriver()).let { db ->
        SXtreamSession(InMemorySecretVault(), CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
    }

    private fun movie(id: Int, category: String) =
        """{"num":$id,"name":"Filme $id","stream_id":$id,"category_id":"$category","added":"$id","container_extension":"mp4"}"""

    private fun grid() = CategoryGridViewModel<Movie>(
        session,
        MediaKind.VOD,
        DisplayPrefs::vodViewMode,
    ) { copy(vodViewMode = it) }

    private suspend fun login() {
        assertIs<AppResult.Ok<*>>(session.saveAccount(Account("http://127.0.0.1:${panel.port}", "u", "p")))
    }

    private suspend fun CategoryGridViewModel<Movie>.awaitItems(vararg ids: String) = withTimeout(10_000) {
        state.first { state -> !state.itemsLoading && state.visibleItems.map { it.id } == ids.toList() }
    }

    @AfterTest
    fun cleanup() = panel.stop()

    @Test
    fun `sem nada salvo, as categorias abrem antes da lista completa chegar`() = runBlocking {
        login()
        panel.fullVodGate = CompletableDeferred()
        val categories = withTimeout(5_000) { session.openCatalog(MediaKind.VOD) }
        assertEquals(listOf("1", "2"), assertIs<AppResult.Ok<List<com.saile.sxtream.core.model.Category>>>(categories).value.map { it.id })
        assertEquals(0, session.catalog.getMediaItems(MediaKind.VOD).size)

        panel.fullVodGate?.complete(Unit)
        withTimeout(10_000) { session.catalogVersions.first { session.catalog.hasMedia(MediaKind.VOD) } }
        assertEquals(listOf("2", "3"), session.categoryItems(MediaKind.VOD, "2").map { it.id })
        assertEquals(listOf("3"), session.categoryItems(MediaKind.VOD, "2", limit = 1, newestFirst = true).map { it.id })
    }

    @Test
    fun `grade abre na primeira categoria e lembra a última`() = runBlocking {
        login()
        session.loadCatalog(MediaKind.VOD)
        val first = grid()
        first.load()
        first.awaitItems("1")

        first.selectCategory("2")
        first.awaitItems("2", "3")
        withTimeout(5_000) { session.prefs.first { it.lastCategories[MediaKind.VOD.name] == "2" } }

        val reopened = grid()
        reopened.load()
        assertEquals("2", reopened.state.value.selectedCategoryId)
    }

    @Test
    fun `ver tudo vale mais que a categoria lembrada`() = runBlocking {
        login()
        session.loadCatalog(MediaKind.VOD)
        session.rememberCategory(MediaKind.VOD, "1")
        val grid = grid()
        grid.selectCategory("2")
        grid.load()
        assertEquals("2", grid.state.value.selectedCategoryId)
        assertTrue(grid.awaitItems("2", "3").categories.isNotEmpty())
    }

    @Test
    fun `minha lista mostra os favoritos do perfil`() = runBlocking {
        login()
        session.loadCatalog(MediaKind.VOD)
        session.toggleFavorite(session.categoryItems(MediaKind.VOD, "2").first())
        val grid = grid()
        grid.selectCategory(MY_LIST_CATEGORY)
        grid.load()
        grid.awaitItems("2")
        Unit
    }
}
