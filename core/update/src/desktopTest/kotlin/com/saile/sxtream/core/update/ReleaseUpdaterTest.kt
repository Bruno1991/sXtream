package com.saile.sxtream.core.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import kotlin.concurrent.thread
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ReleaseUpdaterTest {
    private lateinit var server: ServerSocket
    private lateinit var dir: File
    private val key = newKey()
    private val publicKey = Base64.encode(key.public.encoded)
    private val apk = Random(7).nextBytes(300_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var manifest = ByteArray(0)
    private var signature = ""
    private var apkBody = apk
    private var apkType = "application/vnd.android.package-archive"
    private val ranges = mutableListOf<String?>()
    private val base get() = "http://127.0.0.1:${server.localPort}"

    private fun newKey(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    /** Mesmo formato do scripts/publicar.py: JSON com chaves em ordem e sem espaços, assinatura DER em Base64. */
    private fun publish(code: Long, name: String, pkg: String = AppManifest.PACKAGE, signer: KeyPair = key) {
        manifest = """{"package":"$pkg","sha256":"$sha","size":${apk.size},"versionCode":$code,"versionName":"$name"}""".toByteArray()
        signature = Base64.encode(
            Signature.getInstance("SHA256withECDSA").run {
                initSign(signer.private)
                update(manifest)
                sign()
            },
        )
    }

    private class Response(val code: Int, val headers: Map<String, String> = emptyMap(), val body: ByteArray = ByteArray(0))

    private fun respond(path: String, range: String?): Response = when {
        path == "/r/s/releases/latest/download/app_manifest.json" -> Response(200, body = manifest)
        path == "/r/s/releases/latest/download/app_manifest.json.sig" -> Response(200, body = signature.toByteArray())
        // Como no GitHub: o APK da Release redireciona para outro endereço.
        path.startsWith("/r/s/releases/download/") -> Response(302, mapOf("Location" to "$base/objetos/sXtream.apk"))
        path == "/objetos/sXtream.apk" -> {
            ranges += range
            val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
            if (from != null && apkBody === apk) {
                Response(206, mapOf("Content-Type" to apkType), apk.copyOfRange(from, apk.size))
            } else {
                Response(200, mapOf("Content-Type" to apkType), apkBody)
            }
        }
        else -> Response(404)
    }

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("sxtream-upd").toFile()
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use { s ->
                    val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    val path = input.readLine()?.split(" ")?.getOrNull(1) ?: return@use
                    var range: String? = null
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.lowercase().startsWith("range:")) range = line.substringAfter(":").trim()
                    }
                    val r = respond(path, range)
                    val head = StringBuilder("HTTP/1.1 ${r.code} X\r\nConnection: close\r\nContent-Length: ${r.body.size}\r\n")
                    r.headers.forEach { (k, v) -> head.append("$k: $v\r\n") }
                    s.getOutputStream().apply {
                        write(head.append("\r\n").toString().toByteArray(Charsets.ISO_8859_1))
                        write(r.body)
                        flush()
                    }
                }
            }
        }
    }

    @AfterTest
    fun tearDown() {
        server.close()
        dir.deleteRecursively()
    }

    private fun updater(current: Long = 10100) = ReleaseUpdater(
        "r/s", current, ManifestVerifier(publicKey), dir, { URI(it).toURL().openConnection() as HttpURLConnection }, base,
    )

    @Test
    fun `versao nova aparece com o link da tag`() = runBlocking {
        publish(10101, "1.1.1")
        val update = assertNotNull(updater().check())
        assertEquals("$base/r/s/releases/download/v1.1.1/sXtream.apk", update.url)
    }

    @Test
    fun `mesma versao ou menor nao e atualizacao`() = runBlocking {
        publish(10100, "1.1.0")
        assertNull(updater().check())
        publish(10002, "1.0.2")
        assertNull(updater().check())
    }

    @Test
    fun `assinatura de outra chave e manifesto de outro app sao recusados`() = runBlocking {
        publish(10101, "1.1.1", signer = newKey())
        assertFailsWith<ManifestRejectedException> { updater().check() }
        publish(10101, "1.1.1", pkg = "com.exemplo.outro")
        assertFailsWith<IllegalArgumentException> { updater().check() }
        Unit
    }

    @Test
    fun `baixa seguindo o redirecionamento e confere o SHA`() = runBlocking {
        publish(10101, "1.1.1")
        val updater = updater()
        val update = updater.check()!!
        val file = updater.download(update)
        assertContentEquals(apk, file.readBytes())
        assertEquals(file, updater.ready(update))
    }

    @Test
    fun `retoma do byte em que parou`() = runBlocking {
        publish(10101, "1.1.1")
        val updater = updater()
        val update = updater.check()!!
        File(dir, "sXtream-10101-${sha.take(12)}.partial").writeBytes(apk.copyOf(100_000))
        assertContentEquals(apk, updater.download(update).readBytes())
        assertEquals("bytes=100000-", ranges.last())
    }

    @Test
    fun `arquivo diferente do manifesto e descartado`() = runBlocking {
        publish(10101, "1.1.1")
        apkBody = Random(8).nextBytes(apk.size)
        val updater = updater()
        assertFailsWith<CorruptDownloadException> { updater.download(updater.check()!!) }
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `pagina HTML no lugar do APK nao e aceita`() = runBlocking {
        publish(10101, "1.1.1")
        apkBody = "<html>login do Wi-Fi</html>".toByteArray()
        apkType = "text/html"
        val updater = updater()
        assertIs<IOException>(runCatching { updater.download(updater.check()!!) }.exceptionOrNull())
        assertNull(updater.ready(updater.check()!!))
    }

    @Test
    fun `versao nova apaga o APK da anterior`() = runBlocking {
        publish(10101, "1.1.1")
        File(dir, "sXtream-10100-aaaaaaaaaaaa.apk").writeBytes(ByteArray(10))
        val updater = updater()
        updater.download(updater.check()!!)
        assertEquals(listOf("sXtream-10101-${sha.take(12)}.apk"), dir.list()!!.toList())
    }

    @Test
    fun `estado vai de procurar a instalar e a rodada automatica nao mostra erro`() = runBlocking {
        publish(10101, "1.1.1")
        var installed: File? = null
        var online = false
        val updates = AppUpdates(
            updater = {
                ReleaseUpdater("r/s", 10100, ManifestVerifier(publicKey), dir, { url ->
                    if (!online) throw NoNetworkException("teste")
                    URI(url).toURL().openConnection() as HttpURLConnection
                }, base)
            },
            installer = { installed = it; InstallResult.NEEDS_PERMISSION },
        )
        assertNull(updates.check(automatic = true))
        assertNull(updates.state.value.error)
        assertNull(updates.check())
        assertNotNull(updates.state.value.error)

        online = true
        assertNotNull(updates.check())
        assertNull(updates.state.value.error)
        val file = assertNotNull(updates.download())
        assertNull(updates.state.value.downloaded)
        updates.install(file)
        assertEquals(file, installed)
        assertTrue(updates.state.value.error!!.startsWith("Permita"))
    }
}
