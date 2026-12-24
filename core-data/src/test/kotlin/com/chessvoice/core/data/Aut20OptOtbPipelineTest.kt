package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20OptOtbPipelineTest {

    private val baseQuad = BoardQuad(
        topLeft = Point2D(40f, 30f),
        topRight = Point2D(280f, 30f),
        bottomRight = Point2D(290f, 220f),
        bottomLeft = Point2D(30f, 220f)
    )

    private val slightlyDriftedQuad = BoardQuad(
        topLeft = Point2D(42f, 31f),
        topRight = Point2D(281f, 30f),
        bottomRight = Point2D(292f, 221f),
        bottomLeft = Point2D(31f, 219f)
    )

    @Test
    fun workingResolutionDownscalesAndBuffersAlwaysClose() {
        val cfg = OtbSamplingConfig(maxWorkingWidth = 320, maxWorkingHeight = 240)
        val (w, h) = cfg.computeWorkingSize(1920, 1080)
        assertTrue("Anchura reducida esperada <= 320: $w", w <= 320)
        assertTrue("Altura reducida esperada <= 240: $h", h <= 240)

        var closed = false
        val fakeBuffer = AutoCloseable { closed = true }
        val result = runCatching {
            withTransientFrameBuffer(fakeBuffer) {
                throw IllegalStateException("fallo simulado")
            }
        }
        assertTrue(result.isFailure)
        assertTrue("El buffer siempre debe cerrarse en finally", closed)
    }

    @Test
    fun adaptiveSamplingMotionGateAndQuadReuseWorkCorrectly() {
        val controller = OtbCameraPipelineController(
            validator = { prev, next, conf -> OtbValidatedMove("e2e4", "e4", "Peón e cuatro", conf) },
            stabilizationMs = 400L,
            minConfidence = 0.65f,
            samplingConfig = OtbSamplingConfig(
                idleIntervalMs = 750L,
                activeIntervalMs = 220L,
                lumaDiffThreshold = 6.0f,
                quadReuseDriftPx = 8.0f,
                narrationCooldownMs = 1200L
            )
        )
        assertFalse(controller.persistFramesToDisk)
        controller.startCalibration()

        // Calibración inicial
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 1000L, meanLuma = 120f))

        // Frame demasiado pronto en reposo (200 ms < 750 ms) -> omitido por reposo
        val idleSkip = controller.onFrame(OtbFrameObservation(slightlyDriftedQuad, 0.90f, false, "s0", 1200L, meanLuma = 120f))
        assertTrue(idleSkip.skipped)
        assertEquals(1L, idleSkip.telemetry.framesSkippedIdle)

        // Frame tras 800 ms con cámara casi fija y luminancia estable -> reutiliza BoardQuad y puerta rápida
        val motionSkip = controller.onFrame(OtbFrameObservation(slightlyDriftedQuad, 0.90f, false, "s0", 1800L, meanLuma = 121.5f))
        assertTrue(motionSkip.skipped)
        assertEquals(1L, motionSkip.telemetry.framesSkippedMotionGate)
        assertEquals(1L, motionSkip.telemetry.quadReuses)
        assertTrue(motionSkip.telemetry.boardQuadCached)
    }

    @Test
    fun thermalCriticalLifecyclePauseAndNarrationThrottle() {
        var callCount = 0
        val controller = OtbCameraPipelineController(
            validator = { _, next, conf ->
                callCount++
                OtbValidatedMove(if (callCount == 1) "e2e4" else "e7e5", next, "Jugada", conf)
            },
            stabilizationMs = 300L,
            samplingConfig = OtbSamplingConfig(narrationCooldownMs = 1200L)
        )
        controller.startCalibration()
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 1000L))

        // Ciclo de vida: pantalla apagada
        val screenOff = controller.onFrame(
            OtbFrameObservation(
                baseQuad, 0.90f, false, "s0", 1100L,
                lifecycle = OtbLifecycleContext(screenInteractive = false)
            )
        )
        assertEquals(OtbScannerStatus.PAUSED_LIFECYCLE, screenOff.status)
        assertEquals(1L, screenOff.telemetry.framesSkippedLifecycle)

        // Térmica crítica -> pausa inmediata
        val hot = controller.onFrame(
            OtbFrameObservation(
                baseQuad, 0.90f, false, "s0", 1200L,
                lifecycle = OtbLifecycleContext(thermalLevel = OtbThermalLevel.CRITICAL)
            )
        )
        assertEquals(OtbScannerStatus.PAUSED_THERMAL, hot.status)
        assertEquals(1L, hot.telemetry.framesSkippedThermal)

        // Batería baja / ELEVATED -> intervalo throttled (1500 ms)
        val elevated = controller.onFrame(
            OtbFrameObservation(
                baseQuad, 0.90f, false, "s0", 1500L,
                lifecycle = OtbLifecycleContext(thermalLevel = OtbThermalLevel.ELEVATED, lowBattery = true)
            )
        )
        assertEquals(1500L, elevated.telemetry.activeSamplingIntervalMs)

        // Primera jugada validada narra normalmente
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "e4", 2000L))
        val firstMove = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "e4", 2400L))
        assertNotNull(firstMove.moveToNarrate)
        assertEquals(1L, firstMove.telemetry.narratedMovesCount)

        // Segunda jugada validada dentro del cooldown de 1200 ms se difiere (sin bucles TTS)
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "e5", 2600L))
        val secondMove = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "e5", 3000L))
        assertNull(secondMove.moveToNarrate)
        assertEquals(1L, secondMove.telemetry.narrationThrottledCount)

        // Cierre limpio de sesión CameraX
        val closed = controller.onCloseCameraSession()
        assertEquals(OtbScannerStatus.IDLE, closed.status)
        assertFalse(closed.telemetry.boardQuadCached)
        assertFalse(closed.telemetry.persistFramesToDisk)
    }
}
