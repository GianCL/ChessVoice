package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut25RelayIdempotencyAndConflictTest {

    @Test
    fun httpStatusClassificationAndPermanentDropWorkProperly() {
        assertTrue(LichessRelayContract.classifyHttpStatus(200) is BroadcastSendOutcome.Sent)
        assertTrue(LichessRelayContract.classifyHttpStatus(201) is BroadcastSendOutcome.Sent)
        assertTrue(LichessRelayContract.classifyHttpStatus(429) is BroadcastSendOutcome.RetryableError)
        assertTrue(LichessRelayContract.classifyHttpStatus(503) is BroadcastSendOutcome.RetryableError)
        assertTrue(LichessRelayContract.classifyHttpStatus(409) is BroadcastSendOutcome.PermanentError)
        assertTrue(LichessRelayContract.classifyHttpStatus(403) is BroadcastSendOutcome.PermanentError)

        val outbox = BroadcastOutbox(baseBackoffMs = 2_000L, maxBackoffMs = 60_000L)
        val e1 = MatchSyncEvent(1, "s_idemp", 1, 1, "e4", "e2e4", 1, 599_000L, 600_000L)
        val e2 = MatchSyncEvent(2, "s_idemp", 1, 1, "e5", "e7e5", 2, 599_000L, 598_000L)
        outbox.enqueue(e1, 0L)
        outbox.enqueue(e2, 0L)

        val report = outbox.flushDue(0L) { ev ->
            if (ev.seq == 1L) LichessRelayContract.classifyHttpStatus(403, "rol inválido")
            else LichessRelayContract.classifyHttpStatus(429, "rate limit")
        }
        assertEquals(1, report.droppedPermanentCount)
        assertEquals(1, report.failedCount)
        assertEquals(1, report.remainingCount)
        assertEquals(2_000L, outbox.nextRetryDelayMs(0L))
    }

    @Test
    fun resolveConflictClearsFlagWithoutLosingAnyMove() {
        val journal = MatchEventJournal(sessionId = "s_conf", round = 2, board = 4)
        journal.ingest(MatchSyncEvent(1, "s_conf", 2, 4, "e4", "e2e4", 1, 590_000L, 600_000L))
        journal.ingest(MatchSyncEvent(2, "s_conf", 2, 4, "e5", "e7e5", 2, 590_000L, 595_000L))
        val c = journal.ingest(MatchSyncEvent(2, "s_conf", 2, 4, "c5", "c7c5", 2, 590_000L, 594_000L))
        assertTrue(c.conflictDetected)
        assertTrue(journal.discrepancyCount() >= 2)

        assertTrue(journal.resolveConflict(seq = 2L, chosenMoveSan = "c5", chosenMoveUci = "c7c5"))
        assertEquals(0, journal.discrepancyCount())
        assertTrue(journal.allConflicts().isEmpty())
        assertEquals(2, journal.orderedEvents().size)
        assertEquals("c5", journal.orderedEvents().first { it.seq == 2L }.moveSan)
        assertFalse(journal.orderedEvents().first { it.seq == 2L }.discrepancyFlag)
    }
}
