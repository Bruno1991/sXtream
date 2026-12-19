package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.Quality
import java.text.Normalizer

private val HTML_ENTITIES = mapOf(
    "&amp;" to "&",
    "&quot;" to "\"",
    "&#039;" to "'",
    "&apos;" to "'",
    "&lt;" to "<",
    "&gt;" to ">",
    "&nbsp;" to " ",
)

private val NUMERIC_ENTITY = Regex("""&#(\d+);""")
// Só códigos de país/região conhecidos e em maiúsculas: "TNT - Séries" e "HBO - Max" são marcas, não país.
private const val COUNTRY_CODES =
    "BR|PT|US|USA|UK|GB|ES|FR|IT|DE|AR|MX|CA|CL|CO|PE|UY|PY|VE|AO|ANG|MZ|LAT|LATAM|EN|NL|TR|AU|IN|JP|KR|INT"
private val COUNTRY_PREFIX = Regex(
    """^(?:\[(?:$COUNTRY_CODES)\]\s*[:|\-–—]?\s*|(?:$COUNTRY_CODES)\s*[:|\-–—]\s*)+""",
)
private val QUALITY_BADGE = Regex("""[\[\(]?\b(?:4K|UHD|2160P|FHD|1080P|HD|720P|SD|H\.?265|HEVC|H\.?264)\b[\]\)]?""", RegexOption.IGNORE_CASE)
private val YEAR_PARENS = Regex("""[\(\[](\d{4})(?:[\)\]]|\s*$)""")
private val SEPARATOR_RE = Regex("""^[#=*_\-~•·\s]{3,}.*[#=*_\-~•·\s]{3,}$|^[#=*_\-~]{4,}$""")
private val COMBINING_MARKS = Regex("""\p{InCombiningDiacriticalMarks}+""")
private val NON_ALNUM = Regex("""[^a-z0-9]+""")
private val MULTI_SPACE = Regex("""\s+""")
private val NATURAL_CHUNK = Regex("""(\d+|\D+)""")
private val QUALITY_4K = Regex("""\b(4K|UHD|2160P)\b""")
private val QUALITY_FHD = Regex("""\b(FHD|1080P)\b""")
private val QUALITY_HD = Regex("""\b(HD|720P)\b""")
private val QUALITY_SD = Regex("""\bSD\b""")
private val CATEGORY_EDGES = Regex("""^[•·\-|:\s]+|[•·\-|:\s]+$""")
private val TRAILING_SEPARATORS = Regex("""[\|\-–—:\s]+$""")

/** Corrige entidades HTML, espaços e mojibake comum de painéis PHP (UTF-8 lido como Latin-1). */
fun cleanText(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    var text = fixMojibake(raw)
    for ((entity, replacement) in HTML_ENTITIES) {
        if (text.contains(entity, ignoreCase = true)) {
            text = text.replace(entity, replacement, ignoreCase = true)
        }
    }
    text = NUMERIC_ENTITY.replace(text) { m ->
        val code = m.groupValues[1].toIntOrNull()
        if (code != null && code in 32..0xFFFF) code.toChar().toString() else m.value
    }
    return text.replace(MULTI_SPACE, " ").trim()
}

private fun fixMojibake(input: String): String {
    // Detecta padrões típicos de UTF-8 mal decodificado como ISO-8859-1 ("Ã£", "Ã§", "Ã©", "Ã³", "â€")
    if (!input.contains('Ã') && !input.contains('Â') && !input.contains("â€")) return input
    val fixed = runCatching {
        String(input.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
    }.getOrNull() ?: return input
    return if (!fixed.contains('\uFFFD')) fixed else input
}

/** Normaliza para busca sem acento (NFD + remoção de diacríticos + minúsculas). */
fun searchKey(text: String): String {
    val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
    return COMBINING_MARKS.replace(decomposed, "")
        .lowercase()
        .replace(NON_ALNUM, " ")
        .trim()
}

fun isSeparatorName(raw: String): Boolean {
    val t = raw.trim()
    return t.isEmpty() || SEPARATOR_RE.matches(t)
}

fun qualityOf(raw: String): Quality {
    val upper = raw.uppercase()
    return when {
        QUALITY_4K.containsMatchIn(upper) -> Quality.UHD_4K
        QUALITY_FHD.containsMatchIn(upper) -> Quality.FHD
        QUALITY_HD.containsMatchIn(upper) -> Quality.HD
        QUALITY_SD.containsMatchIn(upper) -> Quality.SD
        else -> Quality.NONE
    }
}

fun extractYear(raw: String): String {
    val match = YEAR_PARENS.findAll(raw).lastOrNull() ?: return ""
    val year = match.groupValues[1].toIntOrNull() ?: return ""
    return if (year in 1920..2035) match.groupValues[1] else ""
}

fun cleanCategoryTitle(raw: String): String {
    val cleaned = cleanText(raw)
        .replace(COUNTRY_PREFIX, "")
        .replace(CATEGORY_EDGES, "")
        .replace(MULTI_SPACE, " ")
        .trim()
    return cleaned.ifEmpty { cleanText(raw) }
}

fun cleanChannelTitle(raw: String): String {
    val cleaned = cleanText(raw)
        .replace(COUNTRY_PREFIX, "")
        .replace(QUALITY_BADGE, "")
        .replace(TRAILING_SEPARATORS, "")
        .replace(MULTI_SPACE, " ")
        .trim()
    return cleaned.ifEmpty { cleanText(raw) }
}

fun cleanMediaTitle(raw: String): String {
    val cleaned = cleanText(raw)
        .replace(COUNTRY_PREFIX, "")
        .replace(QUALITY_BADGE, "")
        .replace(YEAR_PARENS, "")
        .replace(TRAILING_SEPARATORS, "")
        .replace(MULTI_SPACE, " ")
        .trim()
    return cleaned.ifEmpty { cleanText(raw) }
}

/** Comparação natural ("Temporada 2" antes de "Temporada 10"). */
fun naturalCompare(a: String, b: String): Int {
    val chunksA = NATURAL_CHUNK.findAll(searchKey(a)).map { it.value }.toList()
    val chunksB = NATURAL_CHUNK.findAll(searchKey(b)).map { it.value }.toList()
    val min = minOf(chunksA.size, chunksB.size)
    for (i in 0 until min) {
        val ca = chunksA[i]
        val cb = chunksB[i]
        val na = ca.toLongOrNull()
        val nb = cb.toLongOrNull()
        val cmp = if (na != null && nb != null) na.compareTo(nb) else ca.compareTo(cb)
        if (cmp != 0) return cmp
    }
    return chunksA.size.compareTo(chunksB.size)
}
