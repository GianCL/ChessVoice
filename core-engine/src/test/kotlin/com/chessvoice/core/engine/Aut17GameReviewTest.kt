package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias de AUT-CHESSVOICE-17 (`GameReviewAnalyzer`):
 * - Clasificación de `BOOK`, `BEST`, `BRILLIANT`, `GREAT`, `INACCURACY`, `MISTAKE`, `BLUNDER` y `MISS`.
 * - Cálculo determinista de **Precisión %** en rango `0.0..100.0`.
 * - Exportación PGN anotado con símbolos y comentario `{Mejor: ...}`.
 */
class Aut17GameReviewTest {

    @Test
    fun `classifies book best great inaccuracy mistake blunder and miss deterministically`() {
        val start = ChessBoard.initial()
        val e4 = start.legalMoves().first { it.toUci() == "e2e4" }
        val d4 = start.legalMoves().first { it.toUci() == "d2d4" }
        val a3 = start.legalMoves().first { it.toUci() == "a2a3" }
        val f3 = start.legalMoves().first { it.toUci() == "f2f3" }

        val bestE4 = EvaluatedLine(1, e4, centipawns = 30, mateIn = null)
        val secondD4 = EvaluatedLine(2, d4, centipawns = 20, mateIn = null)

        // 1) BOOK
        val bookEntry = GameReviewAnalyzer.classifyMove(start, e4, isBookMove = true, bestLineBefore = bestE4, secondLineBefore = secondD4, evalAfterCpWhite = 25, evalAfterMateWhite = null)
        assertEquals(MoveClassification.BOOK, bookEntry.classification)
        assertEquals("📖", bookEntry.classification.symbol)

        // 2) BEST
        val bestEntry = GameReviewAnalyzer.classifyMove(start, e4, isBookMove = false, bestLineBefore = bestE4, secondLineBefore = secondD4, evalAfterCpWhite = 30, evalAfterMateWhite = null)
        assertEquals(MoveClassification.BEST, bestEntry.classification)
        assertEquals("★", bestEntry.classification.symbol)

        // 3) GREAT (única jugada claramente superior)
        val greatBest = EvaluatedLine(1, e4, centipawns = 320, mateIn = null)
        val greatSecond = EvaluatedLine(2, d4, centipawns = -20, mateIn = null)
        val greatEntry = GameReviewAnalyzer.classifyMove(start, e4, isBookMove = false, bestLineBefore = greatBest, secondLineBefore = greatSecond, evalAfterCpWhite = 320, evalAfterMateWhite = null)
        assertEquals(MoveClassification.GREAT, greatEntry.classification)
        assertEquals("!", greatEntry.classification.symbol)

        // 4) INACCURACY (+30 -> -65 cp => pérdida ~8 wp)
        val inacEntry = GameReviewAnalyzer.classifyMove(start, a3, isBookMove = false, bestLineBefore = bestE4, secondLineBefore = secondD4, evalAfterCpWhite = -65, evalAfterMateWhite = null)
        assertEquals(MoveClassification.INACCURACY, inacEntry.classification)
        assertEquals("?!", inacEntry.classification.symbol)
        assertEquals("e4", inacEntry.bestMoveSan)

        // 5) MISTAKE (+30 -> -150 cp => pérdida ~16 wp)
        val misEntry = GameReviewAnalyzer.classifyMove(start, a3, isBookMove = false, bestLineBefore = bestE4, secondLineBefore = secondD4, evalAfterCpWhite = -150, evalAfterMateWhite = null)
        assertEquals(MoveClassification.MISTAKE, misEntry.classification)
        assertEquals("?", misEntry.classification.symbol)

        // 6) BLUNDER (+30 -> -450 cp => pérdida ~37 wp)
        val blunEntry = GameReviewAnalyzer.classifyMove(start, f3, isBookMove = false, bestLineBefore = bestE4, secondLineBefore = secondD4, evalAfterCpWhite = -450, evalAfterMateWhite = null)
        assertEquals(MoveClassification.BLUNDER, blunEntry.classification)
        assertEquals("??", blunEntry.classification.symbol)

        // 7) MISS (dejar escapar mate forzado o gran ventaja >= +400 -> +10 cp)
        val mateBest = EvaluatedLine(1, e4, centipawns = null, mateIn = 2)
        val missEntry = GameReviewAnalyzer.classifyMove(start, a3, isBookMove = false, bestLineBefore = mateBest, secondLineBefore = secondD4, evalAfterCpWhite = 10, evalAfterMateWhite = null)
        assertEquals(MoveClassification.MISS, missEntry.classification)
        assertEquals("×", missEntry.classification.symbol)

        // Resumen y Precisión % en 0..100 + PGN anotado
        val summary = GameReviewAnalyzer.summarizeReview(listOf(bookEntry, bestEntry, inacEntry, misEntry, blunEntry, missEntry))
        assertTrue("Precisión blancas fuera de 0..100: ${summary.whiteAccuracy}", summary.whiteAccuracy in 0.0..100.0)
        assertTrue("Precisión negras fuera de 0..100: ${summary.blackAccuracy}", summary.blackAccuracy in 0.0..100.0)
        assertTrue(summary.criticalMoments.isNotEmpty())
        assertEquals(summary.entries.size + 1, summary.evalPointsWhiteCp.size)

        val pgn = GameReviewAnalyzer.exportAnnotatedPgn("Revisión de prueba", "Usuario", "Indominus Rex", "0-1", summary)
        assertTrue(pgn.contains("[WhiteAccuracy"))
        assertTrue(pgn.contains("??"))
        assertTrue(pgn.contains("?!"))
        assertTrue(pgn.contains("{Error grave. Mejor: e4}"))

        val spoken = GameReviewAnalyzer.buildVoiceSummaryEs(summary)
        assertTrue(spoken.contains("Precisión de blancas"))
        assertTrue(spoken.contains("Momento crítico"))
    }
}
