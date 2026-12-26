package com.chessvoice.app.core.engine

import com.chessvoice.app.core.auth.ExternalChessClient
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.data.ExternalPlatform
import com.chessvoice.core.data.LichessOpeningCatalog
import com.chessvoice.core.engine.GameReviewAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut88EngineEcoAndCloudAssistTest {

    private fun resolveEcoFile(): File {
        val candidates = listOf(
            File("src/main/assets/openings/lichess_eco.tsv"),
            File("app/src/main/assets/openings/lichess_eco.tsv")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing lichess_eco.tsv")
    }

    @Test
    fun tagsGameReviewSummaryPgnAndVoiceWithEcoFromLichessTsv() {
        val db = resolveEcoFile().inputStream().use { LichessOpeningCatalog.parseTsvStream(it) }
        val opening = db.detectBySan(listOf("e4", "e5", "Nf3", "Nc6", "Bc4"))
        assertNotNull(opening)

        val summary = GameReviewAnalyzer.summarizeReview(
            rawEntries = emptyList(),
            openingEco = opening!!.eco,
            openingName = opening.name
        )
        assertEquals("C50", summary.openingEco)
        assertTrue(summary.openingName.contains("Italian", ignoreCase = true))

        val pgn = GameReviewAnalyzer.exportAnnotatedPgn("Test", "W", "B", "*", summary)
        assertTrue(pgn.contains("[ECO \"C50\"]"))
        assertTrue(pgn.contains("[Opening \"${opening.name}\"]"))

        val voice = GameReviewAnalyzer.buildVoiceSummaryEs(summary)
        assertTrue(voice.contains("C50"))
        assertTrue(voice.contains(opening.name))

        // Continuation fallback from lichess_eco.tsv works when primary .bin misses
        val conts = db.findContinuationsByUci(listOf("e2e4", "e7e5", "g1f3", "b8c6"), maxCandidates = 12)
        assertTrue(conts.isNotEmpty())
        assertTrue(conts.any { it.first == "f1c4" || it.first == "f1b5" })
    }

    @Test
    fun parsesCloudEvalAndTablebaseOfflineAndEnforcesSevenPieceGuard() {
        val cloud = LichessAnalysisAssistClient.parseCloudEvalJson(
            """{"fen":"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1","knodes":120000,"depth":42,"pvs":[{"moves":"e7e5 g1f3","cp":35}]}"""
        )
        assertNotNull(cloud)
        assertEquals(42, cloud!!.depth)
        assertEquals(35, cloud.cpWhite)
        assertEquals("e7e5", cloud.bestMoveUci)
        assertEquals("Cloud +0.35 · d42", cloud.formatCompactLabel())

        // Invalid / empty JSON degrades cleanly to null
        assertNull(LichessAnalysisAssistClient.parseCloudEvalJson("{}"))
        assertNull(LichessAnalysisAssistClient.parseCloudEvalJson("not-json"))

        // Syzygy Tablebase parsing (win / draw / loss)
        val tbWin = LichessAnalysisAssistClient.parseTablebaseJson(
            """{"category":"win","dtm":14,"dtz":5,"moves":[{"uci":"e2e4","san":"e4"}]}"""
        )
        assertNotNull(tbWin)
        assertEquals("Tablebase: Victoria en 14", tbWin!!.labelEs)

        val tbDraw = LichessAnalysisAssistClient.parseTablebaseJson("""{"category":"draw","moves":[]}""")
        assertEquals("Tablebase: Tablas teóricas", tbDraw?.labelEs)

        val tbLoss = LichessAnalysisAssistClient.parseTablebaseJson("""{"category":"loss","dtm":-8,"moves":[]}""")
        assertEquals("Tablebase: Derrota en 8", tbLoss?.labelEs)
        assertNull(LichessAnalysisAssistClient.parseTablebaseJson("{}"))

        // 7-piece guard: starting position (32 pieces) MUST NOT call Syzygy; 3-piece endgame MUST
        val start = ChessBoard.initial()
        assertEquals(32, LichessAnalysisAssistClient.countPiecesOnBoard(start))
        assertFalse(LichessAnalysisAssistClient.shouldQueryTablebase(start))

        val kpk = ChessBoard.fromFen("8/8/8/4k3/8/4P3/4K3/8 w - - 0 1").getOrThrow()
        assertEquals(3, LichessAnalysisAssistClient.countPiecesOnBoard(kpk))
        assertTrue(LichessAnalysisAssistClient.shouldQueryTablebase(kpk))

        // External PGN record builder parses valid Lichess/Chess.com PGN into SavedGameRecord
        val rec = ExternalChessClient.buildSavedRecordFromExternalPgn(
            platform = ExternalPlatform.LICHESS,
            username = "testuser",
            rawPgn = "[White \"Alice\"]\n[Black \"Bob\"]\n[Result \"1-0\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bc4 1-0"
        )
        assertNotNull(rec)
        assertEquals(5, rec!!.moveCount)
        assertEquals("1-0", rec.resultLabel)
        assertTrue(rec.title.contains("Alice vs Bob"))
    }
}
