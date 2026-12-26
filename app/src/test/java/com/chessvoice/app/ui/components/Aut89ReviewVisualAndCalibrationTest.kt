package com.chessvoice.app.ui.components

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.GameReviewAnalyzer
import com.chessvoice.core.engine.MoveClassification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut89ReviewVisualAndCalibrationTest {

    @Test
    fun verifiesAllExpectedPointCutoffsAndLichessWinProbabilityFormula() {
        assertEquals(MoveClassification.BEST, GameReviewAnalyzer.classifyByWinProbLoss(0.0))
        assertEquals(MoveClassification.EXCELLENT, GameReviewAnalyzer.classifyByWinProbLoss(1.5))
        assertEquals(MoveClassification.EXCELLENT, GameReviewAnalyzer.classifyByWinProbLoss(2.0))
        assertEquals(MoveClassification.GOOD, GameReviewAnalyzer.classifyByWinProbLoss(5.0))
        assertEquals(MoveClassification.INACCURACY, GameReviewAnalyzer.classifyByWinProbLoss(10.0))
        assertEquals(MoveClassification.MISTAKE, GameReviewAnalyzer.classifyByWinProbLoss(20.0))
        assertEquals(MoveClassification.BLUNDER, GameReviewAnalyzer.classifyByWinProbLoss(20.1))

        assertEquals(50.0, GameReviewAnalyzer.winProbabilityPercent(0), 0.001)
        assertTrue(GameReviewAnalyzer.winProbabilityPercent(300) > 70.0)
        assertTrue(GameReviewAnalyzer.winProbabilityPercent(-300) < 30.0)
    }

    @Test
    fun preventsFalseBrilliantWithoutRealSacrificeAndFormatsAllTenSpanishLabels() {
        val start = ChessBoard.initial()
        val e4 = start.legalMoves().first { it.toUci() == "e2e4" }
        val d4 = start.legalMoves().first { it.toUci() == "d2d4" }
        val best = EvaluatedLine(1, e4, centipawns = 250, mateIn = null)
        val second = EvaluatedLine(2, d4, centipawns = 240, mateIn = null)
        val entry = GameReviewAnalyzer.classifyMove(
            boardBefore = start,
            playedMove = e4,
            isBookMove = false,
            bestLineBefore = best,
            secondLineBefore = second,
            evalAfterCpWhite = 250,
            evalAfterMateWhite = null
        )
        assertNotEquals(MoveClassification.BRILLIANT, entry.classification)
        assertEquals(MoveClassification.BEST, entry.classification)

        assertEquals(10, MoveClassification.entries.size)
        for (cat in MoveClassification.entries) {
            assertTrue(cat.labelEs.isNotBlank())
            val fake = entry.copy(classification = cat)
            assertTrue(MoveReviewCommentFormatter.formatShortCommentEs(fake).isNotBlank())
        }

        val summary = GameReviewAnalyzer.summarizeReview(
            listOf(
                entry.copy(classification = MoveClassification.BEST),
                entry.copy(classification = MoveClassification.MISTAKE, bestMoveSan = "Nf3"),
                entry.copy(classification = MoveClassification.BLUNDER, bestMoveSan = "Qd2")
            )
        )
        assertEquals(2, MoveReviewCommentFormatter.findNextCriticalPly(summary, 0))
        assertEquals(3, MoveReviewCommentFormatter.findNextCriticalPly(summary, 2))
        assertEquals(2, MoveReviewCommentFormatter.findNextCriticalPly(summary, 3))
    }
}
