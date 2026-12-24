package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20AutoCommitLabTest {

    private fun testQuad(): BoardQuad = BoardQuad(
        topLeft = Point2D(0.15f, 0.15f),
        topRight = Point2D(0.85f, 0.15f),
        bottomRight = Point2D(0.85f, 0.85f),
        bottomLeft = Point2D(0.15f, 0.85f)
    )

    @Test
    fun highConfidenceMoveAutoCommitsBoardPgnVoiceAndDryRunBroadcast() {
        var nowMs = 10_000L
        val recorder = OtbPgnRecorder()
        val broadcaster = OtbLichessBroadcaster(timeProviderMs = { nowMs }).apply {
            updateConfig(OtbBroadcastConfig(mode = OtbBroadcastMode.DRY_RUN, minPushIntervalMs = 2000L))
        }
        val voiceGate = OtbVoiceCooldownGate(cooldownMs = 1200L, timeProviderMs = { nowMs })
        val coordinator = OtbAutoMoveCoordinator(
            pgnRecorder = recorder,
            broadcaster = broadcaster,
            voiceCooldownGate = voiceGate,
            candidateSource = OtbBoardStateProvider { OtbMoveCandidateProposal(uci = "e2e4", confidence = 0.92f) },
            autoCommitConfidenceThreshold = 0.85f,
            timeProviderMs = { nowMs }
        )

        val frame = OtbStabilizedFrame(
            boardQuad = testQuad(),
            calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
            previousSignature = recorder.currentFen(),
            currentSignature = "sig_after_e4",
            wasRecentlyOccluded = true,
            timestampMs = nowMs
        )

        val res = coordinator.onStabilizedFrame(
            frame = frame,
            voiceEnabled = true,
            recordPgnEnabled = true,
            broadcastEnabled = true
        )

        assertEquals(OtbAutoCommitOutcomeKind.COMMITTED, res.kind)
        assertEquals("e4", res.recordedSan)
        assertTrue(res.shouldSpeak)
        assertNotNull(res.pgn)
        assertTrue(res.pgn!!.contains("1.e4"))
        assertEquals(1, recorder.moveCount())
        assertEquals("e4", recorder.lastSan())
        assertEquals(1L, broadcaster.pushCount)
        assertEquals(1L, coordinator.autoMovesCommitted)
        assertEquals(OtbVoiceUiState.COOLDOWN, voiceGate.uiState(voiceEnabled = true))
    }

    @Test
    fun lowConfidenceOrAmbiguousProposalStaysPendingManual() {
        var proposal = OtbMoveCandidateProposal(uci = "e2e4", confidence = 0.62f, ambiguous = false)
        val recorder = OtbPgnRecorder()
        val broadcaster = OtbLichessBroadcaster()
        val voiceGate = OtbVoiceCooldownGate()
        val coordinator = OtbAutoMoveCoordinator(
            pgnRecorder = recorder,
            broadcaster = broadcaster,
            voiceCooldownGate = voiceGate,
            candidateSource = OtbBoardStateProvider { proposal },
            autoCommitConfidenceThreshold = 0.85f
        )

        val frame = OtbStabilizedFrame(
            boardQuad = testQuad(),
            calibrationState = OtbBoardCalibrationState.MANUAL_OVERRIDE,
            previousSignature = recorder.currentFen(),
            currentSignature = "sig_low_conf",
            wasRecentlyOccluded = true,
            timestampMs = 5_000L
        )

        // Baja confianza -> pendiente manual, NO modifica tablero ni PGN
        val low = coordinator.onStabilizedFrame(frame, voiceEnabled = true, recordPgnEnabled = true, broadcastEnabled = true)
        assertEquals(OtbAutoCommitOutcomeKind.PENDING_MANUAL, low.kind)
        assertNotNull(low.candidate)
        assertEquals(0, recorder.moveCount())
        assertEquals(0L, coordinator.autoMovesCommitted)
        assertEquals(1L, coordinator.autoMovesPendingManual)
        assertEquals(1L, coordinator.autoMoveLowConfidenceSkips)

        // Ambigua aunque tenga confianza alta -> también pendiente manual
        proposal = OtbMoveCandidateProposal(uci = "e2e4", confidence = 0.96f, ambiguous = true)
        val amb = coordinator.onStabilizedFrame(frame.copy(timestampMs = 6_000L), voiceEnabled = true, recordPgnEnabled = true, broadcastEnabled = true)
        assertEquals(OtbAutoCommitOutcomeKind.PENDING_MANUAL, amb.kind)
        assertEquals(0, recorder.moveCount())
        assertEquals(2L, coordinator.autoMovesPendingManual)
        assertEquals(1L, coordinator.autoMoveLowConfidenceSkips)
    }

    @Test
    fun antiDuplicateSkipsRepeatedStateAndUndoAllowsRetryAndCancelsPush() {
        var nowMs = 20_000L
        var nextUci = "e2e4"
        val recorder = OtbPgnRecorder()
        val broadcaster = OtbLichessBroadcaster(timeProviderMs = { nowMs }).apply {
            updateConfig(OtbBroadcastConfig(mode = OtbBroadcastMode.DRY_RUN, minPushIntervalMs = 2000L))
        }
        val voiceGate = OtbVoiceCooldownGate(cooldownMs = 1200L, timeProviderMs = { nowMs })
        val coordinator = OtbAutoMoveCoordinator(
            pgnRecorder = recorder,
            broadcaster = broadcaster,
            voiceCooldownGate = voiceGate,
            candidateSource = OtbBoardStateProvider { OtbMoveCandidateProposal(uci = nextUci, confidence = 0.95f) },
            timeProviderMs = { nowMs }
        )

        val frame1 = OtbStabilizedFrame(
            boardQuad = testQuad(),
            calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
            previousSignature = recorder.currentFen(),
            currentSignature = "sig_1",
            wasRecentlyOccluded = true,
            timestampMs = nowMs
        )
        assertEquals(OtbAutoCommitOutcomeKind.COMMITTED, coordinator.onStabilizedFrame(frame1, true, true, true).kind)
        assertEquals(1L, broadcaster.pushCount)

        // Misma firma/ply -> duplicado ignorado
        nowMs += 400L
        assertEquals(
            OtbAutoCommitOutcomeKind.SKIPPED_DUPLICATE,
            coordinator.onStabilizedFrame(frame1.copy(timestampMs = nowMs), true, true, true).kind
        )
        assertEquals(1, recorder.moveCount())

        // Segunda jugada rápida -> push en cola por throttle
        nextUci = "e7e5"
        nowMs += 300L
        val frame2 = frame1.copy(previousSignature = recorder.currentFen(), currentSignature = "sig_2", timestampMs = nowMs)
        val r2 = coordinator.onStabilizedFrame(frame2, true, true, true)
        assertEquals(OtbAutoCommitOutcomeKind.COMMITTED, r2.kind)
        assertFalse(r2.shouldSpeak) // cooldown de 1200 ms activo
        assertEquals(1, broadcaster.pendingQueueSize())

        // Deshacer revierte tablero/PGN, cancela push pendiente y resetea guarda anti-duplicado
        assertNotNull(recorder.undoLastMove())
        val canceled = broadcaster.cancelPendingPush("Push cancelado por Deshacer")
        coordinator.resetDuplicateGuard()
        assertEquals(1, canceled)
        assertEquals(0, broadcaster.pendingQueueSize())
        assertEquals(1, recorder.moveCount())
        assertEquals("e4", recorder.lastSan())

        val qa = OtbTelemetrySnapshot(
            autoMovesCommitted = coordinator.autoMovesCommitted,
            autoMovesPendingManual = coordinator.autoMovesPendingManual,
            autoMoveLowConfidenceSkips = coordinator.autoMoveLowConfidenceSkips,
            pgnMovesCount = recorder.moveCount(),
            broadcastMode = broadcaster.config.mode,
            broadcastPushCount = broadcaster.pushCount
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(qa.contains("autoCommit=2"))
        assertTrue(qa.contains("autoPend=0"))
        assertTrue(qa.contains("autoLowConf=0"))
        assertTrue(qa.contains("disk=false"))
    }
}
