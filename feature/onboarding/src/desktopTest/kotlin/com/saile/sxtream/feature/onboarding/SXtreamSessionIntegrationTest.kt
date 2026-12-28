package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.test.runTest
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SXtreamSessionIntegrationTest {
    @Test
    fun `login, cache offline-first, perfil infantil, busca FTS4 e PlayRequest contra mock-xtream`() = runTest {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = port))
        }.start(wait = false)

        val driver = DatabaseDriverFactory().createDriver()
        val db = createDatabase(driver)
        val client = XtreamClient()
        val session = SXtreamSession(
            vault = InMemorySecretVault(),
            catalog = CatalogStore(db),
            userData = UserDataStore(db),
            client = client,
            guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"),
        )

        try {
            val acc = Account(server = "http://127.0.0.1:$port", username = "teste", password = "teste123")
            val login = session.saveAccount(acc)
            assertIs<AppResult.Ok<*>>(login)

            val live = session.loadCatalog(MediaKind.LIVE) as AppResult.Ok
            assertTrue(live.value.categories.any { it.title.contains("Jogos do Dia") })
            assertTrue(live.value.items.isNotEmpty())

            val vod = session.loadCatalog(MediaKind.VOD) as AppResult.Ok
            assertTrue(vod.value.items.isNotEmpty())

            // Busca FTS4 sem acento
            val found = session.searchGlobal("missao")
            assertTrue(found.any { it.title.contains("Missão") })

            // Perfil infantil filtra apenas categorias infantis e remove adulto
            val kid = (session.createProfile("Kids", AvatarId.CAPYBARA, kids = true) as AppResult.Ok).value
            session.selectProfile(kid.id)
            val kidsLive = session.loadCatalog(MediaKind.LIVE) as AppResult.Ok
            assertTrue(kidsLive.value.categories.none { it.adult })
            assertTrue(kidsLive.value.categories.all { it.title.contains("Disney") || it.title.contains("Infantil") })

            // PlayRequest ao vivo gera URL primária e fallback TS ↔ HLS
            val channel = live.value.items.filterIsInstance<LiveChannel>().first()
            val req = session.buildLivePlayRequest(channel)
            assertNotNull(req)
            assertNotNull(req.fallbackUrl)
            assertEquals(true, req.live)
        } finally {
            client.close()
            driver.close()
            server.stop(200, 500)
        }
    }
}
