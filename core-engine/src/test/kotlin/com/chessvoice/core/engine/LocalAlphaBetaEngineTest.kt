package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAlphaBetaEngineTest {

    @Test fun exhaustedBudgetDoesNotInventAnEvaluation() = runTest {
        var clock = 0L
        val engine = LocalAlphaBetaEngine(nanoTime = { clock += 2_000_000L; clock })
        val result = engine.evaluatePosition(ChessBoard.INITIAL_FEN,
            EngineSearchConfig(moveTimeMs = 1L, multiPv = 4)).single()
        assertTrue(result.move in ChessBoard.initial().legalMoves())
        assertEquals(KOTLIN_ENGINE_ID, result.engineId)
        assertTrue(result.centipawns == null && result.mateIn == null)
    }

    @Test fun partialDepthReturnsLastCompleteRanking() = runTest {
        var calls = 0
        val engine = LocalAlphaBetaEngine(nanoTime = { if (++calls < 50) 0L else 2_000_000L })
        val config = EngineSearchConfig(depthLimit = 4, multiPv = 5, moveTimeMs = 1L)
        val expected = LocalAlphaBetaEngine().evaluatePosition(ChessBoard.INITIAL_FEN,
            config.copy(depthLimit = 1, moveTimeMs = null))
        assertEquals(expected, engine.evaluatePosition(ChessBoard.INITIAL_FEN, config))
    }

    @Test
    fun findsMateInOne() = runTest {
        val engine = LocalAlphaBetaEngine()
        val fen = "6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1"
        val lines = engine.evaluatePosition(
            fen = fen,
            config = EngineSearchConfig(depthLimit = 2, moveTimeMs = 1500L)
        )
        assertTrue(lines.isNotEmpty())
        assertEquals("d1d8", lines.first().move.toUci())
        assertEquals(1, lines.first().mateIn)
    }

    @Test
    fun capturesFreeQueen() = runTest {
        val engine = LocalAlphaBetaEngine()
        val fen = "4k3/8/8/3q4/8/8/3R4/4K3 w - - 0 1"
        val lines = engine.evaluatePosition(
            fen = fen,
            config = EngineSearchConfig(depthLimit = 2, moveTimeMs = 1500L)
        )
        assertTrue(lines.isNotEmpty())
        assertEquals("d2d5", lines.first().move.toUci())
    }

    @Test
    fun returnsLegalMoveFromStartPositionForAllDifficulties() = runTest {
        val engine = LocalAlphaBetaEngine()
        val board = ChessBoard.initial()
        val legal = board.legalMoves().toSet()

        for (level in DifficultyLevel.entries) {
            val lines = engine.evaluatePosition(
                fen = ChessBoard.INITIAL_FEN,
                config = EngineSearchConfig(
                    depthLimit = (level.searchDepth ?: 3).coerceAtMost(3),
                    moveTimeMs = 300L,
                    multiPv = level.multiPv,
                    skillLevel = level.skillLevel
                )
            )
            assertTrue("Expected non-empty line for $level", lines.isNotEmpty())
            assertTrue("Move must be legal for $level", lines.first().move in legal)
        }
    }
}
