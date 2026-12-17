package com.saile.sxtream.core.parental

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.SystemAppClock
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.Profile
import java.text.Normalizer

private val COMBINING = Regex("""\p{InCombiningDiacriticalMarks}+""")
private val ADULT_RE = Regex(
    """\b(adulto?s?|xxx|\+18|18\+|porn[oô]?|sexo?|er[oó]tic|onlyfans|playboy|sexy\s*hot|hentai)\b""",
    RegexOption.IGNORE_CASE,
)
private val KIDS_RE = Regex(
    """\b(infantil|infantis|kids?|criancas?|disney|pixar|nickelodeon|nick\s*jr|gloob|boomerang|dreamworks|tooncast|baby\s*tv|animes?|animacao|animacoes|desenhos?|cartoon|discovery\s*kids)\b""",
    RegexOption.IGNORE_CASE,
)

private fun normalize(text: String): String =
    COMBINING.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

data class ParentalConfig(
    val enabled: Boolean = false,
    val pinHash: String? = null,
    val lockAdult: Boolean = true,
    val protectSettings: Boolean = false,
    val hideLocked: Boolean = false,
    val unlockMinutes: Int = 10,
    val lockedCategoryKeys: Set<String> = emptySet(),
)

/** Regras de bloqueio parental e filtragem estrita do perfil infantil. */
class ParentalPolicy(
    private val clock: AppClock = SystemAppClock(),
) {
    private var unlockedUntilMonotonic = 0L

    fun isAdultText(text: String): Boolean = ADULT_RE.containsMatchIn(normalize(text))

    /** Perfil infantil: permite apenas categorias infantis e NUNCA permite adulto. */
    fun isKidsCategory(category: Category): Boolean {
        if (category.adult || isAdultText(category.rawName) || isAdultText(category.title)) return false
        return KIDS_RE.containsMatchIn(normalize("${category.rawName} ${category.title}"))
    }

    fun unlock(minutes: Int) {
        unlockedUntilMonotonic = if (minutes > 0) clock.monotonicMillis() + minutes * 60_000L else 0L
    }

    fun lockNow() {
        unlockedUntilMonotonic = 0L
    }

    fun isTemporarilyUnlocked(): Boolean = clock.monotonicMillis() < unlockedUntilMonotonic

    fun categoryKey(category: Category): String = "${category.kind.name.lowercase()}:${category.id}"

    fun isCategoryHidden(category: Category, profile: Profile, config: ParentalConfig): Boolean {
        if (profile.kids && !isKidsCategory(category)) return true
        return config.hideLocked && isCategoryLocked(category, config)
    }

    fun isCategoryLocked(category: Category, config: ParentalConfig): Boolean {
        if (!config.enabled || config.pinHash.isNullOrBlank()) return false
        if (isTemporarilyUnlocked()) return false
        val adultHit = config.lockAdult && (category.adult || isAdultText(category.rawName))
        return adultHit || categoryKey(category) in config.lockedCategoryKeys
    }

    fun isItemLocked(item: MediaItem, config: ParentalConfig): Boolean {
        if (!config.enabled || config.pinHash.isNullOrBlank()) return false
        if (isTemporarilyUnlocked()) return false
        val adultHit = config.lockAdult && (item.adult || isAdultText(item.rawName))
        val catHit = item.categoryIds.any { "${item.kind.name.lowercase()}:$it" in config.lockedCategoryKeys }
        return adultHit || catHit
    }
}
