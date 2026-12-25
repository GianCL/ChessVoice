package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.tactics.LiveMirrorClient
import com.chessvoice.app.core.tactics.LiveMirrorHttpReply
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.Color
import com.chessvoice.core.data.BroadcastChannelMode
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.voice.VoiceGameCommand
import com.chessvoice.core.voice.VoiceGameControlParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut58DrawResignParityTest {

    @After
    fun tearDown() {
        LiveMirrorSessionConfigState.reset()
    }

    private fun startMatch(): TwoPlayerMatchState {
        val base = TwoPlayerMatchState(whiteName = "Mateo G.", blackName = "Sofia L.", eventName = "Copa AUT58")
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        val out = TwoPlayerMatchEngine.applyMoveInput(base, clock, "e4", 1_000L)
        return (out as TwoPlayerApplyOutcome.Applied).state
    }

    @Test
    fun `voice parser handles draw offer accept decline resign and guards chess moves`() {
        assertEquals(VoiceGameCommand.OFFER_DRAW, VoiceGameControlParser.parse("ofrezco tablas"))
        assertEquals(VoiceGameCommand.OFFER_DRAW, VoiceGameControlParser.parse("propongo empate"))
        assertEquals(VoiceGameCommand.ACCEPT_DRAW, VoiceGameControlParser.parse("acepto tablas"))
        assertEquals(VoiceGameCommand.ACCEPT_DRAW, VoiceGameControlParser.parse("sí", pendingDrawConfirmation = true))
        assertEquals(VoiceGameCommand.DECLINE_DRAW, VoiceGameControlParser.parse("no", pendingDrawConfirmation = true))
        assertEquals(VoiceGameCommand.DECLINE_DRAW, VoiceGameControlParser.parse("rechazo tablas"))
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("me rindo"))
        assertEquals(VoiceGameCommand.CONFIRM_RESIGN, VoiceGameControlParser.parse("confirmo", pendingResignConfirmation = true))
        assertEquals(VoiceGameCommand.CANCEL_RESIGN, VoiceGameControlParser.parse("seguir jugando", pendingResignConfirmation = true))

        // Guardas contra falsos positivos en jugadas de ajedrez
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("caballo f3"))
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("peón e4"))
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("enroque corto"))

        // Atribución de resultado por bando
        assertEquals("1/2-1/2", VoiceGameControlParser.attributedResultToken(VoiceGameCommand.ACCEPT_DRAW, actingIsWhite = true))
        assertEquals("0-1", VoiceGameControlParser.attributedResultToken(VoiceGameCommand.CONFIRM_RESIGN, actingIsWhite = true))
        assertEquals("1-0", VoiceGameControlParser.attributedResultToken(VoiceGameCommand.RESIGN, actingIsWhite = false))
    }

    @Test
    fun `draw agreement and resign side close match and export clean pgn`() {
        val live = startMatch()
        LiveMirrorSessionConfigState.openDrawOffer("Blancas")
        assertTrue(LiveMirrorSessionConfigState.pendingDrawOffer)
        LiveMirrorSessionConfigState.clearDrawOffer()
        assertFalse(LiveMirrorSessionConfigState.pendingDrawOffer)

        val drawn = TwoPlayerMatchEngine.closeWithDrawAgreement(live)
        assertEquals(TwoPlayerMatchResult.DRAW, drawn.result)
        assertTrue(TwoPlayerMatchEngine.exportPgn(drawn, "10+0").contains("""[Result "1/2-1/2"]"""))

        val whiteResigns = TwoPlayerMatchEngine.resignSide(live, Color.WHITE)
        assertEquals(TwoPlayerMatchResult.BLACK_WIN, whiteResigns.result)
        assertTrue(TwoPlayerMatchEngine.exportPgn(whiteResigns, "10+0").contains("""[Result "0-1"]"""))

        val blackResigns = TwoPlayerMatchEngine.resignSide(live, Color.BLACK)
        assertEquals(TwoPlayerMatchResult.WHITE_WIN, blackResigns.result)
        assertTrue(TwoPlayerMatchEngine.exportPgn(blackResigns, "10+0").contains("""[Result "1-0"]"""))
    }

    @Test
    fun `closing match by draw flushes mirror updates relay status and queues pending arbiter`() = runBlocking {
        var now = 1_000L
        val calls = mutableListOf<Pair<String, String>>()
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            outbox = LiveMirrorOutboxQueue(debounceMs = 800L),
            clockMs = { now },
            httpPost = { url, body ->
                calls.add(url to body)
                if (url.endsWith("/api/live/push")) {
                    LiveMirrorHttpReply(200, """{"ok":true,"relayStatus":"sent"}""")
                } else {
                    LiveMirrorHttpReply(200, """{"ok":true,"status":"pending_arbiter"}""")
                }
            }
        )
        val cfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "COPA_58",
            boardUid = "M03"
        )
        val live = startMatch()
        val snapLive = LiveMirrorClient.buildSnapshotFromMatch(live, "10+0", cfg)
        assertTrue(client.publishMatchSnapshot(snapLive, cfg).pushResult.ok)
        assertEquals("sent", client.lastRelayStatus)
        assertEquals("Enviado a Lichess", LiveMirrorClient.relayStatusLabelEs(client.lastRelayStatus))

        // Cierre por tablas apenas 200 ms después: salta debounce y envía pending_arbiter
        now = 1_200L
        val drawn = TwoPlayerMatchEngine.closeWithDrawAgreement(live)
        val snapDraw = LiveMirrorClient.buildSnapshotFromMatch(drawn, "10+0", cfg)
        val drawOut = client.publishMatchSnapshot(snapDraw, cfg)
        assertTrue(drawOut.pushResult.ok)
        assertTrue(drawOut.proposalSubmitted)
        assertTrue(client.lastProposalSubmitted)
        assertEquals(3, calls.size)
        assertTrue(calls[2].first.endsWith("/api/tournament/result-proposals"))
        assertTrue(calls[2].second.contains("\"proposedResult\":\"1/2-1/2\""))
    }

    @Test
    fun `resign close respects http 429 backoff and keeps clean relay label`() = runBlocking {
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            clockMs = { 5_000L },
            httpPost = { _, _ -> LiveMirrorHttpReply(429, retryAfterHeader = "20") }
        )
        val cfg = LiveMirrorChannelConfig(mode = BroadcastChannelMode.CASUAL_MIRROR)
        val resigned = TwoPlayerMatchEngine.resignSide(startMatch(), Color.WHITE)
        val snap = LiveMirrorClient.buildSnapshotFromMatch(resigned, "10+0", cfg)
        val out = client.publishMatchSnapshot(snap, cfg)
        assertFalse(out.pushResult.ok)
        assertTrue(out.pushResult.queuedOffline)
        assertEquals("rate_limited", client.lastRelayStatus)
        assertEquals("Espera por límite (HTTP 429)", LiveMirrorClient.relayStatusLabelEs(client.lastRelayStatus))
        assertEquals(1, client.pendingCount)
    }
}
