package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.engine.LichessExplorerClient
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BeginnerLearnLessons
import com.chessvoice.core.data.BeginnerLearnProgressStore
import com.chessvoice.core.data.BeginnerLessonGoalType
import com.chessvoice.core.data.BeginnerModuleId
import com.chessvoice.core.data.PlayerMistakeTacticsStore
import com.chessvoice.core.data.TacticsThemeCatalog
import com.chessvoice.core.data.TacticsThemeGroup
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import com.chessvoice.app.core.tactics.PlayerMistakeExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut91AllThemesBeginnerAndExplorerTest {

    @Test
    fun catalogIncludesRecommendedAndAllTenCategoriesAndRequiredThemes() {
        assertEquals(11, TacticsThemeGroup.entries.size) // RECOMMENDED + 10
        assertEquals(8, TacticsThemeCatalog.popularTopEight.size)
        assertEquals("Mezcla equilibrada", TacticsThemeCatalog.recommendedEntry.labelEs)

        val labels = TacticsThemeCatalog.allThemes.map { it.labelEs }.toSet()
        val required = listOf(
            // Fases
            "Apertura", "Medio juego", "Final", "Final de torres", "Final de alfiles",
            "Final de peones", "Final de caballos", "Final de damas", "Final de dama y torre",
            // Por aperturas
            "Sicilian Defense", "French Defense", "Queen's Pawn Game", "Italian Game",
            "Caro-Kann Defense", "Scandinavian Defense", "Queen's Gambit Declined",
            "English Opening", "Ruy Lopez", "Scotch Game", "Indian Defense", "Philidor Defense",
            // Temas
            "Peón avanzado", "Atacando f2 o f7", "Capturar al defensor", "Ataque a la descubierta",
            "Jaque doble", "Rey expuesto", "Ataque doble (horquilla)", "Pieza colgada",
            "Ataque en el flanco de rey", "Clavada", "Ataque en el flanco de dama", "Sacrificio",
            "Pincho (enfilada)", "Pieza atrapada",
            // Avanzado
            "Atracción", "Despeje", "Movimiento colinear", "Jaque a la descubierta",
            "Movimiento defensivo", "Desviación", "Interferencia", "Jugada intermedia",
            "Jugada tranquila", "Ataque por rayos X", "Zugzwang",
            // Mates
            "Jaque mate", "Mate en 1", "Mate en 2", "Mate en 3", "Mate en 4", "Mate en 5 o más",
            // Temas de mate
            "Mate de Anastasia", "Mate árabe", "Mate del pasillo", "Mate de alfil y dama",
            "Mate del cerdo ciego", "Mate de Boden", "Mate de la esquina", "Mate de los dos alfiles",
            "Mate de Cozio", "Mate de las hombreras", "Mate del gancho", "Mate del recuadro mortal",
            "Mate de Pillsbury", "Mate de Morphy", "Mate de la Ópera", "Mate cola de golondrina",
            "Mate del triángulo", "Mate de Vukovic", "Mate de la coz",
            // Movimientos especiales
            "Enroque", "Captura al paso", "Promoción", "Subpromoción",
            // Objetivos
            "Igualdad", "Ventaja", "Aplastante",
            // Duración
            "Ejercicio de un solo movimiento", "Ejercicio corto", "Ejercicio largo", "Ejercicio muy largo",
            // Origen
            "Partidas de maestros", "Partidas entre maestros",
            "Partidas de súper grandes maestros", "Partidas de jugadores"
        )
        for (req in required) {
            assertTrue("Falta tema requerido: $req", req in labels)
        }
        assertTrue(TacticsThemeCatalog.computeAdaptiveTargetRating(1200, streak = 3, lastSolved = true) > 1200)
        assertTrue(TacticsThemeCatalog.computeAdaptiveTargetRating(1200, streak = 0, lastSolved = false) < 1200)
    }

    @Test
    fun allSupplementaryCc0PuzzlesHaveLegalFenAndMoves() {
        val assetFile = sequenceOf(
            File("src/main/assets/tactics/lichess_themes_cc0_v1.tsv"),
            File("app/src/main/assets/tactics/lichess_themes_cc0_v1.tsv")
        ).firstOrNull { it.exists() }
        assertNotNull("No se encontró lichess_themes_cc0_v1.tsv", assetFile)
        val puzzles = TacticsThemeCatalog.parseTsv(assetFile!!.readText(Charsets.UTF_8))
        assertTrue("Se esperan >= 100 puzzles CC0", puzzles.size >= 100)

        for (p in puzzles) {
            val board = ChessBoard.fromFen(p.fen).getOrNull()
            assertNotNull("FEN inválido en ${p.id}: ${p.fen}", board)
            val ucis = p.movesUci.trim().split(' ').filter { it.isNotBlank() }
            assertTrue("Secuencia vacía en ${p.id}", ucis.size >= 2)
            for (uci in ucis) {
                val mv = board!!.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) }
                assertNotNull("Jugada ilegal $uci en ${p.id} (${board.toFen()})", mv)
                assertTrue(board.makeMove(mv!!))
            }
        }
        val counts = TacticsThemeCatalog.countByTheme(puzzles, emptyList())
        assertTrue((counts["fork"] ?: 0) > 0)
        assertTrue((counts["op_sicilian"] ?: 0) > 0)
        assertTrue((counts["backRankMate"] ?: 0) > 0)
        assertEquals(0, counts["playerGames"])
    }

    @Test
    fun playerMistakeExtractorGeneratesAndDeduplicatesFromReviewEntries() {
        val startFen = ChessBoard.initial().toFen()
        val moves = listOf("e2e4", "e7e5", "g1f3")
        val e2 = Square.parse("e2")!!
        val e4 = Square.parse("e4")!!
        val reviewEntries = listOf(
            MoveReviewEntry(
                ply = 1,
                moveNumber = 1,
                isWhite = true,
                san = "e4",
                uci = "e2e4",
                from = e2,
                to = e4,
                classification = MoveClassification.BLUNDER,
                evalBeforeCpWhite = 30,
                evalAfterCpWhite = -250,
                winProbLoss = 25.0,
                accuracyPercent = 30.0,
                bestMoveSan = "d4",
                bestMoveUci = "d2d4"
            ),
            MoveReviewEntry(
                ply = 2,
                moveNumber = 1,
                isWhite = false,
                san = "e5",
                uci = "e7e5",
                from = Square.parse("e7")!!,
                to = Square.parse("e5")!!,
                classification = MoveClassification.BEST,
                evalBeforeCpWhite = 0,
                evalAfterCpWhite = 0,
                winProbLoss = 0.0,
                accuracyPercent = 100.0,
                bestMoveSan = null,
                bestMoveUci = null
            )
        )
        val extracted = PlayerMistakeExtractor.extractFromReview(
            startingFen = startFen,
            movesUci = moves,
            entries = reviewEntries,
            gameTitle = "Mi partida"
        )
        assertEquals(1, extracted.size)
        assertEquals("d2d4", extracted.first().solutionUci)

        val tmpFile = File.createTempFile("aut91_mistakes_", ".json")
        try {
            val store = PlayerMistakeTacticsStore(tmpFile)
            assertEquals(1, store.addMistakes(extracted))
            // Second insert of identical blunder must deduplicate to 0 new entries
            assertEquals(0, store.addMistakes(extracted))
            assertEquals(1, store.load().size)
            assertEquals("Partidas de jugadores", store.toSupplementaryPuzzles().first().sourceLabel)
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun beginnerLearnLessonsAllLegallyValidAndStarsPersist() {
        assertEquals(3, BeginnerModuleId.entries.size)
        assertEquals(15, BeginnerLearnLessons.all.size)
        assertEquals(6, BeginnerLearnLessons.lessonsForModule(BeginnerModuleId.PIECES).size)
        assertEquals(5, BeginnerLearnLessons.lessonsForModule(BeginnerModuleId.FUNDAMENTALS).size)
        assertEquals(4, BeginnerLearnLessons.lessonsForModule(BeginnerModuleId.SPECIAL_RULES).size)

        for (lesson in BeginnerLearnLessons.all) {
            val board = ChessBoard.fromFen(lesson.fen).getOrNull()
            assertNotNull("FEN inválido en lección ${lesson.id}: ${lesson.fen}", board)
            when (lesson.goalType) {
                BeginnerLessonGoalType.COLLECT_STARS -> {
                    var cur = board!!
                    for (star in lesson.targetStars) {
                        val target = Square.parse(star)!!
                        val mv = cur.legalMoves().firstOrNull { it.to == target }
                        assertNotNull("Sin movimiento legal hacia estrella $star en ${lesson.id}", mv)
                        assertTrue(cur.makeMove(mv!!))
                        val parts = cur.toFen().split(' ').toMutableList()
                        parts[1] = "w"
                        parts[3] = "-"
                        cur = ChessBoard.fromFen(parts.joinToString(" ")).getOrThrow()
                    }
                }
                BeginnerLessonGoalType.CHECKMATE -> {
                    val mv = board!!.legalMoves().first { it.toUci() in lesson.expectedMovesUci }
                    board.makeMove(mv)
                    assertTrue(board.gameStatus() is GameStatus.Checkmate)
                }
                BeginnerLessonGoalType.STALEMATE -> {
                    val mv = board!!.legalMoves().first { it.toUci() in lesson.expectedMovesUci }
                    board.makeMove(mv)
                    assertEquals(GameStatus.Stalemate, board.gameStatus())
                }
                BeginnerLessonGoalType.CASTLING -> {
                    assertTrue(board!!.legalMoves().any { it.isCastleKingSide || it.isCastleQueenSide })
                }
                BeginnerLessonGoalType.EN_PASSANT -> {
                    assertTrue(board!!.legalMoves().any { it.isEnPassant })
                }
                BeginnerLessonGoalType.PROMOTION -> {
                    assertTrue(board!!.legalMoves().any { it.promotion != null })
                }
                BeginnerLessonGoalType.GIVE_CHECK -> {
                    val mv = board!!.legalMoves().first { it.toUci() in lesson.expectedMovesUci }
                    board.makeMove(mv)
                    assertTrue(board.inCheck(Color.BLACK))
                }
                BeginnerLessonGoalType.ESCAPE_CHECK -> {
                    assertTrue(board!!.inCheck(Color.WHITE))
                    val mv = board.legalMoves().first()
                    board.makeMove(mv)
                    assertFalse(board.inCheck(Color.WHITE))
                }
                BeginnerLessonGoalType.CAPTURE_TARGET,
                BeginnerLessonGoalType.EXACT_MOVE -> {
                    val mv = board!!.legalMoves().firstOrNull { it.toUci() in lesson.expectedMovesUci }
                    assertNotNull("Jugada esperada ilegal en ${lesson.id}", mv)
                }
            }
        }

        val tmpFile = File.createTempFile("aut91_beginner_", ".json")
        try {
            val store = BeginnerLearnProgressStore(tmpFile)
            store.recordLessonStars("piece_rook", 2)
            assertEquals(2, store.load().starsFor("piece_rook"))
            // Never downgrades earned stars
            store.recordLessonStars("piece_rook", 1)
            assertEquals(2, store.load().starsFor("piece_rook"))
            store.recordLessonStars("piece_rook", 3)
            assertEquals(3, store.load().starsFor("piece_rook"))
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun lichessExplorerParsesMastersJsonAndRespectsDisabledFlag() {
        assertFalse(LichessExplorerClient.shouldQuery(enabled = false, fen = ChessBoard.initial().toFen()))
        assertTrue(LichessExplorerClient.shouldQuery(enabled = true, fen = ChessBoard.initial().toFen()))

        val sampleJson = """
            {
              "white": 100,
              "draws": 200,
              "black": 50,
              "moves": [
                {"uci": "e2e4", "san": "e4", "white": 50, "draws": 80, "black": 20},
                {"uci": "d2d4", "san": "d4", "white": 40, "draws": 90, "black": 20},
                {"uci": "c2c4", "san": "c4", "white": 10, "draws": 30, "black": 10}
              ]
            }
        """.trimIndent()
        val parsed = LichessExplorerClient.parseMastersJson(ChessBoard.initial().toFen(), sampleJson)
        assertNotNull(parsed)
        assertEquals(350, parsed!!.totalGames)
        assertEquals(3, parsed.topMoves.size)
        assertEquals("e4", parsed.topMoves[0].san)
        assertEquals("33% / 53% / 13%", parsed.topMoves[0].formatPercentTriplet())

        // Corrupt JSON / empty response degrades silently to null
        assertNull(LichessExplorerClient.parseMastersJson("fen", "{not-json"))
    }
}
