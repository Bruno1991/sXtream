package com.saile.sxtream.core.parental

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ParentalPolicyTest {
    @Test
    fun `perfil infantil libera Disney e Animes e sempre bloqueia adulto`() {
        val policy = ParentalPolicy()
        val kid = Profile(id = "kid", name = "Crianças", kids = true)
        val disney = Category(id = "1", kind = MediaKind.VOD, rawName = "Disney & Pixar", title = "Disney & Pixar")
        val anime = Category(id = "2", kind = MediaKind.SERIES, rawName = "Animes Legendados", title = "Animes Legendados")
        val adult = Category(id = "99", kind = MediaKind.LIVE, rawName = "Adulto +18", title = "Adulto +18", adult = true)
        val animeAdult = Category(id = "98", kind = MediaKind.SERIES, rawName = "Animes Hentai +18", title = "Animes Hentai +18")

        assertTrue(policy.isKidsCategory(disney))
        assertTrue(policy.isKidsCategory(anime))
        assertFalse(policy.isKidsCategory(adult))
        assertFalse(policy.isKidsCategory(animeAdult))
        assertTrue(policy.isCategoryHidden(adult, kid, ParentalConfig()))
        assertFalse(policy.isCategoryHidden(disney, kid, ParentalConfig()))
    }

    @Test
    fun `janela de desbloqueio respeita relogio monotonico`() {
        var mono = 1_000L
        val clock = object : AppClock {
            override fun nowEpochMillis() = 0L
            override fun monotonicMillis() = mono
        }
        val policy = ParentalPolicy(clock)
        val cfg = ParentalConfig(enabled = true, pinHash = "hash", lockAdult = true, unlockMinutes = 5)
        val adult = Category(id = "99", kind = MediaKind.LIVE, rawName = "XXX", title = "XXX", adult = true)

        assertTrue(policy.isCategoryLocked(adult, cfg))
        policy.unlock(5)
        assertFalse(policy.isCategoryLocked(adult, cfg))
        mono += 5 * 60_000L + 1L
        assertTrue(policy.isCategoryLocked(adult, cfg))
    }
}
