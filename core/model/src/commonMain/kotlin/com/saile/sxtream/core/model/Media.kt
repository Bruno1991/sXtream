package com.saile.sxtream.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class MediaKind { LIVE, VOD, SERIES }

@Serializable
enum class Quality(val label: String) { UHD_4K("4K"), FHD("FHD"), HD("HD"), SD("SD"), NONE("") }

/** Chave de um item do catálogo; os ids do painel se repetem entre ao vivo, filmes e séries. */
fun mediaKey(kind: MediaKind, id: String): String = "${kind.name.lowercase()}:$id"

fun episodeKey(id: String): String = "episode:$id"

@Serializable
data class Category(
    val id: String,
    val kind: MediaKind,
    val rawName: String,
    val title: String,
    val parentId: String = "",
    val adult: Boolean = false,
)

@Serializable
sealed interface MediaItem {
    val key: String
    val id: String
    val kind: MediaKind
    val rawName: String
    val title: String
    val categoryIds: List<String>
    val iconUrl: String
    val adult: Boolean
    val addedMillis: Long
    val num: Int
    val searchText: String
}

@Serializable
data class LiveChannel(
    override val key: String,
    override val id: String,
    override val rawName: String,
    override val title: String,
    override val categoryIds: List<String>,
    override val iconUrl: String,
    override val adult: Boolean,
    override val addedMillis: Long,
    override val num: Int,
    override val searchText: String,
    val epgChannelId: String = "",
    val quality: Quality = Quality.NONE,
    val archiveDays: Int = 0,
    val directSource: String? = null,
    /** Todas as transmissões do canal, da melhor para a mais leve; só existe no cartão de `groupLiveChannels`. */
    @Transient val variants: List<LiveChannel> = emptyList(),
) : MediaItem {
    override val kind: MediaKind = MediaKind.LIVE
}

@Serializable
data class Movie(
    override val key: String,
    override val id: String,
    override val rawName: String,
    override val title: String,
    override val categoryIds: List<String>,
    override val iconUrl: String,
    override val adult: Boolean,
    override val addedMillis: Long,
    override val num: Int,
    override val searchText: String,
    val year: String = "",
    val rating: Double = 0.0,
    val extension: String = "mp4",
    val quality: Quality = Quality.NONE,
    val directSource: String? = null,
) : MediaItem {
    override val kind: MediaKind = MediaKind.VOD
}

@Serializable
data class Series(
    override val key: String,
    override val id: String,
    override val rawName: String,
    override val title: String,
    override val categoryIds: List<String>,
    override val iconUrl: String,
    override val adult: Boolean,
    override val addedMillis: Long,
    override val num: Int,
    override val searchText: String,
    val year: String = "",
    val rating: Double = 0.0,
    val plot: String = "",
    val backdropUrl: String = "",
) : MediaItem {
    override val kind: MediaKind = MediaKind.SERIES
}

@Serializable
data class MovieDetails(
    val plot: String = "",
    val genre: String = "",
    val cast: String = "",
    val director: String = "",
    val durationSecs: Int = 0,
    val releaseDate: String = "",
    val rating: Double = 0.0,
    val backdropUrl: String = "",
    val trailer: String = "",
    val extension: String = "mp4",
    val year: String = "",
)

@Serializable
data class Episode(
    val key: String,
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val plot: String = "",
    val durationSecs: Int = 0,
    val iconUrl: String = "",
    val extension: String = "mp4",
    val rating: Double = 0.0,
    val directSource: String? = null,
) {
    fun toRef() = EpisodeRef(id, extension, season, number, title)
}

/** O mínimo para retomar um episódio sem consultar a ficha da série. */
@Serializable
data class EpisodeRef(
    val id: String,
    val extension: String,
    val season: Int,
    val number: Int,
    val title: String,
) {
    fun toEpisode() = Episode(episodeKey(id), id, season, number, title, extension = extension)
}

@Serializable
data class Season(
    val number: Int,
    val name: String,
    val iconUrl: String = "",
    val episodes: List<Episode> = emptyList(),
)

@Serializable
data class SeriesDetails(
    val plot: String = "",
    val genre: String = "",
    val cast: String = "",
    val director: String = "",
    val releaseDate: String = "",
    val rating: Double = 0.0,
    val backdropUrl: String = "",
    val trailer: String = "",
    val seasons: List<Season> = emptyList(),
) {
    val orderedEpisodes: List<Episode>
        get() = seasons.sortedBy { it.number }.flatMap { it.episodes }

    /** `null` se [episodeId] é o último ou não está mais na série. */
    fun episodeAfter(episodeId: String): Episode? {
        val ordered = orderedEpisodes
        val index = ordered.indexOfFirst { it.id == episodeId }
        return if (index >= 0) ordered.getOrNull(index + 1) else null
    }
}

@Serializable
enum class GameState { UPCOMING, LIVE, ENDED }

@Serializable
data class GameEvent(
    val homeTeam: String,
    val awayTeam: String,
    val hour: String,
    val championship: String,
)
