package com.chessvoice.app.core.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.os.SystemClock
import com.chessvoice.core.voice.AudioPipelineDiagnostics
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Motor de captura acústica de alta precisión para Vosk offline (AUT-CHESSVOICE-12B):
 * - Reemplaza el `SpeechService` básico por un `AudioRecord` dedicado a 16 kHz mono PCM16 con buffer 4×
 *   (>= 16 KB) para evitar pérdidas de muestras bajo carga.
 * - Conecta automáticamente los procesadores hardware del dispositivo cuando están disponibles:
 *   `AcousticEchoCanceler` (AEC), `NoiseSuppressor` (NS) y `AutomaticGainControl` (AGC).
 * - Incorpora buffer circular pre-roll de 250 ms para NO amputar inicios suaves («hache», «efe», «ese»).
 * - Implementa VAD adaptativo al ruido ambiental + hangover de 550 ms: solo alimenta a Vosk cuando
 *   hay voz activa o cola de frase, ahorrando CPU/batería y reduciendo falsas activaciones en silencio.
 * - Mide en tiempo real RMS dBFS, piso de ruido, clipping, lecturas perdidas y latencia de decodificación.
 */
class HighPrecisionVoskAudioEngine(
    private val recognizer: Recognizer,
    private val onPartial: (String) -> Unit,
    private val onFinal: (rawJson: String, decodeLatencyMs: Long) -> Unit,
    private val onDiagnostics: (AudioPipelineDiagnostics) -> Unit,
    private val onError: (Throwable) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var captureThread: Thread? = null

    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var aec: AcousticEchoCanceler? = null
    @Volatile private var ns: NoiseSuppressor? = null
    @Volatile private var agc: AutomaticGainControl? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (!running.compareAndSet(false, true)) return

        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        // Buffer 4x (>= 16 KB) para prevenir overruns y pérdida de muestras
        val bufferSizeBytes = max(minBuf * 4, 16_384)

        val record = createBestAudioRecord(sampleRate, bufferSizeBytes)
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            running.set(false)
            runCatching { record?.release() }
            onError(IllegalStateException("AudioRecord no se pudo inicializar a 16 kHz."))
            return
        }
        audioRecord = record

        val sessionId = record.audioSessionId
        var aecOn = false
        var nsOn = false
        var agcOn = false
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = true
                    aecOn = enabled
                }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = true
                    nsOn = enabled
                }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply {
                    enabled = true
                    agcOn = enabled
                }
            }
        }

        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            runCaptureLoop(record, aecOn, nsOn, agcOn)
        }, "ChessVoice-AudioCapture")
        captureThread = thread
        thread.start()
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) {
            releaseAudioEffectsAndRecord()
            return
        }
        runCatching { audioRecord?.stop() }
        captureThread?.let { t ->
            if (t !== Thread.currentThread()) {
                runCatching { t.join(450L) }
            }
        }
        captureThread = null
        releaseAudioEffectsAndRecord()
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRate: Int, bufferSizeBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val cand = runCatching {
                AudioRecord(
                    src,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes
                )
            }.getOrNull()
            if (cand != null && cand.state == AudioRecord.STATE_INITIALIZED) {
                return cand
            }
            runCatching { cand?.release() }
        }
        return null
    }

    private fun runCaptureLoop(
        record: AudioRecord,
        aecOn: Boolean,
        nsOn: Boolean,
        agcOn: Boolean
    ) {
        // Trama de 40 ms a 16 kHz = 640 muestras (short) = 1280 bytes
        val frameShorts = 640
        val pcmFrame = ShortArray(frameShorts)
        val byteFrame = ByteArray(frameShorts * 2)

        // Pre-roll circular de 7 tramas (~280 ms) para preservar intacto el ataque de sílabas suaves
        val preRollSlots = 7
        val preRoll = Array(preRollSlots) { ByteArray(frameShorts * 2) }
        val preRollLengths = IntArray(preRollSlots)
        var preRollHead = 0
        var preRollCount = 0

        var noiseFloorDb = -52f
        var speechActive = false
        var speechStartedMs = 0L
        var lastSpeechMs = 0L
        var droppedReads = 0
        var clippingFrames = 0
        var lastDecodeLatencyMs = 0L
        var lastDiagEmitMs = 0L
        var lastPartialSent = ""
        val hangoverMs = 560L

        try {
            record.startRecording()
            while (running.get()) {
                val read = record.read(pcmFrame, 0, frameShorts)
                if (read < 0) {
                    droppedReads++
                    continue
                }
                if (read == 0) continue

                // Calcular RMS dBFS + clipping + empaquetar PCM little-endian
                var sumSq = 0.0
                var clipped = false
                for (i in 0 until read) {
                    val s = pcmFrame[i].toInt()
                    if (s >= 32_700 || s <= -32_700) clipped = true
                    sumSq += s.toDouble() * s.toDouble()
                    byteFrame[i * 2] = (s and 0xFF).toByte()
                    byteFrame[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                if (clipped) clippingFrames++
                val rms = sqrt(sumSq / read.toDouble()).coerceAtLeast(1.0)
                val rmsDb = (20.0 * log10(rms / 32768.0)).toFloat().coerceIn(-80f, 0f)
                val byteLen = read * 2
                val nowMs = SystemClock.elapsedRealtime()

                // Umbral adaptativo: al menos +8.5 dB sobre piso de ruido y > -45 dBFS
                val speechThresholdDb = (noiseFloorDb + 8.5f).coerceIn(-45f, -24f)
                val frameHasSpeech = rmsDb >= speechThresholdDb

                if (frameHasSpeech) {
                    if (!speechActive) {
                        speechActive = true
                        speechStartedMs = nowMs
                        // Volcar el buffer pre-roll de ~280 ms ANTES de la trama actual
                        val startIdx = (preRollHead - preRollCount + preRollSlots) % preRollSlots
                        for (k in 0 until preRollCount) {
                            val idx = (startIdx + k) % preRollSlots
                            val len = preRollLengths[idx]
                            if (len > 0) {
                                recognizer.acceptWaveForm(preRoll[idx], len)
                            }
                        }
                        preRollCount = 0
                    }
                    lastSpeechMs = nowMs
                } else if (!speechActive) {
                    // Actualizar piso de ruido ambiental suavemente solo durante silencio
                    noiseFloorDb = (noiseFloorDb * 0.94f + rmsDb * 0.06f).coerceIn(-68f, -32f)
                    // Guardar trama en el buffer circular pre-roll
                    System.arraycopy(byteFrame, 0, preRoll[preRollHead], 0, byteLen)
                    preRollLengths[preRollHead] = byteLen
                    preRollHead = (preRollHead + 1) % preRollSlots
                    if (preRollCount < preRollSlots) preRollCount++
                }

                if (speechActive) {
                    val utteranceReady = recognizer.acceptWaveForm(byteFrame, byteLen)
                    if (utteranceReady) {
                        val t0 = SystemClock.elapsedRealtime()
                        val resJson = recognizer.result
                        lastDecodeLatencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                        lastPartialSent = ""
                        onFinal(resJson, lastDecodeLatencyMs)
                        speechActive = false
                        preRollCount = 0
                    } else {
                        val partial = recognizer.partialResult
                        if (partial != lastPartialSent) {
                            lastPartialSent = partial
                            onPartial(partial)
                        }
                        val silenceElapsed = nowMs - lastSpeechMs
                        val maxUtteranceExceeded = (nowMs - speechStartedMs) > 6500L
                        if (silenceElapsed >= hangoverMs || maxUtteranceExceeded) {
                            val t0 = SystemClock.elapsedRealtime()
                            val resJson = recognizer.finalResult
                            lastDecodeLatencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                            lastPartialSent = ""
                            onFinal(resJson, lastDecodeLatencyMs)
                            speechActive = false
                            preRollCount = 0
                        }
                    }
                }

                if (nowMs - lastDiagEmitMs >= 140L) {
                    lastDiagEmitMs = nowMs
                    onDiagnostics(
                        AudioPipelineDiagnostics(
                            sampleRateHz = 16_000,
                            rmsDb = rmsDb,
                            noiseFloorDb = noiseFloorDb,
                            speechActive = speechActive,
                            aecActive = aecOn,
                            nsActive = nsOn,
                            agcActive = agcOn,
                            droppedReads = droppedReads,
                            clippingFrames = clippingFrames,
                            lastDecodeLatencyMs = lastDecodeLatencyMs
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            if (running.get()) {
                onError(t)
            }
        } finally {
            running.set(false)
            releaseAudioEffectsAndRecord()
            runCatching { recognizer.close() }
        }
    }

    private fun releaseAudioEffectsAndRecord() {
        runCatching { aec?.release() }
        aec = null
        runCatching { ns?.release() }
        ns = null
        runCatching { agc?.release() }
        agc = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }
}
