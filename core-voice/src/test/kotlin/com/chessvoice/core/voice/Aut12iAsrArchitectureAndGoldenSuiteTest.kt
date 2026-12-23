package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12iAsrArchitectureAndGoldenSuiteTest {

    @Test
    fun `asr engine metadata enforces MIT streaming Moonshine and keeps Vosk as default`() {
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey(null))
        assertEquals(AsrEngineId.VOSK_SMALL_ES, AsrEngineId.fromStorageKey("unknown_key"))
        assertEquals(AsrEngineId.MOONSHINE_TINY_STREAMING_ES, AsrEngineId.fromStorageKey("moonshine_tiny_streaming_es"))

        assertTrue(AsrEngineId.VOSK_SMALL_ES.isBundledInApk)
        assertTrue(AsrEngineId.VOSK_SMALL_ES.providesNativeConfidence)

        listOf(AsrEngineId.MOONSHINE_TINY_STREAMING_ES, AsrEngineId.MOONSHINE_SMALL_STREAMING_ES).forEach { id ->
            assertFalse("Modelo pesado Moonshine no debe embeberse en el APK", id.isBundledInApk)
            assertFalse("Moonshine no expone confianza nativa; no inventar scores", id.providesNativeConfidence)
            assertTrue("Solo usar pesos MIT streaming en Moonshine", id.licenseLabel.contains("MIT"))
            assertTrue(id.supportsKeyterms)
            assertTrue(id.experimental)
        }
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
    fun `evaluateDecodedCase never converts de cuatro into e cuatro and calibrates non-confidence engines`() {
        val e4Case = GoldenAudioSuite.coreEvaluationCases.first { it.id == "crit_e4" }
        val wrongD4 = AsrDecodeResult(
            engineId = AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
            rawText = "de cuatro",
            hypotheses = listOf(AsrHypothesis("de cuatro", 1.0f)),
            hasNativeConfidence = false,
            decodeLatencyMs = 85L
        )
        val wrongEval = GoldenAudioSuite.evaluateDecodedCase(e4Case, wrongD4)
        assertFalse(wrongEval.correct)
        assertTrue("Ejecutar d2d4 ante objetivo e2e4 debe marcarse como jugada incorrecta", wrongEval.wrongMoveExecuted)

        val exactE4 = AsrDecodeResult(
            engineId = AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
            rawText = "e cuatro",
            hypotheses = listOf(AsrHypothesis("e cuatro", 1.0f)),
            hasNativeConfidence = false,
            decodeLatencyMs = 64L
        )
        val exactEval = GoldenAudioSuite.evaluateDecodedCase(e4Case, exactE4)
        assertTrue(exactEval.correct)
        assertFalse(exactEval.wrongMoveExecuted)
        assertFalse(exactEval.askedRepeat)

        // Motor sin confianza nativa: palabras aisladas ("corto") deben pedir repetir por guardia anti-ruido.
        val castleCase = GoldenAudioSuite.coreEvaluationCases.first { it.id == "crit_oo" }
        val bareCorto = AsrDecodeResult(
            engineId = AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
            rawText = "corto",
            hypotheses = listOf(AsrHypothesis("corto", 1.0f)),
            hasNativeConfidence = false,
            decodeLatencyMs = 42L
        )
        val bareEval = GoldenAudioSuite.evaluateDecodedCase(castleCase, bareCorto)
        assertFalse(bareEval.correct)
        assertTrue(bareEval.askedRepeat)

        // Negativos ambientales nunca deben ejecutar jugada ni comando.
        val negCase = GoldenAudioSuite.coreEvaluationCases.first { it.id == "neg_chat1" }
        val negDecoded = AsrDecodeResult(
            engineId = AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
            rawText = "hola cómo estás hoy",
            hypotheses = listOf(AsrHypothesis("hola cómo estás hoy", 1.0f)),
            hasNativeConfidence = false,
            decodeLatencyMs = 55L
        )
        val negEval = GoldenAudioSuite.evaluateDecodedCase(negCase, negDecoded)
        assertTrue(negEval.correct)
        assertFalse(negEval.falseActivation)
    }

    @Test
    fun `trace entry log line formats all required fields without leaking audio`() {
        val entry = AsrPipelineTraceEntry(
            engineId = AsrEngineId.MOONSHINE_TINY_STREAMING_ES,
            rawText = "e cuatro",
            alternativesSummary = "e cuatro",
            hasNativeConfidence = false,
            scoreSummary = "No provista",
            normalizedText = "e cuatro",
            chessCandidates = "e2e4",
            outcomeKind = AsrPipelineOutcomeKind.EXECUTED,
            rejectionReason = "",
            captureState = "Audio real",
            screenState = "Encendida",
            decodeLatencyMs = 77L,
            totalLatencyMs = 140L
        )
        val line = entry.toLogLine()
        assertTrue(line.contains("Moonshine Tiny ES"))
        assertTrue(line.contains("crudo=\"e cuatro\""))
        assertTrue(line.contains("punt=No provista"))
        assertTrue(line.contains("dec=77ms"))
        assertTrue(line.contains("tot=140ms"))
    }
}
