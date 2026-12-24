package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut32PieceSetsTest {

    @Test
    fun allPieceSetsHaveCommercialSafeLicensesAndUniqueNames() {
        val entries = PieceSetId.entries
        assertEquals(9, entries.size)

        val names = entries.map { it.displayName }.toSet()
        assertEquals("Cada conjunto de piezas debe tener un nombre único", entries.size, names.size)

        for (setId in entries) {
            assertTrue("${setId.name} requiere displayName", setId.displayName.isNotBlank())
            assertTrue("${setId.name} requiere licenseTag", setId.licenseTag.isNotBlank())
            val upper = setId.licenseTag.uppercase()
            assertFalse("${setId.name} no debe usar licencia NC: ${setId.licenseTag}", upper.contains("-NC") || upper.contains(" NC") || upper == "NC")
            assertFalse("${setId.name} no debe ser no comercial", upper.contains("NON-COMMERCIAL") || upper.contains("NON COMMERCIAL"))
        }

        // Verificar que los 3 conjuntos originales siguen presentes
        assertTrue(entries.contains(PieceSetId.CBURNETT))
        assertTrue(entries.contains(PieceSetId.MERIDA))
        assertTrue(entries.contains(PieceSetId.KOSAL))

        // Verificar que los 6 nuevos conjuntos libres de Lichess están registrados
        assertTrue(entries.contains(PieceSetId.CHESSNUT))
        assertTrue(entries.contains(PieceSetId.FANTASY))
        assertTrue(entries.contains(PieceSetId.SPATIAL))
        assertTrue(entries.contains(PieceSetId.CELTIC))
        assertTrue(entries.contains(PieceSetId.MPCHESS))
        assertTrue(entries.contains(PieceSetId.KIWEN_SUWI))
    }

    @Test
    fun appPreferencesRoundTripPersistsEveryPieceSet() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        for (setId in PieceSetId.entries) {
            val prefs = AppPreferences(pieceSet = setId)
            val encoded = json.encodeToString(prefs)
            val decoded = json.decodeFromString<AppPreferences>(encoded)
            assertEquals(setId, decoded.pieceSet)
            assertEquals(5, decoded.schemaVersion)
        }
    }
}
