package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.core.xtream.withVariant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LiveCardsGuideBackupTest {
    private class FakeClock(@Volatile var now: Long = 1_798_500_000_000L) : AppClock {
        override fun nowEpochMillis() = now
        override fun monotonicMillis() = now
    }

    private val panel = FakePanel().apply {
        liveStreams = """[
            {"num":1,"name":"ESPN FHD","stream_id":1,"category_id":"1"},
            {"num":2,"name":"ESPN HD","stream_id":2,"category_id":"1","epg_channel_id":"espn.br"},
            {"num":3,"name":"ESPN SD","stream_id":3,"category_id":"1"},
            {"num":4,"name":"Globo HD","stream_id":4,"category_id":"1"}]"""
    }
    private val clock = FakeClock()

    /** Começa em rede cobrada: o guia só é baixado quando o teste pede. */
    @Volatile private var unmetered = false
    private val session = newSession()

    private fun newSession() = createDatabase(DatabaseDriverFactory().createDriver()).let { db ->
        SXtreamSession(
            vault = InMemorySecretVault(),
            catalog = CatalogStore(db),
            userData = UserDataStore(db),
            client = XtreamClient(),
            clock = clock,
            allowBackgroundRefresh = { unmetered },
            guideSource = GuideSource(claroUrl = panel.claroUrl),
        )
    }

    @AfterTest
    fun cleanup() = panel.stop()

    private suspend fun SXtreamSession.open(user: String = "u"): List<LiveChannel> {
        assertIs<AppResult.Ok<*>>(saveAccount(Account("http://127.0.0.1:${panel.port}", user, "senhasecreta")))
        return cards()
    }

    private suspend fun SXtreamSession.cards() =
        assertIs<AppResult.Ok<CatalogSnapshot>>(loadCatalog(MediaKind.LIVE)).value.items.filterIsInstance<LiveChannel>()

    private fun SXtreamSession.favorites() = userData.getFavorites(Profile.MAIN_ID)

    private fun claro(title: String, channel: String = "ESPN"): String {
        val start = clock.now / 1000 - 600
        return """{"response":{"liveChannels":[{"name":"$channel","schedules":[
            {"title":"$title","startTime":$start,"endTime":${start + 3600}},
            {"title":"Seguinte","startTime":${start + 3600},"endTime":${start + 7200}}]}]}}"""
    }

    @Test
    fun `lista, categoria e busca mostram um cartão por canal e seguem o limite`() = runBlocking {
        val cards = session.open()
        assertEquals(listOf("ESPN" to "1", "Globo" to "4"), cards.map { it.title to it.id })
        assertEquals(listOf("1"), session.categoryItems(MediaKind.LIVE, "1", limit = 1).map { it.id })
        assertEquals(listOf("1"), session.searchGlobal("espn").map { it.id })

        val before = session.viewKey(MediaKind.LIVE)
        session.updatePrefs { it.copy(liveBandwidthMbps = 6) }
        assertEquals("2", session.cards().first().id)
        assertTrue(before != session.viewKey(MediaKind.LIVE), "a tela aberta precisa saber que o limite mudou")
    }

    @Test
    fun `favoritar vale para o canal em qualquer qualidade`() = runBlocking {
        val espn = session.open().first()
        assertTrue(session.toggleFavorite(espn.withVariant("3")!!))
        assertEquals("ESPN SD", session.favorites().single().title)
        assertFalse(session.toggleFavorite(espn), "outra qualidade do mesmo canal tira da lista")
        assertTrue(session.favorites().isEmpty())
    }

    @Test
    fun `guia vem da Claro, e a falha seguinte mantém o salvo`() = runBlocking {
        val cards = session.open()
        panel.claro = claro("Futebol")
        assertIs<AppResult.Ok<Unit>>(session.refreshGuide())
        val keys = session.guideKeys(cards)
        assertEquals("Futebol", session.guideNowNext(keys)["live:1"]?.current?.title)
        assertEquals(listOf("Futebol", "Seguinte"), session.channelEpg(cards.first()).first.map { it.title })
        assertEquals(null, session.guideNowNext(keys)["live:4"])

        panel.claro = null
        assertIs<AppResult.Err>(session.refreshGuide())
        assertEquals("Futebol", session.guideNowNext(keys)["live:1"]?.current?.title)
    }

    @Test
    fun `sem a Claro usa o XMLTV do painel`() = runBlocking {
        val cards = session.open()
        val format = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.ROOT)
        fun at(minutes: Int) = format.format(java.util.Date(clock.now + minutes * 60_000L))
        panel.xmltv = """<!DOCTYPE tv SYSTEM "xmltv.dtd"><tv>
            <programme start="${at(-10)}" stop="${at(50)}" channel="espn.br"><title>Do painel</title></programme></tv>"""
        assertIs<AppResult.Ok<Unit>>(session.refreshGuide())
        assertEquals("Do painel", session.guideNowNext(session.guideKeys(cards))["live:1"]?.current?.title)
    }

    @Test
    fun `guia sozinho só em rede sem cobrança e respeitando a validade`() = runBlocking {
        panel.claro = claro("Futebol")
        session.open()
        delay(300)
        assertEquals(0, panel.guideRequests.get(), "rede cobrada")

        unmetered = true
        session.cards()
        withTimeout(10_000) { session.guide.version.first { it > 0 } }
        clock.now += 3_600_000L
        session.cards()
        delay(300)
        assertEquals(1, panel.guideRequests.get(), "ainda na validade")

        session.setGuideEnabled(false)
        withTimeout(10_000) { while (session.guide.updatedAtMillis() != null) delay(10) }
    }

    @Test
    fun `backup vai e volta sem levar credencial`() = runBlocking {
        val cards = session.open(user = "usuariosecreto")
        session.toggleFavorite(cards.first())
        session.toggleFavorite(cards.last())
        val text = assertIs<AppResult.Ok<String>>(session.exportFavorites()).value
        for (secret in listOf("usuariosecreto", "senhasecreta", "127.0.0.1")) assertFalse(secret in text, secret)

        val other = newSession()
        other.open(user = "usuariosecreto")
        assertEquals(2, assertIs<AppResult.Ok<Int>>(other.importFavorites(text)).value)
        assertEquals(session.favorites().map { it.itemKey }, other.favorites().map { it.itemKey })
        assertEquals(0, assertIs<AppResult.Ok<Int>>(other.importFavorites(text)).value, "repetir não duplica")
    }

    @Test
    fun `backup de outra conta ou arquivo qualquer é recusado`() = runBlocking {
        session.toggleFavorite(session.open(user = "um").first())
        val text = assertIs<AppResult.Ok<String>>(session.exportFavorites()).value
        val other = newSession().also { it.open(user = "dois") }
        for (bad in listOf(text, "", "{}", "[1]", "não é json", text.replace("\"protocol_version\":1", "\"protocol_version\":2"))) {
            assertIs<AppResult.Err>(other.importFavorites(bad))
        }
        assertTrue(other.favorites().isEmpty())
    }

    @Test
    fun `abre o backup gravado pelo add-on do Kodi`() = runBlocking {
        session.open(user = "usuario")
        // Marca da conta calculada pelo hashlib do Python, como em app/backup.py.
        val file = """{"protocol_version": 1, "addon_id": "plugin.video.sxtream",
            "account": "00112233445566778899aabbccddeeff$7ef164bfb7cae4e599359d3215af76e9c2770109a1aae0f969c619dbd97c0a5a",
            "exported_at": "2026-12-28T10:00:00Z", "entities": [
              {"entity": "favorite", "profile": "main", "scope": "live", "key": "4", "updated_at": "2026-12-28T10:00:00Z"},
              {"entity": "favorite", "profile": "main", "scope": "live", "key": "999", "updated_at": "2026-12-28T10:00:00Z"}]}"""
        assertEquals(1, assertIs<AppResult.Ok<Int>>(session.importFavorites(file)).value)
        assertEquals("live:4", session.favorites().single().itemKey)
    }
}
