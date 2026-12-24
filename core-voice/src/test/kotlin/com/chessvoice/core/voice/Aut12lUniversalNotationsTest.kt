package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12lUniversalNotationsTest {

    @Test
    fun `all pawn capture notations for dxc6 resolve identically to d5c6`() {
        // Solo el peón blanco en d5 puede capturar al peón negro en c6
        val singleCapBoard = ChessBoard.fromFen("4k3/8/2p5/3P4/8/8/8/4K3 w - - 0 1").getOrThrow()
        val variants = listOf(
            "de por ce seis",
            "de equis ce seis",
            "d x c 6",
            "d x c seis",
            "dxc6",
            "peón por ce seis",
            "peón de por ce seis",
            "peón come en ce seis",
            "peón de come en ce seis",
            "por ce seis",
            "come en ce seis"
        )
        for (phrase in variants) {
            val out = SpanishChessVoiceParser.parse(singleCapBoard, phrase)
            assertTrue("Falló variante «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("No resolvió «$phrase»: $res", res is MoveResolution.Resolved)
            assertEquals("UCI erróneo para «$phrase»", "d5c6", (res as MoveResolution.Resolved).move.toUci())
        }
    }

    @Test
    fun `when both b5 and d5 pawns can capture c6 elliptical por ce seis is ambiguous while dxc6 resolves directly`() {
        val twoCapBoard = ChessBoard.fromFen("4k3/8/2p5/1P1P4/8/8/8/4K3 w - - 0 1").getOrThrow()

        // Elíptica sin columna de origen -> DEBE pedir aclaración (Ambiguous)
        listOf("por ce seis", "peón por ce seis", "come en ce seis").forEach { phrase ->
            val out = SpanishChessVoiceParser.parse(twoCapBoard, phrase)
            assertTrue("«$phrase» debía ser MoveAttempt Ambiguous, obtuve: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("«$phrase» debía ser Ambiguous: $res", res is MoveResolution.Ambiguous)
            val ucis = (res as MoveResolution.Ambiguous).candidates.map { it.toUci() }.toSet()
            assertEquals(setOf("b5c6", "d5c6"), ucis)
        }

        // Con columna de origen -> DEBE resolver directamente d5c6
        listOf("de por ce seis", "de equis ce seis", "dxc6", "peón de por ce seis").forEach { phrase ->
            val out = SpanishChessVoiceParser.parse(twoCapBoard, phrase)
            assertTrue("«$phrase» debía resolver d5c6: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("«$phrase» debía ser Resolved: $res", res is MoveResolution.Resolved)
            assertEquals("d5c6", (res as MoveResolution.Resolved).move.toUci())
        }
    }

    @Test
    fun `piece captures across natural and equis operators resolve cleanly`() {
        val nf3Cap = ChessBoard.fromFen("4k3/8/8/8/8/5p2/8/4K1N1 w - - 0 1").getOrThrow()
        listOf("caballo equis efe tres", "caballo come en efe tres", "caballo por efe tres", "caballo captura en efe tres")
            .forEach { phrase ->
                val out = SpanishChessVoiceParser.parse(nf3Cap, phrase)
                assertTrue("Falló «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
                assertEquals("g1f3", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
            }

        val bishopCap = ChessBoard.fromFen("4k3/8/8/3p4/4B3/8/8/4K3 w - - 0 1").getOrThrow()
        val bOut = SpanishChessVoiceParser.parse(bishopCap, "alfil por peón")
        assertEquals("e4d5", ((bOut as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        val queenCap = ChessBoard.fromFen("4k3/8/8/3r4/3Q4/8/8/4K3 w - - 0 1").getOrThrow()
        val qOut = SpanishChessVoiceParser.parse(queenCap, "dama por torre")
        assertEquals("d4d5", ((qOut as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `promotions including igual and promueve resolve exact piece`() {
        val promoBoard = ChessBoard.fromFen("k7/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        val checks = listOf(
            "e ocho igual dama" to "e7e8q",
            "e ocho dama" to "e7e8q",
            "peón corona caballo" to "e7e8n",
            "e ocho promueve a dama" to "e7e8q",
            "e ocho torre" to "e7e8r",
            "e ocho alfil" to "e7e8b"
        )
        for ((phrase, uci) in checks) {
            val out = SpanishChessVoiceParser.parse(promoBoard, phrase)
            assertTrue("Falló coronación «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            val res = (out as VoiceUtteranceOutcome.MoveAttempt).resolution
            assertTrue("No resolvió coronación «$phrase»: $res", res is MoveResolution.Resolved)
            assertEquals("UCI erróneo para «$phrase»", uci, (res as MoveResolution.Resolved).move.toUci())
        }
    }

    @Test
    fun `castling variants including bare corto largo and cero cero resolve cleanly`() {
        val castleBoard = ChessBoard.fromFen("r3k2r/pppp1ppp/2n2n2/4p3/2B1P3/2N2N2/PPPP1PPP/R3K2R w KQkq - 4 5").getOrThrow()
        listOf("corto", "enroque corto", "o o", "cero cero").forEach { phrase ->
            val out = SpanishChessVoiceParser.parse(castleBoard, phrase)
            assertTrue("Falló enroque corto «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals("e1g1", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        }
        listOf("largo", "enroque largo", "o o o", "cero cero cero").forEach { phrase ->
            val out = SpanishChessVoiceParser.parse(castleBoard, phrase)
            assertTrue("Falló enroque largo «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals("e1c1", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        }
    }

    @Test
    fun `file and rank disambiguations resolve uniquely`() {
        // Dos caballos blancos pueden ir a d2: b1 y f3
        val knightDisambig = ChessBoard.fromFen("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1").getOrThrow()
        listOf("caballo be de dos", "caballo de be a de dos").forEach { phrase ->
            val out = SpanishChessVoiceParser.parse(knightDisambig, phrase)
            assertTrue("Falló desambiguación «$phrase»: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals("b1d2", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        }

        // Dos torres blancas en columna e (e1 y e5) pueden ir a e3
        val rookDisambig = ChessBoard.fromFen("k7/8/8/4R3/8/8/8/4R1K1 w - - 0 1").getOrThrow()
        val rOut = SpanishChessVoiceParser.parse(rookDisambig, "torre uno a e tres")
        assertTrue("Falló desambiguación de fila «torre uno a e tres»: $rOut", rOut is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("e1e3", ((rOut as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `compact Vosk grammar stays lightweight under 10 KB`() {
        val grammarJson = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val bytes = grammarJson.toByteArray(Charsets.UTF_8).size
        assertTrue("Gramática Vosk superó 10 KB: $bytes B", bytes < 10_240)
        assertTrue(grammarJson.contains("\"repite jugada\""))
        assertTrue(grammarJson.contains("\"igual\""))
        assertTrue(grammarJson.contains("\"cero cero\""))
    }
}
