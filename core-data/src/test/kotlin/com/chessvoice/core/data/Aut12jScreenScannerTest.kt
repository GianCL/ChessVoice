package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Aut12jScreenScannerTest {

    private fun buildSyntheticBoardFrame(
        frameW: Int,
        frameH: Int,
        left: Int,
        top: Int,
        boardSize: Int,
        lightLuma: Int = 230,
        darkLuma: Int = 95,
        bgLuma: Int = 24
    ): IntArray {
        val luma = IntArray(frameW * frameH) { bgLuma }
        for (r in 0 until 8) {
            val y0 = top + (boardSize * r) / 8
            val y1 = top + (boardSize * (r + 1)) / 8
            for (c in 0 until 8) {
                val x0 = left + (boardSize * c) / 8
                val x1 = left + (boardSize * (c + 1)) / 8
                val color = if ((r + c) % 2 == 0) lightLuma else darkLuma
                for (y in y0 until y1) {
                    val rowOff = y * frameW
                    for (x in x0 until x1) {
                        luma[rowOff + x] = color
                    }
                }
            }
        }
        return luma
    }

    @Test
    fun detectsSynthetic8x8BoardAndRejectsBlankFlagSecureFrame() {
        val blank = IntArray(180 * 320) { 0 }
        assertNull(BoardRectDetector.detect(blank, 180, 320))

        val frameW = 180
        val frameH = 320
        val boardSize = 144
        val left = 18
        val top = 80
        val frame = buildSyntheticBoardFrame(frameW, frameH, left, top, boardSize)

        val detected = BoardRectDetector.detect(frame, frameW, frameH)
        assertNotNull("Debe detectar el tablero sintético 8×8", detected)
        detected!!
        assertTrue("Confianza esperada alta: ${detected.confidence}", detected.confidence >= 0.85f)
        assertTrue("Left aproximado: ${detected.left}", abs(detected.left - left) <= 12)
        assertTrue("Top aproximado: ${detected.top}", abs(detected.top - top) <= 12)
        assertTrue("Tamaño aproximado: ${detected.width}", abs(detected.width - boardSize) <= 16)
        assertEquals(64, detected.grid64().size)

        // Detección de cambio en una casilla vía hash perceptual
        val baseHashes = BoardRectDetector.computeBoardCellHashes(frame, frameW, detected)
        val changed = frame.copyOf()
        val e4Cell = detected.grid64().first { it.file == 4 && it.rank == 3 }
        for (y in e4Cell.top until e4Cell.bottom) {
            for (x in e4Cell.left until e4Cell.right) {
                changed[y * frameW + x] = 30
            }
        }
        val newHashes = BoardRectDetector.computeBoardCellHashes(changed, frameW, detected)
        val diffCount = baseHashes.indices.count { baseHashes[it] != newHashes[it] }
        assertTrue("Debe detectar diferencia en casilla modificada: $diffCount", diffCount >= 1)
    }

    @Test
    fun stateMachineRespectsStabilizationWindowAndTemporaryLoss() {
        val sm = ScreenScannerStateMachine(stabilizationWindowMs = 300L, maxMissedFramesBeforePause = 2)
        assertEquals(ScreenScannerStatus.STOPPED, sm.status)

        assertEquals(ScreenScannerStatus.REQUESTING_PERMISSION, sm.onRequestPermission().status)
        assertEquals(ScreenScannerStatus.STOPPED, sm.onPermissionDenied().status)
        assertEquals(ScreenScannerStatus.PAUSED_NO_BOARD, sm.onPermissionGranted().status)

        val board = DetectedBoardRect(16, 80, 160, 224, 0.92f, 180, 320)
        val stableHashes = LongArray(64) { it.toLong() }
        val movedHashes = stableHashes.copyOf().also { it[12] = 999L; it[28] = 888L }

        // Calibración inicial
        val (s1, c1) = sm.onFrameEvaluated(board, stableHashes, 1000L)
        assertEquals(ScreenScannerStatus.OBSERVING, s1.status)
        assertEquals(0, c1)

        // Cambio fugaz de 100 ms (< 300 ms): NO dispara evento
        val (_, c2) = sm.onFrameEvaluated(board, movedHashes, 1100L)
        assertEquals(0, c2)
        val (_, c3) = sm.onFrameEvaluated(board, movedHashes, 1250L)
        assertEquals(0, c3)

        // Mismo cambio sostenido >= 300 ms: dispara cambio estable
        val (_, c4) = sm.onFrameEvaluated(board, movedHashes, 1420L)
        assertEquals(2, c4)

        // Pérdida de 1 fotograma mantiene OBSERVING; 2 fotogramas seguidos -> PAUSED_NO_BOARD
        assertEquals(ScreenScannerStatus.OBSERVING, sm.onFrameEvaluated(null, null, 1500L).first.status)
        assertEquals(ScreenScannerStatus.PAUSED_NO_BOARD, sm.onFrameEvaluated(null, null, 1600L).first.status)

        // Detención limpia
        assertEquals(ScreenScannerStatus.STOPPED, sm.onStop().status)
    }

    @Test
    fun screenScannerPreferencesPersistBackwardCompatibly() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5,"themeMode":"DARK"}""")
        assertEquals(ScannerNarrationMode.NATURAL, legacy.screenScannerPrefs.narrationMode)
        assertEquals(ScannerColorFilter.BOTH, legacy.screenScannerPrefs.colorFilter)

        val custom = legacy.copy(
            screenScannerPrefs = ScreenScannerPreferences(
                narrationMode = ScannerNarrationMode.BRIEF,
                colorFilter = ScannerColorFilter.WHITE_ONLY,
                speechSpeed = 2.5f,
                stabilizationWindowMs = 999L
            ).clamped()
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(custom))
        assertEquals(ScannerNarrationMode.BRIEF, decoded.screenScannerPrefs.narrationMode)
        assertEquals(ScannerColorFilter.WHITE_ONLY, decoded.screenScannerPrefs.colorFilter)
        assertEquals(1.50f, decoded.screenScannerPrefs.speechSpeed, 0.001f)
        assertEquals(400L, decoded.screenScannerPrefs.stabilizationWindowMs)
    }
}
