package com.saile.sxtream.core.parental

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdultTextTest {
    private val policy = ParentalPolicy()

    @Test
    fun `reconhece marcas comuns de conteúdo adulto`() {
        listOf(
            "Filmes 18+",
            "Canais +18",
            "XXX Premium",
            "Erótico",
            "Filmes Eróticos",
            "Pornografia",
            "Pornô HD",
            "Sexy Hot",
            "Adultos",
            "Hentai",
            "Hustler TV",
            "Penthouse HD",
        ).forEach { assertTrue(policy.isAdultText(it), "deveria ser adulto: $it") }
    }

    @Test
    fun `não marca títulos comuns como adulto`() {
        listOf(
            "Adult Swim",
            "Sex Education",
            "Sex and the City",
            "Sessão da Tarde",
            "Copa 2018",
            "Canal 18",
            "Esporte Interativo",
        ).forEach { assertFalse(policy.isAdultText(it), "não deveria ser adulto: $it") }
    }
}
