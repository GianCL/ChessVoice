package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.OneTapMoveResolver
import com.chessvoice.core.chess.OneTapMoveResult
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Aut21ShuffleAndOneTapTest {

    @Test
    fun shufflePreservesCountAndCompetitiveResetReturnsToFirstOfSameShuffledList() {
        val original = (0 until 20).map { idx ->
            DinoExercise(
                index = idx,
                title = "Ej ${idx + 1}",
                fen = ChessBoard.INITIAL_FEN,
                sideToMove = Color.WHITE,
                solutionUci = listOf("e2e4"),
                solutionSan = listOf("e4"),
                commentEs = ""
            )
        }
        val shuffledA = DinoTacticsSessionState.shuffleExercises(original, Random(42))
        val shuffledB = DinoTacticsSessionState.shuffleExercises(original, Random(99))

        assertEquals(original.size, shuffledA.size)
        assertEquals(original.map { it.index }.toSet(), shuffledA.map { it.index }.toSet())
        assertNotEquals("El orden barajado debe diferir del original", original.map { it.index }, shuffledA.map { it.index })
        assertNotEquals("Un nuevo intento debe generar otro orden", shuffledA.map { it.index }, shuffledB.map { it.index })

        // En Competitivo, perder vida regresa al índice 0 de ESA misma lista barajada sin reiniciar el cronómetro
        val firstShuffledIndex = shuffledA.first().index
        var session = DinoTacticsSessionState("t_shuf", DinoTacticsMode.COMPETITIVE, shuffledA.size)
        repeat(5) {
            session = session.addElapsed(10_000L).onExerciseSolved()
        }
        assertEquals(5, session.currentIndex)
        assertEquals(50_000L, session.elapsedMs)
        assertFalse(session.hintsAllowed)

        session = session.addElapsed(5_000L).onWrongMove()
        assertEquals(2, session.livesLeft)
        assertEquals(0, session.currentIndex)
        assertEquals(firstShuffledIndex, shuffledA[session.currentIndex].index)
        assertEquals("El cronómetro acumulativo NO debe reiniciarse", 55_000L, session.elapsedMs)
        assertFalse(session.canRequestHint())
    }

    @Test
    fun oneTapMoveResolverHandlesSingleAmbiguousPromotionAndNone() {
        // 1 pieza legal: solo el peón e2 puede ir a e4 en posición inicial
        val initial = ChessBoard.initial()
        val resE4 = OneTapMoveResolver.resolve(initial, Square.parse("e4")!!)
        assertTrue(resE4 is OneTapMoveResult.SingleMove)
        assertEquals("e2e4", (resE4 as OneTapMoveResult.SingleMove).move.toUci())

        // 2 piezas legales: caballo g1 y peón f2 pueden ir a f3 en posición inicial
        val resF3 = OneTapMoveResolver.resolve(initial, Square.parse("f3")!!)
        assertTrue(resF3 is OneTapMoveResult.Ambiguous)
        assertEquals(
            setOf(Square.parse("g1")!!, Square.parse("f2")!!),
            (resF3 as OneTapMoveResult.Ambiguous).candidateOrigins
        )

        // 0 piezas legales: e5 desde posición inicial
        val resNone = OneTapMoveResolver.resolve(initial, Square.parse("e5")!!)
        assertTrue(resNone is OneTapMoveResult.None)

        // 2 piezas legales: torre a1 y rey e1 pueden ir a d1 (el rey bloquea la torre h1)
        val twoRooksBoard = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K2R w - - 0 1").getOrThrow()
        val resAmb = OneTapMoveResolver.resolve(twoRooksBoard, Square.parse("d1")!!)
        assertTrue(resAmb is OneTapMoveResult.Ambiguous)
        assertEquals(
            setOf(Square.parse("a1")!!, Square.parse("e1")!!),
            (resAmb as OneTapMoveResult.Ambiguous).candidateOrigins
        )

        // 1 peón con coronación múltiple: a7->a8
        val promoBoard = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val resPromo = OneTapMoveResolver.resolve(promoBoard, Square.parse("a8")!!)
        assertTrue(resPromo is OneTapMoveResult.Promotion)
        assertEquals(4, (resPromo as OneTapMoveResult.Promotion).moves.size)
    }
}
