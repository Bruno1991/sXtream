package com.saile.sxtream.core.sync.lan

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.sync.SyncCrypto
import com.saile.sxtream.core.sync.SyncMerger
import com.saile.sxtream.core.sync.SyncSnapshot
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanSyncTest {

    @Test
    fun `criptografia derivada da conta protege payload e rejeita senha diferente`() {
        val accA = Account("http://painel.exemplo:8080", "bruno", "segredo123")
        val accB = Account("http://painel.exemplo:8080", "bruno", "outraSenha")

        val tagA = SyncCrypto.accountTag(accA)
        val tagB = SyncCrypto.accountTag(accB)
        assertNotEquals(tagA, tagB)
        assertFalse(tagA.contains("segredo123"))

        val keyA = SyncCrypto.deriveKey(accA)
        val keyB = SyncCrypto.deriveKey(accB)
        val plain = """{"perfil":"Kids","favorito":"Globo"}""".toByteArray(Charsets.UTF_8)

        val cipher = SyncCrypto.encrypt(plain, keyA, tagA)
        assertFalse(String(cipher, Charsets.ISO_8859_1).contains("Globo"))

        val decrypted = SyncCrypto.decrypt(cipher, keyA, tagA)
        assertNotNull(decrypted)
        assertEquals(String(plain, Charsets.UTF_8), String(decrypted, Charsets.UTF_8))

        // Chave diferente não decifra
        assertNull(SyncCrypto.decrypt(cipher, keyB, tagA))
        // AAD diferente não decifra
        assertNull(SyncCrypto.decrypt(cipher, keyA, tagB))
    }

    @Test
    fun `merge combina perfis favoritos e progresso mais recente sem duplicatas`() {
        val local = SyncSnapshot(
            deviceId = "tv_sala",
            generatedAtMillis = 1_000L,
            profiles = listOf(Profile.MAIN),
            favorites = listOf(
                Favorite(Profile.MAIN_ID, "live:1", MediaKind.LIVE, "1", "Globo", "", 100L),
            ),
            progress = listOf(
                PlaybackProgress(Profile.MAIN_ID, "vod:10", MediaKind.VOD, "10", "Filme A", "", null, 30_000L, 120_000L, false, 500L),
            ),
        )
        val remote = SyncSnapshot(
            deviceId = "celular",
            generatedAtMillis = 2_000L,
            profiles = listOf(
                Profile.MAIN,
                Profile("p_kids", "Kids", AvatarId.DINOSAUR, kids = true, sortOrder = 1),
            ),
            favorites = listOf(
                Favorite(Profile.MAIN_ID, "live:2", MediaKind.LIVE, "2", "SporTV", "", 200L),
            ),
            progress = listOf(
                PlaybackProgress(Profile.MAIN_ID, "vod:10", MediaKind.VOD, "10", "Filme A", "", null, 95_000L, 120_000L, false, 1_500L),
            ),
        )

        val merged = SyncMerger.merge(local, remote)
        assertEquals(2, merged.profiles.size)
        assertEquals(2, merged.favorites.size)
        assertEquals(1, merged.progress.size)
        assertEquals(95_000L, merged.progress.first().positionMs)
    }

    @Test
    fun `dois motores LanSyncEngine trocam dados bidirecionalmente cifrados sobre TCP`() = runTest {
        val account = Account("http://painel.exemplo:8080", "bruno", "senhaForte")
        val wrongAccount = Account("http://painel.exemplo:8080", "bruno", "senhaErrada")

        var snapA = SyncSnapshot(
            deviceId = "tv_box",
            generatedAtMillis = 1_000L,
            profiles = listOf(Profile.MAIN),
            favorites = listOf(Favorite(Profile.MAIN_ID, "live:1", MediaKind.LIVE, "1", "Canal TV", "", 100L)),
        )
        var snapB = SyncSnapshot(
            deviceId = "celular",
            generatedAtMillis = 2_000L,
            profiles = listOf(Profile.MAIN, Profile("p_2", "Filhos", AvatarId.CAT, kids = true, sortOrder = 1)),
            favorites = listOf(Favorite(Profile.MAIN_ID, "vod:5", MediaKind.VOD, "5", "Filme Celular", "", 200L)),
        )

        val engineA = LanSyncEngine(deviceId = "tv_box", discoveryPort = 48_691)
        val engineB = LanSyncEngine(deviceId = "celular", discoveryPort = 48_692)
        try {
            engineA.start(
                accountProvider = { account },
                snapshotProvider = { snapA },
                onMerged = { snapA = it },
            )
            assertTrue(engineA.listeningTcpPort > 0)

            // Dispositivo com conta diferente é rejeitado
            val rejected = engineB.syncWithPeer("127.0.0.1", engineA.listeningTcpPort, wrongAccount, snapB)
            assertNull(rejected)

            // Dispositivo com a mesma conta troca e mescla nos dois lados!
            val mergedOnB = engineB.syncWithPeer("127.0.0.1", engineA.listeningTcpPort, account, snapB)
            assertNotNull(mergedOnB)
            assertEquals(2, mergedOnB.profiles.size)
            assertEquals(2, mergedOnB.favorites.size)
            assertEquals(2, snapA.profiles.size)
            assertEquals(2, snapA.favorites.size)
        } finally {
            engineA.stop()
            engineB.stop()
        }
    }
}
