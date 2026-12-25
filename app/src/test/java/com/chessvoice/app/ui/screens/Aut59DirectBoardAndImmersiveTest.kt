package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.tactics.LiveMirrorClient
import com.chessvoice.app.core.tactics.LiveMirrorHttpReply
import com.chessvoice.app.ui.components.ImmersiveBarsPolicy
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BroadcastChannelMode
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.TwoPlayerSquareTapOutcome
import com.chessvoice.core.voice.VoiceGameCommand
import com.chessvoice.core.voice.VoiceGameControlParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut59DirectBoardAndImmersiveTest {

    @Test
    fun `direct board tap updates match pgn mirror snapshot and flushes on close`() = runBlocking {
        var now = 1_000L
        val calls = mutableListOf<Pair<String, String>>()
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            outbox = LiveMirrorOutboxQueue(debounceMs = 800L),
            clockMs = { now },
            httpPost = { url, body ->
                calls.add(url to body)
                if (url.endsWith("/api/live/push")) LiveMirrorHttpReply(200, """{"ok":true,"relayStatus":"sent"}""")
                else LiveMirrorHttpReply(200, """{"ok":true,"status":"pending_arbiter"}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "AUT59_CUP",
            boardUid = "M01"
        )

        var state = TwoPlayerMatchState(whiteName = "Mateo G.", blackName = "Sofia L.", eventName = "Aut59")
        var clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })

        val sel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e2")!!, now)
        assertTrue(sel is TwoPlayerSquareTapOutcome.Selected)
        val tapE4 = TwoPlayerMatchEngine.handleSquareTap(state, clock, Square.parse("e2")!!, Square.parse("e4")!!, now)
        assertTrue(tapE4 is TwoPlayerSquareTapOutcome.MoveOutcome)
        val applied = (tapE4 as TwoPlayerSquareTapOutcome.MoveOutcome).outcome as TwoPlayerApplyOutcome.Applied
        state = applied.state
        clock = applied.clock
        assertEquals(1, state.moves.size)
        assertEquals("e4", state.moves.first().san)
        assertTrue(TwoPlayerMatchEngine.exportPgn(state, "10+0").contains("1. e4 *"))

        val s1 = LiveMirrorClient.buildSnapshotFromMatch(state, "10+0", cfg)
        val o1 = client.publishMatchSnapshot(s1, cfg)
        assertTrue(o1.pushResult.ok)
        assertEquals("sent", client.lastRelayStatus)
        assertEquals(1, calls.size)

        // Segunda jugada inmediata dentro de 800 ms -> debounce activo
        now = 1_250L
        val tapE5Sel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e7")!!, now)
        assertTrue(tapE5Sel is TwoPlayerSquareTapOutcome.Selected)
        val tapE5 = TwoPlayerMatchEngine.handleSquareTap(state, clock, Square.parse("e7")!!, Square.parse("e5")!!, now)
        val applied2 = (tapE5 as TwoPlayerSquareTapOutcome.MoveOutcome).outcome as TwoPlayerApplyOutcome.Applied
        state = applied2.state
        val s2 = LiveMirrorClient.buildSnapshotFromMatch(state, "10+0", cfg)
        val o2 = client.publishMatchSnapshot(s2, cfg)
        assertTrue(o2.debouncedOrBlocked)
        assertEquals(1, calls.size)

        // Cierre por tablas -> flush inmediato + propuesta pending_arbiter (AUT-57/58)
        now = 1_300L
        val drawn = TwoPlayerMatchEngine.closeWithDrawAgreement(state)
        val sClose = LiveMirrorClient.buildSnapshotFromMatch(drawn, "10+0", cfg)
        val oClose = client.publishMatchSnapshot(sClose, cfg)
        assertTrue(oClose.pushResult.ok)
        assertTrue(oClose.proposalSubmitted)
        assertEquals(3, calls.size)
        assertTrue(calls[2].first.endsWith("/api/tournament/result-proposals"))
        assertTrue(calls[2].second.contains("\"proposedResult\":\"1/2-1/2\""))
    }

    @Test
    fun `immersive bars policy hides navigation bars while respecting keyboard`() {
        assertTrue(ImmersiveBarsPolicy.shouldHideNavigationBars(immersiveEnabled = true, isKeyboardVisible = false))
        assertFalse(ImmersiveBarsPolicy.shouldHideNavigationBars(immersiveEnabled = true, isKeyboardVisible = true))
        assertFalse(ImmersiveBarsPolicy.shouldHideNavigationBars(immersiveEnabled = false, isKeyboardVisible = false))
        assertTrue(ImmersiveBarsPolicy.shouldApplyTransientSwipeBehavior(immersiveEnabled = true))
        assertFalse(ImmersiveBarsPolicy.shouldApplyTransientSwipeBehavior(immersiveEnabled = false))
    }

    @Test
    fun `voice draw and resign regression parity stays intact`() {
        assertEquals(VoiceGameCommand.OFFER_DRAW, VoiceGameControlParser.parse("ofrezco tablas"))
        assertEquals(VoiceGameCommand.ACCEPT_DRAW, VoiceGameControlParser.parse("sí", pendingDrawConfirmation = true))
        assertEquals(VoiceGameCommand.DECLINE_DRAW, VoiceGameControlParser.parse("no", pendingDrawConfirmation = true))
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("me rindo"))
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("alfil c4"))
        assertEquals("Espera por límite (HTTP 429)", LiveMirrorClient.relayStatusLabelEs("rate_limited"))
    }
}
