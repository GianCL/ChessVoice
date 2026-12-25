package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.SameDeviceBoardOrientationPolicy
import com.chessvoice.core.data.SameDeviceOrientationMode
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.TwoPlayerSquareTapOutcome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut61SameDeviceOrientationTest {

    @After
    fun tearDown() {
        LiveMirrorSessionConfigState.sameDeviceEnabled = false
        LiveMirrorSessionConfigState.sameDeviceOrientation = SameDeviceOrientationMode.FACE_TO_FACE
    }

    @Test
    fun `auto flip rotates board 180 on black turn while disabled keeps manual flip`() {
        assertFalse(
            SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = false,
                mode = SameDeviceOrientationMode.AUTO_FLIP_TURN,
                sideToMove = Color.BLACK,
                manualFlipped = false
            )
        )
        assertTrue(
            SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = false,
                mode = SameDeviceOrientationMode.AUTO_FLIP_TURN,
                sideToMove = Color.WHITE,
                manualFlipped = true
            )
        )
        assertFalse(
            SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.AUTO_FLIP_TURN,
                sideToMove = Color.WHITE,
                manualFlipped = true
            )
        )
        assertTrue(
            SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.AUTO_FLIP_TURN,
                sideToMove = Color.BLACK,
                manualFlipped = false
            )
        )
        assertTrue(SameDeviceBoardOrientationPolicy.shouldSkipLanPairing(sameDeviceEnabled = true))
        assertFalse(SameDeviceBoardOrientationPolicy.shouldSkipLanPairing(sameDeviceEnabled = false))
    }

    @Test
    fun `face to face keeps board fixed and rotates only black pieces 180 degrees`() {
        assertFalse(
            SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.FACE_TO_FACE,
                sideToMove = Color.BLACK,
                manualFlipped = true
            )
        )
        assertEquals(
            0f,
            SameDeviceBoardOrientationPolicy.resolvePieceRotationDegrees(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.FACE_TO_FACE,
                pieceColor = Color.WHITE
            ),
            0.001f
        )
        assertEquals(
            180f,
            SameDeviceBoardOrientationPolicy.resolvePieceRotationDegrees(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.FACE_TO_FACE,
                pieceColor = Color.BLACK
            ),
            0.001f
        )
        assertEquals(
            0f,
            SameDeviceBoardOrientationPolicy.resolvePieceRotationDegrees(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.AUTO_FLIP_TURN,
                pieceColor = Color.BLACK
            ),
            0.001f
        )
        // Si el tablero está invertido (Blancas arriba), se invierte el bando superior (Blancas)
        assertEquals(
            180f,
            SameDeviceBoardOrientationPolicy.resolvePieceRotationDegrees(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.FACE_TO_FACE,
                pieceColor = Color.WHITE,
                boardFlipped = true
            ),
            0.001f
        )
        assertEquals(
            0f,
            SameDeviceBoardOrientationPolicy.resolvePieceRotationDegrees(
                sameDeviceEnabled = true,
                mode = SameDeviceOrientationMode.FACE_TO_FACE,
                pieceColor = Color.BLACK,
                boardFlipped = true
            ),
            0.001f
        )
        // Invariancia de hit-testing / validación legal / PGN en modo frente a frente
        val state = TwoPlayerMatchState(whiteName = "Mateo G.", blackName = "Sofia L.")
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        val sel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e2")!!, 1_000L)
        assertTrue(sel is TwoPlayerSquareTapOutcome.Selected)
        val mv = TwoPlayerMatchEngine.handleSquareTap(state, clock, Square.parse("e2")!!, Square.parse("e4")!!, 1_000L)
        val applied = (mv as TwoPlayerSquareTapOutcome.MoveOutcome).outcome as TwoPlayerApplyOutcome.Applied
        assertEquals("e4", applied.state.moves.first().san)
    }

    @Test
    fun `same device toggles respect active match lock from aut60`() {
        LiveMirrorSessionConfigState.sameDeviceEnabled = false
        LiveMirrorSessionConfigState.sameDeviceOrientation = SameDeviceOrientationMode.AUTO_FLIP_TURN

        // Permitido antes de empezar la partida
        assertTrue(LiveMirrorSessionConfigState.toggleSameDevice(isLocked = false))
        assertTrue(LiveMirrorSessionConfigState.sameDeviceEnabled)
        assertTrue(LiveMirrorSessionConfigState.selectSameDeviceOrientation(SameDeviceOrientationMode.FACE_TO_FACE, isLocked = false))
        assertEquals(SameDeviceOrientationMode.FACE_TO_FACE, LiveMirrorSessionConfigState.sameDeviceOrientation)

        // Bloqueado durante partida activa
        assertFalse(LiveMirrorSessionConfigState.toggleSameDevice(isLocked = true))
        assertTrue(LiveMirrorSessionConfigState.sameDeviceEnabled)
        assertFalse(LiveMirrorSessionConfigState.selectSameDeviceOrientation(SameDeviceOrientationMode.FIXED, isLocked = true))
        assertEquals(SameDeviceOrientationMode.FACE_TO_FACE, LiveMirrorSessionConfigState.sameDeviceOrientation)
    }
}
