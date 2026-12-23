package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.AccountStatus
import com.saile.sxtream.core.model.GameState
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Quality
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XtreamCoreTest {
    @Test
    fun `parseServerInput aceita host simples, URL com porta e link M3U completo`() {
        val host = parseServerInput("painel.tv:8080/")
        assertEquals("http://painel.tv:8080", host.server)
        assertEquals("", host.username)

        val m3u = parseServerInput("https://cdn.painel.tv:443/get.php?username=bruno&password=s%40123&type=m3u_plus")
        assertEquals("https://cdn.painel.tv", m3u.server)
        assertEquals("bruno", m3u.username)
        assertEquals("s@123", m3u.password)
    }

    @Test
    fun `limpeza de titulos, qualidade, ano, separadores, mojibake e busca sem acento`() {
        assertEquals("Globo FHD", cleanChannelTitle("BR | Globo FHD"))
        assertEquals(Quality.UHD_4K, qualityOf("Filme [4K]"))
        assertEquals("Missão Impossível", cleanMediaTitle("BR - Missão Impossível (2025) [4K]"))
        assertEquals("2025", extractYear("Missão Impossível (2025) [4K]"))
        assertTrue(isSeparatorName("##### JOGOS DE HOJE #####"))
        assertFalse(isSeparatorName("Globo HD"))
        assertEquals("acao emocao", searchKey("Ação & Emoção!"))
        assertTrue(naturalCompare("Temporada 2", "Temporada 10") < 0)
    }

    @Test
    fun `Jogos do Dia extrai times, horario e calcula estado`() {
        assertTrue(isGamesCategory("BR | Jogos do Dia"))
        val game = parseGame("Flamengo x Palmeiras 21:30 [4K]", "Brasileirão")
        assertNotNull(game)
        assertEquals("Flamengo", game.homeTeam)
        assertEquals("Palmeiras", game.awayTeam)
        assertEquals("21:30", game.hour)
        assertEquals(GameState.UPCOMING, gameState("21:30", 20, 0))
        assertEquals(GameState.LIVE, gameState("21:30", 22, 0))
        assertEquals(GameState.ENDED, gameState("21:30", 23, 55))
        assertEquals("FLA", teamInitials("Flamengo"))
    }

    @Test
    fun `parse tolerante lida com info vazio, episodios em lista, base64 e bloqueio SSRF em server_info`() {
        val auth = XtreamParser.parseAuth(
            """{"user_info":{"auth":"1","status":"Active","allowed_output_formats":["m3u8","ts"]},"server_info":{"url":"127.0.0.1","port":"8080"}}""",
            nowMillis = 1_700_000_000_000L,
        )
        assertNotNull(auth)
        assertEquals(AccountStatus.ACTIVE, auth.status)
        assertNull(auth.streamBase) // loopback rejeitado

        val validServer = XtreamParser.parseAuth(
            """{"user_info":{"auth":true,"status":"Active"},"server_info":{"url":"edge.exemplo.tv","port":"8080","server_protocol":"http"}}""",
            nowMillis = 1_700_000_000_000L,
        )
        assertEquals("http://edge.exemplo.tv:8080", validServer?.streamBase)

        val quirkyMovie = XtreamParser.parseMovieInfo("""{"info":[],"movie_data":{"container_extension":"mkv"}}""")
        assertEquals("mkv", quirkyMovie.extension)
        assertEquals("", quirkyMovie.plot)

        val quirkySeries = XtreamParser.parseSeriesInfo(
            """{"seasons":[],"info":[],"episodes":[{"id":"50","episode_num":"2","season":1,"title":"Segundo"},{"id":"49","episode_num":"1","season":1,"title":"Primeiro"}]}""",
        )
        assertEquals(1, quirkySeries.seasons.size)
        assertEquals(listOf("49", "50"), quirkySeries.seasons[0].episodes.map { it.id })

        val epg = XtreamParser.parseShortEpg(
            """{"epg_listings":[{"title":"Sm9ybmFs","start_timestamp":"1700000000","stop_timestamp":"1700003600"}]}""",
        )
        assertEquals(1, epg.size)
        assertEquals("Jornal", epg[0].title)

        val cats = XtreamParser.parseCategories("""[{"category_id":"99","category_name":"Adulto +18"}]""", MediaKind.LIVE)
        assertTrue(cats[0].adult)
    }

    @Test
    fun `jogo com numeração, símbolo e time com hífen`() {
        val numbered = assertNotNull(parseGame("(01) ⏰ 16:45 • Monza x Fiorentina"))
        assertEquals(listOf("Monza", "Fiorentina", "16:45"), listOf(numbered.homeTeam, numbered.awayTeam, numbered.hour))

        val hyphen = assertNotNull(parseGame("Brasileirão - Atlético-MG x Botafogo-SP - 19h30"))
        assertEquals("Atlético-MG", hyphen.homeTeam)
        assertEquals("Botafogo-SP", hyphen.awayTeam)
        assertEquals("Brasileirão", hyphen.championship)
        assertTrue(isGamesOfDayCategory("CANAIS | JOGOS DO DIA"))
    }

    @Test
    fun `ano com parêntese sem fechar no fim sai do título`() {
        assertEquals("O Falsário", cleanMediaTitle("O Falsário (2026"))
        assertEquals("2026", extractYear("O Falsário (2026"))
        assertEquals("Sala (101", cleanMediaTitle("Sala (101"))
    }
}
