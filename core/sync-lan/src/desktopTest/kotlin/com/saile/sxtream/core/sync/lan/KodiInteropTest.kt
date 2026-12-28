package com.saile.sxtream.core.sync.lan

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.EpisodeRef
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.sync.SyncCrypto
import com.saile.sxtream.core.sync.SyncMerger
import com.saile.sxtream.core.sync.SyncSnapshot
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Contrato com o add-on do Kodi (s_Xtream_Addon, `tests/test_lan_sync.py` usa o mesmo vetor). */
class KodiInteropTest {
    private val account = Account("http://painel.exemplo:8080", "bruno", "segredo123")

    @Test
    fun `decifra o que o add-on do Kodi cifrou`() {
        assertEquals("62fdb8104b9dd253", SyncCrypto.accountTag(account))
        val payload = ("0c16389ae2c8e2873ae03c37f635350709cfafd05e8777c9306efc5c37232184a5c90ed335ab9f6b41272b30d4f76c" +
            "21b991e51a75895790f44637462be78bc8").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val plain = SyncCrypto.decrypt(payload, SyncCrypto.deriveKey(account), SyncCrypto.accountTag(account))
        assertNotNull(plain)
        assertEquals("""{"origem":"kodi","título":"Ação"}""", String(plain, Charsets.UTF_8))
    }

    @Test
    fun `dados do Kodi não mexem no perfil principal`() {
        val kodi = Json { ignoreUnknownKeys = true }.decodeFromString<SyncSnapshot>(
            """{"deviceId":"kodi_1","generatedAtMillis":9000,"favorites":[{"profileId":"main","itemKey":"live:1",
            "kind":"LIVE","itemId":"1","title":"Globo","iconUrl":"","addedAtMillis":5000}],"progress":[{"profileId":"main",
            "itemKey":"episode:201","kind":"SERIES","itemId":"20","title":"Dark","iconUrl":"","positionMs":60000,
            "durationMs":3000000,"completed":false,"updatedAtMillis":5000,"episode":{"id":"201","extension":"mkv",
            "season":1,"number":3,"title":"Passado e presente"}}],"removedFavorites":[]}""",
        )
        val main = Profile.MAIN.copy(name = "Bruno")
        val merged = SyncMerger.merge(SyncSnapshot("celular", 1_000L, profiles = listOf(main)), kodi)

        assertEquals(listOf(main), merged.profiles)
        assertEquals("live:1", merged.favorites.single().itemKey)
        assertEquals(EpisodeRef("201", "mkv", 1, 3, "Passado e presente"), merged.progress.single().episode)
    }

    @Test
    fun `entre adicionar e remover vale o mais recente`() {
        val fav = Favorite(Profile.MAIN_ID, "live:1", MediaKind.LIVE, "1", "Globo", "", 1_000L)
        val removal = FavoriteRemoval(Profile.MAIN_ID, "live:1", 2_000L)
        fun merge(added: Long): SyncSnapshot = SyncMerger.merge(
            SyncSnapshot("a", 1L, favorites = listOf(fav.copy(addedAtMillis = added))),
            SyncSnapshot("b", 2L, removedFavorites = listOf(removal)),
        )
        assertEquals(emptyList(), merge(1_000L).favorites)
        assertEquals(listOf(removal), merge(1_000L).removedFavorites)
        assertEquals(1, merge(3_000L).favorites.size)
        assertEquals(emptyList(), merge(3_000L).removedFavorites)
    }
}
