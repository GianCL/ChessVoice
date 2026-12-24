package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pruebas unitarias AUT-CHESSVOICE-12H:
 * - Expresiones que fallaron en Redmi Note 10 Pro ("e tres", "e cuatro", "peón por peón") + variantes "eh".
 * - Inteligencia contextual elíptica ("corto", "largo", "efe tres", "por de cinco", "por torre").
 * - Protección anti-falsa-activación por palabras aisladas de conversación ambiental.
 * - Ciclo de aprendizaje provisional contextual (evidencia >= 2, invalidación en "Retrocede", descarte manual).
 * - Cobertura completa de la gramática Vosk compacta.
 */
class Aut12hContextualAndAdaptiveVoiceTest {

    @Test
    fun `short vowel moves e tres e cuatro and peon por peon resolve cleanly even with moderate nbest spread`() {
        val initial = ChessBoard.initial()

        assertResolvedUci("e2e3", initial, "e tres")
        assertResolvedUci("e2e3", initial, "eh tres")
        assertResolvedUci("e2e4", initial, "e cuatro")
        assertResolvedUci("e2e4", initial, "eh cuatro")

        // En DIRECT_MODE conservamos umbral de seguridad estricto (>= 0.55); con agregación N-best
        // ("e cuatro" 0.36 + "eh cuatro" 0.26 = 0.62) SÍ ejecuta directo sin bajar seguridad!
        val e4Out = SpanishChessVoiceParser.parse(initial, "e cuatro")
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Out,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.36f), AsrHypothesis("eh cuatro", 0.26f)),
                board = initial
            )
        )
        // Una hipótesis aislada débil (0.48) sigue pidiendo «Repite»
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Out,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.48f)),
                board = initial
            )
        )

        // Si existe un rival legal confusable cercano ("de cuatro" con 0.36 vs "e cuatro" 0.48, gap=0.12 < 0.15), DEBE pedir Repite!
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Out,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.48f), AsrHypothesis("de cuatro", 0.36f)),
                board = initial
            )
        )

        // "peón por peón", "peón come peón", "peón captura peón"
        val pVpBoard = ChessBoard.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("e4d5", pVpBoard, "peón por peón")
        assertResolvedUci("e4d5", pVpBoard, "peón come peón")
        assertResolvedUci("e4d5", pVpBoard, "peón captura peón")
    }

    @Test
    fun `contextual elliptical intents resolve uniquely and guard against ambient single words`() {
        val castleBoard = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1").getOrThrow()
        assertResolvedUci("e1g1", castleBoard, "corto")
        assertResolvedUci("e1c1", castleBoard, "largo")

        // Protección anti-falsa-activación: palabra aislada ambiental "corto"/"largo" con confianza baja (< 0.72) NO ejecuta!
        val cortoOut = SpanishChessVoiceParser.parse(castleBoard, "corto")
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = cortoOut,
                hypotheses = listOf(AsrHypothesis("corto", 0.58f)),
                board = castleBoard
            )
        )
        // Con alta confianza acústica (>= 0.72) sí ejecuta directo!
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = cortoOut,
                hypotheses = listOf(AsrHypothesis("corto", 0.82f)),
                board = castleBoard
            )
        )

        // "por de cinco" único (solo el peón e4 captura en d5) vs ambiguo (dama y peón)
        val capBoardUnique = ChessBoard.fromFen("4k3/3r4/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("e4d5", capBoardUnique, "por de cinco")
        val capBoardAmbig = ChessBoard.fromFen("4k3/3r4/8/3p4/4P3/8/8/3QK3 w - - 0 1").getOrThrow()
        val ambigOut = SpanishChessVoiceParser.parse(capBoardAmbig, "por de cinco")
        assertTrue(ambigOut is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((ambigOut as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Ambiguous)

        // "por torre" único y "por de cinco" único
        val rookCapBoard = ChessBoard.fromFen("4k3/3r3Q/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("h7d7", rookCapBoard, "por torre")
        assertResolvedUci("e4d5", rookCapBoard, "por de cinco")

        // "efe tres" como caballo f3 cuando SOLO el caballo puede llegar a f3 (peón f2 bloqueado o ya avanzado)
        val nf3OnlyBoard = ChessBoard.fromFen("4k3/8/8/8/8/5P2/8/4K1N1 w - - 0 1").getOrThrow()
        // Wait: f3 occupied by white pawn; put pawn on f4 instead so f3 is empty and only knight g1 reaches f3!
        val nf3Unique = ChessBoard.fromFen("4k3/8/8/8/5P2/8/8/4K1N1 w - - 0 1").getOrThrow()
        assertResolvedUci("g1f3", nf3Unique, "efe tres")
    }

    @Test
    fun `provisional learning requires independent evidence and invalidates cleanly on undo`() {
        val tmp = File.createTempFile("aut12h_learner", ".tsv").apply { deleteOnExit() }
        val learner = LocalPronunciationLearner(tmp)

        // 1) Primera asociación provisional tras "Repite" -> NO se auto-aplica todavía
        val p1 = learner.recordProvisionalAssociation("eh cuatro", "e cuatro", gameId = "g1", ply = 1)
        assertTrue(p1 != null && p1.provisional && p1.confirmations == 1)
        assertNull("Una sola muestra provisional NO debe auto-aplicarse", learner.applyLearnedCorrection("eh cuatro"))
        assertEquals(0f, learner.scoreBoostForCandidate("eh cuatro", "e cuatro"), 0.001f)

        // 2) Si el usuario dice "Retrocede" en esa jugada, la asociación provisional se descarta limpiamente
        val discarded = learner.discardProvisionalForUndonePlies(gameId = "g1", undonePlies = listOf(1))
        assertEquals(1, discarded)
        assertEquals(0, learner.allEntries().size)

        // 3) Si ocurre con 2 evidencias independientes -> se promueve a CONFIRMADA
        learner.recordProvisionalAssociation("eh cuatro", "e cuatro", gameId = "g2", ply = 1)
        val p2 = learner.recordProvisionalAssociation("eh cuatro", "e cuatro", gameId = "g3", ply = 1)
        assertTrue(p2 != null && !p2.provisional && p2.confirmations == 2)
        assertEquals("e cuatro", learner.applyLearnedCorrection("eh cuatro"))
        assertTrue(learner.scoreBoostForCandidate("eh cuatro", "e cuatro") > 0f)

        // 4) Un retroceso posterior NO elimina una preferencia ya confirmada
        assertEquals(0, learner.discardProvisionalForUndonePlies(gameId = "g3", undonePlies = listOf(1)))
        assertEquals(1, learner.confirmedEntries().size)

        // 5) Descarte explícito de provisional errónea
        learner.recordProvisionalAssociation("ese tres", "ce tres", gameId = "g4", ply = 3)
        assertTrue(learner.discardProvisionalForHeard("ese tres"))
        assertEquals(0, learner.provisionalEntries().size)

        tmp.delete()
    }

    @Test
    fun `compact runtime vosk grammar includes all new short vowel and elliptical phrases`() {
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val required = listOf(
            "\"e tres\"", "\"e cuatro\"", "\"eh tres\"", "\"eh cuatro\"",
            "\"peón por peón\"", "\"peón por\"", "\"por peón\"",
            "\"por de cinco\"", "\"por torre\"",
            "\"corto\"", "\"largo\"",
            "\"con el alfil\"", "\"el caballo de ge\""
        )
        for (phrase in required) {
            assertTrue("Grammar missing $phrase", grammar.contains(phrase))
        }
    }

    private fun assertResolvedUci(expectedUci: String, board: ChessBoard, phrase: String) {
        val out = SpanishChessVoiceParser.parse(board, phrase, moveNumber = 1)
        assertTrue("Expected MoveAttempt for '$phrase', got $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue("Expected Resolved($expectedUci) for '$phrase', got $res", res is MoveResolution.Resolved)
        assertEquals("Wrong move for '$phrase'", expectedUci, (res as MoveResolution.Resolved).move.toUci())
    }
}
