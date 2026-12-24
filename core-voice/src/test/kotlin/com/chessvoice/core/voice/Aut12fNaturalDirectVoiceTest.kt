package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas dirigidas AUT-CHESSVOICE-12F:
 * - Modo directo como opción predeterminada sin preguntas de Sí/No.
 * - Comandos naturales de corrección ("Retrocede", "Atrás", "Deshacer", "Deshacer jugada")
 *   estrictamente diferenciados de "Repite la jugada" (solo vuelve a anunciar).
 * - Anuncios breves y naturales sin prefijos ni texto redundante.
 * - Rechazo de jugadas ambiguas o ilegales sin inventar jugadas.
 * - Recuperación rápida anti-eco (280 ms) sin escuchar la propia voz.
 */
class Aut12fNaturalDirectVoiceTest {

    @Test
    fun `correction commands map to UNDO_MOVE and stay distinct from REPEAT_LAST_MOVE`() {
        val board = ChessBoard.initial()
        val undoPhrases = listOf("Retrocede", "Atrás", "Deshacer", "Deshacer jugada", "Deshacer la jugada")
        for (phrase in undoPhrases) {
            assertEquals(
                "Phrase '$phrase' must trigger UNDO_MOVE",
                VoiceUtteranceOutcome.Command(VoiceCommand.UNDO_MOVE),
                SpanishChessVoiceParser.parse(board, phrase)
            )
        }

        val repeatPhrases = listOf("Repite la jugada", "Repite", "Repite la última jugada")
        for (phrase in repeatPhrases) {
            assertEquals(
                "Phrase '$phrase' must trigger REPEAT_LAST_MOVE (never UNDO_MOVE)",
                VoiceUtteranceOutcome.Command(VoiceCommand.REPEAT_LAST_MOVE),
                SpanishChessVoiceParser.parse(board, phrase)
            )
        }

        // Verificar que la gramática compacta runtime de Vosk incluye "atrás", "retrocede", "deshacer jugada" y "repite la jugada"
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue(grammar.contains("\"atrás\""))
        assertTrue(grammar.contains("\"retrocede\""))
        assertTrue(grammar.contains("\"deshacer jugada\""))
        assertTrue(grammar.contains("\"repite la jugada\""))
    }

    @Test
    fun `spoken announcements stay brief and natural without verbose prefixes`() {
        val initial = ChessBoard.initial()
        val nf3 = initial.legalMoves().first { it.toUci() == "g1f3" }
        assertEquals("Caballo efe tres.", ChessMoveSpeechFormatter.formatUserMoveConfirmation(initial, nf3, GameStatus.Ongoing(false)))

        val afterNf3 = ChessBoard.fromFen("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1").getOrThrow()
        val d5 = afterNf3.legalMoves().first { it.toUci() == "d7d5" }
        assertEquals("Peón de cinco.", ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(afterNf3, d5, GameStatus.Ongoing(false)))

        val checkBoard = ChessBoard.fromFen("4k3/8/8/8/8/8/3R4/4K3 w - - 0 1").getOrThrow()
        val rd8 = checkBoard.legalMoves().first { it.toUci() == "d2d8" }
        assertEquals("Torre de ocho, jaque.", ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(checkBoard, rd8, GameStatus.Ongoing(true)))

        val mateBoard = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1").getOrThrow()
        val re8 = mateBoard.legalMoves().first { it.toUci() == "e1e8" }
        assertEquals("Torre e ocho, jaque mate.", ChessMoveSpeechFormatter.formatUserMoveConfirmation(mateBoard, re8, GameStatus.Checkmate(Color.WHITE)))

        assertEquals("Torre de ocho, tablas.", ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(checkBoard, rd8, GameStatus.DrawFiftyMoveRule))
    }

    @Test
    fun `direct mode executes confident moves immediately and flags ambiguous or low confidence moves without inventing`() {
        val initial = ChessBoard.initial()
        val nf3 = SpanishChessVoiceParser.parse(initial, "caballo efe tres")
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = nf3,
                hypotheses = listOf(AsrHypothesis("caballo efe tres", 0.88f)),
                board = initial
            )
        )

        // Jugada ambigua (dos caballos en c4 y e4 pueden ir a d2): debe devolver Ambiguous y jamás inventar cuál mover
        val ambigBoard = ChessBoard.fromFen("4k3/8/8/8/2N1N3/8/8/4K3 w - - 0 1").getOrThrow()
        val ambigOut = SpanishChessVoiceParser.parse(ambigBoard, "caballo de dos")
        assertTrue(ambigOut is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((ambigOut as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Ambiguous)

        // Jugada ilegal: jamás sustituida silenciosamente por una legal
        val illegalOut = SpanishChessVoiceParser.parseWithAlternatives(
            board = initial,
            hypotheses = listOf(AsrHypothesis("caballo efe cuatro", 0.90f), AsrHypothesis("caballo efe tres", 0.10f)),
            moveNumber = 1
        )
        assertTrue(illegalOut is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((illegalOut as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)
    }

    @Test
    fun `fast 280ms echo guard blocks self speech and recovers listening promptly`() {
        var now = 1_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 280L, nowMsProvider = { now })
        coord.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        coord.updateTurnState(userTurn = true)
        assertEquals(VoicePipelineState.LISTENING_USER, coord.state)

        coord.onTtsSpeechStarted("Peón de cinco.")
        assertFalse(coord.shouldAcceptAsrHypothesis())
        assertEquals(VoicePipelineState.SPEAKING_TTS, coord.state)

        now += 650L
        coord.onTtsSpeechFinished()
        assertEquals(VoicePipelineState.ECHO_GUARD_COOLDOWN, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Antes de 280 ms sigue protegido contra eco
        now += 200L
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // A los 280 ms recupera la escucha automáticamente y sigue filtrando eco textual propio
        now += 90L
        assertEquals(VoicePipelineState.LISTENING_USER, coord.onEchoGuardTimerElapsed())
        assertTrue(coord.shouldAcceptAsrHypothesis())
        assertTrue(coord.isAcousticSelfEcho("peón de cinco"))
        assertFalse(coord.isAcousticSelfEcho("caballo efe tres"))
    }

    @Test
    fun `undo restores both user move and rival reply cleanly without corrupting turn or history`() {
        val game = ChessGame.newGame().getOrThrow()
        val userColor = Color.WHITE
        val fenStart = game.toFen()

        // Escenario 1: usuario juega Cf3 y rival ya respondió d5 -> retroceder deshace ambos plies y restaura turno blanco
        assertTrue(game.playUci("g1f3") != null)
        assertTrue(game.playUci("d7d5") != null)
        assertEquals(2, game.history.size)
        assertEquals(userColor, game.sideToMove)

        game.undo()
        if (game.sideToMove != userColor && game.canUndo()) game.undo()
        assertEquals(0, game.history.size)
        assertEquals(userColor, game.sideToMove)
        assertEquals(fenStart, game.toFen())

        // Escenario 2: usuario juega Cf3 y solicita retroceso ANTES de que el rival responda (motor pensando)
        assertTrue(game.playUci("g1f3") != null)
        assertEquals(Color.BLACK, game.sideToMove)
        game.undo()
        if (game.sideToMove != userColor && game.canUndo()) game.undo()
        assertEquals(0, game.history.size)
        assertEquals(userColor, game.sideToMove)
        assertEquals(fenStart, game.toFen())
    }

    @Test
    fun `show and hide position voice commands resolve accurately and are present in Vosk grammar`() {
        val board = ChessBoard.initial()
        val showPhrases = listOf("Ver posición", "Mostrar posición", "Ver tablero", "Mostrar el tablero")
        for (phrase in showPhrases) {
            assertEquals(
                "Phrase '$phrase' must trigger SHOW_POSITION",
                VoiceUtteranceOutcome.Command(VoiceCommand.SHOW_POSITION),
                SpanishChessVoiceParser.parse(board, phrase)
            )
        }

        val hidePhrases = listOf("Ocultar posición", "Esconder posición", "Ocultar tablero", "Ocultar el tablero")
        for (phrase in hidePhrases) {
            assertEquals(
                "Phrase '$phrase' must trigger HIDE_POSITION",
                VoiceUtteranceOutcome.Command(VoiceCommand.HIDE_POSITION),
                SpanishChessVoiceParser.parse(board, phrase)
            )
        }

        // El comando breve "tablero" o "estado" conserva su función de consulta hablada
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.SHOW_BOARD_STATUS),
            SpanishChessVoiceParser.parse(board, "tablero")
        )

        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue(grammar.contains("\"ver posición\""))
        assertTrue(grammar.contains("\"ocultar posición\""))
        assertTrue(grammar.contains("\"ver tablero\""))
        assertTrue(grammar.contains("\"ocultar tablero\""))
    }
}
