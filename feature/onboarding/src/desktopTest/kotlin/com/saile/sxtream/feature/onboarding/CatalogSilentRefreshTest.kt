package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogSilentRefreshTest {
    private class FakeClock(@Volatile var now: Long = System.currentTimeMillis()) : AppClock {
        override fun nowEpochMillis() = now
        override fun monotonicMillis() = now
    }

    private val panel = FakePanel()
    private val clock = FakeClock()
    private var unmetered = true
    private val session = createDatabase(DatabaseDriverFactory().createDriver()).let { db ->
        SXtreamSession(
            vault = InMemorySecretVault(),
            catalog = CatalogStore(db),
            userData = UserDataStore(db),
            client = XtreamClient(),
            clock = clock,
            allowBackgroundRefresh = { unmetered },
            guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"),
        )
    }

    @AfterTest
    fun cleanup() = panel.stop()

    private suspend fun login(user: String = "u") {
        val res = session.saveAccount(Account(server = "http://127.0.0.1:${panel.port}", username = user, password = "p"))
        assertTrue(res is AppResult.Ok, "login falhou: $res")
    }

    private suspend fun live(force: Boolean = false) =
        (session.loadCatalog(MediaKind.LIVE, forceRefresh = force) as AppResult.Ok).value

    private suspend fun awaitVersionAfter(version: Long) = withTimeout(10_000) {
        session.catalogVersions.first { (it[MediaKind.LIVE] ?: 0L) > version }
    }

    @Test
    fun `catálogo velho abre na hora e se atualiza por trás`() = runBlocking {
        panel.liveStreams = channels(3)
        login()
        live()

        clock.now += 30L * 86_400_000L
        panel.liveStreams = channels(3, firstId = 2) // sai o 1, entra o 4
        panel.gate = CompletableDeferred()

        // O painel está travado: só responde rápido quem não espera a rede.
        val opened = withTimeout(3_000) { live() }
        assertEquals(listOf("1", "2", "3"), opened.items.map { it.id })

        panel.gate?.complete(Unit)
        awaitVersionAfter(opened.version)
        assertEquals(listOf("2", "3", "4"), live().items.map { it.id })
    }

    @Test
    fun `em rede tarifada só atualiza pelo botão`() = runBlocking {
        panel.liveStreams = channels(2)
        login()
        live()

        clock.now += 86_400_000L
        unmetered = false
        panel.liveStreams = channels(5)
        val before = panel.listRequests.get()
        assertEquals(2, live().items.size)
        delay(300)
        assertEquals(before, panel.listRequests.get())

        assertEquals(5, live(force = true).items.size)
    }

    @Test
    fun `conferência sem novidade não avisa as telas`() = runBlocking {
        panel.liveStreams = channels(2)
        login()
        val version = live().version
        assertEquals(version, live(force = true).version)
    }

    @Test
    fun `lista da conta antiga não entra no catálogo da nova`() = runBlocking {
        panel.liveStreams = channels(2)
        login()
        live()
        clock.now += 86_400_000L
        panel.gate = CompletableDeferred()
        val before = panel.listRequests.get()
        live()
        withTimeout(5_000) { while (panel.listRequests.get() == before) delay(10) }

        login(user = "outra")
        panel.gate?.complete(Unit)
        delay(500)
        assertEquals(0, session.catalog.getMediaItems(MediaKind.LIVE).size)
    }

    @Test
    fun `limpar o cache durante a conferência não deixa catálogo pela metade`() = runBlocking {
        panel.liveStreams = channels(3)
        login()
        live()
        clock.now += 86_400_000L
        panel.liveStreams = channels(4)
        panel.gate = CompletableDeferred()
        val before = panel.listRequests.get()
        live()
        withTimeout(5_000) { while (panel.listRequests.get() == before) delay(10) }

        session.clearCatalog()
        panel.gate?.complete(Unit)
        delay(500)
        assertEquals(0, session.catalog.getMediaItems(MediaKind.LIVE).size)
        assertEquals(4, live().items.size)
    }

    @Test
    fun `painel sem numeração mantém a ordem da lista`() = runBlocking {
        fun list(vararg ids: Int) = ids.joinToString(prefix = "[", postfix = "]") {
            """{"name":"Canal $it","stream_id":$it,"category_id":"1"}"""
        }
        panel.liveStreams = list(5, 2)
        login()
        live()
        panel.liveStreams = list(9, 5, 2)
        assertEquals(listOf("9", "5", "2"), live(force = true).items.map { it.id })
    }

    @Test
    fun `painel fora do ar não recebe uma tentativa por tela aberta`() = runBlocking {
        panel.liveStreams = channels(2)
        login()
        live()
        clock.now += 86_400_000L
        panel.liveCategories = "indisponível"
        val before = panel.listRequests.get()
        repeat(5) {
            live()
            delay(100)
        }
        assertEquals(before + 1, panel.listRequests.get())
    }
}
