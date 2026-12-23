package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.GameEvent
import com.saile.sxtream.core.model.GameState

private val GAMES_CATEGORY_RE = Regex("""\b(jogos?|futebol|esportes?|sports?|ppv|campeonato|brasileir|libertadores|champions)\b""", RegexOption.IGNORE_CASE)
private val HOUR_RE = Regex("""\b([01]?\d|2[0-3])\s*[:hH]\s*([0-5]\d)\b""")
private val MATCH_RE = Regex("""^(.+?)\s+(?:x|vs\.?)\s+(.+)$""", RegexOption.IGNORE_CASE)

private val GAMES_OF_DAY_RE = Regex("""\bjogos?\s+(do\s+dia|de\s+hoje)\b""")
private val LEADING_INDEX_RE = Regex("""^\s*[(\[]?\d{1,3}[)\]]\s*""")

/** Separadores entre campos. O hífen só conta entre espaços: "Atlético-MG" é um nome só. */
private val FIELD_SEPARATOR_RE = Regex("""\s*[|•·–—]\s*|\s+-\s+""")
private val EDGE_SYMBOLS_RE = Regex("""^[^\p{L}\p{N}]+|[^\p{L}\p{N})]+$""")

/** Categoria dedicada aos jogos de hoje (tem preferência sobre as de esporte em geral). */
fun isGamesOfDayCategory(categoryName: String): Boolean =
    GAMES_OF_DAY_RE.containsMatchIn(searchKey(categoryName))

fun isGamesCategory(categoryName: String): Boolean =
    GAMES_CATEGORY_RE.containsMatchIn(searchKey(categoryName))

/** Extrai "Time A x Time B" + horário do nome do canal ao vivo. */
fun parseGame(rawChannelName: String, fallbackChampionship: String = ""): GameEvent? {
    val cleaned = stripQualityBadges(cleanChannelTitle(rawChannelName.replace(LEADING_INDEX_RE, "")))
    val hourMatch = HOUR_RE.find(cleaned)
    val hour = hourMatch?.let { "${it.groupValues[1].padStart(2, '0')}:${it.groupValues[2]}" }.orEmpty()
    val withoutHour = hourMatch?.let { cleaned.replaceRange(it.range, " | ") } ?: cleaned
    val parts = withoutHour.split(FIELD_SEPARATOR_RE).map { it.replace(EDGE_SYMBOLS_RE, "") }.filter { it.isNotEmpty() }
    val matchSegment = parts.firstOrNull { MATCH_RE.matches(it) } ?: withoutHour
    val match = MATCH_RE.matchEntire(matchSegment.trim()) ?: return null
    val home = match.groupValues[1].trim()
    val away = match.groupValues[2].trim()
    if (home.length < 2 || away.length < 2) return null
    val champ = parts.firstOrNull { it != matchSegment } ?: fallbackChampionship
    return GameEvent(homeTeam = home, awayTeam = away, hour = hour, championship = champ)
}

/** Calcula estado do jogo (UPCOMING / LIVE / ENDED) a partir do horário local HH:mm. */
fun gameState(hour: String, currentHour: Int, currentMinute: Int): GameState {
    val m = HOUR_RE.matchEntire(hour.trim()) ?: return GameState.UPCOMING
    val gameMins = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    val nowMins = currentHour * 60 + currentMinute
    return when {
        nowMins < gameMins - 10 -> GameState.UPCOMING
        nowMins <= gameMins + 130 -> GameState.LIVE
        else -> GameState.ENDED
    }
}

fun teamInitials(teamName: String): String {
    val words = searchKey(teamName).split(' ').filter { it.length >= 2 }
    return when {
        words.isEmpty() -> teamName.take(2).uppercase()
        words.size == 1 -> words[0].take(3).uppercase()
        else -> "${words[0].first()}${words[1].first()}".uppercase()
    }
}
