package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12qCalibrationFlowTest {

    @Test
    fun `guided calibration has exactly 6 pieces and 8 letters times 2 reps with zero composite moves`() {
        val items = VoiceCalibrationProfile.buildGuidedCalibrationItems()
        assertEquals("6 piezas + 8 letras × 2 repeticiones = 28 pasos", 28, items.size)

        // Primeros 12 pasos: exclusivamente las 6 piezas (peón, caballo, alfil, torre, dama, rey) × 2
        val pieceExpected = listOf("PEON", "CABALLO", "ALFIL", "TORRE", "DAMA", "REY")
        val pieceSlice = items.take(12)
        assertEquals(
            pieceExpected.flatMap { listOf(it, it) },
            pieceSlice.map { it.expectedUciOrCommand }
        )
        assertTrue(pieceSlice.all { it.focusArea.startsWith("Pieza") })
        assertTrue(pieceSlice.any { it.promptPhrase == "TORRE" })

        // Últimos 16 pasos: exclusivamente las 8 letras (a..hache) × 2
        val letterExpected = listOf("A", "BE", "CE", "DE", "E", "EFE", "GE", "HACHE")
        val letterSlice = items.drop(12)
        assertEquals(
            letterExpected.flatMap { listOf(it, it) },
            letterSlice.map { it.expectedUciOrCommand }
        )
        assertTrue(letterSlice.all { it.focusArea.startsWith("Letra") })
        assertTrue(letterSlice.any { it.promptPhrase.contains("G") && it.promptPhrase.contains("ge") })

        // 0 jugadas compuestas (sin números ni casillas de 2 tokens en expectedUciOrCommand)
        assertTrue(items.none { it.expectedUciOrCommand.any { ch -> ch.isDigit() } })
        assertFalse(items.any { it.promptPhrase.contains("cuatro") || it.promptPhrase.contains("tres") })
    }

    @Test
    fun `isolated calibration grammar contains all pieces letters and ge variants`() {
        val grammar = SpanishChessGrammar.buildIsolatedCalibrationGrammarJson()
        listOf(
            "\"peón\"", "\"caballo\"", "\"alfil\"", "\"torre\"", "\"dama\"", "\"rey\"",
            "\"a\"", "\"be\"", "\"ce\"", "\"de\"", "\"e\"", "\"efe\"", "\"ge\"", "\"je\"",
            "\"hache\"", "\"ache\"", "\"che\"", "\"[unk]\""
        ).forEach { token ->
            assertTrue("Falta token en gramática aislada de calibración: $token", grammar.contains(token))
        }
        assertTrue("Gramática aislada debe ser < 512 B", grammar.toByteArray(Charsets.UTF_8).size < 512)
    }

    @Test
    fun `calibrating ge with ce and je saves personal alias cleanly without blocking`() {
        val profile = VoiceCalibrationProfile.buildFromObservations(
            listOf(
                CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.52f), AsrHypothesis("je", 0.30f)), -39f),
                CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.48f), AsrHypothesis("ge", 0.35f)), -37f)
            )
        )
        assertTrue(profile.isCalibrated)
        assertEquals("ge", profile.resolveConfusableFileAlias("ce"))
        assertEquals(2, profile.completedSamples)
    }
}
