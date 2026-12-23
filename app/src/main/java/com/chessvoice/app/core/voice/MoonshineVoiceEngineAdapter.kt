package com.chessvoice.app.core.voice

import ai.moonshine.voice.AssetDownloader
import ai.moonshine.voice.JNI
import ai.moonshine.voice.ModelSpec
import ai.moonshine.voice.Transcriber
import android.content.Context
import android.os.SystemClock
import com.chessvoice.core.voice.AsrDecodeResult
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.AsrModelInstallState
import com.chessvoice.core.voice.ChessKeytermsCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Adaptador experimental para Moonshine Voice Streaming ES (MIT, código + pesos).
 *
 * Garantías de diseño AUT-CHESSVOICE-12I:
 * - Ningún modelo pesado se embebe en el APK: descarga opcional bajo demanda desde la fuente
 *   oficial de Moonshine AI con `AssetDownloader` (`.part` atómico y reanudación HTTP Range).
 * - Solo utiliza modelos **streaming MIT** (`TINY_STREAMING` 34M y `SMALL_STREAMING` 123M).
 *   Nunca descarga ni carga modelos heredados no comerciales.
 * - No inventa puntuaciones de confianza (`hasNativeConfidence = false`): Moonshine `TranscriptLine`
 *   no expone probabilidad acústica por frase.
 * - Libera siempre el handle nativo C++ al cambiar de motor, ante presión de memoria o al cerrar.
 */
class MoonshineVoiceEngineAdapter(
    context: Context
) {
    private val appContext = context.applicationContext
    private val modelsRootDir = File(appContext.filesDir, "moonshine_models")
    private val lock = Any()

    @Volatile private var activeTranscriber: Transcriber? = null
    @Volatile private var loadedEngineId: AsrEngineId? = null
    @Volatile var lastLoadLatencyMs: Long = 0L
        private set
    @Volatile var lastErrorMessage: String? = null
        private set

    fun isSupportedEngine(engineId: AsrEngineId): Boolean =
        engineId == AsrEngineId.MOONSHINE_TINY_STREAMING_ES ||
            engineId == AsrEngineId.MOONSHINE_SMALL_STREAMING_ES

    fun modelArchFor(engineId: AsrEngineId): Int = when (engineId) {
        AsrEngineId.MOONSHINE_TINY_STREAMING_ES -> JNI.MOONSHINE_MODEL_ARCH_TINY_STREAMING
        AsrEngineId.MOONSHINE_SMALL_STREAMING_ES -> JNI.MOONSHINE_MODEL_ARCH_SMALL_STREAMING
        else -> throw IllegalArgumentException("Motor no soportado por Moonshine: $engineId")
    }

    fun modelSpecFor(engineId: AsrEngineId): ModelSpec =
        ModelSpec.stt("es", modelArchFor(engineId), false)

    fun modelDirFor(engineId: AsrEngineId): File = when (engineId) {
        AsrEngineId.MOONSHINE_TINY_STREAMING_ES -> File(modelsRootDir, "tiny_streaming_es")
        AsrEngineId.MOONSHINE_SMALL_STREAMING_ES -> File(modelsRootDir, "small_streaming_es")
        else -> File(modelsRootDir, "other")
    }

    /**
     * Comprueba si los archivos del modelo ya existen localmente (funciona tanto con descargas de
     * `AssetDownloader` como con carpetas empujadas manualmente en laboratorio).
     */
    fun resolveLocalModelDir(engineId: AsrEngineId): File? {
        if (!isSupportedEngine(engineId)) return null
        val baseDir = modelDirFor(engineId)
        if (!baseDir.exists() || !baseDir.isDirectory) return null
        // Si AssetDownloader lo colocó en la raíz o en una subcarpeta estándar, verificar.
        val spec = modelSpecFor(engineId)
        val presentByDownloader = runCatching {
            AssetDownloader().isModelPresent(baseDir, spec)
        }.getOrDefault(false)
        if (presentByDownloader) {
            return findDirContainingOrtModels(baseDir) ?: baseDir
        }
        return findDirContainingOrtModels(baseDir)
    }

    private fun findDirContainingOrtModels(root: File): File? {
        val directFiles = root.listFiles().orEmpty()
        if (directFiles.any { it.isFile && (it.name.endsWith(".ort") || it.name.endsWith(".onnx")) }) {
            return root
        }
        for (child in directFiles) {
            if (child.isDirectory) {
                val found = findDirContainingOrtModels(child)
                if (found != null) return found
            }
        }
        return null
    }

    fun installState(engineId: AsrEngineId): AsrModelInstallState {
        if (!isSupportedEngine(engineId)) return AsrModelInstallState.ERROR
        return if (resolveLocalModelDir(engineId) != null) {
            AsrModelInstallState.DOWNLOADED_READY
        } else {
            AsrModelInstallState.NOT_DOWNLOADED
        }
    }

    fun installedModelBytes(engineId: AsrEngineId): Long {
        val dir = modelDirFor(engineId)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun downloadModel(
        engineId: AsrEngineId,
        onProgress: (percent: Int, detail: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isSupportedEngine(engineId)) {
            return@withContext Result.failure(IllegalArgumentException("Motor no soportado: $engineId"))
        }
        runCatching {
            val baseDir = modelDirFor(engineId).apply { mkdirs() }
            JNI.ensureLibraryLoaded()
            val spec = modelSpecFor(engineId)
            val downloader = AssetDownloader()
            val dir = downloader.ensureModelPresent(
                baseDir,
                spec
            ) { fileName, fileIndex, totalFiles, bytesDone, totalBytes ->
                val filePct = if (totalBytes > 0L) ((bytesDone * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
                val overallPct = if (totalFiles > 0) {
                    (((fileIndex.coerceAtLeast(0)) * 100) + filePct) / totalFiles
                } else filePct
                val mbDone = "%.1f".format(bytesDone / (1024.0 * 1024.0))
                val mbTotal = if (totalBytes > 0L) " / %.1f MB".format(totalBytes / (1024.0 * 1024.0)) else ""
                onProgress(overallPct.coerceIn(0, 100), "$fileName ($mbDone$mbTotal)")
            }
            lastErrorMessage = null
            dir
        }.onFailure { err ->
            lastErrorMessage = err.message ?: err.javaClass.simpleName
        }
    }

    fun deleteModel(engineId: AsrEngineId): Boolean {
        if (!isSupportedEngine(engineId)) return false
        if (loadedEngineId == engineId) close()
        val dir = modelDirFor(engineId)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    fun isLoaded(engineId: AsrEngineId): Boolean =
        synchronized(lock) { activeTranscriber != null && loadedEngineId == engineId }

    fun ensureLoaded(engineId: AsrEngineId): Result<Long> {
        if (!isSupportedEngine(engineId)) {
            return Result.failure(IllegalArgumentException("Motor no soportado: $engineId"))
        }
        synchronized(lock) {
            if (activeTranscriber != null && loadedEngineId == engineId) {
                return Result.success(0L)
            }
            closeLocked()
            val modelDir = resolveLocalModelDir(engineId)
                ?: return Result.failure(IllegalStateException("Modelo ${engineId.shortName} no descargado aún."))
            val t0 = SystemClock.elapsedRealtime()
            return runCatching {
                JNI.ensureLibraryLoaded()
                val arch = modelArchFor(engineId)
                val transcriber = Transcriber()
                transcriber.loadFromFiles(modelDir.absolutePath, arch)
                runCatching {
                    transcriber.setKeyterms(ChessKeytermsCatalog.coreSpanishKeyterms)
                }
                val elapsed = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                activeTranscriber = transcriber
                loadedEngineId = engineId
                lastLoadLatencyMs = elapsed
                lastErrorMessage = null
                elapsed
            }.onFailure { err ->
                lastErrorMessage = err.message ?: err.javaClass.simpleName
                closeLocked()
            }
        }
    }

    /**
     * Transcribe un segmento PCM16 mono 16 kHz sin streaming (ideal para frases cortas de ajedrez
     * ya delimitadas por el VAD, y para el benchmark reproducible Golden Audio Suite).
     */
    fun transcribePcm16(
        engineId: AsrEngineId,
        pcm16: ShortArray,
        sampleRateHz: Int = 16_000
    ): AsrDecodeResult {
        if (pcm16.isEmpty()) {
            return AsrDecodeResult(
                engineId = engineId,
                rawText = "",
                hypotheses = emptyList(),
                hasNativeConfidence = false,
                decodeLatencyMs = 0L
            )
        }
        val loadRes = ensureLoaded(engineId)
        if (loadRes.isFailure) {
            return AsrDecodeResult(
                engineId = engineId,
                rawText = "",
                hypotheses = emptyList(),
                hasNativeConfidence = false,
                decodeLatencyMs = 0L,
                errorMessage = loadRes.exceptionOrNull()?.message
            )
        }
        val floatSamples = FloatArray(pcm16.size) { i -> pcm16[i] / 32768.0f }
        val t0 = SystemClock.elapsedRealtime()
        return synchronized(lock) {
            val transcriber = activeTranscriber ?: return AsrDecodeResult(
                engineId = engineId,
                rawText = "",
                hypotheses = emptyList(),
                hasNativeConfidence = false,
                decodeLatencyMs = 0L,
                errorMessage = "Moonshine no está cargado."
            )
            runCatching {
                val transcript = transcriber.transcribeWithoutStreaming(floatSamples, sampleRateHz)
                val latencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                val raw = transcript?.lines
                    ?.mapNotNull { it.text?.trim()?.takeIf(String::isNotBlank) }
                    ?.joinToString(" ")
                    ?.trim()
                    .orEmpty()
                // NO inventamos scores de confianza falsos: `hasNativeConfidence = false`.
                val hyps = if (raw.isBlank()) emptyList() else listOf(AsrHypothesis(raw, 1.0f))
                AsrDecodeResult(
                    engineId = engineId,
                    rawText = raw,
                    hypotheses = hyps,
                    hasNativeConfidence = false,
                    decodeLatencyMs = latencyMs
                )
            }.getOrElse { err ->
                val latencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                AsrDecodeResult(
                    engineId = engineId,
                    rawText = "",
                    hypotheses = emptyList(),
                    hasNativeConfidence = false,
                    decodeLatencyMs = latencyMs,
                    errorMessage = err.message ?: err.javaClass.simpleName
                )
            }
        }
    }

    /**
     * Prueba rápida de carga nativa de librerías `.so` (sin necesidad de descargar el modelo).
     */
    fun probeNativeLibraryVersion(): Result<Int> = runCatching {
        JNI.ensureLibraryLoaded()
        JNI.moonshineGetVersion()
    }

    fun close() {
        synchronized(lock) {
            closeLocked()
        }
    }

    private fun closeLocked() {
        val t = activeTranscriber
        activeTranscriber = null
        loadedEngineId = null
        if (t != null) {
            runCatching { t.close() }
        }
    }
}
