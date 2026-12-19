package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.test.runTest
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Painel falso cujas respostas o teste troca entre uma chamada e outra. */
private class FakePanel {
    val port = ServerSocket(0).use { it.localPort }
    var liveCategories = """[{"category_id":"1","category_name":"Abertos"}]"""
    var liveStreams = "[]"
    var vodCategories = "[]"
    var vodStreams = "[]"

    private val server: EmbeddedServer<*, *> = embeddedServer(CIO, host = "127.0.0.1", port = port) {
        routing {
            get("/player_api.php") {
                val body = when (call.request.queryParameters["action"]) {
                    null -> AUTH
                    "get_live_categories" -> liveCategories
                    "get_live_streams" -> liveStreams
                    "get_vod_categories" -> vodCategories
                    "get_vod_streams" -> vodStreams
                    else -> "[]"
                }
                call.respondText(body, ContentType.Application.Json)
            }
        }
    }.start(wait = false)

    fun stop() = server.stop(100, 500)

    companion object {
        private val AUTH = """{"user_info":{"username":"u","auth":1,"status":"Active","exp_date":"${
            System.currentTimeMillis() / 1000 + 86_400
        }","max_connections":"1","active_cons":"0"},"server_info":{}}"""
    }
}

private fun channels(count: Int, categoryId: String = "1", firstId: Int = 1): String =
    (firstId until firstId + count).joinToString(prefix = "[", postfix = "]") { i ->
        """{"num":$i,"name":"Canal $i","stream_id":$i,"category_id":"$categoryId"}"""
    }

class CatalogLoadTest {
    private val panel = FakePanel()
    private val db = createDatabase(DatabaseDriverFactory().createDriver())
    private val session = SXtreamSession(
        vault = InMemorySecretVault(),
        catalog = CatalogStore(db),
        userData = UserDataStore(db),
        client = XtreamClient(),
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
        assertEquals(6_000, live().second.size)
        // Segunda abertura com cache fresco (sem rede).
        assertEquals(6_000, live().second.size)
    }

    @Test
    fun `resposta que não é JSON não apaga o catálogo salvo`() = runTest {
        panel.liveStreams = channels(3)
        login()
        assertEquals(3, live().second.size)

        panel.liveStreams = "<html>manutenção</html>"
        assertEquals(3, live(force = true).second.size)
        // E o cache continua lá na abertura seguinte.
        assertEquals(3, live().second.size)
    }

    @Test
    fun `lista vazia do servidor não apaga o catálogo salvo`() = runTest {
        panel.liveStreams = channels(3)
        login()
        live()

        panel.liveStreams = "[]"
        assertEquals(3, live(force = true).second.size)
    }

    @Test
    fun `perfil infantil sem categoria infantil no painel não vê nada`() = runTest {
        panel.liveStreams = channels(3)
        login()
        val kids = (session.createProfile("Kids", AvatarId.entries.first(), kids = true) as AppResult.Ok).value
        session.selectProfile(kids.id)
        assertEquals(0, live().second.size)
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
        assertEquals(0, live().second.size)
        assertEquals(1, (session.loadCatalog(MediaKind.VOD) as AppResult.Ok).value.second.size)
    }
}
