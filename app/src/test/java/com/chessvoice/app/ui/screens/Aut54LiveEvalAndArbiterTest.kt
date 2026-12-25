package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.ArbiterProposalStatus
import com.chessvoice.core.data.ChessResultsXmlExporter
import com.chessvoice.core.data.LiveEvalPolicy
import com.chessvoice.core.data.LiveMirrorMode
import com.chessvoice.core.data.RateLimitBackoffPolicy
import com.chessvoice.core.data.TournamentResultProposal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut54LiveEvalAndArbiterTest {

    @Test
    fun `casual ttl is 1 hour while tournament and simul stay distinct`() {
        assertEquals(1, LiveMirrorMode.CASUAL.ttlHours)
        assertEquals(24, LiveMirrorMode.TOURNAMENT.ttlHours)
        assertEquals(12, LiveMirrorMode.SIMUL.ttlHours)
    }

    @Test
    fun `eval bar policy and fair play lock work as expected`() {
        assertEquals(0.5f, LiveEvalPolicy.whiteAdvantageFraction(null, null), 0.001f)
        assertEquals(1.0f, LiveEvalPolicy.whiteAdvantageFraction(null, 2), 0.001f)
        assertEquals(0.0f, LiveEvalPolicy.whiteAdvantageFraction(null, -1), 0.001f)
        assertTrue(LiveEvalPolicy.whiteAdvantageFraction(400, null) > 0.65f)
        assertTrue(LiveEvalPolicy.whiteAdvantageFraction(-400, null) < 0.35f)

        val lines = listOf("1. e4 e5 2. Nf3", "1. d4 d5 2. c4")
        // En torneo en curso se bloquean mejores jugadas
        assertFalse(LiveEvalPolicy.canShowLiveBestMoves(LiveMirrorMode.TOURNAMENT, "*"))
        assertTrue(LiveEvalPolicy.sanitizeBestLinesForMode(LiveMirrorMode.TOURNAMENT, "*", lines).isEmpty())
        // Al cerrar el torneo se habilitan
        assertTrue(LiveEvalPolicy.canShowLiveBestMoves(LiveMirrorMode.TOURNAMENT, "1-0"))
        assertEquals(2, LiveEvalPolicy.sanitizeBestLinesForMode(LiveMirrorMode.TOURNAMENT, "1-0", lines).size)
        // En amistosa se permiten
        assertTrue(LiveEvalPolicy.canShowLiveBestMoves(LiveMirrorMode.CASUAL, "*"))
        assertEquals(2, LiveEvalPolicy.sanitizeBestLinesForMode(LiveMirrorMode.CASUAL, "*", lines).size)
    }

    @Test
    fun `chess results xml exports only approved proposals escapes xml and never leaks sid`() {
        val proposals = listOf(
            TournamentResultProposal(
                tournamentRef = "COPA-2026",
                boardUid = "M1",
                round = 1,
                whiteName = "Mateo & Cía",
                blackName = "Sofía \"L.\"",
                proposedResult = "1-0",
                status = ArbiterProposalStatus.APPROVED
            ),
            TournamentResultProposal(
                tournamentRef = "COPA-2026",
                boardUid = "M2",
                round = 1,
                whiteName = "Diego",
                blackName = "Ana",
                proposedResult = "0-1",
                status = ArbiterProposalStatus.PENDING_ARBITER
            )
        )
        val xml = ChessResultsXmlExporter.formatUpdResultBatchXml("COPA-2026", 1, proposals)
        assertTrue(xml.contains("""boardUid="M1""""))
        assertTrue(xml.contains("Mateo &amp; Cía"))
        assertTrue(xml.contains("Sofía &quot;L.&quot;"))
        assertFalse(xml.contains("""boardUid="M2""""))
        assertFalse(xml.contains("sid=", ignoreCase = true))
    }

    @Test
    fun `rate limit backoff clamps retry after header safely`() {
        val backoff = RateLimitBackoffPolicy()
        assertTrue(backoff.canSendNow(1_000L))
        assertEquals(60L, backoff.recordRateLimit("999", nowMs = 1_000L))
        assertFalse(backoff.canSendNow(30_000L))
        assertTrue(backoff.canSendNow(62_000L))
        assertEquals(2L, backoff.recordRateLimit("0", nowMs = 100_000L))
        backoff.reset()
        assertTrue(backoff.canSendNow(100_000L))
    }
}
