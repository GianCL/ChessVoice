package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12jVoskCleanupAndNBestFixTest {

    private val initialBoard = ChessBoard.initial()

    private fun tempLearner(): Pair<File, LocalPronunciationLearner> {
        val f = File.createTempFile("aut12j_learner_", ".json")
        f.deleteOnExit()
        return f to LocalPronunciationLearner(f)
    }

    @Test
    fun `de cuatro with 1_00 resolves directly to d2d4 even with conflicting learned preference`() {
        val (tmp, learner) = tempLearner()
        try {
            // Simular un aprendizaje previo contaminado que causaba "¿Peón e cuatro o peón de cuatro?"
            learner.recordConfirmedCorrection("de cuatro", "peón e cuatro")
            val hyps = listOf(AsrHypothesis("de cuatro", 1.0f))

            val outcome = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, hyps, 1, learner)
            assertTrue("Esperaba MoveAttempt Resolved, obtuve: $outcome", outcome is VoiceUtteranceOutcome.MoveAttempt)
            val res = (outcome as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("No debe degradar 'de cuatro'=1.00 a ambigua: $res", res is MoveResolution.Resolved)
            assertEquals("d2d4", (res as MoveResolution.Resolved).move.toUci())
            assertFalse(
                "DIRECT_MODE no debe pedir confirmar 'de cuatro'=1.00",
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                    VoiceConfirmationMode.DIRECT_MODE,
                    outcome,
                    hyps,
                    initialBoard
                )
            )
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `e tres dispersed across e tres tres and eh tres aggregates to e2e3 without c3 ambiguity`() {
        val (tmp, learner) = tempLearner()
        try {
            // Simular el escenario exacto reportado en las trazas físicas del teléfono
            learner.recordConfirmedCorrection("e tres", "peón ce tres")
            val hyps = listOf(
                AsrHypothesis("e tres", 0.34f),
                AsrHypothesis("tres", 0.34f),
                AsrHypothesis("eh tres", 0.32f)
            )

            val (mass, counts) = SpanishChessVoiceParser.aggregateMoveConfidenceMass(initialBoard, hyps)
            val e3Move = initialBoard.legalMoves().first { it.toUci() == "e2e3" }
            assertEquals(0.66f, mass[e3Move] ?: 0f, 0.001f)
            assertEquals(2, counts[e3Move])

            val outcome = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, hyps, 1, learner)
            assertTrue("Esperaba MoveAttempt Resolved para e2e3, obtuve: $outcome", outcome is VoiceUtteranceOutcome.MoveAttempt)
            val res = (outcome as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue(res is MoveResolution.Resolved)
            assertEquals("e2e3", (res as MoveResolution.Resolved).move.toUci())
            assertFalse(
                "0.34 + 0.32 = 0.66 (>= 0.55 y gap 0.66 >= 0.15) debe ejecutarse en DIRECT_MODE",
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                    VoiceConfirmationMode.DIRECT_MODE,
                    outcome,
                    hyps,
                    initialBoard
                )
            )
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `e cuatro dispersed with eh cuatro aggregates cleanly to e2e4`() {
        val hyps = listOf(
            AsrHypothesis("e cuatro", 0.33f),
            AsrHypothesis("cuatro", 0.34f),
            AsrHypothesis("eh cuatro", 0.33f)
        )
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, hyps, 1)
        assertTrue(outcome is VoiceUtteranceOutcome.MoveAttempt)
        val res = (outcome as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(res is MoveResolution.Resolved)
        assertEquals("e2e4", (res as MoveResolution.Resolved).move.toUci())
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                VoiceConfirmationMode.DIRECT_MODE,
                outcome,
                hyps,
                initialBoard
            )
        )
    }

    @Test
    fun `low confidence tie de cuatro 0_48 vs e cuatro 0_45 still asks confirmation`() {
        val hyps = listOf(
            AsrHypothesis("de cuatro", 0.48f),
            AsrHypothesis("e cuatro", 0.45f)
        )
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, hyps, 1)
        assertTrue(
            "Empate real de baja confianza debe pedir confirmación (0.55f / gap 0.15f intacto): $outcome",
            outcome is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                    VoiceConfirmationMode.DIRECT_MODE,
                    outcome,
                    hyps,
                    initialBoard
                )
        )
    }

    @Test
    fun `repite jugada without article la is recognized and included in Vosk compact grammar`() {
        val out = SpanishChessVoiceParser.parse(initialBoard, "repite jugada")
        assertTrue("Esperaba Command, obtuve: $out", out is VoiceUtteranceOutcome.Command)
        assertEquals(VoiceCommand.REPEAT_LAST_MOVE, (out as VoiceUtteranceOutcome.Command).command)

        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue("La gramática compacta de Vosk debe incluir \"repite jugada\"", grammar.contains("\"repite jugada\""))
    }

    @Test
    fun `all 17 AUT-12G working commands have zero regression`() {
        data class Check(val fen: String, val phrase: String, val expected: String, val isCommand: Boolean = false)

        val initFen = ChessBoard.INITIAL_FEN
        val afterE4E5 = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
        val bishopC4Fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
        val castleFen = "r3k2r/pppp1ppp/2n2n2/4p3/2B1P3/2N2N2/PPPP1PPP/R3K2R w KQkq - 4 5"
        val rookE1Fen = "4k3/8/8/8/8/8/8/R5K1 w - - 0 1"
        val exd5Fen = "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1"
        val knightCapFen = "4k3/8/8/3p4/4P3/4N3/8/4K3 w - - 0 1"
        val bishopCapKnightFen = "4k3/8/8/3n4/4B3/8/8/4K3 w - - 0 1"
        val queenCapRookFen = "4k3/8/8/3r4/3Q4/8/8/4K3 w - - 0 1"
        val bishopCapRookFen = "4k3/8/8/3r4/4B3/8/8/4K3 w - - 0 1"

        val checks = listOf(
            Check(initFen, "de cuatro", "d2d4"),
            Check(initFen, "caballo efe tres", "g1f3"),
            Check(bishopC4Fen, "alfil ce cuatro", "f1c4"),
            Check(afterE4E5, "dama hache cinco", "d1h5"),
            Check(rookE1Fen, "torre e uno", "a1e1"),
            Check(exd5Fen, "e por de cinco", "e4d5"),
            Check(knightCapFen, "caballo por peón", "e3d5"),
            Check(bishopCapKnightFen, "alfil por caballo", "e4d5"),
            Check(queenCapRookFen, "dama por torre", "d4d5"),
            Check(bishopCapRookFen, "come la torre con el alfil", "e4d5"),
            Check(castleFen, "enroque corto", "e1g1"),
            Check(castleFen, "enroque largo", "e1c1"),
            Check(initFen, "retrocede", VoiceCommand.UNDO_MOVE.name, isCommand = true),
            Check(initFen, "repite jugada", VoiceCommand.REPEAT_LAST_MOVE.name, isCommand = true),
            Check(initFen, "nueva partida", VoiceCommand.NEW_GAME.name, isCommand = true),
            Check(initFen, "ver posición", VoiceCommand.SHOW_POSITION.name, isCommand = true),
            Check(initFen, "ocultar posición", VoiceCommand.HIDE_POSITION.name, isCommand = true)
        )

        for (c in checks) {
            val b = ChessBoard.fromFen(c.fen).getOrThrow()
            val out = SpanishChessVoiceParser.parse(b, c.phrase)
            if (c.isCommand) {
                assertTrue("Falló comando «${c.phrase}»: $out", out is VoiceUtteranceOutcome.Command)
                assertEquals("Comando inesperado para «${c.phrase}»", c.expected, (out as VoiceUtteranceOutcome.Command).command.name)
            } else {
                assertTrue("Falló jugada «${c.phrase}»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
                val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
                assertTrue("No resolvió «${c.phrase}»: $res", res is MoveResolution.Resolved)
                assertEquals("UCI inesperado para «${c.phrase}»", c.expected, (res as MoveResolution.Resolved).move.toUci())
            }
        }
    }
}
