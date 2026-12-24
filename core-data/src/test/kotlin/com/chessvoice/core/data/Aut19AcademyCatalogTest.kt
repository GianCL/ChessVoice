package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.ErrorMotif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut19AcademyCatalogTest {

    @Test
    fun allSevenModulesAndEveryLessonHaveValidFenAndLegalExpectedMoves() {
        assertEquals("Deben existir exactamente 7 módulos", 7, AcademyCatalog.modules.size)
        assertTrue("Deben existir al menos 21 lecciones", AcademyCatalog.allLessons.size >= 21)

        val seenIds = HashSet<String>()
        for (mod in AcademyCatalog.modules) {
            assertTrue("Módulo ${mod.id} debe tener al menos 3 lecciones", mod.lessons.size >= 3)
            assertTrue("Evaluación de ${mod.id} debe tener opciones", mod.quiz.options.size >= 2)
            assertTrue(mod.quiz.correctOptionIndex in mod.quiz.options.indices)

            for (lesson in mod.lessons) {
                assertTrue("ID duplicado: ${lesson.id}", seenIds.add(lesson.id))
                assertTrue("Lección ${lesson.id} debe tener jugadas esperadas", lesson.expectedMovesUci.isNotEmpty())
                val board = ChessBoard.fromFen(lesson.fen).getOrNull()
                assertNotNull("FEN inválido en ${lesson.id}: ${lesson.fen}", board)
                var cur = board!!
                for (uci in lesson.expectedMovesUci) {
                    val legal = cur.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) }
                    assertNotNull("Jugada ilegal '$uci' en ${lesson.id} (FEN: ${cur.toFen()})", legal)
                    assertTrue(cur.makeMove(legal!!))
                }
                assertTrue(lesson.hint.isNotBlank())
                assertTrue(lesson.explanation.isNotBlank())
                assertTrue(lesson.voiceScript.isNotBlank())
            }
        }

        // Conexión con CoachProgressStore
        val recTactics = AcademyCatalog.recommendedModuleIdForMotif(ErrorMotif.HANGING_PIECE.name)
        assertEquals("mod_03_tactics", recTactics)
        val recEndgame = AcademyCatalog.recommendedModuleIdForMotif(ErrorMotif.ENDGAME_TECHNIQUE.name)
        assertEquals("mod_06_endgames", recEndgame)
    }
}
