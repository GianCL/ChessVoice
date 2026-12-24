package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20QaCampoTest {

    @Test
    fun lightingHeuristicsSeparateDarkRoomFromSuddenHandOcclusion() {
        // Cuarto oscuro constante -> baja confianza, NO falsa oclusión por mano
        val (darkConf, darkOcc) = OtbLightingHeuristics.evaluate(meanLuma = 16f, stdDev = 8f, previousMeanLuma = 18f)
        assertTrue(darkConf < 0.65f)
        assertFalse(darkOcc)

        // Caída brusca de luminancia (mano cruzando frente al tablero) -> oclusión detectada
        val (_, dropOcc) = OtbLightingHeuristics.evaluate(meanLuma = 70f, stdDev = 25f, previousMeanLuma = 128f)
        assertTrue(dropOcc)

        // Buena luz con buen contraste -> alta confianza y sin oclusión
        val (goodConf, goodOcc) = OtbLightingHeuristics.evaluate(meanLuma = 135f, stdDev = 45f, previousMeanLuma = 134f)
        assertTrue(goodConf >= 0.65f)
        assertFalse(goodOcc)
    }

    @Test
    fun compactQaTelemetryReportContainsAllRequiredCounters() {
        val snap = OtbTelemetrySnapshot(
            framesEvaluated = 12L,
            framesSkippedIdle = 5L,
            framesSkippedMotionGate = 8L,
            framesSkippedThermal = 2L,
            framesSkippedLifecycle = 1L,
            quadReuses = 7L,
            lastPauseReason = "Vista de cámara inactiva",
            boardQuadCached = true,
            activeSamplingIntervalMs = 750L,
            narratedMovesCount = 0L,
            narrationThrottledCount = 0L,
            persistFramesToDisk = false
        )
        val report = snap.toCompactQaReport(OtbScannerStatus.PAUSED_LIFECYCLE)
        assertTrue(report.contains("status=PAUSED_LIFECYCLE"))
        assertTrue(report.contains("eval=12"))
        assertTrue(report.contains("quadReuses=7"))
        assertTrue(report.contains("motionSkip=8"))
        assertTrue(report.contains("thermalSkip=2"))
        assertTrue(report.contains("lifeSkip=1"))
        assertTrue(report.contains("intervalMs=750"))
        assertTrue(report.contains("disk=false"))
    }
}
