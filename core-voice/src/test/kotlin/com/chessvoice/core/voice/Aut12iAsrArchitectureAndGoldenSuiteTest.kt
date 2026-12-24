package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12iAsrArchitectureAndGoldenSuiteTest {

    @Test
    fun `asr engine metadata keeps only Vosk Small ES and migrates legacy keys cleanly`() {
        assertEquals(listOf(AsrEngineId.VOSK_SMALL_ES), AsrEngineId.entries)
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey(null))
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey("unknown_key"))
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey("moonshine_tiny_streaming_es"))
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey("moonshine_small_streaming_es"))
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey("android_on_device"))

        assertTrue(AsrEngineId.VOSK_SMALL_ES.isBundledInApk)
        assertTrue(AsrEngineId.VOSK_SMALL_ES.providesNativeConfidence)
        assertTrue(AsrEngineId.VOSK_SMALL_ES.supportsGrammar)
    }

    @Test
    fun `golden audio suite covers critical phrases, all 64 squares, and separates splits`() {
        val core = GoldenAudioSuite.coreEvaluationCases
        val spoken = core.map { it.spokenText.lowercase() }.toSet()
        listOf(
            "e tres", "e cuatro", "e cinco", "de cuatro", "peón e cuatro",
            "caballo efe tres", "alfil ce cuatro", "dama hache cinco",
            "peón por peón", "caballo por peón", "enroque corto", "enroque largo",
            "retrocede", "nueva partida", "repite jugada", "ver posición",
            "ocultar posición", "pausa", "continuar"
        ).forEach { required ->
            assertTrue("Falta caso prioritario: $required", required in spoken)
        }

        val coords = GoldenAudioSuite.all64CoordinateCases
        assertEquals(64, coords.size)
        assertEquals(64, coords.map { it.id }.toSet().size)
        assertTrue(coords.any { it.split == GoldenAudioSplit.CALIBRATION })
        assertTrue(coords.any { it.split == GoldenAudioSplit.EVALUATION })
        assertEquals(8, coords.count { it.category == "coord_letra_e" })
    }

    @Test
    fun `evaluateDecodedCase never converts de cuatro into e cuatro and rejects ambient negatives`() {
        val e4Case = GoldenAudioSuite.coreEvaluationCases.first { it.id == "crit_e4" }
        val wrongD4 = AsrDecodeResult(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            rawText = "de cuatro",
            hypotheses = listOf(AsrHypothesis("de cuatro", 1.0f)),
            hasNativeConfidence = true,
            decodeLatencyMs = 6L
        )
        val wrongEval = GoldenAudioSuite.evaluateDecodedCase(e4Case, wrongD4)
        assertFalse(wrongEval.correct)
        assertTrue("Ejecutar d2d4 ante objetivo e2e4 debe marcarse como jugada incorrecta", wrongEval.wrongMoveExecuted)

        val exactE4 = AsrDecodeResult(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            rawText = "e cuatro",
            hypotheses = listOf(AsrHypothesis("e cuatro", 1.0f)),
            hasNativeConfidence = true,
            decodeLatencyMs = 9L
        )
        val exactEval = GoldenAudioSuite.evaluateDecodedCase(e4Case, exactE4)
        assertTrue(exactEval.correct)
        assertFalse(exactEval.wrongMoveExecuted)
        assertFalse(exactEval.askedRepeat)

        val negCase = GoldenAudioSuite.coreEvaluationCases.first { it.id == "neg_chat1" }
        val negDecoded = AsrDecodeResult(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            rawText = "hola cómo estás hoy",
            hypotheses = listOf(AsrHypothesis("hola cómo estás hoy", 0.9f)),
            hasNativeConfidence = true,
            decodeLatencyMs = 11L
        )
        val negEval = GoldenAudioSuite.evaluateDecodedCase(negCase, negDecoded)
        assertTrue(negEval.correct)
        assertFalse(negEval.falseActivation)
    }

    @Test
    fun `trace entry log line formats all required fields without leaking audio`() {
        val entry = AsrPipelineTraceEntry(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            rawText = "de cuatro",
            alternativesSummary = "de cuatro",
            hasNativeConfidence = true,
            scoreSummary = "\"de cuatro\"=1.00",
            normalizedText = "de cuatro",
            chessCandidates = "d2d4",
            outcomeKind = AsrPipelineOutcomeKind.EXECUTED,
            rejectionReason = "",
            captureState = "Audio real",
            screenState = "Encendida",
            decodeLatencyMs = 6L,
            totalLatencyMs = 6L
        )
        val line = entry.toLogLine()
        assertTrue(line.contains("Vosk ES"))
        assertTrue(line.contains("crudo=\"de cuatro\""))
        assertTrue(line.contains("dec=6ms"))
        assertTrue(line.contains("tot=6ms"))
    }
}
