package com.saile.sxtream.mock

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.cio.CIO
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

data class MockXtreamConfig(
    val host: String = "127.0.0.1",
    val port: Int = 8790,
    val username: String = "teste",
    val password: String = "teste123",
    /** Quando verdadeiro, simula peculiaridades reais de painéis Xtream (info: [], números como texto, etc.). */
    val quirkyResponses: Boolean = false,
)

private fun b64(text: String): String =
    Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

fun Application.mockXtreamModule(config: MockXtreamConfig = MockXtreamConfig()) {
    routing {
        get("/player_api.php") {
            val user = call.request.queryParameters["username"].orEmpty()
            val pass = call.request.queryParameters["password"].orEmpty()
            if (user != config.username || pass != config.password) {
                call.respondText(
                    """{"user_info":{"auth":0,"status":"Invalid","message":"Credenciais inválidas"}}""",
                    ContentType.Application.Json,
                    HttpStatusCode.OK,
                )
                return@get
            }

            val action = call.request.queryParameters["action"]
            val nowSec = System.currentTimeMillis() / 1000L
            val json = when (action) {
                null, "" -> authJson(config, nowSec)
                "get_live_categories" -> LIVE_CATEGORIES_JSON
                "get_live_streams" -> liveStreamsJson(call.request.queryParameters["category_id"])
                "get_vod_categories" -> VOD_CATEGORIES_JSON
                "get_vod_streams" -> vodStreamsJson(call.request.queryParameters["category_id"])
                "get_vod_info" -> vodInfoJson(config.quirkyResponses)
                "get_series_categories" -> SERIES_CATEGORIES_JSON
                "get_series" -> seriesJson(call.request.queryParameters["category_id"])
                "get_series_info" -> seriesInfoJson(config.quirkyResponses)
                "get_short_epg" -> shortEpgJson(nowSec)
                else -> "[]"
            }
            call.respondText(json, ContentType.Application.Json)
        }

        get("/xmltv.php") {
            val user = call.request.queryParameters["username"].orEmpty()
            val pass = call.request.queryParameters["password"].orEmpty()
            if (user != config.username || pass != config.password) {
                call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                return@get
            }
            call.respondText(xmltv(System.currentTimeMillis()), ContentType.Application.Xml)
        }

        get("/live/{user}/{pass}/{file}") {
            if (!validStreamAuth(call.parameters["user"], call.parameters["pass"], config)) {
                call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                return@get
            }
            val file = call.parameters["file"].orEmpty()
            if (file.endsWith(".m3u8")) {
                val id = file.removeSuffix(".m3u8")
                call.respondText(
                    "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\n/live/${config.username}/${config.password}/$id.ts\n",
                    ContentType.parse("application/vnd.apple.mpegurl"),
                )
            } else {
                // Pacote MPEG-TS mínimo de 188 bytes (sync byte 0x47) para testes de integração.
                val tsPacket = ByteArray(188).apply { this[0] = 0x47 }
                call.respondBytes(tsPacket, ContentType.parse("video/mp2t"))
            }
        }

        get("/movie/{user}/{pass}/{file}") {
            if (!validStreamAuth(call.parameters["user"], call.parameters["pass"], config)) {
                call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                return@get
            }
            call.respondBytes(ByteArray(64), ContentType.Video.MP4)
        }

        get("/series/{user}/{pass}/{file}") {
            if (!validStreamAuth(call.parameters["user"], call.parameters["pass"], config)) {
                call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                return@get
            }
            call.respondBytes(ByteArray(64), ContentType.Video.MP4)
        }
    }
}

private fun validStreamAuth(user: String?, pass: String?, config: MockXtreamConfig): Boolean =
    user == config.username && pass == config.password

private fun authJson(config: MockXtreamConfig, nowSec: Long): String {
    val expSec = nowSec + 30L * 86_400L
    return """
        {
          "user_info": {
            "username": "${config.username}",
            "auth": 1,
            "status": "Active",
            "exp_date": "$expSec",
            "is_trial": "0",
            "active_cons": "0",
            "max_connections": "2",
            "created_at": "${nowSec - 86_400L}",
            "allowed_output_formats": ["m3u8", "ts"]
          },
          "server_info": {
            "url": "${config.host}",
            "port": "${config.port}",
            "https_port": "443",
            "server_protocol": "http",
            "timezone": "America/Sao_Paulo",
            "timestamp_now": $nowSec
          }
        }
    """.trimIndent()
}

private const val LIVE_CATEGORIES_JSON = """[
  {"category_id":"1","category_name":"BR | Abertos","parent_id":0},
  {"category_id":"2","category_name":"BR | Jogos do Dia","parent_id":0},
  {"category_id":"3","category_name":"Infantil | Disney & Kids","parent_id":0},
  {"category_id":"4","category_name":"BR | Esportes","parent_id":0},
  {"category_id":"99","category_name":"Adulto +18","parent_id":0,"is_adult":1}
]"""

private fun liveStreamsJson(categoryId: String?): String {
    val all = listOf(
        "1" to """{"num":1,"name":"BR | Globo FHD","stream_type":"live","stream_id":101,"stream_icon":"","epg_channel_id":"globo.br","category_id":"1","tv_archive":0}""",
        "2" to """{"num":2,"name":"##### JOGOS DE HOJE #####","stream_type":"live","stream_id":102,"stream_icon":"","epg_channel_id":"","category_id":"2","tv_archive":0}""",
        "2" to """{"num":3,"name":"Flamengo x Palmeiras 21:30 [4K]","stream_type":"live","stream_id":103,"stream_icon":"","epg_channel_id":"esp.br","category_id":"2","tv_archive":0}""",
        "3" to """{"num":4,"name":"Disney Channel HD","stream_type":"live","stream_id":104,"stream_icon":"","epg_channel_id":"disney.br","category_id":"3","tv_archive":0}""",
        "4" to """{"num":6,"name":"BR | ESPN 4K","stream_type":"live","stream_id":106,"stream_icon":"","epg_channel_id":"","category_id":"4","tv_archive":0}""",
        "4" to """{"num":7,"name":"BR | ESPN FHD","stream_type":"live","stream_id":107,"stream_icon":"","epg_channel_id":"espn.br","category_id":"4","tv_archive":0}""",
        "4" to """{"num":8,"name":"BR | ESPN HD","stream_type":"live","stream_id":108,"stream_icon":"","epg_channel_id":"espn.br","category_id":"4","tv_archive":0}""",
        "4" to """{"num":9,"name":"BR | ESPN SD","stream_type":"live","stream_id":109,"stream_icon":"","epg_channel_id":"","category_id":"4","tv_archive":0}""",
        "99" to """{"num":5,"name":"Canal Adulto XXX","stream_type":"live","stream_id":199,"stream_icon":"","epg_channel_id":"","category_id":"99","is_adult":1}""",
    )
    val filtered = if (categoryId.isNullOrBlank()) all else all.filter { it.first == categoryId }
    return filtered.joinToString(prefix = "[", postfix = "]") { it.second }
}

private const val VOD_CATEGORIES_JSON = """[
  {"category_id":"10","category_name":"Lançamentos 2026","parent_id":0},
  {"category_id":"11","category_name":"Animação Infantil","parent_id":0}
]"""

private fun vodStreamsJson(categoryId: String?): String {
    val all = listOf(
        "10" to """{"num":1,"name":"Missão Impossível (2025) [4K]","stream_type":"movie","stream_id":201,"stream_icon":"","rating":"8.4","category_id":"10","container_extension":"mp4","added":"1760000000"}""",
        "11" to """{"num":2,"name":"Aventura na Floresta (2024) [HD]","stream_type":"movie","stream_id":202,"stream_icon":"","rating_5based":4.5,"category_id":"11","container_extension":"mp4","added":"1759000000"}""",
    )
    val filtered = if (categoryId.isNullOrBlank()) all else all.filter { it.first == categoryId }
    return filtered.joinToString(prefix = "[", postfix = "]") { it.second }
}

private fun vodInfoJson(quirky: Boolean): String =
    if (quirky) {
        """{"info":[],"movie_data":{"stream_id":"201","name":"Missão Impossível","container_extension":"mp4"}}"""
    } else {
        """{"info":{"plot":"Agente secreto em missão internacional.","genre":"Ação","cast":"Ator A, Ator B","director":"Diretor X","duration_secs":7200,"releasedate":"2025-05-20","rating":"8.4"},"movie_data":{"stream_id":201,"name":"Missão Impossível","container_extension":"mp4"}}"""
    }

private const val SERIES_CATEGORIES_JSON = """[
  {"category_id":"20","category_name":"Séries Populares","parent_id":0},
  {"category_id":"21","category_name":"Desenhos e Animes","parent_id":0}
]"""

private fun seriesJson(categoryId: String?): String {
    val all = listOf(
        "20" to """{"num":1,"name":"Horizonte Sombrio","series_id":301,"cover":"","plot":"Mistério em cidade costeira.","rating":"8.7","category_id":"20","last_modified":"1760000000"}""",
        "21" to """{"num":2,"name":"Turma da Aventura","series_id":302,"cover":"","plot":"Série infantil.","rating":"9.0","category_id":"21","last_modified":"1760000000"}""",
    )
    val filtered = if (categoryId.isNullOrBlank()) all else all.filter { it.first == categoryId }
    return filtered.joinToString(prefix = "[", postfix = "]") { it.second }
}

private fun seriesInfoJson(quirky: Boolean): String =
    if (quirky) {
        """{"seasons":[],"info":[],"episodes":[{"id":"30101","episode_num":"1","season":1,"title":"Piloto","container_extension":"mp4"}]}"""
    } else {
        """{"seasons":[{"season_number":1,"name":"Temporada 1"}],"info":{"name":"Horizonte Sombrio","plot":"Mistério em cidade costeira.","rating":"8.7"},"episodes":{"1":[{"id":"30101","episode_num":1,"season":1,"title":"Episódio 1 — Chegada","container_extension":"mp4","info":{"duration_secs":2700,"plot":"Início da investigação."}},{"id":"30102","episode_num":2,"season":1,"title":"Episódio 2 — Segredos","container_extension":"mp4","info":{"duration_secs":2800,"plot":"Novas pistas surgem."}}],"2":[{"id":"30201","episode_num":1,"season":2,"title":"Episódio 1 — Retorno","container_extension":"mp4","info":{"duration_secs":2700}}]}}"""
    }

private fun shortEpgJson(nowSec: Long): String {
    val start1 = nowSec - 900
    val stop1 = nowSec + 2700
    val start2 = stop1
    val stop2 = start2 + 3600
    return """
        {
          "epg_listings": [
            {
              "id": "1",
              "title": "${b64("Jornal da Noite — Edição Especial")}",
              "description": "${b64("Principais notícias do dia ao vivo.")}",
              "start_timestamp": "$start1",
              "stop_timestamp": "$stop1"
            },
            {
              "id": "2",
              "title": "${b64("Cinema em Casa")}",
              "description": "${b64("Sessão de filmes.")}",
              "start_timestamp": "$start2",
              "stop_timestamp": "$stop2"
            }
          ]
        }
    """.trimIndent()
}

/** Três programas por canal, com um no ar agora; tem a linha DOCTYPE, como nos painéis de verdade. */
private fun xmltv(nowMillis: Long): String {
    val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT)
    fun at(minutes: Int) = format.format(Date(nowMillis + minutes * 60_000L))
    fun programmes(channel: String, vararg titles: String) = titles.withIndex().joinToString("\n") { (i, title) ->
        """<programme start="${at(i * 60 - 20)}" stop="${at(i * 60 + 40)}" channel="$channel"><title>$title</title><desc>Guia do painel.</desc></programme>"""
    }
    return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE tv SYSTEM "xmltv.dtd">
<tv>
  <channel id="globo.br"><display-name>Globo FHD</display-name></channel>
  <channel id="espn.br"><display-name>ESPN</display-name></channel>
  ${programmes("globo.br", "Jornal Nacional", "Novela das 9", "Filme da Noite")}
  ${programmes("espn.br", "Futebol ao Vivo", "SportsCenter", "Linha de Passe")}
</tv>"""
}

fun main(args: Array<String>) {
    val host = args.indexOf("--host").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) } ?: "127.0.0.1"
    val port = args.indexOf("--port").takeIf { it >= 0 }?.let { args.getOrNull(it + 1)?.toIntOrNull() } ?: 8790
    val quirky = "--quirky" in args
    val config = MockXtreamConfig(host = host, port = port, quirkyResponses = quirky)
    println("mock-xtream rodando em http://${config.host}:${config.port} (usuário ${config.username} / senha ${config.password})")
    embeddedServer(CIO, host = config.host, port = config.port) {
        mockXtreamModule(config)
    }.start(wait = true)
}
