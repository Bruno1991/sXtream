package com.saile.sxtream.core.database

import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DataCleanupTest {
    private val db = createDatabase(DatabaseDriverFactory().createDriver())
    private val catalog = CatalogStore(db)
    private val user = UserDataStore(db)

    @Test
    fun `trocar de conta apaga EPG e marcas de cache da conta anterior`() {
        user.saveEpgEntries(listOf(EpgEntry(channelId = "101", title = "Jornal", startMillis = 1_000, endMillis = 2_000)))
        user.setCacheUpdatedAt("catalog:LIVE", 123L)

        catalog.clearAll()

        assertEquals(0, user.getEpgForChannel("101", fromMillis = 0L).size)
        assertNull(user.getCacheUpdatedAt("catalog:LIVE"))
    }

    @Test
    fun `apagar perfil apaga favoritos e progresso dele`() {
        val kid = Profile(id = "kid", name = "Kid", avatar = AvatarId.entries.first(), kids = true)
        user.upsertProfile(kid)
        user.upsertFavorite(Favorite("kid", "live:1", MediaKind.LIVE, "1", "Canal", "", 1L))
        user.saveProgress(
            PlaybackProgress("kid", "vod:9", MediaKind.VOD, "9", "Filme", "", null, 10_000L, 60_000L, false, 1L),
        )

        user.deleteProfile("kid")

        assertEquals(0, user.getFavorites("kid").size)
        assertEquals(0, user.getProgress("kid").size)
    }

    @Test
    fun `remover favorito deixa registro até ele ser adicionado de novo`() {
        val fav = Favorite("main", "vod:9", MediaKind.VOD, "9", "Filme", "", 1_000L)
        user.toggleFavorite(fav)
        user.toggleFavorite(fav.copy(addedAtMillis = 2_000L))

        assertEquals(0, user.getFavorites("main").size)
        assertEquals(listOf(FavoriteRemoval("main", "vod:9", 2_000L)), user.getFavoriteRemovals(3_000L))

        user.toggleFavorite(fav.copy(addedAtMillis = 4_000L))
        assertEquals(0, user.getFavoriteRemovals(5_000L).size)

        user.clearFavorites("main", 6_000L)
        assertEquals(1, user.getFavoriteRemovals(6_000L).size)
        assertEquals(0, user.getFavoriteRemovals(400L * 86_400_000L).size)
    }

    @Test
    fun `cada conta tem favoritos, progresso e remoções próprios`() {
        val fav = Favorite("main", "vod:9", MediaKind.VOD, "9", "Filme", "", 1_000L)
        user.upsertProfile(Profile(id = "kid", name = "Kid", avatar = AvatarId.entries.first(), kids = true))
        user.upsertFavorite(fav)
        user.accountScope = "c2"
        assertEquals(0, user.getFavorites("main").size)
        user.toggleFavorite(fav.copy(itemKey = "vod:7", itemId = "7"))
        user.toggleFavorite(fav.copy(itemKey = "vod:7", itemId = "7", addedAtMillis = 2_000L))
        user.upsertFavorite(fav.copy(profileId = "kid", itemKey = "vod:8", itemId = "8"))
        user.saveProgress(PlaybackProgress("main", "vod:9", MediaKind.VOD, "9", "Filme", "", null, 1L, 2L, false, 1L))
        assertEquals("main", user.getProgress("main").single().profileId)
        assertEquals("kid", user.getFavorites("kid").single().profileId)

        user.accountScope = ""
        catalog.clearAll() // trocar de conta limpa o catálogo, não os dados das contas
        assertEquals(listOf("vod:9"), user.getFavorites("main").map { it.itemKey })
        assertEquals(0, user.getProgress("main").size)
        assertEquals(0, user.getFavoriteRemovals(3_000L).size)
        user.deleteProfile("kid")

        user.accountScope = "c2"
        assertEquals(0, user.getFavorites("kid").size)
        assertEquals(listOf(FavoriteRemoval("main", "vod:7", 2_000L)), user.getFavoriteRemovals(3_000L))
    }

    @Test
    fun `EPG antigo é podado ao gravar programação nova`() {
        val day = 86_400_000L
        user.saveEpgEntries(listOf(EpgEntry(channelId = "101", title = "Antigo", startMillis = 0, endMillis = 1_000)))
        user.saveEpgEntries(
            listOf(EpgEntry(channelId = "101", title = "Novo", startMillis = 3 * day, endMillis = 3 * day + 1_000)),
            nowMillis = 3 * day,
        )
        assertEquals(listOf("Novo"), user.getEpgForChannel("101", fromMillis = 0L).map { it.title })
    }
}
