package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut20DinoTacticsPgnParserTest {

    @Test
    fun parsesImportedProblemasIndexAndValidatesRealPgnExercises() {
        val assetsDir = File("../app/src/main/assets/tactics")
        assertTrue("Debe existir app/src/main/assets/tactics", assetsDir.isDirectory)

        val indexFile = File(assetsDir, "tactics_index.json")
        assertTrue("Debe existir tactics_index.json", indexFile.isFile)
        val index = DinoTacticsParser.parseIndexJson(indexFile.readText(Charsets.UTF_8))
        assertTrue("Deben existir >= 100 tareas PGN (actual: ${index.totalTasks})", index.totalTasks >= 100)
        assertTrue("Deben existir >= 5000 ejercicios (actual: ${index.totalExercises})", index.totalExercises >= 5_000)

        var parsedTasks = 0
        var totalParsedExercises = 0
        for (entry in index.tasks) {
            val relPath = entry.assetPath.removePrefix("tactics/")
            val pgnFile = File(assetsDir, relPath)
            assertTrue("Falta PGN: ${pgnFile.path}", pgnFile.isFile)
            val exercises = DinoTacticsParser.parsePgnExercises(pgnFile.readText(Charsets.UTF_8))
            assertTrue("Sin ejercicios válidos en ${entry.title}", exercises.isNotEmpty())
            parsedTasks++
            totalParsedExercises += exercises.size

            // Validar legalidad completa de una muestra en cada tarea
            for (ex in exercises.take(5)) {
                val b = ChessBoard.fromFen(ex.fen).getOrNull()
                assertNotNull("FEN inválido en ${entry.title}/${ex.title}", b)
                var cur = b!!
                for (uci in ex.solutionUci) {
                    val mv = cur.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) }
                    assertNotNull("Solución ilegal '$uci' en ${entry.title}/${ex.title}", mv)
                    assertTrue(cur.makeMove(mv!!))
                }
            }
        }
        assertEqualsCount(index.tasks.size, parsedTasks)
        assertTrue("Se esperaban >= 7000 ejercicios parseados (actual: $totalParsedExercises)", totalParsedExercises >= 7_000)
        println("DINO_TACTICS_VERIFIED: tasks=$parsedTasks parsedExercises=$totalParsedExercises")
    }

    private fun assertEqualsCount(expected: Int, actual: Int) {
        assertTrue("Esperado $expected tareas, parseadas $actual", expected == actual)
    }
}
