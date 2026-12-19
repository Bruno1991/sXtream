package com.saile.sxtream.feature.onboarding

import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

/** Painel falso cujas respostas o teste troca entre uma chamada e outra. */
internal class FakePanel {
    val port = ServerSocket(0).use { it.localPort }
    var liveCategories = """[{"category_id":"1","category_name":"Abertos"}]"""
    var liveStreams = "[]"
    var vodCategories = "[]"
    var vodStreams = "[]"

    /** Segura as respostas de listas até o teste liberar (painel lento). */
    @Volatile var gate: CompletableDeferred<Unit>? = null

    /** Segura só a lista completa de filmes (a da categoria responde normalmente). */
    @Volatile var fullVodGate: CompletableDeferred<Unit>? = null
    val listRequests = AtomicInteger()

    private val server: EmbeddedServer<*, *> = embeddedServer(CIO, host = "127.0.0.1", port = port) {
        routing {
            get("/player_api.php") {
                if (call.request.queryParameters["action"] != null) {
                    listRequests.incrementAndGet()
                    gate?.await()
                }
                val category = call.request.queryParameters["category_id"]
                if (call.request.queryParameters["action"] == "get_vod_streams" && category == null) fullVodGate?.await()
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

internal fun channels(count: Int, categoryId: String = "1", firstId: Int = 1): String =
    (firstId until firstId + count).joinToString(prefix = "[", postfix = "]") { i ->
        """{"num":$i,"name":"Canal $i","stream_id":$i,"category_id":"$categoryId"}"""
    }
