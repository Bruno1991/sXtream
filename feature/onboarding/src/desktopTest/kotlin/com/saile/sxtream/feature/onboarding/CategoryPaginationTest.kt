package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategoryPaginationTest {
    @Test
    fun `catalogPage pagina itens sem carregar o catalogo inteiro de uma vez`() = runTest {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val catalog = CatalogStore(db)
        val userData = UserDataStore(db)
        val session = SXtreamSession(InMemorySecretVault(), catalog, userData, XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))

        catalog.replaceCategories(
            MediaKind.VOD,
            listOf(Category(id = "1", kind = MediaKind.VOD, rawName = "Ação", title = "Ação")),
        )
        val movies = (1..250).map { i ->
            Movie(
                key = "vod:$i",
                id = i.toString(),
                rawName = "Filme $i",
                title = "Filme $i",
                categoryIds = listOf("1"),
                iconUrl = "",
                adult = false,
                addedMillis = i.toLong(),
                num = i,
                searchText = "filme $i",
            )
        }
        catalog.syncMediaItems(MediaKind.VOD, movies)

        val (page1, more1) = session.catalogPage(MediaKind.VOD, limit = 120, offset = 0)
        assertEquals(120, page1.size)
        assertTrue(more1)

        val (page2, more2) = session.catalogPage(MediaKind.VOD, limit = 120, offset = 120)
        assertEquals(120, page2.size)
        assertTrue(more2)

        val (page3, more3) = session.catalogPage(MediaKind.VOD, limit = 120, offset = 240)
        assertEquals(10, page3.size)
        assertFalse(more3)

        val allKeys = (page1 + page2 + page3).map { it.key }.toSet()
        assertEquals(250, allKeys.size)
    }
}
