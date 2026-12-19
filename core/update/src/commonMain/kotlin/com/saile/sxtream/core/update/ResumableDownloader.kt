package com.saile.sxtream.core.update

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Resposta HTTP de erro (404 = arquivo que não está na Release). */
class HttpStatusException(val status: Int) : IOException("O servidor respondeu $status")

/** O arquivo baixado não confere com o SHA-256 do manifesto (o parcial é descartado). */
class CorruptDownloadException(name: String) : IOException("Arquivo corrompido: $name")

/** Sem rede permitida agora. */
class NoNetworkException(message: String) : IOException(message)

/**
 * Download com retomada (HTTP Range), seguindo o redirecionamento do GitHub. Continua do byte em que parou, nunca
 * grava além do tamanho do manifesto, não aceita página HTML (portal de Wi-Fi) no lugar do arquivo e calcula o
 * SHA-256 enquanto baixa.
 */
class ResumableDownloader(private val open: (String) -> HttpURLConnection) {

    /** Baixa [url] em [part] até [size] bytes e devolve o SHA-256 (hex) do arquivo completo. */
    suspend fun download(url: String, part: File, size: Long, onBytes: (Long) -> Unit = {}): String {
        require(url.startsWith("https://") || url.startsWith("http://127.0.0.1")) { "link inválido" }
        part.parentFile?.mkdirs()
        if (part.length() > size) part.delete()
        val have = part.length()
        val digest = MessageDigest.getInstance("SHA-256")
        if (have > 0) part.inputStream().use { input -> input.copyTo(have) { b, n -> digest.update(b, 0, n) } }
        if (have < size) {
            val conn = open(url).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            try {
                val start = when (val code = conn.responseCode) {
                    206 -> have
                    200 -> {
                        // getContentLengthLong só existe a partir do Android 7.
                        val length = conn.getHeaderField("Content-Length")?.toLongOrNull()
                        if (length != size || conn.contentType.orEmpty().lowercase().startsWith("text/")) {
                            throw IOException("Resposta inesperada do servidor (${conn.contentType ?: "sem tipo"})")
                        }
                        digest.reset()
                        0L
                    }
                    else -> throw HttpStatusException(code)
                }
                RandomAccessFile(part, "rw").use { file ->
                    file.setLength(start)
                    file.seek(start)
                    var done = start
                    conn.inputStream.use { input ->
                        input.copyTo(size - start) { buffer, n ->
                            currentCoroutineContext().ensureActive()
                            file.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            done += n
                            onBytes(done)
                        }
                    }
                    if (done < size) throw IOException("Download interrompido em $done de $size bytes")
                    file.fd.sync()
                }
            } finally {
                conn.disconnect()
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private inline fun InputStream.copyTo(limit: Long, block: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var left = limit
        while (left > 0) {
            val n = read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) break
            block(buffer, n)
            left -= n
        }
    }
}
