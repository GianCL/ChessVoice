package com.chessvoice.core.data

import com.chessvoice.core.chess.Square
import com.chessvoice.core.engine.ErrorMotif
import com.chessvoice.core.engine.GamePhase
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut18CoachProgressStoreTest {

    @Test
    fun persistsUpdatesAndIsIdempotentPerGameId() {
        val tmpFile = File.createTempFile("coach_progress_test_", ".json")
        try {
            tmpFile.delete()
            val store = FileCoachProgressStore(tmpFile)
            val initial = store.load()
            assertEquals(0, initial.totalReviewedGames)

            val entries = listOf(
                MoveReviewEntry(
                    ply = 1, moveNumber = 1, isWhite = true, san = "e4", uci = "e2e4",
                    from = Square.parse("e2")!!, to = Square.parse("e4")!!,
                    classification = MoveClassification.BEST, evalBeforeCpWhite = 20, evalAfterCpWhite = 20,
                    winProbLoss = 0.0, accuracyPercent = 100.0
                ),
                MoveReviewEntry(
                    ply = 3, moveNumber = 2, isWhite = true, san = "Qh5", uci = "d1h5",
                    from = Square.parse("d1")!!, to = Square.parse("h5")!!,
                    classification = MoveClassification.BLUNDER, evalBeforeCpWhite = 30, evalAfterCpWhite = -290,
                    winProbLoss = 25.0, accuracyPercent = 30.0
                )
            )
            val phases = mapOf(1 to GamePhase.OPENING, 3 to GamePhase.MIDDLEGAME)
            val motifs = mapOf(3 to ErrorMotif.HANGING_PIECE.name)

            val updated = initial.recordReviewedGame("game_1", entries, phases, motifs, timestampMs = 1_000L)
            store.save(updated)

            // Idempotencia: repetir el mismo gameId no duplica métricas
            val duplicate = updated.recordReviewedGame("game_1", entries, phases, motifs, timestampMs = 2_000L)
            assertEquals(updated.totalReviewedGames, duplicate.totalReviewedGames)
            assertEquals(updated.totalUserMovesReviewed, duplicate.totalUserMovesReviewed)

            val reloaded = store.load()
            assertEquals(1, reloaded.totalReviewedGames)
            assertEquals(2, reloaded.totalUserMovesReviewed)
            assertEquals(1, reloaded.bestCount)
            assertEquals(1, reloaded.blunderCount)
            assertEquals(ErrorMotif.HANGING_PIECE.name, reloaded.topWeaknessMotifName)
            assertEquals(100.0, reloaded.openingAccuracy ?: -1.0, 0.01)
            assertEquals(30.0, reloaded.middlegameAccuracy ?: -1.0, 0.01)
            assertNotNull(reloaded.overallAccuracy)
            assertTrue(reloaded.overallAccuracy!! in 64.9..65.1)
        } finally {
            tmpFile.delete()
        }
    }
}
