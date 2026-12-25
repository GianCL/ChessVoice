package com.chessvoice.app.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.chessvoice.core.data.BroadcastSendOutcome
import com.chessvoice.core.data.DiscoveredLanPeer
import com.chessvoice.core.data.LichessRelayContract
import com.chessvoice.core.data.LichessRelayPublishPayload
import com.chessvoice.core.data.MatchDeviceRole
import com.chessvoice.core.data.MatchPeerDiscoveryCodec
import com.chessvoice.core.data.MatchSyncEvent
import com.chessvoice.core.data.MatchSyncEventCodec
import com.chessvoice.core.data.MatchTransportAdapter
import com.chessvoice.core.data.MatchTransportMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Adaptador real TCP/LAN (`WIFI_LAN`) ejecutado en hilos separados con timeouts acotados.
 * Bluetooth fue retirado en `AUT-28` para simplificar el enlace a **Red local (LAN/Wi-Fi)**
 * e **Internet / Relay (Lichess Broadcast)**.
 * Nunca bloquea `sharedOtbClock`, `SoundPool` ni el eco TTS half-duplex.
 */
class LanWifiTransportAdapter(
    private val context: Context,
    private val defaultPort: Int = DEFAULT_PORT,
    private val onEventReceived: (MatchSyncEvent) -> Unit = {}
) : MatchTransportAdapter {

    override val mode: MatchTransportMode = MatchTransportMode.WIFI_LAN

    @Volatile
    var peerEndpoint: String = ""

    @Volatile
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chessvoice-lan-sync").apply { isDaemon = true }
    }

    fun startListener(port: Int = defaultPort) {
        if (!running.compareAndSet(false, true)) return
        executor.execute {
            runCatching {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                ss.soTimeout = 2_000
                serverSocket = ss
                while (running.get()) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: continue
                    runCatching {
                        client.soTimeout = READ_TIMEOUT_MS
                        BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8)).use { reader ->
                            val line = reader.readLine()
                            val ev = line?.let { MatchSyncEventCodec.decode(it) }
                            if (ev != null) onEventReceived(ev)
                        }
                    }
                    runCatching { client.close() }
                }
            }
        }
    }

    override fun isAvailable(): Boolean {
        if (peerEndpoint.isBlank()) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.let { runCatching { it.getNetworkCapabilities(it.activeNetwork) }.getOrNull() }
        val onWifiOrEth = caps != null && (
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )
        if (onWifiOrEth) return true
        // Hotspot / AP sin salida a internet: `activeNetwork` puede ser nulo o celular.
        return MatchPeerDiscoveryCodec.isPrivateLanEndpoint(peerEndpoint) &&
            LanPeerDiscoveryService.localSiteIpv4().isNotBlank()
    }

    override fun send(event: MatchSyncEvent): Boolean = sendDirect(peerEndpoint, event)

    fun sendDirect(endpoint: String, event: MatchSyncEvent): Boolean =
        sendTcpEvent(endpoint, event, defaultPort)

    override fun close() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { executor.shutdownNow() }
    }

    companion object {
        const val DEFAULT_PORT = 48787
        private const val CONNECT_TIMEOUT_MS = 1_500
        private const val READ_TIMEOUT_MS = 1_500

        fun sendTcpEvent(endpoint: String, event: MatchSyncEvent, fallbackPort: Int = DEFAULT_PORT): Boolean {
            val (host, port) = parseHostPort(endpoint, fallbackPort) ?: return false
            return runCatching {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    sock.soTimeout = READ_TIMEOUT_MS
                    val writer = OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8)
                    writer.write(MatchSyncEventCodec.encode(event))
                    writer.write("\n")
                    writer.flush()
                }
                true
            }.getOrDefault(false)
        }

        fun parseHostPort(raw: String, fallbackPort: Int): Pair<String, Int>? {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) return null
            val idx = cleaned.lastIndexOf(':')
            return if (idx > 0 && idx < cleaned.lastIndex) {
                val h = cleaned.substring(0, idx).trim()
                val p = cleaned.substring(idx + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: fallbackPort
                if (h.isBlank()) null else h to p
            } else {
                cleaned to fallbackPort
            }
        }
    }
}

/**
 * Adaptador HTTP hacia relay compatible con Lichess Broadcast (sin tokens en el APK).
 * Maneja `2xx` (`Sent`), `429`/`5xx` (`RetryableError` para `BroadcastOutbox`) y `403`/`400`/`409`.
 */
class HttpRelayTransportAdapter(
    @Volatile var relayBaseUrl: String = "",
    @Volatile var role: MatchDeviceRole = MatchDeviceRole.PLAYER
) {
    private val json = Json { encodeDefaults = true }

    fun publish(payload: LichessRelayPublishPayload): BroadcastSendOutcome {
        if (!LichessRelayContract.canPublish(role)) {
            return BroadcastSendOutcome.PermanentError("Solo ARBITER_BROADCASTER puede publicar.")
        }
        val base = relayBaseUrl.trim().trimEnd('/')
        if (!LichessRelayContract.isValidRelayUrl(base)) {
            return BroadcastSendOutcome.PermanentError("URL relay inválida (usa HTTPS o LAN privada).")
        }
        val endpoint = if (base.endsWith("/api/broadcast/publish")) base else "$base/api/broadcast/publish"
        return runCatching {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3_000
                readTimeout = 4_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { w ->
                    w.write(json.encodeToString(payload))
                    w.flush()
                }
                val code = conn.responseCode
                LichessRelayContract.classifyHttpStatus(code)
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            BroadcastSendOutcome.RetryableError(err.message ?: "Error de red")
        }
    }
}

/**
 * Servicio ligero de descubrimiento de pares por UDP broadcast en red local (`AUT-29`).
 * No transmite correos en claro ni tokens, solo nombre abreviado y hash SHA-256 corto.
 */
class LanPeerDiscoveryService(
    private val tcpPort: Int = LanWifiTransportAdapter.DEFAULT_PORT,
    private val discoveryPort: Int = MatchPeerDiscoveryCodec.DEFAULT_DISCOVERY_PORT,
    private val onPeersChanged: (List<DiscoveredLanPeer>) -> Unit = {}
) {
    val localPeerId: String = UUID.randomUUID().toString().replace("-", "").take(12)

    @Volatile
    var localDisplayName: String = "Jugador"

    @Volatile
    var localAccountHash: String = ""

    @Volatile
    var localBusy: Boolean = false

    private val peersById = ConcurrentHashMap<String, DiscoveredLanPeer>()
    private val running = AtomicBoolean(false)

    @Volatile
    private var socket: DatagramSocket? = null

    private val listenerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chessvoice-lan-discovery-rx").apply { isDaemon = true }
    }
    private val beaconExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chessvoice-lan-discovery-tx").apply { isDaemon = true }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        runCatching {
            val sock = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1_500
                bind(InetSocketAddress(discoveryPort))
            }
            socket = sock
            listenerExecutor.execute { listenLoop(sock) }
            beaconExecutor.execute { beaconLoop(sock) }
        }
    }

    private fun listenLoop(sock: DatagramSocket) {
        val buf = ByteArray(512)
        while (running.get()) {
            val pkt = DatagramPacket(buf, buf.size)
            val got = runCatching { sock.receive(pkt); true }.getOrDefault(false)
            val now = System.currentTimeMillis()
            if (got) {
                val raw = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8)
                val ip = pkt.address?.hostAddress.orEmpty()
                val peer = MatchPeerDiscoveryCodec.decodeBeacon(raw, ip, now)
                if (peer != null && peer.peerId != localPeerId) {
                    peersById[peer.peerId] = peer
                    notifySnapshot(now)
                }
            } else {
                notifySnapshot(now)
            }
        }
    }

    private fun beaconLoop(sock: DatagramSocket) {
        while (running.get()) {
            runCatching {
                val payload = MatchPeerDiscoveryCodec.encodeBeacon(
                    peerId = localPeerId,
                    displayName = localDisplayName,
                    tcpPort = tcpPort,
                    accountHash = localAccountHash,
                    busy = localBusy
                ).toByteArray(StandardCharsets.UTF_8)
                val targets = collectBroadcastAddresses()
                for (addr in targets) {
                    runCatching {
                        sock.send(DatagramPacket(payload, payload.size, addr, discoveryPort))
                    }
                }
            }
            runCatching { Thread.sleep(BEACON_INTERVAL_MS) }
        }
    }

    private fun notifySnapshot(nowMs: Long) {
        val active = MatchPeerDiscoveryCodec.pruneStale(peersById.values.toList(), nowMs)
            .sortedBy { it.safeDisplayName.lowercase() }
        val activeIds = active.map { it.peerId }.toSet()
        peersById.keys.retainAll(activeIds)
        onPeersChanged(active)
    }

    fun close() {
        running.set(false)
        runCatching { socket?.close() }
        socket = null
        runCatching { listenerExecutor.shutdownNow() }
        runCatching { beaconExecutor.shutdownNow() }
    }

    companion object {
        private const val BEACON_INTERVAL_MS = 2_500L

        fun localSiteIpv4(fallback: String = ""): String = runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return fallback
            var secondary = ""
            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val ifName = ni.name.orEmpty().lowercase()
                val isLanOrAp = ifName.startsWith("wlan") ||
                    ifName.startsWith("swlan") ||
                    ifName.startsWith("ap") ||
                    ifName.startsWith("softap") ||
                    ifName.startsWith("eth") ||
                    ifName.startsWith("rndis")
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (isLanOrAp) return ip
                        if (secondary.isEmpty()) secondary = ip
                    }
                }
            }
            if (secondary.isNotEmpty()) secondary else fallback
        }.getOrDefault(fallback)

        private fun collectBroadcastAddresses(): List<InetAddress> {
            val out = linkedSetOf<InetAddress>()
            runCatching { out.add(InetAddress.getByName("255.255.255.255")) }
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return out.toList()
                for (ni in ifaces) {
                    if (!ni.isUp || ni.isLoopback) continue
                    for (ia in ni.interfaceAddresses) {
                        val bcast = ia.broadcast
                        if (bcast is Inet4Address) {
                            out.add(bcast)
                        } else if (ia.address is Inet4Address && !ia.address.isLoopbackAddress && ia.networkPrefixLength in 8..30) {
                            computeIpv4Broadcast(ia.address.address, ia.networkPrefixLength.toInt())?.let { out.add(it) }
                        }
                    }
                }
            }
            return out.toList()
        }

        private fun computeIpv4Broadcast(ipBytes: ByteArray, prefixLen: Int): InetAddress? = runCatching {
            if (ipBytes.size != 4) return null
            val mask = (-1) shl (32 - prefixLen)
            val ipInt = ((ipBytes[0].toInt() and 0xFF) shl 24) or
                ((ipBytes[1].toInt() and 0xFF) shl 16) or
                ((ipBytes[2].toInt() and 0xFF) shl 8) or
                (ipBytes[3].toInt() and 0xFF)
            val bcastInt = ipInt or mask.inv()
            InetAddress.getByAddress(
                byteArrayOf(
                    ((bcastInt ushr 24) and 0xFF).toByte(),
                    ((bcastInt ushr 16) and 0xFF).toByte(),
                    ((bcastInt ushr 8) and 0xFF).toByte(),
                    (bcastInt and 0xFF).toByte()
                )
            )
        }.getOrNull()
    }
}
