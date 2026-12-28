package com.saile.sxtream.core.sync.lan

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.sync.SyncCrypto
import com.saile.sxtream.core.sync.SyncMerger
import com.saile.sxtream.core.sync.SyncPeer
import com.saile.sxtream.core.sync.SyncReport
import com.saile.sxtream.core.sync.SyncSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID

/**
 * Motor de sincronização em rede local (LAN):
 * - Descoberta UDP broadcast/unicast filtrada por `accountTag` (nunca trafega credenciais).
 * - Troca bidirecional cifrada com AES-256-GCM derivado da conta sobre TCP local.
 * - No Android só escuta com o app em primeiro plano (MainActivity.onStart/onStop).
 */
class LanSyncEngine(
    val deviceId: String = "dev_${UUID.randomUUID().toString().take(8)}",
    private val discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var scope: CoroutineScope? = null
    private var tcpServer: ServerSocket? = null
    private var udpListener: DatagramSocket? = null
    private val connectionSlots = Semaphore(MAX_CONCURRENT_CONNECTIONS)

    @Volatile
    var listeningTcpPort: Int = -1
        private set

    fun start(
        accountProvider: () -> Account?,
        snapshotProvider: () -> SyncSnapshot,
        onMerged: (SyncSnapshot) -> Unit,
    ) {
        if (scope != null) return
        // 1. Servidor TCP local para troca cifrada
        val server = runCatching { ServerSocket(0) }.getOrNull() ?: return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        tcpServer = server
        listeningTcpPort = server.localPort

        newScope.launch {
            while (isActive && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                // Limite de conexões simultâneas: o resto é fechado na hora (evita travar TV box com flood na LAN).
                if (!connectionSlots.tryAcquire()) {
                    runCatching { client.close() }
                    continue
                }
                launch {
                    try {
                        handleIncomingTcp(client, accountProvider, snapshotProvider, onMerged)
                    } finally {
                        connectionSlots.release()
                    }
                }
            }
        }

        // 2. Listener UDP para responder descoberta de pares com a mesma conta
        newScope.launch {
            val udp = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 1_500
                    bind(InetSocketAddress(discoveryPort))
                }
            }.getOrNull() ?: return@launch
            udpListener = udp
            val buf = ByteArray(512)
            while (isActive && !udp.isClosed) {
                val pkt = DatagramPacket(buf, buf.size)
                val received = try {
                    udp.receive(pkt)
                    true
                } catch (_: SocketTimeoutException) {
                    false
                } catch (_: Exception) {
                    break
                }
                if (!received) continue
                val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                val parts = msg.split('|')
                if (parts.size == 4 && parts[0] == MSG_PROBE) {
                    val peerId = parts[1]
                    val peerTag = parts[2]
                    val acc = accountProvider() ?: continue
                    val myTag = SyncCrypto.accountTag(acc)
                    if (peerId != deviceId && peerTag == myTag && listeningTcpPort > 0) {
                        val reply = "$MSG_ACK|$deviceId|$myTag|$listeningTcpPort".toByteArray(Charsets.UTF_8)
                        runCatching {
                            udp.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                        }
                    }
                }
            }
            // Se stop() veio antes de o socket ser publicado, só este laço pode liberar a porta.
            runCatching { udp.close() }
        }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        runCatching { tcpServer?.close() }
        tcpServer = null
        listeningTcpPort = -1
        runCatching { udpListener?.close() }
        udpListener = null
    }

    /** Descobre dispositivos na LAN que usam a mesma conta Xtream. */
    suspend fun discoverPeers(account: Account, timeoutMs: Long = 1_800L): List<SyncPeer> = withContext(Dispatchers.IO) {
        val myTag = SyncCrypto.accountTag(account)
        val probeBytes = "$MSG_PROBE|$deviceId|$myTag|$listeningTcpPort".toByteArray(Charsets.UTF_8)
        val found = LinkedHashMap<String, SyncPeer>()

        val sock = runCatching {
            DatagramSocket().apply {
                broadcast = true
                soTimeout = 350
            }
        }.getOrNull() ?: return@withContext emptyList()

        try {
            val targets = broadcastAddresses()
            val deadline = System.currentTimeMillis() + timeoutMs
            var nextSendAt = 0L
            val buf = ByteArray(512)

            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (now >= nextSendAt) {
                    for (addr in targets) {
                        runCatching {
                            sock.send(DatagramPacket(probeBytes, probeBytes.size, addr, discoveryPort))
                        }
                    }
                    nextSendAt = now + 700L
                }
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                    val parts = msg.split('|')
                    if (parts.size == 4 && (parts[0] == MSG_ACK || parts[0] == MSG_PROBE)) {
                        val peerId = parts[1]
                        val peerTag = parts[2]
                        val peerPort = parts[3].toIntOrNull() ?: -1
                        if (peerId != deviceId && peerTag == myTag && peerPort in 1..65535) {
                            found[peerId] = SyncPeer(
                                deviceId = peerId,
                                host = pkt.address.hostAddress.orEmpty(),
                                port = peerPort,
                                accountTag = peerTag,
                            )
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Continua até deadline
                }
            }
        } finally {
            runCatching { sock.close() }
        }
        found.values.toList()
    }

    /** Troca bidirecional cifrada diretamente com um par conhecido (host:port). */
    suspend fun syncWithPeer(
        host: String,
        port: Int,
        account: Account,
        localSnapshot: SyncSnapshot,
    ): SyncSnapshot? = withContext(Dispatchers.IO) {
        val tag = SyncCrypto.accountTag(account)
        val key = SyncCrypto.deriveKey(account)
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4_000)
                socket.soTimeout = 5_000
                val out = DataOutputStream(socket.getOutputStream())
                val inp = DataInputStream(socket.getInputStream())

                val localPlain = json.encodeToString(localSnapshot).toByteArray(Charsets.UTF_8)
                val encrypted = SyncCrypto.encrypt(localPlain, key, tag)
                out.writeInt(encrypted.size)
                out.write(encrypted)
                out.flush()

                val respLen = inp.readInt()
                if (respLen <= 0 || respLen > MAX_PAYLOAD_BYTES) return@runCatching null
                val respCipher = ByteArray(respLen)
                inp.readFully(respCipher)
                val respPlain = SyncCrypto.decrypt(respCipher, key, tag) ?: return@runCatching null
                val remoteSnapshot = json.decodeFromString<SyncSnapshot>(String(respPlain, Charsets.UTF_8))
                SyncMerger.merge(localSnapshot, remoteSnapshot)
            }
        }.getOrNull()
    }

    /** Descobre todos os pares da mesma conta na LAN e sincroniza bidirecionalmente. */
    suspend fun syncWithLan(
        account: Account,
        initialSnapshot: SyncSnapshot,
        onMerged: (SyncSnapshot) -> Unit,
    ): SyncReport {
        val peers = discoverPeers(account)
        if (peers.isEmpty()) {
            return SyncReport(
                peersSynced = 0,
                profilesTotal = initialSnapshot.profiles.size,
                favoritesTotal = initialSnapshot.favorites.size,
                progressTotal = initialSnapshot.progress.size,
                message = "Nenhum aparelho com a mesma conta encontrado na rede local.",
            )
        }
        var current = initialSnapshot
        var syncedCount = 0
        for (peer in peers) {
            val merged = syncWithPeer(peer.host, peer.port, account, current)
            if (merged != null) {
                current = merged
                onMerged(current)
                syncedCount++
            }
        }
        val msg = if (syncedCount > 0) {
            "Sincronizado com $syncedCount aparelho(s) na rede local."
        } else {
            "Aparelhos encontrados, mas não foi possível concluir a troca segura."
        }
        return SyncReport(
            peersSynced = syncedCount,
            profilesTotal = current.profiles.size,
            favoritesTotal = current.favorites.size,
            progressTotal = current.progress.size,
            message = msg,
        )
    }

    private fun handleIncomingTcp(
        socket: Socket,
        accountProvider: () -> Account?,
        snapshotProvider: () -> SyncSnapshot,
        onMerged: (SyncSnapshot) -> Unit,
    ) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 5_000
                val inp = DataInputStream(s.getInputStream())
                val out = DataOutputStream(s.getOutputStream())

                // Tamanho conferido antes de qualquer trabalho caro (PBKDF2, alocação).
                val reqLen = inp.readInt()
                if (reqLen <= 0 || reqLen > MAX_PAYLOAD_BYTES) return
                val acc = accountProvider() ?: return
                val tag = SyncCrypto.accountTag(acc)
                val key = SyncCrypto.deriveKey(acc)
                val reqCipher = ByteArray(reqLen)
                inp.readFully(reqCipher)
                val reqPlain = SyncCrypto.decrypt(reqCipher, key, tag) ?: return
                val remoteSnapshot = json.decodeFromString<SyncSnapshot>(String(reqPlain, Charsets.UTF_8))

                val localSnapshot = snapshotProvider()
                val merged = SyncMerger.merge(localSnapshot, remoteSnapshot)
                onMerged(merged)

                val replyPlain = json.encodeToString(merged).toByteArray(Charsets.UTF_8)
                val replyCipher = SyncCrypto.encrypt(replyPlain, key, tag)
                out.writeInt(replyCipher.size)
                out.write(replyCipher)
                out.flush()
            }
        }
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        runCatching { out += InetAddress.getByName("255.255.255.255") }
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                for (ia in nif.interfaceAddresses) {
                    val addr = ia.address
                    val bcast = ia.broadcast
                    if (addr is Inet4Address && bcast != null) {
                        out += bcast
                    }
                }
            }
        }
        return out.toList()
    }

    companion object {
        const val DEFAULT_DISCOVERY_PORT = 48_621
        // v3: o servidor saiu da chave; aparelhos até a 1.2.2 não sincronizam com os novos.
        private const val MSG_PROBE = "SXSYNC3"
        private const val MSG_ACK = "SXSYNC3_ACK"
        private const val MAX_PAYLOAD_BYTES = 1024 * 1024
        private const val MAX_CONCURRENT_CONNECTIONS = 4
    }
}
