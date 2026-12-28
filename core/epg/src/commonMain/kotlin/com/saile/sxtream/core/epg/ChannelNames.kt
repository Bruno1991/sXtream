package com.saile.sxtream.core.epg

import java.text.Normalizer

// Nomes de canais para casar com o guia: mesma regra do add-on do Kodi (`normalizer.py`). Mude nos dois.

private val COUNTRY_PREFIX = Regex(
    """^(?:BR|PT|USA|UK|ES|LATAM|INT|EN|AR|CL|UY|CO|MX)\s*[:|\-/.]\s*|^[\[(](?:BR|PT|USA|UK|ES|LATAM|INT)[)\]]\s*""",
)
private val REDUNDANCY = Regex(
    """[\[(](?:BACKUP|VIP|ALT|LEG|DUB|OPCAO\s*\d+|LOCAL|FAST|STREAM|PLUS)[)\]]|\b(?:BACKUP|ALT|VIP|FAST|STREAM|ONLINE|AO\s*VIVO)\b""",
)
private val QUALITY_TAGS = Regex(
    """\b(?:(?:4K|UHD|2160P|FULL\s*HD|FHD|1080P|HD|720P|SD|480P|360P)\d*|HEVC|AVC|H\.?\s?26[45]|[56]0\s*FPS|HDR|RAW)\b""",
)
private val MARKS = Regex("""\p{M}+""")
private val NOT_ALNUM = Regex("""[^A-Z0-9]+""")
private val ALIASES_COMPACT by lazy { CHANNEL_ALIASES.mapKeys { it.key.replace(" ", "") } }
private val GLOBO_PREFIXES = listOf("RBS ", "NSC ", "INTER TV ", "INTERTV ", "INTEGRACAO ", "ITEGRACAO ", "AMAZONICA ", "GLOBO ")

internal fun normalizeChannelName(raw: String): String {
    // NFKD também transforma "HD²" em "HD2".
    val folded = MARKS.replace(Normalizer.normalize(raw, Normalizer.Form.NFKD), "").uppercase().trim()
    return folded.replace(COUNTRY_PREFIX, "").replace(REDUNDANCY, "").replace(QUALITY_TAGS, "").replace(NOT_ALNUM, " ").trim()
}

/** Nome oficial do canal na Claro TV+, resolvendo apelidos e afiliadas ("RPC Curitiba" → "GLOBO SP"). */
internal fun canonicalChannelName(raw: String): String {
    val name = normalizeChannelName(raw)
    if (name.isEmpty()) return ""
    (CHANNEL_ALIASES[name] ?: ALIASES_COMPACT[name.replace(" ", "")])?.let { return it }

    fun has(vararg parts: String) = parts.any { it in name }
    fun anyOf(tokens: List<String>) = tokens.any { it in name }
    fun numbered(numbers: CharRange, base: String, first: String) =
        numbers.firstOrNull { " $it" in name || name.endsWith(it) }?.let { "$base $it" } ?: first

    return when {
        has("GLOBONEWS", "GLOBO NEWS", "GNEWS", "GN NEWS") -> "GLOBONEWS"
        has("GLOBOPLAY NOVELAS", "GLOBO PLAY NOVELAS", "GLOBO NOVELAS") || name.startsWith("GLOBOPLAY ") -> "GLOBOPLAY NOVELAS"
        GLOBO_PREFIXES.any(name::startsWith) || name.endsWith(" GLOBO") || has("GAZETA SUL", " GLOBO ") || anyOf(GLOBO_AFFILIATES) ->
            "GLOBO SP"
        anyOf(SBT_AFFILIATES) -> "SBT"
        has("RECORD NEWS", "RD NEWS") -> "RECORD NEWS"
        name.startsWith("RD ") || anyOf(RECORD_AFFILIATES) -> "RECORD"
        has("BAND NEWS", "BANDNEWS", "BD NEWS") -> "BAND NEWS"
        has("BAND SPORTS", "BANDSPORTS", "BD SPORTS") -> "BAND SPORTS"
        name.startsWith("BD ") || anyOf(BAND_AFFILIATES) -> "BAND"
        has("SPORTV 2", "SPORTV2") -> "SPORTV 2"
        has("SPORTV 3", "SPORTV3") -> "SPORTV 3"
        has("SPORTV", "SPOR TV") -> "SPORTV"
        has("TELECINE") || name.startsWith("TC ") ->
            "TELECINE " + (listOf("ACTION", "PIPOCA", "FUN", "TOUCH", "CULT").firstOrNull { it in name } ?: "PREMIUM")
        has("PREMIERE", "PFC") -> numbered('2'..'8', "PREMIERE", "PREMIERE CLUBES")
        has("ESPN") -> numbered('2'..'6', "ESPN", "ESPN")
        has("HBO") -> listOf("2", "FAMILY", "POP", "MUNDI", "SIGNATURE", "XTREME", "PLUS").firstOrNull { it in name }
            ?.let { if (it == "2") "HBO2" else "HBO $it" } ?: "HBO"
        has("DISCOVERY") || name.startsWith("DISC ") ->
            listOf("KIDS", "TURBO", "THEATER", "SCIENCE", "WORLD", "HOME HEALTH", "ID").firstOrNull { it in name }
                ?.let { "DISCOVERY $it" } ?: "DISCOVERY"
        else -> name
    }
}
