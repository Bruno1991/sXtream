package com.saile.sxtream.core.database

import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Quality
import com.saile.sxtream.core.model.Series
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class CatalogSyncTest {
    private val store = CatalogStore(createDatabase(DatabaseDriverFactory().createDriver()))

    private fun movie(id: Int, title: String = "Filme $id", num: Int = id) = Movie(
        key = "vod:$id",
        id = "$id",
        rawName = title,
        title = title,
        categoryIds = listOf("1", "2"),
        iconUrl = "http://x/$id.jpg",
        adult = false,
        addedMillis = 5L,
        num = num,
        searchText = title.lowercase(),
        year = "2026",
        rating = 7.3,
        extension = "mkv",
        quality = Quality.FHD,
        directSource = null,
    )

    private fun titles() = store.getMediaItems(MediaKind.VOD).map(MediaItem::title)

    @Test
    fun `lista igual não grava nada`() {
        val list = listOf(movie(1), movie(2))
        assertEquals(CatalogDiff(added = 2, updated = 0, removed = 0), store.syncMediaItems(MediaKind.VOD, list))
        assertFalse(store.syncMediaItems(MediaKind.VOD, list).hasChanges)
    }

    @Test
    fun `grava só o que entrou, saiu e mudou e mantém a busca coerente`() {
        store.syncMediaItems(MediaKind.VOD, listOf(movie(1), movie(2, "Velho nome"), movie(3, "Sai daqui")))

        val diff = store.syncMediaItems(MediaKind.VOD, listOf(movie(1), movie(2, "Novo nome"), movie(4, "Estreia")))

        assertEquals(CatalogDiff(added = 1, updated = 1, removed = 1), diff)
        assertEquals(listOf("Filme 1", "Novo nome", "Estreia"), titles())
        assertEquals(emptyList(), store.searchTitles("velho"))
        assertEquals(emptyList(), store.searchTitles("sai"))
        assertEquals(listOf("Novo nome"), store.searchTitles("novo"))
        assertEquals(listOf("Estreia"), store.searchTitles("estreia"))
    }

    @Test
    fun `item novo no topo desloca a numeração sem duplicar a busca`() {
        store.syncMediaItems(MediaKind.VOD, (1..1_200).map { movie(it) })
        val shifted = listOf(movie(9_999, "Estreia", num = 1)) + (1..1_200).map { movie(it, num = it + 1) }

        assertEquals(CatalogDiff(added = 1, updated = 1_200, removed = 0), store.syncMediaItems(MediaKind.VOD, shifted))
        assertEquals("Estreia", titles().first())
        assertEquals(listOf("Filme 700"), store.searchTitles("700"))
    }

    @Test
    fun `chave repetida pelo painel entra uma vez só`() {
        store.syncMediaItems(MediaKind.VOD, listOf(movie(1), movie(1)))
        assertEquals(1, store.searchTitles("filme").size)
    }

    @Test
    fun `sincronizar um tipo não mexe nos outros`() {
        val series = Series("series:1", "1", "S", "S", listOf("1"), "", false, 0L, 1, "s", plot = "p", rating = 8.1)
        store.syncMediaItems(MediaKind.SERIES, listOf(series))
        store.syncMediaItems(MediaKind.VOD, listOf(movie(1)))
        store.syncMediaItems(MediaKind.VOD, emptyList())
        assertEquals(listOf<MediaItem>(series), store.getMediaItems(MediaKind.SERIES))
    }

    @Test
    fun `interrompida no meio não é dada como completa`() {
        val diff = store.syncMediaItems(MediaKind.VOD, listOf(movie(1)), shouldContinue = { false })
        assertFalse(diff.complete)
        assertEquals(emptyList(), titles())
    }

    @Test
    fun `busca em catálogo grande não percorre todos os itens do tipo`() {
        store.syncMediaItems(MediaKind.VOD, (1..20_000).map { movie(it) })
        store.searchTitles("aquecimento")
        val elapsed = measureTime {
            assertEquals(listOf("Filme 19999"), store.searchTitles("filme 19999"))
            assertEquals(emptyList(), store.searchTitles("inexistente"))
        }
        // O plano errado repete a busca por item e leva segundos; o certo, poucos milissegundos.
        assertTrue(elapsed < 1.seconds, "busca levou $elapsed")
    }
}
