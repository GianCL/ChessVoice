package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut23PlayerProfileTest {

    @Test
    fun formatsPublicDisplayNameStrictlyAsFirstNamePlusLastInitial() {
        assertEquals("Mateo G.", PlayerProfileState.formatPublicDisplayName("Mateo García"))
        assertEquals("Ana L.", PlayerProfileState.formatPublicDisplayName("Ana Sofía López Ruiz"))
        assertEquals("Carlos", PlayerProfileState.formatPublicDisplayName("Carlos"))
        assertEquals("Jugador", PlayerProfileState.formatPublicDisplayName("   "))
        assertEquals("Lucia M.", PlayerProfileState.formatPublicDisplayName("  lucia   mendoza  "))
    }

    @Test
    fun computesAgeCategoriesAccurately() {
        assertEquals("Sub-8", PlayerProfileState.categoryForAge(6))
        assertEquals("Sub-8", PlayerProfileState.categoryForAge(8))
        assertEquals("Sub-10", PlayerProfileState.categoryForAge(9))
        assertEquals("Sub-10", PlayerProfileState.categoryForAge(10))
        assertEquals("Sub-12", PlayerProfileState.categoryForAge(12))
        assertEquals("Sub-14", PlayerProfileState.categoryForAge(14))
        assertEquals("Sub-16", PlayerProfileState.categoryForAge(16))
        assertEquals("Sub-18", PlayerProfileState.categoryForAge(18))
        assertEquals("Libre", PlayerProfileState.categoryForAge(19))
        assertEquals("Libre", PlayerProfileState.categoryForAge(0))
    }

    @Test
    fun persistsAtomicallyAndLoadsRetrocompatibly() {
        val tmp = File.createTempFile("player_profile_test_", ".json")
        try {
            tmp.delete()
            val store = FilePlayerProfileStore(tmp)
            val empty = store.load()
            assertTrue(empty.playerId.length >= 8)
            assertFalse(empty.onboardingCompleted)

            val saved = empty.copy(
                onboardingCompleted = true,
                offlineOnly = false,
                email = "mateo@gmail.com",
                fullName = "Mateo García",
                age = 11,
                academy = "Club Reyes",
                countryCode = "PE",
                city = "Cusco"
            )
            store.save(saved)

            val reloaded = store.load()
            assertEquals(saved.playerId, reloaded.playerId)
            assertEquals("Mateo G.", reloaded.displayName)
            assertEquals("Sub-12", reloaded.category)
            assertEquals("club reyes", reloaded.academyNorm)
            assertTrue(reloaded.isReadyForOnlineRanking)

            // Retrocompatibilidad ante claves desconocidas
            tmp.writeText(
                """{"schemaVersion":1,"playerId":"abc12345-xyz","fullName":"Ana Sofía López Ruiz","age":14,"futureField":true}""",
                Charsets.UTF_8
            )
            val compat = store.load()
            assertEquals("Ana L.", compat.displayName)
            assertEquals("Sub-14", compat.category)
            assertEquals("Independiente", compat.academy)
        } finally {
            tmp.delete()
        }
    }
}
