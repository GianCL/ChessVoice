package com.chessvoice.core.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20OtbCameraArchitectureTest {

    private val sampleQuad = BoardQuad(
        topLeft = Point2D(100f, 120f),
        topRight = Point2D(900f, 120f),
        bottomRight = Point2D(980f, 920f),
        bottomLeft = Point2D(20f, 920f)
    )

    @Test
    fun boardQuadValidatesConvexityAndProjectsAll64Cells() {
        assertTrue(sampleQuad.isValidQuad())
        val degenerate = BoardQuad(Point2D(0f, 0f), Point2D(10f, 0f), Point2D(20f, 0f), Point2D(30f, 0f))
        assertFalse(degenerate.isValidQuad())

        val cells = sampleQuad.allCellCenters()
        assertEquals(64, cells.size)
        val a8 = sampleQuad.projectCellCenter(0, 7)
        val h1 = sampleQuad.projectCellCenter(7, 0)
        assertTrue("a8 debe estar arriba-izquierda", a8.x < h1.x && a8.y < h1.y)
    }

    @Test
    fun pipelinePausesOnOcclusionLowConfidenceAndValidatesMoveBeforeNarration() {
        val validator = OtbMoveValidator { prev, next, conf ->
            if (prev == "start" && next == "after_e4") {
                OtbValidatedMove(uci = "e2e4", san = "e4", spokenSpanish = "Peón e cuatro", confidence = conf)
            } else {
                null
            }
        }
        val controller = OtbCameraPipelineController(validator = validator, stabilizationMs = 500L, minConfidence = 0.65f)
        assertFalse("Por defecto nunca debe guardar fotos a disco", controller.persistFramesToDisk)

        assertEquals(OtbScannerStatus.CALIBRATING_CORNERS, controller.startCalibration().status)

        // Calibración inicial
        val initRes = controller.onFrame(OtbFrameObservation(sampleQuad, 0.90f, false, "start", 1000L))
        assertEquals(OtbScannerStatus.OBSERVING, initRes.status)
        assertNull(initRes.moveToNarrate)

        // Oclusión por mano -> pausa inmediata
        val occRes = controller.onFrame(OtbFrameObservation(sampleQuad, 0.90f, true, "after_e4", 1100L))
        assertEquals(OtbScannerStatus.PAUSED_OCCLUSION, occRes.status)
        assertNull(occRes.moveToNarrate)

        // Confianza baja -> pausa
        val lowRes = controller.onFrame(OtbFrameObservation(sampleQuad, 0.40f, false, "after_e4", 1200L))
        assertEquals(OtbScannerStatus.PAUSED_LOW_CONFIDENCE, lowRes.status)
        assertNull(lowRes.moveToNarrate)

        // Estabilización < 500 ms no narra
        assertNull(controller.onFrame(OtbFrameObservation(sampleQuad, 0.88f, false, "after_e4", 1300L)).moveToNarrate)
        assertNull(controller.onFrame(OtbFrameObservation(sampleQuad, 0.88f, false, "after_e4", 1700L)).moveToNarrate)

        // Estabilización >= 500 ms valida e informa jugada legal para Reina
        val confirmed = controller.onFrame(OtbFrameObservation(sampleQuad, 0.88f, false, "after_e4", 1850L))
        assertNotNull(confirmed.moveToNarrate)
        assertEquals("e2e4", confirmed.moveToNarrate!!.uci)
        assertEquals("Peón e cuatro", confirmed.moveToNarrate!!.spokenSpanish)

        // Transición ilegal es bloqueada por el validador
        controller.onFrame(OtbFrameObservation(sampleQuad, 0.90f, false, "illegal_state", 2000L))
        val illegalRes = controller.onFrame(OtbFrameObservation(sampleQuad, 0.90f, false, "illegal_state", 2600L))
        assertNull(illegalRes.moveToNarrate)
        assertEquals(OtbScannerStatus.PAUSED_LOW_CONFIDENCE, illegalRes.status)
    }

    @Test
    fun legacyPreferencesWithRemovedScreenScannerPrefsStillDeserializeSafely() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"schemaVersion":5,"themeMode":"DARK","screenScannerPrefs":{"narrationMode":"BRIEF","speechSpeed":1.2}}"""
        val prefs = json.decodeFromString<AppPreferences>(legacyJson)
        assertEquals(5, prefs.schemaVersion)
        assertEquals(AppThemeMode.DARK, prefs.themeMode)
    }
}
