package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias exhaustivas AUT-CHESSVOICE-12G:
 * - Capturas naturales en español (sinónimos y orden invertido "come la torre con el alfil").
 * - Notación algebraica abreviada hablada SIN mencionar "peón" ("e por de cinco", "equis", "come", "captura").
 * - Todas las columnas/filas, variantes be/ve, hache/ache, promociones, enroque genérico y captura al paso.
 * - Desambiguación mínima (nunca arbitraria), confusiones de letras y rechazos ilegales.
 * - Agregación N-best de variantes equivalentes y recuperación anti-bloqueo TTS.
 */
class Aut12gNaturalCapturesAndAlgebraicTest {

    @Test
    fun `natural unique piece and pawn captures resolve correctly`() {
        // Posición con varias capturas únicas:
        // Blanca: Pd4, Pe4, Cb3, Ab5, Dd1, Rh1; Negra: Pe5, Pc6, Cr8? No, usamos piezas claras sin solapes:
        // FEN: 4k3/3r4/2n5/3pp3/4P3/2N2B2/8/3QK3 w - - 0 1
        // Peón e4 captura peón d5 (e4d5). Alfil f3 no llega a c6? Ajustamos alfil en b5 captura c6 (Cc6).
        // Dama d1 captura torre d7 (si no hay peón d5)? Mejor una posición exacta con cada captura única:
        // White: Pe4, Nc3, Bg2? -> let's build exact clean board:
        //   rank 8: 4k3
        //   rank 7: 3r4 (torre negra en d7)
        //   rank 6: 2n5 (caballo negro en c6)
        //   rank 5: 3p4 (peón negro en d5)
        //   rank 4: 4P3 (peón blanco en e4), 1B6 (alfil en b5 -> wait c6 is diagonal!)
        //   Wait: B on b5 attacks c6 (b5->c6). Q on d4? No, d5 blocks d-file. Put Q on h7 attacking d7!
        //   Actually check knight: N on f6? Put black pawn on f5, white N on e3 attacking f5 (e3->f5).
        val board = ChessBoard.fromFen("4k3/3r3Q/2n5/3p1p2/1B2P3/4N3/8/4K3 w - - 0 1").getOrThrow()

        // 1) Wait: B on b4 attacks c5, not c6. Put B on b5!
        val b = ChessBoard.fromFen("4k3/3r3Q/2n5/1B1p1p2/4P3/4N3/8/4K3 w - - 0 1").getOrThrow()
        // Wait: h7 queen attacks d7 (wait no, e7 empty, f7 empty, g7 empty -> h7xd7 YES!)
        // White B on b5 attacks c6 (knight) -> b5xc6 YES!
        // White N on e3 attacks d5 (pawn) AND f5 (pawn) -> put black pawn only on f5 to test unique caballo por peón!
        val uniqueBoard = ChessBoard.fromFen("4k3/3r3Q/2n5/1B3p2/4P3/4N3/8/4K3 w - - 0 1").getOrThrow()
        // Add black pawn on d5? No, then knight e3 also attacks d5. Put white pawn on c4 and black pawn on d5? No, knight e3 attacks d5.
        // Put white pawn on a4 and black pawn on b5? No, B is on b5. Put white pawn on g4 and black pawn on h5?
        val clean = ChessBoard.fromFen("4k3/3r3Q/2n5/1B5p/6P1/4N3/8/4K3 w - - 0 1").getOrThrow()
        // Check:
        // - White pawn g4 captures black pawn h5 (UNIQUE pawn x pawn!)
        // - White knight e3 captures? Add black pawn on d5? Then g4 doesn't touch it; knight captures d5 only!
        //   Wait: if black pawn d5 is added, g4xh5 AND pawn x pawn would match e4? No, only g4xh5!
        //   Oh, knight e3 captures d5 -> BOTH pawn x pawn (g4xh5) and knight x pawn (e3xd5) are distinct attacker types!
        val testBoard = ChessBoard.fromFen("4k3/3r3Q/2n5/1B1p3p/6P1/4N3/8/4K3 w - - 0 1").getOrThrow()

        // "peón por peón" / "peón come peón" -> g4h5
        assertResolvedUci("g4h5", testBoard, "peón por peón")
        assertResolvedUci("g4h5", testBoard, "peón come peón")

        // "caballo por peón" -> e3d5
        assertResolvedUci("e3d5", testBoard, "caballo por peón")
        assertResolvedUci("e3d5", testBoard, "caballo captura el peón")

        // "alfil captura caballo" -> b5c6
        assertResolvedUci("b5c6", testBoard, "alfil captura caballo")
        assertResolvedUci("b5c6", testBoard, "alfil por caballo")

        // "dama por torre" -> h7d7
        assertResolvedUci("h7d7", testBoard, "dama por torre")
        assertResolvedUci("h7d7", testBoard, "reina come la torre")

        // Orden invertido: "come la torre con la dama" / "come el caballo con el alfil"
        assertResolvedUci("h7d7", testBoard, "come la torre con la dama")
        assertResolvedUci("b5c6", testBoard, "come el caballo con el alfil")
        assertResolvedUci("e3d5", testBoard, "captura el peón con el caballo")

        // Con casilla explícita
        assertResolvedUci("g4h5", testBoard, "peón por peón en hache cinco")
        assertResolvedUci("e3d5", testBoard, "caballo por peón en de cinco")

        // Captura con alfil por torre en posición dedicada ("come la torre con el alfil")
        val bishopRook = ChessBoard.fromFen("4k3/8/8/3r4/8/1B6/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("b3d5", bishopRook, "come la torre con el alfil")
        assertResolvedUci("b3d5", bishopRook, "con el alfil captura la torre")

        // Enroques y movimientos básicos
        val castlingBoth = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1").getOrThrow()
        assertResolvedUci("e1c1", castlingBoth, "enroque largo")
        val ambigCastle = SpanishChessVoiceParser.parse(castlingBoth, "enroque")
        assertTrue(ambigCastle is VoiceUtteranceOutcome.MoveAttempt)
        val castleRes = (ambigCastle as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Ambiguous
        assertEquals("¿Corto o largo?", ChessMoveSpeechFormatter.formatAmbiguityQuestion(castlingBoth, castleRes.candidates))

        // Solo enroque corto legal -> "enroque" resuelve directo a e1g1
        val castlingShortOnly = ChessBoard.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 0 1").getOrThrow()
        assertResolvedUci("e1g1", castlingShortOnly, "enroque")

        // "caballo efe tres" y "retrocede"
        assertResolvedUci("g1f3", ChessBoard.initial(), "caballo efe tres")
        assertEquals(VoiceUtteranceOutcome.Command(VoiceCommand.UNDO_MOVE), SpanishChessVoiceParser.parse(ChessBoard.initial(), "retrocede"))

        // Verify helper board unused warning stays clean
        assertTrue(clean.legalMoves().isNotEmpty() && board.legalMoves().isNotEmpty() && uniqueBoard.legalMoves().isNotEmpty() && b.legalMoves().isNotEmpty())
    }

    @Test
    fun `abbreviated algebraic pawn captures without saying peon resolve across files and synonyms`() {
        val exd5Board = ChessBoard.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("e4d5", exd5Board, "e por de cinco")
        assertResolvedUci("e4d5", exd5Board, "e equis de cinco")
        assertResolvedUci("e4d5", exd5Board, "e come de cinco")
        assertResolvedUci("e4d5", exd5Board, "e captura de cinco")
        assertResolvedUci("e4d5", exd5Board, "exd5")
        assertResolvedUci("e4d5", exd5Board, "e x d5")
        assertResolvedUci("e4d5", exd5Board, "e por de")
        assertResolvedUci("e4d5", exd5Board, "e equis de")
        assertResolvedUci("e4d5", exd5Board, "peón por peón en de cinco")

        // Columna be/ve y columna hache/ache/a che
        val bxc4Board = ChessBoard.fromFen("4k3/8/8/8/2p5/1P6/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("b3c4", bxc4Board, "be por ce cuatro")
        assertResolvedUci("b3c4", bxc4Board, "ve por ce cuatro")
        assertResolvedUci("b3c4", bxc4Board, "be equis ce cuatro")
        assertResolvedUci("b3c4", bxc4Board, "bxc4")

        val hxg5Board = ChessBoard.fromFen("4k3/8/8/6p1/7P/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("h4g5", hxg5Board, "hache por ge cinco")
        assertResolvedUci("h4g5", hxg5Board, "ache por ge cinco")
        assertResolvedUci("h4g5", hxg5Board, "a che por ge cinco")
        assertResolvedUci("h4g5", hxg5Board, "hache equis ge cinco")

        // Columna a por be ("a por be cuatro" no debe confundir "a" con preposición!)
        val axb4Board = ChessBoard.fromFen("4k3/8/8/8/1p6/P7/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("a3b4", axb4Board, "a por be cuatro")
        assertResolvedUci("a3b4", axb4Board, "a captura be cuatro")
    }

    @Test
    fun `abbreviated capture promotions and en passant resolve cleanly`() {
        // Promoción con captura abreviada: peón e7 captura torre d8
        val promoBoard = ChessBoard.fromFen("3rk3/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        assertResolvedUci("e7d8q", promoBoard, "e por de ocho dama")
        assertResolvedUci("e7d8r", promoBoard, "e equis de ocho corona torre")
        assertResolvedUci("e7d8b", promoBoard, "e come de ocho alfil")
        assertResolvedUci("e7d8n", promoBoard, "e captura de ocho caballo")

        // Sin especificar pieza de coronación -> Ambiguous con pregunta mínima
        val promoNoPiece = SpanishChessVoiceParser.parse(promoBoard, "e por de ocho")
        assertTrue(promoNoPiece is VoiceUtteranceOutcome.MoveAttempt)
        val promoRes = (promoNoPiece as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Ambiguous
        assertEquals(4, promoRes.candidates.size)
        assertEquals("¿Coronar dama, torre, alfil o caballo?", ChessMoveSpeechFormatter.formatAmbiguityQuestion(promoBoard, promoRes.candidates))

        // Captura al paso con "e por de seis" y con "peón por peón"
        val epBoard = ChessBoard.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1").getOrThrow()
        assertResolvedUci("e5d6", epBoard, "e por de seis")
        assertResolvedUci("e5d6", epBoard, "e equis de seis")
        assertResolvedUci("e5d6", epBoard, "peón por peón")
        assertResolvedUci("e5d6", epBoard, "peón come peón")
    }

    @Test
    fun `ambiguous captures ask only minimal differentiating detail and never pick arbitrarily`() {
        // Dos peones (c4 y e4) capturan peón d5 -> "peón por peón" es ambiguo!
        val twoPawnsSameDest = ChessBoard.fromFen("4k3/8/8/3p4/2P1P3/8/8/4K3 w - - 0 1").getOrThrow()
        val ambigSame = SpanishChessVoiceParser.parse(twoPawnsSameDest, "peón por peón")
        assertTrue(ambigSame is VoiceUtteranceOutcome.MoveAttempt)
        val resSame = (ambigSame as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Ambiguous
        assertEquals(2, resSame.candidates.size)
        val qSame = ChessMoveSpeechFormatter.formatAmbiguityQuestion(twoPawnsSameDest, resSame.candidates)
        assertTrue("Expected minimal origin prompt, got: $qSame", qSame.contains("ce") && qSame.contains("e"))

        // Pero especificando columna abreviada ("e por de cinco" vs "ce por de cinco") resuelve único!
        assertResolvedUci("e4d5", twoPawnsSameDest, "e por de cinco")
        assertResolvedUci("c4d5", twoPawnsSameDest, "ce por de cinco")

        // Dos capturas de peón a distintos destinos (e4xd5 y a4xb5)
        val twoPawnsDiffDest = ChessBoard.fromFen("4k3/8/8/1p1p4/P3P3/8/8/4K3 w - - 0 1").getOrThrow()
        val ambigDiff = SpanishChessVoiceParser.parse(twoPawnsDiffDest, "peón por peón")
        assertTrue(ambigDiff is VoiceUtteranceOutcome.MoveAttempt)
        val resDiff = (ambigDiff as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Ambiguous
        assertEquals(2, resDiff.candidates.size)
        val qDiff = ChessMoveSpeechFormatter.formatAmbiguityQuestion(twoPawnsDiffDest, resDiff.candidates)
        assertTrue("Expected minimal destination prompt, got: $qDiff", qDiff.contains("be cinco") && qDiff.contains("de cinco"))

        // Pero "peón por peón en de cinco" resuelve único!
        assertResolvedUci("e4d5", twoPawnsDiffDest, "peón por peón en de cinco")
    }

    @Test
    fun `letter confusions prompt safely and illegal captures are never substituted`() {
        val board = ChessBoard.fromFen("4k3/8/8/3p4/2P1P3/8/8/4K3 w - - 0 1").getOrThrow()
        // "ese por de cinco" (confusión ce/ese) -> NeedsConfirmation, NO ejecución silenciosa
        val eseConf = SpanishChessVoiceParser.parse(board, "ese por de cinco")
        assertTrue("Expected NeedsConfirmation for 'ese por de cinco', got $eseConf", eseConf is VoiceUtteranceOutcome.NeedsConfirmation)

        // Captura ilegal: no hay peón en e5, "e por e cinco" -> Invalid
        val illegal = SpanishChessVoiceParser.parse(board, "e por e cinco")
        assertTrue(illegal is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((illegal as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)

        // "dama por torre" cuando no hay torre -> Invalid (jamás sustituye por peón por peón!)
        val illegalPieceCap = SpanishChessVoiceParser.parse(board, "dama por torre")
        assertTrue(illegalPieceCap is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((illegalPieceCap as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)
    }

    @Test
    fun `nbest equivalent algebraic alternatives aggregate confidence mass and direct mode executes cleanly`() {
        val board = ChessBoard.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1").getOrThrow()
        val hyps = listOf(
            AsrHypothesis("e por de cinco", 0.36f),
            AsrHypothesis("e equis de cinco", 0.24f),
            AsrHypothesis("peón por peón en de cinco", 0.18f)
        )
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, moveNumber = 3)
        assertTrue(outcome is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("e4d5", ((outcome as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Masa agregada = 0.36 + 0.24 + 0.18 = 0.78 >= 0.55 -> Modo directo ejecuta SIN preguntar!
        assertFalse(
            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                mode = VoiceConfirmationMode.DIRECT_MODE,
                outcome = outcome,
                hypotheses = hyps,
                board = board
            )
        )
    }

    @Test
    fun `compact runtime vosk grammar includes abbreviated captures and stuck tts recovers cleanly`() {
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue(grammar.contains("\"equis\""))
        assertTrue(grammar.contains("\"enroque\""))
        assertTrue(grammar.contains("\"e por de\""))
        assertTrue(grammar.contains("\"e equis de\""))
        assertTrue(grammar.contains("\"be por ce\""))
        assertTrue(grammar.contains("\"hache por ge\""))
        assertTrue(grammar.contains("\"peón por peón\""))

        // Recuperación anti-bloqueo TTS en HalfDuplexVoiceCoordinator
        var now = 5_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 280L, nowMsProvider = { now })
        coord.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        coord.updateTurnState(userTurn = true)
        coord.onTtsSpeechStarted("Caballo efe tres.")
        coord.onTtsSpeechStarted("Peón de cinco.", queuedAdditional = true)
        assertTrue(coord.isSpeakingTts)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Simulando callback onDone perdido en pantalla apagada: watchdog desbloquea TTS y recupera escucha
        coord.forceClearStuckTts(shortEchoGuardMs = 180L)
        assertFalse(coord.isSpeakingTts)
        now += 200L
        assertEquals(VoicePipelineState.LISTENING_USER, coord.onEchoGuardTimerElapsed())
        assertTrue(coord.shouldAcceptAsrHypothesis())
    }

    private fun assertResolvedUci(expectedUci: String, board: ChessBoard, phrase: String) {
        val out = SpanishChessVoiceParser.parse(board, phrase, moveNumber = 5)
        assertTrue("Expected MoveAttempt for '$phrase', got $out", out is VoiceUtteranceOutcome.MoveAttempt)
        val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue("Expected Resolved($expectedUci) for '$phrase', got $res", res is MoveResolution.Resolved)
        assertEquals("Wrong move for '$phrase'", expectedUci, (res as MoveResolution.Resolved).move.toUci())
    }
}
