package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut21OtbIdleAutoPauseTest {

    private val baseQuad = BoardQuad(
        topLeft = Point2D(40f, 30f),
        topRight = Point2D(280f, 30f),
        bottomRight = Point2D(290f, 220f),
        bottomLeft = Point2D(30f, 220f)
    )

    @Test
    fun defaultNinetySecondInactivityPausesAndSkipsSubsequentFrames() {
        val controller = OtbCameraPipelineController(
            validator = { _, _, _ -> null },
            samplingConfig = OtbSamplingConfig()
        )
        assertEquals(90_000L, OtbSamplingConfig.DEFAULT_IDLE_AUTO_PAUSE_MS)
        assertEquals(90_000L, controller.idleAutoPauseMs())

        controller.startCalibration()
        val initRes = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 1_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, initRes.status)

        // Antes de 90 s sigue observando
        val stillActive = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 85_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, stillActive.status)

        // A los 90 s exactos sin cambios -> PAUSED_IDLE
        val paused = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 91_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.PAUSED_IDLE, paused.status)
        assertTrue(paused.skipped)
        assertEquals("Inactividad prolongada", paused.telemetry.lastPauseReason)

        // Frames posteriores siguen omitidos hasta reanudar manualmente
        val after = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 95_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.PAUSED_IDLE, after.status)
        assertTrue(after.skipped)

        // Reanudar manualmente limpia el estado y vuelve a calibrar
        val resumed = controller.startCalibration()
        assertEquals(OtbScannerStatus.CALIBRATING_CORNERS, resumed.status)
        val reobs = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 100_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, reobs.status)
        assertFalse(reobs.skipped)
    }

    @Test
    fun activityHandOcclusionAndTimeoutUpdatePreventPrematurePause() {
        val controller = OtbCameraPipelineController(
            validator = { _, _, _ -> null },
            samplingConfig = OtbSamplingConfig(idleAutoPauseMs = 60_000L)
        )
        controller.startCalibration()
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 1_000L, meanLuma = 120f))

        // Actividad manual en t=40 s reinicia el reloj
        controller.noteUserActivity(40_000L)
        val activeAt70 = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 70_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, activeAt70.status)

        // Mano en t=90 s también reinicia el reloj
        controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, true, "s0", 90_000L, meanLuma = 120f))
        val afterHand = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 140_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, afterHand.status)

        // Desactivar auto-pausa en caliente (0L) impide el apagado
        controller.updateIdleAutoPauseMs(0L)
        val disabled = controller.onFrame(OtbFrameObservation(baseQuad, 0.90f, false, "s0", 500_000L, meanLuma = 120f))
        assertEquals(OtbScannerStatus.OBSERVING, disabled.status)
    }
}
