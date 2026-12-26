package com.chessvoice.app.core.personalities

import com.chessvoice.core.data.LichessOpeningCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut87LichessOpeningsTest {

    private fun resolveAsset(relPath: String): File {
        val candidates = listOf(
            File("src/main/assets/$relPath"),
            File("app/src/main/assets/$relPath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing asset $relPath (cwd=${File(".").absolutePath})")
    }

    @Test
    fun loadsFullLichessCc0DatabaseAndDetectsClassicLines() {
        val tsv = resolveAsset("openings/lichess_eco.tsv")
        val db = tsv.inputStream().use { LichessOpeningCatalog.parseTsvStream(it) }
        assertTrue("Expected > 3000 openings, got ${db.size}", db.size > 3_000)
        assertEquals(0, db.parseErrors)

        val italian = db.detectBySan(listOf("e4", "e5", "Nf3", "Nc6", "Bc4"))
        assertNotNull(italian)
        assertEquals("C50", italian!!.eco)
        assertEquals(5, italian.matchedPly)

        val sicilian = db.detectBySan(listOf("e4", "c5"))
        assertNotNull(sicilian)
        assertEquals("B20", sicilian!!.eco)

        val queensGambit = db.detectBySan(listOf("d4", "d5", "c4"))
        assertNotNull(queensGambit)
        assertEquals("D06", queensGambit!!.eco)

        // Detection by UCI sequence matches exact same ECO line
        val italianUci = db.detectByUci(listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4"))
        assertNotNull(italianUci)
        assertEquals("C50", italianUci!!.eco)

        // Longest prefix keeps matching even after leaving theory
        val italianExtra = db.detectBySan(listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "h6", "a3", "b5"))
        assertNotNull(italianExtra)
        assertTrue(italianExtra!!.eco.startsWith("C5"))

        // Search by ECO code works cleanly
        val b90 = db.search("B90", ecoPrefix = "B", limit = 20)
        assertTrue(b90.any { it.eco == "B90" })
    }

    @Test
    fun preservesExistingRepertoiresAndOpeningBooksAssets() {
        val repDb = resolveAsset("openings/repertoires_v1.db")
        assertTrue(repDb.length() > 10_000L)
        assertTrue(resolveAsset("books/rodent.bin").length() > 10_000L)
        assertTrue(resolveAsset("books/gm2001.bin").length() > 10_000L)
    }
}
