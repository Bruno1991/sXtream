package com.saile.sxtream.core.epg

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.LiveChannel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class GuideTest {
    private val hour = 3_600_000L
    private val now = XmltvParser.parseDateMillis("20261228200000 -0300")!!

    private fun channel(title: String, epgId: String = "") =
        LiveChannel("live:1", "1", title, title, listOf("1"), "", false, 0L, 1, title.lowercase(), epgChannelId = epgId)

    private fun xmltv() = """<?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE tv SYSTEM "http://127.0.0.1:9/xmltv.dtd">
        <tv>
          <channel id="a"><display-name>SporTV 2 HD</display-name></channel>
          <channel id="b"><display-name>Outro</display-name></channel>
          <programme start="202612281930 -0300" stop="202612282030 -0300" channel="a"><title>No ar</title><title lang="en">On air</title></programme>
          <programme start="20261228203000 -0300" stop="20261228220000 -0300" channel="a"><title>Depois &amp; mais</title></programme>
          <programme start="20261228100000 -0300" stop="20261228110000 -0300" channel="a"><title>Antigo</title></programme>
          <programme start="20270105100000 -0300" stop="20270105110000 -0300" channel="a"><title>Longe</title></programme>
          <programme start="20261228193000 -0300" stop="20261228203000 -0300" channel="b"><title>Não pedido</title></programme>
        </tv>""".trimIndent()

    @Test
    fun `nome do painel chega ao nome oficial do canal`() {
        assertEquals("SPORTV", normalizeChannelName("BR | SporTV FHD²"))
        assertEquals("SPORTV 2", canonicalChannelName("SPORTV2 [ALT]"))
        assertEquals("GLOBO SP", canonicalChannelName("Globo RBS TV Porto Alegre HD"))
        assertNotEquals(canonicalChannelName("ESPN 2"), canonicalChannelName("ESPN 3"))
    }

    @Test
    fun `datas do XMLTV com e sem segundos e fuso`() {
        assertEquals(XmltvParser.parseDateMillis("20261228230000 +0000"), now)
        assertEquals(XmltvParser.parseDateMillis("202612282000 -0300"), now)
        assertEquals(1_709_164_800_000L, XmltvParser.parseDateMillis("20240229000000"))
        assertNull(XmltvParser.parseDateMillis("20261328000000"))
        assertNull(XmltvParser.parseDateMillis("amanhã"))
    }

    @Test
    fun `XMLTV com DOCTYPE guarda só os canais pedidos e a janela`() {
        val byName = GuideKeys.wantedFromXmltv(listOf(channel("BR | SporTV 2 FHD")))
        val entries = readXmltv(xmltv().byteInputStream(), byName, now - hour, now + 36 * hour)
        assertEquals(setOf("No ar", "Depois & mais"), entries.mapTo(HashSet()) { it.title })
        assertEquals(true, entries.all { it.channelId in GuideKeys.of(channel("SporTV 2")) })

        val byId = GuideKeys.wantedFromXmltv(listOf(channel("Nome qualquer", epgId = "A")))
        assertEquals(2, readXmltv(xmltv().byteInputStream(), byId, now - hour, now + 36 * hour).size)
    }

    @Test
    fun `entidade externa não é lida`() {
        val file = kotlin.io.path.createTempFile().toFile().apply { writeText("SEGREDO") }
        val xml = """<!DOCTYPE tv [<!ENTITY x SYSTEM "${file.toURI()}">]>
            <tv><programme start="20261228193000" stop="20261228203000" channel="a"><title>T &x;</title></programme></tv>"""
        val titles = ArrayList<String>()
        runCatching { XmltvParser.parseStream(xml.byteInputStream()) { titles += it.title } }
        file.delete()
        assertFalse(titles.any { "SEGREDO" in it })
    }

    @Test
    fun `resposta da Claro vira programação e ignora o que veio torto`() {
        val body = """{"response":{"liveChannels":[
            {"name":"ESPN 2 HD","logo":{"x":1},"schedules":[
              {"title":"Jogo","episodeName":"Final","description":"Ao vivo","startTime":${now / 1000},"endTime":${now / 1000 + 3600}},
              {"title":null,"startTime":1,"endTime":2},{"title":"Fim antes","startTime":9,"endTime":3}]},
            {"name":"ESPN 2","schedules":[{"title":"Repetido","startTime":${now / 1000},"endTime":${now / 1000 + 60}}]},
            {"name":null,"schedules":null}]}}"""
        val entry = ClaroGuide.parse(body.byteInputStream()).single()
        assertEquals("Jogo", entry.title)
        assertEquals("Episódio: Final\nAo vivo", entry.description)
        assertEquals(true, entry.channelId in GuideKeys.of(channel("BR: ESPN2 FHD")))
    }

    @Test
    fun `baixa puro, gzip e zip, e o erro nunca mostra a URL`() = runBlocking {
        val plain = xmltv().encodeToByteArray()
        val gzip = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(plain) } }.toByteArray()
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use {
                it.putNextEntry(ZipEntry("guia.xml"))
                it.write(plain)
            }
        }.toByteArray()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        mapOf("/puro" to plain, "/gzip" to gzip, "/zip" to zip, "/ruim" to "<html>".encodeToByteArray()).forEach { (path, body) ->
            server.createContext(path) { exchange ->
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val wanted = GuideKeys.wantedFromXmltv(listOf(channel("SporTV 2")))
            for (path in listOf("puro", "gzip", "zip")) {
                assertEquals(2, assertIs<AppResult.Ok<List<*>>>(GuideSource().xmltv("$base/$path", "t", wanted, now), path).value.size, path)
            }
            for (path in listOf("ruim", "naoexiste")) {
                val error = assertIs<AppResult.Err>(GuideSource().xmltv("$base/$path?password=segredo", "t", wanted, now)).error
                assertFalse("segredo" in error.message || "http" in error.message, error.message)
            }
        } finally {
            server.stop(0)
        }
    }
}
