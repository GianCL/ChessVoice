package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut31ResignAndRematchTest {

    @Test
    fun resign_closesMatchWithOppositeWinner() {
        val wState = TwoPlayerMatchState(localSide = LocalPlayerSide.WHITE)
        val wResigned = TwoPlayerMatchEngine.resign(wState, LocalPlayerSide.WHITE)
        assertEquals(TwoPlayerMatchResult.BLACK_WIN, wResigned.result)
        assertTrue(wResigned.isFinished)

        val bState = TwoPlayerMatchState(localSide = LocalPlayerSide.BLACK)
        val bResigned = TwoPlayerMatchEngine.resign(bState, LocalPlayerSide.BLACK)
        assertEquals(TwoPlayerMatchResult.WHITE_WIN, bResigned.result)

        val bothState = TwoPlayerMatchState(localSide = LocalPlayerSide.BOTH)
        val afterE4 = (TwoPlayerMatchEngine.applyMoveInput(bothState, ChessClockState(), "e4", 1_000L) as TwoPlayerApplyOutcome.Applied).state
        // Al turno de Negras, resign(BOTH) rinde a Negras -> gana Blancas
        assertEquals(TwoPlayerMatchResult.WHITE_WIN, TwoPlayerMatchEngine.resign(afterE4, LocalPlayerSide.BOTH).result)
    }

    @Test
    fun rematch_swapsColorsRotatesSessionAndInvalidatesPreviousSeq() {
        val whiteCoord = TwoPlayerChallengeCoordinator()
        val blackCoord = TwoPlayerChallengeCoordinator()
        val peerB = DiscoveredLanPeer("b", "SM-A127M", "192.168.1.11:48787")

        val inv = whiteCoord.startOutgoingChallenge(peerB, "Mateo G.", "192.168.1.10:48787", "WHITE", nowMs = 1_000L)
        blackCoord.onIncomingChallenge(inv, "Gian F.", "192.168.1.11:48787", nowMs = 1_010L)
        val acc = blackCoord.acceptIncomingChallenge("Gian F.", "192.168.1.11:48787", nowMs = 1_020L)!!
        whiteCoord.onChallengeResponse(acc.replyEvent!!, nowMs = 1_030L)
        val oldSession = whiteCoord.pairingInfo.sessionId

        var wMatch = TwoPlayerMatchState(
            localSide = LocalPlayerSide.WHITE,
            whiteName = "Mateo G.",
            blackName = "Gian F.",
            clockSoundEnabled = false,
            autoMicOnTurn = true
        )
        wMatch = (TwoPlayerMatchEngine.applyMoveInput(wMatch, ChessClockState(), "e4", 2_000L) as TwoPlayerApplyOutcome.Applied).state
        wMatch = TwoPlayerMatchEngine.resign(wMatch, LocalPlayerSide.WHITE)

        // Solicitar y rechazar primero
        val req1 = whiteCoord.startRematchRequest("Mateo G.", nowMs = 3_000L)
        assertEquals(MatchRematchStatus.PENDING_OUTGOING, whiteCoord.rematchStatus)
        blackCoord.onIncomingRematchRequest()
        assertEquals(MatchRematchStatus.PENDING_INCOMING, blackCoord.rematchStatus)
        val dec = blackCoord.declineRematch("Gian F.", nowMs = 3_010L)
        assertEquals(MatchSyncEvent.EVENT_TYPE_REMATCH_DECLINE, dec.eventType)
        whiteCoord.onRematchDeclinedFromPeer()
        assertEquals(MatchRematchStatus.DECLINED, whiteCoord.rematchStatus)

        // Solicitar y aceptar -> rota sessionId, invierte colores y conserva preferencias
        whiteCoord.startRematchRequest("Mateo G.", nowMs = 4_000L)
        blackCoord.onIncomingRematchRequest()
        val (newPairing, acceptEv) = blackCoord.acceptRematch("Gian F.", nowMs = 4_020L)
        whiteCoord.onRematchAcceptedFromPeer(acceptEv)

        assertNotEquals(oldSession, newPairing.sessionId)
        assertEquals(newPairing.sessionId, whiteCoord.pairingInfo.sessionId)
        assertTrue(whiteCoord.isSessionRevoked(oldSession))
        assertTrue(blackCoord.isSessionRevoked(oldSession))
        assertFalse(whiteCoord.shouldAcceptMatchEvent(req1))

        val rematchState = TwoPlayerMatchEngine.startRematchSwapColors(wMatch)
        assertEquals(LocalPlayerSide.BLACK, rematchState.localSide)
        assertEquals("Gian F.", rematchState.whiteName)
        assertEquals("Mateo G.", rematchState.blackName)
        assertTrue(rematchState.moves.isEmpty())
        assertEquals(TwoPlayerMatchResult.ONGOING, rematchState.result)
        assertFalse(rematchState.clockSoundEnabled)
        assertTrue(rematchState.autoMicOnTurn)
    }
}
