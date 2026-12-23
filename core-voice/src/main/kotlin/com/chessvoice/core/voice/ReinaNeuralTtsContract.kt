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
 * Modos de motor TTS seleccionables para la asistente Reina (AUT-CHESSVOICE-13 / 13C).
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
 * Familia de modelo neuronal soportada por `sherpa-onnx v1.13.8`.
 */
enum class NeuralTtsArchitecture {
    PIPER_VITS,
    KOKORO,
    SUPERTONIC
}

/**
 * Recurso adicional verificado por SHA-256 para arquitecturas multiparte (p. ej. Supertonic 3 INT8).
 */
data class NeuralExtraAssetSpec(
    val fileName: String,
    val url: String,
    val expectedBytes: Long,
    val expectedSha256: String
)

/**
 * Interfaz limpia e intercambiable de síntesis de voz para Reina.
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
    val expectedEspeakDataZipSha256: String = "",
    val architecture: NeuralTtsArchitecture = NeuralTtsArchitecture.PIPER_VITS,
    val styleAccentLabel: String = "",
    val speakerId: Int = 0,
    val languageTagForBackend: String = "",
    val voicesUrl: String = "",
    val expectedVoicesBytes: Long = 0L,
    val expectedVoicesSha256: String = "",
    val extraFiles: List<NeuralExtraAssetSpec> = emptyList()
) {
    val approxSizeMb: Double get() = (expectedModelBytes + extraFiles.sumOf { it.expectedBytes }) / (1024.0 * 1024.0)
    val approxTotalDownloadMb: Double
        get() = (expectedModelBytes + expectedVoicesBytes + expectedEspeakDataZipBytes + expectedConfigBytes + expectedTokensBytes + extraFiles.sumOf { it.expectedBytes }) / (1024.0 * 1024.0)
}

/**
 * Catálogo oficial gratuito ($0) de voces neuronales en español compatibles con **sherpa-onnx v1.13.8**.
 * Verificadas contra Hugging Face API y GitHub Releases. NO se incrustan los pesos en el APK base.
 */
object NeuralVoiceCatalog {
    const val COMPARISON_TEST_PHRASE = "Caballo efe tres. Jaque al rey. Tu turno."

    const val OFFICIAL_ESPEAK_DATA_ZIP_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip"
    const val OFFICIAL_ESPEAK_DATA_ZIP_BYTES = 9_037_020L
    const val OFFICIAL_ESPEAK_DATA_ZIP_SHA256 =
        "bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39"

    val ES_MX_CLAUDE_HIGH = NeuralVoicePackSpec(
        id = "es_MX-claude-high",
        displayName = "Claude High (Piper)",
        localeTag = "es-MX",
        qualityLabel = "Alta (22.05 kHz)",
        styleAccentLabel = "Femenina · México · Alta",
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

    val ES_ES_SHARVARD_MEDIUM_F = NeuralVoicePackSpec(
        id = "es_ES-sharvard-medium-f",
        displayName = "Sharvard Femenina (Piper)",
        localeTag = "es-ES",
        qualityLabel = "Media (22.05 kHz)",
        styleAccentLabel = "Femenina · España · Media",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-sharvard-medium/resolve/main/es_ES-sharvard-medium.onnx",
        configUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-sharvard-medium/resolve/main/es_ES-sharvard-medium.onnx.json",
        expectedModelBytes = 76_733_743L,
        expectedModelSha256 = "f26006cd03e2d558966fa3c49cfa9361dfa22d72197d74b6b50437cb02b8faaf",
        expectedConfigBytes = 4_903L,
        licenseLabel = "MIT (rhasspy/piper-voices · sherpa-onnx)",
        datasetLicenseLabel = "CC BY 3.0 (Sharvard)",
        sampleRateHz = 22_050,
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-sharvard-medium/resolve/main/tokens.txt",
        expectedTokensBytes = 921L,
        espeakDataZipUrl = OFFICIAL_ESPEAK_DATA_ZIP_URL,
        expectedEspeakDataZipBytes = OFFICIAL_ESPEAK_DATA_ZIP_BYTES,
        expectedEspeakDataZipSha256 = OFFICIAL_ESPEAK_DATA_ZIP_SHA256,
        speakerId = 1 // speaker_id_map: {'M': 0, 'F': 1}
    )

    val ES_ES_CARLFM_XLOW = NeuralVoicePackSpec(
        id = "es_ES-carlfm-x_low",
        displayName = "Carlfm Ligera (Piper)",
        localeTag = "es-ES",
        qualityLabel = "Ultraligera (16 kHz)",
        styleAccentLabel = "Masculina · España · 27 MB (gama baja)",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-carlfm-x_low/resolve/main/es_ES-carlfm-x_low.onnx",
        configUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-carlfm-x_low/resolve/main/es_ES-carlfm-x_low.onnx.json",
        expectedModelBytes = 28_130_919L,
        expectedModelSha256 = "8a68b21d6133886129f057d0c568d342db4890113495f84d2e25bbcb7b1a37ce",
        expectedConfigBytes = 4_159L,
        licenseLabel = "MIT (rhasspy/piper-voices · sherpa-onnx)",
        datasetLicenseLabel = "Public Domain",
        sampleRateHz = 16_000,
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-es_ES-carlfm-x_low/resolve/main/tokens.txt",
        expectedTokensBytes = 763L,
        espeakDataZipUrl = OFFICIAL_ESPEAK_DATA_ZIP_URL,
        expectedEspeakDataZipBytes = OFFICIAL_ESPEAK_DATA_ZIP_BYTES,
        expectedEspeakDataZipSha256 = OFFICIAL_ESPEAK_DATA_ZIP_SHA256
    )

    val KOKORO_MULTI_LANG_V1_0_EM_ALEX = NeuralVoicePackSpec(
        id = "kokoro-int8-multi-lang-v1_0-em_alex",
        displayName = "Kokoro-82M Alex (INT8)",
        localeTag = "es-419",
        qualityLabel = "Neuronal 82M (24 kHz)",
        styleAccentLabel = "Masculina em_alex · Español · Kokoro-82M",
        modelUrl = "https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/model.int8.onnx",
        configUrl = "",
        expectedModelBytes = 114_202_993L,
        expectedModelSha256 = "75635ea3b85a32d00094dcdd61a258aba87c160f7c264c304a7b3ae9d734195e",
        expectedConfigBytes = 0L,
        licenseLabel = "Apache-2.0 (Kokoro-82M · sherpa-onnx)",
        datasetLicenseLabel = "Apache-2.0",
        sampleRateHz = 24_000,
        tokensUrl = "https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/tokens.txt",
        expectedTokensBytes = 687L,
        espeakDataZipUrl = OFFICIAL_ESPEAK_DATA_ZIP_URL,
        expectedEspeakDataZipBytes = OFFICIAL_ESPEAK_DATA_ZIP_BYTES,
        expectedEspeakDataZipSha256 = OFFICIAL_ESPEAK_DATA_ZIP_SHA256,
        architecture = NeuralTtsArchitecture.KOKORO,
        speakerId = 29, // em_alex (Spanish male)
        languageTagForBackend = "es",
        voicesUrl = "https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/voices.bin",
        expectedVoicesBytes = 28_200_960L,
        expectedVoicesSha256 = "1c5a5b983d3d50d8586d437a51f3faa2da7919ce76a013c081e65671a3447c29"
    )

    val SUPERTONIC_3_INT8_ES_F1 = NeuralVoicePackSpec(
        id = "supertonic-3-int8-es-f1",
        displayName = "Supertonic 3 Femenina F1 (INT8)",
        localeTag = "es",
        qualityLabel = "Flow Matching (44.1 kHz)",
        styleAccentLabel = "Femenina F1 · Español · Supertonic 3",
        modelUrl = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/vector_estimator.int8.onnx",
        configUrl = "",
        expectedModelBytes = 78_400_833L,
        expectedModelSha256 = "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd",
        expectedConfigBytes = 0L,
        licenseLabel = "MIT (Supertone Inc. · sherpa-onnx)",
        datasetLicenseLabel = "MIT",
        sampleRateHz = 44_100,
        architecture = NeuralTtsArchitecture.SUPERTONIC,
        speakerId = 0, // F1 en orden alfabético (F1..F5, M1..M5)
        languageTagForBackend = "es",
        extraFiles = listOf(
            NeuralExtraAssetSpec(
                fileName = "duration_predictor.int8.onnx",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/duration_predictor.int8.onnx",
                expectedBytes = 3_700_147L,
                expectedSha256 = "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"
            ),
            NeuralExtraAssetSpec(
                fileName = "text_encoder.int8.onnx",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/text_encoder.int8.onnx",
                expectedBytes = 36_416_150L,
                expectedSha256 = "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"
            ),
            NeuralExtraAssetSpec(
                fileName = "vocoder.int8.onnx",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/vocoder.int8.onnx",
                expectedBytes = 25_991_073L,
                expectedSha256 = "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"
            ),
            NeuralExtraAssetSpec(
                fileName = "tts.json",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/tts.json",
                expectedBytes = 8_253L,
                expectedSha256 = "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"
            ),
            NeuralExtraAssetSpec(
                fileName = "unicode_indexer.bin",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/unicode_indexer.bin",
                expectedBytes = 262_144L,
                expectedSha256 = "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"
            ),
            NeuralExtraAssetSpec(
                fileName = "voice.bin",
                url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/voice.bin",
                expectedBytes = 517_168L,
                expectedSha256 = "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"
            )
        )
    )

    val defaultPack: NeuralVoicePackSpec = ES_MX_CLAUDE_HIGH
    val availablePacks: List<NeuralVoicePackSpec> = listOf(
        ES_MX_CLAUDE_HIGH,
        ES_ES_SHARVARD_MEDIUM_F,
        ES_ES_CARLFM_XLOW,
        KOKORO_MULTI_LANG_V1_0_EM_ALEX,
        SUPERTONIC_3_INT8_ES_F1
    )

    fun sanitizeVoiceId(id: String?): String =
        if (id != null && availablePacks.any { it.id == id }) id else defaultPack.id

    fun findById(id: String?): NeuralVoicePackSpec =
        availablePacks.firstOrNull { it.id == id } ?: defaultPack
}

/**
 * Estados explícitos del paquete neuronal descargable bajo demanda en `filesDir/neural_tts/<voiceId>/`.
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
 * Adapter desacoplado para conectar el runtime nativo 16 KiB-compatible (`sherpa-onnx v1.13.8`).
 * Soporta tanto Piper VITS como Kokoro-82M INT8 con aislamiento por `voiceId`.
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
        dataDirPath: String = "",
        voiceId: String = "",
        architecture: NeuralTtsArchitecture = NeuralTtsArchitecture.PIPER_VITS,
        speakerId: Int = 0,
        voicesPath: String = "",
        lang: String = ""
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
 * Caché local ligera para frases cortas frecuentes de ajedrez aislada por `voiceId` (máx. 8 MB).
 * Evita que al cambiar de voz suene un audio cacheado de la voz anterior.
 */
class ShortChessPhraseCache(
    private val cacheDir: File,
    private val maxBytes: Long = 8_000_000L
) {
    fun cacheFileFor(phrase: String, voiceId: String = "default"): File {
        val safeVoice = voiceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        val normalized = SpanishChessVoiceParser.normalizeText(phrase)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$safeVoice::$normalized".toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return File(cacheDir, "phrase_${safeVoice}_$digest.wav")
    }

    fun getIfPresent(phrase: String, voiceId: String = "default"): File? {
        val f = cacheFileFor(phrase, voiceId)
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

    fun clearForVoice(voiceId: String) {
        val safeVoice = voiceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        runCatching {
            cacheDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("phrase_${safeVoice}_") }
                ?.forEach { it.delete() }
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
 * Gestor aislado por voz (`filesDir/neural_tts/<voiceId>/`) con descarga `Range`,
 * verificación SHA-256 en streaming, cancelación y borrado independiente.
 */
class NeuralVoicePackManager(
    val baseDir: File,
    val spec: NeuralVoicePackSpec = NeuralVoiceCatalog.defaultPack
) {
    private val _state = MutableStateFlow<NeuralVoicePackState>(NeuralVoicePackState.NotDownloaded)
    val state: StateFlow<NeuralVoicePackState> = _state.asStateFlow()

    private val cancelRequested = AtomicBoolean(false)
    private val downloadActive = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "reina-pack-${spec.id}").apply { isDaemon = true }
    }

    val modelFile: File get() = File(baseDir, "${spec.id}.onnx")
    val configFile: File get() = File(baseDir, "${spec.id}.onnx.json")
    val tokensFile: File get() = File(baseDir, "${spec.id}.tokens.txt")
    val voicesFile: File get() = File(baseDir, "${spec.id}.voices.bin")
    val espeakDataZipFile: File get() = File(baseDir, "espeak-ng-data.zip")
    val espeakDataDir: File get() = File(baseDir, "espeak-ng-data")
    val partFile: File get() = File(baseDir, "${spec.id}.onnx.part")
    val verifiedMarkerFile: File get() = File(baseDir, "${spec.id}.sha256.ok")
    val cacheDir: File get() = File(baseDir, "cache")

    init {
        refreshState()
    }

    private fun hasRequiredAssets(): Boolean {
        val configOk = spec.configUrl.isBlank() || (configFile.exists() && configFile.length() > 0L)
        val tokensOk = spec.tokensUrl.isBlank() || (tokensFile.exists() && tokensFile.length() > 0L)
        val voicesOk = spec.voicesUrl.isBlank() || (voicesFile.exists() && voicesFile.length() > 0L)
        val espeakOk = spec.espeakDataZipUrl.isBlank() || File(espeakDataDir, "phondata").exists()
        val extrasOk = spec.extraFiles.all { asset ->
            val f = File(baseDir, asset.fileName)
            f.exists() && f.length() == asset.expectedBytes
        }
        return configOk && tokensOk && voicesOk && espeakOk && extrasOk
    }

    private fun currentPackSizeBytes(): Long =
        modelFile.length() +
            (if (voicesFile.exists()) voicesFile.length() else 0L) +
            spec.extraFiles.sumOf { asset ->
                val f = File(baseDir, asset.fileName)
                if (f.exists()) f.length() else 0L
            }

    fun refreshState(): NeuralVoicePackState {
        if (downloadActive.get()) return _state.value
        val model = modelFile
        val marker = verifiedMarkerFile
        val next = if (model.exists() &&
            model.length() > 0L &&
            hasRequiredAssets() &&
            marker.exists() &&
            runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull()
                ?.equals(spec.expectedModelSha256, ignoreCase = true) == true
        ) {
            NeuralVoicePackState.Ready(spec.id, currentPackSizeBytes(), modelFile.absolutePath)
        } else {
            NeuralVoicePackState.NotDownloaded
        }
        _state.value = next
        return next
    }

    fun verifyAndCommitLocalFiles(): Boolean {
        _state.value = NeuralVoicePackState.Verifying
        if (!modelFile.exists() || !hasRequiredAssets()) {
            _state.value = NeuralVoicePackState.Error("Archivos del paquete incompletos.")
            return false
        }
        val ok = verifySha256(modelFile, spec.expectedModelSha256) &&
            spec.extraFiles.all { asset ->
                val f = File(baseDir, asset.fileName)
                asset.expectedSha256.isBlank() || verifySha256(f, asset.expectedSha256)
            }
        if (ok) {
            runCatching {
                baseDir.mkdirs()
                verifiedMarkerFile.writeText(spec.expectedModelSha256.lowercase(Locale.ROOT), Charsets.UTF_8)
            }
            _state.value = NeuralVoicePackState.Ready(spec.id, currentPackSizeBytes(), modelFile.absolutePath)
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
                val totalExpectedAll = spec.expectedModelBytes +
                    spec.expectedVoicesBytes +
                    spec.expectedEspeakDataZipBytes +
                    spec.extraFiles.sumOf { it.expectedBytes }

                // 1) Config JSON (opcional, solo Piper) y tokens.txt
                if (spec.configUrl.isNotBlank() && (!configFile.exists() || configFile.length() == 0L)) {
                    downloadSmallFile(spec.configUrl, configFile)
                }
                if (spec.tokensUrl.isNotBlank() && (!tokensFile.exists() || tokensFile.length() == 0L)) {
                    downloadSmallFile(spec.tokensUrl, tokensFile)
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }

                // 1b) espeak-ng-data.zip (9 MB)
                if (spec.espeakDataZipUrl.isNotBlank() && !File(espeakDataDir, "phondata").exists()) {
                    _state.value = NeuralVoicePackState.Downloading(2, 0L, totalExpectedAll)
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

                // 1c) voices.bin (solo Kokoro)
                if (spec.voicesUrl.isNotBlank() && (!voicesFile.exists() || voicesFile.length() != spec.expectedVoicesBytes)) {
                    _state.value = NeuralVoicePackState.Downloading(10, spec.expectedEspeakDataZipBytes, totalExpectedAll)
                    downloadSmallFile(spec.voicesUrl, voicesFile)
                    if (cancelRequested.get()) {
                        voicesFile.delete()
                        _state.value = NeuralVoicePackState.NotDownloaded
                        return@execute
                    }
                    if (spec.expectedVoicesSha256.isNotBlank() &&
                        !verifySha256(voicesFile, spec.expectedVoicesSha256)
                    ) {
                        voicesFile.delete()
                        _state.value = NeuralVoicePackState.Error("Falló la integridad SHA-256 de voices.bin.")
                        return@execute
                    }
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }

                // 1d) Archivos adicionales multiparte (ej. Supertonic 3 INT8)
                var extrasDoneBytes = 0L
                val extraTotalBeforeModel = spec.expectedEspeakDataZipBytes + spec.expectedVoicesBytes
                for (asset in spec.extraFiles) {
                    val dest = File(baseDir, asset.fileName)
                    if (!dest.exists() || dest.length() != asset.expectedBytes) {
                        val pctStart = (((extraTotalBeforeModel + extrasDoneBytes) * 100L) / totalExpectedAll.coerceAtLeast(1L)).toInt().coerceIn(0, 98)
                        _state.value = NeuralVoicePackState.Downloading(pctStart, extraTotalBeforeModel + extrasDoneBytes, totalExpectedAll)
                        downloadSmallFile(asset.url, dest)
                        if (cancelRequested.get()) {
                            dest.delete()
                            _state.value = NeuralVoicePackState.NotDownloaded
                            return@execute
                        }
                        if (asset.expectedSha256.isNotBlank() && !verifySha256(dest, asset.expectedSha256)) {
                            dest.delete()
                            _state.value = NeuralVoicePackState.Error("Falló la integridad SHA-256 de ${asset.fileName}.")
                            return@execute
                        }
                    }
                    extrasDoneBytes += asset.expectedBytes
                }
                if (cancelRequested.get()) {
                    _state.value = NeuralVoicePackState.NotDownloaded
                    return@execute
                }

                // 2) Modelo ONNX principal con reanudación Range y progreso %
                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                val totalExpected = spec.expectedModelBytes
                if (existingBytes > totalExpected) {
                    partFile.delete()
                    existingBytes = 0L
                }
                val baseDone = spec.expectedEspeakDataZipBytes + spec.expectedVoicesBytes + extrasDoneBytes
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
                    val modelTotal = if (resuming) totalExpected else conn.contentLengthLong.takeIf { it > 0L } ?: totalExpected
                    val grandTotal = (baseDone + modelTotal).coerceAtLeast(1L)
                    var downloaded = if (resuming) existingBytes else 0L
                    _state.value = NeuralVoicePackState.Downloading(
                        progressPercent = (((baseDone + downloaded) * 100L) / grandTotal).toInt().coerceIn(0, 99),
                        downloadedBytes = baseDone + downloaded,
                        totalBytes = grandTotal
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
                                val pct = (((baseDone + downloaded) * 100L) / grandTotal).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = NeuralVoicePackState.Downloading(pct, baseDone + downloaded, grandTotal)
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
                _state.value = NeuralVoicePackState.Ready(spec.id, currentPackSizeBytes(), modelFile.absolutePath)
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

    /** Elimina únicamente los archivos de ESTA voz (no afecta a las demás voces descargadas). */
    fun deletePack() {
        cancelRequested.set(true)
        runCatching {
            if (baseDir.exists()) baseDir.deleteRecursively()
        }
        _state.value = NeuralVoicePackState.NotDownloaded
    }

    fun shutdown() {
        cancelRequested.set(true)
        runCatching { worker.shutdownNow() }
    }

    private fun downloadSmallFile(url: String, dest: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode} al descargar archivo.")
            }
            conn.inputStream.use { input ->
                FileOutputStream(dest, false).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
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
 * Motor TTS neuronal offline intercambiable con caché aislada por `voiceId` y respaldo automático
 * e inmediato a `fallbackEngine` (Android TTS).
 */
class NeuralOfflineTtsEngine(
    @Volatile private var packManager: NeuralVoicePackManager,
    private val fallbackEngine: ChessVoiceSynthesizer,
    @Volatile private var phraseCache: ShortChessPhraseCache = ShortChessPhraseCache(packManager.cacheDir),
    @Volatile private var backend: NeuralAudioSynthesizerBackend? = null
) : ReinaSpeechEngine {

    override val engineMode: ReinaSpeechEngineMode = ReinaSpeechEngineMode.REINA_NEURAL_OFFLINE

    val activePackId: String get() = packManager.spec.id

    val isNeuralRuntimeActive: Boolean
        get() = packManager.state.value is NeuralVoicePackState.Ready && backend?.isReady == true

    override val backendId: String
        get() = if (isNeuralRuntimeActive) "reina-neural-${packManager.spec.id}" else fallbackEngine.backendId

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

    fun switchPackManager(manager: NeuralVoicePackManager) {
        packManager = manager
        phraseCache = ShortChessPhraseCache(manager.cacheDir)
    }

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
    ): Boolean = speakWithPack(packManager, text, flushQueue, onUtteranceStarted, onUtteranceFinished)

    fun speakWithPack(
        targetManager: NeuralVoicePackManager,
        text: String,
        flushQueue: Boolean,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean {
        val packState = targetManager.state.value
        val activeBackend = backend
        val targetCache = ShortChessPhraseCache(targetManager.cacheDir)
        val vid = targetManager.spec.id
        if (packState is NeuralVoicePackState.Ready && activeBackend?.isReady == true) {
            // 1) Caché instantánea estrictamente aislada por `voiceId`
            val cached = targetCache.getIfPresent(text, voiceId = vid)
            if (cached != null) {
                val ok = runCatching {
                    activeBackend.playCachedWav(cached, onUtteranceStarted, onUtteranceFinished)
                }.getOrDefault(false)
                if (ok) return true
            }
            // 2) Sintetizar con el modelo local verificado (Piper VITS o Kokoro-82M INT8)
            val cacheTarget = if (targetCache.isFrequentChessPhrase(text)) {
                targetCache.cacheFileFor(text, voiceId = vid)
            } else null
            val ok = runCatching {
                activeBackend.synthesizeAndPlay(
                    text = text,
                    modelPath = packState.modelPath,
                    configPath = targetManager.configFile.absolutePath,
                    speechRate = speechRate,
                    cachedWavTarget = cacheTarget,
                    onUtteranceStarted = onUtteranceStarted,
                    onUtteranceFinished = onUtteranceFinished,
                    tokensPath = targetManager.tokensFile.absolutePath,
                    dataDirPath = targetManager.espeakDataDir.absolutePath,
                    voiceId = vid,
                    architecture = targetManager.spec.architecture,
                    speakerId = targetManager.spec.speakerId,
                    voicesPath = targetManager.voicesFile.absolutePath,
                    lang = targetManager.spec.languageTagForBackend
                )
            }.getOrDefault(false)
            if (ok) {
                if (cacheTarget != null) targetCache.enforceSizeLimit()
                return true
            }
        }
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
