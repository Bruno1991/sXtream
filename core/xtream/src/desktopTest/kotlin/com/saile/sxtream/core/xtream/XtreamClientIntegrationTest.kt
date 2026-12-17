package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountStatus
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.test.runTest
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class XtreamClientIntegrationTest {
    @Test
    fun `integra login, categorias, streams, detalhes e EPG contra mock-xtream real`() = runTest {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = port))
        }.start(wait = false)

        val client = XtreamClient()
        try {
            val account = Account(server = "http://127.0.0.1:$port", username = "teste", password = "teste123")
            val login = client.login(account)
            assertIs<AppResult.Ok<*>>(login)
            assertEquals(AccountStatus.ACTIVE, (login as AppResult.Ok).value.status)

            val cats = client.categories(account, MediaKind.LIVE) as AppResult.Ok
            assertTrue(cats.value.any { it.title.contains("Jogos do Dia") })

            val streams = client.items(account, MediaKind.LIVE, categoryId = "2") as AppResult.Ok
            // Separador "##### JOGOS DE HOJE #####" deve ser filtrado; sobra só o jogo
            assertEquals(1, streams.value.size)
            assertTrue(streams.value[0].title.contains("Flamengo"))

            val series = client.seriesInfo(account, "301") as AppResult.Ok
            assertEquals(2, series.value.seasons.first().episodes.size)

            val epg = client.shortEpg(account, "101") as AppResult.Ok
            assertEquals(2, epg.value.size)
            assertTrue(epg.value[0].title.contains("Jornal da Noite"))

            assertTrue(client.liveUrl(account, "101", LiveFormat.M3U8).endsWith("/live/teste/teste123/101.m3u8"))

            val badLogin = client.login(account.copy(password = "errada"))
            assertIs<AppResult.Err>(badLogin)
        } finally {
            client.close()
            server.stop(200, 500)
        }
    }
}
