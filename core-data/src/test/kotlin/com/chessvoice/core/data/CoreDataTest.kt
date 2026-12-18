package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.chess.Color
import com.chessvoice.core.engine.DifficultyLevel
import com.chessvoice.core.voice.VoiceInputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoreDataTest {

    @Test
    fun legacySessionsAndFallbackRating() {
        val file = tempFolder.newFile("legacy.json")
        file.writeText("""{"gameId":"old","uciMoves":["e2e4"]}""")
        val old = FileActiveSessionStore(file).load()!!
        assertEquals(emptyMap<Int, String>(), old.engineByPly)
        assertEquals(1, old.restoreGame().getOrThrow().history.size)
        assertEquals(1400, UserTrainingStats.ratingAfterGame(1400, 2700, MatchOutcome.WIN,
            listOf("stockfish-nnue-uci", "kotlin-alphabeta")))
        assertEquals(1416, UserTrainingStats.ratingAfterGame(1400, 1400, MatchOutcome.WIN,
            listOf("stockfish-nnue-uci")))
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists and restores active game moves clocks modality and voice mode`() {
        val file = tempFolder.newFile("active_session.json")
        val store = FileActiveSessionStore(file)

        val game = ChessGame.newGame().getOrThrow()
        game.playUci("e2e4")
        game.playUci("c7c5")
        game.playUci("g1f3")

        val snapshot = ActiveSessionSnapshot(
            modality = TrainingModality.PHYSICAL_BOARD_VOICE,
            userColor = Color.BLACK,
            difficultyId = DifficultyLevel.INTERMEDIO_1600.id,
            voiceInputMode = VoiceInputMode.MANUAL_PUSH_TO_TALK,
            announceComputerMoves = true,
            boardFlipped = true,
            timeControlEnabled = true,
            clockConfig = PersistedClockConfig(initialMinutes = 5, incrementSeconds = 3),
            whiteRemainingMs = 285_000L,
            blackRemainingMs = 297_000L,
            initialFen = game.initialFen,
            uciMoves = game.history.map { it.move.toUci() },
            engineByPly = mapOf(1 to "book:book_attacking", 3 to "kotlin-alphabeta"),
            updatedAtEpochMs = 1_700_000_000L
        )
        store.save(snapshot)

        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(snapshot, loaded)

        val restoredGame = loaded!!.restoreGame().getOrThrow()
        assertEquals(game.toFen(), restoredGame.toFen())
        assertEquals(3, restoredGame.history.size)
        assertEquals(285_000L, loaded.whiteRemainingMs)
        assertEquals(VoiceInputMode.MANUAL_PUSH_TO_TALK, loaded.voiceInputMode)
    }

    @Test
    fun `persists preferences saved games and tactics progress`() {
        val prefsStore = FileAppPreferencesStore(tempFolder.newFile("prefs.json"))
        val customPrefs = AppPreferences(
            boardTheme = BoardThemeId.TOURNAMENT_GREEN,
            ttsSpeechRate = 1.25f,
            defaultThinkingTimeMs = 850L,
            verboseMoveAnnouncement = true
        )
        prefsStore.save(customPrefs)
        assertEquals(customPrefs, prefsStore.load())

        val gamesStore = FileSavedGamesStore(tempFolder.newFile("saved_games.json"))
        val rec = SavedGameRecord(
            id = "g1",
            title = "Contra Atacante",
            personalityName = "Atacante",
            snapshot = ActiveSessionSnapshot(gameId = "g1", personalityId = "atacante", uciMoves = listOf("e2e4", "c7c5")),
            pgn = "1. e4 c5 *",
            moveCount = 2,
            resultLabel = "En curso",
            updatedAtEpochMs = 1_750_000_000L
        )
        gamesStore.saveOrUpdate(rec)
        assertEquals(1, gamesStore.listAll().size)
        assertEquals("g1", gamesStore.listAll().first().id)

        val tacticsStore = FileTacticsProgressStore(tempFolder.newFile("tactics.json"))
        val prog = TacticsProgress(solvedPuzzleIds = setOf("tac_001", "tac_002"), currentStreak = 2, bestStreak = 2, tacticalRating = 960)
        tacticsStore.save(prog)
        assertEquals(prog, tacticsStore.load())

        // Real stats store starts empty (zero fake data) and computes real winrate/Elo once matches exist
        val statsStore = FileUserTrainingStatsStore(tempFolder.newFile("stats.json"))
        val emptyStats = statsStore.load()
        assertEquals(0, emptyStats.totalGames)
        org.junit.Assert.assertNull(emptyStats.winRatePercent)
        org.junit.Assert.assertNull(emptyStats.currentEstimatedElo)

        val nextElo = UserTrainingStats.computeNextEstimatedElo(1000, 1550, MatchOutcome.WIN)
        org.junit.Assert.assertTrue(nextElo > 1020)
        val populated = UserTrainingStats(
            matches = listOf(
                CompletedMatchRecord(
                    id = "m1",
                    personalityId = "atacante",
                    personalityName = "Mateo Vega",
                    opponentEstimatedElo = 1550,
                    outcome = MatchOutcome.WIN,
                    movesCount = 24,
                    physicalBoardMode = true,
                    durationMs = 120_000L,
                    estimatedPlayerEloAfter = nextElo,
                    finishedAtEpochMs = 1_750_000_000L
                )
            ),
            physicalBoardTrainingMs = 120_000L,
            voiceUtterancesTotal = 10,
            voiceUtterancesRecognized = 9
        )
        statsStore.save(populated)
        val loadedStats = statsStore.load()
        assertEquals(1, loadedStats.totalGames)
        assertEquals(100, loadedStats.winRatePercent)
        assertEquals(90, loadedStats.voiceAccuracyPercent)
        assertEquals("atacante", loadedStats.mostFacedPersonalityId)
        val onlyBackup = loadedStats.copy(matches = listOf(loadedStats.matches.single().copy(usedFallback = true)))
        assertEquals(1, onlyBackup.totalGames)
        org.junit.Assert.assertNull(onlyBackup.currentEstimatedElo)
        org.junit.Assert.assertTrue(onlyBackup.eloHistory.isEmpty())
    }

    @Test
    fun `all built-in tactics puzzles have valid fen legal solutions and verified checkmates`() {
        val puzzles = BuiltInTacticsPack.puzzles
        org.junit.Assert.assertTrue("Expected at least 20 progressive puzzles", puzzles.size >= 20)
        for (puzzle in puzzles) {
            val game = ChessGame.newGame(puzzle.fen).getOrThrow()
            org.junit.Assert.assertTrue("Puzzle ${puzzle.id} must have odd number of plies", puzzle.solutionUci.size % 2 == 1)
            for (uci in puzzle.solutionUci) {
                val played = game.playUci(uci)
                org.junit.Assert.assertNotNull("Illegal move $uci in puzzle ${puzzle.id} (${puzzle.title})", played)
            }
            if (puzzle.expectsCheckmateAtEnd) {
                org.junit.Assert.assertTrue(
                    "Puzzle ${puzzle.id} (${puzzle.title}) expected checkmate but got ${game.status()}",
                    game.status() is com.chessvoice.core.chess.GameStatus.Checkmate
                )
            }
        }
    }
}
