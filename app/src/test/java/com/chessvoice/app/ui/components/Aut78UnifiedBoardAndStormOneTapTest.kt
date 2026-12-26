package com.chessvoice.app.ui.components

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.OneTapMoveResolver
import com.chessvoice.core.chess.OneTapMoveResult
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardAnimationStyle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut78UnifiedBoardAndStormOneTapTest {

    @Test
    fun globalBoardFramePolicyDisablesFrameAndPaddingAcrossAllBoards() {
        assertTrue(BoardFramePolicy.resolveShouldDrawFrame(showBoardFrame = true, compactPreview = false))
        assertFalse(BoardFramePolicy.resolveShouldDrawFrame(showBoardFrame = false, compactPreview = false))
        assertFalse(BoardFramePolicy.resolveShouldDrawFrame(showBoardFrame = true, compactPreview = true))

        assertEquals(4, BoardFramePolicy.resolveBoardEdgePaddingDp(showBoardFrame = true))
        assertEquals(0, BoardFramePolicy.resolveBoardEdgePaddingDp(showBoardFrame = false))

        assertEquals(0, BoardFramePolicy.resolveBoardCornerDp(showBoardFrame = false, edgeToEdge = true, compactPreview = false))
        assertEquals(4, BoardFramePolicy.resolveBoardCornerDp(showBoardFrame = true, edgeToEdge = true, compactPreview = false))

        // Persistencia retrocompatible
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5}""")
        assertTrue(legacy.showBoardFrame)
        val off = json.decodeFromString<AppPreferences>(json.encodeToString(legacy.copy(showBoardFrame = false)))
        assertFalse(off.showBoardFrame)
    }

    @Test
    fun stormMovePulseRespectsBlindfoldAndOffModes() {
        assertTrue(BoardAnimationPolicy.shouldTriggerStormMovePulse(BoardAnimationStyle.PLAYFUL, hidePieces = false))
        assertFalse(BoardAnimationPolicy.shouldTriggerStormMovePulse(BoardAnimationStyle.PLAYFUL, hidePieces = true))
        assertFalse(BoardAnimationPolicy.shouldTriggerStormMovePulse(BoardAnimationStyle.SUBTLE, hidePieces = false))
        assertFalse(BoardAnimationPolicy.shouldTriggerStormMovePulse(BoardAnimationStyle.OFF, hidePieces = false))

        // AUT-71 capture guard sigue devolviendo null en tableros inconsistentes
        val init = ChessBoard.initial()
        assertNull(BoardAnimationPolicy.resolveCaptureEffect(init, init, null))
    }

    @Test
    fun oneTapMoveResolverHandlesSingleAmbiguousAndPromotionStormPositions() {
        // 1. Jugada única desde posición inicial: solo el peón e2 puede ir a e4
        val start = ChessBoard.initial()
        val single = OneTapMoveResolver.resolve(start, Square.parse("e4")!!, selectedSquare = null)
        assertTrue("Expected SingleMove for e4", single is OneTapMoveResult.SingleMove)
        assertEquals("e2e4", (single as OneTapMoveResult.SingleMove).move.toUci())

        // 2. Jugada ambigua: dos torres en a1 y g1 pueden ir a d1
        val ambigClean = ChessBoard.fromFen("4k3/8/8/8/8/8/7K/R5R1 w - - 0 1").getOrThrow()
        val ambig = OneTapMoveResolver.resolve(ambigClean, Square.parse("d1")!!, selectedSquare = null)
        assertTrue("Expected Ambiguous for two rooks to d1, got $ambig", ambig is OneTapMoveResult.Ambiguous)
        assertEquals(setOf(Square.parse("a1")!!, Square.parse("g1")!!), (ambig as OneTapMoveResult.Ambiguous).candidateOrigins)

        // 3. Si ya hay una pieza seleccionada, OneTap no adivina ni reasigna
        assertTrue(OneTapMoveResolver.resolve(start, Square.parse("e4")!!, selectedSquare = Square.parse("d2")!!) is OneTapMoveResult.None)

        // 4. Promoción de peón: una sola pieza llega a e8 con 4 opciones de coronación
        val promoBoard = ChessBoard.fromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val promo = OneTapMoveResolver.resolve(promoBoard, Square.parse("e8")!!, selectedSquare = null)
        assertTrue("Expected Promotion for e7-e8, got $promo", promo is OneTapMoveResult.Promotion)
        val roles = (promo as OneTapMoveResult.Promotion).moves.map { it.promotion }.toSet()
        assertEquals(setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT), roles)
    }
}
