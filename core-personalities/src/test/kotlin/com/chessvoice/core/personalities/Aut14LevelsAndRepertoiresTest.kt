package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.DifficultyLevels30
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias de AUT-CHESSVOICE-14:
 * - Curva de **exactamente 30 niveles** estrictamente monótona, sin saltos bruscos ni huecos.
 * - Integridad y legalidad del **100 % de jugadas** de `repertoires_v1.db` (espejo TSV generado
 *   en el mismo paso de compilación que el SQLite) validadas con `core-chess`.
 */
class Aut14LevelsAndRepertoiresTest {

    @Test
    fun `thirty difficulty levels are strictly monotonic with valid UCI parameters and personalities`() {
        val levels = DifficultyLevels30.all
        assertEquals("Deben existir exactamente 30 niveles", 30, levels.size)
        assertEquals((1..30).toList(), levels.map { it.level })
        assertEquals(30, levels.map { it.id }.toSet().size)
        assertEquals(30, levels.map { it.approximateElo }.toSet().size)

        val validPersonalityIds = BuiltInPersonalities.allPersonalities().map { it.id }.toSet()

        var prevElo = 0
        var prevSkill = -1
        var prevMoveTime = 0L
        var prevTemp = Double.MAX_VALUE
        var prevUciElo: Int? = null
        var prevMultiPv = Int.MAX_VALUE

        for (tier in levels) {
            assertTrue("Elo debe ser estrictamente creciente en ${tier.id}", tier.approximateElo > prevElo)
            assertTrue("Skill Level debe ser no decreciente en ${tier.id}", tier.skillLevel >= prevSkill)
            assertTrue("Skill Level fuera de rango en ${tier.id}", tier.skillLevel in 0..20)
            assertTrue("movetime debe ser estrictamente creciente en ${tier.id}", tier.moveTimeMs > prevMoveTime)
            assertTrue("Temperatura debe ser no creciente en ${tier.id}", tier.softmaxTemperatureCp <= prevTemp)
            assertTrue("MultiPV debe ser no creciente en ${tier.id}", tier.multiPv <= prevMultiPv)
            assertTrue("Etiqueta debe mencionar Nivel ${tier.level} · ${tier.displayElo}", tier.displayLabel == "Nivel ${tier.level} · ${tier.displayElo}")
            assertEquals("displayElo debe ser 100 en 100", tier.level * 100, tier.displayElo)
            assertTrue("detailedLabel debe incluir categoría", tier.detailedLabel.contains(tier.tierNameEs))
            assertTrue("Personalidad inválida ${tier.recommendedPersonalityId}", tier.recommendedPersonalityId in validPersonalityIds)

            if (tier.level <= 10) {
                assertNull("Niveles 1..10 no deben activar UCI_Elo (< 1320)", tier.uciLimitStrengthElo)
            } else if (tier.level < 30) {
                val uci = tier.uciLimitStrengthElo
                assertNotNull("Nivel ${tier.level} debe fijar UCI_Elo", uci)
                assertTrue("UCI_Elo debe estar en 1320..3190", uci!! in 1320..3190)
                if (prevUciElo != null) {
                    assertTrue("UCI_Elo debe ser estrictamente creciente en ${tier.id}", uci > prevUciElo)
                }
                prevUciElo = uci
            } else {
                assertNull("Nivel 30 debe jugar a fuerza máxima sin límite UCI_Elo", tier.uciLimitStrengthElo)
                assertEquals(20, tier.skillLevel)
            }

            // Sin saltos bruscos de Elo entre niveles consecutivos (salvo el salto final hacia fuerza máxima)
            if (prevElo > 0 && tier.level < 30) {
                assertTrue("Salto brusco entre nivel ${tier.level - 1} y ${tier.level}", (tier.approximateElo - prevElo) <= 130)
            }

            val cmds = tier.toUciConfigureCommands()
            assertTrue(cmds.any { it.startsWith("setoption name MultiPV value ") })
            prevElo = tier.approximateElo
            prevSkill = tier.skillLevel
            prevMoveTime = tier.moveTimeMs
            prevTemp = tier.softmaxTemperatureCp
            prevMultiPv = tier.multiPv
        }

        assertEquals(400, levels.first().approximateElo)
        assertEquals(3190, levels.last().approximateElo)
        assertEquals("Todos los avatares deben ser únicos", 30, levels.map { it.avatarResKey }.toSet().size)
        assertEquals("Todos los nombres de dinosaurio deben ser únicos", 30, levels.map { it.avatarName }.toSet().size)
        val drawableDir = java.io.File("../app/src/main/res/drawable-nodpi")
        for (tier in levels) {
            assertTrue("avatarName vacío en nivel ${tier.level}", tier.avatarName.isNotBlank())
            assertTrue("avatarResKey debe iniciar con dino_ en nivel ${tier.level}", tier.avatarResKey.startsWith("dino_"))
            val webp = java.io.File(drawableDir, "${tier.avatarResKey}.webp")
            assertTrue("Falta recurso WebP real: ${webp.path}", webp.isFile && webp.length() > 1_000L)
        }
    }

    @Test
    fun `all repertoire lines and opening guides are 100 percent legal in core-chess`() {
        val stream = javaClass.classLoader?.getResourceAsStream("openings/repertoires_v1_catalog.tsv")
        assertNotNull("Debe existir recurso openings/repertoires_v1_catalog.tsv", stream)
        val rows = stream!!.bufferedReader(Charsets.UTF_8).readLines()
        assertTrue("El catálogo debe tener encabezado y líneas", rows.size > 200)

        var lineCount = 0
        var guideCount = 0
        val guideNames = mutableListOf<String>()

        for (raw in rows.drop(1)) {
            if (raw.isBlank()) continue
            val cols = raw.split('\t')
            assertEquals("Cada fila TSV debe tener 7 columnas: $raw", 7, cols.size)
            val kind = cols[0]
            when (kind) {
                "LINE" -> {
                    val prefix = cols[3].trim()
                    val candidateUci = cols[4].trim()
                    val weight = cols[5].toInt()
                    assertTrue("Peso inválido: $raw", weight > 0)
                    val board = ChessBoard.initial()
                    if (prefix.isNotEmpty()) {
                        for (uci in prefix.split(' ')) {
                            val mv = board.legalMoves().firstOrNull { it.toUci() == uci }
                            assertNotNull("Jugada ilegal de prefijo '$uci' en: $raw", mv)
                            assertTrue("No se pudo ejecutar '$uci' en: $raw", board.makeMove(mv!!))
                        }
                    }
                    val expectedTurn = if (cols[2] == "w") com.chessvoice.core.chess.Color.WHITE else com.chessvoice.core.chess.Color.BLACK
                    assertEquals("Turno incorrecto en: $raw", expectedTurn, board.sideToMove)
                    val cand = board.legalMoves().firstOrNull { it.toUci() == candidateUci }
                    assertNotNull("Jugada candidata ilegal '$candidateUci' en: $raw", cand)
                    lineCount++
                }
                "GUIDE" -> {
                    val nameEs = cols[3]
                    val movesUci = cols[4].trim()
                    val summaryEs = cols[5]
                    val planEs = cols[6]
                    assertTrue("Resumen vacío en $nameEs", summaryEs.isNotBlank())
                    assertTrue("Plan vacío en $nameEs", planEs.isNotBlank())
                    val board = ChessBoard.initial()
                    for (uci in movesUci.split(' ')) {
                        val mv = board.legalMoves().firstOrNull { it.toUci() == uci }
                        assertNotNull("Jugada ilegal '$uci' en guía '$nameEs'", mv)
                        assertTrue("No se pudo ejecutar '$uci' en guía '$nameEs'", board.makeMove(mv!!))
                    }
                    guideNames.add(nameEs)
                    guideCount++
                }
            }
        }

        assertTrue("Se esperan >= 200 líneas de apertura (actual: $lineCount)", lineCount >= 200)
        assertTrue("Se esperan >= 16 entradas de guía (actual: $guideCount)", guideCount >= 16)

        val requiredOpenings = listOf(
            "Italiana", "Española", "Siciliana", "Francesa",
            "Caro-Kann", "Gambito de Dama", "India de Rey", "Londres"
        )
        for (req in requiredOpenings) {
            assertTrue(
                "Falta apertura esencial '$req' en $guideNames",
                guideNames.any { it.contains(req, ignoreCase = true) }
            )
        }
    }

    @Test
    fun `all 30 levels including 27 to 30 preserve exact dinosaur and engine config without capping at 26`() {
        val expectedTop5 = mapOf(
            26 to "Tyrannosaurus rex",
            27 to "Mosasaurus",
            28 to "Quetzalcoatlus",
            29 to "Indoraptor",
            30 to "Indominus Rex"
        )
        for ((lvl, expectedName) in expectedTop5) {
            val tier = DifficultyLevels30.byLevel(lvl)
            assertEquals("Nombre incorrecto para nivel $lvl", expectedName, tier.avatarName)
            assertEquals(lvl, resolveDifficultyTier(lvl, tier.recommendedPersonalityId).level)
            val profile = tier.toPersonalityProfile(BuiltInPersonalities.findById(tier.recommendedPersonalityId))
            assertEquals("targetElo debe preservar el nivel $lvl", tier.approximateElo, profile.targetElo)
            assertEquals("skillLevel debe preservar el nivel $lvl", tier.skillLevel, profile.skillLevel)
            assertEquals("uciEloLimit debe preservar el nivel $lvl", tier.uciLimitStrengthElo, profile.uciEloLimit)
            assertEquals("closestForElo debe volver al mismo nivel $lvl", lvl, DifficultyLevels30.closestForElo(profile.targetElo).level)
            assertEquals("El motor debe ser Stockfish en nivel $lvl", com.chessvoice.core.engine.STOCKFISH_ID, profile.engineId)
            val cfg = profile.toEngineSearchConfig(baseMoveTimeMs = tier.moveTimeMs)
            assertEquals("targetElo UCI incorrecto en nivel $lvl", tier.uciLimitStrengthElo, cfg.targetElo)
            assertEquals("skillLevel UCI incorrecto en nivel $lvl", tier.skillLevel, cfg.skillLevel)
            assertNull("searchNodesBudget no debe recortar el nivel $lvl", cfg.nodesLimit)
        }

        // Verificar que los 30 niveles sobreviven íntegros al round-trip por resolveDifficultyTier y toPersonalityProfile
        for (lvl in 1..30) {
            val tier = DifficultyLevels30.byLevel(lvl)
            val resolved = resolveDifficultyTier(lvl, tier.recommendedPersonalityId)
            assertEquals("El nivel $lvl no debe colapsar a otro escalón", lvl, resolved.level)
            val mapped = resolved.toPersonalityProfile(BuiltInPersonalities.findById(resolved.recommendedPersonalityId))
            assertEquals("Elo exacto en round-trip nivel $lvl", tier.approximateElo, mapped.targetElo)
            assertEquals("Dinosaurio exacto en round-trip nivel $lvl", tier.avatarName, DifficultyLevels30.closestForElo(mapped.targetElo).avatarName)
        }

        // Confirmar específicamente que Indominus Rex (30) juega a fuerza máxima sin UCI_Elo
        val indominus = DifficultyLevels30.byLevel(30)
        val indominusCmds = indominus.toUciConfigureCommands()
        assertTrue(indominusCmds.contains("setoption name UCI_LimitStrength value false"))
        assertTrue(indominusCmds.contains("setoption name Skill Level value 20"))
    }
}
