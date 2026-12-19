package com.chessvoice.app

import com.chessvoice.app.core.voice.ReinaReadyVoiceSynthesizer
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.data.ActiveSessionSnapshot
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.data.FileUserTrainingStatsStore
import com.chessvoice.core.data.TrainingModality
import com.chessvoice.core.data.UserTrainingStats
import com.chessvoice.core.voice.ChessVoiceSynthesizer
import com.chessvoice.core.voice.ReinaVoiceReadinessSpec
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.VoiceCalibrationPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12VoiceArchitectureTest {

    private class FakeTtsSynthesizer(
        override val backendId: String,
        override val displayName: String,
        override val isOfflineAvailable: Boolean = true,
        override val isReady: Boolean = true,
        override val supportsNeuralVoice: Boolean = false
    ) : ChessVoiceSynthesizer {
        val spoken = mutableListOf<Pair<String, Boolean>>() // (text, flushQueue)
        var stopped = false

        override val availableSpanishVoices: List<String> = listOf("es-419-local")

        override fun configure(
            speechRate: Float,
            pitch: Float,
            preferredVoiceName: String?,
            preferredLocaleTag: String
        ) = Unit

        override fun speak(
            text: String,
            flushQueue: Boolean,
            onUtteranceStarted: () -> Unit,
            onUtteranceFinished: () -> Unit
        ): Boolean {
            spoken.add(text to flushQueue)
            onUtteranceStarted()
            onUtteranceFinished()
            return true
        }

        override fun stop() {
            stopped = true
        }

        override fun shutdown() = Unit
    }

    @Test
    fun `reina ready synthesizer falls back to android tts cleanly until optional neural pack is installed`() {
        val androidTts = FakeTtsSynthesizer("android-system-tts", "TTS local Android")
        val composite = ReinaReadyVoiceSynthesizer(fallbackSynthesizer = androidTts)

        assertFalse(composite.isReinaPackActive)
        assertFalse(composite.supportsNeuralVoice)
        assertEquals("android-system-tts", composite.backendId)
        assertEquals("Reina", ReinaVoiceReadinessSpec.ASSISTANT_COMMERCIAL_NAME)
        assertEquals("Sarah", ReinaVoiceReadinessSpec.TARGET_VOICE_PRESET)

        // Confirmación dual: primero jugada del usuario (flushQueue = true), luego respuesta del rival (flushQueue = false -> QUEUE_ADD)
        composite.speak("Has jugado caballo a efe tres.", flushQueue = true)
        composite.speak("Mi respuesta es caballo a ce seis.", flushQueue = false)
        assertEquals(2, androidTts.spoken.size)
        assertEquals("Has jugado caballo a efe tres." to true, androidTts.spoken[0])
        assertEquals("Mi respuesta es caballo a ce seis." to false, androidTts.spoken[1])

        // Al conectar un proveedor neural opcional en el futuro, toma prioridad manteniendo respaldo
        val fakeReina = FakeTtsSynthesizer(
            backendId = "supertonic3_reina_sarah",
            displayName = "Supertonic 3 · Sarah",
            supportsNeuralVoice = true
        )
        composite.attachNeuralSynthesizer(fakeReina)
        assertTrue(composite.isReinaPackActive)
        assertTrue(composite.supportsNeuralVoice)
        assertEquals("supertonic3_reina_sarah", composite.backendId)
        composite.speak("Enroque corto.", flushQueue = true)
        assertEquals(1, fakeReina.spoken.size)
    }

    @Test
    fun `training stats persist separated chess errors, recognition errors and blindfold duration`() {
        val tempFile = File.createTempFile("aut12_stats", ".json")
        tempFile.deleteOnExit()
        try {
            val store = FileUserTrainingStatsStore(tempFile)
            val saved = UserTrainingStats(
                voiceUtterancesTotal = 20,
                voiceUtterancesRecognized = 16,
                voiceChessErrors = 3,
                voiceRecognitionErrors = 1,
                physicalBoardTrainingMs = 120_000L,
                blindfoldTrainingMs = 300_000L
            )
            store.save(saved)
            val loaded = store.load()
            assertEquals(20, loaded.voiceUtterancesTotal)
            assertEquals(16, loaded.voiceUtterancesRecognized)
            assertEquals(3, loaded.voiceChessErrors)
            assertEquals(1, loaded.voiceRecognitionErrors)
            assertEquals(300_000L, loaded.blindfoldTrainingMs)
            assertEquals(80, loaded.voiceAccuracyPercent)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `blindfold modality is cleanly separated from digital and physical board modalities`() {
        val digital = ActiveSessionSnapshot(modality = TrainingModality.DIGITAL_BOARD)
        val physical = ActiveSessionSnapshot(modality = TrainingModality.PHYSICAL_BOARD_VOICE)
        val blindfold = ActiveSessionSnapshot(modality = TrainingModality.BLINDFOLD_VOICE)

        assertTrue(digital.modality != physical.modality)
        assertTrue(physical.modality != blindfold.modality)
        assertTrue(digital.modality != blindfold.modality)
    }

    @Test
    fun `digital board voice announcements are disabled by default and persist when enabled`() {
        val defaultPrefs = AppPreferences()
        assertFalse(defaultPrefs.digitalBoardVoiceAnnouncements)
        assertTrue(defaultPrefs.ttsEnabled)

        val tempFile = File.createTempFile("aut12b_prefs", ".json")
        tempFile.deleteOnExit()
        try {
            val store = FileAppPreferencesStore(tempFile)
            store.save(defaultPrefs.copy(digitalBoardVoiceAnnouncements = true))
            val reloaded = store.load()
            assertTrue(reloaded.digitalBoardVoiceAnnouncements)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `full 64-square vosk grammar includes illegal squares and confusion probes to prevent forced substitution`() {
        val initial = ChessBoard.initial()
        val grammar = SpanishChessGrammar.buildVoskGrammarJson(initial, includeConfirmationPhrases = true)

        // Casillas ilegales en jugada 1 DEBEN existir en el vocabulario FST para no forzar sustituciones silenciosas
        assertTrue(grammar.contains("\"e cinco\""))
        assertTrue(grammar.contains("\"hache cinco\""))
        assertTrue(grammar.contains("\"a seis\""))
        assertTrue(grammar.contains("\"ge ocho\""))
        // Sondas fonéticas críticas
        assertTrue(grammar.contains("\"a ce tres\""))
        assertTrue(grammar.contains("\"ese cuatro\""))
        assertTrue(grammar.contains("\"jota tres\""))
        assertTrue(grammar.contains("\"[unk]\""))

        // 10 muestras de calibración voluntaria
        assertEquals(10, VoiceCalibrationPrompts.items.size)
        assertTrue(VoiceCalibrationPrompts.items.any { it.expectedUciOrCommand == "h2h3" })
        assertTrue(VoiceCalibrationPrompts.items.any { it.expectedUciOrCommand == "c2c3" })

        // AUT-CHESSVOICE-12C: gramática estática compacta reutilizable (caché 0 allocaciones)
        val compact1 = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val compact2 = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue("Compact runtime grammar must be cached", compact1 === compact2)
        assertTrue("Compact grammar must be smaller than per-board grammar", compact1.length < grammar.length)
        assertTrue(compact1.contains("\"hache tres\""))
        assertTrue(compact1.contains("\"a ce tres\""))
        assertTrue(compact1.contains("\"e cinco\""))
        assertTrue(compact1.contains("\"retrocede la jugada\""))
        assertTrue(compact1.contains("\"[unk]\""))
    }
}
