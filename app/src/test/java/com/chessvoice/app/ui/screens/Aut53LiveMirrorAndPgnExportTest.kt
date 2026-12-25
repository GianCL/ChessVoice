package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.LichessPgnExporter
import com.chessvoice.core.data.LiveMirrorMode
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.LiveMirrorSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut53LiveMirrorAndPgnExportTest {

    @Test
    fun `formatStandardPgn emits valid headers sanitizes emails and normalizes result`() {
        val pgn = LichessPgnExporter.formatStandardPgn(
            event = "Torneo \"Escolar\"\nsecret@mail.com",
            site = "Reyes del Ajedrez",
            dateIso = "2026-12-25",
            white = "Mateo García mateo@gmail.com",
            black = "Sofía López",
            result = "1-0",
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bb5"),
            round = 2
        )
        assertTrue(pgn.contains("""[Event "Torneo 'Escolar'"]"""))
        assertTrue(pgn.contains("""[Site "Reyes del Ajedrez"]"""))
        assertTrue(pgn.contains("""[Date "2026.12.25"]"""))
        assertTrue(pgn.contains("""[Round "2"]"""))
        assertTrue(pgn.contains("""[White "Mateo García"]"""))
        assertTrue(pgn.contains("""[Black "Sofía López"]"""))
        assertTrue(pgn.contains("""[Result "1-0"]"""))
        assertFalse(pgn.contains("@"))
        assertTrue(pgn.endsWith("1. e4 e5 2. Nf3 Nc6 3. Bb5 1-0"))

        assertEquals("*", LichessPgnExporter.normalizeResult("invalid"))
        assertEquals("1/2-1/2", LichessPgnExporter.normalizeResult("1/2-1/2"))
    }

    @Test
    fun `live mirror outbox enforces debounce immediate final result guest block and markSent`() {
        val queue = LiveMirrorOutboxQueue(debounceMs = 1_000L)
        val base = LiveMirrorSnapshot(
            roomId = "room_001",
            mode = LiveMirrorMode.TOURNAMENT,
            whiteName = "Mateo García",
            blackName = "Sofía López",
            fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
            pgn = "1. e4 *",
            result = "*",
            seq = 1
        )

        // Bloquea nombres genéricos / invitados
        assertFalse(queue.enqueue(base.copy(whiteName = "Jugador"), nowMs = 1_000L))
        assertFalse(queue.enqueue(base.copy(blackName = "Guest"), nowMs = 1_000L))

        // Acepta primer push y aplica debounce al segundo
        assertTrue(queue.enqueue(base, nowMs = 1_000L))
        assertFalse(queue.enqueue(base.copy(seq = 2, pgn = "1. e4 e5 *"), nowMs = 1_500L))

        // Resultado final salta debounce inmediatamente
        assertTrue(queue.enqueue(base.copy(seq = 3, pgn = "1. e4 e5 1-0", result = "1-0"), nowMs = 1_600L))
        assertEquals(1, queue.pendingCount())
        val next = queue.peekNext()
        assertNotNull(next)
        assertEquals(3, next!!.seq)
        assertEquals("1-0", next.result)

        queue.markSent("room_001", 3)
        assertNull(queue.peekNext())
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun `live mirror urls are clean and strip trailing slash`() {
        assertEquals(
            "https://example.workers.dev/api/live/mesa_42",
            LiveMirrorOutboxQueue.buildViewerUrl("https://example.workers.dev/", "mesa_42")
        )
        assertEquals(
            "https://example.workers.dev/api/live/mesa_42.pgn",
            LiveMirrorOutboxQueue.buildPgnUrl("https://example.workers.dev/", "mesa_42")
        )
    }
}
