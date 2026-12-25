package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.SameDeviceBoardOrientationPolicy
import com.chessvoice.core.data.SameDeviceOrientationMode
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerEntryMode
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
        LiveMirrorSessionConfigState.entryMode = TwoPlayerEntryMode.ONLINE_TWO_DEVICES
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

    @Test
    fun `online and offline entry modes cleanly gate network stack and top header rotation`() {
        // Online requiere red y no invierte cabecera superior
        assertTrue(SameDeviceBoardOrientationPolicy.shouldStartLanStack(TwoPlayerEntryMode.ONLINE_TWO_DEVICES))
        assertEquals(
            0f,
            SameDeviceBoardOrientationPolicy.resolveTopHeaderRotationDegrees(
                TwoPlayerEntryMode.ONLINE_TWO_DEVICES,
                SameDeviceOrientationMode.FACE_TO_FACE
            ),
            0.001f
        )

        // Offline 1 celular no inicia LAN/discovery y en FACE_TO_FACE gira 180° la cabecera/reloj superior
        assertFalse(SameDeviceBoardOrientationPolicy.shouldStartLanStack(TwoPlayerEntryMode.OFFLINE_SAME_DEVICE))
        assertEquals(
            180f,
            SameDeviceBoardOrientationPolicy.resolveTopHeaderRotationDegrees(
                TwoPlayerEntryMode.OFFLINE_SAME_DEVICE,
                SameDeviceOrientationMode.FACE_TO_FACE
            ),
            0.001f
        )
        assertEquals(
            0f,
            SameDeviceBoardOrientationPolicy.resolveTopHeaderRotationDegrees(
                TwoPlayerEntryMode.OFFLINE_SAME_DEVICE,
                SameDeviceOrientationMode.AUTO_FLIP_TURN
            ),
            0.001f
        )

        // Colores superior/inferior coherentes al girar tablero
        assertEquals(Color.BLACK, SameDeviceBoardOrientationPolicy.resolveTopColor(boardFlipped = false))
        assertEquals(Color.WHITE, SameDeviceBoardOrientationPolicy.resolveBottomColor(boardFlipped = false))
        assertEquals(Color.WHITE, SameDeviceBoardOrientationPolicy.resolveTopColor(boardFlipped = true))
        assertEquals(Color.BLACK, SameDeviceBoardOrientationPolicy.resolveBottomColor(boardFlipped = true))

        // Selección de modalidad respeta el bloqueo activo de AUT-60
        assertTrue(LiveMirrorSessionConfigState.selectEntryMode(TwoPlayerEntryMode.OFFLINE_SAME_DEVICE, isLocked = false))
        assertTrue(LiveMirrorSessionConfigState.isOfflineSameDevice)
        assertEquals(SameDeviceOrientationMode.FACE_TO_FACE, LiveMirrorSessionConfigState.sameDeviceOrientation)
        assertFalse(LiveMirrorSessionConfigState.selectEntryMode(TwoPlayerEntryMode.ONLINE_TWO_DEVICES, isLocked = true))
        assertTrue(LiveMirrorSessionConfigState.isOfflineSameDevice)
    }

    @Test
    fun `face to face clock labels avoid duplicate or swapped generic color names and compact header fits 720p`() {
        // Cabecera compacta para 720p
        assertEquals("Offline", TwoPlayerEntryMode.OFFLINE_SAME_DEVICE.shortLabelEs)
        assertEquals("Online", TwoPlayerEntryMode.ONLINE_TWO_DEVICES.shortLabelEs)

        // Nombres por defecto o vacíos: solo el color correspondiente
        assertEquals("Blancas · Tu turno", formatFaceToFacePlayerLabel(Color.WHITE, "Blancas", isSideToMove = true))
        assertEquals("Negras", formatFaceToFacePlayerLabel(Color.BLACK, "Negras", isSideToMove = false))
        assertEquals("Blancas", formatFaceToFacePlayerLabel(Color.WHITE, "   ", isSideToMove = false))

        // Tras Revancha con intercambio de whiteName/blackName genéricos: sin "Blancas · Negras" ni "Negras · Blancas"
        assertEquals("Blancas · Tu turno", formatFaceToFacePlayerLabel(Color.WHITE, "Negras", isSideToMove = true))
        assertEquals("Negras", formatFaceToFacePlayerLabel(Color.BLACK, "Blancas", isSideToMove = false))

        // Nombres personalizados: "Nombre · Color" respetando el intercambio en Revancha
        val state = TwoPlayerMatchState(whiteName = "Mateo G.", blackName = "Sofia L.")
        assertEquals("Mateo G. · Blancas · Tu turno", formatFaceToFacePlayerLabel(Color.WHITE, state.whiteName, isSideToMove = true))
        assertEquals("Sofia L. · Negras", formatFaceToFacePlayerLabel(Color.BLACK, state.blackName, isSideToMove = false))
        val rematch = TwoPlayerMatchEngine.startRematchSwapColors(state)
        assertEquals("Sofia L. · Blancas · Tu turno", formatFaceToFacePlayerLabel(Color.WHITE, rematch.whiteName, isSideToMove = true))
        assertEquals("Mateo G. · Negras", formatFaceToFacePlayerLabel(Color.BLACK, rematch.blackName, isSideToMove = false))
    }

    @Test
    fun `offline centered sheet state tracks planilla count result menu and auto result dialog`() {
        var st = OfflineCenteredSheetState()
        assertEquals("Planilla (0)", st.planillaButtonLabel(0))
        assertEquals("Planilla (12)", st.planillaButtonLabel(12))
        assertFalse(st.shouldShowResultDialog(isFinished = false))

        // Al abrir menú rápido de resultado no muestra planilla a la vez
        st = st.openResultMenu()
        assertTrue(st.showResultMenuDialog)
        assertFalse(st.showScoresheetSheet)

        // Al finalizar la partida aparece automáticamente el diálogo de resultado
        st = st.dismissResultMenu()
        assertTrue(st.shouldShowResultDialog(isFinished = true))

        // Pulsar "Ver planilla" abre la hoja deslizable y oculta el diálogo de resultado
        st = st.openScoresheet()
        assertTrue(st.showScoresheetSheet)
        assertFalse(st.shouldShowResultDialog(isFinished = true))

        // Al cerrar la hoja no vuelve a saltar el diálogo de resultado en la misma partida finalizada
        st = st.dismissScoresheet()
        assertFalse(st.showScoresheetSheet)
        assertFalse(st.shouldShowResultDialog(isFinished = true))

        // Al iniciar Revancha (isFinished = false), se rearma el disparo automático para la siguiente partida
        st = st.syncForGameFinished(isFinished = false)
        assertFalse(st.resultDialogDismissedForGame)
        assertTrue(st.shouldShowResultDialog(isFinished = true))
    }
}
