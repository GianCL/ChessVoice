package com.chessvoice.app.core.sync

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import com.chessvoice.core.data.BroadcastSendOutcome
import com.chessvoice.core.data.LichessRelayContract
import com.chessvoice.core.data.LichessRelayPublishPayload
import com.chessvoice.core.data.MatchDeviceRole
import com.chessvoice.core.data.MatchSyncEvent
import com.chessvoice.core.data.MatchSyncEventCodec
import com.chessvoice.core.data.MatchTransportAdapter
import com.chessvoice.core.data.MatchTransportMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class BluetoothAccessStatus(
    val ready: Boolean,
    val missingPermissions: List<String>,
    val reasonEs: String
)

/**
 * Verificación segura de permisos Bluetooth en runtime (Android 12+ vs. legacy API 26–30).
 */
object BluetoothPermissionHelper {
    val REQUIRED_PERMISSIONS_API_31: List<String> = listOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN
    )

    fun requiredPermissionsForSdk(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= Build.VERSION_CODES.S) REQUIRED_PERMISSIONS_API_31 else emptyList()

    fun check(context: Context): BluetoothAccessStatus {
        val needed = requiredPermissionsForSdk()
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            return BluetoothAccessStatus(
                ready = false,
                missingPermissions = missing,
                reasonEs = "Faltan permisos Bluetooth de Android 12+ (Dispositivos cercanos)."
            )
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return BluetoothAccessStatus(
                ready = false,
                missingPermissions = emptyList(),
                reasonEs = "Este dispositivo no dispone de adaptador Bluetooth."
            )
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) {
            return BluetoothAccessStatus(
                ready = false,
                missingPermissions = emptyList(),
                reasonEs = "Bluetooth está desactivado."
            )
        }
        return BluetoothAccessStatus(ready = true, missingPermissions = emptyList(), reasonEs = "Bluetooth listo.")
    }

    fun hasConnectPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
}

/**
 * Adaptador real TCP/LAN (`WIFI_LAN`) ejecutado en hilos separados con timeouts acotados.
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
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    override fun send(event: MatchSyncEvent): Boolean {
        val (host, port) = parseHostPort(peerEndpoint, defaultPort) ?: return false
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
 * Adaptador real Bluetooth RFCOMM (`BLUETOOTH`) con verificación segura de permisos Android 12+
 * y cierre limpio. Nunca lanza `SecurityException` ni bloquea el reloj.
 */
class BluetoothRfcommTransportAdapter(
    private val context: Context,
    private val onEventReceived: (MatchSyncEvent) -> Unit = {}
) : MatchTransportAdapter {

    override val mode: MatchTransportMode = MatchTransportMode.BLUETOOTH

    @Volatile
    var targetDeviceAddress: String = ""

    @Volatile
    private var activeSocket: BluetoothSocket? = null
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chessvoice-bt-sync").apply { isDaemon = true }
    }

    override fun isAvailable(): Boolean {
        if (targetDeviceAddress.isBlank()) return false
        return BluetoothPermissionHelper.check(context).ready
    }

    @SuppressLint("MissingPermission")
    override fun send(event: MatchSyncEvent): Boolean {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) return false
        val addr = targetDeviceAddress.trim()
        if (addr.isEmpty()) return false
        val adapter: BluetoothAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return false
        return runCatching {
            val device = adapter.getRemoteDevice(addr)
            val sock = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
            activeSocket = sock
            sock.connect()
            OutputStreamWriter(sock.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(MatchSyncEventCodec.encode(event))
                writer.write("\n")
                writer.flush()
            }
            sock.close()
            activeSocket = null
            true
        }.getOrElse {
            runCatching { activeSocket?.close() }
            activeSocket = null
            false
        }
    }

    fun startServerAcceptOnce() {
        if (!BluetoothPermissionHelper.check(context).ready) return
        executor.execute {
            listenAcceptInternal()
        }
    }

    @SuppressLint("MissingPermission")
    private fun listenAcceptInternal() {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) return
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return
        runCatching {
            val server = adapter.listenUsingRfcommWithServiceRecord("ReyesAjedrezMesa", SERVICE_UUID)
            server.use { ss ->
                val client = ss.accept(5_000) ?: return
                client.use { sock ->
                    BufferedReader(InputStreamReader(sock.inputStream, StandardCharsets.UTF_8)).use { r ->
                        val line = r.readLine()
                        val ev = line?.let { MatchSyncEventCodec.decode(it) }
                        if (ev != null) onEventReceived(ev)
                    }
                }
            }
        }
    }

    override fun close() {
        runCatching { activeSocket?.close() }
        activeSocket = null
        runCatching { executor.shutdownNow() }
    }

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("7e9c3a20-41d5-4b11-9a14-63f4a1c80b25")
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
