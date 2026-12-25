package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.tactics.LiveMirrorClient
import com.chessvoice.app.core.tactics.LiveMirrorHttpReply
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.data.BroadcastChannelMode
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LiveMirrorMode
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut56LiveMirrorRealPushTest {

    private fun makeMatch(
        white: String = "Mateo G.",
        black: String = "Sofia L.",
        moves: List<String> = listOf("e4"),
        result: TwoPlayerMatchResult = TwoPlayerMatchResult.ONGOING
    ): TwoPlayerMatchState {
        var state = TwoPlayerMatchState(whiteName = white, blackName = black, eventName = "Copa AUT56")
        var clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        for (san in moves) {
            val out = TwoPlayerMatchEngine.applyMoveInput(state, clock, san, 1_000L)
            if (out is com.chessvoice.core.data.TwoPlayerApplyOutcome.Applied) {
                state = out.state
                clock = out.clock
            }
        }
        return if (result != TwoPlayerMatchResult.ONGOING) {
            TwoPlayerMatchEngine.closeWithResult(state, result)
        } else {
            state
        }
    }

    @Test
    fun `espejo push sends sanitized payload with stable room id and eval telemetry`() = runBlocking {
        val calls = mutableListOf<Pair<String, String>>()
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            clockMs = { 10_000L },
            httpPost = { url, body ->
                calls.add(url to body)
                LiveMirrorHttpReply(200, """{"ok":true,"roomId":"MateoG_SofiaL_live"}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(mode = BroadcastChannelMode.CASUAL_MIRROR)
        val m1 = makeMatch(white = "Mateo G. mateo@mail.com", black = "Sofia L.", moves = listOf("e4"))
        val m2 = makeMatch(white = "Mateo G. mateo@mail.com", black = "Sofia L.", moves = listOf("e4", "e5"))

        val s1 = LiveMirrorClient.buildSnapshotFromMatch(m1, "10+0", cfg, evalCp = 120)
        val s2 = LiveMirrorClient.buildSnapshotFromMatch(m2, "10+0", cfg, evalCp = 15, bestLines = listOf("2. Nf3 Nc6"))
        assertEquals(s1.roomId, s2.roomId)
        assertTrue(LiveMirrorOutboxQueue.ROOM_ID_REGEX.matches(s1.roomId))

        val out1 = client.publishMatchSnapshot(s1, cfg, forceImmediate = true)
        assertTrue(out1.pushResult.ok)
        assertFalse(out1.proposalSubmitted)
        assertEquals(1, calls.size)
        assertEquals("https://example.workers.dev/api/live/push", calls[0].first)
        assertTrue(calls[0].second.contains("\"mode\":\"casual\""))
        assertTrue(calls[0].second.contains("\"evalCp\":120"))
        assertFalse(calls[0].second.contains("@"))
    }

    @Test
    fun `debounce suppresses rapid moves and final result flushes immediately`() = runBlocking {
        var now = 1_000L
        val calls = mutableListOf<String>()
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            outbox = LiveMirrorOutboxQueue(debounceMs = 800L),
            clockMs = { now },
            httpPost = { url, _ ->
                calls.add(url)
                LiveMirrorHttpReply(200, """{"ok":true}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(mode = BroadcastChannelMode.CASUAL_MIRROR)
        val s1 = LiveMirrorClient.buildSnapshotFromMatch(makeMatch(moves = listOf("e4")), "10+0", cfg)
        val s2 = LiveMirrorClient.buildSnapshotFromMatch(makeMatch(moves = listOf("e4", "e5")), "10+0", cfg)
        val sFinal = LiveMirrorClient.buildSnapshotFromMatch(
            makeMatch(moves = listOf("e4", "e5"), result = TwoPlayerMatchResult.WHITE_WIN),
            "10+0",
            cfg
        )

        val o1 = client.publishMatchSnapshot(s1, cfg)
        assertTrue(o1.pushResult.ok)
        assertEquals(1, calls.size)

        now = 1_300L
        val o2 = client.publishMatchSnapshot(s2, cfg)
        assertTrue(o2.debouncedOrBlocked)
        assertEquals(1, calls.size)

        now = 1_400L
        val oFinal = client.publishMatchSnapshot(sFinal, cfg)
        assertTrue(oFinal.pushResult.ok)
        assertEquals(2, calls.size)
    }

    @Test
    fun `http 429 triggers backoff keeps outbox queued and retries after retry after window`() = runBlocking {
        var now = 5_000L
        var return429 = true
        var httpCalls = 0
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            clockMs = { now },
            httpPost = { _, _ ->
                httpCalls++
                if (return429) LiveMirrorHttpReply(429, retryAfterHeader = "10")
                else LiveMirrorHttpReply(200, """{"ok":true}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(mode = BroadcastChannelMode.CASUAL_MIRROR)
        val snap = LiveMirrorClient.buildSnapshotFromMatch(makeMatch(moves = listOf("d4")), "10+0", cfg)

        val first = client.publishMatchSnapshot(snap, cfg, forceImmediate = true)
        assertFalse(first.pushResult.ok)
        assertTrue(first.pushResult.queuedOffline)
        assertEquals(1, client.pendingCount)
        assertEquals(1, httpCalls)

        now = 9_000L
        val blocked = client.flushNext()
        assertFalse(blocked.ok)
        assertTrue(blocked.queuedOffline)
        assertEquals(1, httpCalls)

        now = 16_000L
        return429 = false
        val retried = client.flushNext()
        assertTrue(retried.ok)
        assertEquals(0, client.pendingCount)
        assertEquals(2, httpCalls)
    }

    @Test
    fun `guest players are blocked from both push and tournament proposal`() = runBlocking {
        var calls = 0
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            clockMs = { 10_000L },
            httpPost = { _, _ ->
                calls++
                LiveMirrorHttpReply(200, """{"ok":true}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "COPA_2026",
            boardUid = "M01"
        )
        val guestFinal = LiveMirrorClient.buildSnapshotFromMatch(
            makeMatch(white = "Jugador", black = "Guest", moves = listOf("e4", "e5"), result = TwoPlayerMatchResult.DRAW),
            "10+0",
            cfg
        )
        val out = client.publishMatchSnapshot(guestFinal, cfg, forceImmediate = true)
        assertTrue(out.debouncedOrBlocked)
        assertFalse(out.proposalSubmitted)
        assertEquals(0, calls)
    }

    @Test
    fun `official tournament hides live best lines and submits pending arbiter proposal on finish`() = runBlocking {
        val calls = mutableListOf<Pair<String, String>>()
        val client = LiveMirrorClient(
            baseUrl = "https://example.workers.dev",
            clockMs = { 20_000L },
            httpPost = { url, body ->
                calls.add(url to body)
                LiveMirrorHttpReply(200, """{"ok":true,"status":"pending_arbiter"}""")
            }
        )
        val cfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "COPA_2026",
            boardUid = "M04"
        )

        val liveSnap = LiveMirrorClient.buildSnapshotFromMatch(
            makeMatch(moves = listOf("e4")),
            "10+0",
            cfg,
            evalCp = 90,
            bestLines = listOf("1. e4 e5")
        )
        assertEquals(LiveMirrorMode.TOURNAMENT, liveSnap.mode)
        assertTrue(liveSnap.bestLines.isEmpty())

        val liveOut = client.publishMatchSnapshot(liveSnap, cfg, forceImmediate = true)
        assertTrue(liveOut.pushResult.ok)
        assertFalse(liveOut.proposalSubmitted)
        assertEquals(1, calls.size)

        val finalSnap = LiveMirrorClient.buildSnapshotFromMatch(
            makeMatch(moves = listOf("e4", "e5"), result = TwoPlayerMatchResult.WHITE_WIN),
            "10+0",
            cfg,
            evalCp = 300,
            bestLines = listOf("2. Nf3 Nc6")
        )
        val finalOut = client.publishMatchSnapshot(finalSnap, cfg, forceImmediate = true)
        assertTrue(finalOut.pushResult.ok)
        assertTrue(finalOut.proposalSubmitted)
        assertEquals(3, calls.size)
        assertTrue(calls[1].first.endsWith("/api/live/push"))
        assertTrue(calls[2].first.endsWith("/api/tournament/result-proposals"))
        assertTrue(calls[2].second.contains("\"tournamentRef\":\"COPA_2026\""))
        assertTrue(calls[2].second.contains("\"boardUid\":\"M04\""))
        assertTrue(calls[2].second.contains("\"proposedResult\":\"1-0\""))
        assertFalse(calls[2].second.contains("\"sid\"", ignoreCase = true))
        assertFalse(calls[2].second.contains("@"))
    }
}
