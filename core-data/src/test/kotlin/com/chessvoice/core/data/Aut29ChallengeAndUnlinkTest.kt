package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut29ChallengeAndUnlinkTest {

    @Test
    fun beaconCodec_neverLeaksRawEmailAndMatchesByAccountHash() {
        val secretEmail = "mateo.privado@gmail.com"
        val hash = MatchPeerDiscoveryCodec.hashAccountKey(secretEmail)
        val beacon = MatchPeerDiscoveryCodec.encodeBeacon(
            peerId = "peerA123",
            displayName = "Mateo G.",
            tcpPort = 48787,
            accountHash = hash,
            busy = false
        )
        assertFalse("El beacon no debe incluir el correo en claro", beacon.contains("@"))
        assertFalse("El beacon no debe incluir el dominio del correo", beacon.contains("gmail"))

        val decoded = MatchPeerDiscoveryCodec.decodeBeacon(beacon, "192.168.1.10", nowMs = 1_000L)
        assertNotNull(decoded)
        assertEquals("Mateo G.", decoded!!.safeDisplayName)
        assertEquals("192.168.1.10:48787", decoded.endpoint)
        assertFalse(decoded.busy)

        val byEmail = MatchPeerDiscoveryCodec.findMatchingPeers(listOf(decoded), "Mateo.Privado@GMAIL.com")
        assertEquals(1, byEmail.size)
        val byName = MatchPeerDiscoveryCodec.findMatchingPeers(listOf(decoded), "mateo")
        assertEquals(1, byName.size)
        val byOther = MatchPeerDiscoveryCodec.findMatchingPeers(listOf(decoded), "otro@gmail.com")
        assertTrue(byOther.isEmpty())

        val pruned = MatchPeerDiscoveryCodec.pruneStale(listOf(decoded), nowMs = 20_000L)
        assertTrue(pruned.isEmpty())
    }

    @Test
    fun challengeFlow_acceptRejectAndBusyWithoutManualCode() {
        val m2101 = TwoPlayerChallengeCoordinator()
        val smA127 = TwoPlayerChallengeCoordinator()
        val peerB = DiscoveredLanPeer("sm", "Gian F.", "192.168.1.11:48787", lastSeenMs = 100L)

        // 1. Invitación y rechazo explícito
        val invite1 = m2101.startOutgoingChallenge(peerB, "Mateo G.", "192.168.1.10:48787", "WHITE", nowMs = 1_000L)
        assertEquals(MatchChallengeStatus.PENDING, m2101.status)
        val inc1 = smA127.onIncomingChallenge(invite1, "Gian F.", "192.168.1.11:48787", nowMs = 1_010L)
        assertEquals(MatchChallengeStatus.PENDING, inc1.status)
        val rej = smA127.rejectIncomingChallenge("Gian F.", "192.168.1.11:48787", busy = false, nowMs = 1_020L)!!
        val resRej = m2101.onChallengeResponse(rej.replyEvent!!, nowMs = 1_030L)
        assertEquals(MatchChallengeStatus.REJECTED, resRej.status)
        assertFalse(m2101.isLinked)

        // 2. Nueva invitación y aceptación (auto-negocia sessionId sin código)
        val invite2 = m2101.startOutgoingChallenge(peerB, "Mateo G.", "192.168.1.10:48787", "WHITE", nowMs = 2_000L)
        smA127.onIncomingChallenge(invite2, "Gian F.", "192.168.1.11:48787", nowMs = 2_010L)
        val acc = smA127.acceptIncomingChallenge("Gian F.", "192.168.1.11:48787", nowMs = 2_020L)!!
        assertEquals(MatchChallengeStatus.ACCEPTED, acc.status)
        assertEquals("BLACK", acc.assignedLocalSideName)
        val resAcc = m2101.onChallengeResponse(acc.replyEvent!!, nowMs = 2_030L)
        assertEquals(MatchChallengeStatus.ACCEPTED, resAcc.status)
        assertEquals("WHITE", resAcc.assignedLocalSideName)
        assertEquals(m2101.pairingInfo.sessionId, smA127.pairingInfo.sessionId)
        assertTrue(m2101.isLinked && smA127.isLinked)

        // 3. Tercer equipo intenta desafiar mientras están ocupados -> BUSY automático
        val third = TwoPlayerChallengeCoordinator()
        val invite3 = third.startOutgoingChallenge(peerB, "Ana L.", "192.168.1.12:48787", "WHITE", nowMs = 3_000L)
        val busyDecision = smA127.onIncomingChallenge(invite3, "Gian F.", "192.168.1.11:48787", nowMs = 3_010L)
        assertEquals(MatchChallengeStatus.BUSY, busyDecision.status)
        assertEquals(MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY, busyDecision.replyEvent?.eventType)
        val resBusy = third.onChallengeResponse(busyDecision.replyEvent!!, nowMs = 3_020L)
        assertEquals(MatchChallengeStatus.BUSY, resBusy.status)
    }

    @Test
    fun fiveMoveMatchAndUnlink_syncsCleanlyAndInvalidatesOldSeq() {
        val whiteCoord = TwoPlayerChallengeCoordinator()
        val blackCoord = TwoPlayerChallengeCoordinator()
        val peerBlack = DiscoveredLanPeer("black", "SM-A127M", "192.168.1.11:48787", lastSeenMs = 1_000L)

        val inv = whiteCoord.startOutgoingChallenge(peerBlack, "M2101K6G", "192.168.1.10:48787", "WHITE", nowMs = 1_000L)
        blackCoord.onIncomingChallenge(inv, "SM-A127M", "192.168.1.11:48787", nowMs = 1_010L)
        val acc = blackCoord.acceptIncomingChallenge("SM-A127M", "192.168.1.11:48787", nowMs = 1_020L)!!
        whiteCoord.onChallengeResponse(acc.replyEvent!!, nowMs = 1_030L)
        val sessionId = whiteCoord.pairingInfo.sessionId

        var whiteState = TwoPlayerMatchState(localSide = LocalPlayerSide.WHITE)
        var blackState = TwoPlayerMatchState(localSide = LocalPlayerSide.BLACK)
        var whiteClock = ChessClockState()
        var blackClock = ChessClockState()
        val whiteJournal = MatchEventJournal(sessionId)
        val blackJournal = MatchEventJournal(sessionId)

        // 5 semijugadas alternadas: 1. e4 e5 2. Nf3 Nc6 3. Bb5
        val plies = listOf(
            Triple(true, "e4", "e2e4"),
            Triple(false, "e5", "e7e5"),
            Triple(true, "Nf3", "g1f3"),
            Triple(false, "Nc6", "b8c6"),
            Triple(true, "Bb5", "f1b5")
        )
        var now = 10_000L
        plies.forEach { (isWhiteTurn, san, _) ->
            now += 1_500L
            val senderState = if (isWhiteTurn) whiteState else blackState
            val senderClock = if (isWhiteTurn) whiteClock else blackClock
            val senderJournal = if (isWhiteTurn) whiteJournal else blackJournal
            val receiverJournal = if (isWhiteTurn) blackJournal else whiteJournal
            val out = TwoPlayerMatchEngine.applyMoveInput(senderState, senderClock, san, now) as TwoPlayerApplyOutcome.Applied
            val last = out.state.moves.last()
            val ev = MatchSyncEvent(
                seq = senderJournal.nextLocalSeq(),
                sessionId = sessionId,
                round = 1,
                board = 1,
                moveSan = last.san,
                moveUci = last.uci,
                ply = last.ply,
                whiteClockMs = out.clock.whiteRemainingMs,
                blackClockMs = out.clock.blackRemainingMs
            )
            assertTrue(senderJournal.ingest(ev).accepted)
            val rx = receiverJournal.ingest(ev)
            assertTrue(rx.accepted && !rx.duplicate && !rx.conflictDetected)

            val appliedRemote = TwoPlayerMatchEngine.applyRemoteMoveEvent(
                state = if (isWhiteTurn) blackState else whiteState,
                clock = if (isWhiteTurn) blackClock else whiteClock,
                moveUci = ev.moveUci,
                moveSan = ev.moveSan,
                remoteWhiteClockMs = ev.whiteClockMs,
                remoteBlackClockMs = ev.blackClockMs,
                nowMs = now
            ) as TwoPlayerApplyOutcome.Applied

            if (isWhiteTurn) {
                whiteState = out.state; whiteClock = out.clock
                blackState = appliedRemote.state; blackClock = appliedRemote.clock
            } else {
                blackState = out.state; blackClock = out.clock
                whiteState = appliedRemote.state; whiteClock = appliedRemote.clock
            }
        }

        assertEquals(5, whiteState.moves.size)
        assertEquals(5, blackState.moves.size)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5"), whiteState.moves.map { it.san })
        assertEquals(whiteState.currentBoard.toFen(), blackState.currentBoard.toFen())
        assertEquals(0, whiteJournal.discrepancyCount())
        assertEquals(0, blackJournal.discrepancyCount())

        // Desvincular invalida sessionId y seq previos
        val unlink = whiteCoord.unlink("M2101K6G", notifyPeer = true, nowMs = 25_000L)
        assertNotNull(unlink.unlinkEvent)
        assertFalse(whiteCoord.isLinked)
        assertNotEquals(sessionId, unlink.newPairingInfo.sessionId)

        val staleMove = MatchSyncEvent(
            seq = 6L,
            sessionId = sessionId,
            round = 1,
            board = 1,
            moveSan = "a6",
            moveUci = "a7a6",
            ply = 6,
            whiteClockMs = 590_000L,
            blackClockMs = 590_000L
        )
        assertFalse("Paquete de sesión revocada debe ser descartado", whiteCoord.shouldAcceptMatchEvent(staleMove))

        // Re-enlace limpio sin código
        val relink = whiteCoord.startOutgoingChallenge(peerBlack, "M2101K6G", "192.168.1.10:48787", "WHITE", nowMs = 30_000L)
        assertNotEquals(sessionId, relink.sessionId)
        assertNull(blackCoord.unlink("SM-A127M", notifyPeer = false, nowMs = 30_005L).unlinkEvent)
        blackCoord.onIncomingChallenge(relink, "SM-A127M", "192.168.1.11:48787", nowMs = 30_010L)
        val reacc = blackCoord.acceptIncomingChallenge("SM-A127M", "192.168.1.11:48787", nowMs = 30_020L)!!
        whiteCoord.onChallengeResponse(reacc.replyEvent!!, nowMs = 30_030L)
        assertTrue(whiteCoord.isLinked && blackCoord.isLinked)
        assertEquals(whiteCoord.pairingInfo.sessionId, blackCoord.pairingInfo.sessionId)
    }
}
