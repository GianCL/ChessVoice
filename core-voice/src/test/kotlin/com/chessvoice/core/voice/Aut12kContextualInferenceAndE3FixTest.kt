package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12kContextualInferenceAndE3FixTest {

    private fun tempLearner(): Pair<File, LocalPronunciationLearner> {
        val f = File.createTempFile("aut12k_learner_", ".json")
        f.deleteOnExit()
        return f to LocalPronunciationLearner(f)
    }

    @Test
    fun `tres 0_35 e tres 0_34 eh tres 0_31 resolves to e2e3 even with poisoned c2c3 learner`() {
        val (tmp, learner) = tempLearner()
        try {
            // Reproducir exactamente la traza real del Redmi Note 10 Pro [23:19:38.107]
            learner.recordConfirmedCorrection("e tres", "peón ce tres")
            learner.recordConfirmedCorrection("tres", "peón ce tres")
            val hyps = listOf(
                AsrHypothesis("tres", 0.35f),
                AsrHypothesis("e tres", 0.34f),
                AsrHypothesis("eh tres", 0.31f)
            )
            val board = ChessBoard.initial()
            val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, 1, learner)
            assertTrue("Debió resolver MoveAttempt para e2e3, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("Debió ser Resolved(e2e3), obtuve: $res", res is MoveResolution.Resolved)
            assertEquals("e2e3", (res as MoveResolution.Resolved).move.toUci())
            assertFalse(
                "0.34 + 0.31 = 0.65 (>= 0.55 y gap 0.65 >= 0.15) debe ejecutarse directo",
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                    VoiceConfirmationMode.DIRECT_MODE,
                    out,
                    hyps,
                    board
                )
            )
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `cuatro 0_39 e cuatro 0_33 eh cuatro 0_28 resolves cleanly to e2e4`() {
        val board = ChessBoard.initial()
        val hyps = listOf(
            AsrHypothesis("cuatro", 0.39f),
            AsrHypothesis("e cuatro", 0.33f),
            AsrHypothesis("eh cuatro", 0.28f)
        )
        val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, 1)
        assertTrue(out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(res is MoveResolution.Resolved)
        assertEquals("e2e4", (res as MoveResolution.Resolved).move.toUci())
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                VoiceConfirmationMode.DIRECT_MODE,
                out,
                hyps,
                board
            )
        )
    }

    @Test
    fun `alfil tres with exactly one legal bishop move to rank 3 resolves it deterministically`() {
        // Alfil blanco en c1, d2 ocupado por peón blanco, b2 vacío -> única jugada de alfil a fila 3: Ba3 (c1->a3)
        val board = ChessBoard.fromFen("4k3/8/8/8/8/8/3P4/2B1K3 w - - 0 1").getOrThrow()
        val out = SpanishChessVoiceParser.parse(board, "alfil tres")
        assertTrue("Esperaba MoveAttempt Resolved, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(res is MoveResolution.Resolved)
        assertEquals("c1a3", (res as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `alfil tres with two legal bishop moves to rank 3 marks ambiguous for safe clarification`() {
        // Alfil blanco en c1 con b2 y d2 vacíos -> Ba3 (c1a3) y Be3 (c1e3) ambos en fila 3
        val board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/2B1K3 w - - 0 1").getOrThrow()
        val out = SpanishChessVoiceParser.parse(board, "alfil tres")
        assertTrue("Esperaba MoveAttempt Ambiguous, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue("Esperaba Ambiguous con 2 jugadas: $res", res is MoveResolution.Ambiguous)
        val ucis = (res as MoveResolution.Ambiguous).candidates.map { it.toUci() }.toSet()
        assertEquals(setOf("c1a3", "c1e3"), ucis)
    }

    @Test
    fun `caballo tres with zero legal knight moves to rank 3 rejects cleanly`() {
        // Caballo blanco en g8, sin acceso legal a fila 3
        val board = ChessBoard.fromFen("4k1N1/8/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val out = SpanishChessVoiceParser.parse(board, "caballo tres")
        assertTrue("Esperaba MoveAttempt Invalid, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals(MoveResolution.Invalid, (out as VoiceUtteranceOutcome.MoveAttempt).resolution)
    }

    @Test
    fun `partial piece plus file alfil ce requires 0_72f confidence in DIRECT_MODE`() {
        // Alfil en f1 tras e4 e5 -> Bc4 es la única jugada legal de alfil a la columna c
        val board = ChessBoard.fromFen("rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3").getOrThrow()
        val lowConf = listOf(AsrHypothesis("alfil ce", 0.62f))
        val outLow = SpanishChessVoiceParser.parseWithAlternatives(board, lowConf, 3)
        assertTrue(outLow is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue(
            "0.62f < 0.72f debe pedir repetir/confirmar para <pieza> <columna>",
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                VoiceConfirmationMode.DIRECT_MODE,
                outLow,
                lowConf,
                board
            )
        )

        val highConf = listOf(AsrHypothesis("alfil ce", 0.80f))
        val outHigh = SpanishChessVoiceParser.parseWithAlternatives(board, highConf, 3)
        assertTrue(outHigh is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("f1c4", ((outHigh as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertFalse(
            "0.80f >= 0.72f debe resolver directamente <pieza> <columna> única",
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                VoiceConfirmationMode.DIRECT_MODE,
                outHigh,
                highConf,
                board
            )
        )
    }

    @Test
    fun `isolated rank word tres without piece or file never invents a move`() {
        val board = ChessBoard.initial()
        val out = SpanishChessVoiceParser.parse(board, "tres")
        assertTrue("Palabra suelta 'tres' no debe inventar jugada: $out", out is VoiceUtteranceOutcome.Unrecognized)
    }
}
