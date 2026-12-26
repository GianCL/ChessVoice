package com.chessvoice.app.ui.components

import com.chessvoice.core.data.CombinedPresenceEntry
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.UserPresenceStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class Aut73AcademyPresenceSummaryTest {

    @Test
    fun computeSummaryCountsOnlineAndActiveWithin24Hours() {
        val now = 2_000_000_000_000L
        val entries = listOf(
            CombinedPresenceEntry("1", "Ana R.", "PE", UserPresenceStatus.ONLINE, now - 10_000L),
            CombinedPresenceEntry("2", "Mateo G.", "AR", UserPresenceStatus.ONLINE, now - 45_000L),
            CombinedPresenceEntry("3", "Sofia L.", "MX", UserPresenceStatus.OFFLINE, now - 2 * 3_600_000L),
            CombinedPresenceEntry("4", "Carlos P.", "CO", UserPresenceStatus.OFFLINE, now - 24 * 3_600_000L),
            CombinedPresenceEntry("5", "Luis M.", "CL", UserPresenceStatus.OFFLINE, now - 25 * 3_600_000L),
            CombinedPresenceEntry("6", "Elena V.", "ES", UserPresenceStatus.OFFLINE, now + 30_000L),
            CombinedPresenceEntry("7", "Diego S.", "PE", UserPresenceStatus.OFFLINE, 0L)
        )
        val summary = LivePresencePolicy.computeSummary(entries, now)
        assertEquals(2, summary.onlineCount)
        assertEquals(4, summary.activeTodayCount)
    }

    @Test
    fun computeSummaryReturnsZerosForEmptyList() {
        val summary = LivePresencePolicy.computeSummary(emptyList(), 2_000_000_000_000L)
        assertEquals(0, summary.onlineCount)
        assertEquals(0, summary.activeTodayCount)
    }
}
