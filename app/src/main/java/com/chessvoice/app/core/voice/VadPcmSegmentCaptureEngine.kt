package com.chessvoice.app.core.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Capturador ligero de segmentos de voz PCM16 (16 kHz mono) delimitados por VAD.
 * Permite reutilizar exactamente el mismo ajuste de vocales cortas («e tres», «e cuatro»)
 * en motores experimentales como Moonshine sin modificar `HighPrecisionVoskAudioEngine`.
 */
class VadPcmSegmentCaptureEngine(
    private val isSoundEffectGuardActive: () -> Boolean = { false },
    private val onAudioReady: (startLatencyMs: Long) -> Unit = {},
    private val onRuntimeHealth: (frames: Long, lastRmsDb: Float, readErrors: Long, frameEpochMs: Long, digitalSilence: Boolean) -> Unit = { _, _, _, _, _ -> },
    private val onUtterancePcm: (pcm: ShortArray, vadDurationMs: Long) -> Unit,
    private val onError: (Throwable) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var captureThread: Thread? = null
    @Volatile private var audioRecord: AudioRecord? = null

    fun isCapturing(): Boolean = running.get()

    fun start(requestStartedAtMs: Long = SystemClock.elapsedRealtime()) {
        if (!running.compareAndSet(false, true)) return
        val t = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            captureLoop(requestStartedAtMs)
        }, "ChessVoice-PcmVadCapture")
        captureThread = t
        t.start()
    }

    fun stop(waitJoinMs: Long = 220L) {
        if (!running.compareAndSet(true, false)) {
            releaseRecord()
            return
        }
        runCatching { audioRecord?.stop() }
        if (waitJoinMs > 0L) {
            captureThread?.let { t ->
                if (t !== Thread.currentThread()) runCatching { t.join(waitJoinMs) }
            }
        }
        captureThread = null
        releaseRecord()
    }

    @SuppressLint("MissingPermission")
    private fun captureLoop(requestStartedAtMs: Long) {
        val sampleRate = 16_000
        val frameSamples = 512 // 32 ms
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val bufferSizeBytes = max(minBuf * 3, 12_288)

        val record = createBestAudioRecord(sampleRate, bufferSizeBytes)
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            running.set(false)
            runCatching { record?.release() }
            onError(IllegalStateException("AudioRecord no se pudo inicializar a 16 kHz."))
            return
        }
        audioRecord = record

        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IllegalStateException("AudioRecord no entró en estado RECORDING.")
            }
            onAudioReady((SystemClock.elapsedRealtime() - requestStartedAtMs).coerceAtLeast(0L))

            val pcmFrame = ShortArray(frameSamples)
            val preRollSlots = 10 // 320 ms para vocales cortas ("e", "hache", "efe")
            val preRoll = Array(preRollSlots) { ShortArray(frameSamples) }
            val preRollLens = IntArray(preRollSlots)
            var preRollHead = 0
            var preRollCount = 0

            val maxUtteranceSamples = sampleRate * 6 // 6 s máx
            val utteranceBuf = ShortArray(maxUtteranceSamples)
            var utteranceLen = 0

            var bootstrapFrames = 0
            var bootstrapDbSum = 0.0
            var noiseFloorDb = -52f
            var speechActive = false
            var speechStartMs = 0L
            var lastSpeechMs = 0L
            var totalFrames = 0L
            var totalErrors = 0L
            var consecZeroReads = 0
            var consecErrors = 0
            var consecAllZeroFrames = 0
            var lastHealthEmitMs = 0L
            val hangoverMs = 460L

            while (running.get()) {
                val read = record.read(pcmFrame, 0, frameSamples)
                if (read < 0) {
                    totalErrors++
                    consecErrors++
                    if (read == AudioRecord.ERROR_DEAD_OBJECT || consecErrors >= 10) {
                        throw IllegalStateException("AudioRecord interrumpido (código=$read).")
                    }
                    runCatching { Thread.sleep(25L) }
                    continue
                }
                if (read == 0) {
                    consecZeroReads++
                    if (consecZeroReads >= 45) {
                        throw IllegalStateException("AudioRecord entregó 0 bytes repetidos.")
                    }
                    runCatching { Thread.sleep(20L) }
                    continue
                }
                consecErrors = 0
                consecZeroReads = 0
                totalFrames++
                val nowMs = SystemClock.elapsedRealtime()

                if (isSoundEffectGuardActive()) {
                    if (!speechActive) preRollCount = 0
                    continue
                }

                var sumSq = 0.0
                var maxAbs = 0
                for (i in 0 until read) {
                    val s = pcmFrame[i].toInt()
                    val a = if (s < 0) -s else s
                    if (a > maxAbs) maxAbs = a
                    sumSq += s.toDouble() * s.toDouble()
                }
                if (maxAbs <= 1) consecAllZeroFrames++ else consecAllZeroFrames = 0
                val digitalSilence = consecAllZeroFrames >= 90
                val rms = sqrt(sumSq / read.toDouble()).coerceAtLeast(1.0)
                val rmsDb = (20.0 * log10(rms / 32768.0)).toFloat().coerceIn(-80f, 0f)

                if (nowMs - lastHealthEmitMs >= 2_000L || totalFrames == 1L) {
                    lastHealthEmitMs = nowMs
                    onRuntimeHealth(totalFrames, rmsDb, totalErrors, System.currentTimeMillis(), digitalSilence)
                }

                if (bootstrapFrames < 3) {
                    bootstrapDbSum += rmsDb
                    bootstrapFrames++
                    noiseFloorDb = (bootstrapDbSum / bootstrapFrames).toFloat().coerceIn(-68f, -34f)
                    System.arraycopy(pcmFrame, 0, preRoll[preRollHead], 0, read)
                    preRollLens[preRollHead] = read
                    preRollHead = (preRollHead + 1) % preRollSlots
                    if (preRollCount < preRollSlots) preRollCount++
                    continue
                }

                val onsetDb = (noiseFloorDb + 6.0f).coerceIn(-50f, -28f)
                val sustainDb = (noiseFloorDb + 3.5f).coerceIn(-54f, -32f)
                val hasSpeech = if (speechActive) rmsDb >= sustainDb else rmsDb >= onsetDb

                if (hasSpeech) {
                    if (!speechActive) {
                        speechActive = true
                        speechStartMs = nowMs
                        utteranceLen = 0
                        val startIdx = (preRollHead - preRollCount + preRollSlots) % preRollSlots
                        for (k in 0 until preRollCount) {
                            val idx = (startIdx + k) % preRollSlots
                            val len = preRollLens[idx]
                            if (len > 0 && utteranceLen + len <= maxUtteranceSamples) {
                                System.arraycopy(preRoll[idx], 0, utteranceBuf, utteranceLen, len)
                                utteranceLen += len
                            }
                        }
                        preRollCount = 0
                    }
                    lastSpeechMs = nowMs
                } else if (!speechActive) {
                    noiseFloorDb = (noiseFloorDb * 0.94f + rmsDb * 0.06f).coerceIn(-68f, -34f)
                    System.arraycopy(pcmFrame, 0, preRoll[preRollHead], 0, read)
                    preRollLens[preRollHead] = read
                    preRollHead = (preRollHead + 1) % preRollSlots
                    if (preRollCount < preRollSlots) preRollCount++
                }

                if (speechActive) {
                    val copyLen = read.coerceAtMost(maxUtteranceSamples - utteranceLen)
                    if (copyLen > 0) {
                        System.arraycopy(pcmFrame, 0, utteranceBuf, utteranceLen, copyLen)
                        utteranceLen += copyLen
                    }
                    val silenceMs = nowMs - lastSpeechMs
                    val elapsedMs = nowMs - speechStartMs
                    if (silenceMs >= hangoverMs || elapsedMs >= 5_500L || utteranceLen >= maxUtteranceSamples) {
                        val segment = utteranceBuf.copyOf(utteranceLen)
                        speechActive = false
                        utteranceLen = 0
                        preRollCount = 0
                        // Ignorar chasquidos ultracortos (< 180 ms)
                        if (segment.size >= (sampleRate * 18) / 100) {
                            onUtterancePcm(segment, elapsedMs.coerceAtLeast(1L))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (running.get()) onError(t)
        } finally {
            running.set(false)
            releaseRecord()
        }
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRate: Int, bufferSizeBytes: Int): AudioRecord? {
        val sources = intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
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
            if (cand != null && cand.state == AudioRecord.STATE_INITIALIZED) return cand
            runCatching { cand?.release() }
        }
        return null
    }

    private fun releaseRecord() {
        val r = audioRecord
        audioRecord = null
        runCatching { r?.release() }
    }
}
