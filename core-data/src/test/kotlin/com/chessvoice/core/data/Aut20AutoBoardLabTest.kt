package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20AutoBoardLabTest {

    private fun sampleQuad(offset: Float = 0f): BoardQuad = BoardQuad(
        topLeft = Point2D(0.12f + offset, 0.16f + offset),
        topRight = Point2D(0.88f + offset, 0.16f + offset),
        bottomRight = Point2D(0.90f + offset, 0.82f + offset),
        bottomLeft = Point2D(0.10f + offset, 0.82f + offset)
    )

    private fun makeCheckerboardLuma(width: Int, height: Int): ByteArray {
        val data = ByteArray(width * height)
        val bx0 = (width * 0.15f).toInt()
        val bx1 = (width * 0.85f).toInt()
        val by0 = (height * 0.15f).toInt()
        val by1 = (height * 0.85f).toInt()
        val sqW = ((bx1 - bx0) / 8f).coerceAtLeast(1f)
        val sqH = ((by1 - by0) / 8f).coerceAtLeast(1f)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val inside = x in bx0..bx1 && y in by0..by1
                val v = if (inside) {
                    val fx = ((x - bx0) / sqW).toInt()
                    val fy = ((y - by0) / sqH).toInt()
                    if ((fx + fy) % 2 == 0) 215 else 35
                } else {
                    120
                }
                data[y * width + x] = v.toByte()
            }
        }
        return data
    }

    @Test
    fun requiresConsistentFramesBeforeLockingAndIgnoresSmallJitter() {
        val detector = OtbAutoBoardDetector(OtbAutoBoardConfig(requiredStableFrames = 4))
        assertEquals(OtbBoardCalibrationState.SEARCHING, detector.state)

        // 3 frames consistentes -> sigue SEARCHING
        repeat(3) { i ->
            val snap = detector.updateFromCandidate(sampleQuad(offset = i * 0.004f), confidence = 0.85f, handOccluded = false)
            assertEquals(OtbBoardCalibrationState.SEARCHING, snap.state)
            assertEquals(0L, snap.autoBoardLocks)
        }

        // 4.º frame consistente -> AUTO_LOCKED
        val locked = detector.updateFromCandidate(sampleQuad(offset = 0.008f), confidence = 0.88f, handOccluded = false)
        assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, locked.state)
        assertEquals(1L, locked.autoBoardLocks)
        assertNotNull(locked.quad)

        // Pequeña vibración dentro de umbral -> mantiene lock sin resetear
        val steady = detector.updateFromCandidate(sampleQuad(offset = 0.02f), confidence = 0.85f, handOccluded = false)
        assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, steady.state)
        assertEquals(0L, steady.autoBoardResets)
    }

    @Test
    fun driftAndProlongedOcclusionResetToSearchingWithoutClearingPgn() {
        val recorder = OtbPgnRecorder()
        assertNotNull(recorder.recordUci("e2e4"))
        assertEquals(1, recorder.moveCount())

        val detector = OtbAutoBoardDetector(
            OtbAutoBoardConfig(requiredStableFrames = 3, maxOcclusionFramesBeforeReset = 3, driftResetFrames = 2)
        )
        repeat(3) {
            detector.updateFromCandidate(sampleQuad(0f), confidence = 0.9f, handOccluded = false)
        }
        assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, detector.state)

        // Deriva grande en 2 frames seguidos -> vuelve a SEARCHING, PGN intacto
        detector.updateFromCandidate(sampleQuad(0.14f), confidence = 0.9f, handOccluded = false)
        val afterDrift = detector.updateFromCandidate(sampleQuad(0.14f), confidence = 0.9f, handOccluded = false)
        assertEquals(OtbBoardCalibrationState.SEARCHING, afterDrift.state)
        assertEquals(1L, afterDrift.autoBoardResets)
        assertEquals(1, recorder.moveCount())

        // Re-lock y oclusión prolongada -> vuelve a SEARCHING sin borrar PGN
        repeat(3) {
            detector.updateFromCandidate(sampleQuad(0.0f), confidence = 0.9f, handOccluded = false)
        }
        assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, detector.state)
        repeat(3) {
            detector.updateFromCandidate(null, confidence = 0f, handOccluded = true)
        }
        assertEquals(OtbBoardCalibrationState.SEARCHING, detector.state)
        assertEquals(2L, detector.autoBoardResets)
        assertEquals(1, recorder.moveCount())
    }

    @Test
    fun manualOverrideBlocksAutoUpdatesUntilReset() {
        val detector = OtbAutoBoardDetector(OtbAutoBoardConfig(requiredStableFrames = 3))
        val manual = sampleQuad(0.03f)
        val snap = detector.setManualOverride(manual)
        assertEquals(OtbBoardCalibrationState.MANUAL_OVERRIDE, snap.state)

        // Frames entrantes no sobrescriben ajuste manual
        repeat(5) {
            val s = detector.updateFromCandidate(sampleQuad(0.10f), confidence = 0.95f, handOccluded = false)
            assertEquals(OtbBoardCalibrationState.MANUAL_OVERRIDE, s.state)
            assertEquals(manual, s.quad)
        }

        // Restablecer para auto-búsqueda -> SEARCHING
        val reset = detector.resetForAutoSearch()
        assertEquals(OtbBoardCalibrationState.SEARCHING, reset.state)
        assertEquals(1L, reset.autoBoardResets)
    }

    @Test
    fun lumaDetectorFindsCheckerboardAndRejectsFlatImage() {
        val detector = OtbAutoBoardDetector()
        val flat = ByteArray(64 * 48) { 120.toByte() }
        val (flatQuad, flatConf) = detector.detectNormalizedQuadFromLuma(flat, 64, 48)
        assertNull(flatQuad)
        assertTrue(flatConf < 0.5f)

        val checker = makeCheckerboardLuma(64, 48)
        val (foundQuad, foundConf) = detector.detectNormalizedQuadFromLuma(checker, 64, 48)
        assertNotNull(foundQuad)
        assertTrue(foundQuad!!.isValidQuad(minArea = 0.05f))
        assertTrue(foundConf >= 0.55f)
    }

    @Test
    fun undoCancelsPendingLichessPushAndUpdatesVoiceUiStateAndBoard() {
        var nowMs = 1_000L
        val recorder = OtbPgnRecorder()
        val broadcaster = OtbLichessBroadcaster(timeProviderMs = { nowMs }).apply {
            updateConfig(OtbBroadcastConfig(mode = OtbBroadcastMode.DRY_RUN, minPushIntervalMs = 2000L))
        }
        val voiceGate = OtbVoiceCooldownGate(cooldownMs = 1200L, timeProviderMs = { nowMs })

        // Voz apagada -> SILENCIO
        assertEquals(OtbVoiceUiState.SILENCE, voiceGate.uiState(voiceEnabled = false))
        // Voz encendida sin usar -> LISTA
        assertEquals(OtbVoiceUiState.READY, voiceGate.uiState(voiceEnabled = true))

        // Confirmar jugada 1: tablero se actualiza antes de exportar PGN y voz pasa a COOLDOWN
        val c1 = recorder.validateCandidateUci("e2e4")!!
        assertNotNull(recorder.recordValidatedMove(c1))
        assertEquals("e4", recorder.lastSan())
        assertEquals("e2e4", recorder.lastMove()?.toUci())
        assertTrue(voiceGate.tryAcquire())
        assertEquals(OtbVoiceUiState.COOLDOWN, voiceGate.uiState(voiceEnabled = true))
        val p1 = broadcaster.enqueueAndPush(recorder.exportPgn(), recorder.moveCount())
        assertTrue(p1.ok)
        assertEquals(1L, broadcaster.pushCount)

        // Jugada 2 rápida -> push queda en cola por throttle
        nowMs += 300L
        val c2 = recorder.validateCandidateUci("e7e5")!!
        assertNotNull(recorder.recordValidatedMove(c2))
        val p2 = broadcaster.enqueueAndPush(recorder.exportPgn(), recorder.moveCount())
        assertTrue(p2.throttled)
        assertEquals(1, broadcaster.pendingQueueSize())

        // Deshacer revierte tablero y PGN y cancela el push pendiente
        assertNotNull(recorder.undoLastMove())
        val canceled = broadcaster.cancelPendingPush("Push cancelado por Deshacer")
        assertEquals(1, canceled)
        assertEquals(0, broadcaster.pendingQueueSize())
        assertEquals(1, recorder.moveCount())
        assertEquals("e4", recorder.lastSan())
        assertEquals("e2e4", recorder.lastMove()?.toUci())
        assertTrue(broadcaster.lastStatus.contains("cancelado"))

        // Al pasar el cooldown de 1200 ms -> voz vuelve a LISTA
        nowMs += 1000L
        assertEquals(OtbVoiceUiState.READY, voiceGate.uiState(voiceEnabled = true))

        val report = OtbTelemetrySnapshot(
            calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
            autoBoardLocks = 1L,
            autoBoardResets = 0L,
            lastAppliedMoveLabel = "e4 · Peón e cuatro.",
            voiceUiState = voiceGate.uiState(voiceEnabled = true),
            pgnMovesCount = recorder.moveCount(),
            broadcastMode = broadcaster.config.mode,
            broadcastPushCount = broadcaster.pushCount
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(report.contains("calib=AUTO_LOCKED"))
        assertTrue(report.contains("locks=1"))
        assertTrue(report.contains("voice=LISTA"))
        assertTrue(report.contains("lastMove=e4"))
        assertFalse(report.contains("disk=true"))
    }

    @Test
    fun trimsLateralExcessRejectsWideOverflowAndMapsFillCenterAspect() {
        val detector = OtbAutoBoardDetector()

        // Tablero centrado (22%..78%) con ruido suave en los márgenes laterales
        val w = 64
        val h = 48
        val data = ByteArray(w * h)
        val bx0 = (w * 0.22f).toInt()
        val bx1 = (w * 0.78f).toInt()
        val by0 = (h * 0.18f).toInt()
        val by1 = (h * 0.82f).toInt()
        val sqW = ((bx1 - bx0) / 8f).coerceAtLeast(1f)
        val sqH = ((by1 - by0) / 8f).coerceAtLeast(1f)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val inside = x in bx0..bx1 && y in by0..by1
                val v = if (inside) {
                    val fx = ((x - bx0) / sqW).toInt()
                    val fy = ((y - by0) / sqH).toInt()
                    if ((fx + fy) % 2 == 0) 225 else 25
                } else {
                    // Ruido leve de mesa/fondo en los costados
                    if (x % 3 == 0) 138 else 118
                }
                data[y * w + x] = v.toByte()
            }
        }
        val (trimmed, conf) = detector.detectNormalizedQuadFromLuma(data, w, h)
        assertNotNull(trimmed)
        assertTrue(conf >= 0.55f)
        assertTrue("El borde izquierdo debe recortarse (${trimmed!!.topLeft.x})", trimmed.topLeft.x >= 0.14f)
        assertTrue("El borde derecho debe recortarse (${trimmed.topRight.x})", trimmed.topRight.x <= 0.86f)
        assertFalse(OtbAutoBoardDetector.isOverflowingBothSides(trimmed))

        // Rechazar caja demasiado ancha que invade ambos costados
        val wideOverflow = BoardQuad(
            topLeft = Point2D(0.02f, 0.20f),
            topRight = Point2D(0.98f, 0.20f),
            bottomRight = Point2D(0.98f, 0.80f),
            bottomLeft = Point2D(0.02f, 0.80f)
        )
        assertTrue(OtbAutoBoardDetector.isOverflowingBothSides(wideOverflow))
        val rejected = detector.updateFromCandidate(wideOverflow, confidence = 0.9f, handOccluded = false, viewWidth = 1080, viewHeight = 720)
        assertEquals(OtbBoardCalibrationState.SEARCHING, rejected.state)
        assertEquals(0L, rejected.autoBoardLocks)

        // Proyección FILL_CENTER: buffer 4:3 (480x640) mostrado en vista más ancha (640x480)
        val mapped = OtbAutoBoardDetector.mapBufferToPreviewNormalized(
            quad = BoardQuad(
                topLeft = Point2D(0.25f, 0.25f),
                topRight = Point2D(0.75f, 0.25f),
                bottomRight = Point2D(0.75f, 0.75f),
                bottomLeft = Point2D(0.25f, 0.75f)
            ),
            bufferWidth = 640,
            bufferHeight = 480,
            viewWidth = 480,
            viewHeight = 480
        )
        // Al recortar izquierda/derecha de 640x480 en 480x480, el ancho visible se expande proporcionalmente
        assertTrue(mapped.topLeft.x < 0.25f)
        assertTrue(mapped.topRight.x > 0.75f)
        assertEquals(0.25f, mapped.topLeft.y, 0.001f)
    }

    @Test
    fun hysteresisPreventsLockResetThrashingOnBriefDrift() {
        val detector = OtbAutoBoardDetector()
        repeat(4) {
            detector.updateFromCandidate(sampleQuad(0f), confidence = 0.9f, handOccluded = false, viewWidth = 1080, viewHeight = 810)
        }
        assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, detector.state)
        assertEquals(1L, detector.autoBoardLocks)

        // 2 frames con deriva pasajera NO deben resetear AUTO_LOCKED (umbral driftResetFrames=4)
        repeat(2) {
            val s = detector.updateFromCandidate(sampleQuad(0.12f), confidence = 0.9f, handOccluded = false, viewWidth = 1080, viewHeight = 810)
            assertEquals(OtbBoardCalibrationState.AUTO_LOCKED, s.state)
        }
        assertEquals(0L, detector.autoBoardResets)
    }
}
