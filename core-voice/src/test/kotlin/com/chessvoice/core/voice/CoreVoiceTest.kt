package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreVoiceTest {

    @Test
    fun `parses spanish san coordinates captures castling promotions and ambiguity`() {
        val initial = ChessBoard.initial()

        // Short SAN pawn
        val e4 = SpanishChessVoiceParser.parse(initial, "e cuatro")
        assertTrue(e4 is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("e2e4", ((e4 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Short SAN knight
        val nf3 = SpanishChessVoiceParser.parse(initial, "caballo efe tres")
        assertEquals("g1f3", ((nf3 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Full coordinates with homophones
        val b3 = SpanishChessVoiceParser.parse(initial, "ve dos be tres")
        assertEquals("b2b3", ((b3 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Castling
        val castleBoard = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1").getOrThrow()
        val oo = SpanishChessVoiceParser.parse(castleBoard, "enroque corto")
        assertEquals("e1g1", ((oo as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val ooo = SpanishChessVoiceParser.parse(castleBoard, "enroque largo")
        assertEquals("e1c1", ((ooo as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Promotion
        val promoBoard = ChessBoard.fromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val promo = SpanishChessVoiceParser.parse(promoBoard, "e ocho dama")
        assertEquals("e7e8q", ((promo as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Ambiguous rooks on a1 and h1 -> Ambiguous, then disambiguated
        val ambigBoard = ChessBoard.fromFen("3k4/8/8/8/8/8/4K3/R6R w - - 0 1").getOrThrow()
        val ambig = SpanishChessVoiceParser.parse(ambigBoard, "torre de uno")
        val ambigRes = (ambig as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(ambigRes is MoveResolution.Ambiguous)
        assertEquals(2, (ambigRes as MoveResolution.Ambiguous).candidates.size)

        val disambig = SpanishChessVoiceParser.parse(ambigBoard, "torre a de uno")
        assertEquals("a1d1", ((disambig as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `dynamic vosk grammar includes current legal moves and commands`() {
        val board = ChessBoard.initial()
        val grammar = SpanishChessGrammar.buildVoskGrammarJson(board)
        assertTrue(grammar.contains("\"e cuatro\""))
        assertTrue(grammar.contains("\"caballo efe tres\""))
        assertTrue(grammar.contains("\"repetir jugada\""))
        assertTrue(grammar.contains("\"[unk]\""))
    }

    @Test
    fun `half duplex coordinator blocks asr during tts speech and cooldown window`() {
        var now = 1_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 350L, nowMsProvider = { now })
        coord.updateTurnState(userTurn = true)
        assertEquals(VoicePipelineState.LISTENING_USER, coord.state)
        assertTrue(coord.shouldAcceptAsrHypothesis())

        // TTS starts -> ASR immediately muted
        coord.onTtsSpeechStarted()
        assertEquals(VoicePipelineState.SPEAKING_TTS, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())
        assertFalse(coord.onManualListenRequested())

        // TTS ends -> echo guard cooldown active for 350ms
        now = 2_000L
        coord.onTtsSpeechFinished()
        assertEquals(VoicePipelineState.ECHO_GUARD_COOLDOWN, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        now = 2_250L
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Cooldown expires -> resumes automatic listening on user turn
        now = 2_350L
        assertEquals(VoicePipelineState.LISTENING_USER, coord.onEchoGuardTimerElapsed())
        assertTrue(coord.shouldAcceptAsrHypothesis())
    }

    @Test
    fun `speech formatter produces natural spanish announcements`() {
        val board = ChessBoard.initial()
        val e4 = board.legalMoves().first { it.toUci() == "e2e4" }
        assertEquals("Peón a e cuatro", ChessMoveSpeechFormatter.formatSpokenMove(board, e4, GameStatus.Ongoing(false)))

        val mateBoard = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/5Q2/4K2R w - - 0 1").getOrThrow()
        val qf7 = mateBoard.legalMoves().first { it.toUci() == "f2f7" }
        assertTrue(
            ChessMoveSpeechFormatter.formatSpokenMove(
                mateBoard,
                qf7,
                GameStatus.Checkmate(Color.WHITE)
            ).contains("jaque")
        )
        // Full announcement format
        val fullVerbose = ChessMoveSpeechFormatter.formatSpokenMove(
            boardBefore = board,
            move = e4,
            statusAfter = GameStatus.Ongoing(false),
            verboseFullAnnouncement = true
        )
        assertEquals("Peón blanco de e dos a e cuatro", fullVerbose)

        // Promotion with "promocionar a dama" and illegal moves rejected
        val promoBoard2 = ChessBoard.fromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val promo2 = SpanishChessVoiceParser.parse(promoBoard2, "e ocho promocionar a dama")
        assertEquals("e7e8q", ((promo2 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        val illegal = SpanishChessVoiceParser.parse(board, "rey a e cinco")
        assertTrue((illegal as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)
    }

    @Test
    fun `parses all required natural spanish voice phrases and commands`() {
        val initial = ChessBoard.initial()

        // "Peón a e4" and "Peón a e cuatro"
        val peonE4 = SpanishChessVoiceParser.parse(initial, "Peón a e4")
        assertEquals("e2e4", ((peonE4 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val peonE4Spoken = SpanishChessVoiceParser.parse(initial, "peón a e cuatro")
        assertEquals("e2e4", ((peonE4Spoken as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // "Caballo f3"
        val cabF3 = SpanishChessVoiceParser.parse(initial, "Caballo f3")
        assertEquals("g1f3", ((cabF3 as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // "Alfil captura en c4"
        val captureBoard = ChessBoard.fromFen("rnbqk1nr/pp1ppppp/8/8/2p1P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3").getOrThrow()
        val alfilCap = SpanishChessVoiceParser.parse(captureBoard, "Alfil captura en c4")
        assertEquals("f1c4", ((alfilCap as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val alfilCapSpoken = SpanishChessVoiceParser.parse(captureBoard, "alfil captura en ce cuatro")
        assertEquals("f1c4", ((alfilCapSpoken as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Commands: "Repite la jugada", "Deshacer jugada"
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.REPEAT_LAST_MOVE),
            SpanishChessVoiceParser.parse(initial, "Repite la jugada")
        )
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.UNDO_MOVE),
            SpanishChessVoiceParser.parse(initial, "Deshacer jugada")
        )
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.CORRECT_MOVE),
            SpanishChessVoiceParser.parse(initial, "corregir jugada")
        )

        // Grammar contains natural capture and commands
        val grammar = SpanishChessGrammar.buildVoskGrammarJson(captureBoard)
        assertTrue(grammar.contains("\"alfil captura en ce cuatro\""))
        assertTrue(grammar.contains("\"repite la jugada\""))
        assertTrue(grammar.contains("\"deshacer jugada\""))
    }

    @Test
    fun `handles natural expressions en passant promotion ambiguity and rejects invalid captures or noise`() {
        val initial = ChessBoard.initial()

        // Natural verb prefixes and alternative letter pronunciations
        val movedKnight = SpanishChessVoiceParser.parse(initial, "mueve el caballo a efe tres")
        assertEquals("g1f3", ((movedKnight as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        val b3Long = SpanishChessVoiceParser.parse(initial, "peón a be larga tres")
        assertEquals("b2b3", ((b3Long as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Capture mentioning victim piece name
        val capBoard = ChessBoard.fromFen("rnbqk1nr/pp1ppppp/8/8/2n1P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3").getOrThrow()
        val capVictim = SpanishChessVoiceParser.parse(capBoard, "Alfil captura caballo en c4")
        assertEquals("f1c4", ((capVictim as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Saying "captura" on an empty square must be rejected, never silently executed
        val falseCapture = SpanishChessVoiceParser.parse(initial, "peón captura en e4")
        assertTrue((falseCapture as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)

        // En passant spoken naturally
        val epBoard = ChessBoard.fromFen("rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3").getOrThrow()
        val epRes = SpanishChessVoiceParser.parse(epBoard, "captura al paso")
        assertEquals("e5d6", ((epRes as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Promotion without specifying piece -> Ambiguous + specific promotion question
        val promoBoard = ChessBoard.fromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val promoAmbig = SpanishChessVoiceParser.parse(promoBoard, "e siete a e ocho")
        val promoRes = (promoAmbig as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue(promoRes is MoveResolution.Ambiguous)
        val promoQuestion = ChessMoveSpeechFormatter.formatAmbiguityQuestion(promoBoard, (promoRes as MoveResolution.Ambiguous).candidates)
        assertTrue(promoQuestion.contains("coronar", ignoreCase = true))

        // Repeat machine move variants
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.REPEAT_LAST_MOVE),
            SpanishChessVoiceParser.parse(initial, "qué jugó la máquina")
        )
        assertEquals(
            VoiceUtteranceOutcome.Command(VoiceCommand.REPEAT_LAST_MOVE),
            SpanishChessVoiceParser.parse(initial, "repite tu jugada")
        )

        // Random speech / incomplete utterance must be Unrecognized, never executed
        assertEquals(VoiceUtteranceOutcome.Unrecognized, SpanishChessVoiceParser.parse(initial, "hola buenos días"))
        assertEquals(VoiceUtteranceOutcome.Unrecognized, SpanishChessVoiceParser.parse(initial, "caballo"))

        // Manual interrupt of TTS transitions cleanly out of SPEAKING_TTS and resumes after short cooldown
        var now = 5_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 350L, nowMsProvider = { now })
        coord.setInputMode(VoiceInputMode.MANUAL_PUSH_TO_TALK)
        coord.onTtsSpeechStarted()
        assertEquals(VoicePipelineState.SPEAKING_TTS, coord.state)
        coord.onManualInterruptTts(shortEchoGuardMs = 150L)
        assertEquals(VoicePipelineState.ECHO_GUARD_COOLDOWN, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())
        now = 5_160L
        assertTrue(coord.onManualListenRequested())
        assertEquals(VoicePipelineState.LISTENING_USER, coord.state)
    }
}
