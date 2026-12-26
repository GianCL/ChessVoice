package com.chessvoice.app.ui.components

import com.chessvoice.app.core.tactics.LivePresenceClient
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.PresenceUser
import com.chessvoice.core.data.UserPresenceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests JVM de `AUT-97-FIX-LIVE-PRESENCE-ONLINE-STATUS`.
 */
class Aut97LivePresenceFixTest {

    @Test
    fun activeUserStaysOnlineRegardlessOfLocalClockSkewWhenUsingServerNowMs() {
        val serverNow = 1_700_000_000_000L
        val lastSeen = serverNow - 15_000L
        // Reloj del teléfono adelantado +10 min o atrasado -10 min
        val refFromServer = LivePresencePolicy.resolveServerReferenceNowMs(serverNow, localFallbackMs = serverNow + 600_000L)
        val refFromServerBehind = LivePresencePolicy.resolveServerReferenceNowMs(serverNow, localFallbackMs = serverNow - 600_000L)

        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(lastSeen, refFromServer))
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(lastSeen, refFromServerBehind))
        // Fallback retrocompatible cuando Worker legacy no devuelve serverNowMs (0L)
        val localNow = serverNow + 10_000L
        assertEquals(localNow, LivePresencePolicy.resolveServerReferenceNowMs(0L, localNow))
        // Tolerancia de jitter menor (-3 s) sigue siendo ONLINE, pero +10 s en futuro no
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(serverNow + 3_000L, serverNow))
        assertEquals(UserPresenceStatus.OFFLINE, LivePresencePolicy.resolveStatus(serverNow + 10_000L, serverNow))
    }

    @Test
    fun microOutageWindowKeepsUserOnlineUpTo90sAndMarksOfflineAfter() {
        val now = 1_700_000_000_000L
        assertEquals(90_000L, LivePresencePolicy.ONLINE_WINDOW_MS)
        assertEquals(20_000L, LivePresencePolicy.PING_INTERVAL_MS)
        assertEquals(12_000L, LivePresencePolicy.HOME_POLL_INTERVAL_MS)
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(now - 45_000L, now))
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(now - 75_000L, now))
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(now - 90_000L, now))
        assertEquals(UserPresenceStatus.OFFLINE, LivePresencePolicy.resolveStatus(now - 91_000L, now))
    }

    @Test
    fun resolveIdentityUpdatesOnLoginAndNameChangeAndRejectsGuests() {
        val guest = PlayerProfileState(playerId = "id-1", fullName = "Invitado", offlineOnly = false)
        assertNull(LivePresenceClient.resolveIdentity(guest))

        val offline = PlayerProfileState(playerId = "id-1", fullName = "Sofía Pérez", offlineOnly = true)
        assertNull(LivePresenceClient.resolveIdentity(offline))

        val child1 = PlayerProfileState(playerId = "id-1", fullName = "Sofía Pérez", countryCode = "pe", offlineOnly = false)
        val id1 = LivePresenceClient.resolveIdentity(child1)
        assertNotNull(id1)
        assertEquals("Sofía P.", id1!!.displayName)
        assertEquals("PE", id1.countryCode)

        val childRenamed = child1.copy(fullName = "Mateo Ñúñez", countryCode = "es")
        val id2 = LivePresenceClient.resolveIdentity(childRenamed)
        assertEquals("Mateo Ñ.", id2?.displayName)
        assertEquals("ES", id2?.countryCode)
    }

    @Test
    fun deduplicationOrderingAndSpanishNamesWithAccentsWorkProperly() {
        val now = 1_700_000_000_000L
        val raw = listOf(
            PresenceUser("p1", "Ñoño López", "PE", UserPresenceStatus.OFFLINE, now - 20_000L),
            PresenceUser("p1", "Ñoño López", "PE", UserPresenceStatus.OFFLINE, now - 20_000L), // duplicado
            PresenceUser("p2", "Álvaro Gómez", "CO", UserPresenceStatus.ONLINE, now - 50_000L),
            PresenceUser("p3", "Zoe Ríos", "AR", UserPresenceStatus.OFFLINE, now - 120_000L),
            PresenceUser("p4", "Jugador", "PE", UserPresenceStatus.ONLINE, now - 5_000L) // genérico excluido
        )
        val sorted = LivePresencePolicy.sanitizeAndSortUsers(raw, nowMs = now)
        assertEquals(3, sorted.size)
        assertTrue(sorted[0].status == UserPresenceStatus.ONLINE)
        assertTrue(sorted[1].status == UserPresenceStatus.ONLINE)
        assertEquals("Álvaro Gómez", sorted[0].displayName)
        assertEquals("Ñoño López", sorted[1].displayName)
        assertEquals("Zoe Ríos", sorted[2].displayName)
        assertEquals(UserPresenceStatus.OFFLINE, sorted[2].status)
    }
}
