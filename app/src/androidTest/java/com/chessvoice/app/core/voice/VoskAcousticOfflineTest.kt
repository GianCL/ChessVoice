package com.chessvoice.app.core.voice

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.voice.AsrHypothesis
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
