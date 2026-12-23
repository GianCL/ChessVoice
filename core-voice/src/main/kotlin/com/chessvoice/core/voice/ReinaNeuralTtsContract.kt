package com.chessvoice.core.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

/**
 * Modos de motor TTS seleccionables para la asistente Reina (AUT-CHESSVOICE-13).
 */
enum class ReinaSpeechEngineMode(val key: String, val displayName: String) {
    ANDROID_SYSTEM_TTS("android_tts", "Voz del sistema (Android TTS)"),
    REINA_NEURAL_OFFLINE("reina_neural", "Reina neuronal (Offline, descargable)");

    companion object {
        fun fromKey(key: String?): ReinaSpeechEngineMode =
            entries.firstOrNull { it.key == key } ?: ANDROID_SYSTEM_TTS
    }
}

/**
 * Interfaz limpia e intercambiable de síntesis de voz para Reina (AUT-CHESSVOICE-13).
 */
interface ReinaSpeechEngine : ChessVoiceSynthesizer {
    val engineMode: ReinaSpeechEngineMode
}

/**
 * Especificación verificada de un paquete de voz neuronal en español de coste $0 y licencia abierta.
 */
data class NeuralVoicePackSpec(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val qualityLabel: String,
    val modelUrl: String,
    val configUrl: String,
    val expectedModelBytes: Long,
    val expectedModelSha256: String,
    val expectedConfigBytes: Long,
    val licenseLabel: String,
    val datasetLicenseLabel: String,
    val sampleRateHz: Int,
    val tokensUrl: String = "",
    val expectedTokensBytes: Long = 0L,
    val espeakDataZipUrl: String = "",
    val expectedEspeakDataZipBytes: Long = 0L,
    val expectedEspeakDataZipSha256: String = ""
) {
    val approxSizeMb: Double get() = expectedModelBytes / (1024.0 * 1024.0)
    val approxTotalDownloadMb: Double
        get() = (expectedModelBytes + expectedEspeakDataZipBytes + expectedConfigBytes + expectedTokensBytes) / (1024.0 * 1024.0)
}

/**
 * Catálogo oficial gratuito ($0) de voces Piper en español compatibles con **sherpa-onnx**
 * verificadas contra Hugging Face API (`csukuangfj/vits-piper-*` con metadata ONNX embebida y `tokens.txt`)
 * y GitHub Releases (`espeak-ng-data.zip`). NO se incrustan los pesos dentro del APK base.
 */
object NeuralVoiceCatalog {
    const val OFFICIAL_ESPEAK_DATA_ZIP_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip"
    const val OFFICIAL_ESPEAK_DATA_ZIP_BYTES = 9_037_020L
    const val OFFICIAL_ESPEAK_DATA_ZIP_SHA256 =
        "bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39"

    val ES_MX_CLAUDE_HIGH = NeuralVoicePackSpec(
        id = "es_MX-claude-high",
        displayName = "Reina ES-MX (Claude High · Piper)",
        localeTag = "es-MX",
        qualityLabel = "Alta (22.05 kHz)",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-claude-high/resolve/main/es_MX-claude-high.onnx",
        configUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-claude-high/resolve/main/es_MX-claude-high.onnx.json",
        expectedModelBytes = 63_122_441L,
        expectedModelSha256 = "f5eceb904655a60141037d957f21e6257efa93b8c8b7b818c0c57396217bcb1c",
        expectedConfigBytes = 4_963L,
        licenseLabel = "MIT (rhasspy/piper-voices · sherpa-onnx)",
        datasetLicenseLabel = "Apache-2.0",
        sampleRateHz = 22_050,
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-claude-high/resolve/main/tokens.txt",
        expectedTokensBytes = 940L,
        espeakDataZipUrl = OFFICIAL_ESPEAK_DATA_ZIP_URL,
        expectedEspeakDataZipBytes = OFFICIAL_ESPEAK_DATA_ZIP_BYTES,
        expectedEspeakDataZipSha256 = OFFICIAL_ESPEAK_DATA_ZIP_SHA256
    )

    val ES_MX_ALD_MEDIUM = NeuralVoicePackSpec(
        id = "es_MX-ald-medium",
        displayName = "Voz alternativa ES-MX (Ald Medium · Piper)",
        localeTag = "es-MX",
        qualityLabel = "Media (22.05 kHz)",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-ald-medium/resolve/main/es_MX-ald-medium.onnx",
        configUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-ald-medium/resolve/main/es_MX-ald-medium.onnx.json",
        expectedModelBytes = 63_201_426L,
        expectedModelSha256 = "b5e77074846d97651421244167a11d53c762fa41f953de98ab21957a6036eab4",
        expectedConfigBytes = 4_889L,
        licenseLabel = "MIT (rhasspy/piper-voices · sherpa-onnx)",
        datasetLicenseLabel = "Unlicense / CC0 base",
        sampleRateHz = 22_050,
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-es_MX-ald-medium/resolve/main/tokens.txt",
        expectedTokensBytes = 921L,
        espeakDataZipUrl = OFFICIAL_ESPEAK_DATA_ZIP_URL,
        expectedEspeakDataZipBytes = OFFICIAL_ESPEAK_DATA_ZIP_BYTES,
        expectedEspeakDataZipSha256 = OFFICIAL_ESPEAK_DATA_ZIP_SHA256
    )

    val defaultPack: NeuralVoicePackSpec = ES_MX_CLAUDE_HIGH
    val availablePacks: List<NeuralVoicePackSpec> = listOf(ES_MX_CLAUDE_HIGH, ES_MX_ALD_MEDIUM)
}

/**
 * Estados explícitos del paquete neuronal descargable bajo demanda en `filesDir/neural_tts/`.
 */
sealed interface NeuralVoicePackState {
    data object NotDownloaded : NeuralVoicePackState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : NeuralVoicePackState
    data object Verifying : NeuralVoicePackState
    data class Ready(
        val packId: String,
        val sizeBytes: Long,
        val modelPath: String
    ) : NeuralVoicePackState
    data class Error(val message: String) : NeuralVoicePackState
}

/**
 * Adapter desacoplado para conectar un runtime nativo 16 KiB-compatible (p. ej. Sherpa-ONNX >= v1.12.10)
 * sin inflar el APK base ni forzar librerías nativas incompatibles.
 */
interface NeuralAudioSynthesizerBackend {
    val backendId: String
    val isReady: Boolean
    fun synthesizeAndPlay(
        text: String,
        modelPath: String,
        configPath: String,
        speechRate: Float,
        cachedWavTarget: File?,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit,
        tokensPath: String = "",
        dataDirPath: String = ""
    ): Boolean
    fun playCachedWav(
        wavFile: File,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean
    fun stop()
    fun shutdown()
}

/**
 * Caché local ligera para frases cortas frecuentes de ajedrez («e cuatro», «jaque», «enroque corto», «tu turno»).
 * Mantiene un tope de disco acotado (`maxBytes = 8 MB`) para proteger dispositivos de gama baja.
 */
class ShortChessPhraseCache(
    private val cacheDir: File,
    private val maxBytes: Long = 8_000_000L
) {
    fun cacheFileFor(phrase: String): File {
        val normalized = SpanishChessVoiceParser.normalizeText(phrase)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return File(cacheDir, "phrase_$digest.wav")
    }

    fun getIfPresent(phrase: String): File? {
        val f = cacheFileFor(phrase)
        return if (f.exists() && f.length() > 44L) f else null
    }

    fun isFrequentChessPhrase(phrase: String): Boolean {
        val norm = SpanishChessVoiceParser.normalizeText(phrase)
        return norm in FREQUENT_PHRASES || norm.length <= 24
    }

    fun enforceSizeLimit() {
        if (!cacheDir.exists()) return
        val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".wav") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= maxBytes) return
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    fun clear() {
        runCatching {
            if (cacheDir.exists()) cacheDir.deleteRecursively()
        }
    }

    companion object {
        private val FREQUENT_PHRASES = setOf(
            "e cuatro", "de cuatro", "ce cuatro", "e tres", "ge tres", "hache cuatro",
            "enroque corto", "enroque largo", "jaque", "jaque mate", "tablas",
            "tu turno", "repite", "listo", "pausa", "jugada ilegal"
        )
    }
}

/**
 * Gestor de descarga, verificación SHA-256, cancelación, reanudación básica (`Range`) y borrado
 * limpio del paquete neuronal en `filesDir/neural_tts/`.
 */
class NeuralVoicePackManager(
    private val baseDir: File,
    val spec: NeuralVoicePackSpec = NeuralVoiceCatalog.defaultPack
) {
    private val _state = MutableStateFlow<NeuralVoicePackState>(NeuralVoicePackState.NotDownloaded)
    val state: StateFlow<NeuralVoicePackState> = _state.asStateFlow()

    private val cancelRequested = AtomicBoolean(false)
    private val downloadActive = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "reina-pack-manager").apply { isDaemon = true }
    }

    val modelFile: File get() = File(baseDir, "${spec.id}.onnx")
    val configFile: File get() = File(baseDir, "${spec.id}.onnx.json")
    val tokensFile: File get() = File(baseDir, "${spec.id}.tokens.txt")
    val espeakDataZipFile: File get() = File(baseDir, "espeak-ng-data.zip")
    val espeakDataDir: File get() = File(baseDir, "espeak-ng-data")
    val partFile: File get() = File(baseDir, "${spec.id}.onnx.part")
    val verifiedMarkerFile: File get() = File(baseDir, "${spec.id}.sha256.ok")
    val cacheDir: File get() = File(baseDir, "cache")

    init {
        refreshState()
    }

    private fun hasRequiredSherpaAssets(): Boolean {
        val tokensOk = spec.tokensUrl.isBlank() || (tokensFile.exists() && tokensFile.length() > 0L)
        val espeakOk = spec.espeakDataZipUrl.isBlank() || File(espeakDataDir, "phondata").exists()
        return tokensOk && espeakOk
    }

    fun refreshState(): NeuralVoicePackState {
        if (downloadActive.get()) return _state.value
        val model = modelFile
        val marker = verifiedMarkerFile
        val next = if (model.exists() &&
            model.length() > 0L &&
            configFile.exists() &&
            hasRequiredSherpaAssets() &&
            marker.exists() &&
            runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull()
                ?.equals(spec.expectedModelSha256, ignoreCase = true) == true
        ) {
            NeuralVoicePackState.Ready(spec.id, model.length(), model.absolutePath)
        } else {
            NeuralVoicePackState.NotDownloaded
        }
        _state.value = next
        return next
    }

    fun verifyAndCommitLocalFiles(): Boolean {
        _state.value = NeuralVoicePackState.Verifying
        if (!modelFile.exists() || !configFile.exists()) {
            _state.value = NeuralVoicePackState.Error("Archivos del paquete incompletos.")
            return false
        }
        val ok = verifySha256(modelFile, spec.expectedModelSha256)
        if (ok) {
            runCatching {
                baseDir.mkdirs()
                verifiedMarkerFile.writeText(spec.expectedModelSha256.lowercase(Locale.ROOT), Charsets.UTF_8)
            }
            _state.value = NeuralVoicePackState.Ready(spec.id, modelFile.length(), modelFile.absolutePath)
            return true
        }
        deletePack()
        _state.value = NeuralVoicePackState.Error("Falló la verificación de integridad SHA-256. Se eliminó el archivo dañado.")
        return false
    }

    fun startDownloadAsync() {
        if (!downloadActive.compareAndSet(false, true)) return
        cancelRequested.set(false)
        worker.execute {
            try {
                baseDir.mkdirs()
                // 1) Descargar config JSON y tokens.txt pequeños
                if (!configFile.exists() || configFile.length() == 0L) {
                    downloadSmallFile(spec.configUrl, configFile)
                }
                if (spec.tokensUrl.isNotBlank() && (!tokensFile.exists() || tokensFile.length() == 0L)) {
                    downloadSmallFile(spec.tokensUrl, tokensFile)
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }
                // 1b) Descargar y extraer espeak-ng-data.zip (9 MB) si aún no existe `phondata`
                if (spec.espeakDataZipUrl.isNotBlank() && !File(espeakDataDir, "phondata").exists()) {
                    _state.value = NeuralVoicePackState.Downloading(
                        progressPercent = 2,
                        downloadedBytes = 0L,
                        totalBytes = spec.expectedModelBytes + spec.expectedEspeakDataZipBytes
                    )
                    downloadSmallFile(spec.espeakDataZipUrl, espeakDataZipFile)
                    if (cancelRequested.get()) {
                        espeakDataZipFile.delete()
                        _state.value = NeuralVoicePackState.NotDownloaded
                        return@execute
                    }
                    if (spec.expectedEspeakDataZipSha256.isNotBlank() &&
                        !verifySha256(espeakDataZipFile, spec.expectedEspeakDataZipSha256)
                    ) {
                        espeakDataZipFile.delete()
                        _state.value = NeuralVoicePackState.Error("Falló la integridad SHA-256 de espeak-ng-data.zip.")
                        return@execute
                    }
                    extractZipSafely(espeakDataZipFile, baseDir)
                    espeakDataZipFile.delete()
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }
                // 2) Descargar modelo ONNX con soporte de reanudación Range y progreso %
                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                val totalExpected = spec.expectedModelBytes
                if (existingBytes > totalExpected) {
                    partFile.delete()
                    existingBytes = 0L
                }
                val conn = (URL(spec.modelUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                try {
                    val code = conn.responseCode
                    val resuming = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                    if (code != HttpURLConnection.HTTP_OK && !resuming) {
                        throw IllegalStateException("HTTP $code al descargar voz neuronal.")
                    }
                    val totalBytes = if (resuming) totalExpected else conn.contentLengthLong.takeIf { it > 0L } ?: totalExpected
                    var downloaded = if (resuming) existingBytes else 0L
                    _state.value = NeuralVoicePackState.Downloading(
                        progressPercent = ((downloaded * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 99),
                        downloadedBytes = downloaded,
                        totalBytes = totalBytes
                    )
                    conn.inputStream.use { input ->
                        FileOutputStream(partFile, resuming).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var lastPct = -1
                            while (!cancelRequested.get()) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = ((downloaded * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = NeuralVoicePackState.Downloading(pct, downloaded, totalBytes)
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }
                // 3) Verificar SHA-256 estricto antes de promover `.part` -> `.onnx`
                _state.value = NeuralVoicePackState.Verifying
                if (!verifySha256(partFile, spec.expectedModelSha256)) {
                    partFile.delete()
                    _state.value = NeuralVoicePackState.Error("Integridad SHA-256 inválida. Vuelve a intentar la descarga.")
                    return@execute
                }
                if (modelFile.exists()) modelFile.delete()
                if (!partFile.renameTo(modelFile)) {
                    throw IllegalStateException("No se pudo mover el modelo verificado.")
                }
                verifiedMarkerFile.writeText(spec.expectedModelSha256.lowercase(Locale.ROOT), Charsets.UTF_8)
                _state.value = NeuralVoicePackState.Ready(spec.id, modelFile.length(), modelFile.absolutePath)
            } catch (t: Throwable) {
                if (!cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.Error("Descarga interrumpida: ${t.message ?: "sin conexión"}")
                } else {
                    _state.value = NeuralVoicePackState.NotDownloaded
                }
            } finally {
                downloadActive.set(false)
            }
        }
    }

    fun cancelDownload() {
        cancelRequested.set(true)
        if (!downloadActive.get()) {
            refreshState()
        }
    }

    /**
     * Elimina limpiamente todos los archivos del paquete neuronal y su caché de frases cortas.
     */
    fun deletePack() {
        cancelRequested.set(true)
        runCatching { modelFile.delete() }
        runCatching { configFile.delete() }
        runCatching { tokensFile.delete() }
        runCatching { espeakDataZipFile.delete() }
        runCatching { if (espeakDataDir.exists()) espeakDataDir.deleteRecursively() }
        runCatching { partFile.delete() }
        runCatching { verifiedMarkerFile.delete() }
        ShortChessPhraseCache(cacheDir).clear()
        _state.value = NeuralVoicePackState.NotDownloaded
    }

    fun shutdown() {
        cancelRequested.set(true)
        runCatching { worker.shutdownNow() }
    }

    private fun downloadSmallFile(url: String, dest: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode} al descargar configuración.")
            }
            conn.inputStream.use { input ->
                FileOutputStream(dest, false).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun extractZipSafely(zipFile: File, targetDir: File) {
            val canonicalRoot = targetDir.canonicalPath + File.separator
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    val canonicalOut = outFile.canonicalPath
                    if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != targetDir.canonicalPath) {
                        throw SecurityException("Ruta inválida en archivo zip: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile, false).use { out ->
                            zis.copyTo(out, bufferSize = 16 * 1024)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        fun verifySha256(file: File, expectedHex: String): Boolean {
            if (!file.exists() || !file.isFile) return false
            val expected = expectedHex.trim().lowercase(Locale.ROOT)
            if (expected.length != 64) return false
            val actual = runCatching {
                val md = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(64 * 1024)
                file.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        md.update(buf, 0, read)
                    }
                }
                md.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull() ?: return false
            return actual == expected
        }
    }
}

/**
 * Motor TTS neuronal offline intercambiable con caché de frases cortas y respaldo automático
 * e inmediato a `fallbackEngine` (Android TTS) cuando el paquete no está descargado, falla el hash
 * o el runtime nativo 16 KiB todavía no está acoplado (AUT-CHESSVOICE-13).
 */
class NeuralOfflineTtsEngine(
    private val packManager: NeuralVoicePackManager,
    private val fallbackEngine: ChessVoiceSynthesizer,
    private val phraseCache: ShortChessPhraseCache = ShortChessPhraseCache(packManager.cacheDir),
    @Volatile private var backend: NeuralAudioSynthesizerBackend? = null
) : ReinaSpeechEngine {

    override val engineMode: ReinaSpeechEngineMode = ReinaSpeechEngineMode.REINA_NEURAL_OFFLINE

    val isNeuralRuntimeActive: Boolean
        get() = packManager.state.value is NeuralVoicePackState.Ready && backend?.isReady == true

    override val backendId: String
        get() = if (isNeuralRuntimeActive) "reina-neural-piper" else fallbackEngine.backendId

    override val displayName: String
        get() = if (isNeuralRuntimeActive) {
            packManager.spec.displayName
        } else {
            "${fallbackEngine.displayName} (respaldo automático)"
        }

    override val isReady: Boolean
        get() = isNeuralRuntimeActive || fallbackEngine.isReady

    override val isOfflineAvailable: Boolean
        get() = isNeuralRuntimeActive || fallbackEngine.isOfflineAvailable

    override val supportsNeuralVoice: Boolean
        get() = isNeuralRuntimeActive

    override val availableSpanishVoices: List<String>
        get() = fallbackEngine.availableSpanishVoices

    @Volatile private var speechRate: Float = 1.0f

    fun attachBackend(nativeBackend: NeuralAudioSynthesizerBackend?) {
        backend = nativeBackend
    }

    override fun configure(
        speechRate: Float,
        pitch: Float,
        preferredVoiceName: String?,
        preferredLocaleTag: String
    ) {
        this.speechRate = speechRate.coerceIn(0.6f, 1.6f)
        fallbackEngine.configure(speechRate, pitch, preferredVoiceName, preferredLocaleTag)
    }

    override fun speak(
        text: String,
        flushQueue: Boolean,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean {
        val packState = packManager.state.value
        val activeBackend = backend
        if (packState is NeuralVoicePackState.Ready && activeBackend?.isReady == true) {
            // 1) Intentar caché de frases cortas instantánea
            val cached = phraseCache.getIfPresent(text)
            if (cached != null) {
                val ok = runCatching {
                    activeBackend.playCachedWav(cached, onUtteranceStarted, onUtteranceFinished)
                }.getOrDefault(false)
                if (ok) return true
            }
            // 2) Sintetizar con el modelo local verificado (y guardar si es frase corta)
            val cacheTarget = if (phraseCache.isFrequentChessPhrase(text)) {
                phraseCache.cacheFileFor(text)
            } else null
            val ok = runCatching {
                activeBackend.synthesizeAndPlay(
                    text = text,
                    modelPath = packState.modelPath,
                    configPath = packManager.configFile.absolutePath,
                    speechRate = speechRate,
                    cachedWavTarget = cacheTarget,
                    onUtteranceStarted = onUtteranceStarted,
                    onUtteranceFinished = onUtteranceFinished,
                    tokensPath = packManager.tokensFile.absolutePath,
                    dataDirPath = packManager.espeakDataDir.absolutePath
                )
            }.getOrDefault(false)
            if (ok) {
                if (cacheTarget != null) phraseCache.enforceSizeLimit()
                return true
            }
        }
        // Fallback seguro y silencioso a Android TTS
        return fallbackEngine.speak(text, flushQueue, onUtteranceStarted, onUtteranceFinished)
    }

    override fun stop() {
        backend?.stop()
        fallbackEngine.stop()
    }

    override fun shutdown() {
        backend?.shutdown()
        fallbackEngine.shutdown()
    }
}
