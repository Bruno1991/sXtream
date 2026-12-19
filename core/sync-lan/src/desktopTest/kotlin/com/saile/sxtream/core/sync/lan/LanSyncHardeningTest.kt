package com.saile.sxtream.core.sync.lan

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.sync.SyncCrypto
import com.saile.sxtream.core.sync.SyncSnapshot
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LanSyncHardeningTest {
    private val account = Account("http://painel.exemplo:8080", "bruno", "segredo123")

    @Test
    fun `tag de descoberta não é um SHA-256 rápido da senha Xtream`() {
        // Formato da 1.0.x: 8 bytes de SHA-256 de servidor|usuário|senha, enviado em broadcast UDP.
        val seed = "http://painel.exemplo:8080|bruno|segredo123"
        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("sxtream-lan-tag-v1|$seed".toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
        assertNotEquals(legacy, SyncCrypto.accountTag(account))
    }

    @Test
    fun `servidor recusa payload acima de 1 MB sem ler o corpo`() {
        val port = ServerSocket(0).use { it.localPort }
        val engine = LanSyncEngine(discoveryPort = port)
        engine.start(
            accountProvider = { account },
            snapshotProvider = { SyncSnapshot(deviceId = engine.deviceId, generatedAtMillis = 0L) },
            onMerged = {},
        )
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", engine.listeningTcpPort), 2_000)
                s.soTimeout = 3_000
                DataOutputStream(s.getOutputStream()).apply {
                    writeInt(1_500_000)
                    flush()
                }
                val closed = try {
                    DataInputStream(s.getInputStream()).read() == -1
                } catch (_: SocketTimeoutException) {
                    false
                }
                assertTrue(closed, "o servidor deveria fechar a conexão de imediato")
            }
        } finally {
            engine.stop()
        }
    }

    @Test
    fun `mesma senha em servidores diferentes gera chaves diferentes`() {
        val other = account.copy(server = "http://outro.painel:8080")
        val a = SyncCrypto.deriveKey(account).encoded
        val b = SyncCrypto.deriveKey(other).encoded
        assertEquals(32, a.size)
        assertTrue(!a.contentEquals(b))
    }
}
