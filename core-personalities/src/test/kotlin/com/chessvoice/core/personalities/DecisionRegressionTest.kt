package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.*
import com.chessvoice.core.personalities.EngineBackedPersonalitySelector.ExchangeEvidence
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class DecisionRegressionTest {
    private val board = ChessBoard.initial()
    private val selector = EngineBackedPersonalitySelector(LocalAlphaBetaEngine())
    private val profile = BuiltInPersonalities.ATACANTE

    private fun line(uci: String, index: Int, score: Int) = EvaluatedLine(
        index, board.legalMoves().first { it.toUci() == uci }, score, null, engineId = STOCKFISH_ID
    )

    @Test fun limitedEngineKeepsItsHandicapWithoutSecondLottery() {
        val anchor = line("h2h3", 1, -110)
        val stronger = line("e2e4", 2, 50)
        repeat(20) {
            assertEquals(anchor, selector.selectStyledLine(board, listOf(stronger, anchor),
                profile.copy(humanNoiseCp = 2000), Random(it)))
        }
    }

    @Test fun unknownScoreAndForcedLossAreHandledSeparately() {
        val unknown = line("d2d4", 1, 0).copy(centipawns = null)
        val other = line("e2e4", 2, 30)
        assertEquals(unknown, selector.selectStyledLine(board, listOf(unknown, other), profile))
        assertEquals(other, selector.selectStyledLine(board, listOf(unknown.copy(mateIn = -2), other), profile))
    }

    @Test fun masterCanChooseAnEquivalentAlternativeButNotAnExpensiveOne() {
        val master = BuiltInPersonalities.MAESTRO
        assertTrue(master.toEngineSearchConfig().multiPv >= 2)
        assertTrue(master.copy(multiPvBreadth = 1).toEngineSearchConfig().multiPv >= 2)
        val quiet = line("h2h3", 1, 10)
        val active = line("g1f3", 2, 9)
        assertEquals(active, selector.selectStyledLine(board, listOf(quiet, active), master))
        assertEquals(quiet, selector.selectStyledLine(board, listOf(quiet, active.copy(centipawns = -80)), master))
    }

    @Test fun clockBudgetRespectsPressureAndUnlimitedMode() {
        val sensitive = profile.copy(timePressureSensitivity = 100, thinkingTimeMultiplier = 1f)
        val quiet = sensitive.copy(timePressureSensitivity = 0)
        assertEquals(550L, sensitive.toEngineSearchConfig(550).moveTimeMs)
        assertTrue(sensitive.toEngineSearchConfig(550, remainingTimeMs = 1200).moveTimeMs!! <
            quiet.toEngineSearchConfig(550, remainingTimeMs = 1200).moveTimeMs!!)
        val tiny = sensitive.toEngineSearchConfig(550, remainingTimeMs = 15)
        assertEquals("go movetime 1", UciProtocolCodec.buildGoCommand(tiny))
        assertTrue(runCatching { sensitive.toEngineSearchConfig(550, remainingTimeMs = 0) }.isFailure)
    }

    @Test fun onlyLegalRecapturesProvideExchangeEvidence() {
        val position = ChessBoard.fromFen("r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4").getOrThrow()
        val move = position.legalMoves().first { it.toUci() == "c4f7" }
        val sacrifice = EvaluatedLine(1, move, 5, null, principalVariationUci = listOf("c4f7", "e8f7"))
        assertEquals(ExchangeEvidence.MATERIAL_INVESTMENT, selector.exchangeEvidence(position, sacrifice))
        assertEquals(ExchangeEvidence.NONE, selector.exchangeEvidence(position,
            sacrifice.copy(principalVariationUci = listOf("c4f7", "a7a6"))))
        val queens = ChessBoard.fromFen("3qk3/8/8/8/8/8/8/3QK3 w - - 0 1").getOrThrow()
        val trade = EvaluatedLine(1, queens.legalMoves().first { it.toUci() == "d1d8" }, 0, null,
            principalVariationUci = listOf("d1d8", "e8d8"))
        assertEquals(ExchangeEvidence.EVEN_TRADE, selector.exchangeEvidence(queens, trade))
    }

    @Test fun bookFallbackAndEmptySearchHaveDifferentOutcomes() = runTest {
        val book = selector.chooseMoveWithDetails(board.toFen(), emptyList(), profile)
        assertEquals("book:book_attacking", book.sourceId)
        val noBook = profile.copy(openingBookId = null, searchDepthCap = 1)
        val backup = selector.chooseMoveWithDetails(board.toFen(), emptyList(), noBook)
        assertEquals(KOTLIN_ENGINE_ID, backup.sourceId)
        val empty = object : ChessEngineGateway by LocalAlphaBetaEngine() {
            override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig) = emptyList<EvaluatedLine>()
        }
        val result = runCatching {
            EngineBackedPersonalitySelector(empty).chooseMoveWithDetails(board.toFen(), emptyList(), noBook)
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }
}
