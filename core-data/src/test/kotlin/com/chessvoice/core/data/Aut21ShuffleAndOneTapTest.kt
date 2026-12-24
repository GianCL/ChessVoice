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
    fun uniqueDeckQueueNeverRepeatsAndWrongMoveRetriesSameExercise() {
        val original = (0 until 55).map { idx ->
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
        // Incluso con duplicados en entrada, la cola los deduplica y no repite hasta completar los 55
        val withDupes = original + original.take(5)
        val queueA = DinoTacticsSessionState.buildUniqueDeckQueue(withDupes, random = Random(42))
        val queueB = DinoTacticsSessionState.buildUniqueDeckQueue(withDupes, previousFirstIndex = queueA.first().index, random = Random(99))

        assertEquals(55, queueA.size)
        assertEquals(55, queueA.map { it.index }.toSet().size)
        assertNotEquals("El orden barajado debe diferir del original", original.map { it.index }, queueA.map { it.index })
        assertNotEquals("Un nuevo intento debe evitar el mismo ejercicio inicial", queueA.first().index, queueB.first().index)

        // En Competitivo, perder vida mantiene al alumno en el MISMO ejercicio sin repetir los ya resueltos
        var session = DinoTacticsSessionState("t_shuf", DinoTacticsMode.COMPETITIVE, queueA.size)
        val seenIndices = mutableListOf<Int>()
        repeat(5) {
            seenIndices.add(queueA[session.currentIndex].index)
            session = session.addElapsed(10_000L).onExerciseSolved()
        }
        assertEquals(5, seenIndices.toSet().size)
        assertEquals(5, session.currentIndex)
        assertEquals(50_000L, session.elapsedMs)
        assertFalse(session.hintsAllowed)

        val retryExerciseId = queueA[session.currentIndex].index
        session = session.addElapsed(5_000L).onWrongMove()
        assertEquals(2, session.livesLeft)
        assertEquals("Debe permanecer en el mismo ejercicio 5 para reintentarlo", 5, session.currentIndex)
        assertEquals(retryExerciseId, queueA[session.currentIndex].index)
        assertEquals("El cronómetro acumulativo NO debe reiniciarse", 55_000L, session.elapsedMs)
        assertFalse(session.canRequestHint())
    }

    @Test
    fun oneTapMoveResolverBlocksAutoMoveWhenPieceIsAlreadySelected() {
        val initial = ChessBoard.initial()
        val selectedPawnE2 = Square.parse("e2")!!
        // Con una pieza ya seleccionada, tocar otra casilla (a4, destino de otra pieza) NO debe moverla sola
        val blocked = OneTapMoveResolver.resolve(initial, Square.parse("a4")!!, selectedSquare = selectedPawnE2)
        assertEquals(OneTapMoveResult.None, blocked)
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
