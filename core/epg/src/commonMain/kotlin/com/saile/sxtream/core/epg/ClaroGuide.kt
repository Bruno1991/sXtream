@file:OptIn(ExperimentalSerializationApi::class)

package com.saile.sxtream.core.epg

import com.saile.sxtream.core.model.EpgEntry
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream

/** Resposta da grade da Claro TV+; só os campos usados são lidos, o resto passa sem ocupar memória. */
internal object ClaroGuide {
    @Serializable
    private data class Reply(val response: Body? = null)

    @Serializable
    private data class Body(val liveChannels: List<Channel>? = null)

    @Serializable
    private data class Channel(val name: String? = null, val schedules: List<Programme>? = null)

    @Serializable
    private data class Programme(
        val title: String? = null,
        val episodeName: String? = null,
        val description: String? = null,
        val startTime: Long? = null,
        val endTime: Long? = null,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** A Claro repete canais por região ("GLOBO SP", "GLOBO RJ"): vale o primeiro de cada nome. */
    fun parse(input: InputStream): List<EpgEntry> {
        val seen = HashSet<String>()
        return json.decodeFromStream<Reply>(input).response?.liveChannels.orEmpty().flatMap { channel ->
            val name = normalizeChannelName(channel.name.orEmpty())
            val programmes = channel.schedules.orEmpty()
            if (name.isEmpty() || programmes.isEmpty() || !seen.add(name.replace(" ", ""))) return@flatMap emptyList()
            programmes.mapNotNull { it.toEntry(GuideKeys.ofName(name)) }
        }
    }

    private fun Programme.toEntry(key: String): EpgEntry? {
        val name = title?.trim().orEmpty()
        val start = startTime ?: 0L
        val end = endTime ?: 0L
        if (name.isEmpty() || start <= 0L || end <= start) return null
        val episode = episodeName?.trim()?.takeIf { it.isNotEmpty() && it != name }?.let { "Episódio: $it" }
        return EpgEntry(
            channelId = key,
            title = name,
            description = listOfNotNull(episode, description?.trim()?.ifEmpty { null }).joinToString("\n").take(MAX_DESCRIPTION),
            startMillis = start * 1000,
            endMillis = end * 1000,
        )
    }
}

internal const val MAX_DESCRIPTION = 600
