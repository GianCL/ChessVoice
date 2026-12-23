package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12oRealReportFixesTest {

    private fun assertDirectResolved(
        expectedUci: String,
        fen: String,
        hyps: List<AsrHypothesis>,
        moveNumber: Int = 1
    ) {
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, moveNumber)
        assertTrue("Se esperaba MoveAttempt para $expectedUci ($hyps), obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue("Se esperaba Resolved para $expectedUci ($hyps), obtuve: $res", res is MoveResolution.Resolved)
        assertEquals("UCI incorrecto para $hyps", expectedUci, (res as MoveResolution.Resolved).move.toUci())
        assertFalse(
            "DIRECT_MODE debe ejecutar $expectedUci sin pedir Repite: $hyps",
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, out, hyps, board)
        )
    }

    @Test
    fun `all 6 real Xiaomi M2101K6G failure report events resolve cleanly in DIRECT_MODE`() {
        // 1a. d vs b/v — captura c4d5 (Bxd5) única legal
        assertDirectResolved(
            expectedUci = "c4d5",
            fen = "rnb1k2r/2pp1p1p/2qb4/p2np1p1/2B1P3/3PBN2/PPP2PPP/R2Q1RK1 w kq - 0 11",
            hyps = listOf(
                AsrHypothesis("alfil por be cinco", 0.38f),
                AsrHypothesis("alfil por de cinco", 0.34f),
                AsrHypothesis("alfil por ve cinco", 0.28f)
            ),
            moveNumber = 11
        )

        // 1b. d vs b/v — captura f7d6 (Nxd6) única legal
        assertDirectResolved(
            expectedUci = "f7d6",
            fen = "r1b1k1r1/2pp1N1p/q1nb4/p2Bp3/4P3/3PB3/PPP2PPP/R2Q1RK1 w q - 1 14",
            hyps = listOf(
                AsrHypothesis("caballo por de seis", 0.38f),
                AsrHypothesis("caballo por be seis", 0.34f),
                AsrHypothesis("caballo por ve seis", 0.29f)
            ),
            moveNumber = 14
        )

        // 1c. d vs b/v — captura f4d6 (Bxd6) única legal
        assertDirectResolved(
            expectedUci = "f4d6",
            fen = "2b5/k6P/3p4/3P4/4QB2/8/5PP1/1R4K1 w - - 2 36",
            hyps = listOf(
                AsrHypothesis("alfil por de seis", 0.42f),
                AsrHypothesis("alfil por be seis", 0.31f),
                AsrHypothesis("alfil por ve seis", 0.27f)
            ),
            moveNumber = 36
        )

        // 2a. g/j vs c/s — solo g2g3 es legal (c3 no existe)
        assertDirectResolved(
            expectedUci = "g2g3",
            fen = "2b4Q/8/k7/2BP4/4Q3/8/5PP1/1R4K1 w - - 3 39",
            hyps = listOf(
                AsrHypothesis("ce tres", 0.28f),
                AsrHypothesis("se tres", 0.27f),
                AsrHypothesis("ge tres", 0.24f),
                AsrHypothesis("je tres", 0.21f)
            ),
            moveNumber = 39
        )

        // 2b. g/j vs c/s — variante con "come ge tres"
        assertDirectResolved(
            expectedUci = "g2g3",
            fen = "2b4Q/8/k7/2BP4/4Q3/8/5PP1/1R4K1 w - - 3 39",
            hyps = listOf(
                AsrHypothesis("ge tres", 0.22f),
                AsrHypothesis("ce tres", 0.22f),
                AsrHypothesis("se tres", 0.20f),
                AsrHypothesis("je tres", 0.20f),
                AsrHypothesis("come ge tres", 0.16f)
            ),
            moveNumber = 39
        )

        // 3. columna h fragmentada como "che" -> h2h4
        assertDirectResolved(
            expectedUci = "h2h4",
            fen = "k1b5/3p4/2rp4/4p3/P3P1Q1/3PB3/5PPP/1R4K1 w - - 0 28",
            hyps = listOf(
                AsrHypothesis("a che cuatro", 0.28f),
                AsrHypothesis("hache cuatro", 0.19f),
                AsrHypothesis("a ce cuatro", 0.18f),
                AsrHypothesis("che cuatro", 0.17f),
                AsrHypothesis("ce cuatro", 0.17f)
            ),
            moveNumber = 28
        )
    }

    @Test
    fun `negative safety keeps Repite when both confusable moves are legal and close`() {
        val initial = ChessBoard.initial()

        // Tanto c2c3 como g2g3 son legales -> NO mezclar y exigir Repite
        val bothCg = listOf(
            AsrHypothesis("ce tres", 0.28f),
            AsrHypothesis("se tres", 0.27f),
            AsrHypothesis("ge tres", 0.24f),
            AsrHypothesis("je tres", 0.21f)
        )
        val outCg = SpanishChessVoiceParser.parseWithAlternatives(initial, bothCg, 1)
        assertTrue(
            "Cuando c3 y g3 son ambos legales y cercanos debe pedir confirmación/Repite: $outCg",
            outCg is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outCg, bothCg, initial)
        )

        // Tanto Bxb5 como Bxd5 son capturas legales -> NO mezclar y exigir Repite si están cercanas
        val bothBishopCaps = ChessBoard.fromFen("4k3/8/8/1p1p4/2B5/8/8/4K3 w - - 0 1").getOrThrow()
        val hypsB = listOf(
            AsrHypothesis("alfil por be cinco", 0.48f),
            AsrHypothesis("alfil por de cinco", 0.45f)
        )
        val outB = SpanishChessVoiceParser.parseWithAlternatives(bothBishopCaps, hypsB, 1)
        assertTrue(
            "Cuando Bxb5 y Bxd5 son ambos legales y cercanos debe pedir confirmación/Repite: $outB",
            outB is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outB, hypsB, bothBishopCaps)
        )

        // "dama por peón" con 2 capturas legales de dama debe seguir siendo Ambiguous
        val twoQueenCaps = ChessBoard.fromFen("k7/8/8/3p1p2/4Q3/8/8/4K3 w - - 0 1").getOrThrow()
        val outQ = SpanishChessVoiceParser.parse(twoQueenCaps, "dama por peón")
        assertTrue(
            "dama por peón con 2 capturas legales debe seguir ambigua: $outQ",
            outQ is VoiceUtteranceOutcome.NeedsConfirmation ||
                (outQ is VoiceUtteranceOutcome.MoveAttempt && outQ.resolution is MoveResolution.Ambiguous)
        )
    }
}
