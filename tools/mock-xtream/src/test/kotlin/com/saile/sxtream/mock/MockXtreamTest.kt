package com.saile.sxtream.mock

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MockXtreamTest {
    @Test
    fun `autentica com teste e teste123 e recusa senha invalida`() = testApplication {
        application { mockXtreamModule() }

        val ok = client.get("/player_api.php?username=teste&password=teste123")
        assertEquals(HttpStatusCode.OK, ok.status)
        assertTrue(ok.bodyAsText().contains("\"auth\": 1"))

        val bad = client.get("/player_api.php?username=teste&password=errada")
        assertEquals(HttpStatusCode.OK, bad.status)
        assertTrue(bad.bodyAsText().contains("\"auth\":0"))
    }

    @Test
    fun `responde categorias, streams, detalhes, EPG base64, XMLTV e fluxo HLS ou TS`() = testApplication {
        application { mockXtreamModule() }

        val cats = client.get("/player_api.php?username=teste&password=teste123&action=get_live_categories")
        assertTrue(cats.bodyAsText().contains("Jogos do Dia"))

        val streams = client.get("/player_api.php?username=teste&password=teste123&action=get_live_streams&category_id=2")
        assertTrue(streams.bodyAsText().contains("Flamengo x Palmeiras"))

        val epg = client.get("/player_api.php?username=teste&password=teste123&action=get_short_epg&stream_id=101")
        assertTrue(epg.bodyAsText().contains("epg_listings"))

        val xmltv = client.get("/xmltv.php?username=teste&password=teste123")
        assertEquals(HttpStatusCode.OK, xmltv.status)
        assertTrue(xmltv.bodyAsText().contains("<programme"))

        val hls = client.get("/live/teste/teste123/101.m3u8")
        assertEquals(HttpStatusCode.OK, hls.status)
        assertTrue(hls.bodyAsText().contains("#EXTM3U"))

        val forbidden = client.get("/live/teste/errada/101.ts")
        assertEquals(HttpStatusCode.Unauthorized, forbidden.status)
    }

    @Test
    fun `modo quirky devolve info vazio e episodios em lista`() = testApplication {
        application { mockXtreamModule(MockXtreamConfig(quirkyResponses = true)) }

        val vod = client.get("/player_api.php?username=teste&password=teste123&action=get_vod_info&vod_id=201")
        assertTrue(vod.bodyAsText().contains("\"info\":[]"))

        val series = client.get("/player_api.php?username=teste&password=teste123&action=get_series_info&series_id=301")
        assertTrue(series.bodyAsText().contains("\"episodes\":["))
    }
}
