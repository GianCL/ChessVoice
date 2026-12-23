package com.chessvoice.app

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.core.voice.MoonshineVoiceEngineAdapter
import com.chessvoice.core.voice.AsrDecodeResult
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.GoldenAudioCase
import com.chessvoice.core.voice.GoldenAudioSuite
import com.chessvoice.core.voice.GoldenEngineCaseResult
import com.chessvoice.core.voice.SpanishChessGrammar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pruebas instrumentadas AUT-CHESSVOICE-12I (solo en emulador o laboratorio):
 * Compara lado a lado **Vosk Small ES 0.42**, **Moonshine Tiny Streaming ES (34M)** y
 * **Moonshine Small Streaming ES (123M)** sobre EXACTAMENTE las mismas ondas sonoras WAV
 * de 16 kHz mono (etiquetadas honestamente como WAV sintéticos TTS, NO voz humana física).
 */
@RunWith(AndroidJUnit4::class)
class Aut12iVoiceLabInstrumentedTest {

    @Test
    fun moonshineNativeLibrariesLoadAndBenchmarkAgainstVosk() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val app = ctx.applicationContext as ChessVoiceApplication
        val voiceBridge = app.controller.voiceBridge
        val adapter = MoonshineVoiceEngineAdapter(ctx)

        val nativeVersion = adapter.probeNativeLibraryVersion()
        Log.i(TAG, "Moonshine JNI version probe: $nativeVersion")
        assertTrue(
            "Falló carga nativa Moonshine (.so): ${nativeVersion.exceptionOrNull()}",
            nativeVersion.isSuccess && (nativeVersion.getOrNull() ?: 0) > 0
        )

        val cases = GoldenAudioSuite.coreEvaluationCases
        val wavSets = listOf(
            "TTS es-MX (Sabina)" to File(ctx.cacheDir, "golden_wavs_es_mx"),
            "TTS es-ES (Helena)" to File(ctx.cacheDir, "golden_wavs_es_es")
        ).filter { (_, dir) -> dir.exists() && dir.listFiles()?.any { it.name.endsWith(".wav") } == true }

        val engines = buildList {
            add(AsrEngineId.VOSK_SMALL_ES)
            if (adapter.resolveLocalModelDir(AsrEngineId.MOONSHINE_TINY_STREAMING_ES) != null) {
                add(AsrEngineId.MOONSHINE_TINY_STREAMING_ES)
            }
            if (adapter.resolveLocalModelDir(AsrEngineId.MOONSHINE_SMALL_STREAMING_ES) != null) {
                add(AsrEngineId.MOONSHINE_SMALL_STREAMING_ES)
            }
        }
        Log.i(TAG, "WavSets=${wavSets.map { it.first }} | Engines=${engines.map { it.shortName }}")

        for ((label, dir) in wavSets) {
            val pcmByCase = LinkedHashMap<String, ShortArray>()
            for (c in cases) {
                val f = File(dir, "${c.id}.wav")
                if (f.exists()) {
                    val raw = decodeWav16kMono(f)
                    if (raw.isNotEmpty()) pcmByCase[c.id] = padSilence(raw, 16_000, 200, 300)
                }
            }
            for (eng in engines) {
                runSingleEngineSuite(label, eng, cases, pcmByCase, adapter) { raw ->
                    voiceBridge.parseVoskHypotheses(raw)
                }.also { (summaryText, details, pssDeltaMb) ->
                    Log.i(TAG, "=== [$label] ${eng.shortName} (PSS delta=${pssDeltaMb} MB) ===\n$summaryText")
                    details.forEach { Log.i(TAG, "  $it") }
                }
            }
        }

        // También probar Vosk vs Moonshine con keyterms OFF (ablación rápida) si Tiny está disponible
        if (wavSets.isNotEmpty() && adapter.resolveLocalModelDir(AsrEngineId.MOONSHINE_TINY_STREAMING_ES) != null) {
            val dir = wavSets.first().second
            val pcm = decodeWav16kMono(File(dir, "crit_e4.wav"))
            val padded = padSilence(pcm, 16_000, 200, 300)
            val e4Res = adapter.transcribePcm16(AsrEngineId.MOONSHINE_TINY_STREAMING_ES, padded, 16_000)
            Log.i(TAG, "E4_CHECK_TINY raw=\"${e4Res.rawText}\" latency=${e4Res.decodeLatencyMs}ms")
            adapter.close()
        }

        assertTrue("Al menos un set WAV de laboratorio debe evaluarse o Moonshine nativo cargado", nativeVersion.isSuccess)
    }

    private fun runSingleEngineSuite(
        label: String,
        engineId: AsrEngineId,
        cases: List<GoldenAudioCase>,
        pcmByCase: Map<String, ShortArray>,
        adapter: MoonshineVoiceEngineAdapter,
        parseVosk: (String?) -> List<com.chessvoice.core.voice.AsrHypothesis>
    ): Triple<String, List<String>, Long> {
        val pssBefore = Debug.getPss()
        val results = mutableListOf<GoldenEngineCaseResult>()
        val loadMs: Long
        if (engineId == AsrEngineId.VOSK_SMALL_ES) {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            val app = ctx.applicationContext as ChessVoiceApplication
            val voskDir = app.controller.voiceBridge.ensureVoskModelExtractedForLab()
            val tLoad = SystemClock.elapsedRealtime()
            val model = Model(voskDir.absolutePath)
            val rec = Recognizer(model, 16000.0f, SpanishChessGrammar.buildCompactRuntimeChessGrammarJson())
            runCatching { rec.setMaxAlternatives(5) }
            loadMs = (SystemClock.elapsedRealtime() - tLoad).coerceAtLeast(1L)
            try {
                for (c in cases) {
                    val pcm = pcmByCase[c.id] ?: continue
                    val t0 = SystemClock.elapsedRealtime()
                    rec.reset()
                    val bytes = shortsToBytes(pcm)
                    var off = 0
                    while (off < bytes.size) {
                        val end = (off + 4096).coerceAtMost(bytes.size)
                        val chunk = bytes.copyOfRange(off, end)
                        rec.acceptWaveForm(chunk, chunk.size)
                        off = end
                    }
                    val rawJson = rec.finalResult
                    val decMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                    val hyps = parseVosk(rawJson).filter { it.text.isNotBlank() && it.text != "[unk]" }
                    val decoded = AsrDecodeResult(engineId, hyps.firstOrNull()?.text.orEmpty(), hyps, true, decMs)
                    results.add(GoldenAudioSuite.evaluateDecodedCase(c, decoded))
                }
            } finally {
                runCatching { rec.close() }
                runCatching { model.close() }
            }
        } else {
            loadMs = adapter.ensureLoaded(engineId).getOrDefault(0L)
            for (c in cases) {
                val pcm = pcmByCase[c.id] ?: continue
                val decoded = adapter.transcribePcm16(engineId, pcm, 16_000)
                results.add(GoldenAudioSuite.evaluateDecodedCase(c, decoded))
            }
            adapter.close()
        }
        val pssAfter = Debug.getPss()
        val summary = GoldenAudioSuite.summarize(engineId, "$label (NO voz humana física)", loadMs, cases, results)
        val details = results.map { r ->
            "${if (r.correct) "OK" else "FAIL"} ${r.caseId} target=\"${r.spokenTarget}\" raw=\"${r.recognizedRaw}\" -> ${r.interpretedSummary} wrong=${r.wrongMoveExecuted} rep=${r.askedRepeat} falseAct=${r.falseActivation} (${r.decodeLatencyMs}ms)"
        }
        return Triple(summary.toReportText(), details, (pssAfter - pssBefore) / 1024L)
    }

    private fun decodeWav16kMono(file: File): ShortArray {
        val bytes = file.readBytes()
        if (bytes.size < 44) return ShortArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var dataStart = -1
        var dataLen = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val sz = bb.getInt(pos + 4)
            val payload = pos + 8
            if (id == "data") {
                dataStart = payload
                dataLen = sz.coerceAtMost(bytes.size - payload)
                break
            }
            pos = payload + sz + (sz and 1)
        }
        if (dataStart < 0 || dataLen <= 0) return ShortArray(0)
        val count = dataLen / 2
        val out = ShortArray(count)
        for (i in 0 until count) out[i] = bb.getShort(dataStart + i * 2)
        return out
    }

    private fun padSilence(pcm: ShortArray, sr: Int, leadMs: Int, trailMs: Int): ShortArray {
        val lead = (sr * leadMs) / 1000
        val trail = (sr * trailMs) / 1000
        val out = ShortArray(lead + pcm.size + trail)
        System.arraycopy(pcm, 0, out, lead, pcm.size)
        return out
    }

    private fun shortsToBytes(pcm: ShortArray): ByteArray {
        val out = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    companion object {
        private const val TAG = "AUT12I_BENCH"
    }
}
