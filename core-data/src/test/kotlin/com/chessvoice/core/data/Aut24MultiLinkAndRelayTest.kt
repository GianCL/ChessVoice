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

        // Duplicado exacto -> ignorado sin conflicto
        val dup = journal.ingest(e2)
        assertFalse(dup.accepted)
        assertTrue(dup.duplicate)
        assertFalse(dup.conflictDetected)

        // Conflicto real en seq=2 con jugada distinta -> marcado ⚑ y conservado sin perder jugadas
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
        assertTrue(pgn.contains("1. e4 e5"))
        assertTrue(pgn.contains("2. Nf3"))
    }

    @Test
    fun transportRouterFallsBackCleanlyAcrossWifiBluetoothRelayAndOffline() {
        val sample = MatchSyncEvent(1, "s1", 1, 1, "e4", "e2e4", 1, 600_000L, 600_000L)

        fun adapter(mode: MatchTransportMode, available: Boolean, succeeds: Boolean) =
            object : MatchTransportAdapter {
                override val mode: MatchTransportMode = mode
                override fun isAvailable(): Boolean = available
                override fun send(event: MatchSyncEvent): Boolean = succeeds
            }

        // 1. WIFI caído -> fallback automático a BT
        val wifiDownBtUp = MatchTransportRouter(
            listOf(
                adapter(MatchTransportMode.WIFI_LAN, available = false, succeeds = false),
                adapter(MatchTransportMode.BLUETOOTH, available = true, succeeds = true),
                adapter(MatchTransportMode.RELAY_ONLY, available = true, succeeds = true)
            )
        ).dispatch(MatchTransportMode.AUTO, sample)
        assertEquals(MatchTransportMode.BLUETOOTH, wifiDownBtUp.deliveredMode)
        assertEquals(MatchActiveLinkStatus.BLUETOOTH, wifiDownBtUp.status)
        assertTrue(wifiDownBtUp.usedFallback)
        assertFalse(wifiDownBtUp.queuedForOutbox)

        // 2. WIFI y BT caídos -> fallback a RELAY_ONLY
        val relayOnlyUp = MatchTransportRouter(
            listOf(
                adapter(MatchTransportMode.WIFI_LAN, available = true, succeeds = false),
                adapter(MatchTransportMode.BLUETOOTH, available = false, succeeds = false),
                adapter(MatchTransportMode.RELAY_ONLY, available = true, succeeds = true)
            )
        ).dispatch(MatchTransportMode.AUTO, sample)
        assertEquals(MatchTransportMode.RELAY_ONLY, relayOnlyUp.deliveredMode)
        assertEquals(MatchActiveLinkStatus.RELAY_LIVE, relayOnlyUp.status)
        assertTrue(relayOnlyUp.usedFallback)

        // 3. Todos caídos -> encola en Outbox sin excepción
        val offline = MatchTransportRouter(
            listOf(
                adapter(MatchTransportMode.WIFI_LAN, available = false, succeeds = false),
                adapter(MatchTransportMode.BLUETOOTH, available = false, succeeds = false),
                adapter(MatchTransportMode.RELAY_ONLY, available = false, succeeds = false)
            )
        ).dispatch(MatchTransportMode.AUTO, sample)
        assertNull(offline.deliveredMode)
        assertEquals(MatchActiveLinkStatus.RECONNECTING, offline.status)
        assertTrue(offline.queuedForOutbox)
    }

    @Test
    fun broadcastOutboxDeduplicatesAndUsesExponentialBackoff() {
        val outbox = BroadcastOutbox(baseBackoffMs = 2_000L, maxBackoffMs = 60_000L)
        val e1 = MatchSyncEvent(1, "s1", 1, 1, "e4", "e2e4", 1, 599_000L, 600_000L)
        assertTrue(outbox.enqueue(e1, nowMs = 0L))
        assertFalse(outbox.enqueue(e1, nowMs = 100L))
        assertEquals("Cola 1", outbox.statusBadge(MatchActiveLinkStatus.LOCAL))

        // Fallo #1 -> backoff 2 s
        val r1 = outbox.flushDue(nowMs = 0L) { BroadcastSendOutcome.RetryableError("sin red") }
        assertEquals(1, r1.failedCount)
        assertEquals(2_000L, outbox.nextRetryDelayMs(0L))

        // Antes de los 2 s -> omitido
        val rSkip = outbox.flushDue(nowMs = 1_500L) { BroadcastSendOutcome.Sent }
        assertEquals(1, rSkip.skippedNotDueCount)
        assertEquals(1, outbox.pendingCount())

        // Fallo #2 en t=2000 -> backoff 4 s
        outbox.flushDue(nowMs = 2_000L) { BroadcastSendOutcome.RetryableError("timeout") }
        assertEquals(4_000L, outbox.nextRetryDelayMs(2_000L))

        // Envío correcto en t=6000 -> cola vacía y deduplicación posterior garantizada
        val rOk = outbox.flushDue(nowMs = 6_000L) { BroadcastSendOutcome.Sent }
        assertEquals(1, rOk.sentCount)
        assertEquals(0, outbox.pendingCount())
        assertEquals("En vivo", outbox.statusBadge(MatchActiveLinkStatus.RELAY_LIVE))
        assertFalse(outbox.enqueue(e1, nowMs = 7_000L))

        // Tope máximo de backoff
        assertEquals(60_000L, outbox.computeBackoffMs(10))
    }

    @Test
    fun pairingQrCodecEventJsonAndRelayContractRulesWorkProperly() {
        val pairing = MatchPairingInfo.generate(round = 3, board = 7, transportMode = MatchTransportMode.WIFI_LAN, hostHint = "192.168.1.42:8787", seedMs = 123456L)
        val qr = pairing.toQrPayload()
        assertTrue(qr.startsWith("reyes-match://v1?"))
        val parsed = MatchPairingInfo.parseQrPayload(qr)
        assertNotNull(parsed)
        assertEquals(pairing, parsed)

        // Código corto manual
        val shortParsed = MatchPairingInfo.parseQrPayload("ab12cd")
        assertNotNull(shortParsed)
        assertEquals("AB12CD", shortParsed!!.shortCode)

        // Serialización JSON de evento
        val ev = MatchSyncEvent(4, pairing.sessionId, 3, 7, "O-O", "e1g1", 9, 500_000L, 480_000L)
        val decoded = MatchSyncEventCodec.decode(MatchSyncEventCodec.encode(ev))
        assertEquals(ev, decoded)

        // Rol y validación de URL relay (sin tokens en APK)
        assertFalse(LichessRelayContract.canPublish(MatchDeviceRole.PLAYER))
        assertTrue(LichessRelayContract.canPublish(MatchDeviceRole.ARBITER_BROADCASTER))
        assertTrue(LichessRelayContract.isValidRelayUrl("https://relay.club.example/api/broadcast/publish"))
        assertTrue(LichessRelayContract.isValidRelayUrl("http://192.168.1.20:8080/publish"))
        assertFalse(LichessRelayContract.isValidRelayUrl("http://public-site.example/publish"))
        assertFalse(LichessRelayContract.isValidRelayUrl(""))
    }
}
