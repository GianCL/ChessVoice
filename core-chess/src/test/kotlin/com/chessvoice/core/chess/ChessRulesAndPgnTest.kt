package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesAndPgnTest {

    @Test
    fun foolsMate_detectsCheckmateAndSanHash() {
        val game = ChessGame.newGame().getOrThrow()
        assertNotNull(game.playUci("f2f3"))
        assertNotNull(game.playUci("e7e5"))
        assertNotNull(game.playUci("g2g4"))
        val mateMove = game.playUci("d8h4")
        assertNotNull(mateMove)
        assertEquals("Qh4#", mateMove!!.san)
        assertEquals(GameStatus.Checkmate(Color.BLACK), game.status())
        assertEquals("0-1", game.pgnResultToken())
    }

    @Test
    fun stalemate_isDetectedProperly() {
        val game = ChessGame.newGame("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").getOrThrow()
        assertEquals(GameStatus.Stalemate, game.status())
        assertEquals("1/2-1/2", game.pgnResultToken())
    }

    @Test
    fun threefoldRepetition_isDetectedAndUndoneProperly() {
        val game = ChessGame.newGame().getOrThrow()
        val cycle = listOf("g1f3", "g8f6", "f3g1", "f6g8")
        for (uci in cycle) assertNotNull(game.playUci(uci))
        assertTrue(game.status() is GameStatus.Ongoing)
        for (uci in cycle) assertNotNull(game.playUci(uci))
        assertEquals(GameStatus.DrawThreefoldRepetition, game.status())

        assertNotNull(game.undo())
        assertTrue(game.status() is GameStatus.Ongoing)
    }

    @Test
    fun fiftyMoveRule_isDetectedAtHalfMove100() {
        val game = ChessGame.newGame("4k3/8/8/8/8/8/8/4K2R w - - 99 50").getOrThrow()
        assertNotNull(game.playUci("h1h2"))
        assertEquals(GameStatus.DrawFiftyMoveRule, game.status())
    }

    @Test
    fun insufficientMaterial_cases() {
        assertEquals(
            GameStatus.DrawInsufficientMaterial,
            ChessGame.newGame("4k3/8/8/8/8/8/8/4K3 w - - 0 1").getOrThrow().status()
        )
        assertEquals(
            GameStatus.DrawInsufficientMaterial,
            ChessGame.newGame("4k3/8/8/8/8/8/3N4/4K3 w - - 0 1").getOrThrow().status()
        )
        assertEquals(
            GameStatus.DrawInsufficientMaterial,
            ChessGame.newGame("4k3/3b4/8/8/8/8/2B5/4K3 w - - 0 1").getOrThrow().status()
        )
        assertTrue(
            ChessGame.newGame("4k3/2b5/8/8/8/8/2B5/4K3 w - - 0 1").getOrThrow().status() is GameStatus.Ongoing
        )
    }

    @Test
    fun enPassant_castling_and_promotion_roundTrip() {
        val game = ChessGame.newGame("r3k2r/1pp2pP1/8/3pP3/8/8/8/R3K2R w KQkq d6 0 1").getOrThrow()
        val ep = game.playUci("e5d6")
        assertNotNull(ep)
        assertTrue(ep!!.move.isEnPassant)
        assertEquals("exd6", ep.san)

        val castleBlack = game.playUci("e8c8")
        assertNotNull(castleBlack)
        assertTrue(castleBlack!!.move.isCastleQueenSide)
        assertEquals("O-O-O", castleBlack.san)

        val promo = game.playUci("g7h8q")
        assertNotNull(promo)
        assertEquals(PieceType.QUEEN, promo!!.move.promotion)
        assertTrue(promo.san.startsWith("gxh8=Q"))

        assertNotNull(game.undo())
        assertNotNull(game.undo())
        assertNotNull(game.undo())
        assertEquals("r3k2r/1pp2pP1/8/3pP3/8/8/8/R3K2R w KQkq d6 0 1", game.toFen())
    }

    @Test
    fun sanDisambiguation_and_ambiguousQueryDetection() {
        val board = ChessBoard.fromFen("4k3/8/8/8/8/R5R1/8/4K3 w - - 0 1").getOrThrow()
        val ambiguous = SanCodec.resolveMoveQuery(
            board = board,
            pieceType = PieceType.ROOK,
            targetSquare = Square.parse("c3")!!
        )
        assertTrue(ambiguous is MoveResolution.Ambiguous)
        assertEquals(2, (ambiguous as MoveResolution.Ambiguous).candidates.size)

        val resolved = SanCodec.parseSan(board, "Rac3")
        assertTrue(resolved is MoveResolution.Resolved)
        assertEquals("a3c3", (resolved as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun pgnExportAndImport_and_restore_preserveExactState() {
        val game = ChessGame.newGame().getOrThrow()
        val opening = listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6")
        opening.forEach { assertNotNull(game.playUci(it)) }

        val pgn = game.toPgn(PgnHeaders(white = "Usuario", black = "Stockfish"))
        val parsed = PgnCodec.parse(pgn).getOrThrow()
        assertEquals(game.toFen(), parsed.game.toFen())
        assertEquals(game.history.size, parsed.game.history.size)

        val restored = ChessGame.restore(game.initialFen, game.history.map { it.move.toUci() }).getOrThrow()
        assertEquals(game.toFen(), restored.toFen())
        assertTrue(restored.canUndo())
        restored.reset()
        assertFalse(restored.canUndo())
        assertEquals(ChessBoard.INITIAL_FEN, restored.toFen())
    }
}
