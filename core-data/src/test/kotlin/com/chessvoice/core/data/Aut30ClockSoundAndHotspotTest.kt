package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut30ClockSoundAndHotspotTest {

    @Test
    fun clockSoundToggle_controlsLocalAndRemoteMovesWithoutTtsCollision() {
        val baseClock = ChessClockState()
        val enabledState = TwoPlayerMatchState(clockSoundEnabled = true)
        val disabledState = TwoPlayerMatchState(clockSoundEnabled = false)

        // Jugada local con clockSoundEnabled=true y sin TTS activo -> suena
        val localOut = TwoPlayerMatchEngine.applyMoveInput(enabledState, baseClock, "e4", nowMs = 1_000L) as TwoPlayerApplyOutcome.Applied
        assertTrue(localOut.clockSwitched)
        assertTrue(TwoPlayerMatchEngine.shouldPlayClockClick(localOut.state, localOut.clock, ttsActiveOrEchoBlocked = false, clockSwitched = localOut.clockSwitched))

        // Jugada local con TTS activo/bloqueado -> NO colisiona
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(localOut.state, localOut.clock, ttsActiveOrEchoBlocked = true, clockSwitched = localOut.clockSwitched))

        // Jugada local con clockSoundEnabled=false -> silenciado
        val localMuted = TwoPlayerMatchEngine.applyMoveInput(disabledState, baseClock, "e4", nowMs = 1_000L) as TwoPlayerApplyOutcome.Applied
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(localMuted.state, localMuted.clock, ttsActiveOrEchoBlocked = false, clockSwitched = localMuted.clockSwitched))

        // Jugada remota (`applyRemoteMoveEvent`) con toggle ON vs OFF
        val remoteOn = TwoPlayerMatchEngine.applyRemoteMoveEvent(
            state = localOut.state,
            clock = localOut.clock,
            moveUci = "e7e5",
            moveSan = "e5",
            remoteWhiteClockMs = 600_000L,
            remoteBlackClockMs = 598_000L,
            nowMs = 2_000L
        ) as TwoPlayerApplyOutcome.Applied
        assertTrue(TwoPlayerMatchEngine.shouldPlayClockClick(remoteOn.state, remoteOn.clock, ttsActiveOrEchoBlocked = false))
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(remoteOn.state, remoteOn.clock, ttsActiveOrEchoBlocked = true))

        val remoteOff = TwoPlayerMatchEngine.applyRemoteMoveEvent(
            state = localMuted.state,
            clock = localMuted.clock,
            moveUci = "e7e5",
            moveSan = "e5",
            remoteWhiteClockMs = 600_000L,
            remoteBlackClockMs = 598_000L,
            nowMs = 2_000L
        ) as TwoPlayerApplyOutcome.Applied
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(remoteOff.state, remoteOff.clock, ttsActiveOrEchoBlocked = false))

        // Reloj global silenciado también suprime el clic
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(remoteOn.state, remoteOn.clock.copy(muted = true), ttsActiveOrEchoBlocked = false))
        // Sin cambio de turno (modo MANUAL_TAP) no suena
        assertFalse(TwoPlayerMatchEngine.shouldPlayClockClick(localOut.state, localOut.clock, ttsActiveOrEchoBlocked = false, clockSwitched = false))
    }

    @Test
    fun hotspotLanSubnet_isRecognizedAsPrivateAndDecodesBeaconOffline() {
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("192.168.43.1:48787"))
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("192.168.137.2:48787"))
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("10.0.0.5:48787"))
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("172.16.8.4:48787"))
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("127.0.0.1:48787"))
        assertFalse(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("8.8.8.8:48787"))
        assertFalse(MatchPeerDiscoveryCodec.isPrivateLanEndpoint("172.32.0.1:48787"))
        assertFalse(MatchPeerDiscoveryCodec.isPrivateLanEndpoint(""))

        val beacon = MatchPeerDiscoveryCodec.encodeBeacon("apHost1", "Gian F.", 48787, busy = false)
        val decoded = MatchPeerDiscoveryCodec.decodeBeacon(beacon, "192.168.43.1", nowMs = 5_000L)
        assertNotNull(decoded)
        assertEquals("192.168.43.1:48787", decoded!!.endpoint)
        assertTrue(MatchPeerDiscoveryCodec.isPrivateLanEndpoint(decoded.endpoint))
    }
}
