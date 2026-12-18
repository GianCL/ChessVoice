package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreChessTest {

    @Test
    fun `perft initial position matches reference node counts`() {
        val board = ChessBoard.initial()
        assertEquals(20L, board.perft(1))
        assertEquals(400L, board.perft(2))
        assertEquals(8_902L, board.perft(3))
        assertEquals(197_281L, board.perft(4))
        assertEquals(ChessBoard.INITIAL_FEN, board.toFen())
    }

    @Test
    fun `perft kiwipete castling promotions and captures match reference`() {
        val kiwipete = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        val board = ChessBoard.fromFen(kiwipete).getOrThrow()
        assertEquals(48L, board.perft(1))
        assertEquals(2_039L, board.perft(2))
        assertEquals(97_862L, board.perft(3))
        assertEquals(kiwipete, board.toFen())
    }

    @Test
    fun `perft position 3 en passant discovered horizontal check matches reference`() {
        val pos3 = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"
        val board = ChessBoard.fromFen(pos3).getOrThrow()
        assertEquals(14L, board.perft(1))
        assertEquals(191L, board.perft(2))
        assertEquals(2_812L, board.perft(3))
        assertEquals(43_238L, board.perft(4))
    }

    @Test
    fun `perft position 4 mirror promotions and castling match reference`() {
        val pos4 = "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"
        val board = ChessBoard.fromFen(pos4).getOrThrow()
        assertEquals(6L, board.perft(1))
        assertEquals(264L, board.perft(2))
        assertEquals(9_467L, board.perft(3))
    }

    @Test
    fun `perft position 5 promotion and checks match reference`() {
        val pos5 = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"
        val board = ChessBoard.fromFen(pos5).getOrThrow()
        assertEquals(44L, board.perft(1))
        assertEquals(1_486L, board.perft(2))
        assertEquals(62_379L, board.perft(3))
    }

    @Test
    fun `castling blocked through check and rook capture revokes castling rights`() {
        // White cannot castle kingside through attacked f1, can castle queenside
        val fen = "4k2r/8/8/8/8/8/5r2/R3K2R w KQkq - 0 1"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val ucis = board.legalMoves().map { it.toUci() }.toSet()
        assertFalse("e1g1 must be illegal because f1 is attacked", "e1g1" in ucis)
        assertTrue("e1c1 queenside castling must be legal", "e1c1" in ucis)

        // Capturing h8 rook clears black kingside castling right
        val rookCaptureFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val capBoard = ChessBoard.fromFen(rookCaptureFen).getOrThrow()
        assertNotNull(capBoard.makeUciMove("h1h8"))
        assertEquals("r3k2R/8/8/8/8/8/8/R3K3 b Qq - 0 1", capBoard.toFen())
    }

    @Test
    fun `en passant works and forbids horizontal discovered check`() {
        val illegalEpFen = "8/8/8/K2pP2r/8/8/8/7k w - d6 0 1"
        val board = ChessBoard.fromFen(illegalEpFen).getOrThrow()
        assertFalse("e5d6 ep must be illegal due to horizontal pin", board.legalMoves().any { it.isEnPassant })

        val legalEpFen = "7k/8/8/3pP3/8/8/8/4K3 w - d6 0 1"
        val game = ChessGame.newGame(legalEpFen).getOrThrow()
        val rec = game.playSan("exd6")
        assertTrue(rec is MoveResolution.Resolved)
        assertEquals("7k/8/3P4/8/8/8/8/4K3 b - - 0 1", game.toFen())
    }

    @Test
    fun `checkmate stalemate insufficient material fifty move and threefold draws work`() {
        // Fool's mate
        val fools = ChessGame.newGame().getOrThrow()
        assertTrue(fools.playSan("f3") is MoveResolution.Resolved)
        assertTrue(fools.playSan("e5") is MoveResolution.Resolved)
        assertTrue(fools.playSan("g4") is MoveResolution.Resolved)
        assertTrue(fools.playSan("Qh4") is MoveResolution.Resolved)
        assertEquals(GameStatus.Checkmate(Color.BLACK), fools.status())
        assertTrue(fools.history.last().san == "Qh4#")

        // Stalemate
        val stale = ChessGame.newGame("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").getOrThrow()
        assertEquals(GameStatus.Stalemate, stale.status())

        // Insufficient material (same-colored bishops)
        val bishops = ChessGame.newGame("6k1/8/5b2/8/8/2B5/8/6K1 w - - 0 1").getOrThrow()
        assertEquals(GameStatus.DrawInsufficientMaterial, bishops.status())

        // Opposite-colored bishops are NOT automatic insufficient material
        val oppBishops = ChessGame.newGame("6k1/8/5b2/8/8/3B4/8/6K1 w - - 0 1").getOrThrow()
        assertFalse(oppBishops.status().isGameOver)

        // 50-move rule
        val fifty = ChessGame.newGame("4k3/8/8/8/8/8/8/4K2R w - - 99 50").getOrThrow()
        assertNotNull(fifty.playUci("h1h2"))
        assertEquals(GameStatus.DrawFiftyMoveRule, fifty.status())

        // Threefold repetition via Knight shuffle
        val rep = ChessGame.newGame().getOrThrow()
        val seq = listOf("Nf3", "Nf6", "Ng1", "Ng8", "Nf3", "Nf6", "Ng1", "Ng8")
        for (m in seq) {
            assertTrue(rep.playSan(m) is MoveResolution.Resolved)
        }
        assertEquals(GameStatus.DrawThreefoldRepetition, rep.status())
    }

    @Test
    fun `san disambiguation ambiguous detection undo and pgn round trip`() {
        val ambigFen = "3k4/8/8/8/8/8/4K3/R6R w - - 0 1"
        val game = ChessGame.newGame(ambigFen).getOrThrow()

        // Ambiguous "Rd1" between a1 and h1 rooks
        val ambig = game.playSan("Rd1")
        assertTrue(ambig is MoveResolution.Ambiguous)
        assertEquals(2, (ambig as MoveResolution.Ambiguous).candidates.size)

        // Disambiguated "Rad1" succeeds and formats cleanly
        val resolved = game.playSan("Rad1")
        assertTrue(resolved is MoveResolution.Resolved)
        assertEquals("Rad1+", game.history.last().san)

        // Undo restores exact FEN
        assertNotNull(game.undo())
        assertEquals(ambigFen, game.toFen())

        // PGN export and parse round-trip from standard start
        val fullGame = ChessGame.newGame().getOrThrow()
        for (san in listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6")) {
            assertTrue(fullGame.playSan(san) is MoveResolution.Resolved)
        }
        val pgn = fullGame.toPgn(PgnHeaders(white = "Jugador", black = "Chess Voice"))
        val parsed = PgnCodec.parse(pgn).getOrThrow()
        assertEquals(fullGame.toFen(), parsed.game.toFen())
        assertEquals(10, parsed.game.history.size)
        assertEquals("Jugador", parsed.headers["White"])
    }
}
