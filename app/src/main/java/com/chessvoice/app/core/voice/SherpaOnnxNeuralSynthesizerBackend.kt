package com.chessvoice.app.core.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import com.chessvoice.core.voice.NeuralAudioSynthesizerBackend
import com.chessvoice.core.voice.NeuralTtsArchitecture
import com.chessvoice.core.voice.NeuralVoicePackManager
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Backend nativo real de Reina neuronal sobre **sherpa-onnx v1.13.8** (Apache-2.0, $0, 16 KiB ELF).
 * Configurado en AUT-CHESSVOICE-13E con **Supertonic 3 Femenina F1 (`44.1 kHz`, MIT)** sobre un
 * hilo dedicado con prioridad `THREAD_PRIORITY_AUDIO` y buffer `AudioTrack` `3x` para evitar
 * *underruns* y entrecortado durante la reproducción.
 */
class SherpaOnnxNeuralSynthesizerBackend(
    private val defaultPackManager: NeuralVoicePackManager
) : NeuralAudioSynthesizerBackend {

    override val backendId: String = BACKEND_ID

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            r.run()
        }, "reina-sherpa-tts").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }
    private val stopRequested = AtomicBoolean(false)
    private val busyFlag = AtomicBoolean(false)
    private val activeTrackRef = AtomicReference<AudioTrack?>(null)
    private val stateLock = Any()

    val isBusy: Boolean get() = busyFlag.get()

    @Volatile private var loadedVoiceKey: String? = null
    @Volatile private var offlineTts: OfflineTts? = null
    @Volatile private var nativeLoadFailed: Boolean = false
    @Volatile private var isShutdown: Boolean = false

    override val isReady: Boolean
        get() = !isShutdown && !nativeLoadFailed && isNativeLibraryAvailable()

    override fun synthesizeAndPlay(
        text: String,
        modelPath: String,
        configPath: String,
        speechRate: Float,
        cachedWavTarget: File?,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit,
        tokensPath: String,
        dataDirPath: String,
        voiceId: String,
        architecture: NeuralTtsArchitecture,
        speakerId: Int,
        voicesPath: String,
        lang: String
    ): Boolean {
        if (isShutdown || nativeLoadFailed || text.isBlank()) return false
        if (!isNativeLibraryAvailable()) {
            nativeLoadFailed = true
            return false
        }
        val resolvedTokens = tokensPath.ifBlank { defaultPackManager.tokensFile.absolutePath }
        val resolvedDataDir = dataDirPath.ifBlank { defaultPackManager.espeakDataDir.absolutePath }
        val resolvedVoices = voicesPath.ifBlank { defaultPackManager.voicesFile.absolutePath }
        val modelFileObj = File(modelPath)
        if (!modelFileObj.isFile) {
            Log.w(TAG, "Modelo principal ausente para sherpa-onnx: model=$modelPath")
            return false
        }
        if (architecture != NeuralTtsArchitecture.SUPERTONIC &&
            (!File(resolvedTokens).isFile || !File(resolvedDataDir).isDirectory)
        ) {
            Log.w(TAG, "Paquete incompleto para sherpa-onnx: model=$modelPath tokens=$resolvedTokens data=$resolvedDataDir")
            return false
        }
        if (architecture == NeuralTtsArchitecture.KOKORO && !File(resolvedVoices).isFile) {
            Log.w(TAG, "Falta voices.bin para Kokoro: $resolvedVoices")
            return false
        }
        if (architecture == NeuralTtsArchitecture.SUPERTONIC) {
            val baseDir = modelFileObj.parentFile
            val required = listOf(
                "duration_predictor.int8.onnx",
                "text_encoder.int8.onnx",
                "vocoder.int8.onnx",
                "tts.json",
                "unicode_indexer.bin",
                "voice.bin"
            )
            if (baseDir == null || required.any { !File(baseDir, it).isFile }) {
                Log.w(TAG, "Paquete Supertonic 3 incompleto en $baseDir")
                return false
            }
        }

        stopCurrentPlayback()
        stopRequested.set(false)
        busyFlag.set(true)

        worker.execute {
            try {
                if (stopRequested.get() || isShutdown) return@execute
                val tts = ensureOfflineTtsLoaded(
                    voiceKey = "$voiceId|$modelPath|${architecture.name}",
                    modelPath = modelPath,
                    tokensPath = resolvedTokens,
                    dataDirPath = resolvedDataDir,
                    architecture = architecture,
                    voicesPath = resolvedVoices,
                    lang = lang
                ) ?: return@execute
                if (stopRequested.get() || isShutdown) return@execute

                val speed = speechRate.coerceIn(0.6f, 1.6f)
                val generated = if (architecture == NeuralTtsArchitecture.SUPERTONIC) {
                    tts.generateWithConfig(
                        text = text,
                        config = GenerationConfig(
                            silenceScale = 0.2f,
                            speed = speed,
                            sid = speakerId,
                            numSteps = SUPERTONIC_NUM_STEPS,
                            extra = mapOf("lang" to lang.ifBlank { "es" })
                        )
                    )
                } else {
                    tts.generate(text = text, sid = speakerId, speed = speed)
                }
                val samples = generated.samples
                val sampleRate = generated.sampleRate.takeIf { it > 0 } ?: DEFAULT_SAMPLE_RATE_HZ
                if (samples.isEmpty() || stopRequested.get() || isShutdown) return@execute

                val pcmBytes = floatSamplesToPcm16Le(samples)
                if (cachedWavTarget != null) {
                    writeWavAtomic(cachedWavTarget, pcmBytes, sampleRate)
                }

                mainHandler.post { if (!isShutdown) onUtteranceStarted() }
                playPcm16Bytes(pcmBytes, sampleRate)
            } catch (t: Throwable) {
                Log.e(TAG, "Error en síntesis sherpa-onnx ($voiceId): ${t.message}", t)
                if (t is UnsatisfiedLinkError) {
                    nativeLoadFailed = true
                }
            } finally {
                busyFlag.set(false)
                mainHandler.post { if (!isShutdown) onUtteranceFinished() }
            }
        }
        return true
    }

    override fun playCachedWav(
        wavFile: File,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean {
        if (isShutdown || !wavFile.isFile || wavFile.length() <= WAV_HEADER_SIZE) return false
        stopCurrentPlayback()
        stopRequested.set(false)
        busyFlag.set(true)

        worker.execute {
            try {
                if (stopRequested.get() || isShutdown) return@execute
                val parsed = parseMonoPcm16Wav(wavFile) ?: return@execute
                if (stopRequested.get() || isShutdown) return@execute
                mainHandler.post { if (!isShutdown) onUtteranceStarted() }
                playPcm16Bytes(parsed.pcmBytes, parsed.sampleRateHz)
            } catch (t: Throwable) {
                Log.e(TAG, "Error reproduciendo WAV cacheado: ${t.message}", t)
            } finally {
                busyFlag.set(false)
                mainHandler.post { if (!isShutdown) onUtteranceFinished() }
            }
        }
        return true
    }

    override fun stop() {
        stopCurrentPlayback()
    }

    override fun shutdown() {
        isShutdown = true
        stopCurrentPlayback()
        synchronized(stateLock) {
            runCatching { offlineTts?.release() }
            offlineTts = null
            loadedVoiceKey = null
        }
        runCatching { worker.shutdownNow() }
    }

    private fun stopCurrentPlayback() {
        stopRequested.set(true)
        val track = activeTrackRef.getAndSet(null)
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    private fun ensureOfflineTtsLoaded(
        voiceKey: String,
        modelPath: String,
        tokensPath: String,
        dataDirPath: String,
        architecture: NeuralTtsArchitecture,
        voicesPath: String,
        lang: String
    ): OfflineTts? {
        synchronized(stateLock) {
            val existing = offlineTts
            if (existing != null && loadedVoiceKey == voiceKey) return existing
            runCatching { existing?.release() }
            offlineTts = null
            loadedVoiceKey = null

            val modelConfig = when (architecture) {
                NeuralTtsArchitecture.PIPER_VITS -> OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = modelPath,
                        lexicon = "",
                        tokens = tokensPath,
                        dataDir = dataDirPath,
                        dictDir = "",
                        noiseScale = 0.667f,
                        noiseScaleW = 0.8f,
                        lengthScale = 1.0f
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
                NeuralTtsArchitecture.KOKORO -> OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = modelPath,
                        voices = voicesPath,
                        tokens = tokensPath,
                        dataDir = dataDirPath,
                        lexicon = "",
                        lang = lang.ifBlank { "es" },
                        dictDir = "",
                        lengthScale = 1.0f
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
                NeuralTtsArchitecture.SUPERTONIC -> {
                    val baseDir = File(modelPath).parentFile!!
                    OfflineTtsModelConfig(
                        supertonic = OfflineTtsSupertonicModelConfig(
                            durationPredictor = File(baseDir, "duration_predictor.int8.onnx").absolutePath,
                            textEncoder = File(baseDir, "text_encoder.int8.onnx").absolutePath,
                            vectorEstimator = modelPath,
                            vocoder = File(baseDir, "vocoder.int8.onnx").absolutePath,
                            ttsJson = File(baseDir, "tts.json").absolutePath,
                            unicodeIndexer = File(baseDir, "unicode_indexer.bin").absolutePath,
                            voiceStyle = File(baseDir, "voice.bin").absolutePath
                        ),
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    )
                }
            }
            val ttsConfig = OfflineTtsConfig(
                model = modelConfig,
                ruleFsts = "",
                ruleFars = "",
                maxNumSentences = 2,
                silenceScale = 0.2f
            )
            val created = runCatching { OfflineTts(assetManager = null, config = ttsConfig) }
                .onFailure {
                    Log.e(TAG, "No se pudo inicializar OfflineTts ($architecture): ${it.message}", it)
                    if (it is UnsatisfiedLinkError) nativeLoadFailed = true
                }
                .getOrNull() ?: return null
            offlineTts = created
            loadedVoiceKey = voiceKey
            Log.i(TAG, "OfflineTts listo [$architecture]: sampleRate=${created.sampleRate()} speakers=${created.numSpeakers()}")
            return created
        }
    }

    private fun playPcm16Bytes(pcmBytes: ByteArray, sampleRateHz: Int) {
        if (pcmBytes.isEmpty() || stopRequested.get() || isShutdown) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        // AUT-13E: 3x minBuf (mín. 24 KB) para salida 44.1 kHz de Supertonic 3 -> evita underruns.
        val targetMin = if (sampleRateHz >= 44_100) (minBuf * 3).coerceAtLeast(24_576) else minBuf * 2
        val maxBuf = if (sampleRateHz >= 44_100) minBuf * 6 else minBuf * 4
        val bufferSize = targetMin.coerceAtLeast(pcmBytes.size.coerceAtMost(maxBuf))

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrackRef.set(track)
        try {
            track.play()
            var offset = 0
            val chunk = 4096
            while (offset < pcmBytes.size && !stopRequested.get() && !isShutdown) {
                val len = (pcmBytes.size - offset).coerceAtMost(chunk)
                val written = track.write(pcmBytes, offset, len)
                if (written <= 0) break
                offset += written
            }
            if (!stopRequested.get() && !isShutdown) {
                val totalFrames = pcmBytes.size / 2
                val waitStart = System.currentTimeMillis()
                val maxWaitMs = ((totalFrames * 1000L) / sampleRateHz.coerceAtLeast(1) + 400L).coerceAtLeast(500L)
                while (!stopRequested.get() && !isShutdown &&
                    track.playbackHeadPosition < totalFrames &&
                    (System.currentTimeMillis() - waitStart) < maxWaitMs
                ) {
                    Thread.sleep(15L)
                }
            }
        } finally {
            activeTrackRef.compareAndSet(track, null)
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    private data class ParsedWav(val sampleRateHz: Int, val pcmBytes: ByteArray)

    companion object {
        const val BACKEND_ID = "sherpa-onnx-v1.13.8"
        const val DEFAULT_SAMPLE_RATE_HZ = 22_050
        const val SUPERTONIC_NUM_STEPS = 5
        private const val WAV_HEADER_SIZE = 44
        private const val TAG = "SherpaOnnxTTS"

        @Volatile private var nativeProbeDone = false
        @Volatile private var nativeProbeOk = false

        fun isNativeLibraryAvailable(): Boolean {
            if (nativeProbeDone) return nativeProbeOk
            synchronized(this) {
                if (nativeProbeDone) return nativeProbeOk
                nativeProbeOk = runCatching {
                    System.loadLibrary("sherpa-onnx-jni")
                    true
                }.onFailure {
                    Log.e(TAG, "Fallo cargando libsherpa-onnx-jni.so: ${it.message}", it)
                }.getOrDefault(false)
                nativeProbeDone = true
                return nativeProbeOk
            }
        }

        fun floatSamplesToPcm16Le(samples: FloatArray): ByteArray {
            val out = ByteArray(samples.size * 2)
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val clamped = s.coerceIn(-1.0f, 1.0f)
                bb.putShort((clamped * 32767.0f).toInt().toShort())
            }
            return out
        }

        fun writeWavAtomic(target: File, pcm16Le: ByteArray, sampleRateHz: Int) {
            runCatching {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                FileOutputStream(tmp, false).use { out ->
                    out.write(buildWavHeader(pcm16Le.size, sampleRateHz, channels = 1, bitsPerSample = 16))
                    out.write(pcm16Le)
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
        }

        fun buildWavHeader(dataLen: Int, sampleRateHz: Int, channels: Int, bitsPerSample: Int): ByteArray {
            val byteRate = sampleRateHz * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val bb = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(36 + dataLen)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16)
            bb.putShort(1.toShort())
            bb.putShort(channels.toShort())
            bb.putInt(sampleRateHz)
            bb.putInt(byteRate)
            bb.putShort(blockAlign.toShort())
            bb.putShort(bitsPerSample.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(dataLen)
            return bb.array()
        }

        private fun parseMonoPcm16Wav(file: File): ParsedWav? = runCatching {
            val bytes = file.readBytes()
            if (bytes.size <= WAV_HEADER_SIZE) return@runCatching null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = bb.getInt(24)
            if (sampleRate <= 0) return@runCatching null
            ParsedWav(sampleRate, bytes.copyOfRange(WAV_HEADER_SIZE, bytes.size))
        }.getOrNull()
    }
}
