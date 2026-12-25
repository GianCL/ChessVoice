package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut24MultiLinkAndRelayTest {

    @Test
    fun journalOrdersOutOfOrderEventsDeduplicatesAndFlagsConflictsWithoutDroppingMoves() {
        val journal = MatchEventJournal(sessionId = "mesa_1_2_ABC123", round = 1, board = 2)
        val e1 = MatchSyncEvent(1, "mesa_1_2_ABC123", 1, 2, "e4", "e2e4", 1, 598_000L, 600_000L)
        val e3 = MatchSyncEvent(3, "mesa_1_2_ABC123", 1, 2, "Nf3", "g1f3", 3, 595_000L, 597_000L)
        val e2 = MatchSyncEvent(2, "mesa_1_2_ABC123", 1, 2, "e5", "e7e5", 2, 598_000L, 597_000L)

        assertTrue(journal.ingest(e3).accepted)
        assertTrue(journal.ingest(e1).accepted)
        assertEquals(listOf(2L), journal.missingSeqs())

        assertTrue(journal.ingest(e2).accepted)
        assertTrue(journal.missingSeqs().isEmpty())
        assertEquals(listOf(1L, 2L, 3L), journal.orderedEvents().map { it.seq })

        val dup = journal.ingest(e2)
        assertFalse(dup.accepted)
        assertTrue(dup.duplicate)
        assertFalse(dup.conflictDetected)

        val conflict = journal.ingest(e2.copy(moveSan = "c5", moveUci = "c7c5"))
        assertTrue(conflict.conflictDetected)
        assertTrue(conflict.event.discrepancyFlag)
        assertTrue(journal.discrepancyCount() >= 2)
        assertEquals(3, journal.orderedEvents().size)
        assertEquals(1, journal.allConflicts().size)

        val pgn = journal.buildConsolidatedPgn(
            eventName = "Torneo Club",
            dateStr = "2026.12.24",
            whiteName = "Ana",
            blackName = "Luis",
            resultPgn = "*"
        )
        assertTrue(pgn.contains("""[Round "1.2"]"""))
        assertTrue(pgn.contains("""[Discrepancies """))
        assertTrue(pgn.contains("⚑"))

        // AUT-28: reset de sesión limpia diario sin dejar conflictos colgados
        journal.resetSession()
        assertEquals(0, journal.orderedEvents().size)
        assertEquals(0, journal.discrepancyCount())
    }

    @Test
    fun transportRouterUsesLanThenInternetRelayWithoutBluetooth() {
        assertEquals(
            listOf(MatchTransportMode.AUTO, MatchTransportMode.WIFI_LAN, MatchTransportMode.RELAY_ONLY),
            MatchTransportMode.entries
        )

        val sample = MatchSyncEvent(1, "s1", 1, 1, "e4", "e2e4", 1, 600_000L, 600_000L)

        fun adapter(mode: MatchTransportMode, available: Boolean, succeeds: Boolean) =
            object : MatchTransportAdapter {
                override val mode: MatchTransportMode = mode
                override fun isAvailable(): Boolean = available
                override fun send(event: MatchSyncEvent): Boolean = succeeds
            }

        // 1. LAN caído -> fallback automático a RELAY_ONLY (Internet / Lichess)
        val relayOnlyUp = MatchTransportRouter(
            listOf(
                adapter(MatchTransportMode.WIFI_LAN, available = false, succeeds = false),
                adapter(MatchTransportMode.RELAY_ONLY, available = true, succeeds = true)
            )
        ).dispatch(MatchTransportMode.AUTO, sample)
        assertEquals(MatchTransportMode.RELAY_ONLY, relayOnlyUp.deliveredMode)
        assertEquals(MatchActiveLinkStatus.RELAY_LIVE, relayOnlyUp.status)
        assertTrue(relayOnlyUp.usedFallback)
        assertFalse(relayOnlyUp.queuedForOutbox)

        // 2. Ambos caídos -> encola en Outbox sin detener el reloj
        val offline = MatchTransportRouter(
            listOf(
                adapter(MatchTransportMode.WIFI_LAN, available = false, succeeds = false),
                adapter(MatchTransportMode.RELAY_ONLY, available = false, succeeds = false)
            )
        ).dispatch(MatchTransportMode.AUTO, sample)
        assertNull(offline.deliveredMode)
        assertEquals(MatchActiveLinkStatus.RECONNECTING, offline.status)
        assertTrue(offline.queuedForOutbox)
    }

    @Test
    fun broadcastOutboxDeduplicatesBackoffAndClearSessionWorkProperly() {
        val outbox = BroadcastOutbox(baseBackoffMs = 2_000L, maxBackoffMs = 60_000L)
        val e1 = MatchSyncEvent(1, "s1", 1, 1, "e4", "e2e4", 1, 599_000L, 600_000L)
        assertTrue(outbox.enqueue(e1, nowMs = 0L))
        assertFalse(outbox.enqueue(e1, nowMs = 100L))
        assertEquals("Cola 1", outbox.statusBadge(MatchActiveLinkStatus.LOCAL))

        val r1 = outbox.flushDue(nowMs = 0L) { BroadcastSendOutcome.RetryableError("sin red") }
        assertEquals(1, r1.failedCount)
        assertEquals(2_000L, outbox.nextRetryDelayMs(0L))

        val rSkip = outbox.flushDue(nowMs = 1_500L) { BroadcastSendOutcome.Sent }
        assertEquals(1, rSkip.skippedNotDueCount)

        outbox.flushDue(nowMs = 2_000L) { BroadcastSendOutcome.RetryableError("timeout") }
        assertEquals(4_000L, outbox.nextRetryDelayMs(2_000L))

        val rOk = outbox.flushDue(nowMs = 6_000L) { BroadcastSendOutcome.Sent }
        assertEquals(1, rOk.sentCount)
        assertEquals(0, outbox.pendingCount())
        assertEquals("Internet", outbox.statusBadge(MatchActiveLinkStatus.RELAY_LIVE))
        assertFalse(outbox.enqueue(e1, nowMs = 7_000L))

        outbox.clearSession()
        assertTrue(outbox.enqueue(e1, nowMs = 8_000L))
    }

    @Test
    fun pairingQrBadgeAndResetMatchWorkProperly() {
        val pairing = MatchPairingInfo.generate(round = 3, board = 7, transportMode = MatchTransportMode.WIFI_LAN, hostHint = "192.168.1.42:48787", seedMs = 123456L)
        val parsed = MatchPairingInfo.parseQrPayload(pairing.toQrPayload())
        assertNotNull(parsed)
        assertEquals(pairing, parsed)

        assertEquals("2/2 conectados · LAN · 19:50:10", formatTwoPhoneConnectionBadge(MatchActiveLinkStatus.WIFI_LAN, 0, "19:50:10"))
        assertEquals("2/2 conectados · Lichess", formatTwoPhoneConnectionBadge(MatchActiveLinkStatus.RELAY_LIVE, 0, "", isLichessRelay = true))
        assertEquals("Esperando par · Cola 2", formatTwoPhoneConnectionBadge(MatchActiveLinkStatus.RECONNECTING, 2))
        assertEquals("Desconectado · Local", formatTwoPhoneConnectionBadge(MatchActiveLinkStatus.LOCAL, 0))

        var state = TwoPlayerMatchState(whiteName = "Ana", blackName = "Luis", inputMode = TwoPlayerInputMode.VOICE)
        state = TwoPlayerMatchEngine.resetMatch(state)
        assertEquals("Ana", state.whiteName)
        assertEquals("Luis", state.blackName)
        assertEquals(TwoPlayerInputMode.VOICE, state.inputMode)
        assertTrue(state.moves.isEmpty())

        assertFalse(LichessRelayContract.canPublish(MatchDeviceRole.PLAYER))
        assertTrue(LichessRelayContract.canPublish(MatchDeviceRole.ARBITER_BROADCASTER))
        assertTrue(LichessRelayContract.isValidRelayUrl("https://relay.club.example/api/broadcast/publish"))
        assertTrue(LichessRelayContract.isValidRelayUrl("http://192.168.1.20:8080/publish"))
        assertFalse(LichessRelayContract.isValidRelayUrl("http://public-site.example/publish"))
    }
}
