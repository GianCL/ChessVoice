package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.data.ChallengeModeProposal
import com.chessvoice.core.data.SharedMatchModeLockStatus
import com.chessvoice.core.data.SharedModeSelection
import com.chessvoice.core.data.SharedModeSyncCoordinator
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerInputMode
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut60SharedModeLockAndSyncTest {

    private fun playE4(state: TwoPlayerMatchState): TwoPlayerMatchState {
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        return (TwoPlayerMatchEngine.applyMoveInput(state, clock, "e4", 1_000L) as TwoPlayerApplyOutcome.Applied).state
    }

    @Test
    fun `mode is editable before first move and locked during active match`() {
        val coord = SharedModeSyncCoordinator()
        val initial = TwoPlayerMatchState()
        assertFalse(coord.isModeLocked(initial))

        // Antes de la 1.ª jugada: permite cambiar a Voz + A ciegas
        val pre = coord.trySelectLocalMode(
            state = initial,
            nextInputMode = TwoPlayerInputMode.VOICE,
            nextBlindfold = true,
            isPeerConnected = false,
            sessionId = "S1"
        )
        assertTrue(pre.changed)
        assertFalse(pre.blocked)
        assertEquals(TwoPlayerInputMode.VOICE, pre.state.inputMode)
        assertTrue(pre.state.blindfoldEnabled)
        assertEquals(SharedMatchModeLockStatus.PEER_OFFLINE, pre.status)
        assertNull(pre.syncEvent)

        // Tras la 1.ª jugada: bloquea cualquier cambio (incluido a ciegas)
        val active = playE4(pre.state)
        assertTrue(coord.isModeLocked(active))
        val locked = coord.trySelectLocalMode(
            state = active,
            nextInputMode = TwoPlayerInputMode.SCORE_BOARD,
            nextBlindfold = false,
            isPeerConnected = true,
            sessionId = "S1"
        )
        assertFalse(locked.changed)
        assertTrue(locked.blocked)
        assertEquals(TwoPlayerInputMode.VOICE, locked.state.inputMode)
        assertTrue(locked.state.blindfoldEnabled)
        assertEquals(SharedModeSyncCoordinator.MODE_LOCKED_MESSAGE, locked.state.lastFeedback)
        assertEquals(SharedMatchModeLockStatus.LOCKED_IN_GAME, locked.status)
        assertNull(locked.syncEvent)
    }

    @Test
    fun `rematch and game close unlock mode and rotate session epoch`() {
        val coord = SharedModeSyncCoordinator()
        val active = playE4(TwoPlayerMatchState())
        assertTrue(coord.isModeLocked(active))

        val drawn = TwoPlayerMatchEngine.closeWithDrawAgreement(active)
        assertFalse(coord.isModeLocked(drawn))

        val prevEpoch = coord.sessionEpoch
        val nextEpoch = coord.rotateEpochForNewMatch()
        assertEquals(prevEpoch + 1L, nextEpoch)
        val rematch = TwoPlayerMatchEngine.startRematchSwapColors(drawn)
        assertFalse(coord.isModeLocked(rematch))

        val changed = coord.trySelectLocalMode(
            state = rematch,
            nextInputMode = TwoPlayerInputMode.VOICE,
            nextBlindfold = false,
            isPeerConnected = true,
            sessionId = "S2"
        )
        assertTrue(changed.changed)
        assertEquals(SharedMatchModeLockStatus.PENDING_PEER, changed.status)
        assertNotNull(changed.syncEvent)
        assertEquals(nextEpoch, changed.syncEvent!!.seq)
    }

    @Test
    fun `two phone mode sync exchanges ack and rejects duplicate or stale epochs`() {
        val peerA = SharedModeSyncCoordinator(initialEpoch = 2L)
        val peerB = SharedModeSyncCoordinator(initialEpoch = 2L)
        val stateA = TwoPlayerMatchState()
        val stateB = TwoPlayerMatchState()

        val encode = SharedModeSelection(TwoPlayerInputMode.VOICE, true).encodeToken()
        assertEquals(SharedModeSelection(TwoPlayerInputMode.VOICE, true), SharedModeSelection.decodeToken(encode))

        val outA = peerA.trySelectLocalMode(
            state = stateA,
            nextInputMode = TwoPlayerInputMode.VOICE,
            nextBlindfold = true,
            isPeerConnected = true,
            sessionId = "ROOM_60"
        )
        val ev = outA.syncEvent!!
        assertEquals(SharedMatchModeLockStatus.PENDING_PEER, peerA.syncStatus)

        // Peer B acepta y devuelve ACK
        val inB = peerB.onIncomingModeSync(stateB, ev)
        assertTrue(inB.accepted)
        assertEquals(TwoPlayerInputMode.VOICE, inB.state.inputMode)
        assertTrue(inB.state.blindfoldEnabled)
        assertEquals(SharedMatchModeLockStatus.SYNCED, peerB.syncStatus)
        assertNotNull(inB.ackEvent)

        // Anti-rebote: evento duplicado se ignora
        val dupB = peerB.onIncomingModeSync(inB.state, ev)
        assertFalse(dupB.accepted)
        assertNull(dupB.ackEvent)

        // Anti-epoch antiguo: epoch menor se ignora
        val stale = peerB.onIncomingModeSync(inB.state, ev.copy(seq = 1L, moveSan = "SCORE_BOARD|0"))
        assertFalse(stale.accepted)

        // Peer A recibe ACK y queda sincronizado
        assertTrue(peerA.onIncomingModeAck(inB.ackEvent!!))
        assertEquals(SharedMatchModeLockStatus.SYNCED, peerA.syncStatus)

        // Si Peer B ya empezó la partida, rechaza un MODE_SYNC remoto
        val activeB = playE4(inB.state)
        val blockedRemote = peerB.onIncomingModeSync(activeB, ev.copy(seq = 3L, moveSan = "SCORE_BOARD|0"))
        assertFalse(blockedRemote.accepted)
        assertEquals(SharedMatchModeLockStatus.LOCKED_IN_GAME, blockedRemote.status)
    }

    @Test
    fun `challenge mode proposal encodes decodes and agrees mode across both peers`() {
        val proposal = ChallengeModeProposal(
            inputMode = TwoPlayerInputMode.VOICE,
            blindfoldEnabled = true,
            officialTournament = true,
            epoch = 4L
        )
        val encoded = proposal.encode()
        val decoded = ChallengeModeProposal.decode(encoded)
        assertEquals(proposal, decoded)
        assertEquals("Voz + A ciegas · Oficial (Torneo)", proposal.labelEs)
        assertNull(ChallengeModeProposal.decode("INVALID"))

        val agreedState = decoded!!.applyToState(TwoPlayerMatchState())
        assertEquals(TwoPlayerInputMode.VOICE, agreedState.inputMode)
        assertTrue(agreedState.blindfoldEnabled)
        assertTrue(agreedState.lastFeedback.contains("Oficial (Torneo)"))
    }
}
