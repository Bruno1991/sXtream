package com.saile.sxtream.core.xtream

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class ParsedServerInput(
    val server: String,
    val username: String,
    val password: String,
)

private val KNOWN_ENDPOINTS = Regex("""/(?:player_api|get|xmltv|panel_api)\.php$""", RegexOption.IGNORE_CASE)
private val SCHEME_RE = Regex("""^[a-z][a-z0-9+.-]*://""", RegexOption.IGNORE_CASE)
private val LOOPBACK_OR_PRIVATE_HOST = Regex(
    """^(?:localhost|127\.\d+\.\d+\.\d+|0\.0\.0\.0|\[::1\]|::1|169\.254\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(?:1[6-9]|2\d|3[01])\.\d+\.\d+)$""",
    RegexOption.IGNORE_CASE,
)

fun isHttpUrl(value: String): Boolean =
    value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)

fun isLoopbackOrPrivateHost(host: String): Boolean =
    LOOPBACK_OR_PRIVATE_HOST.matches(host.trim().lowercase())

private fun safeDecode(value: String): String =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

fun urlEncode(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

/** Normaliza a URL do servidor Xtream (esquema, host minúsculo, porta não-padrão, sem endpoint/barra final). */
fun normalizeServerUrl(input: String): String {
    val raw = input.trim()
    if (raw.isEmpty()) return ""
    val withScheme = if (SCHEME_RE.containsMatchIn(raw)) raw else "http://$raw"
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return ""
    val scheme = uri.scheme?.lowercase() ?: return ""
    if (scheme != "http" && scheme != "https") return ""
    val host = uri.host?.lowercase() ?: return ""
    val portPart = when {
        uri.port <= 0 -> ""
        scheme == "http" && uri.port == 80 -> ""
        scheme == "https" && uri.port == 443 -> ""
        else -> ":${uri.port}"
    }
    val cleanPath = (uri.rawPath ?: "").replace(KNOWN_ENDPOINTS, "").trimEnd('/')
    return "$scheme://$host$portPart$cleanPath"
}

/**
 * Aceita host simples ("painel.com:8080"), URL do painel, link player_api.php ou link M3U completo
 * (".../get.php?username=u&password=p&type=m3u_plus") e extrai servidor, usuário e senha.
 */
fun parseServerInput(input: String): ParsedServerInput {
    val raw = input.trim()
    require(raw.isNotEmpty()) { "Informe a URL do servidor." }
    val withScheme = if (SCHEME_RE.containsMatchIn(raw)) raw else "http://$raw"
    val uri = runCatching { URI(withScheme) }.getOrElse { throw IllegalArgumentException("URL do servidor inválida.") }
    val scheme = uri.scheme?.lowercase().orEmpty()
    require(scheme == "http" || scheme == "https") { "Use um endereço http:// ou https://." }
    require(!uri.host.isNullOrBlank()) { "URL do servidor sem endereço." }

    val params = parseQueryParams(uri.rawQuery.orEmpty())
    val userInfoParts = uri.rawUserInfo?.split(":", limit = 2)
    val username = params["username"] ?: userInfoParts?.getOrNull(0)?.let(::safeDecode).orEmpty()
    val password = params["password"] ?: userInfoParts?.getOrNull(1)?.let(::safeDecode).orEmpty()
    val server = normalizeServerUrl(withScheme)
    require(server.isNotEmpty()) { "URL do servidor inválida." }
    return ParsedServerInput(server = server, username = username, password = password)
}

/** Normaliza uma lista de DNS reservas separados por vírgula, ponto e vírgula ou quebra de linha. */
fun parseBackupServers(raw: String, primaryServer: String): List<String> =
    raw.split(',', '\n', ';')
        .map(::normalizeServerUrl)
        .filter { it.isNotEmpty() && it != primaryServer }
        .distinct()

private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (pair in rawQuery.split('&')) {
        if (pair.isBlank()) continue
        val idx = pair.indexOf('=')
        if (idx <= 0) continue
        val k = safeDecode(pair.substring(0, idx))
        val v = safeDecode(pair.substring(idx + 1))
        out[k] = v
    }
    return out
}
