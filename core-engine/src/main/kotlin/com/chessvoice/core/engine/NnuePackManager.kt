package com.chessvoice.core.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

sealed interface NnuePackState {
    data object NotDownloaded : NnuePackState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : NnuePackState
    data object Verifying : NnuePackState
    data class Ready(
        val fileName: String,
        val sizeBytes: Long,
        val filePath: String
    ) : NnuePackState
    data class Error(val message: String) : NnuePackState
}

/**
 * Gestor descargable bajo demanda para la red oficial **`nn-1a298aa575a0.nnue`** (`AUT-66-DOWNLOADABLE-NNUE`).
 * Reutiliza el patrón seguro offline-first de `NeuralVoicePackManager` / `PuzzlePackManager`:
 * - Descarga HTTPS hacia `filesDir/nnue/nn-1a298aa575a0.nnue` con reanudación `Range` y progreso `%`.
 * - Cancelación inmediata sin corromper archivos previos.
 * - Verificación streaming **SHA-256** antes de promover `.part` -> `.nnue`.
 * - Fallback seguro: `getInstalledFileOrNull()` devuelve `null` si aún no está instalada.
 */
class NnuePackManager(
    val nnueDir: File,
    val fileName: String = DEFAULT_FILE_NAME,
    val expectedSizeBytes: Long = DEFAULT_SIZE_BYTES,
    val expectedSha256Hex: String = DEFAULT_SHA256_HEX,
    val downloadUrl: String = DEFAULT_DOWNLOAD_URL,
    private val allowLoopbackHttpForTests: Boolean = false
) {
    private val _state = MutableStateFlow<NnuePackState>(NnuePackState.NotDownloaded)
    val state: StateFlow<NnuePackState> = _state.asStateFlow()

    private val cancelRequested = AtomicBoolean(false)
    private val downloadActive = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nnue-pack-downloader").apply { isDaemon = true }
    }

    val targetFile: File get() = File(nnueDir, fileName)
    val partFile: File get() = File(nnueDir, "$fileName.part")
    val verifiedMarkerFile: File get() = File(nnueDir, "$fileName.sha256.ok")

    @Volatile
    var onPackChanged: (() -> Unit)? = null

    init {
        refreshState()
    }

    fun getInstalledFileOrNull(): File? {
        val f = targetFile
        val marker = verifiedMarkerFile
        if (!f.exists() || !f.isFile || f.length() != expectedSizeBytes) return null
        if (!marker.exists()) return null
        val savedSha = runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull().orEmpty()
        return if (savedSha.equals(expectedSha256Hex, ignoreCase = true)) f else null
    }

    fun isInstalled(): Boolean = getInstalledFileOrNull() != null

    fun refreshState(): NnuePackState {
        if (downloadActive.get()) return _state.value
        val installed = getInstalledFileOrNull()
        val next = if (installed != null) {
            NnuePackState.Ready(fileName, installed.length(), installed.absolutePath)
        } else {
            NnuePackState.NotDownloaded
        }
        _state.value = next
        return next
    }

    fun startDownloadAsync() {
        if (!downloadActive.compareAndSet(false, true)) return
        cancelRequested.set(false)
        worker.execute {
            try {
                downloadAndInstallSync()
            } finally {
                downloadActive.set(false)
            }
        }
    }

    fun downloadAndInstallSync(
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000
    ): NnuePackState {
        cancelRequested.set(false)
        if (!isAllowedUrl(downloadUrl)) {
            val err = NnuePackState.Error("URL de descarga no permitida (se requiere HTTPS).")
            _state.value = err
            return err
        }

        return try {
            nnueDir.mkdirs()
            var existingBytes = if (partFile.exists()) partFile.length() else 0L
            if (existingBytes > expectedSizeBytes) {
                partFile.delete()
                existingBytes = 0L
            }

            if (existingBytes < expectedSizeBytes) {
                val conn = (URI(downloadUrl).toURL().openConnection() as HttpURLConnection).apply {
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    instanceFollowRedirects = true
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                try {
                    val code = conn.responseCode
                    val resuming = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                    if (code != HttpURLConnection.HTTP_OK && !resuming) {
                        val err = NnuePackState.Error("No se pudo descargar la red NNUE (HTTP $code).")
                        _state.value = err
                        return err
                    }
                    val total = if (resuming) {
                        expectedSizeBytes
                    } else {
                        conn.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes
                    }.coerceAtLeast(1L)

                    var downloaded = if (resuming) existingBytes else 0L
                    var lastPct = -1
                    _state.value = NnuePackState.Downloading(
                        progressPercent = ((downloaded * 100L) / total).toInt().coerceIn(0, 99),
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                    conn.inputStream.use { input ->
                        FileOutputStream(partFile, resuming).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (!cancelRequested.get()) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = NnuePackState.Downloading(pct, downloaded, total)
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }

            if (cancelRequested.get()) {
                _state.value = NnuePackState.NotDownloaded
                return _state.value
            }

            _state.value = NnuePackState.Verifying
            if (partFile.length() != expectedSizeBytes || !verifySha256(partFile, expectedSha256Hex)) {
                partFile.delete()
                val err = NnuePackState.Error("Falló la verificación SHA-256 de la red NNUE.")
                _state.value = err
                return err
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            verifiedMarkerFile.writeText(expectedSha256Hex.lowercase(Locale.ROOT), Charsets.UTF_8)
            val ready = NnuePackState.Ready(fileName, targetFile.length(), targetFile.absolutePath)
            _state.value = ready
            onPackChanged?.invoke()
            ready
        } catch (t: Throwable) {
            if (cancelRequested.get()) {
                _state.value = NnuePackState.NotDownloaded
            } else {
                _state.value = NnuePackState.Error("Descarga interrumpida: ${t.message ?: "sin conexión"}")
            }
            _state.value
        }
    }

    fun cancelDownload() {
        cancelRequested.set(true)
        if (!downloadActive.get()) {
            refreshState()
        }
    }

    fun deletePack(): Boolean {
        cancelRequested.set(true)
        val ok = runCatching {
            if (targetFile.exists()) targetFile.delete()
            if (partFile.exists()) partFile.delete()
            if (verifiedMarkerFile.exists()) verifiedMarkerFile.delete()
            true
        }.getOrDefault(false)
        _state.value = NnuePackState.NotDownloaded
        onPackChanged?.invoke()
        return ok
    }

    private fun isAllowedUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) return true
        return allowLoopbackHttpForTests &&
            (trimmed.startsWith("http://127.0.0.1:", ignoreCase = true) ||
                trimmed.startsWith("http://localhost:", ignoreCase = true))
    }

    companion object {
        const val DEFAULT_FILE_NAME = "nn-1a298aa575a0.nnue"
        const val DEFAULT_SIZE_BYTES = 98_511_183L
        const val DEFAULT_SHA256_HEX = "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2"
        const val DEFAULT_DOWNLOAD_URL =
            "https://github.com/GianCL/ChessVoice/releases/download/engine-nnue-v1/nn-1a298aa575a0.nnue"

        fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifySha256(file: File, expectedSha256: String): Boolean {
            if (!file.exists() || !file.isFile || expectedSha256.isBlank()) return false
            return sha256Hex(file).equals(expectedSha256.trim(), ignoreCase = true)
        }
    }
}
