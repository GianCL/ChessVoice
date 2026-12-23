package com.chessvoice.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceCommand
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import com.chessvoice.core.chess.ChessBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Validación instrumentada AUT-CHESSVOICE-12J:
 * 1. Verifica que Vosk Small ES 0.42 se extrae y carga correctamente con `repite jugada`.
 * 2. Verifica que preferencias previas con Moonshine migran limpiamente a `vosk_small_es`.
 * 3. Verifica que `ai.moonshine.voice.JNI` ya NO está empaquetado en el APK.
 */
@RunWith(AndroidJUnit4::class)
class Aut12jVoskVoiceLabInstrumentedTest {

    @Test
    fun voskOnlyWorksAndLegacyMoonshinePreferenceMigratesCleanly() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val app = ctx.applicationContext as ChessVoiceApplication

        // 1) Confirmar ausencia total de clases Moonshine en runtime
        val moonshineClassPresent = runCatching {
            Class.forName("ai.moonshine.voice.JNI")
            true
        }.getOrDefault(false)
        assertFalse("Moonshine no debe seguir empaquetado en AUT-12J", moonshineClassPresent)

        // 2) Migración segura de preferencia previa
        val tmpPrefs = File(ctx.cacheDir, "aut12j_prefs_test.json")
        try {
            val store = FileAppPreferencesStore(tmpPrefs)
            store.save(AppPreferences(selectedAsrEngineKey = "moonshine_tiny_streaming_es"))
            val reloaded = store.load()
            assertEquals("vosk_small_es", reloaded.selectedAsrEngineKey)
            assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey(reloaded.selectedAsrEngineKey))
        } finally {
            tmpPrefs.delete()
        }

        // 3) Vosk offline + gramática compacta con "repite jugada"
        val voskDir = app.controller.voiceBridge.ensureVoskModelExtractedForLab()
        assertTrue(voskDir.exists())
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue(grammar.contains("\"repite jugada\""))
        val model = Model(voskDir.absolutePath)
        val rec = Recognizer(model, 16000.0f, grammar)
        try {
            rec.setMaxAlternatives(5)
            val parsed = SpanishChessVoiceParser.parse(ChessBoard.initial(), "repite jugada")
            assertTrue(parsed is VoiceUtteranceOutcome.Command)
            assertEquals(VoiceCommand.REPEAT_LAST_MOVE, (parsed as VoiceUtteranceOutcome.Command).command)
        } finally {
            rec.close()
            model.close()
        }
    }
}
