package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.FileDinoTacticsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut39LeaderboardUiTest {

    @Test
    fun `extractCategoryBadgeLabel normalizes youth categories cleanly`() {
        assertEquals("Sub-10", extractCategoryBadgeLabel("sub 10"))
        assertEquals("Sub-12", extractCategoryBadgeLabel("Sub-12"))
        assertEquals("Sub-14", extractCategoryBadgeLabel("SUB14"))
        assertEquals("Open", extractCategoryBadgeLabel("Libre"))
        assertEquals("Open", extractCategoryBadgeLabel("Open"))
        assertEquals("", extractCategoryBadgeLabel("   "))
    }

    @Test
    fun `isCurrentLeaderboardPlayer matches by playerId or fallback nickname`() {
        val prog = DinoTacticsProgressState(playerId = "abc-123456", nickname = "Gian F.")
        val byId = DinoLeaderboardEntry(
            rank = 1, nickname = "Otro", completedCount = 10, totalCount = 10,
            livesLeft = 3, elapsedMs = 20_000L, playerId = "abc-123456"
        )
        val other = byId.copy(playerId = "xyz-999999", nickname = "Gian F.")
        val legacyByName = byId.copy(playerId = "", nickname = "gian f.")

        assertTrue(isCurrentLeaderboardPlayer(byId, prog))
        assertFalse(isCurrentLeaderboardPlayer(other, prog))
        assertTrue(isCurrentLeaderboardPlayer(legacyByName, prog))
    }

    @Test
    fun `DinoTacticsStore persists and restores last leaderboard scope`() {
        val tmpFile = File.createTempFile("dino_scope_test_", ".json")
        try {
            val store = FileDinoTacticsStore(tmpFile)
            val saved = DinoTacticsProgressState(playerId = "player-1234")
                .withLeaderboardScope(DinoRankingScope.CITY)
            store.save(saved)

            val loaded = store.load()
            assertEquals(DinoRankingScope.CITY, loaded.resolvedLeaderboardScope())

            val fallback = loaded.copy(lastLeaderboardScopeName = "UNKNOWN_FUTURE")
            assertEquals(DinoRankingScope.GLOBAL, fallback.resolvedLeaderboardScope())
        } finally {
            tmpFile.delete()
        }
    }
}
