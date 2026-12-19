package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.Quality
import kotlin.test.Test
import kotlin.test.assertEquals

class TextCleanerTest {
    @Test
    fun `remove prefixo de país conhecido`() {
        assertEquals("Globo", cleanChannelTitle("BR | Globo FHD"))
        assertEquals("Globo", cleanChannelTitle("BR: Globo"))
        assertEquals("RTP 1", cleanChannelTitle("[PT] RTP 1"))
        assertEquals("Lançamentos", cleanCategoryTitle("BR | Lançamentos"))
    }

    @Test
    fun `não corta marca de duas ou três letras que não é país`() {
        assertEquals("TNT - Séries", cleanChannelTitle("TNT - Séries"))
        assertEquals("HBO - Max", cleanChannelTitle("HBO - Max"))
        assertEquals("Up - Altas Aventuras", cleanMediaTitle("Up - Altas Aventuras (2009)"))
    }

    @Test
    fun `qualidade continua detectada`() {
        assertEquals(Quality.UHD_4K, qualityOf("Filme [4K]"))
        assertEquals(Quality.FHD, qualityOf("Globo FHD"))
        assertEquals(Quality.HD, qualityOf("Canal 720p"))
        assertEquals(Quality.SD, qualityOf("Canal SD"))
        assertEquals(Quality.NONE, qualityOf("Canal"))
    }
}
