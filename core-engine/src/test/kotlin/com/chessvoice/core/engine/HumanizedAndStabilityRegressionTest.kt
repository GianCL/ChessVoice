package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Pruebas de regresión AUT-CHESSVOICE-11B:
 * - Posiciones con pocas jugadas legales (1 jugada forzada, 2 jugadas en jaque).
 * - Jaque mate y ahogado (deben devolver lista vacía sin bloquear ni lanzar excepción).
 * - Motor educativo humanizado (Capa 1) y búsqueda selectiva acotada (Capa 2).
 */
class HumanizedAndStabilityRegressionTest {

    @Test
    fun `checkmate and stalemate return empty lists cleanly for both Kotlin tiers`() = runTest {
        val checkmateFen = "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3" // Fool's mate
        val stalemateFen = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"

        val tier1 = HumanizedBeginnerEngine(Random(7))
        val tier2 = LocalAlphaBetaEngine(Random(7))
        val cfg = EngineSearchConfig(depthLimit = 2, multiPv = 8, moveTimeMs = 200L, uciOptions = mapOf("QuiesceMaxPly" to "1"))

        assertTrue(tier1.evaluatePosition(checkmateFen, cfg).isEmpty())
        assertTrue(tier1.evaluatePosition(stalemateFen, cfg).isEmpty())
        assertTrue(tier2.evaluatePosition(checkmateFen, cfg).isEmpty())
        assertTrue(tier2.evaluatePosition(stalemateFen, cfg).isEmpty())
    }

    @Test
    fun `single and two legal move positions never exceed legal count or fail with high MultiPV`() = runTest {
        // Solo 1 jugada legal para el rey blanco: Kh1 -> Kg1 (torre negra da jaque en a1 y peón en g2 bloquea? Use exact 1-move FEN)
        val oneLegalMoveFen = "6k1/8/8/8/8/8/5PP1/r5K1 w - - 0 1" // Only Kh2!
        val twoLegalMovesFen = "6k1/8/8/8/8/8/5P2/r5K1 w - - 0 1" // Kg2, Kh2!

        assertEquals(1, ChessBoard.fromFen(oneLegalMoveFen).getOrThrow().legalMoves().size)
        assertEquals(2, ChessBoard.fromFen(twoLegalMovesFen).getOrThrow().legalMoves().size)

        val tier1 = HumanizedBeginnerEngine(Random(11))
        val tier2 = LocalAlphaBetaEngine(Random(11))
        val highMultiPvCfg = EngineSearchConfig(
            depthLimit = 2,
            multiPv = 8,
            moveTimeMs = 250L,
            uciOptions = mapOf("TempCp" to "120", "CaptureOversightPct" to "20", "RecaptureCheckPct" to "60", "QuiesceMaxPly" to "1")
        )

        val r1One = tier1.evaluatePosition(oneLegalMoveFen, highMultiPvCfg)
        val r2One = tier2.evaluatePosition(oneLegalMoveFen, highMultiPvCfg)
        assertEquals(1, r1One.size)
        assertEquals("g1h2", r1One.first().move.toUci())
        assertEquals(1, r2One.size)
        assertEquals("g1h2", r2One.first().move.toUci())

        val r1Two = tier1.evaluatePosition(twoLegalMovesFen, highMultiPvCfg)
        val r2Two = tier2.evaluatePosition(twoLegalMovesFen, highMultiPvCfg)
        assertTrue(r1Two.size in 1..2)
        assertEquals(2, r2Two.size)
    }

    @Test
    fun `humanized beginner finds mate in 1 reliably and penalizes incoherent back-and-forth shuffling`() = runTest {
        val mateInOneFen = "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1" // Re8#
        val tier1 = HumanizedBeginnerEngine(Random(42))
        val cfg = EngineSearchConfig(
            multiPv = 1,
            uciOptions = mapOf("TempCp" to "72", "CaptureOversightPct" to "10", "RecaptureCheckPct" to "78")
        )
        var mateHits = 0
        repeat(20) {
            val res = tier1.evaluatePosition(mateInOneFen, cfg)
            if (res.firstOrNull()?.move?.toUci() == "e1e8") mateHits++
        }
        assertTrue("Beginner 650 should spot simple back-rank mate in 1 almost always (got $mateHits/20)", mateHits >= 16)

        // Anti-shuffling check: after Nf3 e5, returning Ng1 should not dominate
        val afterNf3 = "rnbqkbnr/pppp1ppp/8/4p3/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 0 2"
        val cfgHist = cfg.copy(historyUci = listOf("g1f3", "e7e5"))
        var reverseCount = 0
        repeat(30) {
            val mv = tier1.evaluatePosition(afterNf3, cfgHist).first().move.toUci()
            if (mv == "f3g1") reverseCount++
        }
        assertTrue("Anti-shuffling must prevent repetitive back-and-forth moves (got $reverseCount/30)", reverseCount <= 2)
    }
}
