package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CoreEngineTest {

    @Test
    fun `uci commands apply UCI_Elo above 1320 and MultiPV Skill Level below 1320`() {
        val lowCmds = UciProtocolCodec.buildConfigureCommands(DifficultyLevel.PRINCIPIANTE_600, threads = 2, hashMb = 32)
        assertTrue("setoption name MultiPV value 8" in lowCmds)
        assertTrue("setoption name UCI_LimitStrength value false" in lowCmds)
        assertTrue("setoption name Skill Level value 0" in lowCmds)
        assertEquals("go depth 2", UciProtocolCodec.buildGoCommand(DifficultyLevel.PRINCIPIANTE_600))

        val midCmds = UciProtocolCodec.buildConfigureCommands(DifficultyLevel.INTERMEDIO_1600, threads = 2, hashMb = 64)
        assertTrue("setoption name UCI_LimitStrength value true" in midCmds)
        assertTrue("setoption name UCI_Elo value 1600" in midCmds)
        assertEquals("go movetime 400", UciProtocolCodec.buildGoCommand(DifficultyLevel.INTERMEDIO_1600))
    }

    @Test
    fun `uci info and bestmove parsing maps cleanly to legal moves`() {
        val board = ChessBoard.initial()
        val line1 = "info depth 12 seldepth 18 multipv 1 score cp 34 nodes 12000 pv e2e4 e7e5 g1f3"
        val line2 = "info depth 12 seldepth 17 multipv 2 score cp 28 nodes 12000 pv d2d4 d7d5"
        val eval1 = UciProtocolCodec.parseInfoLine(board, line1)
        val eval2 = UciProtocolCodec.parseInfoLine(board, line2)
        assertNotNull(eval1)
        assertNotNull(eval2)
        assertEquals("e2e4", eval1!!.move.toUci())
        assertEquals(34, eval1.centipawns)
        assertEquals(2, eval2!!.pvIndex)
        assertEquals("d2d4", eval2.move.toUci())

        assertEquals("e2e4", UciProtocolCodec.parseBestMoveUci("bestmove e2e4 ponder e7e5"))
        assertEquals(null, UciProtocolCodec.parseBestMoveUci("bestmove (none)"))
    }

    @Test
    fun `difficulty move selector respects top move at zero temp and varies at high temp`() {
        val board = ChessBoard.initial()
        val moves = board.legalMoves()
        val e4 = moves.first { it.toUci() == "e2e4" }
        val h3 = moves.first { it.toUci() == "h2h3" }
        val lines = listOf(
            EvaluatedLine(pvIndex = 1, move = e4, centipawns = 40, mateIn = null),
            EvaluatedLine(pvIndex = 2, move = h3, centipawns = -20, mateIn = null)
        )

        val strict = DifficultyMoveSelector.selectMove(DifficultyLevel.CLUB_1350, lines, e4, Random(42))
        assertEquals(e4, strict)

        val picks = (1..40).map {
            DifficultyMoveSelector.selectMove(DifficultyLevel.PRINCIPIANTE_600, lines, e4, Random(it))
        }.toSet()
        assertTrue("High temperature beginner level should vary between candidate PVs", picks.size == 2)
    }
}
