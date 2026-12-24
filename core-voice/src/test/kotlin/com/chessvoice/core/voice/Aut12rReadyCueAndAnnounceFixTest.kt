package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.GameStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Aut12rReadyCueAndAnnounceFixTest {

    @Test
    fun `non-captures never announce por while real captures always announce por`() {
        val initial = ChessBoard.initial()
        val e4 = initial.legalMoves().first { it.toUci() == "e2e4" }
        val nf3 = initial.legalMoves().first { it.toUci() == "g1f3" }
        val g3 = initial.legalMoves().first { it.toUci() == "g2g3" }

        assertFalse(ChessMoveSpeechFormatter.formatNaturalMovePhrase(initial, e4).contains("por"))
        assertFalse(ChessMoveSpeechFormatter.formatUserMoveConfirmation(initial, nf3, GameStatus.Ongoing(false)).contains("por"))
        assertFalse(ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(initial, g3, GameStatus.Ongoing(false)).contains("por"))
        assertFalse(ChessMoveSpeechFormatter.formatSpokenMove(initial, e4, GameStatus.Ongoing(false)).contains("por"))

        // Incluso si por error se pasara un tablero posterior (con la pieza ya movida en move.to),
        // `sanHint` o la comprobación de color distinto impiden decir «por» en jugadas que no capturan.
        val afterE4 = initial.copy().apply { makeMove(e4) }
        assertFalse(ChessMoveSpeechFormatter.formatNaturalMovePhrase(afterE4, e4, sanHint = "e4").contains("por"))
        assertFalse(ChessMoveSpeechFormatter.formatSpokenMove(afterE4, e4, GameStatus.Ongoing(false)).contains("por"))

        // Capturas reales SÍ dicen «por»
        val capBoard = ChessBoard.fromFen("4k3/8/2n5/3P4/8/8/8/4K3 w - - 0 1").getOrThrow()
        val dxc6 = capBoard.legalMoves().first { it.toUci() == "d5c6" }
        assertTrue(ChessMoveSpeechFormatter.formatNaturalMovePhrase(capBoard, dxc6, sanHint = "dxc6").contains("por"))
        assertTrue(ChessMoveSpeechFormatter.formatSpokenMove(capBoard, dxc6, GameStatus.Ongoing(false), sanHint = "dxc6").contains("por"))

        // Captura al paso SÍ dice «por»
        val epBoard = ChessBoard.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1").getOrThrow()
        val epMove = epBoard.legalMoves().first { it.isEnPassant }
        assertTrue(ChessMoveSpeechFormatter.formatNaturalMovePhrase(epBoard, epMove).contains("por"))

        // Jugada en e7 sin captura vs con captura
        val e7Board = ChessBoard.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1").getOrThrow()
        val quietMove = e7Board.legalMoves().first { it.toUci() == "e2e4" }
        assertFalse(ChessMoveSpeechFormatter.formatNaturalMovePhrase(e7Board, quietMove, sanHint = "e4").contains("por"))
        assertTrue(ChessMoveSpeechFormatter.formatNaturalMovePhrase(e7Board, quietMove, sanHint = "gxe7").contains("por"))
    }

    @Test
    fun `clearing failure reports never touches VoiceCalibrationProfile`() {
        val dir = createTempDirectory("aut12r_isolation").toFile()
        try {
            val failFile = File(dir, "voice_failures_v1.tsv")
            val calFile = File(dir, "voice_calibration_profile_v1.tsv")

            val calStore = FileVoiceCalibrationProfileStore(calFile)
            val profile = VoiceCalibrationProfile.buildFromObservations(
                listOf(
                    CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.55f)), -38f),
                    CalibrationSampleObservation("ge", listOf(AsrHypothesis("ce", 0.50f)), -39f)
                )
            )
            calStore.save(profile)
            assertTrue(calFile.exists())

            val failLog = VoiceFailureReportLog(storageFile = failFile, maxSessions = 100, persistAsync = false)
            failLog.startNewSession()
            failLog.recordInCurrentSession(
                kind = VoiceFailureKind.REPEAT,
                modality = "A ciegas",
                screenState = "Apagada",
                fen = ChessBoard.initial().toFen(),
                rawText = "x",
                normalizedText = "x",
                nBestSummary = "\"x\"=0.20",
                rejectionReason = "OOV"
            )
            assertEquals(1, failLog.count.value)

            failLog.clear()
            assertEquals(0, failLog.count.value)
            assertTrue("El archivo de calibración debe seguir intacto tras clear()", calFile.exists())
            val loadedProfile = calStore.load()
            assertTrue(loadedProfile.isCalibrated)
            assertEquals("ge", loadedProfile.resolveConfusableFileAlias("ce"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `listen ready earcon guard suppresses ASR for 190ms and resumes cleanly`() {
        var nowMs = 5_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 280L, nowMsProvider = { nowMs })
        coord.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        coord.updateTurnState(userTurn = true)
        coord.onSoundEffectPlayed(120L)
        assertTrue(coord.isSoundEffectGuardActive())
        assertFalse(coord.shouldAcceptAsrHypothesis())
        nowMs += 189L
        assertTrue(coord.isSoundEffectGuardActive())
        nowMs += 1L
        assertFalse(coord.isSoundEffectGuardActive())
        assertTrue(coord.shouldAcceptAsrHypothesis())
    }
}
