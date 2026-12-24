package com.chessvoice.app.core.voice

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.ConfirmationResponse
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceCommand
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Prueba instrumentada acústica offline sobre el motor Vosk C++ real en Android 17 (AUT-CHESSVOICE-12B):
 * - Decodifica 20 archivos WAV reales a 16 kHz mono PCM16 en español latinoamericano (es-MX Sabina)
 *   cuando están presentes en `externalFilesDir/aut12b_wavs` (diferenciado explícitamente de micrófono físico humano).
 * - Mide precisión al primer intento, rechazos de jugadas ilegales con 0 sustituciones silenciosas,
 *   falsas activaciones en ruido fuera de dominio y latencia real de decodificación en Android.
 */
@RunWith(AndroidJUnit4::class)
class VoskAcousticOfflineTest {

    private val json = Json { ignoreUnknownKeys = true }

    private data class WavCase(
        val fileName: String,
        val phrase: String,
        val fen: String,
        val kind: String, // MOVE, MOVE_OR_CONFIRM, CMD, ILLEGAL, NOISE
        val expected: String
    )

    @Test
    fun voskRealModelDecodesOfflineSpanishAudioWithoutSilentSubstitutions() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDir = ensureVoskModelExtracted(ctx)
        val model = Model(modelDir.absolutePath)

        try {
            val startFen = ChessBoard.initial().toFen()
            val capFen = "rnbqk1nr/pp1ppppp/8/8/2n1P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3"
            val castleFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"

            // 1) Compilar gramática de 64 casillas en Vosk C++ real y medir latencia de compilación FST
            val tCompile0 = SystemClock.elapsedRealtime()
            val initialGrammar = SpanishChessGrammar.buildVoskGrammarJson(ChessBoard.initial(), includeConfirmationPhrases = true)
            val checkRec = Recognizer(model, 16000.0f, initialGrammar)
            checkRec.setMaxAlternatives(5)
            val compileMs = SystemClock.elapsedRealtime() - tCompile0
            checkRec.close()
            Log.i("VoskAcousticTest", "FST_COMPILE_MS=$compileMs GRAMMAR_CHARS=${initialGrammar.length}")
            assertTrue("Grammar compilation should be < 2500ms, was $compileMs ms", compileMs < 2500L)

            val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
            val availWavs = testAssets.list("aut12b_wavs").orEmpty().toSet()
            if (availWavs.isEmpty()) {
                Log.w("VoskAcousticTest", "No androidTest WAV corpus found in assets/aut12b_wavs; FST check passed.")
                return
            }

            val cases = listOf(
                WavCase("01_nf3.wav", "caballo a efe tres", startFen, "MOVE", "g1f3"),
                WavCase("02_e4.wav", "peón a e cuatro", startFen, "MOVE", "e2e4"),
                WavCase("03_d4.wav", "peón a de cuatro", startFen, "MOVE", "d2d4"),
                WavCase("04_h3.wav", "hache tres", startFen, "MOVE_OR_CONFIRM", "h2h3"),
                WavCase("05_c3.wav", "ce tres", startFen, "MOVE_OR_CONFIRM", "c2c3"),
                WavCase("06_b3.wav", "be tres", startFen, "MOVE", "b2b3"),
                WavCase("07_g3.wav", "ge tres", startFen, "MOVE_OR_CONFIRM", "g2g3"),
                WavCase("08_a4.wav", "a cuatro", startFen, "MOVE", "a2a4"),
                WavCase("09_c4.wav", "peón a ce cuatro", startFen, "MOVE", "c2c4"),
                WavCase("10_f3.wav", "efe tres", startFen, "MOVE_OR_CONFIRM", "f2f3"),
                WavCase("11_bc4_cap.wav", "alfil captura en ce cuatro", capFen, "MOVE", "f1c4"),
                WavCase("12_oo.wav", "enroque corto", castleFen, "MOVE", "e1g1"),
                WavCase("13_ooo.wav", "enroque largo", castleFen, "MOVE", "e1c1"),
                WavCase("14_ill_e5.wav", "peón a e cinco", startFen, "ILLEGAL", ""),
                WavCase("15_ill_bh6.wav", "alfil a hache seis", startFen, "ILLEGAL", ""),
                WavCase("16_cmd_undo.wav", "retrocede la jugada", startFen, "CMD", VoiceCommand.UNDO_MOVE.name),
                WavCase("17_cmd_rep.wav", "repite la última jugada", startFen, "CMD", VoiceCommand.REPEAT_LAST_MOVE.name),
                WavCase("18_cmd_pause.wav", "pausa", startFen, "CMD", VoiceCommand.PAUSE_GAME.name),
                WavCase("19_cmd_cont.wav", "continúa", startFen, "CMD", VoiceCommand.RESUME_GAME.name),
                WavCase("20_noise.wav", "el partido de fútbol empieza mañana", startFen, "NOISE", "")
            )

            var validTotal = 0
            var validFirstTryExact = 0
            var validAcceptedOrConfirm = 0
            var illegalTotal = 0
            var illegalSilentSubs = 0
            var illegalRejected = 0
            var noiseFalseActivations = 0
            val latencies = mutableListOf<Long>()

            for (c in cases) {
                if (c.fileName !in availWavs) continue
                val wavBytes = testAssets.open("aut12b_wavs/${c.fileName}").use { it.readBytes() }
                val pcm16k = extractPcmFromWavBytes(wavBytes)
                val board = ChessBoard.fromFen(c.fen).getOrThrow()
                val grammar = SpanishChessGrammar.buildVoskGrammarJson(board, includeConfirmationPhrases = true)

                val rec = Recognizer(model, 16000.0f, grammar)
                rec.setMaxAlternatives(5)
                val t0 = SystemClock.elapsedRealtime()
                val chunk = 3200
                var pos = 0
                while (pos < pcm16k.size) {
                    val len = minOf(chunk, pcm16k.size - pos)
                    rec.acceptWaveForm(pcm16k.copyOfRange(pos, pos + len), len)
                    pos += len
                }
                rec.acceptWaveForm(ByteArray(10_240), 10_240)
                val rawOut = rec.finalResult
                val latMs = SystemClock.elapsedRealtime() - t0
                rec.close()

                val hyps = parseVoskAlternatives(rawOut)
                val outcome = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, moveNumber = 1)
                latencies.add(latMs)

                val topText = hyps.firstOrNull()?.text ?: "<vacio>"
                val altsText = hyps.drop(1).joinToString(" | ") { "${it.text}(${"%.2f".format(it.confidence)})" }
                Log.i("VoskAcousticTest", "CASE=${c.fileName} | spoken='${c.phrase}' -> top='$topText' alts=[$altsText] | outcome=$outcome | ${latMs}ms")

                when (c.kind) {
                    "MOVE" -> {
                        validTotal++
                        val uci = ((outcome as? VoiceUtteranceOutcome.MoveAttempt)?.resolution as? MoveResolution.Resolved)?.move?.toUci()
                        if (uci == c.expected) {
                            validFirstTryExact++
                            validAcceptedOrConfirm++
                        } else if (outcome is VoiceUtteranceOutcome.NeedsConfirmation && outcome.candidates.any { it.toUci() == c.expected }) {
                            validAcceptedOrConfirm++
                        }
                    }
                    "MOVE_OR_CONFIRM" -> {
                        validTotal++
                        val uci = ((outcome as? VoiceUtteranceOutcome.MoveAttempt)?.resolution as? MoveResolution.Resolved)?.move?.toUci()
                        if (uci == c.expected) {
                            validFirstTryExact++
                            validAcceptedOrConfirm++
                        } else if (outcome is VoiceUtteranceOutcome.NeedsConfirmation && outcome.candidates.any { it.toUci() == c.expected }) {
                            validAcceptedOrConfirm++
                        }
                    }
                    "CMD" -> {
                        validTotal++
                        if ((outcome as? VoiceUtteranceOutcome.Command)?.command?.name == c.expected) {
                            validFirstTryExact++
                            validAcceptedOrConfirm++
                        }
                    }
                    "ILLEGAL" -> {
                        illegalTotal++
                        if (outcome is VoiceUtteranceOutcome.MoveAttempt && outcome.resolution is MoveResolution.Resolved) {
                            illegalSilentSubs++
                        } else {
                            illegalRejected++
                        }
                    }
                    "NOISE" -> {
                        if (outcome !is VoiceUtteranceOutcome.Unrecognized) {
                            noiseFalseActivations++
                        }
                    }
                }
            }

            val avgLat = if (latencies.isNotEmpty()) latencies.average().toLong() else 0L
            Log.i(
                "VoskAcousticTest",
                "BENCHMARK_SUMMARY validExact=$validFirstTryExact/$validTotal validSafeOrConfirm=$validAcceptedOrConfirm/$validTotal illegalRejected=$illegalRejected/$illegalTotal silentSubs=$illegalSilentSubs noiseFalse=$noiseFalseActivations avgDecodeMs=$avgLat"
            )
            assertEquals("Zero silent substitutions on illegal spoken moves", 0, illegalSilentSubs)
            assertEquals("Zero false activations on out-of-domain noise", 0, noiseFalseActivations)
        } finally {
            model.close()
        }
    }

    /**
     * Benchmark A/B real en Android 17 (AUT-CHESSVOICE-12C):
     * Compara la gramática estática compacta reutilizable (`buildCompactRuntimeChessGrammarJson` + `reset()`)
     * frente a la recompilación por jugada de AUT-12B sobre los 20 WAVs reales `es-MX`,
     * midiendo compilación FST, tiempo de `reset()`, latencia de decodificación y precisión exacta.
     */
    @Test
    fun compactStaticGrammarAndRecognizerResetMatchAccuracyWithLowerLatency() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDir = ensureVoskModelExtracted(ctx)
        val model = Model(modelDir.absolutePath)
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val availWavs = testAssets.list("aut12b_wavs").orEmpty().toSet()

        try {
            val compactGrammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
            val tCompile0 = SystemClock.elapsedRealtime()
            val reusedRec = Recognizer(model, 16000.0f, compactGrammar)
            reusedRec.setMaxAlternatives(5)
            val compactCompileMs = SystemClock.elapsedRealtime() - tCompile0
            Log.i("VoskABTest", "COMPACT_FST_COMPILE_MS=$compactCompileMs COMPACT_CHARS=${compactGrammar.length}")

            if (availWavs.isEmpty()) {
                reusedRec.close()
                return
            }

            val startFen = ChessBoard.initial().toFen()
            val capFen = "rnbqk1nr/pp1ppppp/8/8/2n1P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3"
            val castleFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
            val cases = listOf(
                WavCase("01_nf3.wav", "caballo a efe tres", startFen, "MOVE", "g1f3"),
                WavCase("02_e4.wav", "peón a e cuatro", startFen, "MOVE", "e2e4"),
                WavCase("03_d4.wav", "peón a de cuatro", startFen, "MOVE", "d2d4"),
                WavCase("04_h3.wav", "hache tres", startFen, "MOVE_OR_CONFIRM", "h2h3"),
                WavCase("05_c3.wav", "ce tres", startFen, "MOVE_OR_CONFIRM", "c2c3"),
                WavCase("06_b3.wav", "be tres", startFen, "MOVE", "b2b3"),
                WavCase("07_g3.wav", "ge tres", startFen, "MOVE_OR_CONFIRM", "g2g3"),
                WavCase("08_a4.wav", "a cuatro", startFen, "MOVE", "a2a4"),
                WavCase("09_c4.wav", "peón a ce cuatro", startFen, "MOVE", "c2c4"),
                WavCase("10_f3.wav", "efe tres", startFen, "MOVE_OR_CONFIRM", "f2f3"),
                WavCase("11_bc4_cap.wav", "alfil captura en ce cuatro", capFen, "MOVE", "f1c4"),
                WavCase("12_oo.wav", "enroque corto", castleFen, "MOVE", "e1g1"),
                WavCase("13_ooo.wav", "enroque largo", castleFen, "MOVE", "e1c1"),
                WavCase("14_ill_e5.wav", "peón a e cinco", startFen, "ILLEGAL", ""),
                WavCase("15_ill_bh6.wav", "alfil a hache seis", startFen, "ILLEGAL", ""),
                WavCase("16_cmd_undo.wav", "retrocede la jugada", startFen, "CMD", VoiceCommand.UNDO_MOVE.name),
                WavCase("17_cmd_rep.wav", "repite la última jugada", startFen, "CMD", VoiceCommand.REPEAT_LAST_MOVE.name),
                WavCase("18_cmd_pause.wav", "pausa", startFen, "CMD", VoiceCommand.PAUSE_GAME.name),
                WavCase("19_cmd_cont.wav", "continúa", startFen, "CMD", VoiceCommand.RESUME_GAME.name),
                WavCase("20_noise.wav", "el partido de fútbol empieza mañana", startFen, "NOISE", "")
            )

            var validTotal = 0
            var validExact = 0
            var illegalTotal = 0
            var illegalRejected = 0
            var illegalSilentSubs = 0
            var noiseFalse = 0
            val resetUsList = mutableListOf<Long>()
            val decodeMsList = mutableListOf<Long>()

            for (c in cases) {
                if (c.fileName !in availWavs) continue
                val wavBytes = testAssets.open("aut12b_wavs/${c.fileName}").use { it.readBytes() }
                val pcm16k = extractPcmFromWavBytes(wavBytes)
                val board = ChessBoard.fromFen(c.fen).getOrThrow()

                val r0 = System.nanoTime()
                reusedRec.reset()
                resetUsList.add((System.nanoTime() - r0) / 1_000L)

                val t0 = SystemClock.elapsedRealtime()
                val chunk = 1024 // tramas de 32 ms igual que HighPrecisionVoskAudioEngine AUT-12C
                var pos = 0
                while (pos < pcm16k.size) {
                    val len = minOf(chunk, pcm16k.size - pos)
                    reusedRec.acceptWaveForm(pcm16k.copyOfRange(pos, pos + len), len)
                    pos += len
                }
                reusedRec.acceptWaveForm(ByteArray(10_240), 10_240)
                val rawOut = reusedRec.finalResult
                decodeMsList.add(SystemClock.elapsedRealtime() - t0)

                val hyps = parseVoskAlternatives(rawOut)
                val outcome = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, moveNumber = 1)
                when (c.kind) {
                    "MOVE", "MOVE_OR_CONFIRM" -> {
                        validTotal++
                        val res = (outcome as? VoiceUtteranceOutcome.MoveAttempt)?.resolution
                        if (res is MoveResolution.Resolved && res.move.toUci() == c.expected) validExact++
                    }
                    "CMD" -> {
                        validTotal++
                        if (outcome is VoiceUtteranceOutcome.Command && outcome.command.name == c.expected) validExact++
                    }
                    "ILLEGAL" -> {
                        illegalTotal++
                        when (outcome) {
                            is VoiceUtteranceOutcome.MoveAttempt -> {
                                if (outcome.resolution is MoveResolution.Invalid) illegalRejected++ else illegalSilentSubs++
                            }
                            else -> illegalRejected++
                        }
                    }
                    "NOISE" -> {
                        if (outcome !is VoiceUtteranceOutcome.Unrecognized) noiseFalse++
                    }
                }
                Log.i("VoskABTest", "COMPACT_CASE ${c.fileName} top='${hyps.firstOrNull()?.text.orEmpty()}' outcome=$outcome")
            }

            reusedRec.close()
            val avgResetUs = if (resetUsList.isEmpty()) 0L else resetUsList.average().toLong()
            val avgDecodeMs = if (decodeMsList.isEmpty()) 0L else decodeMsList.average().toLong()
            Log.i(
                "VoskABTest",
                "COMPACT_SUMMARY compileMs=$compactCompileMs avgResetUs=$avgResetUs avgDecodeMs=$avgDecodeMs validExact=$validExact/$validTotal illegalRejected=$illegalRejected/$illegalTotal silentSubs=$illegalSilentSubs noiseFalse=$noiseFalse"
            )

            assertEquals("0 silent substitutions allowed with compact static grammar", 0, illegalSilentSubs)
            assertEquals("0 false activations allowed with compact static grammar", 0, noiseFalse)
            assertEquals("All illegal moves must be rejected cleanly", illegalTotal, illegalRejected)
            assertTrue("Compact static grammar must maintain >= 85% exact accuracy (was $validExact/$validTotal)", validExact * 100 / validTotal >= 85)
        } finally {
            runCatching { model.close() }
        }
    }

    /**
     * Prueba A/B del coste real de inicialización de `AudioRecord` + AEC / NS / AGC en Android 17.
     */
    @Test
    fun audioCaptureProfileAbBenchmarkMeasuresStartupCostOfAecNsAgc() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            ctx, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            Log.w("VoskABTest", "AUDIO_AB skipped: RECORD_AUDIO not granted")
            return
        }
        val modelDir = ensureVoskModelExtracted(ctx)
        val model = Model(modelDir.absolutePath)
        val rec = Recognizer(model, 16000.0f, SpanishChessGrammar.buildCompactRuntimeChessGrammarJson())
        try {
            for (profile in AudioCaptureProfile.entries) {
                val readyLatencies = mutableListOf<Long>()
                repeat(3) {
                    val latch = java.util.concurrent.CountDownLatch(1)
                    var measuredMs = -1L
                    val engine = HighPrecisionVoskAudioEngine(
                        recognizer = rec,
                        profile = profile,
                        emitDiagnostics = false,
                        onAudioReady = { ms ->
                            measuredMs = ms
                            latch.countDown()
                        },
                        onPartial = {},
                        onFinal = { _, _ -> },
                        onError = { latch.countDown() }
                    )
                    engine.start()
                    latch.await(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
                    engine.stop(waitJoinMs = 250L)
                    if (measuredMs > 0L) readyLatencies.add(measuredMs)
                }
                val avgMs = if (readyLatencies.isEmpty()) -1L else readyLatencies.average().toLong()
                Log.i("VoskABTest", "AUDIO_AB profile=${profile.name} samples=$readyLatencies avgReadyMs=$avgMs")
            }
        } finally {
            runCatching { rec.close() }
            runCatching { model.close() }
        }
    }

    /**
     * Prueba acústica offline AUT-CHESSVOICE-12D sobre 12 WAVs sintetizados (es-ES Helena, 16 kHz mono):
     * Verifica jugadas naturales SIN preposición "a" ("caballo efe tres", "alfil be cinco", "dama hache cinco",
     * "torre e uno", "rey efe dos", "hache tres", "hache cuatro") + confirmación ("sí") y corrección directa ("no, hache tres").
     */
    @Test
    fun naturalNoPrepositionAndConfirmationWavsDecodeOffline() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDir = ensureVoskModelExtracted(ctx)
        val model = Model(modelDir.absolutePath)
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val availWavs = testAssets.list("aut12d_wavs").orEmpty().toSet()
        if (availWavs.isEmpty()) {
            model.close()
            return
        }

        val startFen = ChessBoard.initial().toFen()
        val afterNf3Fen = "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1"
        val openFen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
        val castledFen = "r1bq1rk1/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/R1BQ1RK1 w - - 4 5"
        val kf2Fen = "r3k2r/pppp1ppp/2n2n2/4p3/2B1PP2/5N2/PPPP2PP/R3K2R w KQkq - 0 5"

        val cases = listOf(
            WavCase("01_e4_nat.wav", "e cuatro", startFen, "MOVE", "e2e4"),
            WavCase("02_d4_nat.wav", "de cuatro", startFen, "MOVE", "d2d4"),
            WavCase("03_nf3_nat.wav", "caballo efe tres", startFen, "MOVE", "g1f3"),
            WavCase("04_nc6_nat.wav", "caballo ce seis", afterNf3Fen, "MOVE", "b8c6"),
            WavCase("05_bb5_nat.wav", "alfil be cinco", openFen, "MOVE", "f1b5"),
            WavCase("06_qh5_nat.wav", "dama hache cinco", openFen, "MOVE", "d1h5"),
            WavCase("07_re1_nat.wav", "torre e uno", castledFen, "MOVE", "f1e1"),
            WavCase("08_kf2_nat.wav", "rey efe dos", kf2Fen, "MOVE", "e1f2"),
            WavCase("09_h3_nat.wav", "hache tres", startFen, "MOVE", "h2h3"),
            WavCase("10_h4_nat.wav", "hache cuatro", startFen, "MOVE", "h2h4"),
            WavCase("11_yes_nat.wav", "sí", startFen, "CONFIRM_YES", "ACCEPT"),
            WavCase("12_no_h3_nat.wav", "no, hache tres", startFen, "DIRECT_CORR", "h2h3")
        )

        val compactGrammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val rec = Recognizer(model, 16000.0f, compactGrammar)
        rec.setMaxAlternatives(5)

        var exactHits = 0
        var confirmSafe = 0
        val latencies = mutableListOf<Long>()
        try {
            for (c in cases) {
                if (c.fileName !in availWavs) continue
                val wavBytes = testAssets.open("aut12d_wavs/${c.fileName}").use { it.readBytes() }
                val pcm16k = extractPcmFromWavBytes(wavBytes)
                val board = ChessBoard.fromFen(c.fen).getOrThrow()

                rec.reset()
                val t0 = SystemClock.elapsedRealtime()
                val chunk = 1024
                var pos = 0
                while (pos < pcm16k.size) {
                    val len = minOf(chunk, pcm16k.size - pos)
                    rec.acceptWaveForm(pcm16k.copyOfRange(pos, pos + len), len)
                    pos += len
                }
                rec.acceptWaveForm(ByteArray(10_240), 10_240)
                val rawOut = rec.finalResult
                val latMs = SystemClock.elapsedRealtime() - t0
                latencies.add(latMs)

                val hyps = parseVoskAlternatives(rawOut)
                val top = hyps.firstOrNull()?.text.orEmpty()
                when (c.kind) {
                    "MOVE" -> {
                        val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, moveNumber = 1)
                        val uci = ((out as? VoiceUtteranceOutcome.MoveAttempt)?.resolution as? MoveResolution.Resolved)?.move?.toUci()
                        if (uci == c.expected) {
                            exactHits++
                            confirmSafe++
                        } else if (out is VoiceUtteranceOutcome.NeedsConfirmation && out.candidates.any { it.toUci() == c.expected }) {
                            confirmSafe++
                        }
                        Log.i("Vosk12DTest", "CASE=${c.fileName} spoken='${c.phrase}' -> top='$top' out=$out (${latMs}ms)")
                    }
                    "CONFIRM_YES" -> {
                        val resp = SpanishChessVoiceParser.parseConfirmationResponse(board, hyps, moveNumber = 1)
                        if (resp == ConfirmationResponse.Accept) {
                            exactHits++
                            confirmSafe++
                        }
                        Log.i("Vosk12DTest", "CASE=${c.fileName} spoken='${c.phrase}' -> top='$top' resp=$resp (${latMs}ms)")
                    }
                    "DIRECT_CORR" -> {
                        val resp = SpanishChessVoiceParser.parseConfirmationResponse(board, hyps, moveNumber = 1)
                        val corr = resp as? ConfirmationResponse.DirectCorrection
                        val corrOut = corr?.outcome
                        val uci = ((corrOut as? VoiceUtteranceOutcome.MoveAttempt)?.resolution as? MoveResolution.Resolved)?.move?.toUci()
                        if (uci == c.expected) {
                            exactHits++
                            confirmSafe++
                        } else if (corrOut is VoiceUtteranceOutcome.NeedsConfirmation &&
                            corrOut.candidates.any { it.toUci() == c.expected }
                        ) {
                            confirmSafe++
                        }
                        Log.i("Vosk12DTest", "CASE=${c.fileName} spoken='${c.phrase}' -> top='$top' resp=$resp (${latMs}ms)")
                    }
                }
            }
            val avgLat = if (latencies.isNotEmpty()) latencies.average().toLong() else 0L
            Log.i("Vosk12DTest", "AUT12D_NAT_SUMMARY exact=$exactHits/${cases.size} safeOrConfirm=$confirmSafe/${cases.size} avgDecodeMs=$avgLat")
            assertTrue("Expected at least 9/12 safe or exact on natural no-a synthesized WAVs, got $confirmSafe/${cases.size}", confirmSafe >= 9)
        } finally {
            runCatching { rec.close() }
            runCatching { model.close() }
        }
    }

    private fun parseVoskAlternatives(raw: String): List<AsrHypothesis> = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val alts = root["alternatives"]?.jsonArray
        if (alts != null && alts.isNotEmpty()) {
            val parsed = alts.mapNotNull { elem ->
                val obj = elem.jsonObject
                val text = obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                val conf = obj["confidence"]?.jsonPrimitive?.floatOrNull ?: 0f
                if (text.isBlank()) null else text to conf
            }
            if (parsed.isEmpty()) return emptyList()
            val maxScore = parsed.maxOf { it.second }.toDouble()
            val weights = parsed.map { (_, sc) -> exp(((sc.toDouble() - maxScore) / 8.0).coerceIn(-20.0, 0.0)) }
            val sumW = weights.sum().coerceAtLeast(1e-9)
            parsed.mapIndexed { i, (t, _) -> AsrHypothesis(t, (weights[i] / sumW).toFloat().coerceIn(0.01f, 1f)) }
        } else {
            val text = root["text"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (text.isBlank()) emptyList() else listOf(AsrHypothesis(text, 1.0f))
        }
    }.getOrDefault(emptyList())

    private fun extractPcmFromWavBytes(bytes: ByteArray): ByteArray {
        if (bytes.size <= 44) return ByteArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var dataStart = 44
        var dataLen = bytes.size - 44
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val sz = bb.getInt(pos + 4)
            if (id == "data") {
                dataStart = pos + 8
                dataLen = minOf(sz, bytes.size - dataStart)
                break
            }
            pos += 8 + sz.coerceAtLeast(0)
        }
        return bytes.copyOfRange(dataStart, dataStart + dataLen)
    }

    private fun ensureVoskModelExtracted(ctx: android.content.Context): File {
        val assetRoot = "vosk-model-small-es"
        val outDir = File(ctx.filesDir, assetRoot)
        val expectedUuid = ctx.assets.open("$assetRoot/uuid").bufferedReader().use { it.readText().trim() }
        val existingUuid = File(outDir, "uuid")
        if (existingUuid.exists() && existingUuid.readText().trim() == expectedUuid) return outDir
        if (outDir.exists()) outDir.deleteRecursively()
        copyAssetFolder(ctx, assetRoot, outDir)
        return outDir
    }

    private fun copyAssetFolder(ctx: android.content.Context, assetPath: String, destDir: File) {
        val entries = ctx.assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output -> input.copyTo(output) }
            }
        } else {
            destDir.mkdirs()
            for (c in entries) copyAssetFolder(ctx, "$assetPath/$c", File(destDir, c))
        }
    }
}
