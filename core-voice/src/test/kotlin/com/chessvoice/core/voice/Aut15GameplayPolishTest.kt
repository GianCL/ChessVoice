package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias de AUT-CHESSVOICE-15:
 * - Anuncio hablado con desambiguación explícita (`Tfe1`, `Cbd2`, `T1e3`, `Tfxe1`).
 * - Reconocimiento de captura al paso (`"peón al paso"`, `"al paso"`, `"captura al paso"`, `"e por de seis"`)
 *   con 1 opción legal (resolución directa) y 2 opciones legales (solicita desambiguación por columna).
 */
class Aut15GameplayPolishTest {

    @Test
    fun `spoken move announces file and rank disambiguation for Tfe1 Cbd2 T1e3 and captures`() {
        // 1) Tfe1 (dos torres en la 1.ª fila: a1 y f1 pueden ir a e1)
        val boardRfe1 = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R4RK1 w - - 0 1").getOrThrow()
        val rfe1 = boardRfe1.legalMoves().first { it.toUci() == "f1e1" }
        val rfe1Phrase = ChessMoveSpeechFormatter.formatNaturalMovePhrase(boardRfe1, rfe1, sanHint = "Rfe1")
        assertEquals("torre de efe e uno", rfe1Phrase)
        assertEquals("Torre de efe e uno.", ChessMoveSpeechFormatter.formatUserMoveConfirmation(boardRfe1, rfe1, GameStatus.Ongoing(false), sanHint = "Rfe1"))
        // También debe desambiguar automáticamente aunque sanHint sea nulo
        assertEquals("torre de efe e uno", ChessMoveSpeechFormatter.formatNaturalMovePhrase(boardRfe1, rfe1, sanHint = null))

        // 2) Cbd2 (dos caballos: b1 y f3 pueden ir a d2)
        val boardNbd2 = ChessBoard.fromFen("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1").getOrThrow()
        val nbd2 = boardNbd2.legalMoves().first { it.toUci() == "b1d2" }
        assertEquals("caballo de be de dos", ChessMoveSpeechFormatter.formatNaturalMovePhrase(boardNbd2, nbd2, sanHint = "Nbd2"))
        assertEquals("Caballo de be de dos", ChessMoveSpeechFormatter.formatSpokenMove(boardNbd2, nbd2, GameStatus.Ongoing(false), verboseFullAnnouncement = false, sanHint = "Nbd2"))

        // 3) T1e3 (dos torres en la MISMA columna e: e1 y e7 pueden ir a e3)
        val boardR1e3 = ChessBoard.fromFen("k7/4R3/8/8/8/8/8/4R1K1 w - - 0 1").getOrThrow()
        val r1e3 = boardR1e3.legalMoves().first { it.toUci() == "e1e3" }
        assertEquals("torre de uno e tres", ChessMoveSpeechFormatter.formatNaturalMovePhrase(boardR1e3, r1e3, sanHint = "R1e3"))
        assertEquals("Torre de uno e tres.", ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(boardR1e3, r1e3, GameStatus.Ongoing(false), sanHint = "R1e3"))

        // 4) Tfxe1 (captura desambiguada: torre a1 y torre f1 pueden capturar caballo en e1)
        val boardRfxe1 = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3nRK1 w - - 0 1").getOrThrow()
        val rfxe1 = boardRfxe1.legalMoves().first { it.toUci() == "f1e1" }
        assertEquals("torre de efe por e uno", ChessMoveSpeechFormatter.formatNaturalMovePhrase(boardRfxe1, rfxe1, sanHint = "Rfxe1"))
    }

    @Test
    fun `en passant phrases resolve directly with one legal option and ask disambiguation with two`() {
        val compactGrammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        assertTrue(compactGrammar.contains("\"peón al paso\""))
        assertTrue(compactGrammar.contains("\"al paso\""))
        assertTrue(compactGrammar.contains("\"captura al paso\""))

        // Caso A: UNA sola captura al paso legal (peón blanco e5 captura d5->d6 al paso)
        val singleEpBoard = ChessBoard.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1").getOrThrow()
        for (phrase in listOf("al paso", "peón al paso", "captura al paso", "come al paso", "e por de seis")) {
            val out = SpanishChessVoiceParser.parse(singleEpBoard, phrase, moveNumber = 10)
            assertTrue("Debe resolver '$phrase' como MoveAttempt, obtuvo $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("Debe resolver '$phrase' como Resolved, obtuvo $res", res is MoveResolution.Resolved)
            val mv = (res as MoveResolution.Resolved).move
            assertTrue("Debe marcar isEnPassant=true para '$phrase'", mv.isEnPassant)
            assertEquals("e5d6", mv.toUci())
        }

        // Caso B: DOS capturas al paso legales (peones blancos c5 y e5 -> d6 al paso)
        val doubleEpBoard = ChessBoard.fromFen("4k3/8/8/2PpP3/8/8/8/4K3 w - d6 0 1").getOrThrow()
        val ambOut = SpanishChessVoiceParser.parse(doubleEpBoard, "peón al paso", moveNumber = 12)
        assertTrue("Debe devolver MoveAttempt para dos al paso legales", ambOut is VoiceUtteranceOutcome.MoveAttempt)
        val ambRes = (ambOut as VoiceUtteranceOutcome.MoveAttempt).resolution
        assertTrue("Debe pedir desambiguación con 2 capturas al paso legales, obtuvo $ambRes", ambRes is MoveResolution.Ambiguous)
        val epCandidates = (ambRes as MoveResolution.Ambiguous).candidates
        assertEquals(2, epCandidates.size)
        val q = ChessMoveSpeechFormatter.formatAmbiguityQuestion(doubleEpBoard, epCandidates)
        assertTrue("Pregunta debe incluir columnas c y e: $q", q.contains("ce") && q.contains("e"))

        // Desambiguación por columna con "e al paso" y "ce al paso"
        val ePick = SpanishChessVoiceParser.parse(doubleEpBoard, "e al paso", moveNumber = 12)
        assertEquals("e5d6", ((ePick as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val cPick = SpanishChessVoiceParser.parse(doubleEpBoard, "ce al paso", moveNumber = 12)
        assertEquals("c5d6", ((cPick as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Sin captura al paso disponible -> rechaza sin inventar jugada
        val noEpBoard = ChessBoard.initial()
        val invalidOut = SpanishChessVoiceParser.parse(noEpBoard, "peón al paso", moveNumber = 1)
        assertTrue(invalidOut is VoiceUtteranceOutcome.MoveAttempt)
        assertTrue((invalidOut as VoiceUtteranceOutcome.MoveAttempt).resolution is MoveResolution.Invalid)
    }
}
