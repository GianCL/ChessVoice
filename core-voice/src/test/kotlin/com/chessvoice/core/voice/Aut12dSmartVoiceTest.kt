package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Suite de validación completa para AUT-CHESSVOICE-12D (Secciones 2–17):
 * - Reconocimiento natural en español SIN preposición "a" + compatibilidad con "a".
 * - Confirmación hablada de Reina en 3 modos (`ALWAYS_CONFIRM`, `SMART_CONFIRM`, `DIRECT_MODE`).
 * - Corrección natural en una frase ("No, hache tres"), rechazo, cancelación y repetición.
 * - Aprendizaje local NO GLOBAL (nunca sustituye silenciosamente `ce tres` por `hache tres`).
 * - Guardia breve de SoundPool en HalfDuplexVoiceCoordinator + anti-eco.
 * - Calibración inteligente (10 rápida / 24 avanzada / 10 verificación separada).
 */
class Aut12dSmartVoiceTest {

    @Test
    fun `natural spanish chess moves without preposition a and legacy compatibility`() {
        val initial = ChessBoard.initial()
        val initialCases = listOf(
            "E cuatro" to "e2e4",
            "De cuatro" to "d2d4",
            "Caballo efe tres" to "g1f3",
            "Hache tres" to "h2h3",
            "Hache cuatro" to "h2h4",
            // Compatibilidad retroactiva con preposición "a"
            "Peón a e cuatro" to "e2e4",
            "Caballo a efe tres" to "g1f3",
            "Caballo fe tres" to "g1f3"
        )
        for ((phrase, expectedUci) in initialCases) {
            val out = SpanishChessVoiceParser.parse(initial, phrase)
            assertTrue("Expected MoveAttempt for '$phrase', got $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("Expected Resolved for '$phrase', got $res", res is MoveResolution.Resolved)
            assertEquals("Wrong UCI for '$phrase'", expectedUci, (res as MoveResolution.Resolved).move.toUci())
        }

        // Caballo ce seis (negras tras 1. Cf3)
        val afterNf3 = ChessBoard.fromFen("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1").getOrThrow()
        val nc6 = SpanishChessVoiceParser.parse(afterNf3, "Caballo ce seis")
        assertEquals("b8c6", ((nc6 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Alfil be cinco y Dama hache cinco (tras 1. e4 e5, ambas diagonales libres)
        val openGame = ChessBoard.fromFen("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2").getOrThrow()
        val bb5 = SpanishChessVoiceParser.parse(openGame, "Alfil be cinco")
        assertEquals("f1b5", ((bb5 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val alFinBb5 = SpanishChessVoiceParser.parse(openGame, "Al fin be cinco")
        assertEquals("f1b5", ((alFinBb5 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val qh5 = SpanishChessVoiceParser.parse(openGame, "Dama hache cinco")
        assertEquals("d1h5", ((qh5 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Torre e uno (tras enroque, Tf1-e1), Rey efe dos (peón f avanzado), Enroque corto y Enroque largo
        val castledPos = ChessBoard.fromFen("r1bq1rk1/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/R1BQ1RK1 w - - 4 5").getOrThrow()
        val re1 = SpanishChessVoiceParser.parse(castledPos, "Torre e uno")
        assertEquals("f1e1", ((re1 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        val castlePos = ChessBoard.fromFen("r3k2r/pppp1ppp/2n2n2/4p3/2B1PP2/5N2/PPPP2PP/R3K2R w KQkq - 0 5").getOrThrow()
        val kf2 = SpanishChessVoiceParser.parse(castlePos, "Rey efe dos")
        assertEquals("e1f2", ((kf2 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val oo = SpanishChessVoiceParser.parse(castlePos, "Enroque corto")
        assertEquals("e1g1", ((oo as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val ooo = SpanishChessVoiceParser.parse(castlePos, "Enroque largo")
        assertEquals("e1c1", ((ooo as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `reina spoken phrasing omits unnecessary preposition a`() {
        val initial = ChessBoard.initial()
        val nf3 = initial.legalMoves().first { it.toUci() == "g1f3" }
        val h3 = initial.legalMoves().first { it.toUci() == "h2h3" }
        assertEquals("¿Caballo efe tres?", ChessMoveSpeechFormatter.formatConfirmationQuestion(initial, nf3))
        assertEquals("¿Hache tres?", ChessMoveSpeechFormatter.formatConfirmationQuestion(initial, h3))

        val blackTurn = ChessBoard.fromFen("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1").getOrThrow()
        val d5 = blackTurn.legalMoves().first { it.toUci() == "d7d5" }
        assertEquals("Peón de cinco.", ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(blackTurn, d5, GameStatus.Ongoing(false)))
    }

    @Test
    fun `confirmation response parser handles accept reject cancel repeat and direct correction`() {
        val initial = ChessBoard.initial()

        for (yes in listOf("Sí", "si", "Correcto", "Confirmo", "Exacto")) {
            assertEquals(
                "Expected Accept for '$yes'",
                ConfirmationResponse.Accept,
                SpanishChessVoiceParser.parseConfirmationResponse(initial, listOf(AsrHypothesis(yes, 0.9f)))
            )
        }
        for (rej in listOf("No", "Corrige", "Negativo")) {
            assertEquals(
                "Expected RejectOnly for '$rej'",
                ConfirmationResponse.RejectOnly,
                SpanishChessVoiceParser.parseConfirmationResponse(initial, listOf(AsrHypothesis(rej, 0.9f)))
            )
        }
        assertEquals(
            ConfirmationResponse.Cancel,
            SpanishChessVoiceParser.parseConfirmationResponse(initial, listOf(AsrHypothesis("Cancela", 0.9f)))
        )
        assertEquals(
            ConfirmationResponse.RepeatQuestion,
            SpanishChessVoiceParser.parseConfirmationResponse(initial, listOf(AsrHypothesis("Repite", 0.9f)))
        )

        // Ejemplo obligatorio Sección 6: "No, hache tres"
        val direct = SpanishChessVoiceParser.parseConfirmationResponse(
            initial,
            listOf(AsrHypothesis("No, hache tres", 0.92f))
        )
        assertTrue("Expected DirectCorrection, got $direct", direct is ConfirmationResponse.DirectCorrection)
        val corr = direct as ConfirmationResponse.DirectCorrection
        assertEquals("hache tres", corr.correctedText)
        assertEquals("h2h3", ((corr.outcome as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `three confirmation modes enforce strict safety even in direct mode`() {
        val initial = ChessBoard.initial()
        val e4Outcome = SpanishChessVoiceParser.parse(initial, "e cuatro")

        // ALWAYS_CONFIRM: siempre pregunta
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                VoiceConfirmationMode.ALWAYS_CONFIRM,
                e4Outcome,
                listOf(AsrHypothesis("e cuatro", 0.99f))
            )
        )

        // SMART_CONFIRM (predeterminado): ejecuta directo cuando la masa agregada de variantes de la MISMA jugada es sólida
        val nf3Outcome = SpanishChessVoiceParser.parse(initial, "caballo efe tres")
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.SMART_CONFIRM,
                outcome = nf3Outcome,
                hypotheses = listOf(
                    AsrHypothesis("caballo efe tres", 0.46f),
                    AsrHypothesis("caballo a efe tres", 0.36f),
                    AsrHypothesis("caballo ce tres", 0.08f)
                ),
                board = initial
            )
        )
        // SMART_CONFIRM: pregunta cuando la confianza real es baja o el rival está cerca
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.SMART_CONFIRM,
                outcome = e4Outcome,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.50f)),
                board = initial
            )
        )

        // DIRECT_MODE: ejecuta jugadas claras; ante incertidumbre real pide repetir (shouldAskConfirmation = true)
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Outcome,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.48f)),
                board = initial
            )
        )
        assertTrue(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Outcome,
                hypotheses = listOf(AsrHypothesis("ce tres", 0.52f), AsrHypothesis("hache tres", 0.44f)),
                board = initial
            )
        )
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = e4Outcome,
                hypotheses = listOf(AsrHypothesis("e cuatro", 0.85f)),
                board = initial
            )
        )
    }

    @Test
    fun `local learner never silently overwrites another valid legal move like c3 to h3`() {
        val tempFile = File.createTempFile("chessvoice_nonglobal", ".tsv")
        tempFile.deleteOnExit()
        try {
            val learner = LocalPronunciationLearner(tempFile)
            learner.recordConfirmedCorrection("ce tres", "hache tres")
            learner.recordConfirmedCorrection("ce tres", "hache tres")

            val initial = ChessBoard.initial()
            val out = SpanishChessVoiceParser.parseWithAlternatives(
                board = initial,
                hypotheses = listOf(AsrHypothesis("ce tres", 0.90f)),
                moveNumber = 1,
                learner = learner
            )
            // CRÍTICO (Sección 7): NO debe ejecutar h3 silenciosamente cuando "ce tres" también es legal;
            // debe pedir confirmación segura ofreciendo ambas opciones (h3 primero por preferencia aprendida).
            assertTrue("Expected NeedsConfirmation instead of silent hijack, got $out", out is VoiceUtteranceOutcome.NeedsConfirmation)
            val confirm = out as VoiceUtteranceOutcome.NeedsConfirmation
            assertEquals("learned_preference_confirm", confirm.confusionTag)
            assertEquals(listOf("h2h3", "c2c3"), confirm.candidates.map { it.toUci() })

            // Verificar resúmenes de confusiones recurrentes, edición, eliminación individual y reinicio
            val topConfusions = learner.topRecurringConfusions()
            assertTrue(topConfusions.isNotEmpty())
            assertEquals("ce", topConfusions.first().heardToken)
            assertEquals("hache", topConfusions.first().intendedToken)
            assertEquals(2, topConfusions.first().count)

            assertTrue(learner.updateEntry("ce tres", "hache cuatro"))
            assertTrue(learner.deleteEntry("ce tres"))
            assertEquals(0, learner.allEntries().size)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `redo command adelanta and move number query work cleanly`() {
        val initial = ChessBoard.initial()
        assertEquals(VoiceUtteranceOutcome.Command(VoiceCommand.REDO_MOVE), SpanishChessVoiceParser.parse(initial, "adelanta"))
        assertEquals(VoiceUtteranceOutcome.Command(VoiceCommand.REDO_MOVE), SpanishChessVoiceParser.parse(initial, "adelanta la jugada"))
        assertEquals(VoiceUtteranceOutcome.Command(VoiceCommand.QUERY_MOVE_NUMBER), SpanishChessVoiceParser.parse(initial, "qué jugada estamos"))
    }

    @Test
    fun `sound effect guard temporarily shields microphone without dropping listening state`() {
        var now = 5_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 420L, nowMsProvider = { now })
        coord.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        coord.updateTurnState(true)
        assertEquals(VoicePipelineState.LISTENING_USER, coord.state)

        coord.onSoundEffectPlayed(effectDurationMs = 170L)
        assertTrue(coord.isSoundEffectGuardActive())
        assertEquals(VoicePipelineState.LISTENING_USER, coord.state)

        now += 250L
        assertFalse(coord.isSoundEffectGuardActive())
    }

    @Test
    fun `smart calibration prompts cover quick advanced and strictly separated held out verification`() {
        assertEquals(10, VoiceCalibrationPrompts.quickItems.size)
        assertEquals(24, VoiceCalibrationPrompts.advancedItems.size)
        assertEquals(10, VoiceCalibrationPrompts.heldOutVerificationItems.size)

        // Las frases de verificación separada (held-out) no deben compartir IDs ni objetivos idénticos con rápida
        val quickIds = VoiceCalibrationPrompts.quickItems.map { it.id }.toSet()
        val heldOutIds = VoiceCalibrationPrompts.heldOutVerificationItems.map { it.id }.toSet()
        assertTrue((quickIds intersect heldOutIds).isEmpty())

        // Todas las muestras (rápida, avanzada y verificación) deben resolverse exactamente al 1.er intento sobre su FEN
        val allPrompts = VoiceCalibrationPrompts.quickItems +
            VoiceCalibrationPrompts.advancedItems +
            VoiceCalibrationPrompts.heldOutVerificationItems
        for (item in allPrompts) {
            val board = ChessBoard.fromFen(item.testFen).getOrThrow()
            val out = SpanishChessVoiceParser.parse(board, item.promptPhrase)
            val actual = when (out) {
                is VoiceUtteranceOutcome.MoveAttempt -> (out.resolution as? MoveResolution.Resolved)?.move?.toUci()
                is VoiceUtteranceOutcome.Command -> out.command.name
                else -> null
            }
            assertEquals("Calibration item '${item.id}' ('${item.promptPhrase}') failed", item.expectedUciOrCommand, actual)
        }

        // La gramática compacta runtime ya NO debe incluir la forma fusionada "ace cuatro"
        val compactGrammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertFalse(compactGrammar.contains("\"ace cuatro\""))
        assertTrue(compactGrammar.contains("\"caballo efe tres\""))
        assertTrue(compactGrammar.contains("\"no hache tres\""))
        assertTrue(compactGrammar.contains("\"adelanta\""))
    }

    @Test
    fun `illegal moves are never silently substituted by legal moves`() {
        val initial = ChessBoard.initial()
        val out = SpanishChessVoiceParser.parseWithAlternatives(
            board = initial,
            hypotheses = listOf(
                AsrHypothesis("peón e cinco", 0.85f),
                AsrHypothesis("peón e cuatro", 0.15f)
            ),
            moveNumber = 1
        )
        assertTrue("Expected invalid MoveAttempt, got $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val attempt = out as VoiceUtteranceOutcome.MoveAttempt
        assertTrue(attempt.resolution is MoveResolution.Invalid)
        assertNotEquals(null, attempt.illegalExplanation)
        assertTrue(attempt.illegalExplanation!!.contains("Jugada 1"))
    }
}
