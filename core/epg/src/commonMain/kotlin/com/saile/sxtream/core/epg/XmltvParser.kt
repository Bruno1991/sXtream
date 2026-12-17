package com.saile.sxtream.core.epg

import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpgNowNext
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/** Calcula programa atual, próximo e progresso (0..1) a partir de um instante determinístico. */
fun epgNowNext(entries: List<EpgEntry>, nowMillis: Long): EpgNowNext {
    if (entries.isEmpty()) return EpgNowNext()
    val sorted = entries.sortedBy { it.startMillis }
    val current = sorted.firstOrNull { nowMillis in it.startMillis until it.endMillis }
    val next = if (current != null) {
        sorted.firstOrNull { it.startMillis >= current.endMillis }
    } else {
        sorted.firstOrNull { it.startMillis > nowMillis }
    }
    val progress = if (current != null && current.endMillis > current.startMillis) {
        ((nowMillis - current.startMillis).toFloat() / (current.endMillis - current.startMillis).toFloat())
            .coerceIn(0f, 1f)
    } else {
        0f
    }
    return EpgNowNext(current = current, next = next, progress = progress)
}

/**
 * Parser XMLTV em streaming (SAX — não carrega o arquivo inteiro na memória; proteção XXE ativada).
 * Entrega cada `<programme>` válido via callback `onEntry`.
 */
object XmltvParser {
    private val XMLTV_DATE = Regex("""^(\d{14})(?:\s*([+-]\d{4}))?$""")

    fun parseDateMillis(raw: String): Long? {
        val m = XMLTV_DATE.matchEntire(raw.trim()) ?: return null
        val base = m.groupValues[1]
        val tz = m.groupValues[2].ifEmpty { "+0000" }
        val fmt = SimpleDateFormat("yyyyMMddHHmmssZ", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        return runCatching { fmt.parse("$base$tz")?.time }.getOrNull()
    }

    fun parseStream(input: InputStream, onEntry: (EpgEntry) -> Unit) {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            // Proteção contra XXE em arquivos XMLTV externos
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newSAXParser()
        parser.parse(
            input,
            object : DefaultHandler() {
                private var inProgramme = false
                private var channelId = ""
                private var startMillis = 0L
                private var endMillis = 0L
                private var currentTag = ""
                private val titleBuf = StringBuilder()
                private val descBuf = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    val tag = qName.lowercase()
                    if (tag == "programme") {
                        inProgramme = true
                        channelId = attributes.getValue("channel")?.trim().orEmpty()
                        startMillis = parseDateMillis(attributes.getValue("start").orEmpty()) ?: 0L
                        endMillis = parseDateMillis(attributes.getValue("stop").orEmpty()) ?: 0L
                        titleBuf.setLength(0)
                        descBuf.setLength(0)
                    } else if (inProgramme && (tag == "title" || tag == "desc")) {
                        currentTag = tag
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (!inProgramme) return
                    when (currentTag) {
                        "title" -> titleBuf.append(ch, start, length)
                        "desc" -> descBuf.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String) {
                    val tag = qName.lowercase()
                    if (tag == currentTag) currentTag = ""
                    if (tag == "programme" && inProgramme) {
                        inProgramme = false
                        val title = titleBuf.toString().trim()
                        if (channelId.isNotEmpty() && title.isNotEmpty() && endMillis > startMillis) {
                            onEntry(
                                EpgEntry(
                                    channelId = channelId,
                                    title = title,
                                    description = descBuf.toString().trim(),
                                    startMillis = startMillis,
                                    endMillis = endMillis,
                                ),
                            )
                        }
                    }
                }
            },
        )
    }
}
