package com.chessvoice.app.ui.components

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskNavigationPolicy
import com.chessvoice.core.data.SmartUsageOrder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Aut71CaptureFixAndSmartOrderTest {

    @Test
    fun captureEffectUsesExactCapturedPieceNeverHardcodedPawn() {
        // Dama blanca captura torre negra en d8
        val before = ChessBoard.fromFen("3r2k1/8/8/8/8/8/3Q4/6K1 w - - 0 1").getOrThrow()
        val qxd8 = before.legalMoves().first { it.toUci() == "d2d8" }
        val after = before.copy().also { it.makeMove(qxd8) }

        val effect = BoardAnimationPolicy.resolveCaptureEffect(before, after, qxd8)
        assertNotNull(effect)
        assertEquals(Square.of(3, 7), effect!!.square)
        assertEquals(Piece.BLACK_ROOK, effect.piece)
    }

    @Test
    fun captureEffectSupportsEnPassantOnActualVictimSquare() {
        val before = ChessBoard.fromFen("6k1/8/8/3pP3/8/8/8/6K1 w - d6 0 1").getOrThrow()
        val ep = before.legalMoves().first { it.toUci() == "e5d6" && it.isEnPassant }
        val after = before.copy().also { it.makeMove(ep) }

        val effect = BoardAnimationPolicy.resolveCaptureEffect(before, after, ep)
        assertNotNull(effect)
        assertEquals(Square.of(3, 4), effect!!.square)
        assertEquals(Piece.BLACK_PAWN, effect.piece)
    }

    @Test
    fun captureEffectRejectsStaleOrUnrelatedBoardSnapshots() {
        // Simula el bug previo: prev tenía un peón en f3 de otro ejercicio distinto
        val stalePuzzleBoard = ChessBoard.fromFen("6k1/8/8/8/8/5p2/8/6K1 w - - 0 1").getOrThrow()
        val newGameStart = ChessBoard.initial()
        val nf3 = newGameStart.legalMoves().first { it.toUci() == "g1f3" }
        val afterNf3 = newGameStart.copy().also { it.makeMove(nf3) }

        assertNull(BoardAnimationPolicy.resolveCaptureEffect(stalePuzzleBoard, afterNf3, nf3))
        assertNull(BoardAnimationPolicy.resolveCaptureEffect(newGameStart, afterNf3, nf3))
        assertNull(BoardAnimationPolicy.resolveCaptureEffect(null, afterNf3, nf3))
    }

    @Test
    fun nextTaskAdvancesSequentiallyAndWrapsAtEnd() {
        val t1 = DinoTaskIndexEntry(id = "t1", title = "Tema 1", category = "E", group = "G", assetPath = "a", exerciseCount = 10)
        val t2 = DinoTaskIndexEntry(id = "t2", title = "Tema 2", category = "E", group = "G", assetPath = "b", exerciseCount = 10)
        val t3 = DinoTaskIndexEntry(id = "t3", title = "Tema 3", category = "E", group = "G", assetPath = "c", exerciseCount = 10)
        val list = listOf(t1, t2, t3)

        assertEquals(t2, DinoTaskNavigationPolicy.resolveNextTask(list, "t1"))
        assertEquals(t3, DinoTaskNavigationPolicy.resolveNextTask(list, "t2"))
        assertEquals(t1, DinoTaskNavigationPolicy.resolveNextTask(list, "t3"))
        assertNull(DinoTaskNavigationPolicy.resolveNextTask(listOf(t1), "t1"))
    }

    @Test
    fun lastTaskIdAndSmartUsageOrderPersistWithJsonRetrocompatibility() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"schemaVersion":2,"playerId":"abc12345","nickname":"Sofia L."}"""
        val loaded = json.decodeFromString<DinoTacticsProgressState>(legacyJson)
        assertEquals("", loaded.lastTaskId)
        assertEquals(emptyMap<String, Int>(), loaded.taskUsageCounts)

        val updated = loaded
            .recordTaskOpened("t2", nowMs = 1_000L)
            .recordTaskOpened("t3", nowMs = 2_000L)
            .recordTaskOpened("t2", nowMs = 3_000L)
        val roundTrip = json.decodeFromString<DinoTacticsProgressState>(json.encodeToString(updated))
        assertEquals("t2", roundTrip.lastTaskId)
        assertEquals(2, roundTrip.taskUsageCounts["t2"])
        assertEquals(1, roundTrip.taskUsageCounts["t3"])

        val tasks = listOf(
            DinoTaskIndexEntry("t1", "Uno", "E", "G", "a", 5),
            DinoTaskIndexEntry("t2", "Dos", "E", "G", "b", 5),
            DinoTaskIndexEntry("t3", "Tres", "E", "G", "c", 5),
            DinoTaskIndexEntry("t4", "Cuatro", "E", "G", "d", 5)
        )
        val ordered = DinoTaskNavigationPolicy.sortTasksBySmartUsage(tasks, roundTrip)
        assertEquals(listOf("t2", "t3", "t1", "t4"), ordered.map { it.id })

        val prefs = AppPreferences()
            .recordSectionUsage("DINO_TACTICS", 500L)
            .recordSectionUsage("BLINDFOLD", 1_000L)
            .recordSectionUsage("DINO_TACTICS", 1_500L)
        val prefsRt = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        val modes = SmartUsageOrder.sortByUsage(
            items = listOf("MATCH_SETUP", "BLINDFOLD", "DINO_TACTICS", "COORDINATES"),
            keySelector = { it },
            usageCounts = prefsRt.usageCounts,
            lastUsedMs = prefsRt.usageLastSeenMs
        )
        assertEquals(listOf("DINO_TACTICS", "BLINDFOLD", "MATCH_SETUP", "COORDINATES"), modes)
    }
}
