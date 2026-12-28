package com.saile.sxtream.core.epg

import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.EpgEntry
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Baixa o guia completo lendo a resposta aos poucos: a da Claro TV+ passa de 15 MB e o XMLTV de um painel, de 100 MB.
 * As mensagens de erro nunca trazem a URL, que no XMLTV leva usuário e senha.
 */
class GuideSource(
    private val http: HttpClient = defaultHttpClient(),
    private val claroUrl: String = CLARO_URL,
) {
    /** Guia oficial da Claro TV+: nomes de canal brasileiros, igual para todas as contas. */
    suspend fun claro(nowMillis: Long): AppResult<List<EpgEntry>> {
        val from = nowMillis / 1000 - 3_600
        val until = nowMillis / 1000 + WINDOW_AFTER_MS / 1000
        return download(
            url = "$claroUrl?types=&channelIds=&startTime=$from&endTime=$until&location=&channel=PCTV",
            headers = CLARO_HEADERS,
            maxBytes = 64L * MB,
        ) { ClaroGuide.parse(it) }
    }

    /** XMLTV do painel, guardando só os canais pedidos em [wanted] (chaves de [GuideKeys]). */
    suspend fun xmltv(url: String, userAgent: String, wanted: Set<String>, nowMillis: Long): AppResult<List<EpgEntry>> =
        download(url, mapOf(HttpHeaders.UserAgent to userAgent), maxBytes = 512L * MB) { input ->
            readXmltv(input, wanted, nowMillis - WINDOW_BEFORE_MS, nowMillis + WINDOW_AFTER_MS)
        }

    private suspend fun download(
        url: String,
        headers: Map<String, String>,
        maxBytes: Long,
        parse: (InputStream) -> List<EpgEntry>,
    ): AppResult<List<EpgEntry>> = withContext(Dispatchers.IO) {
        try {
            http.prepareGet(url) { headers.forEach { (name, value) -> header(name, value) } }.execute { response ->
                if (!response.status.isSuccess()) {
                    AppResult.Err(AppError.Network("O guia respondeu com erro HTTP ${response.status.value}."))
                } else {
                    val entries = LimitedInput(unpack(response.bodyAsChannel().toInputStream()), maxBytes).use(parse)
                    if (entries.isEmpty()) {
                        AppResult.Err(AppError.Parse("O guia veio sem programação."))
                    } else {
                        AppResult.Ok(entries)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A leitura bloqueante embrulha o cancelamento em IOException.
            ensureActive()
            AppResult.Err(AppError.Network("Não foi possível baixar o guia de programação."))
        }
    }

    companion object {
        private const val MB = 1024L * 1024L
        private const val WINDOW_BEFORE_MS = 3_600_000L
        private const val WINDOW_AFTER_MS = 36L * 3_600_000L
        private const val CLARO_URL = "https://www.clarotvmais.com.br/avsclient/1.2/epg/livechannels"
        private val CLARO_HEADERS = mapOf(
            HttpHeaders.UserAgent to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Safari/537.36",
            HttpHeaders.Accept to "application/json, text/plain, */*",
            HttpHeaders.Origin to "https://www.clarotvmais.com.br",
            HttpHeaders.Referrer to "https://www.clarotvmais.com.br/grade",
        )

        private fun defaultHttpClient() = HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
                requestTimeoutMillis = 15 * 60_000
            }
        }
    }
}

/** Os bytes dizem o formato: há painel que entrega o XMLTV em gzip ou zip sem avisar no cabeçalho. */
internal fun unpack(input: InputStream): InputStream {
    val source = PushbackInputStream(input.buffered(), 2)
    val magic = source.readNBytesCompat(2)
    source.unread(magic)
    return when {
        magic.size < 2 -> source
        magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte() -> GZIPInputStream(source)
        magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte() ->
            ZipInputStream(source).also { zip -> while (zip.nextEntry?.isDirectory == true) Unit }
        else -> source
    }
}

/** `InputStream.readNBytes` só existe a partir do Android 13. */
private fun InputStream.readNBytesCompat(count: Int): ByteArray {
    val bytes = ByteArray(count)
    var size = 0
    while (size < count) {
        val read = read(bytes, size, count - size)
        if (read < 0) break
        size += read
    }
    return bytes.copyOf(size)
}

/** Limite depois de descompactar: arquivo pequeno que infla demais não enche a memória. */
private class LimitedInput(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
    private var total = 0L

    override fun read(): Int = super.read().also { if (it >= 0) count(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count(it) }

    private fun count(bytes: Int) {
        total += bytes
        if (total > maxBytes) throw IOException("Guia acima do limite de tamanho.")
    }
}
