package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.engine.FilePuzzleStormStatsStore
import com.chessvoice.core.engine.PuzzleStormEngine
import com.chessvoice.core.engine.StormMoveOutcome
import com.chessvoice.core.engine.StormPhase
import com.chessvoice.core.engine.StormPuzzle
import com.chessvoice.core.engine.StormRatingTier
import com.chessvoice.core.engine.StormStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Aut64PuzzleStormTest {

    private fun simpleMatePuzzle(id: String, rating: Int) = StormPuzzle(
        id = id,
        fen = "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
        movesUci = listOf("e1e8"),
        rating = rating,
        themes = "mateIn1",
        title = "Mate del pasillo $id",
        hasOpponentSetupMove = false
    )

    @Test
    fun lichessSetupMoveIsPreAppliedAndMultiMoveReplyAdvances() {
        val puzzle = StormPuzzle(
            id = "lichess_demo_1",
            fen = ChessBoard.initial().toFen(),
            movesUci = listOf("e2e4", "e7e5", "g1f3", "b8c6"),
            rating = 900,
            hasOpponentSetupMove = true
        )
        val started = PuzzleStormEngine.startRound(listOf(puzzle))
        assertEquals(StormPhase.RUNNING, started.phase)
        assertEquals("e2e4", started.lastMove?.toUci())
        assertEquals(1, started.nextMoveIndex)

        val move1 = started.currentBoard.legalMoves().first { it.toUci() == "e7e5" }
        val step1 = PuzzleStormEngine.submitMove(started, move1)
        assertTrue(step1 is StormMoveOutcome.StepCorrect)
        val afterStep1 = (step1 as StormMoveOutcome.StepCorrect).state
        // g1f3 fue aplicada automáticamente por el motor
        assertEquals("g1f3", afterStep1.lastMove?.toUci())
        assertEquals(3, afterStep1.nextMoveIndex)

        val move2 = afterStep1.currentBoard.legalMoves().first { it.toUci() == "b8c6" }
        val step2 = PuzzleStormEngine.submitMove(afterStep1, move2)
        assertTrue(step2 is StormMoveOutcome.PuzzleSolved)
        val solved = (step2 as StormMoveOutcome.PuzzleSolved).state
        assertEquals(1, solved.solvedCount)
        assertEquals(1, solved.currentCombo)
    }

    @Test
    fun ratingTierProgressionFollowsSolvedThresholds() {
        assertEquals(StormRatingTier.TIER_1, StormRatingTier.forSolvedCount(0))
        assertEquals(StormRatingTier.TIER_1, StormRatingTier.forSolvedCount(4))
        assertEquals(StormRatingTier.TIER_2, StormRatingTier.forSolvedCount(5))
        assertEquals(StormRatingTier.TIER_2, StormRatingTier.forSolvedCount(11))
        assertEquals(StormRatingTier.TIER_3, StormRatingTier.forSolvedCount(12))
        assertEquals(StormRatingTier.TIER_3, StormRatingTier.forSolvedCount(19))
        assertEquals(StormRatingTier.TIER_4, StormRatingTier.forSolvedCount(20))
        assertEquals(StormRatingTier.TIER_4, StormRatingTier.forSolvedCount(35))
    }

    @Test
    fun comboBonusesApplyAt3_5_8_And12() {
        assertEquals(0, PuzzleStormEngine.bonusSecondsForCombo(1))
        assertEquals(0, PuzzleStormEngine.bonusSecondsForCombo(2))
        assertEquals(3, PuzzleStormEngine.bonusSecondsForCombo(3))
        assertEquals(3, PuzzleStormEngine.bonusSecondsForCombo(4))
        assertEquals(5, PuzzleStormEngine.bonusSecondsForCombo(5))
        assertEquals(5, PuzzleStormEngine.bonusSecondsForCombo(7))
        assertEquals(7, PuzzleStormEngine.bonusSecondsForCombo(8))
        assertEquals(7, PuzzleStormEngine.bonusSecondsForCombo(11))
        assertEquals(10, PuzzleStormEngine.bonusSecondsForCombo(12))
        assertEquals(10, PuzzleStormEngine.bonusSecondsForCombo(20))

        val pool = (1..14).map { simpleMatePuzzle("p$it", 900 + it * 80) }
        var state = PuzzleStormEngine.startRound(pool)
        var totalBonusSec = 0
        repeat(12) { idx ->
            val expectedMove = state.currentBoard.legalMoves().first { it.toUci() == "e1e8" }
            val out = PuzzleStormEngine.submitMove(state, expectedMove) as StormMoveOutcome.PuzzleSolved
            totalBonusSec += out.bonusSeconds
            state = out.state
            if (idx == 2) assertEquals(3, out.bonusSeconds)
            if (idx == 4) assertEquals(5, out.bonusSeconds)
            if (idx == 7) assertEquals(7, out.bonusSeconds)
            if (idx == 11) assertEquals(10, out.bonusSeconds)
        }
        assertEquals(12, state.solvedCount)
        assertEquals(12, state.bestComboInRound)
        assertEquals(PuzzleStormEngine.ROUND_DURATION_MS + totalBonusSec * 1_000L, state.remainingMs)
    }

    @Test
    fun wrongMoveSubtracts10SecondsResetsComboAndAdvances() {
        val pool = listOf(simpleMatePuzzle("p1", 900), simpleMatePuzzle("p2", 920))
        var state = PuzzleStormEngine.startRound(pool)
        val winMove = state.currentBoard.legalMoves().first { it.toUci() == "e1e8" }
        state = (PuzzleStormEngine.submitMove(state, winMove) as StormMoveOutcome.PuzzleSolved).state
        assertEquals(1, state.currentCombo)
        val beforeId = state.currentPuzzle?.id
        val beforeMs = state.remainingMs

        val wrongMove = state.currentBoard.legalMoves().first { it.toUci() != "e1e8" }
        val wrongOutcome = PuzzleStormEngine.submitMove(state, wrongMove)
        assertTrue(wrongOutcome is StormMoveOutcome.WrongMove)
        val after = (wrongOutcome as StormMoveOutcome.WrongMove).state
        assertEquals(10, wrongOutcome.penaltySeconds)
        assertEquals(beforeMs - 10_000L, after.remainingMs)
        assertEquals(0, after.currentCombo)
        assertEquals(1, after.failedCount)
        assertTrue(after.currentPuzzle?.id != beforeId)
    }

    @Test
    fun timerReachesZeroAndEndsRound() {
        val state = PuzzleStormEngine.startRound(listOf(simpleMatePuzzle("p1", 900)))
        val ticked = PuzzleStormEngine.tick(state, PuzzleStormEngine.ROUND_DURATION_MS + 5_000L)
        assertEquals(0L, ticked.remainingMs)
        assertEquals(StormPhase.FINISHED, ticked.phase)
        assertEquals("00:00", PuzzleStormEngine.formatTimerMs(ticked.remainingMs))
        val ignored = PuzzleStormEngine.submitMove(ticked, ticked.currentBoard.legalMoves().first())
        assertEquals(StormMoveOutcome.Ignored, ignored)
    }

    @Test
    fun oneTapResolvesSingleLegalMoveAndSelection() {
        val board = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1").getOrThrow()
        // La torre en e1 tiene varios destinos: primer toque selecciona e1
        val (sel1, mv1) = PuzzleStormEngine.resolveOneTap(board, null, Square.parse("e1")!!)
        assertEquals("e1", sel1?.algebraic)
        assertEquals(null, mv1)
        // Segundo toque en e8 ejecuta e1e8
        val (sel2, mv2) = PuzzleStormEngine.resolveOneTap(board, sel1, Square.parse("e8")!!)
        assertEquals(null, sel2)
        assertEquals("e1e8", mv2?.toUci())
    }

    @Test
    fun statsStorePersistsAtomicallyAndMergesCorrectly() {
        val tempDir = Files.createTempDirectory("storm_stats_test").toFile()
        try {
            val file = File(tempDir, "puzzle_storm_stats.json")
            val store = FilePuzzleStormStatsStore(file)
            assertEquals(StormStats(), store.load())

            val finished = PuzzleStormEngine.startRound(listOf(simpleMatePuzzle("p1", 900)))
                .copy(phase = StormPhase.FINISHED, solvedCount = 9, bestComboInRound = 6)
            val merged1 = PuzzleStormEngine.mergeStats(store.load(), finished)
            store.save(merged1)
            assertEquals(StormStats(bestScore = 9, bestStreak = 6, totalSolved = 9), store.load())

            val finished2 = finished.copy(solvedCount = 4, bestComboInRound = 3)
            val merged2 = PuzzleStormEngine.mergeStats(store.load(), finished2)
            store.save(merged2)
            assertEquals(StormStats(bestScore = 9, bestStreak = 6, totalSolved = 13), store.load())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun allBuiltInTacticsPackMovesAreLegalInStormEngine() {
        assertTrue(BuiltInTacticsPack.puzzles.isNotEmpty())
        BuiltInTacticsPack.puzzles.forEach { puzzle ->
            assertTrue("Puzzle ${puzzle.id} sin solución", puzzle.solutionUci.isNotEmpty())
            val board = ChessBoard.fromFen(puzzle.fen).getOrThrow()
            puzzle.solutionUci.forEachIndexed { idx, uci ->
                val mv = board.makeUciMove(uci)
                assertNotNull("Jugada ilegal en ${puzzle.id}[$idx]: $uci", mv)
            }
        }
    }
}
