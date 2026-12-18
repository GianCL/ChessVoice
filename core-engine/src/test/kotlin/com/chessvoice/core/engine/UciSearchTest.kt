package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import org.junit.Assert.*
import org.junit.Test

class UciSearchTest {
    private val board = ChessBoard.initial()
    private val search = UciSearch(board)

    @Test fun absentBestmoveDoesNotInheritScores() {
        search.accept("info depth 5 multipv 1 score mate 2 wdl 1000 0 0 pv e2e4")
        val result = search.finish("d2d4").single()
        assertNull(result.centipawns)
        assertNull(result.mateIn)
        assertNull(result.winProbability)
        assertEquals(listOf("d2d4"), result.principalVariationUci)
        assertEquals(STOCKFISH_ID, result.engineId)
    }

    @Test fun handicapKeepsOwnPvScoreAndWdl() {
        search.accept("info depth 5 multipv 1 score cp 34 pv e2e4")
        search.accept("info depth 5 multipv 2 score cp -15 wdl 100 700 200 pv d2d4 d7d5")
        val result = search.finish("d2d4")
        assertEquals(listOf(-15, 34), result.map { it.centipawns })
        assertEquals(listOf(1, 2), result.map { it.pvIndex })
        assertEquals(0.7f, result.first().drawProbability!!, 0.001f)
        assertEquals(listOf("d2d4", "d7d5"), result.first().principalVariationUci)
    }

    @Test fun noBoundsStaleDepthOrDuplicateMoves() {
        search.accept("info depth 4 multipv 2 score cp 20 pv d2d4")
        search.accept("info depth 5 multipv 1 score cp 30 pv e2e4")
        search.accept("info depth 5 multipv 2 score cp 999 lowerbound pv d2d4")
        search.accept("info depth 5 multipv 3 score cp 23 pv e2e4")
        search.accept("info depth 4 multipv 4 score cp 1 pv c2c4")
        assertEquals(30, search.finish("e2e4").single().centipawns)
    }

    @Test(expected = IllegalArgumentException::class)
    fun illegalBestmoveTriggersRecovery() {
        search.finish("a1a8")
    }

    @Test fun onlyAnExplicitNetworkMessageConfirmsNnue() {
        search.accept("info depth 5 score cp 34 pv e2e4")
        assertNull(search.nnueNetwork)
        search.accept("info string NNUE evaluation using nn-5af11540bbfe.nnue enabled")
        assertEquals("nn-5af11540bbfe.nnue", search.nnueNetwork)

        val sf19Search = UciSearch(board)
        sf19Search.accept("info string NNUE evaluation using /data/user/0/com.chessvoice.app/files/nnue/nn-1a298aa575a0.nnue (109MiB, (86896, 1024, 32, 32, 1))")
        assertEquals("nn-1a298aa575a0.nnue", sf19Search.nnueNetwork)
    }

    @Test fun strictFenSanitizerProtectsStockfish19() {
        // Invalid en-passant square (rank 4 for Black to move) must be normalized to '-'
        val badEpFen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e4 0 1"
        val sanitized = sanitizeStrictFenForUci(badEpFen)
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1", sanitized)
        assertEquals("position fen $sanitized", EngineSearchConfig().positionCommand(badEpFen))

        // Valid en-passant square (rank 6 for White to move) is preserved
        val validEpFen = "rnbqkbnr/1pp1pppp/p7/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3"
        assertEquals(validEpFen, sanitizeStrictFenForUci(validEpFen))

        // Pawn on rank 8 must be rejected
        assertThrows(IllegalArgumentException::class.java) {
            sanitizeStrictFenForUci("4k2P/8/8/8/8/8/8/4K3 w - - 0 1")
        }

        // Impossible promoted pieces (2 queens with 8 pawns still on board) must be rejected
        assertThrows(IllegalArgumentException::class.java) {
            sanitizeStrictFenForUci("rnbqkbnr/pppppppp/8/8/8/3Q4/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        }
    }

    @Test fun repetitionHistoryAndMismatch() {
        val moves = listOf("g1f3", "g8f6", "f3g1", "f6g8")
        val fen = ChessGame.restore(ChessBoard.INITIAL_FEN, moves).getOrThrow().toFen()
        val cfg = EngineSearchConfig(historyUci = moves)
        assertEquals("position startpos moves g1f3 g8f6 f3g1 f6g8", cfg.positionCommand(fen))
        assertEquals("position fen $fen", cfg.copy(historyUci = listOf("d2d4")).positionCommand(fen))
        assertEquals("position fen $fen", cfg.copy(historyUci = listOf("e2e4\nquit")).positionCommand(fen))
    }

    @Test fun transpositionsShareAKeyButCastlingAndLegalEnPassantMatter() {
        fun key(moves: String): String = ChessGame.restore(ChessBoard.INITIAL_FEN, moves.split(" "))
            .getOrThrow().currentBoard.computeRepetitionKey()
        assertEquals(key("g1f3 d7d5 d2d4 g8f6"), key("d2d4 g8f6 g1f3 d7d5"))
        val ep = "rnbqkbnr/1pp1pppp/p7/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3"
        val pos = ChessBoard.fromFen(ep).getOrThrow().computeRepetitionKey()
        assertNotEquals(pos, ChessBoard.fromFen(ep.replace("d6", "-")).getOrThrow().computeRepetitionKey())
        assertNotEquals(pos, ChessBoard.fromFen(ep.replace("KQkq", "-")).getOrThrow().computeRepetitionKey())
    }

    @Test fun customStartUsesFenAndMoves() {
        val start = "6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1"
        val moves = listOf("d1d8")
        val fen = ChessGame.restore(start, moves).getOrThrow().toFen()
        assertEquals("position fen $start moves d1d8",
            EngineSearchConfig(initialFen = start, historyUci = moves).positionCommand(fen))
    }

    @Test fun interruptedMultiPvKeepsLastCompleteSameDepthWhenConsistent() {
        val multi = UciSearch(board, requestedMultiPv = 3)
        multi.accept("info depth 10 multipv 1 score cp 28 pv e2e4")
        multi.accept("info depth 10 multipv 2 score cp 22 pv d2d4")
        multi.accept("info depth 10 multipv 3 score cp 15 pv g1f3")
        // Depth 11 interrupted after emitting only multipv 1 with consistent score
        multi.accept("info depth 11 multipv 1 score cp 31 pv e2e4")
        val consistent = multi.finish("e2e4")
        assertEquals(listOf("e2e4", "d2d4", "g1f3"), consistent.map { it.move.toUci() })
        assertTrue(consistent.all { it.searchDepth == 10 })

        // If depth 11 finds a major tactical swing on bestmove, never revert to stale depth 10
        val tactical = UciSearch(board, requestedMultiPv = 3)
        tactical.accept("info depth 10 multipv 1 score cp 28 pv e2e4")
        tactical.accept("info depth 10 multipv 2 score cp 22 pv d2d4")
        tactical.accept("info depth 10 multipv 3 score cp 15 pv g1f3")
        tactical.accept("info depth 11 multipv 1 score cp -180 pv e2e4")
        val swing = tactical.finish("e2e4")
        assertEquals(listOf("e2e4"), swing.map { it.move.toUci() })
        assertEquals(-180, swing.single().centipawns)
        assertEquals(11, swing.single().searchDepth)

        // If bestmove came from depth 10 PV 2 and depth 11 stopped after PV 1, keep depth 10 set
        val handicap = UciSearch(board, requestedMultiPv = 3)
        handicap.accept("info depth 10 multipv 1 score cp 28 pv e2e4")
        handicap.accept("info depth 10 multipv 2 score cp 10 pv d2d4")
        handicap.accept("info depth 11 multipv 1 score cp 32 pv e2e4")
        val recovered = handicap.finish("d2d4")
        assertEquals(listOf("d2d4", "e2e4"), recovered.map { it.move.toUci() })
        assertEquals(10, recovered.first().centipawns)
        assertTrue(recovered.all { it.searchDepth == 10 })
    }

    @Test fun rodentUciSearchTagsEngineIdAndSanitizesOptionsWithoutLeaks() {
        val rodent = UciSearch(board, requestedMultiPv = 2, engineId = RODENT_ID)
        rodent.accept("info depth 1 multipv 3 score mate 0 pv e2e4")
        rodent.accept("info depth 7 multipv 1 score cp 24 pv g1f3 d7d5")
        rodent.accept("info depth 7 multipv 2 score cp 18 pv e2e4 e7e5")
        val lines = rodent.finish("g1f3")
        assertEquals(2, lines.size)
        assertTrue(lines.all { it.engineId == RODENT_ID && it.mateIn == null })

        val sanitized = RodentUciOptions.sanitize(mapOf(
            "OwnAttack" to "999",
            "KeepQueen" to "-50",
            "KnightLikesClosed" to "25"
        ))
        assertEquals("500", sanitized["OwnAttack"])
        assertEquals("0", sanitized["KeepQueen"])
        assertEquals("10", sanitized["KnightLikesClosed"])
        assertEquals(RodentUciOptions.DEFAULTS["PawnShield"].toString(), sanitized["PawnShield"])
    }
}
