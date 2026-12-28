package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.foldAccents
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.LiveMaxQuality
import com.saile.sxtream.core.model.Quality

// Um cartão por canal, com a mesma regra do add-on do Kodi (`domain/live_channels.py`). Mude nos dois.

/** O número colado à marca ("HD²", "FHD2") é a segunda fonte do mesmo canal. */
private const val SOURCE_NUMBER = """[\d¹²³⁴-⁹]*(?![\p{L}\p{N}])"""

private val QUALITY_MARKS = listOf(
    Quality.UHD_4K to mark("4K|UHD|2160P"),
    Quality.FHD to mark("""FULL\s*HD|FHD|1080P"""),
    Quality.HD to mark("HD|720P"),
    Quality.SD to mark("SD|480P|360P"),
)
private val ANY_MARK = Regex(
    """\b(?:(?:4K|UHD|2160P|FULL\s*HD|FHD|1080P|HD|720P|SD|480P|360P)$SOURCE_NUMBER|HEVC\b|AVC\b|H\.?\s?26[45]\b|[56]0\s*FPS\b|HDR\b|RAW\b)""",
    RegexOption.IGNORE_CASE,
)
private val EMPTY_BRACKETS = Regex("""\[\s*]|\(\s*\)""")
private val NAME_SEPARATORS = Regex("""[\s\-–—_.,:;|/()\[\]]+""")
private val LOOSE_EDGES = charArrayOf(' ', '-', '–', '—', '|', ':', '•', '·')

/** Internet mínima, em Mb/s, para cada qualidade tocar sem engasgar. */
private val MINIMUM_MBPS = mapOf(Quality.UHD_4K to 18.0, Quality.FHD to 8.0, Quality.HD to 3.5, Quality.SD to 1.2)
private const val USABLE_BANDWIDTH = 0.70

private fun mark(names: String) = Regex("""\b(?:$names)$SOURCE_NUMBER""", RegexOption.IGNORE_CASE)

private fun qualityMark(text: String): Quality =
    QUALITY_MARKS.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }?.first ?: Quality.NONE

private fun withoutMarks(title: String): String =
    title.replace(ANY_MARK, "").replace(EMPTY_BRACKETS, "").trim().replace(Regex("""\s+"""), " ").trim(*LOOSE_EDGES)
        .ifEmpty { title }

/** Nome sem marcas nem pontuação; "Paramount+" segue diferente de "Paramount". */
private fun channelName(title: String): String =
    foldAccents(title.replace(ANY_MARK, " ")).replace(NAME_SEPARATORS, " ").trim()

private val Quality.level: Int
    get() = when (this) {
        Quality.UHD_4K -> 4
        Quality.FHD -> 3
        Quality.HD, Quality.NONE -> 2 // sem resolução informada conta como HD
        Quality.SD -> 1
    }

/** Da melhor para a mais leve; o HD declarado vem antes do canal que não informa a resolução. */
private val BEST_FIRST = compareByDescending<LiveChannel> { it.quality.level }.thenBy { it.quality == Quality.NONE }

private class Entry(val channel: LiveChannel, val name: String, val tagged: Boolean)

/**
 * Reúne "ESPN FHD", "ESPN HD" e "ESPN SD" da mesma categoria em um cartão, na ordem recebida. O cartão é a
 * transmissão escolhida pelo limite de qualidade e de internet, com as demais em [LiveChannel.variants].
 *
 * Nomes repetidos sem marca própria ("JOGO", "JOGO") são transmissões diferentes e ficam separados.
 */
fun groupLiveChannels(
    channels: List<LiveChannel>,
    maxQuality: LiveMaxQuality = LiveMaxQuality.AUTO,
    bandwidthMbps: Int = 0,
): List<LiveChannel> {
    val limit = qualityLimit(maxQuality, bandwidthMbps)
    val groups = LinkedHashMap<String, MutableList<Entry>>()
    for (channel in channels) {
        val name = channelName(channel.title)
        val key = "${channel.categoryIds.firstOrNull()}|${channel.adult}|${name.ifEmpty { channel.id }}"
        val quality = qualityMark(channel.title).takeIf { it != Quality.NONE } ?: channel.quality
        groups.getOrPut(key) { ArrayList(1) } +=
            Entry(channel.copy(quality = quality, variants = emptyList()), name, ANY_MARK.containsMatchIn(channel.rawName))
    }
    return groups.values.flatMap { group ->
        // A qualidade herdada da categoria não distingue: "JOGO" três vezes em "Jogos FHD" são três jogos.
        val repeated = group.filterNot { it.tagged }.groupBy { foldAccents(it.channel.title) }.values.filter { it.size > 1 }.flatten()
        val together = if (repeated.isEmpty()) group else group.filterNot { it in repeated }
        repeated.map { cardOf(listOf(it.channel), limit) } +
            if (together.isEmpty()) emptyList() else listOf(cardOf(together.map { it.channel }, limit))
    }
}

private fun qualityLimit(maxQuality: LiveMaxQuality, bandwidthMbps: Int): Int {
    if (bandwidthMbps <= 0) return maxQuality.quality.level
    val usable = bandwidthMbps * USABLE_BANDWIDTH
    val fits = MINIMUM_MBPS.filterValues { it <= usable }.keys.maxOfOrNull { it.level } ?: Quality.SD.level
    return minOf(maxQuality.quality.level, fits)
}

/** Melhor qualidade dentro do limite; sem nenhuma dentro dele, a mais leve que houver. */
private fun cardOf(channels: List<LiveChannel>, limit: Int): LiveChannel {
    val variants = channels.sortedWith(BEST_FIRST)
    val chosen = variants.firstOrNull { it.quality.level <= limit }
        ?: variants.first { it.quality.level == variants.last().quality.level }
    return card(chosen, variants)
}

private fun card(chosen: LiveChannel, variants: List<LiveChannel>): LiveChannel = chosen.copy(
    title = withoutMarks(chosen.title),
    categoryIds = variants.flatMap { it.categoryIds }.distinct(),
    iconUrl = chosen.iconUrl.ifEmpty { variants.firstOrNull { it.iconUrl.isNotEmpty() }?.iconUrl.orEmpty() },
    searchText = if (variants.size == 1) chosen.searchText else variants.joinToString(" ") { it.searchText },
    variants = variants,
)

/** O mesmo cartão tocando outra transmissão dele, ou `null` se [channelId] não é deste canal. */
fun LiveChannel.withVariant(channelId: String): LiveChannel? =
    if (id == channelId) this else variants.firstOrNull { it.id == channelId }?.let { card(it, variants) }

/** Nome da transmissão exata, com a qualidade, para favoritos e para o menu "Escolher qualidade". */
fun LiveChannel.exactTitle(): String = variants.firstOrNull { it.id == id }?.title ?: title
