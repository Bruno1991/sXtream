package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.LiveMaxQuality
import com.saile.sxtream.core.model.Quality
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveVariantsTest {
    private var nextId = 1

    private fun channel(name: String, category: String = "1", inherited: Quality = Quality.NONE, icon: String = "") = (nextId++).toString().let { id ->
        LiveChannel("live:$id", id, name, name, listOf(category), icon, false, 0L, nextId, name.lowercase(), quality = inherited)
    }

    private fun titles(cards: List<LiveChannel>) = cards.map { it.title to it.variants.size }

    @Test
    fun `qualidades do mesmo canal viram um cartão na melhor até Full HD`() {
        val card = groupLiveChannels(listOf(channel("ESPN SD"), channel("ESPN 4K"), channel("ESPN FHD", icon = "i"), channel("ESPN HD"))).single()
        assertEquals("ESPN", card.title)
        assertEquals("3", card.id)
        assertEquals("i", card.iconUrl)
        assertEquals(listOf("ESPN 4K", "ESPN FHD", "ESPN HD", "ESPN SD"), card.variants.map { it.title })
        assertEquals("ESPN FHD", card.exactTitle())
    }

    @Test
    fun `limite de qualidade e de internet escolhem a transmissão`() {
        val list = listOf(channel("ESPN 4K"), channel("ESPN FHD"), channel("ESPN HD"), channel("ESPN SD"))
        fun pick(max: LiveMaxQuality, mbps: Int = 0) = groupLiveChannels(list, max, mbps).single().quality
        assertEquals(Quality.UHD_4K, pick(LiveMaxQuality.UHD_4K))
        assertEquals(Quality.HD, pick(LiveMaxQuality.AUTO, mbps = 10))
        assertEquals(Quality.SD, pick(LiveMaxQuality.AUTO, mbps = 2))
    }

    @Test
    fun `sem nada dentro do limite toca a mais leve que houver`() {
        val card = groupLiveChannels(listOf(channel("Globo 4K"), channel("Globo FHD")), bandwidthMbps = 2).single()
        assertEquals(Quality.FHD, card.quality)
    }

    @Test
    fun `nomes iguais sem marca são canais diferentes, mesmo com qualidade herdada da categoria`() {
        assertEquals(listOf("JOGO" to 1, "JOGO" to 1), titles(groupLiveChannels(listOf(channel("JOGO"), channel("JOGO")))))
        val inherited = listOf(channel("JOGO", inherited = Quality.FHD), channel("JOGO", inherited = Quality.FHD))
        assertEquals(2, groupLiveChannels(inherited).size)
    }

    @Test
    fun `segunda fonte entra no cartão e canal parecido fica separado`() {
        val cards = groupLiveChannels(listOf(channel("SporTV HD"), channel("SporTV HD²"), channel("Paramount HD"), channel("Paramount+ HD"), channel("SporTV 2 HD")))
        assertEquals(listOf("SporTV" to 2, "Paramount" to 1, "Paramount+" to 1, "SporTV 2" to 1), titles(cards))
    }

    @Test
    fun `categorias diferentes não se misturam`() {
        assertEquals(2, groupLiveChannels(listOf(channel("Globo HD"), channel("Globo FHD", category = "2"))).size)
    }

    @Test
    fun `trocar de transmissão mantém o cartão completo`() {
        val card = groupLiveChannels(listOf(channel("ESPN FHD"), channel("ESPN SD"))).single()
        val sd = card.withVariant("2")!!
        assertEquals("ESPN" to 2, sd.title to sd.variants.size)
        assertEquals("ESPN SD", sd.exactTitle())
        assertNull(card.withVariant("99"))
    }
}
