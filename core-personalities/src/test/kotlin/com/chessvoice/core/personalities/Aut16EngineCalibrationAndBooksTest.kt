package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.engine.STOCKFISH_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pruebas unitarias de AUT-CHESSVOICE-16:
 * - Verifica que Nivel 30 (`Indominus Rex`) y niveles 26..29 no tengan recortes ocultos de fuerza
 *   (`UCI_LimitStrength = false`, `Skill Level = 20`, sin `searchDepthCap`, `multiPvBreadth = 1`,
 *   `humanNoiseCp = 0`, `preferredThreads = 2`, `searchNodesBudget = null`).
 * - Valida el lector Polyglot `.bin` contra los libros reales `rodent.bin` y `gm2001.bin` desde
 *   la posición inicial y tras `1. e4` / `1. d4`.
 */
class Aut16EngineCalibrationAndBooksTest {

    @Test
    fun `level 30 Indominus Rex and levels 26 to 29 have no hidden strength caps`() {
        val indominusTier = DifficultyLevels30.byLevel(30)
        val indominusProfile = indominusTier.toPersonalityProfile(
            BuiltInPersonalities.findById(indominusTier.recommendedPersonalityId)
        )
        assertEquals("Indominus Rex", indominusTier.avatarName)
        assertEquals(STOCKFISH_ID, indominusProfile.engineId)
        assertNull("Nivel 30 no debe tener límite UCI_Elo", indominusProfile.uciEloLimit)
        assertEquals(20, indominusProfile.skillLevel)
        assertNull("Nivel 30 no debe tener searchDepthCap", indominusProfile.searchDepthCap)
        assertEquals(1, indominusProfile.multiPvBreadth)
        assertEquals(0, indominusProfile.humanNoiseCp)
        assertNull("Nivel 30 no debe tener searchNodesBudget", indominusProfile.searchNodesBudget)
        assertEquals("Nivel 30 debe solicitar 2 hilos en móvil", 2, indominusProfile.preferredThreads)
        assertTrue(indominusProfile.maxOpeningBookPlies >= 20)

        val cmds = indominusTier.toUciConfigureCommands(threads = 2, hashMb = 64)
        assertTrue(cmds.contains("setoption name UCI_LimitStrength value false"))
        assertTrue(cmds.contains("setoption name Skill Level value 20"))
        assertTrue(cmds.contains("setoption name Threads value 2"))
        assertTrue(cmds.contains("setoption name Hash value 64"))
        assertTrue(cmds.contains("setoption name MultiPV value 1"))

        val searchCfg = indominusProfile.toEngineSearchConfig(baseMoveTimeMs = indominusTier.moveTimeMs, threads = 2, hashMb = 64)
        assertNull(searchCfg.targetElo)
        assertNull(searchCfg.depthLimit)
        assertNull(searchCfg.nodesLimit)
        assertEquals(20, searchCfg.skillLevel)
        assertEquals(1, searchCfg.multiPv)
        assertEquals(2, searchCfg.threads)
        assertEquals(64, searchCfg.hashMb)

        for (lvl in 26..29) {
            val tier = DifficultyLevels30.byLevel(lvl)
            val p = tier.toPersonalityProfile(BuiltInPersonalities.findById(tier.recommendedPersonalityId))
            assertEquals(STOCKFISH_ID, p.engineId)
            assertEquals(0, p.humanNoiseCp)
            assertEquals(1, p.multiPvBreadth)
            assertNull(p.searchDepthCap)
            assertNull(p.searchNodesBudget)
            assertEquals(2, p.preferredThreads)
        }
    }

    @Test
    fun `polyglot reader parses rodent and gm2001 books accurately for start e4 and d4`() {
        val booksDir = File("../app/src/main/assets/books")
        val rodentFile = File(booksDir, "rodent.bin")
        val gmFile = File(booksDir, "gm2001.bin")
        assertTrue("Falta asset rodent.bin en ${rodentFile.path}", rodentFile.isFile)
        assertTrue("Falta asset gm2001.bin en ${gmFile.path}", gmFile.isFile)

        val rodent = PolyglotBookReader("polyglot_rodent", rodentFile.readBytes())
        val gm = PolyglotBookReader("polyglot_gm2001", gmFile.readBytes())
        assertTrue(rodent.entryCount > 100_000)
        assertTrue(gm.entryCount > 20_000)

        val startBoard = ChessBoard.initial()
        val e4Board = ChessBoard.initial().apply { makeUciMove("e2e4") }
        val d4Board = ChessBoard.initial().apply { makeUciMove("d2d4") }

        for ((name, reader) in listOf("rodent.bin" to rodent, "gm2001.bin" to gm)) {
            val startEntries = reader.findEntries(startBoard)
            assertTrue("$name debe tener aperturas desde la posición inicial", startEntries.size >= 4)
            assertTrue("$name debe incluir e2e4 y d2d4", startEntries.any { it.moveUci == "e2e4" } && startEntries.any { it.moveUci == "d2d4" })

            val afterE4 = reader.findEntries(e4Board)
            assertTrue("$name debe tener respuestas tras 1.e4", afterE4.size >= 4)
            assertTrue("$name debe incluir c7c5 o e7e5 tras 1.e4", afterE4.any { it.moveUci == "c7c5" } && afterE4.any { it.moveUci == "e7e5" })

            val afterD4 = reader.findEntries(d4Board)
            assertTrue("$name debe tener respuestas tras 1.d4", afterD4.size >= 4)
            assertTrue("$name debe incluir g8f6 y d7d5 tras 1.d4", afterD4.any { it.moveUci == "g8f6" } && afterD4.any { it.moveUci == "d7d5" })
        }

        // Posición con en passant legal sin peón atacante -> no altera el hash; validar enroque decodificado
        assertEquals("e1g1", PolyglotBookReader.decodePolyglotMove((4 shl 6) or 7, ChessBoard.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 0 1").getOrThrow()))
        assertEquals("e1c1", PolyglotBookReader.decodePolyglotMove((4 shl 6) or 0, ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K3 w Q - 0 1").getOrThrow()))
    }
}
