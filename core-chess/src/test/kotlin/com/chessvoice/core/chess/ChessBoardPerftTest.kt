package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Test

class ChessBoardPerftTest {

    @Test
    fun perft_startPosition_depths1to4() {
        val board = ChessBoard.initial()
        assertEquals(20L, board.perft(1))
        assertEquals(400L, board.perft(2))
        assertEquals(8_902L, board.perft(3))
        assertEquals(197_281L, board.perft(4))
        assertEquals(ChessBoard.INITIAL_FEN, board.toFen())
    }

    @Test
    fun perft_kiwipete_depths1to3() {
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        assertEquals(48L, board.perft(1))
        assertEquals(2_039L, board.perft(2))
        assertEquals(97_862L, board.perft(3))
        assertEquals(fen, board.toFen())
    }

    @Test
    fun perft_endgameEnPassantPins_depths1to4() {
        val fen = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        assertEquals(14L, board.perft(1))
        assertEquals(191L, board.perft(2))
        assertEquals(2_812L, board.perft(3))
        assertEquals(43_238L, board.perft(4))
        assertEquals(fen, board.toFen())
    }

    @Test
    fun perft_promotionsAndCastling_depths1to3() {
        val fen = "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        assertEquals(6L, board.perft(1))
        assertEquals(264L, board.perft(2))
        assertEquals(9_467L, board.perft(3))
        assertEquals(fen, board.toFen())
    }

    @Test
    fun perft_edwardsPosition5_depths1to3() {
        val fen = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        assertEquals(44L, board.perft(1))
        assertEquals(1_486L, board.perft(2))
        assertEquals(62_379L, board.perft(3))
        assertEquals(fen, board.toFen())
    }

    @Test
    fun perft_symmetricPosition6_depths1to3() {
        val fen = "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10"
        val board = ChessBoard.fromFen(fen).getOrThrow()
        assertEquals(46L, board.perft(1))
        assertEquals(2_079L, board.perft(2))
        assertEquals(89_890L, board.perft(3))
        assertEquals(fen, board.toFen())
    }
}
