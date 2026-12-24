package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20BroadcastLabTest {

    @Test
    fun pgnRecorderValidatesRecordsUndoesAndExportsHeaders() {
        val recorder = OtbPgnRecorder()
        assertFalse(recorder.persistFramesToDisk)
        assertEquals(0, recorder.moveCount())
        assertFalse(recorder.canUndo())

        // Ilegal en posición inicial
        assertNull(recorder.validateCandidateUci("e2e5"))
        assertNull(recorder.recordUci("e2e5"))

        // Legal: e2e4 -> e7e5 -> g1f3
        val cand1 = recorder.validateCandidateUci("e2e4", confidence = 0.99f)
        assertNotNull(cand1)
        assertEquals("e4", cand1!!.san)
        assertTrue(cand1.spokenSpanish.isNotBlank())

        assertNotNull(recorder.recordValidatedMove(cand1))
        assertNotNull(recorder.recordUci("e7e5"))
        assertNotNull(recorder.recordUci("g1f3"))
        assertEquals(3, recorder.moveCount())
        assertEquals("Nf3", recorder.lastSan())
        assertTrue(recorder.canUndo())

        val pgn = recorder.exportPgn()
        assertTrue(pgn.contains("""[Event "Tablero físico (Beta)"]"""))
        assertTrue(pgn.contains("1.e4 e5 2.Nf3"))

        val undone = recorder.undoLastMove()
        assertNotNull(undone)
        assertEquals("Nf3", undone!!.san)
        assertEquals(2, recorder.moveCount())
        assertEquals("e5", recorder.lastSan())

        recorder.reset()
        assertEquals(0, recorder.moveCount())
        assertNull(recorder.lastSan())
    }

    @Test
    fun broadcasterDryRunThrottlesAndRespectsOffMode() {
        var nowMs = 10_000L
        val broadcaster = OtbLichessBroadcaster(timeProviderMs = { nowMs })

        // Por defecto OFF: no envía
        val offRes = broadcaster.enqueueAndPush("1.e4 *", moveCount = 1)
        assertFalse(offRes.ok)
        assertEquals(0L, broadcaster.pushCount)

        // Activar DRY_RUN seguro (sin token)
        broadcaster.updateConfig(
            OtbBroadcastConfig(
                mode = OtbBroadcastMode.DRY_RUN,
                roundId = "demo-round",
                minPushIntervalMs = 2000L,
                maxQueueSize = 2
            )
        )
        val first = broadcaster.enqueueAndPush("1.e4 *", moveCount = 1)
        assertTrue(first.ok)
        assertTrue(first.dryRun)
        assertEquals(1L, broadcaster.pushCount)

        // Push rápido dentro de ventana de throttle -> en cola, no incrementa pushCount
        nowMs += 500L
        val second = broadcaster.enqueueAndPush("1.e4 e5 *", moveCount = 2)
        assertTrue(second.throttled)
        assertEquals(1L, broadcaster.pushCount)
        assertEquals(1, broadcaster.pendingQueueSize())

        // Al pasar 2000 ms -> envía el último PGN acumulado
        nowMs += 1600L
        val flushed = broadcaster.flushPending()
        assertNotNull(flushed)
        assertTrue(flushed!!.ok)
        assertTrue(flushed.summary.contains("2 jug."))
        assertEquals(2L, broadcaster.pushCount)
        assertEquals(0, broadcaster.pendingQueueSize())
    }

    @Test
    fun broadcasterRetriesErrorsCapsQueueAndNeverLeaksToken() {
        var nowMs = 5_000L
        var calls = 0
        val secretToken = "lip_super_secret_token_do_not_leak"
        val failingTransport = OtbBroadcastTransport { _, _ ->
            calls++
            if (calls <= 3) {
                OtbBroadcastPushResult(ok = false, statusCode = 503, summary = "Error de red (SocketTimeoutException)")
            } else {
                OtbBroadcastPushResult(ok = true, statusCode = 200, summary = "LIVE OK (HTTP 200)")
            }
        }
        val broadcaster = OtbLichessBroadcaster(
            liveTransport = failingTransport,
            timeProviderMs = { nowMs }
        )
        broadcaster.updateConfig(
            OtbBroadcastConfig(
                mode = OtbBroadcastMode.LIVE,
                roundId = "r12345",
                apiToken = secretToken,
                minPushIntervalMs = 0L,
                maxQueueSize = 2,
                maxRetries = 2
            )
        )

        val r1 = broadcaster.enqueueAndPush("1.e4 *", 1)
        assertFalse(r1.ok)
        assertEquals(1, broadcaster.failedAttempts)
        assertEquals(1, broadcaster.pendingQueueSize())

        val r2 = broadcaster.enqueueAndPush("1.e4 e5 *", 2)
        assertFalse(r2.ok)
        assertEquals(2, broadcaster.failedAttempts)
        assertEquals(2, broadcaster.pendingQueueSize())

        // 3er fallo supera maxRetries=2 -> limpia cola
        val r3 = broadcaster.enqueueAndPush("1.e4 e5 2.Nf3 *", 3)
        assertFalse(r3.ok)
        assertEquals(0, broadcaster.pendingQueueSize())
        assertTrue(broadcaster.lastStatus.contains("límite de reintentos"))
        assertFalse(broadcaster.lastStatus.contains(secretToken))
        assertTrue(broadcaster.recentLog().none { it.contains(secretToken) })

        // Reintento posterior exitoso
        val r4 = broadcaster.enqueueAndPush("1.e4 e5 2.Nf3 Nc6 *", 4)
        assertTrue(r4.ok)
        assertEquals(1L, broadcaster.pushCount)

        // clearSecrets borra apiToken de memoria
        broadcaster.clearSecrets()
        assertEquals("", broadcaster.config.apiToken)
    }

    @Test
    fun httpTransportRejectsMissingCredentialsAndInvalidRoundId() {
        val transport = LichessBroadcastHttpTransport()
        val req = OtbBroadcastPushRequest(roundId = "bad round / id", pgn = "1.e4 *", moveCount = 1, timestampMs = 0L)
        assertFalse(transport.pushPgn(req, apiToken = "").ok)
        assertFalse(transport.pushPgn(req, apiToken = "dummy").ok)
    }

    @Test
    fun endToEndValidatorVoiceCooldownPgnBroadcastUndoAndQaReport() {
        var nowMs = 1_000L
        val recorder = OtbPgnRecorder()
        val validator = recorder.createMoveValidator()
        val broadcaster = OtbLichessBroadcaster(timeProviderMs = { nowMs }).apply {
            updateConfig(OtbBroadcastConfig(mode = OtbBroadcastMode.DRY_RUN, minPushIntervalMs = 1000L))
        }
        val voiceGate = OtbVoiceCooldownGate(cooldownMs = 1200L, timeProviderMs = { nowMs })

        // Simular -> Validar -> Voz (1ª pasa) -> PGN -> Broadcast DRY_RUN
        val sim1 = recorder.pickNextSimulatedCandidate()!!
        val val1 = validator.validateCandidateTransition(recorder.currentFen(), sim1.uci, sim1.confidence)
        assertNotNull(val1)
        assertTrue(voiceGate.tryAcquire())
        assertNotNull(recorder.recordValidatedMove(val1!!))
        val push1 = broadcaster.enqueueAndPush(recorder.exportPgn(), recorder.moveCount())
        assertTrue(push1.ok)
        assertTrue(push1.dryRun)

        // 2ª jugada muy rápida -> voz throttled por enfriamiento 1200 ms
        nowMs += 400L
        val sim2 = recorder.pickNextSimulatedCandidate()!!
        assertFalse(voiceGate.tryAcquire())
        assertEquals(1L, voiceGate.throttledCount)
        assertNotNull(recorder.recordValidatedMove(sim2))
        assertEquals(2, recorder.moveCount())

        // Deshacer
        assertNotNull(recorder.undoLastMove())
        assertEquals(1, recorder.moveCount())

        val report = OtbTelemetrySnapshot(
            pgnMovesCount = recorder.moveCount(),
            broadcastMode = broadcaster.config.mode,
            broadcastPushCount = broadcaster.pushCount,
            lastBroadcastStatus = broadcaster.lastStatus
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(report.contains("pgnMoves=1"))
        assertTrue(report.contains("broadcast=DRY_RUN"))
        assertTrue(report.contains("pushes=1"))
        assertTrue(report.contains("disk=false"))
    }
}
