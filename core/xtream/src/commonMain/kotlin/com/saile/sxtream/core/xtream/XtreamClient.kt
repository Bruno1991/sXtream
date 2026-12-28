package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.common.SystemAppClock
import com.saile.sxtream.core.common.redact
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.MovieDetails
import com.saile.sxtream.core.model.SeriesDetails
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/** Cliente multiplataforma Xtream Codes (`player_api.php` + URLs de stream). */
class XtreamClient(
    private val clock: AppClock = SystemAppClock(),
    private val http: HttpClient = defaultHttpClient(),
) {
    suspend fun login(account: Account): AppResult<AccountInfo> =
        fetchApi(account, action = null).let { res ->
            when (res) {
                is AppResult.Err -> res
                is AppResult.Ok -> {
                    val info = XtreamParser.parseAuth(res.value, clock.nowEpochMillis())
                    if (info != null) {
                        AppResult.Ok(info)
                    } else {
                        AppResult.Err(AppError.Auth("Usuário ou senha incorretos, ou servidor sem acesso Xtream."))
                    }
                }
            }
        }

    suspend fun categories(account: Account, kind: MediaKind): AppResult<List<Category>> {
        val action = when (kind) {
            MediaKind.LIVE -> "get_live_categories"
            MediaKind.VOD -> "get_vod_categories"
            MediaKind.SERIES -> "get_series_categories"
        }
        return requireJson(fetchApi(account, action)) { XtreamParser.parseCategories(it, kind) }
    }

    suspend fun items(
        account: Account,
        kind: MediaKind,
        categoryId: String? = null,
        adultCategoryIds: Set<String> = emptySet(),
    ): AppResult<List<MediaItem>> {
        val action = when (kind) {
            MediaKind.LIVE -> "get_live_streams"
            MediaKind.VOD -> "get_vod_streams"
            MediaKind.SERIES -> "get_series"
        }
        val params = if (!categoryId.isNullOrBlank()) mapOf("category_id" to categoryId) else emptyMap()
        return requireJson(fetchApi(account, action, params)) { body ->
            when (kind) {
                MediaKind.LIVE -> XtreamParser.parseLiveStreams(body, adultCategoryIds)
                MediaKind.VOD -> XtreamParser.parseMovies(body, adultCategoryIds)
                MediaKind.SERIES -> XtreamParser.parseSeries(body, adultCategoryIds)
            }
        }
    }

    suspend fun movieInfo(account: Account, vodId: String): AppResult<MovieDetails> =
        requireJson(fetchApi(account, "get_vod_info", mapOf("vod_id" to vodId))) { XtreamParser.parseMovieInfo(it) }

    suspend fun seriesInfo(account: Account, seriesId: String): AppResult<SeriesDetails> =
        requireJson(fetchApi(account, "get_series_info", mapOf("series_id" to seriesId))) { XtreamParser.parseSeriesInfo(it) }

    suspend fun shortEpg(account: Account, streamId: String, limit: Int = 4): AppResult<List<EpgEntry>> =
        mapOk(fetchApi(account, "get_short_epg", mapOf("stream_id" to streamId, "limit" to limit.toString()))) {
            XtreamParser.parseShortEpg(it, streamId)
        }

    fun liveUrl(account: Account, streamId: String, format: LiveFormat, baseOverride: String? = null): String {
        val ext = if (format == LiveFormat.M3U8) "m3u8" else "ts"
        return streamUrl(account, "live", "${urlEncode(streamId)}.$ext", baseOverride)
    }

    fun movieUrl(account: Account, streamId: String, extension: String, baseOverride: String? = null): String =
        streamUrl(account, "movie", "${urlEncode(streamId)}.${extension.ifBlank { "mp4" }}", baseOverride)

    fun episodeUrl(account: Account, episodeId: String, extension: String, baseOverride: String? = null): String =
        streamUrl(account, "series", "${urlEncode(episodeId)}.${extension.ifBlank { "mp4" }}", baseOverride)

    fun xmltvUrl(account: Account, server: String = account.server): String =
        "$server/xmltv.php?username=${urlEncode(account.username)}&password=${urlEncode(account.password)}"

    private fun streamUrl(account: Account, root: String, file: String, baseOverride: String?): String {
        val base = baseOverride?.takeIf { it.isNotBlank() } ?: account.server
        return "$base/$root/${urlEncode(account.username)}/${urlEncode(account.password)}/$file"
    }

    private suspend fun fetchApi(
        account: Account,
        action: String?,
        params: Map<String, String> = emptyMap(),
    ): AppResult<String> {
        val query = buildList {
            add("username=${urlEncode(account.username)}")
            add("password=${urlEncode(account.password)}")
            if (!action.isNullOrBlank()) add("action=${urlEncode(action)}")
            params.forEach { (k, v) -> add("${urlEncode(k)}=${urlEncode(v)}") }
        }.joinToString("&")

        val servers = account.allServers()
        if (servers.isEmpty()) {
            return AppResult.Err(AppError.Validation("Nenhum servidor configurado."))
        }

        var lastNetworkError: AppResult.Err? = null
        for (base in servers) {
            val url = "$base/player_api.php?$query"
            val attempt = try {
                val response = http.get(url) {
                    header(HttpHeaders.UserAgent, account.effectiveUserAgent)
                    header(HttpHeaders.Accept, "*/*")
                }
                if (!response.status.isSuccess()) {
                    val code = response.status.value
                    if (code == 401 || code == 403) {
                        return AppResult.Err(AppError.Auth("O servidor recusou o acesso (HTTP $code)."))
                    }
                    AppResult.Err(AppError.Network("Erro HTTP $code ao consultar o servidor."))
                } else {
                    return AppResult.Ok(response.bodyAsText())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppResult.Err(AppError.Network(redact(e.message ?: "Falha de rede ao consultar o servidor.", account.password)))
            }
            lastNetworkError = attempt
        }
        return lastNetworkError ?: AppResult.Err(AppError.Network("Falha de rede ao consultar o servidor."))
    }

    private inline fun <T> mapOk(res: AppResult<String>, transform: (String) -> T): AppResult<T> =
        when (res) {
            is AppResult.Err -> res
            is AppResult.Ok -> AppResult.Ok(transform(res.value))
        }

    /** Catálogo e fichas: corpo que não é JSON (página de erro, manutenção) é falha, não lista vazia. */
    private inline fun <T> requireJson(res: AppResult<String>, transform: (String) -> T): AppResult<T> =
        when (res) {
            is AppResult.Err -> res
            is AppResult.Ok -> if (XtreamParser.parseJson(res.value) == null) {
                AppResult.Err(AppError.Parse("O servidor respondeu em formato inesperado. Tente de novo mais tarde."))
            } else {
                AppResult.Ok(transform(res.value))
            }
        }

    fun close() = http.close()

    companion object {
        fun defaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            followRedirects = true
            // Painéis grandes levam bem mais que os 10 s padrão do OkHttp para gerar get_vod_streams/get_series.
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
                requestTimeoutMillis = 180_000
            }
        }
    }
}
