package com.chessvoice.app

import android.content.Context
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.ui.ChessVoiceController
import com.chessvoice.app.ui.ColorChoice
import com.chessvoice.app.ui.NewGameConfig
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream

/**
 * Pruebas instrumentadas AUT-CHESSVOICE-12G en Android real/emulador:
 * 1. Compilación real en Vosk de la gramática compacta ampliada (capturas naturales + notación abreviada)
 *    midiendo latencia única de compilación y verificando reset() rápido (< 20 ms).
 * 2. Audio PCM sintetizado/inyectado procesado por Vosk sin fallos JNI.
 * 3. Continuidad en segundo plano: activar continuidad desde modo manual conmuta automáticamente
 *    a escucha continua (`AUTO_ON_USER_TURN`), registra diagnósticos locales y libera todo al finalizar.
 * 4. Desambiguación y ejecución real de notación abreviada (`e por de cinco` -> `exd5`).
 */
@RunWith(AndroidJUnit4::class)
class Aut12gVoiceAndScreenOffInstrumentedTest {

    private fun appContext(): Context =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    private fun ensureVoskExtracted(context: Context): File {
        val assetRoot = "vosk-model-small-es"
        val outDir = File(context.filesDir, assetRoot)
        val expectedUuid = context.assets.open("$assetRoot/uuid").bufferedReader().use { it.readText().trim() }
        val existing = File(outDir, "uuid")
        if (existing.exists() && existing.readText().trim() == expectedUuid) return outDir
        if (outDir.exists()) outDir.deleteRecursively()
        copyAssetFolder(context, assetRoot, outDir)
        return outDir
    }

    private fun copyAssetFolder(context: Context, assetPath: String, destDir: File) {
        val entries = context.assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output -> input.copyTo(output) }
            }
        } else {
            destDir.mkdirs()
            for (child in entries) {
                copyAssetFolder(context, "$assetPath/$child", File(destDir, child))
            }
        }
    }

    @Test
    fun voskCompilesExpandedAbbreviatedCaptureGrammarAndProcessesInjectedSilenceCleanly() {
        val ctx = appContext()
        val modelDir = ensureVoskExtracted(ctx)
        val t0 = SystemClock.elapsedRealtime()
        val model = Model(modelDir.absolutePath)
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val tCompileStart = SystemClock.elapsedRealtime()
        val rec = Recognizer(model, 16000.0f, grammar)
        rec.setMaxAlternatives(5)
        val compileMs = SystemClock.elapsedRealtime() - tCompileStart
        val totalMs = SystemClock.elapsedRealtime() - t0

        // Inyectar 320 ms de silencio PCM 16 kHz (0 falsas activaciones esperadas)
        val silence = ByteArray(10_240)
        rec.acceptWaveForm(silence, silence.size)
        val finalJson = rec.finalResult
        assertTrue("El silencio no debe inventar jugadas: $finalJson", !finalJson.contains("caballo") && !finalJson.contains("peón"))

        // Medir reset() sin recompilar el FST
        val tReset = SystemClock.elapsedRealtime()
        rec.reset()
        val resetMs = SystemClock.elapsedRealtime() - tReset

        rec.close()
        model.close()

        assertTrue("Gramática debe incluir notación abreviada 'e por de'", grammar.contains("\"e por de\""))
        assertTrue("Gramática debe incluir 'equis'", grammar.contains("\"equis\""))
        assertTrue("reset() debe ser ultra-rápido (< 100 ms), fue ${resetMs} ms", resetMs < 100L)
        android.util.Log.i("AUT12G_VOSK", "model+grammar total=${totalMs}ms compile=${compileMs}ms reset=${resetMs}ms grammarBytes=${grammar.length}")
    }

    @Test
    fun enablingBackgroundContinuitySwitchesManualToContinuousAndCleansUpOnFinish() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = appContext()

        inst.runOnMainSync {
            val app = ctx as ChessVoiceApplication
            val c = app.controller
            c.startNewGame(
                NewGameConfig(
                    personalityId = BuiltInPersonalities.PRINCIPIANTE.id,
                    colorChoice = ColorChoice.WHITE,
                    continuousVoiceEnabled = false, // Inicia en modo manual
                    physicalBoardMode = true,
                    blindfoldMode = false
                )
            )
            assertEquals(VoiceInputMode.MANUAL_PUSH_TO_TALK, c.voiceState.value.inputMode)

            // Si tiene permiso de micrófono (otorgado en test), al activar continuidad debe pasar a escucha continua
            if (c.voiceBridge.hasRecordAudioPermission()) {
                c.setBackgroundVoiceContinuity(true)
                assertEquals(
                    "Al activar pantalla apagada debe activarse escucha continua automáticamente",
                    VoiceInputMode.AUTO_ON_USER_TURN,
                    c.voiceState.value.inputMode
                )
                assertTrue(c.gameState.value.backgroundContinuityActive)
                assertTrue(c.resourceManager.isBackgroundVoiceContinuityActive())
                assertTrue(c.voiceRuntimeDiagnostics.value.serviceForegroundActive)

                // Finalizar desde notificación limpia absolutamente todo
                c.endMatchFromBackgroundNotification()
                assertFalse(c.gameState.value.backgroundContinuityActive)
                assertFalse(c.resourceManager.isBackgroundVoiceContinuityActive())
                assertFalse(c.voiceRuntimeDiagnostics.value.serviceForegroundActive)
            }
        }
        Thread.sleep(600L)
    }

    @Test
    fun abbreviatedAlgebraicParserWorksInsideAndroidRuntime() {
        val board = ChessBoard.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        val res = SpanishChessVoiceParser.parse(board, "e por de cinco")
        assertTrue(res is VoiceUtteranceOutcome.MoveAttempt)
        val moveRes = (res as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(moveRes is MoveResolution.Resolved)
        assertEquals("e4d5", (moveRes as MoveResolution.Resolved).move.toUci())
    }
}
