package com.saile.sxtream.core.epg

import com.saile.sxtream.core.model.EpgEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class EpgTest {
    @Test
    fun `parseStream le XMLTV em streaming e epgNowNext calcula progresso deterministico`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <programme start="20261217200000 -0300" stop="20261217210000 -0300" channel="globo.br">
                <title>Jornal Nacional</title>
                <desc>Noticiário ao vivo.</desc>
              </programme>
              <programme start="20261217210000 -0300" stop="20261217220000 -0300" channel="globo.br">
                <title>Novela das 9</title>
              </programme>
            </tv>
        """.trimIndent()

        val entries = mutableListOf<EpgEntry>()
        XmltvParser.parseStream(xml.byteInputStream(Charsets.UTF_8)) { entries += it }
        assertEquals(2, entries.size)
        assertEquals("Jornal Nacional", entries[0].title)
        assertEquals("Noticiário ao vivo.", entries[0].description)

        val mid = (entries[0].startMillis + entries[0].endMillis) / 2L
        val nowNext = epgNowNext(entries, mid)
        assertNotNull(nowNext.current)
        assertEquals("Jornal Nacional", nowNext.current?.title)
        assertEquals("Novela das 9", nowNext.next?.title)
        assertEquals(0.5f, nowNext.progress, 0.01f)
    }
}
