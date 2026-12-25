package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.BroadcastChannelMode
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LiveMirrorChooserPolicy
import com.chessvoice.core.data.LiveMirrorMode
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.LiveMirrorShareHelper
import com.chessvoice.core.data.LiveMirrorSnapshot
import com.chessvoice.core.data.RateLimitBackoffPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut55LiveMirrorDialogAndChooserTest {

    @After
    fun tearDown() {
        LiveMirrorSessionConfigState.reset()
    }

    @Test
    fun `channel config switches modes sanitizes refs and builds safe room id`() {
        LiveMirrorSessionConfigState.reset()
        assertEquals(BroadcastChannelMode.CASUAL_MIRROR, LiveMirrorSessionConfigState.config.mode)
        assertEquals(LiveMirrorMode.CASUAL, LiveMirrorSessionConfigState.config.mirrorMode)
        assertEquals("Amistosa (TTL 1 h)", LiveMirrorSessionConfigState.config.summaryLabelEs)

        LiveMirrorSessionConfigState.selectMode(BroadcastChannelMode.OFFICIAL_BROADCAST)
        LiveMirrorSessionConfigState.updateTournamentRef("Copa\nEscolar secret@mail.com")
        LiveMirrorSessionConfigState.updateBoardUid("M-12!@x.com")
        assertEquals("", LiveMirrorSessionConfigState.config.boardUid)

        LiveMirrorSessionConfigState.updateBoardUid("M-12 secret@x.com")

        val cfg = LiveMirrorSessionConfigState.config
        assertEquals(BroadcastChannelMode.OFFICIAL_BROADCAST, cfg.mode)
        assertEquals(LiveMirrorMode.TOURNAMENT, cfg.mirrorMode)
        assertFalse(cfg.tournamentRef.contains("@"))
        assertFalse(cfg.tournamentRef.contains("\n"))
        assertEquals("Copa Escolar", cfg.tournamentRef)
        assertFalse(cfg.boardUid.contains("@"))
        assertEquals("M-12", cfg.boardUid)
        assertTrue(cfg.summaryLabelEs.startsWith("Oficial · M-12"))

        val officialRoom = cfg.buildSafeRoomId("Mateo secret@mail.com", "Invitado", moveCount = 8)
        assertTrue(LiveMirrorOutboxQueue.ROOM_ID_REGEX.matches(officialRoom))
        assertFalse(officialRoom.contains("secret", ignoreCase = true))
        assertFalse(officialRoom.contains("invitado", ignoreCase = true))
        assertTrue(officialRoom.contains("M-12"))
    }

    @Test
    fun `share helper sanitizes emails blocks guests online and builds casual or official payloads`() {
        val casualCfg = LiveMirrorChannelConfig(mode = BroadcastChannelMode.CASUAL_MIRROR)
        val casualRoom = casualCfg.buildSafeRoomId("Jugador", "Guest", moveCount = 2)
        assertEquals("b_n_2", casualRoom)
        assertTrue(LiveMirrorOutboxQueue.ROOM_ID_REGEX.matches(casualRoom))

        assertFalse(LiveMirrorShareHelper.canPublishOnline("Jugador", "Mateo"))
        assertFalse(LiveMirrorShareHelper.canPublishOnline("Mateo", "Guest"))
        assertTrue(LiveMirrorShareHelper.canPublishOnline("Mateo G.", "Sofía L."))

        val officialCfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "Nacional Sub-12",
            boardUid = "B04"
        )
        val mirrorPayload = LiveMirrorShareHelper.buildMirrorLinkSharePayload(
            baseUrl = "https://example.workers.dev/",
            roomId = officialCfg.buildSafeRoomId("Mateo G.", "Sofía L.", 14),
            config = officialCfg
        )
        assertTrue(mirrorPayload.text.startsWith("https://example.workers.dev/api/live/"))
        assertTrue(mirrorPayload.subject.contains("Torneo en vivo"))
        assertTrue(mirrorPayload.subject.contains("Nacional Sub-12"))
        assertFalse(mirrorPayload.text.contains("@"))
        assertFalse(mirrorPayload.text.contains("sid", ignoreCase = true))

        val pgnPayload = LiveMirrorShareHelper.buildPgnSharePayload(
            rawPgn = "[White \"Mateo\"]\n[Email \"a@b.com\"]\n[Black \"Sofía s@b.com\"]\n\n1. e4 e5 *"
        )
        assertFalse(pgnPayload.text.contains("@"))
        assertFalse(pgnPayload.text.contains("[Email", ignoreCase = true))
        assertTrue(pgnPayload.text.contains("1. e4 e5 *"))
    }

    @Test
    fun `chooser policy avoids NEW_TASK on Activity delays after dialog dismiss and guards lifecycle`() {
        assertFalse(LiveMirrorChooserPolicy.shouldAddNewTaskFlag(hasActivityContext = true))
        assertTrue(LiveMirrorChooserPolicy.shouldAddNewTaskFlag(hasActivityContext = false))

        assertEquals(0L, LiveMirrorChooserPolicy.resolveLaunchDelayMs(afterOverlayDismiss = false))
        assertTrue(LiveMirrorChooserPolicy.resolveLaunchDelayMs(afterOverlayDismiss = true) >= 100L)

        assertTrue(LiveMirrorChooserPolicy.canLaunchOnActivity(hasActivity = false, isFinishing = true, isDestroyed = true))
        assertTrue(LiveMirrorChooserPolicy.canLaunchOnActivity(hasActivity = true, isFinishing = false, isDestroyed = false))
        assertFalse(LiveMirrorChooserPolicy.canLaunchOnActivity(hasActivity = true, isFinishing = true, isDestroyed = false))
        assertFalse(LiveMirrorChooserPolicy.canLaunchOnActivity(hasActivity = true, isFinishing = false, isDestroyed = true))
    }

    @Test
    fun `outbox and rate limit backoff remain enforced with channel config`() {
        val cfg = LiveMirrorChannelConfig(
            mode = BroadcastChannelMode.OFFICIAL_BROADCAST,
            tournamentRef = "Copa 2026",
            boardUid = "M3"
        )
        val queue = LiveMirrorOutboxQueue(debounceMs = 800L)
        val backoff = RateLimitBackoffPolicy()
        assertEquals(15L, backoff.recordRateLimit("15", nowMs = 1_000L))
        assertFalse(backoff.canSendNow(10_000L))
        assertTrue(backoff.canSendNow(16_000L))

        val snap = LiveMirrorSnapshot(
            roomId = cfg.buildSafeRoomId("Mateo G.", "Sofía L.", 1),
            mode = cfg.mirrorMode,
            whiteName = "Mateo G.",
            blackName = "Sofía L.",
            fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
            pgn = "1. e4 *",
            result = "*",
            seq = 1,
            bestLines = listOf("1. e4 e5"),
            tournamentRef = cfg.tournamentRef,
            boardUid = cfg.boardUid
        )
        assertTrue(queue.enqueue(snap, nowMs = 16_000L))
        assertTrue(queue.peekNext()!!.bestLines.isEmpty())
    }
}
