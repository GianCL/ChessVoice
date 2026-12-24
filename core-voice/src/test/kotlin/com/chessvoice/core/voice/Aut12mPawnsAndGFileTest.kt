package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12mPawnsAndGFileTest {

    private val initialBoard = ChessBoard.initial()

    @Test
    fun `dispersed short pawn variants across all 8 files aggregate cleanly`() {
        val cases = listOf(
            listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("a cuatro", 0.34f), AsrHypothesis("ah cuatro", 0.32f)) to "a2a4",
            listOf(AsrHypothesis("tres", 0.35f), AsrHypothesis("be tres", 0.34f), AsrHypothesis("ve tres", 0.31f)) to "b2b3",
            listOf(AsrHypothesis("cinco", 0.35f), AsrHypothesis("ce cinco", 0.34f), AsrHypothesis("se cinco", 0.31f)) to "c2c4", // check c4 below!
            listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("de cuatro", 0.66f)) to "d2d4",
            listOf(AsrHypothesis("tres", 0.35f), AsrHypothesis("e tres", 0.34f), AsrHypothesis("eh tres", 0.31f)) to "e2e3",
            listOf(AsrHypothesis("cuatro", 0.39f), AsrHypothesis("e cuatro", 0.33f), AsrHypothesis("he cuatro", 0.28f)) to "e2e4",
            listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("efe cuatro", 0.66f)) to "f2f4",
            listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("ge cuatro", 0.34f), AsrHypothesis("je cuatro", 0.32f)) to "g2g4",
            listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("hache cuatro", 0.34f), AsrHypothesis("ache cuatro", 0.32f)) to "h2h4"
        )
        // Ajustar caso c5 usando tablero donde c4->c5 sea legal
        val c5Board = ChessBoard.fromFen("4k3/8/8/8/2P5/8/8/4K3 w - - 0 1").getOrThrow()
        for ((hyps, expectedUci) in cases) {
            val board = if (expectedUci == "c2c4") c5Board else initialBoard
            val expected = if (expectedUci == "c2c4") "c4c5" else expectedUci
            val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, 1)
            assertTrue("Debió resolver $expected para $hyps, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("No resolvió $expected para $hyps: $res", res is MoveResolution.Resolved)
            assertEquals("UCI erróneo para $hyps", expected, (res as MoveResolution.Resolved).move.toUci())
            if (hyps.count { it.text != "cuatro" && it.text != "tres" && it.text != "cinco" } >= 2 || hyps.maxOf { it.confidence } >= 0.55f) {
                assertFalse(
                    "DIRECT_MODE no debe pedir Repite cuando la masa agregada >= 0.55f y gap >= 0.15f: $hyps",
                    SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                        VoiceConfirmationMode.DIRECT_MODE,
                        out,
                        hyps,
                        board
                    )
                )
            }
        }
    }

    @Test
    fun `g file pawns captures and piece moves resolve consistently`() {
        // Peones en g
        mapOf(
            "ge tres" to "g2g3",
            "je tres" to "g2g3",
            "ge cuatro" to "g2g4",
            "je cuatro" to "g2g4",
            "peón ge tres" to "g2g3",
            "peón ge cuatro" to "g2g4"
        ).forEach { (phrase, uci) ->
            val out = SpanishChessVoiceParser.parse(initialBoard, phrase)
            assertEquals(uci, ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        }

        val g5Board = ChessBoard.fromFen("4k3/8/8/8/6P1/8/8/4K3 w - - 0 1").getOrThrow()
        assertEquals("g4g5", ((SpanishChessVoiceParser.parse(g5Board, "ge cinco") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val g6Board = ChessBoard.fromFen("4k3/8/8/6P1/8/8/8/4K3 w - - 0 1").getOrThrow()
        assertEquals("g5g6", ((SpanishChessVoiceParser.parse(g6Board, "ge seis") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Capturas gxf6 y gxh6
        val gxf6Board = ChessBoard.fromFen("4k3/8/5p1p/6P1/8/8/8/4K3 w - - 0 1").getOrThrow()
        listOf("ge por efe seis", "ge equis efe seis", "je por efe seis", "gxf6", "peón ge por efe seis")
            .forEach { phrase ->
                val out = SpanishChessVoiceParser.parse(gxf6Board, phrase)
                assertTrue("Falló captura «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
                assertEquals("g5f6", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
            }
        val gxh6Out = SpanishChessVoiceParser.parse(gxf6Board, "ge por hache seis")
        assertEquals("g5h6", ((gxh6Out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Piezas en columna g
        val knightG3Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/4K1N1 w - - 0 1").getOrThrow()
        val bishopG5Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/2B1K3 w - - 0 1").getOrThrow()
        val queenG4Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/3QK3 w - - 0 1").getOrThrow()
        val rookG1Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 0 1").getOrThrow()

        assertEquals("g1h3", ((SpanishChessVoiceParser.parse(knightG3Board, "caballo hache tres") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val knightToG3 = ChessBoard.fromFen("4k3/8/8/8/5N2/8/8/4K3 w - - 0 1").getOrThrow()
        assertEquals("f4g2", ((SpanishChessVoiceParser.parse(knightToG3, "caballo ge dos") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val knightE2ToG3 = ChessBoard.fromFen("4k3/8/8/8/8/8/4N3/4K3 w - - 0 1").getOrThrow()
        assertEquals("e2g3", ((SpanishChessVoiceParser.parse(knightE2ToG3, "caballo ge tres") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertEquals("c1g5", ((SpanishChessVoiceParser.parse(bishopG5Board, "alfil ge cinco") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertEquals("d1g4", ((SpanishChessVoiceParser.parse(queenG4Board, "dama ge cuatro") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val rookToG1 = ChessBoard.fromFen("4k3/8/8/8/8/8/8/4KR2 w - - 0 1").getOrThrow()
        assertEquals("f1g1", ((SpanishChessVoiceParser.parse(rookToG1, "torre ge uno") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertTrue(rookG1Board.legalMoves().isNotEmpty())
    }

    @Test
    fun `negative safety ties between adjacent files and isolated ranks demand repeat`() {
        val deTie = listOf(AsrHypothesis("de cuatro", 0.48f), AsrHypothesis("e cuatro", 0.45f))
        val outDe = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, deTie, 1)
        assertTrue(
            "0.48 vs 0.45 (de/e) debe pedir confirmación/Repite",
            outDe is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outDe, deTie, initialBoard)
        )

        val gfTie = listOf(AsrHypothesis("ge cuatro", 0.48f), AsrHypothesis("efe cuatro", 0.45f))
        val outGf = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, gfTie, 1)
        assertTrue(
            "0.48 vs 0.45 (ge/efe) debe pedir confirmación/Repite",
            outGf is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outGf, gfTie, initialBoard)
        )

        val isolated = SpanishChessVoiceParser.parse(initialBoard, "cuatro")
        assertTrue("Palabra suelta 'cuatro' debe ser Unrecognized (Repite)", isolated is VoiceUtteranceOutcome.Unrecognized)
    }

    @Test
    fun `compact Vosk grammar includes g file phrases and stays under 10 KB`() {
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val bytes = grammar.toByteArray(Charsets.UTF_8).size
        assertTrue("Gramática compacta debe ser < 10 KB (actual: $bytes B)", bytes < 10_240)
        listOf(
            "\"a cuatro\"", "\"ah cuatro\"",
            "\"ge cuatro\"", "\"je cuatro\"", "\"ge tres\"",
            "\"ge por efe seis\"", "\"je por efe seis\"", "\"ge por hache seis\"",
            "\"alfil ge cinco\"", "\"dama ge cuatro\"", "\"torre ge uno\"", "\"caballo ge tres\""
        ).forEach { token ->
            assertTrue("Falta en gramática compacta: $token", grammar.contains(token))
        }
    }
}
