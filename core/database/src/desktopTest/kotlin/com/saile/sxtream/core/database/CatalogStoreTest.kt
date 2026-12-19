package com.saile.sxtream.core.database

import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogStoreTest {
    @Test
    fun `insere em lote em transacao e busca via FTS4 sem acento`() = runTest {
        val driver = DatabaseDriverFactory().createDriver()
        val db = createDatabase(driver)
        val store = CatalogStore(db)

        store.replaceCategories(
            MediaKind.VOD,
            listOf(Category(id = "10", kind = MediaKind.VOD, rawName = "Lançamentos", title = "Lançamentos")),
        )
        assertEquals(1, store.getCategories(MediaKind.VOD).size)

        store.syncMediaItems(
            MediaKind.VOD,
            listOf(
                Movie(
                    key = "vod:201",
                    id = "201",
                    rawName = "Missão Impossível (2025)",
                    title = "Missão Impossível",
                    categoryIds = listOf("10"),
                    iconUrl = "",
                    adult = false,
                    addedMillis = 0L,
                    num = 1,
                    searchText = "missao impossivel",
                ),
                Movie(
                    key = "vod:202",
                    id = "202",
                    rawName = "Aventura na Floresta",
                    title = "Aventura na Floresta",
                    categoryIds = listOf("10"),
                    iconUrl = "",
                    adult = false,
                    addedMillis = 0L,
                    num = 2,
                    searchText = "aventura na floresta",
                ),
            ),
        )

        val found = store.searchTitles("missao imp")
        assertEquals(listOf("Missão Impossível"), found)
        driver.close()
    }
}

internal fun CatalogStore.searchTitles(normalizedQuery: String): List<String> = searchItems(normalizedQuery).map { it.title }
