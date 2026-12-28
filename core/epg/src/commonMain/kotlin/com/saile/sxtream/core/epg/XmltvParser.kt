package com.saile.sxtream.core.epg

import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpgNowNext
import java.io.InputStream
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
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
 * Parser XMLTV em streaming (SAX — não carrega o arquivo inteiro na memória). Entrega cada canal declarado e cada
 * `<programme>` válido. Entidades externas nunca são buscadas; a linha `<!DOCTYPE tv SYSTEM "xmltv.dtd">`, comum
 * nesses arquivos, é aceita sem abrir a DTD.
 */
object XmltvParser {
    private val XMLTV_DATE = Regex("""^(\d{12})(\d{2})?\s*(?:Z|([+-])(\d{2}):?(\d{2}))?$""", RegexOption.IGNORE_CASE)

    /** `AAAAMMDDHHMM[SS] [+-HHMM]`. Conta própria: `SimpleDateFormat` pesa em centenas de milhares de datas. */
    fun parseDateMillis(raw: String): Long? {
        val match = XMLTV_DATE.matchEntire(raw.trim()) ?: return null
        val (digits, seconds, sign, zoneHours, zoneMinutes) = match.destructured
        fun part(from: Int, to: Int) = digits.substring(from, to).toInt()
        val month = part(4, 6)
        val day = part(6, 8)
        val hour = part(8, 10)
        val minute = part(10, 12)
        val second = seconds.ifEmpty { "0" }.toInt()
        if (month !in 1..12 || day !in 1..31 || hour > 23 || minute > 59 || second > 59) return null
        val offset = if (sign.isEmpty()) 0 else (zoneHours.toInt() * 60 + zoneMinutes.toInt()) * (if (sign == "-") -1 else 1)
        return ((daysSinceEpoch(part(0, 4), month, day) * 24 + hour) * 60 + minute - offset) * 60_000L + second * 1000L
    }

    private fun daysSinceEpoch(year: Int, month: Int, day: Int): Long {
        val shifted = if (month <= 2) year - 1 else year
        val era = shifted / 400
        val yearOfEra = shifted - era * 400
        val dayOfYear = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
        return era * 146_097L + yearOfEra * 365L + yearOfEra / 4 - yearOfEra / 100 + dayOfYear - 719_468L
    }

    fun parseStream(
        input: InputStream,
        onChannel: (id: String, name: String) -> Unit = { _, _ -> },
        onEntry: (EpgEntry) -> Unit,
    ) {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            // O leitor do Android não conhece parte destas opções; lá vale o resolveEntity vazio do Handler.
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        factory.newSAXParser().parse(input, Handler(onChannel, onEntry))
    }

    private class Handler(
        private val onChannel: (String, String) -> Unit,
        private val onEntry: (EpgEntry) -> Unit,
    ) : DefaultHandler() {
        private var parent = ""
        private var channelId = ""
        private var startMillis = 0L
        private var endMillis = 0L
        private var field = ""
        private var title = ""
        private var description = ""
        private val text = StringBuilder()

        override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            val tag = qName.lowercase()
            when {
                tag == "programme" -> {
                    parent = tag
                    channelId = attributes.getValue("channel")?.trim().orEmpty()
                    startMillis = parseDateMillis(attributes.getValue("start").orEmpty()) ?: 0L
                    endMillis = parseDateMillis(attributes.getValue("stop").orEmpty()) ?: 0L
                    title = ""
                    description = ""
                }
                tag == "channel" -> {
                    parent = tag
                    channelId = attributes.getValue("id")?.trim().orEmpty()
                }
                parent == "programme" && (tag == "title" || tag == "desc") || parent == "channel" && tag == "display-name" -> {
                    field = tag
                    text.setLength(0)
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (field.isNotEmpty()) text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            val tag = qName.lowercase()
            if (tag == field) {
                field = ""
                val value = text.toString().trim()
                when (tag) {
                    // Título em vários idiomas: vale o primeiro.
                    "title" -> title = title.ifEmpty { value }
                    "desc" -> description = description.ifEmpty { value }
                    "display-name" -> if (channelId.isNotEmpty() && value.isNotEmpty()) onChannel(channelId, value)
                }
            } else if (tag == parent) {
                parent = ""
                if (tag == "programme" && channelId.isNotEmpty() && title.isNotEmpty() && startMillis > 0L && endMillis > startMillis) {
                    onEntry(EpgEntry(channelId, title, description, startMillis, endMillis))
                }
            }
        }
    }
}

/** Programas dos canais pedidos dentro da janela, já com a chave de [GuideKeys]. */
internal fun readXmltv(input: InputStream, wanted: Set<String>, fromMillis: Long, untilMillis: Long): List<EpgEntry> {
    val keysById = HashMap<String, MutableSet<String>>()
    val takenNames = HashSet<String>()
    val entries = ArrayList<EpgEntry>()
    XmltvParser.parseStream(
        input,
        onChannel = { id, name ->
            listOf(canonicalChannelName(name), normalizeChannelName(name))
                .filter { it.isNotEmpty() }
                .map(GuideKeys::ofName)
                .filter { it in wanted && takenNames.add(it) }
                .forEach { keysById.getOrPut(id) { LinkedHashSet() } += it }
        },
        onEntry = { entry ->
            if (entry.endMillis > fromMillis && entry.startMillis < untilMillis && entries.size < MAX_PROGRAMMES) {
                val keys = listOfNotNull(GuideKeys.ofId(entry.channelId).takeIf { it in wanted }) + keysById[entry.channelId].orEmpty()
                val description = entry.description.take(MAX_XMLTV_DESCRIPTION)
                keys.forEach { entries += entry.copy(channelId = it, description = description) }
            }
        },
    )
    return entries
}

/** Teto para a memória de uma TV box; com a janela de 36 h passa de mil canais. */
private const val MAX_PROGRAMMES = 60_000
private const val MAX_XMLTV_DESCRIPTION = 300
