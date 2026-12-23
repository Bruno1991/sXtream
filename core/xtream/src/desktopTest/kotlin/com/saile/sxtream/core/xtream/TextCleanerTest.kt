package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Quality
import kotlin.test.Test
import kotlin.test.assertEquals

class TextCleanerTest {
    @Test
    fun `remove prefixo de país conhecido preservando qualidade no nome do canal`() {
        assertEquals("Globo FHD", cleanChannelTitle("BR | Globo FHD"))
        assertEquals("Globo H265", cleanChannelTitle("BR | Globo H265"))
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

    @Test
    fun `cleanLiveCategoryTitle remove prefixos Canais e qualidades H264 H265 Full HD 4K`() {
        assertEquals("SBT", cleanLiveCategoryTitle("Canais | SBT"))
        assertEquals("SBT", cleanLiveCategoryTitle("SBT H264"))
        assertEquals("SBT", cleanLiveCategoryTitle("SBT H.265"))
        assertEquals("SBT", cleanLiveCategoryTitle("BR | Canais | SBT Full HD"))
        assertEquals("Globo", cleanLiveCategoryTitle("TV | Globo 4K UHD"))
        assertEquals("Esportes", cleanLiveCategoryTitle("Canais - Esportes HEVC [60FPS]"))
        // Categoria que só tem nome de qualidade não pode ficar vazia
        assertEquals("4K", cleanLiveCategoryTitle("Canais | 4K"))
    }

    @Test
    fun `mergeLiveCategories unifica subdiretorios duplicados por qualidade e remapeia canais`() {
        val cats = listOf(
            Category(id = "1", kind = MediaKind.LIVE, rawName = "Canais | SBT", title = "Canais | SBT"),
            Category(id = "2", kind = MediaKind.LIVE, rawName = "SBT H264", title = "SBT H264"),
            Category(id = "3", kind = MediaKind.LIVE, rawName = "Canais | SBT Full HD", title = "Canais | SBT Full HD"),
            Category(id = "4", kind = MediaKind.LIVE, rawName = "SBT H265", title = "SBT H265"),
            Category(id = "5", kind = MediaKind.LIVE, rawName = "Canais | Globo HD", title = "Canais | Globo HD"),
            Category(id = "6", kind = MediaKind.LIVE, rawName = "Globo 4K", title = "Globo 4K"),
            Category(id = "7", kind = MediaKind.LIVE, rawName = "Canais | Adultos HD", title = "Canais | Adultos HD", adult = true),
            Category(id = "8", kind = MediaKind.LIVE, rawName = "Adultos H265", title = "Adultos H265", adult = true),
        )
        val channels = listOf(
            // Canal salvo no banco antigo sem qualidade no title, mas rawName tem "HD"
            LiveChannel(key = "live:10", id = "10", rawName = "BR | SBT Bahia HD", title = "SBT Bahia", categoryIds = listOf("1"), iconUrl = "", adult = false, addedMillis = 0L, num = 1, searchText = "sbt bahia"),
            // Canal sem qualidade no rawName, mas vindo da categoria "SBT H264" -> herda "H264"
            LiveChannel(key = "live:11", id = "11", rawName = "SBT Bahia", title = "SBT Bahia", categoryIds = listOf("2"), iconUrl = "", adult = false, addedMillis = 0L, num = 2, searchText = "sbt bahia"),
            // Canal sem qualidade no rawName vindo de "Canais | SBT Full HD" -> herda "Full HD"
            LiveChannel(key = "live:12", id = "12", rawName = "SBT Bahia", title = "SBT Bahia", categoryIds = listOf("3", "4"), iconUrl = "", adult = false, addedMillis = 0L, num = 3, searchText = "sbt bahia"),
            // Canal que já tem "4K" no rawName vindo de "Globo 4K" -> não duplica "4K"
            LiveChannel(key = "live:20", id = "20", rawName = "Globo 4K", title = "Globo", categoryIds = listOf("6"), iconUrl = "", adult = false, addedMillis = 0L, num = 4, searchText = "globo"),
            LiveChannel(key = "live:30", id = "30", rawName = "Adulto 1", title = "Adulto 1", categoryIds = listOf("8"), iconUrl = "", adult = true, addedMillis = 0L, num = 5, searchText = "adulto 1"),
        )

        val (mergedCats, mergedItems) = mergeLiveCategories(cats, channels)
        assertEquals(listOf("SBT", "Globo", "Adultos"), mergedCats.map { it.title })
        assertEquals(listOf("1", "5", "7"), mergedCats.map { it.id })

        val sbtChannels = mergedItems.filterIsInstance<LiveChannel>().filter { "1" in it.categoryIds }
        assertEquals(listOf("10", "11", "12"), sbtChannels.map { it.id })
        assertEquals(
            listOf("SBT Bahia HD", "SBT Bahia H264", "SBT Bahia Full HD"),
            sbtChannels.map { it.title },
        )
        // Sem duplicatas de categoryIds após merge de "3" e "4" -> "1"
        assertEquals(listOf("1"), sbtChannels.first { it.id == "12" }.categoryIds)

        val globoChannels = mergedItems.filterIsInstance<LiveChannel>().filter { "5" in it.categoryIds }
        assertEquals(listOf("20"), globoChannels.map { it.id })
        assertEquals(listOf("Globo 4K"), globoChannels.map { it.title })

        val adultChannels = mergedItems.filterIsInstance<LiveChannel>().filter { "7" in it.categoryIds }
        assertEquals(listOf("30"), adultChannels.map { it.id })
        assertEquals(listOf("Adulto 1 H265"), adultChannels.map { it.title })
    }

    @Test
    fun `parseBackupServers normaliza, remove duplicatas e exclui servidor principal`() {
        assertEquals(
            listOf("http://dns2.exemplo", "https://dns3.exemplo"),
            parseBackupServers("dns1.exemplo, dns2.exemplo; https://dns3.exemplo\ndns2.exemplo", "http://dns1.exemplo"),
        )
    }
}
