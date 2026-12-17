package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.GameEvent
import com.saile.sxtream.core.model.GameState

private val GAMES_CATEGORY_RE = Regex("""\b(jogos?|futebol|esportes?|sports?|ppv|campeonato|brasileir|libertadores|champions)\b""", RegexOption.IGNORE_CASE)
private val HOUR_RE = Regex("""\b([01]?\d|2[0-3])\s*[:hH]\s*([0-5]\d)\b""")
private val MATCH_RE = Regex("""^(.+?)\s+(?:x|vs\.?)\s+(.+)$""", RegexOption.IGNORE_CASE)

fun isGamesCategory(categoryName: String): Boolean =
    GAMES_CATEGORY_RE.containsMatchIn(searchKey(categoryName))

/** Extrai "Time A x Time B" + horário do nome do canal ao vivo. */
fun parseGame(rawChannelName: String, fallbackChampionship: String = ""): GameEvent? {
    val cleaned = cleanChannelTitle(rawChannelName)
    val hourMatch = HOUR_RE.find(cleaned)
    val hour = hourMatch?.let { "${it.groupValues[1].padStart(2, '0')}:${it.groupValues[2]}" }.orEmpty()
    val withoutHour = hourMatch?.let { cleaned.removeRange(it.range) } ?: cleaned
    val parts = withoutHour.split('|', '-', '–', '—').map { it.trim() }.filter { it.isNotEmpty() }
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
