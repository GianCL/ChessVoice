package com.chessvoice.app.core.voice

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.chessvoice.core.voice.AsrDecodeResult
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.GoldenAudioCase
import com.chessvoice.core.voice.GoldenEngineBenchmarkSummary
import com.chessvoice.core.voice.GoldenEngineCaseResult
import com.chessvoice.core.voice.SpanishChessGrammar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Ejecutor reproducible de la Golden Audio Suite en el dispositivo (AUT-CHESSVOICE-12I).
 *
 * IMPORTANTE (honestidad metodológica):
 * - Los WAV generados por `TextToSpeech.synthesizeToFile` son **audio sintético TTS ES**,
 *   ÚTILES para comparar motores lado a lado sobre las MISMAS ondas sonoras y FENs,
 *   pero **NO sustituyen grabaciones de voz humana física en el teléfono real**.
 * - Los WAV temporales se guardan en `cacheDir/voice_lab_tmp/` y se eliminan automáticamente al terminar.
 */
object VoiceLabBenchmarkRunner {
    const val TTS_SOURCE_LABEL = "WAV sintético TTS ES (NO voz humana física)"

    suspend fun runBenchmark(
        context: Context,
        cases: List<GoldenAudioCase>,
        engines: List<AsrEngineId>,
        moonshineAdapter: MoonshineVoiceEngineAdapter,
        parseVoskHypotheses: (String?) -> List<AsrHypothesis>,
        voskModelDirProvider: () -> File,
        onProgress: (String) -> Unit = {}
    ): List<GoldenEngineBenchmarkSummary> = withContext(Dispatchers.IO) {
        val tmpDir = File(context.cacheDir, "voice_lab_tmp").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        try {
            onProgress("Preparando sintetizador TTS español para WAVs de laboratorio…")
            val tts = initSpanishTts(context)
            val pcmByCase = LinkedHashMap<String, ShortArray>()
            try {
                if (tts == null) {
                    return@withContext emptyList()
                }
                for ((idx, c) in cases.withIndex()) {
                    onProgress("Generando WAV sintético ${idx + 1}/${cases.size}: «${c.spokenText}»")
                    val wavFile = File(tmpDir, "${c.id}.wav")
                    val ok = synthesizeToWavFile(tts, c.spokenText, wavFile)
                    if (ok && wavFile.exists() && wavFile.length() > 44L) {
                        val pcm = decodeWavToPcm16kMono(wavFile)
                        if (pcm.isNotEmpty()) {
                            // Añadir 250 ms de silencio inicial/final para simular respiración natural.
                            pcmByCase[c.id] = padSilence(pcm, 16_000, leadMs = 200, trailMs = 300)
                        }
                    }
                    runCatching { wavFile.delete() }
                }
            } finally {
                runCatching { tts?.stop(); tts?.shutdown() }
            }

            if (pcmByCase.isEmpty()) return@withContext emptyList()

            val summaries = mutableListOf<GoldenEngineBenchmarkSummary>()
            for (engineId in engines) {
                when (engineId) {
                    AsrEngineId.VOSK_SMALL_ES -> {
                        onProgress("Evaluando ${engineId.shortName} sobre ${pcmByCase.size} WAVs…")
                        summaries.add(
                            benchmarkVosk(
                                cases = cases,
                                pcmByCase = pcmByCase,
                                voskModelDir = voskModelDirProvider(),
                                parseVoskHypotheses = parseVoskHypotheses
                            )
                        )
                    }
                    AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
                    AsrEngineId.MOONSHINE_SMALL_STREAMING_ES -> {
                        if (moonshineAdapter.resolveLocalModelDir(engineId) != null) {
                            onProgress("Evaluando ${engineId.shortName} sobre ${pcmByCase.size} WAVs…")
                            summaries.add(
                                benchmarkMoonshine(
                                    engineId = engineId,
                                    cases = cases,
                                    pcmByCase = pcmByCase,
                                    adapter = moonshineAdapter
                                )
                            )
                            // Liberar el handle nativo inmediatamente después del benchmark
                            moonshineAdapter.close()
                        }
                    }
                    AsrEngineId.ANDROID_ON_DEVICE -> Unit // No acepta WAV offline sin micrófono en Android API.
                }
            }
            summaries
        } finally {
            runCatching { tmpDir.deleteRecursively() }
        }
    }

    private fun benchmarkVosk(
        cases: List<GoldenAudioCase>,
        pcmByCase: Map<String, ShortArray>,
        voskModelDir: File,
        parseVoskHypotheses: (String?) -> List<AsrHypothesis>
    ): GoldenEngineBenchmarkSummary {
        val tLoad = SystemClock.elapsedRealtime()
        var model: Model? = null
        var recognizer: Recognizer? = null
        val results = mutableListOf<GoldenEngineCaseResult>()
        val loadMs: Long
        try {
            model = Model(voskModelDir.absolutePath)
            recognizer = Recognizer(model, 16000.0f, SpanishChessGrammar.buildCompactRuntimeChessGrammarJson())
            runCatching { recognizer.setMaxAlternatives(5) }
            loadMs = (SystemClock.elapsedRealtime() - tLoad).coerceAtLeast(1L)

            for (c in cases) {
                val pcm = pcmByCase[c.id] ?: continue
                val t0 = SystemClock.elapsedRealtime()
                recognizer.reset()
                val bytes = shortsToLittleEndianBytes(pcm)
                // Alimentar en bloques de 4096 bytes (~128 ms)
                var offset = 0
                while (offset < bytes.size) {
                    val end = (offset + 4096).coerceAtMost(bytes.size)
                    val chunk = bytes.copyOfRange(offset, end)
                    recognizer.acceptWaveForm(chunk, chunk.size)
                    offset = end
                }
                val rawJson = recognizer.finalResult
                val decMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                val hyps = parseVoskHypotheses(rawJson).filter { it.text.isNotBlank() && it.text != "[unk]" }
                val decoded = AsrDecodeResult(
                    engineId = AsrEngineId.VOSK_SMALL_ES,
                    rawText = hyps.firstOrNull()?.text.orEmpty(),
                    hypotheses = hyps,
                    hasNativeConfidence = true,
                    decodeLatencyMs = decMs
                )
                results.add(com.chessvoice.core.voice.GoldenAudioSuite.evaluateDecodedCase(c, decoded))
            }
        } finally {
            runCatching { recognizer?.close() }
            runCatching { model?.close() }
        }
        return com.chessvoice.core.voice.GoldenAudioSuite.summarize(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            audioSourceLabel = TTS_SOURCE_LABEL,
            loadLatencyMs = loadMs,
            cases = cases,
            results = results
        )
    }

    private fun benchmarkMoonshine(
        engineId: AsrEngineId,
        cases: List<GoldenAudioCase>,
        pcmByCase: Map<String, ShortArray>,
        adapter: MoonshineVoiceEngineAdapter
    ): GoldenEngineBenchmarkSummary {
        val loadMs = adapter.ensureLoaded(engineId).getOrDefault(0L)
        val results = mutableListOf<GoldenEngineCaseResult>()
        for (c in cases) {
            val pcm = pcmByCase[c.id] ?: continue
            val decoded = adapter.transcribePcm16(engineId, pcm, 16_000)
            results.add(com.chessvoice.core.voice.GoldenAudioSuite.evaluateDecodedCase(c, decoded))
        }
        return com.chessvoice.core.voice.GoldenAudioSuite.summarize(
            engineId = engineId,
            audioSourceLabel = TTS_SOURCE_LABEL,
            loadLatencyMs = loadMs,
            cases = cases,
            results = results
        )
    }

    private suspend fun initSpanishTts(context: Context): TextToSpeech? =
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    val tts = ttsRef
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        val locales = listOf(
                            Locale.forLanguageTag("es-419"),
                            Locale.forLanguageTag("es-MX"),
                            Locale.forLanguageTag("es-PE"),
                            Locale.forLanguageTag("es-ES")
                        )
                        for (loc in locales) {
                            val avail = tts.isLanguageAvailable(loc)
                            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                                tts.language = loc
                                break
                            }
                        }
                        tts.setSpeechRate(1.0f)
                        if (cont.isActive) cont.resume(tts)
                    } else {
                        runCatching { tts?.shutdown() }
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

    private suspend fun synthesizeToWavFile(tts: TextToSpeech, text: String, outFile: File): Boolean =
        withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine { cont ->
                val uttId = "lab_${System.nanoTime()}"
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(true)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(false)
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(false)
                    }
                })
                val rc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    tts.synthesizeToFile(text, Bundle(), outFile, uttId)
                } else {
                    TextToSpeech.ERROR
                }
                if (rc != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false

    internal fun decodeWavToPcm16kMono(wavFile: File): ShortArray {
        val bytes = wavFile.readBytes()
        if (bytes.size < 44) return ShortArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
        ) return ShortArray(0)

        var pos = 12
        var channels = 1
        var sampleRate = 16_000
        var bitsPerSample = 16
        var dataStart = -1
        var dataLen = 0
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val payloadPos = pos + 8
            if (chunkId == "fmt " && chunkSize >= 16 && payloadPos + 16 <= bytes.size) {
                channels = bb.getShort(payloadPos + 2).toInt().coerceAtLeast(1)
                sampleRate = bb.getInt(payloadPos + 4).coerceAtLeast(8_000)
                bitsPerSample = bb.getShort(payloadPos + 14).toInt()
            } else if (chunkId == "data" && payloadPos <= bytes.size) {
                dataStart = payloadPos
                dataLen = chunkSize.coerceAtMost(bytes.size - payloadPos).coerceAtLeast(0)
                break
            }
            pos = payloadPos + chunkSize + (chunkSize and 1)
        }
        if (dataStart < 0 || dataLen <= 0 || bitsPerSample != 16) return ShortArray(0)

        val frameCount = dataLen / (2 * channels)
        val mono = ShortArray(frameCount)
        for (i in 0 until frameCount) {
            val base = dataStart + i * 2 * channels
            var acc = 0
            for (c in 0 until channels) {
                acc += bb.getShort(base + c * 2).toInt()
            }
            mono[i] = (acc / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        if (sampleRate == 16_000) return mono

        // Remuestreo lineal determinista a 16 kHz para comparación justa entre motores.
        val outLen = ((mono.size.toLong() * 16_000L) / sampleRate.toLong()).toInt().coerceAtLeast(1)
        val resampled = ShortArray(outLen)
        val ratio = sampleRate.toDouble() / 16_000.0
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, mono.size - 1)
            val idx1 = (idx0 + 1).coerceIn(0, mono.size - 1)
            val frac = srcPos - idx0
            val sample = mono[idx0] * (1.0 - frac) + mono[idx1] * frac
            resampled[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return resampled
    }

    private fun padSilence(pcm: ShortArray, sampleRate: Int, leadMs: Int, trailMs: Int): ShortArray {
        val lead = (sampleRate * leadMs) / 1000
        val trail = (sampleRate * trailMs) / 1000
        val out = ShortArray(lead + pcm.size + trail)
        System.arraycopy(pcm, 0, out, lead, pcm.size)
        return out
    }

    private fun shortsToLittleEndianBytes(pcm: ShortArray): ByteArray {
        val out = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }
}
