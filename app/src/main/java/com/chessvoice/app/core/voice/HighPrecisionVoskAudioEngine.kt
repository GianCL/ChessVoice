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
 * Perfiles de captura acústica para pruebas A/B y adaptación universal low-end first (AUT-CHESSVOICE-12C):
 * - LIGHTWEIGHT: `VOICE_RECOGNITION` nativo sin apilar efectos software redundantes (el coordinador
 *   Half-Duplex ya detiene el micrófono durante el TTS + cooldown anti-eco). Menor latencia de arranque y calor.
 * - NOISE_SUPPRESSED: añade `NoiseSuppressor` hardware cuando está disponible.
 * - FULL_DSP: añade AEC + NS + AGC completos (útil para comparación A/B y entornos con eco extremo).
 */
enum class AudioCaptureProfile(
    val label: String,
    val enableAec: Boolean,
    val enableNs: Boolean,
    val enableAgc: Boolean
) {
    LIGHTWEIGHT("Ligero", enableAec = false, enableNs = false, enableAgc = false),
    NOISE_SUPPRESSED("NS", enableAec = false, enableNs = true, enableAgc = false),
    FULL_DSP("AEC+NS+AGC", enableAec = true, enableNs = true, enableAgc = true)
}

/**
 * Motor de captura acústica optimizado para baja latencia y bajo calentamiento (AUT-CHESSVOICE-12C):
 * - NO cierra el `Recognizer` en `stop()`: permite reutilizar un único FST compilado con `reset()` (< 1 ms).
 * - Todo el arranque de `AudioRecord` + efectos ocurre fuera del hilo principal (`ChessVoice-AudioCapture`)
 *   y notifica `onAudioReady(startLatencyMs)` exactamente cuando el micrófono ya está capturando audio real.
 * - Tramas de 32 ms (512 muestras) + buffer pre-roll circular de 224 ms (no corta «hache» ni «efe»).
 * - VAD adaptativo más sensible (-50..-28 dBFS, +6.5 dB sobre piso de ruido) para micrófonos con baja ganancia.
 * - Hangover inteligente adaptativo: 320 ms si ya hay frase completa (>= 2 tokens) y 460 ms si es inicio corto.
 * - `partialResult` JNI limitado a 160 ms (ahorra ~75 % de serializaciones JSON en C++).
 * - Telemetría `onDiagnostics` solo cuando `emitDiagnostics = true` (pantalla de calibración), eliminando
 *   recomposiciones innecesarias de Jetpack Compose durante partidas normales.
 */
class HighPrecisionVoskAudioEngine(
    private val recognizer: Recognizer,
    private val profile: AudioCaptureProfile = AudioCaptureProfile.LIGHTWEIGHT,
    private val emitDiagnostics: Boolean = false,
    private val isSoundEffectGuardActive: () -> Boolean = { false },
    private val onAudioReady: (startLatencyMs: Long) -> Unit = {},
    private val onPartial: (String) -> Unit,
    private val onFinal: (rawJson: String, decodeLatencyMs: Long) -> Unit,
    private val onDiagnostics: (AudioPipelineDiagnostics) -> Unit = {},
    private val onRuntimeHealth: (frames: Long, lastRmsDb: Float, readErrors: Long, frameEpochMs: Long, digitalSilence: Boolean) -> Unit = { _, _, _, _, _ -> },
    private val onError: (Throwable) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var captureThread: Thread? = null

    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var aec: AcousticEchoCanceler? = null
    @Volatile var lastVadDurationMs: Long = 0L
        private set
    @Volatile private var ns: NoiseSuppressor? = null
    @Volatile private var agc: AutomaticGainControl? = null

    @Volatile var totalFramesReceived: Long = 0L
        private set
    @Volatile var totalReadErrors: Long = 0L
        private set
    @Volatile var lastFrameElapsedMs: Long = 0L
        private set
    @Volatile var lastRmsDb: Float = -60f
        private set
    @Volatile var digitalSilenceDetected: Boolean = false
        private set

    fun isCapturing(): Boolean = running.get()

    fun isCapturingHealthy(staleThresholdMs: Long = 3_500L): Boolean {
        if (!running.get()) return false
        val last = lastFrameElapsedMs
        if (last <= 0L) return false
        return (SystemClock.elapsedRealtime() - last) <= staleThresholdMs
    }

    fun start(requestStartedAtMs: Long = SystemClock.elapsedRealtime()) {
        if (!running.compareAndSet(false, true)) return

        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            startAndRunCaptureLoop(requestStartedAtMs)
        }, "ChessVoice-AudioCapture")
        captureThread = thread
        thread.start()
    }

    /**
     * Detiene la captura sin bloquear el hilo llamante más allá de una espera breve y segura.
     * Debe invocarse preferentemente desde un hilo de trabajo o de forma no bloqueante.
     */
    fun stop(waitJoinMs: Long = 220L) {
        if (!running.compareAndSet(true, false)) {
            releaseAudioEffectsAndRecord()
            return
        }
        runCatching { audioRecord?.stop() }
        if (waitJoinMs > 0L) {
            captureThread?.let { t ->
                if (t !== Thread.currentThread()) {
                    runCatching { t.join(waitJoinMs) }
                }
            }
        }
        captureThread = null
        releaseAudioEffectsAndRecord()
    }

    @SuppressLint("MissingPermission")
    private fun startAndRunCaptureLoop(requestStartedAtMs: Long) {
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        // Buffer 3x (>= 12 KB): resistente a overruns en gama económica (3 GB) sin inflar latencia
        val bufferSizeBytes = max(minBuf * 3, 12_288)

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
        if (profile.enableAec) {
            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(sessionId)?.apply {
                        enabled = true
                        aecOn = enabled
                    }
                }
            }
        }
        if (profile.enableNs) {
            runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(sessionId)?.apply {
                        enabled = true
                        nsOn = enabled
                    }
                }
            }
        }
        if (profile.enableAgc) {
            runCatching {
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(sessionId)?.apply {
                        enabled = true
                        agcOn = enabled
                    }
                }
            }
        }

        // Trama de 32 ms a 16 kHz = 512 muestras (short) = 1024 bytes
        val frameShorts = 512
        val pcmFrame = ShortArray(frameShorts)
        val byteFrame = ByteArray(frameShorts * 2)

        // Pre-roll circular de 10 tramas (~320 ms) para preservar vocales iniciales suaves («e», «a», «hache», «efe»)
        val preRollSlots = 10
        val preRoll = Array(preRollSlots) { ByteArray(frameShorts * 2) }
        val preRollLengths = IntArray(preRollSlots)
        var preRollHead = 0
        var preRollCount = 0

        // Arranque adaptativo de ruido ambiente (3 tramas = 96 ms) + VAD con histéresis (AUT-12H)
        var bootstrapFrames = 0
        var bootstrapDbSum = 0f
        var noiseFloorDb = -54f
        var speechActive = false
        var speechStartedMs = 0L
        var lastSpeechMs = 0L
        var lastPartialPollMs = 0L
        var droppedReads = 0
        var consecutiveReadErrors = 0
        var consecutiveZeroReads = 0
        var consecutiveAllZeroFrames = 0
        var clippingFrames = 0
        var lastDecodeLatencyMs = 0L
        var lastDiagEmitMs = 0L
        var lastHealthEmitMs = 0L
        var lastPartialSent = ""
        var partialWordCount = 0
        var partialIsShortConfirmOrCmd = false
        val fastHangoverMs = 240L
        val normalHangoverMs = 360L

        try {
            // Reiniciar estado interno del Recognizer reutilizado (< 1 ms) sin recompilar el FST
            synchronized(recognizer) {
                runCatching { recognizer.reset() }
            }
            record.startRecording()
            val nowStartMs = SystemClock.elapsedRealtime()
            lastFrameElapsedMs = nowStartMs
            val startLatencyMs = (nowStartMs - requestStartedAtMs).coerceAtLeast(1L)
            if (running.get()) {
                onAudioReady(startLatencyMs)
            }

            while (running.get()) {
                val read = record.read(pcmFrame, 0, frameShorts)
                if (read < 0) {
                    droppedReads++
                    totalReadErrors++
                    consecutiveReadErrors++
                    // AUT-12G: Detectar fallo real de AudioRecord (ERROR_DEAD_OBJECT / INVALID_OPERATION / BAD_VALUE)
                    // en vez de girar en bucle infinito al 100 % de CPU cuando la pantalla se apaga.
                    val isFatalAudioError = read == AudioRecord.ERROR_DEAD_OBJECT ||
                        read == AudioRecord.ERROR_INVALID_OPERATION ||
                        read == AudioRecord.ERROR_BAD_VALUE
                    if (isFatalAudioError || consecutiveReadErrors >= 5) {
                        throw IllegalStateException("AudioRecord detenido por el sistema (código=$read).")
                    }
                    runCatching { Thread.sleep(25L) }
                    continue
                }
                if (read == 0) {
                    consecutiveZeroReads++
                    if (consecutiveZeroReads >= 45) {
                        throw IllegalStateException("AudioRecord dejó de entregar muestras PCM (0 bytes repetidos).")
                    }
                    runCatching { Thread.sleep(20L) }
                    continue
                }
                consecutiveReadErrors = 0
                consecutiveZeroReads = 0
                totalFramesReceived++
                val frameNowElapsed = SystemClock.elapsedRealtime()
                lastFrameElapsedMs = frameNowElapsed

                // Si acaba de sonar un efecto breve de SoundPool (p. ej. jugada del tablero), descartar la trama
                // sin cerrar AudioRecord ni reiniciar Vosk (evita que un sonido de pieza dispare el VAD).
                if (isSoundEffectGuardActive()) {
                    if (!speechActive) {
                        preRollCount = 0
                    }
                    continue
                }

                var sumSq = 0.0
                var maxAbs = 0
                var clipped = false
                for (i in 0 until read) {
                    val s = pcmFrame[i].toInt()
                    val absS = if (s < 0) -s else s
                    if (absS > maxAbs) maxAbs = absS
                    if (s >= 32_700 || s <= -32_700) clipped = true
                    sumSq += s.toDouble() * s.toDouble()
                    byteFrame[i * 2] = (s and 0xFF).toByte()
                    byteFrame[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                if (maxAbs <= 1) {
                    consecutiveAllZeroFrames++
                } else {
                    consecutiveAllZeroFrames = 0
                }
                // AUT-12H: Distinguir recibir tramas PCM de recibir audio real.
                // Si Android/MIUI/HAL silencia el micrófono, AudioRecord entrega ceros digitales continuos.
                digitalSilenceDetected = consecutiveAllZeroFrames >= 90
                if (clipped) clippingFrames++
                val rms = sqrt(sumSq / read.toDouble()).coerceAtLeast(1.0)
                val rmsDb = (20.0 * log10(rms / 32768.0)).toFloat().coerceIn(-80f, 0f)
                lastRmsDb = rmsDb
                val byteLen = read * 2
                val nowMs = frameNowElapsed

                // Reportar salud ligera (~0.5 Hz, sin recomponer pantallas de partida)
                if (nowMs - lastHealthEmitMs >= 2_000L || totalFramesReceived == 1L) {
                    lastHealthEmitMs = nowMs
                    onRuntimeHealth(totalFramesReceived, rmsDb, totalReadErrors, System.currentTimeMillis(), digitalSilenceDetected)
                }

                // Calibrar ruido base inicial durante las primeras 3 tramas (~96 ms) sin disparar falsos positivos
                if (bootstrapFrames < 3) {
                    bootstrapDbSum += rmsDb
                    bootstrapFrames++
                    noiseFloorDb = (bootstrapDbSum / bootstrapFrames).coerceIn(-68f, -34f)
                    System.arraycopy(byteFrame, 0, preRoll[preRollHead], 0, byteLen)
                    preRollLengths[preRollHead] = byteLen
                    preRollHead = (preRollHead + 1) % preRollSlots
                    if (preRollCount < preRollSlots) preRollCount++
                    continue
                }

                // VAD con histéresis ajustado para no recortar vocales cortas aisladas («e tres», «e cuatro»)
                // manteniendo protección frente al ruido ambiente continuo.
                val onsetThresholdDb = (noiseFloorDb + 6.0f).coerceIn(-50f, -28f)
                val sustainThresholdDb = (noiseFloorDb + 3.5f).coerceIn(-54f, -32f)
                val frameHasSpeech = if (speechActive) rmsDb >= sustainThresholdDb else rmsDb >= onsetThresholdDb

                if (frameHasSpeech) {
                    if (!speechActive) {
                        speechActive = true
                        speechStartedMs = nowMs
                        partialWordCount = 0
                        partialIsShortConfirmOrCmd = false
                        lastPartialSent = ""
                        val startIdx = (preRollHead - preRollCount + preRollSlots) % preRollSlots
                        synchronized(recognizer) {
                            for (k in 0 until preRollCount) {
                                val idx = (startIdx + k) % preRollSlots
                                val len = preRollLengths[idx]
                                if (len > 0) {
                                    recognizer.acceptWaveForm(preRoll[idx], len)
                                }
                            }
                        }
                        preRollCount = 0
                    }
                    lastSpeechMs = nowMs
                } else if (!speechActive) {
                    noiseFloorDb = (noiseFloorDb * 0.94f + rmsDb * 0.06f).coerceIn(-68f, -34f)
                    System.arraycopy(byteFrame, 0, preRoll[preRollHead], 0, byteLen)
                    preRollLengths[preRollHead] = byteLen
                    preRollHead = (preRollHead + 1) % preRollSlots
                    if (preRollCount < preRollSlots) preRollCount++
                }

                if (speechActive) {
                    val utteranceReady = synchronized(recognizer) {
                        recognizer.acceptWaveForm(byteFrame, byteLen)
                    }
                    if (utteranceReady) {
                        val t0 = SystemClock.elapsedRealtime()
                        lastVadDurationMs = (t0 - speechStartedMs).coerceAtLeast(0L)
                        val resJson = synchronized(recognizer) { recognizer.result }
                        lastDecodeLatencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                        lastPartialSent = ""
                        partialWordCount = 0
                        partialIsShortConfirmOrCmd = false
                        onFinal(resJson, lastDecodeLatencyMs)
                        speechActive = false
                        preRollCount = 0
                    } else {
                        // Limitar partialResult JNI a ~7 Hz (140 ms) en vez de 31 Hz -> cierre ágil en peones cortos sin sobrecargar CPU
                        if (nowMs - lastPartialPollMs >= 140L) {
                            lastPartialPollMs = nowMs
                            val partial = synchronized(recognizer) { recognizer.partialResult }
                            if (partial != lastPartialSent) {
                                lastPartialSent = partial
                                val content = extractPartialContent(partial)
                                partialWordCount = countWords(content)
                                partialIsShortConfirmOrCmd = content in SHORT_COMPLETE_UTTERANCES ||
                                    isCompleteShortPawnSquare(content)
                                onPartial(partial)
                            }
                        }
                        val silenceElapsed = nowMs - lastSpeechMs
                        val effectiveHangover = if (partialWordCount >= 2 || partialIsShortConfirmOrCmd) {
                            fastHangoverMs
                        } else {
                            normalHangoverMs
                        }
                        val maxUtteranceExceeded = (nowMs - speechStartedMs) > 5500L
                        if (silenceElapsed >= effectiveHangover || maxUtteranceExceeded) {
                            val t0 = SystemClock.elapsedRealtime()
                            lastVadDurationMs = (t0 - speechStartedMs).coerceAtLeast(0L)
                            val resJson = synchronized(recognizer) { recognizer.finalResult }
                            lastDecodeLatencyMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                            lastPartialSent = ""
                            partialWordCount = 0
                            partialIsShortConfirmOrCmd = false
                            onFinal(resJson, lastDecodeLatencyMs)
                            speechActive = false
                            preRollCount = 0
                        }
                    }
                }

                // Emitir telemetría SOLO cuando la pantalla de diagnóstico está abierta (0 recomposiciones en partida)
                if (emitDiagnostics && nowMs - lastDiagEmitMs >= 250L) {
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
                            lastDecodeLatencyMs = lastDecodeLatencyMs,
                            audioStartLatencyMs = startLatencyMs,
                            profileLabel = profile.label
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
            // NO cerramos recognizer aquí: AndroidVoiceBridge lo reutiliza entre turnos con reset() (< 1 ms)
        }
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRate: Int, bufferSizeBytes: Int): AudioRecord? {
        val sources = if (profile.enableAec) {
            intArrayOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )
        } else {
            intArrayOf(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )
        }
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

    private fun extractPartialContent(rawPartialJson: String): String {
        val idx = rawPartialJson.indexOf("\"partial\"")
        if (idx < 0) return ""
        val colon = rawPartialJson.indexOf(':', idx)
        if (colon < 0) return ""
        val q1 = rawPartialJson.indexOf('"', colon)
        if (q1 < 0) return ""
        val q2 = rawPartialJson.indexOf('"', q1 + 1)
        if (q2 <= q1 + 1) return ""
        return rawPartialJson.substring(q1 + 1, q2).trim()
    }

    private fun countWords(content: String): Int {
        if (content.isEmpty() || content == "[unk]") return 0
        var count = 1
        var inSpace = false
        for (ch in content) {
            if (ch.isWhitespace()) {
                inSpace = true
            } else if (inSpace) {
                count++
                inSpace = false
            }
        }
        return count
    }

    companion object {
        private val SHORT_COMPLETE_UTTERANCES = setOf(
            "sí", "si", "correcto", "confirmo", "exacto",
            "cancela", "cancelar", "repite", "repetir",
            "pausa", "continúa", "retrocede", "atrás", "deshacer", "adelanta", "corrige"
        )

        private val SHORT_PAWN_FILES = setOf(
            "a", "ah", "ha", "be", "ve", "ce", "se", "ese", "de", "e", "eh", "he", "efe", "ge", "je", "hache", "ache"
        )
        private val SHORT_PAWN_RANKS = setOf(
            "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho"
        )

        /**
         * Detecta jugadas cortas completas de peón de 2 palabras (p. ej. «a cuatro», «e tres»,
         * «e cuatro», «ge cuatro», «je cuatro», «ce cinco», «hache cuatro») para cierre ágil
         * del VAD sin recortar frases largas de desambiguación.
         */
        private fun isCompleteShortPawnSquare(content: String): Boolean {
            val parts = content.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return parts.size == 2 && parts[0] in SHORT_PAWN_FILES && parts[1] in SHORT_PAWN_RANKS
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
