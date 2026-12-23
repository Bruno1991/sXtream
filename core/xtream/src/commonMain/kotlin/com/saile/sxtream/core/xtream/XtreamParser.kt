package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.looksAdult
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.model.AccountStatus
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.MovieDetails
import com.saile.sxtream.core.model.Quality
import com.saile.sxtream.core.model.Season
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.model.SeriesDetails
import com.saile.sxtream.core.model.episodeKey
import com.saile.sxtream.core.model.mediaKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

private val NULL_LITERAL_RE = Regex("""^(?:null|undefined|none)$""", RegexOption.IGNORE_CASE)

/** Parser defensivo para respostas de painéis Xtream (XUI, Xtream UI e clones). */
object XtreamParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseJson(rawText: String): JsonElement? {
        val idx = rawText.indexOfFirst { it == '{' || it == '[' }
        if (idx < 0) return null
        return runCatching { json.parseToJsonElement(rawText.substring(idx)) }.getOrNull()
    }

    fun parseAuth(rawText: String, nowMillis: Long): AccountInfo? {
        val root = parseJson(rawText) as? JsonObject ?: return null
        val user = root["user_info"] as? JsonObject ?: return null
        val authRaw = user["auth"]
        val authenticated = (authRaw as? JsonPrimitive)?.content?.lowercase() in setOf("1", "true")
        if (!authenticated) return null

        val server = root["server_info"] as? JsonObject ?: JsonObject(emptyMap())
        val statusLabel = str(user["status"]).ifEmpty { "Desconhecido" }
        val rawStatus = when (statusLabel.lowercase()) {
            "active", "ativo" -> AccountStatus.ACTIVE
            "expired" -> AccountStatus.EXPIRED
            "banned" -> AccountStatus.BANNED
            "disabled" -> AccountStatus.DISABLED
            else -> AccountStatus.UNKNOWN
        }
        val expiresAt = toMillis(user["exp_date"])
        val effectiveStatus = if (rawStatus == AccountStatus.ACTIVE && expiresAt != null && expiresAt < nowMillis) {
            AccountStatus.EXPIRED
        } else {
            rawStatus
        }
        val serverNow = toMillis(server["timestamp_now"])
        val formats = asList(user["allowed_output_formats"]).map { str(it).lowercase() }.filter { it.isNotEmpty() }

        return AccountInfo(
            status = effectiveStatus,
            statusLabel = statusLabel,
            expiresAtMillis = expiresAt,
            isTrial = intVal(user["is_trial"]) == 1,
            activeConnections = intVal(user["active_cons"]),
            maxConnections = intVal(user["max_connections"]),
            createdAtMillis = toMillis(user["created_at"]),
            outputFormats = formats,
            serverTimezone = str(server["timezone"]),
            serverClockSkewMillis = if (serverNow != null) serverNow - nowMillis else 0L,
            streamBase = parseServerBase(server),
        )
    }

    fun parseCategories(rawText: String, kind: MediaKind): List<Category> {
        val seen = HashSet<String>()
        val out = ArrayList<Category>()
        for (entry in asList(parseJson(rawText))) {
            val obj = entry as? JsonObject ?: continue
            val id = idStr(obj["category_id"])
            val rawName = str(obj["category_name"])
            if (id.isEmpty() || rawName.isEmpty() || !seen.add(id)) continue
            out += Category(
                id = id,
                kind = kind,
                rawName = rawName,
                title = cleanCategoryTitle(rawName),
                parentId = idStr(obj["parent_id"]),
                adult = intVal(obj["is_adult"]) == 1 || looksAdult(rawName),
            )
        }
        return out
    }

    fun parseLiveStreams(rawText: String, adultCategoryIds: Set<String> = emptySet()): List<LiveChannel> {
        val seen = HashSet<String>()
        val out = ArrayList<LiveChannel>()
        for (entry in asList(parseJson(rawText))) {
            val obj = entry as? JsonObject ?: continue
            val id = idStr(obj["stream_id"])
            val rawName = str(obj["name"])
            val type = str(obj["stream_type"]).lowercase()
            if (id.isEmpty() || !seen.add(id) || isSeparatorName(rawName)) continue
            if (type.isNotEmpty() && type != "live" && type != "created_live") continue
            val cats = categoryIds(obj)
            val title = cleanChannelTitle(rawName)
            val direct = str(obj["direct_source"]).takeIf(::isHttpUrl)
            out += LiveChannel(
                key = mediaKey(MediaKind.LIVE, id),
                id = id,
                rawName = rawName,
                title = title,
                categoryIds = cats,
                iconUrl = imageUrl(obj["stream_icon"]),
                adult = intVal(obj["is_adult"]) == 1 || cats.any { it in adultCategoryIds } || looksAdult(rawName),
                addedMillis = toMillis(obj["added"]) ?: 0L,
                num = intVal(obj["num"]),
                searchText = "${searchKey(title)} ${searchKey(rawName)}".trim(),
                epgChannelId = str(obj["epg_channel_id"]),
                quality = Quality.NONE,
                archiveDays = if (intVal(obj["tv_archive"]) == 1) maxOf(1, intVal(obj["tv_archive_duration"])) else 0,
                directSource = direct,
            )
        }
        return out
    }

    fun parseMovies(rawText: String, adultCategoryIds: Set<String> = emptySet()): List<Movie> {
        val seen = HashSet<String>()
        val out = ArrayList<Movie>()
        for (entry in asList(parseJson(rawText))) {
            val obj = entry as? JsonObject ?: continue
            val id = idStr(obj["stream_id"])
            val rawName = str(obj["name"])
            if (id.isEmpty() || rawName.isEmpty() || !seen.add(id) || isSeparatorName(rawName)) continue
            val cats = categoryIds(obj)
            val title = cleanMediaTitle(rawName)
            val ext = str(obj["container_extension"]).lowercase().ifEmpty { "mp4" }
            out += Movie(
                key = mediaKey(MediaKind.VOD, id),
                id = id,
                rawName = rawName,
                title = title,
                categoryIds = cats,
                iconUrl = imageUrl(obj["stream_icon"]),
                adult = intVal(obj["is_adult"]) == 1 || cats.any { it in adultCategoryIds } || looksAdult(rawName),
                addedMillis = toMillis(obj["added"]) ?: 0L,
                num = intVal(obj["num"]),
                searchText = "${searchKey(title)} ${searchKey(rawName)}".trim(),
                year = extractYear(rawName),
                rating = ratingVal(obj),
                extension = ext,
                quality = qualityOf(rawName),
                directSource = str(obj["direct_source"]).takeIf(::isHttpUrl),
            )
        }
        return out
    }

    fun parseMovieInfo(rawText: String): MovieDetails {
        val root = parseJson(rawText) as? JsonObject ?: return MovieDetails()
        val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
        val movieData = root["movie_data"] as? JsonObject ?: JsonObject(emptyMap())
        val releaseDate = str(info["releasedate"]).ifEmpty { str(info["release_date"]) }
        val year = releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
        return MovieDetails(
            plot = str(info["plot"]).ifEmpty { str(info["description"]) },
            genre = str(info["genre"]),
            cast = str(info["cast"]).ifEmpty { str(info["actors"]) },
            director = str(info["director"]),
            durationSecs = durationSecs(info),
            releaseDate = releaseDate,
            rating = ratingVal(info),
            backdropUrl = imageUrl(info["backdrop_path"]).ifEmpty { imageUrl(info["movie_image"]) },
            trailer = str(info["youtube_trailer"]),
            extension = str(movieData["container_extension"]).lowercase().ifEmpty { "mp4" },
            year = year,
        )
    }

    fun parseSeries(rawText: String, adultCategoryIds: Set<String> = emptySet()): List<Series> {
        val seen = HashSet<String>()
        val out = ArrayList<Series>()
        for (entry in asList(parseJson(rawText))) {
            val obj = entry as? JsonObject ?: continue
            val id = idStr(obj["series_id"])
            val rawName = str(obj["name"])
            if (id.isEmpty() || rawName.isEmpty() || !seen.add(id) || isSeparatorName(rawName)) continue
            val cats = categoryIds(obj)
            val title = cleanMediaTitle(rawName)
            out += Series(
                key = mediaKey(MediaKind.SERIES, id),
                id = id,
                rawName = rawName,
                title = title,
                categoryIds = cats,
                iconUrl = imageUrl(obj["cover"]),
                adult = intVal(obj["is_adult"]) == 1 || cats.any { it in adultCategoryIds } || looksAdult(rawName),
                addedMillis = toMillis(obj["last_modified"]) ?: 0L,
                num = intVal(obj["num"]),
                searchText = "${searchKey(title)} ${searchKey(rawName)}".trim(),
                year = extractYear(rawName),
                rating = ratingVal(obj),
                plot = str(obj["plot"]),
                backdropUrl = imageUrl(obj["backdrop_path"]),
            )
        }
        return out
    }

    fun parseSeriesInfo(rawText: String): SeriesDetails {
        val root = parseJson(rawText) as? JsonObject ?: return SeriesDetails()
        val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
        val seasonMeta = HashMap<Int, Pair<String, String>>()
        for (s in asList(root["seasons"])) {
            val sObj = s as? JsonObject ?: continue
            val num = intVal(sObj["season_number"])
            if (num > 0) seasonMeta[num] = str(sObj["name"]) to imageUrl(sObj["cover"])
        }

        val episodesBySeason = LinkedHashMap<Int, MutableList<Episode>>()
        val rawEpisodes = root["episodes"]
        val flatEntries: List<Pair<Int, JsonObject>> = when (rawEpisodes) {
            is JsonObject -> rawEpisodes.entries.flatMap { (seasonKey, listEl) ->
                val fallbackSeason = seasonKey.toIntOrNull() ?: 1
                asList(listEl).mapNotNull { (it as? JsonObject)?.let { ep -> fallbackSeason to ep } }
            }
            is JsonArray -> rawEpisodes.mapNotNull { (it as? JsonObject)?.let { ep -> maxOf(1, intVal(ep["season"])) to ep } }
            else -> emptyList()
        }

        for ((fallbackSeason, ep) in flatEntries) {
            val epId = idStr(ep["id"])
            if (epId.isEmpty()) continue
            val seasonNum = intVal(ep["season"]).takeIf { it > 0 } ?: fallbackSeason
            val epNum = intVal(ep["episode_num"]).takeIf { it > 0 } ?: 1
            val epInfo = ep["info"] as? JsonObject ?: JsonObject(emptyMap())
            val title = cleanMediaTitle(str(ep["title"])).ifEmpty { "Episódio $epNum" }
            val ext = str(ep["container_extension"]).lowercase().ifEmpty { "mp4" }
            episodesBySeason.getOrPut(seasonNum) { ArrayList() } += Episode(
                key = episodeKey(epId),
                id = epId,
                season = seasonNum,
                number = epNum,
                title = title,
                plot = str(epInfo["plot"]).ifEmpty { str(epInfo["overview"]) },
                durationSecs = durationSecs(epInfo),
                iconUrl = imageUrl(epInfo["movie_image"]).ifEmpty { imageUrl(ep["cover"]) },
                extension = ext,
                rating = ratingVal(epInfo),
                directSource = str(ep["direct_source"]).takeIf(::isHttpUrl),
            )
        }

        val seasons = episodesBySeason.entries
            .sortedBy { it.key }
            .map { (num, eps) ->
                val meta = seasonMeta[num]
                Season(
                    number = num,
                    name = meta?.first?.ifEmpty { "Temporada $num" } ?: "Temporada $num",
                    iconUrl = meta?.second.orEmpty(),
                    episodes = eps.sortedBy { it.number },
                )
            }

        return SeriesDetails(
            plot = str(info["plot"]),
            genre = str(info["genre"]),
            cast = str(info["cast"]),
            director = str(info["director"]),
            releaseDate = str(info["releaseDate"]).ifEmpty { str(info["release_date"]) },
            rating = ratingVal(info),
            backdropUrl = imageUrl(info["backdrop_path"]).ifEmpty { imageUrl(info["cover"]) },
            trailer = str(info["youtube_trailer"]),
            seasons = seasons,
        )
    }

    fun parseShortEpg(rawText: String, channelId: String = ""): List<EpgEntry> {
        val root = parseJson(rawText) as? JsonObject ?: return emptyList()
        val out = ArrayList<EpgEntry>()
        for (entry in asList(root["epg_listings"])) {
            val obj = entry as? JsonObject ?: continue
            val start = toMillis(obj["start_timestamp"]) ?: continue
            val end = toMillis(obj["stop_timestamp"]) ?: continue
            if (end <= start) continue
            val title = decodeBase64IfNeeded(str(obj["title"]))
            if (title.isEmpty()) continue
            out += EpgEntry(
                channelId = channelId.ifEmpty { str(obj["channel_id"]) },
                title = title,
                description = decodeBase64IfNeeded(str(obj["description"])),
                startMillis = start,
                endMillis = end,
            )
        }
        return out.distinctBy { it.startMillis }.sortedBy { it.startMillis }
    }

    fun decodeBase64IfNeeded(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val looksBase64 = trimmed.length >= 4 &&
            trimmed.length % 4 == 0 &&
            trimmed.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' }
        if (!looksBase64) return cleanText(trimmed)
        val decoded = runCatching {
            val bytes = Base64.getDecoder().decode(trimmed)
            String(bytes, Charsets.UTF_8)
        }.getOrNull() ?: return cleanText(trimmed)
        val printable = decoded.none { it == '\uFFFD' || (it.code < 32 && it != '\n' && it != '\r' && it != '\t') }
        return if (printable && decoded.isNotBlank()) cleanText(decoded) else cleanText(trimmed)
    }

    private fun parseServerBase(server: JsonObject): String? {
        val host = str(server["url"]).trim()
        if (host.isEmpty() || isLoopbackOrPrivateHost(host)) return null
        val proto = if (str(server["server_protocol"]).equals("https", ignoreCase = true)) "https" else "http"
        val portRaw = if (proto == "https") str(server["https_port"]) else str(server["port"])
        val port = portRaw.toIntOrNull()?.takeIf { it in 1..65535 }
        val candidate = if (isHttpUrl(host)) host else "$proto://$host${port?.let { ":$it" }.orEmpty()}"
        val normalized = normalizeServerUrl(candidate)
        return normalized.takeIf { it.isNotEmpty() }
    }

    private fun asList(el: JsonElement?): List<JsonElement> = when (el) {
        is JsonArray -> el
        is JsonObject -> el.values.toList()
        else -> emptyList()
    }

    private fun str(el: JsonElement?): String = when (el) {
        is JsonPrimitive -> if (el is JsonNull) "" else cleanText(el.content)
        else -> ""
    }

    private fun idStr(el: JsonElement?): String {
        val raw = when (el) {
            is JsonPrimitive -> if (el is JsonNull) "" else el.content.trim()
            else -> ""
        }
        return if (NULL_LITERAL_RE.matches(raw)) "" else raw
    }

    private fun doubleVal(el: JsonElement?): Double =
        (el as? JsonPrimitive)?.content?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf(Double::isFinite) ?: 0.0

    private fun intVal(el: JsonElement?): Int = doubleVal(el).toInt()

    private fun toMillis(el: JsonElement?): Long? {
        val n = doubleVal(el).toLong()
        if (n > 0L) return if (n < 100_000_000_000L) n * 1000L else n
        return null
    }

    private fun ratingVal(obj: JsonObject): Double {
        val ten = doubleVal(obj["rating"])
        val value = if (ten > 0.0) ten else doubleVal(obj["rating_5based"]) * 2.0
        return if (value in 0.1..10.0) kotlin.math.round(value * 10.0) / 10.0 else 0.0
    }

    private fun durationSecs(obj: JsonObject): Int {
        val secs = intVal(obj["duration_secs"])
        if (secs > 0) return secs
        val text = str(obj["duration"])
        val parts = text.split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> if (parts[0] > 3) parts[0] * 60 + parts[1] else parts[0] * 3600 + parts[1] * 60
            else -> 0
        }
    }

    private fun categoryIds(obj: JsonObject): List<String> {
        val out = ArrayList<String>()
        val single = idStr(obj["category_id"])
        if (single.isNotEmpty()) out += single
        for (c in asList(obj["category_ids"])) {
            val cid = idStr(c)
            if (cid.isNotEmpty() && cid !in out) out += cid
        }
        return out
    }

    private fun imageUrl(el: JsonElement?): String {
        val candidates = if (el is JsonArray) el else listOfNotNull(el)
        for (c in candidates) {
            var url = str(c)
            if (url.startsWith("//")) url = "http:$url"
            if (isHttpUrl(url)) return url
        }
        return ""
    }
}
