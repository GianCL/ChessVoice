package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut18ChessCoachTest {

    @Test
    fun progressiveHintsRespectStrictLevelsAndLegality() {
        val board = ChessBoard.initial()
        val bestMove = board.legalMoves().first { it.toUci() == "e2e4" }

        val h1 = ChessCoachEngine.generateProgressiveHint(board, bestMove, HintLevel.LEVEL_1_CONCEPTUAL)
        assertNull("Nivel 1 no debe revelar casilla origen", h1.fromSquare)
        assertNull("Nivel 1 no debe revelar casilla destino", h1.toSquare)
        assertNull("Nivel 1 no debe revelar SAN", h1.san)
        assertNull("Nivel 1 no debe revelar UCI", h1.uci)
        assertTrue(h1.titleEs.contains("1/3"))

        val h2 = ChessCoachEngine.generateProgressiveHint(board, bestMove, HintLevel.LEVEL_2_PIECE_OR_SECTOR)
        assertNull("Nivel 2 no debe revelar casilla destino", h2.toSquare)
        assertNull("Nivel 2 no debe revelar SAN", h2.san)
        assertTrue("Nivel 2 debe mencionar la pieza o sector", h2.messageEs.contains("peón", ignoreCase = true))
        assertTrue(h2.titleEs.contains("2/3"))

        val h3 = ChessCoachEngine.generateProgressiveHint(board, bestMove, HintLevel.LEVEL_3_EXACT_MOVE)
        assertEquals(Square.parse("e2"), h3.fromSquare)
        assertEquals(Square.parse("e4"), h3.toSquare)
        assertEquals("e4", h3.san)
        assertEquals("e2e4", h3.uci)
        assertTrue(h3.messageEs.contains("e4"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun progressiveHintRejectsIllegalMove() {
        val board = ChessBoard.initial()
        val illegal = Move(Square.parse("e2")!!, Square.parse("e5")!!)
        ChessCoachEngine.generateProgressiveHint(board, illegal, HintLevel.LEVEL_3_EXACT_MOVE)
    }

    @Test
    fun explainsRealHangingPieceBlunderDeterministicallyWithoutIllegalVariants() {
        // Construct a position where White hangs knight on d4 to pawn e5
        val board = ChessBoard.fromFen("rnbqkbnr/ppp2ppp/8/4p3/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 0 3").getOrThrow()
        val hangKnight = board.legalMoves().first { it.toUci() == "f3d4" } // d4 atacado por peón e5, defendido por dama d1 -> atacado por peón = hanging!
        val safeBest = board.legalMoves().first { it.toUci() == "f3e5" }

        val entry = MoveReviewEntry(
            ply = 5,
            moveNumber = 3,
            isWhite = true,
            san = "Nd4",
            uci = hangKnight.toUci(),
            from = hangKnight.from,
            to = hangKnight.to,
            classification = MoveClassification.BLUNDER,
            evalBeforeCpWhite = 80,
            evalAfterCpWhite = -310,
            winProbLoss = 32.0,
            accuracyPercent = 20.0,
            bestMoveSan = "Nxe5",
            bestMoveUci = safeBest.toUci()
        )

        val expl = ChessCoachEngine.explainMoveError(board, hangKnight, entry)
        assertEquals(ErrorMotif.HANGING_PIECE, expl.motif)
        assertTrue(expl.isVerifiedLegalBestMove)
        assertEquals("Nxe5", expl.bestMoveSan)
        assertEquals("f3e5", expl.bestMoveUci)
        assertTrue(expl.reasonEs.contains("d4"))
        assertNotNull(expl.comprehensionQuestionEs)
        assertTrue(expl.voiceScriptEs.contains("Error grave"))

        // Verificar que nunca muestra una variante ilegal si bestMoveUci es inválido
        val corruptedEntry = entry.copy(bestMoveSan = "Qxh8", bestMoveUci = "d1h8")
        val safeExpl = ChessCoachEngine.explainMoveError(board, hangKnight, corruptedEntry)
        assertEquals(false, safeExpl.isVerifiedLegalBestMove)
        assertNull(safeExpl.bestMoveSan)
        assertNull(safeExpl.bestMoveUci)
    }

    @Test
    fun explainsAllowedMateAndMissedMateAndBuildsRecommendation() {
        val board = ChessBoard.fromFen("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4").getOrThrow()
        val missed = board.legalMoves().first { it.toUci() == "h5h4" }
        val mateMove = board.legalMoves().first { it.toUci() == "h5f7" }
        val entry = MoveReviewEntry(
            ply = 7,
            moveNumber = 4,
            isWhite = true,
            san = "Qh4",
            uci = missed.toUci(),
            from = missed.from,
            to = missed.to,
            classification = MoveClassification.MISS,
            evalBeforeCpWhite = null,
            evalAfterCpWhite = 20,
            mateBeforeWhite = 1,
            mateAfterWhite = null,
            winProbLoss = 48.0,
            accuracyPercent = 9.0,
            bestMoveSan = "Qxf7#",
            bestMoveUci = mateMove.toUci()
        )
        val expl = ChessCoachEngine.explainMoveError(board, missed, entry)
        assertEquals(ErrorMotif.MISSED_MATE, expl.motif)
        assertTrue(expl.reasonEs.contains("mate", ignoreCase = true))
        assertTrue(expl.isVerifiedLegalBestMove)

        val rec = ChessCoachEngine.buildRecommendation(
            overallAccuracy = 74.5,
            openingAccuracy = 82.0,
            middlegameAccuracy = 68.0,
            endgameAccuracy = 72.0,
            topWeaknessMotifName = ErrorMotif.HANGING_PIECE.name,
            currentEstimatedElo = 1350
        )
        assertTrue(rec.recommendedDinoLevel in 1..30)
        assertEquals(ErrorMotif.HANGING_PIECE.labelEs, rec.weaknessEs)
        assertTrue(rec.voiceSummaryEs.contains("75") || rec.voiceSummaryEs.contains("74"))
    }
}
