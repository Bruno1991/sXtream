package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogLoadTest {
    private val panel = FakePanel()
    private val db = createDatabase(DatabaseDriverFactory().createDriver())
    private val session = SXtreamSession(
        vault = InMemorySecretVault(),
        catalog = CatalogStore(db),
        userData = UserDataStore(db),
        client = XtreamClient(),
        guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"),
    )

    @AfterTest
    fun cleanup() = panel.stop()

    private suspend fun login() {
        val res = session.saveAccount(Account(server = "http://127.0.0.1:${panel.port}", username = "u", password = "p"))
        assertTrue(res is AppResult.Ok, "login falhou: $res")
    }

    private suspend fun live(force: Boolean = false) =
        (session.loadCatalog(MediaKind.LIVE, forceRefresh = force) as AppResult.Ok).value

    @Test
    fun `catálogo do cache não é cortado em 5000 itens`() = runTest {
        panel.liveStreams = channels(6_000)
        login()
        assertEquals(6_000, live().items.size)
        // Segunda abertura com cache fresco (sem rede).
        assertEquals(6_000, live().items.size)
    }

    @Test
    fun `resposta que não é JSON não apaga o catálogo salvo`() = runTest {
        panel.liveStreams = channels(3)
        login()
        assertEquals(3, live().items.size)

        panel.liveStreams = "<html>manutenção</html>"
        assertEquals(3, live(force = true).items.size)
        // E o cache continua lá na abertura seguinte.
        assertEquals(3, live().items.size)
    }

    @Test
    fun `lista vazia do servidor não apaga o catálogo salvo`() = runTest {
        panel.liveStreams = channels(3)
        login()
        live()

        panel.liveStreams = "[]"
        assertEquals(3, live(force = true).items.size)
    }

    @Test
    fun `perfil infantil sem categoria infantil no painel não vê nada`() = runTest {
        panel.liveStreams = channels(3)
        login()
        val kids = (session.createProfile("Kids", AvatarId.entries.first(), kids = true) as AppResult.Ok).value
        session.selectProfile(kids.id)
        assertEquals(0, live().items.size)
    }

    @Test
    fun `categoria infantil de filmes não libera canal ao vivo com o mesmo id`() = runTest {
        panel.liveCategories = """[{"category_id":"7","category_name":"Notícias"}]"""
        panel.liveStreams = channels(2, categoryId = "7")
        panel.vodCategories = """[{"category_id":"7","category_name":"Infantil"}]"""
        panel.vodStreams = """[{"num":1,"name":"Desenho","stream_id":900,"category_id":"7","container_extension":"mp4"}]"""
        login()
        session.loadCatalog(MediaKind.VOD)
        live()

        val kids = (session.createProfile("Kids", AvatarId.entries.first(), kids = true) as AppResult.Ok).value
        session.selectProfile(kids.id)
        assertEquals(0, live().items.size)
        assertEquals(1, (session.loadCatalog(MediaKind.VOD) as AppResult.Ok).value.items.size)
    }
}
