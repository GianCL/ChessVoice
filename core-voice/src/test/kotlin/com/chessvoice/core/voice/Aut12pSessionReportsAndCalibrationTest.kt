package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Aut12pSessionReportsAndCalibrationTest {

    @Test
    fun `failure reports group by session persist buildTag AUT12P rotate FIFO at 100 and export selectively`() {
        val dir = createTempDirectory("aut12p_sessions").toFile()
        try {
            val file = File(dir, "failures.tsv")
            val log = VoiceFailureReportLog(storageFile = file, maxSessions = 100, persistAsync = false)

            // Partida 1 y Partida 2
            log.clear()
            val s1 = log.startNewSession()
            assertEquals(1, s1)
            log.recordInCurrentSession(
                kind = VoiceFailureKind.REPEAT, modality = "Tablero físico", screenState = "Encendida",
                fen = ChessBoard.initial().toFen(), rawText = "ge tres", normalizedText = "ge tres",
                nBestSummary = "\"ge tres\"=0.44", rejectionReason = "brecha insuficiente"
            )
            val s2 = log.startNewSession()
            assertEquals(2, s2)
            log.recordInCurrentSession(
                kind = VoiceFailureKind.UNRECOGNIZED, modality = "A ciegas", screenState = "Apagada",
                fen = ChessBoard.initial().toFen(), rawText = "xyz", normalizedText = "xyz",
                nBestSummary = "\"xyz\"=0.20", rejectionReason = "OOV"
            )
            log.recordInCurrentSession(
                kind = VoiceFailureKind.AMBIGUOUS, modality = "A ciegas", screenState = "Apagada",
                fen = ChessBoard.initial().toFen(), rawText = "dama por peon", normalizedText = "dama por peon",
                nBestSummary = "\"dama por peon\"=1.00", rejectionReason = "ambigua"
            )

            // Persistir y recargar: no reinicia Partida N
            val reloaded = VoiceFailureReportLog(storageFile = file, maxSessions = 100, persistAsync = false)
            assertEquals(2, reloaded.sessionSummary.value.sessionsWithFailures)
            assertEquals(2, reloaded.sessionSummary.value.lastSessionId)
            assertEquals(2, reloaded.sessionSummary.value.lastSessionFailureCount)
            assertEquals("AUT-14E", reloaded.entries.value.first().buildTag)
            assertEquals(3, reloaded.startNewSession())

            val lastOnlyTxt = reloaded.exportTxtReport("Test", "mic=true notif=true batSinRestr=true", "ok", onlyLastSession = true)
            assertTrue(lastOnlyTxt.contains("REPORTE DE FALLOS DE VOZ (AUT-14E)"))
            assertTrue(lastOnlyTxt.contains("--- PARTIDA 2 [AUT-14E] (2 fallos) ---"))
            assertFalse("Última partida NO debe incluir Partida 1", lastOnlyTxt.contains("PARTIDA 1"))

            val fullTxt = reloaded.exportTxtReport("Test", "mic=true notif=true batSinRestr=true", "ok", onlyLastSession = false)
            assertTrue(fullTxt.contains("--- PARTIDA 1 [AUT-14E] (1 fallo) ---"))
            assertTrue(fullTxt.contains("--- PARTIDA 2 [AUT-14E] (2 fallos) ---"))

            // Insertar hasta partida #101 -> rotación FIFO elimina la Partida 1 y deja exactamente 100
            for (sid in 3..101) {
                reloaded.record(
                    VoiceFailureEntry(
                        kind = VoiceFailureKind.REPEAT, modality = "Tablero físico", screenState = "Encendida",
                        fen = ChessBoard.initial().toFen(), rawText = "e_$sid", normalizedText = "e_$sid",
                        nBestSummary = "\"e_$sid\"=0.30", rejectionReason = "baja confianza",
                        gameSessionId = sid, buildTag = "AUT-14E"
                    )
                )
            }
            assertEquals("Deben quedar exactamente 100 partidas (FIFO)", 100, reloaded.sessionSummary.value.sessionsWithFailures)
            assertFalse("Partida 1 debió eliminarse por rotación FIFO", reloaded.entries.value.any { it.gameSessionId == 1 })
            assertTrue("Partida 2 debe conservarse", reloaded.entries.value.any { it.gameSessionId == 2 })
            assertTrue("Partida 101 debe estar presente", reloaded.entries.value.any { it.gameSessionId == 101 })
            assertTrue("Archivo < 200 KB en disco (${file.length()} B)", file.length() < 200_000L)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `guided calibration builds 28 items persists confusable aliases safely and respects negative guards`() {
        val items = VoiceCalibrationProfile.buildGuidedCalibrationItems()
        assertEquals("6 piezas + 8 columnas × 2 repeticiones = 28 tomas", 28, items.size)

        val dir = createTempDirectory("aut12p_cal").toFile()
        try {
            val store = FileVoiceCalibrationProfileStore(File(dir, "cal.tsv"))
            val built = VoiceCalibrationProfile.buildFromObservations(
                listOf(
                    CalibrationSampleObservation("de", listOf(AsrHypothesis("be", 0.45f)), -37f),
                    CalibrationSampleObservation("de", listOf(AsrHypothesis("be", 0.42f)), -39f),
                    CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.40f)), -38f),
                    CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.41f)), -40f)
                )
            )
            assertTrue(built.isCalibrated)
            assertEquals("de", built.resolveConfusableFileAlias("be"))
            assertEquals("ge", built.resolveConfusableFileAlias("ce"))
            assertTrue(built.avgRmsDb in -42f..-35f)

            store.save(built)
            val loaded = store.load()
            assertTrue(loaded.isCalibrated)
            assertEquals(built.aliasMap, loaded.aliasMap)

            // Aplicación segura en grupo confusable con ÚNICA jugada legal (c4d5)
            val bxd5Board = ChessBoard.fromFen("rnb1k2r/2pp1p1p/2qb4/p2np1p1/2B1P3/3PBN2/PPP2PPP/R2Q1RK1 w kq - 0 11").getOrThrow()
            val hyps = listOf(
                AsrHypothesis("alfil por be cinco", 0.40f),
                AsrHypothesis("alfil por de cinco", 0.34f)
            )
            val out = SpanishChessVoiceParser.parseWithAlternatives(bxd5Board, hyps, 11, calibrationProfile = loaded)
            assertTrue(out is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals("c4d5", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

            // Prueba negativa 1: NO fuerza jugada ilegal (alfil por be cinco sin jugada legal de alfil en columna d)
            val illegalOut = SpanishChessVoiceParser.parseWithAlternatives(
                ChessBoard.initial(),
                listOf(AsrHypothesis("alfil por be cinco", 0.85f)),
                1,
                calibrationProfile = loaded
            )
            assertTrue(
                "Calibración jamás debe forzar una jugada ilegal: $illegalOut",
                illegalOut is VoiceUtteranceOutcome.MoveAttempt && illegalOut.resolution is MoveResolution.Invalid
            )

            // Prueba negativa 2: NO resuelve ambigüedad real cuando AMBAS jugadas (c3 y g3) son legales y cercanas
            val tieHyps = listOf(AsrHypothesis("ce tres", 0.48f), AsrHypothesis("ge tres", 0.45f))
            val tieOut = SpanishChessVoiceParser.parseWithAlternatives(ChessBoard.initial(), tieHyps, 1, calibrationProfile = loaded)
            assertTrue(
                "Calibración no debe romper 0.55f / gap 0.15f entre dos legales: $tieOut",
                tieOut is VoiceUtteranceOutcome.NeedsConfirmation ||
                    SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, tieOut, tieHyps, ChessBoard.initial())
            )

            store.reset()
            assertFalse(store.load().isCalibrated)
        } finally {
            dir.deleteRecursively()
        }
    }
}
