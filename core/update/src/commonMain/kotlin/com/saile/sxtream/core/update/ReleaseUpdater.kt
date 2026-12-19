package com.saile.sxtream.core.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUpdate(val manifest: AppManifest, val url: String)

/**
 * Atualização do próprio app: manifesto assinado da última Release do GitHub, APK com retomada e SHA-256 conferido.
 * A instalação fica com o Android, que pede confirmação e exige a mesma assinatura do app instalado.
 *
 * Arquivos em [dir]: `sXtream-<versionCode>-<sha12>.apk` (pronto) e `.partial` (baixando). Uma versão nunca emenda no
 * parcial de outra.
 */
class ReleaseUpdater(
    private val repo: String,
    private val currentVersion: Long,
    private val verifier: ManifestVerifier,
    private val dir: File,
    private val open: (String) -> HttpURLConnection,
    private val base: String = "https://github.com",
) {
    private val downloader = ResumableDownloader(open)

    /** Lê o manifesto da última Release; devolve a atualização, ou null se o app já está em dia. */
    suspend fun check(): AppUpdate? = withContext(Dispatchers.IO) {
        val raw = read("$base/$repo/releases/latest/download/app_manifest.json")
        val signature = read("$base/$repo/releases/latest/download/app_manifest.json.sig").decodeToString()
        if (!verifier.verify(raw, signature)) throw ManifestRejectedException()
        val manifest = AppManifest.parse(raw)
        if (manifest.versionCode <= currentVersion) {
            null
        } else {
            AppUpdate(manifest, "$base/$repo/releases/download/v${manifest.versionName}/sXtream.apk")
        }
    }

    /** APK já baixado e conferido para [update], se existir. */
    fun ready(update: AppUpdate): File? =
        File(dir, baseName(update.manifest) + ".apk").takeIf { it.length() == update.manifest.size }

    /** Apaga APKs e parciais que não são de [keep] (depois de instalar, ou quando sai versão nova). */
    fun clean(keep: AppUpdate? = null) {
        val prefix = keep?.let { baseName(it.manifest) + "." }
        dir.listFiles()?.forEach { if (prefix == null || !it.name.startsWith(prefix)) it.delete() }
    }

    suspend fun download(update: AppUpdate, onBytes: (Long) -> Unit = {}): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        clean(keep = update)
        ready(update)?.let { return@withContext it }
        val part = File(dir, baseName(update.manifest) + ".partial")
        val sha = try {
            downloader.download(update.url, part, update.manifest.size, onBytes)
        } catch (e: HttpStatusException) {
            part.delete()
            throw e
        }
        if (sha != update.manifest.sha256) {
            part.delete()
            throw CorruptDownloadException("APK ${update.manifest.versionName}")
        }
        val apk = File(dir, baseName(update.manifest) + ".apk")
        apk.delete()
        if (!part.renameTo(apk)) throw IOException("Não foi possível salvar o APK")
        apk
    }

    private fun baseName(m: AppManifest) = "sXtream-${m.versionCode}-${m.sha256.take(12)}"

    private fun read(url: String): ByteArray {
        val conn = open(url).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw HttpStatusException(code)
            return conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_MANIFEST_BYTES) throw IOException("Manifesto grande demais")
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val MAX_MANIFEST_BYTES = 64 * 1024
    }
}
