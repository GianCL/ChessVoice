package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut23MesaYAnalisisTest {

    @Test
    fun twoPlayerDisambiguationReturnsCandidatesWithoutAdvancingClock() {
        val fen = "4k3/8/8/8/8/2N3N1/8/4K3 w - - 0 1"
        val state = TwoPlayerMatchState(initialFen = fen, clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "5+3" }).startIfReady(nowMs = 1_000L)

        val out = TwoPlayerMatchEngine.applyMoveInput(state, clock, "Ce2", nowMs = 3_000L)
        assertTrue("Expected DisambiguationRequired but got $out", out is TwoPlayerApplyOutcome.DisambiguationRequired)
        out as TwoPlayerApplyOutcome.DisambiguationRequired
        assertEquals(2, out.candidates.size)

        val resolved = TwoPlayerMatchEngine.applyResolvedMove(state, clock, state.currentBoard, out.candidates.first(), nowMs = 4_000L)
        assertTrue(resolved is TwoPlayerApplyOutcome.Applied)
        resolved as TwoPlayerApplyOutcome.Applied
        assertTrue(resolved.clockSwitched)
    }

    @Test
    fun intermediateMoveEditPreservesValidSuffixAndProtectsHistoryOnInvalidEdit() {
        var clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        var state = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)
        listOf("e4", "e5", "Nf3", "Nc6").forEachIndexed { idx, san ->
            val r = TwoPlayerMatchEngine.applyMoveInput(state, clock, san, (idx + 1) * 1_000L) as TwoPlayerApplyOutcome.Applied
            state = r.state
            clock = r.clock
        }

        // Editar ply 1 (e4 -> d4) invalida la respuesta? No, 1...e5 sigue legal; 2. Nf3 y 2...Nc6 también.
        val edited = TwoPlayerMatchEngine.replaceMoveAt(state, clock, ply = 1, newRawInput = "d4", nowMs = 9_000L)
        assertTrue("Expected valid intermediate edit, got $edited", edited is TwoPlayerApplyOutcome.Applied)
        edited as TwoPlayerApplyOutcome.Applied
        assertEquals(4, edited.state.moves.size)
        assertEquals(listOf("d4", "e5", "Nf3", "Nc6"), edited.state.moves.map { it.san })
        assertFalse(edited.clockSwitched)

        // Editar ply 1 a "a3" también deja legales e5/Nf3/Nc6; pero editar ply 3 (Nf3) a "Bc4" invalida? No.
        // Editar ply 1 a "e3" dejando 1...e5 2. Nf3 2...Nc6 legal; probar conflicto real con e4->f3 y verificar conservación.
        val beforeConflict = TwoPlayerMatchState(
            moves = (TwoPlayerMatchEngine.applyMoveInput(TwoPlayerMatchState(), clock, "e4", 1L) as TwoPlayerApplyOutcome.Applied).state.moves
        )
        val afterD5 = TwoPlayerMatchEngine.applyMoveInput(beforeConflict, clock, "d5", 2L) as TwoPlayerApplyOutcome.Applied
        val afterExd5 = TwoPlayerMatchEngine.applyMoveInput(afterD5.state, clock, "exd5", 3L) as TwoPlayerApplyOutcome.Applied
        val conflict = TwoPlayerMatchEngine.replaceMoveAt(afterExd5.state, clock, ply = 1, newRawInput = "a3", nowMs = 4L)
        assertTrue(conflict is TwoPlayerApplyOutcome.Illegal)
        assertEquals(3, afterExd5.state.moves.size)

        // Marcado y nota de jugada + cabeceras PGN + sensibilidad de ruido
        val flagged = TwoPlayerMatchEngine.toggleMoveFlag(edited.state, ply = 2, note = "Revisar variante")
        assertEquals(1, flagged.flaggedMoveCount)
        assertEquals("Revisar variante", flagged.moves[1].note)

        val headers = TwoPlayerMatchEngine.updateHeaders(
            flagged,
            whiteName = "Mateo",
            blackName = "Sofía",
            eventName = "Torneo escolar"
        )
        val pgn = TwoPlayerMatchEngine.exportPgn(headers, "10+0", dateStr = "2026.12.24")
        assertTrue(pgn.contains("""[Event "Torneo escolar"]"""))
        assertTrue(pgn.contains("""[White "Mateo"]"""))
        assertTrue(pgn.contains("""[Black "Sofía"]"""))

        assertFalse(TableVoiceSensitivity.NOISY.acceptsTranscript("eh"))
        assertFalse(TableVoiceSensitivity.NOISY.acceptsTranscript("a"))
        assertTrue(TableVoiceSensitivity.NOISY.acceptsTranscript("caballo efe tres"))
    }

    @Test
    fun blindfoldCleanStreakAndFirstIllegalEventWorkProperly() {
        var session = BlindfoldSessionState(timeControlLabel = "10+0", maxIllegalMoves = 3)
        session = session.onLegalMoveConfirmed(totalMoves = 2)
        session = session.onIllegalMove("Cf9", plyAtOccurrence = 2)
        session = session.onIllegalMove("Re5", plyAtOccurrence = 4)
        val firstErr = session.firstIllegalEvent
        assertNotNull(firstErr)
        assertEquals(2, firstErr!!.ply)
        assertEquals(2, firstErr.moveNumber)
        assertEquals("Cf9", firstErr.reasonLabel)
        assertEquals(2, session.toRecord(1000L).firstIllegalPly)

        val r1 = BlindfoldRecord("10+0", BlindfoldOutcome.WIN.name, 20, 0, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 100L)
        val r2 = BlindfoldRecord("10+0", BlindfoldOutcome.LOSS.name, 30, 1, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 200L)
        val r3 = BlindfoldRecord("10+0", BlindfoldOutcome.WIN.name, 22, 0, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 300L)
        val r4 = BlindfoldRecord("10+0", BlindfoldOutcome.DRAW.name, 40, 0, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 400L)
        val rAssisted = BlindfoldRecord("10+0", BlindfoldOutcome.WIN.name, 10, 0, 3, true, BlindfoldVisibilityMode.PEEK_LIMITED.name, 1, 500L)

        val lb = BlindfoldLeaderboard()
            .addRecord(r1)
            .addRecord(r2)
            .addRecord(r3)
            .addRecord(r4)
            .addRecord(rAssisted)

        assertTrue(r3.isCleanRun)
        assertFalse(r2.isCleanRun)
        assertFalse(rAssisted.isCleanRun)
        assertEquals(2, lb.currentCleanStreak("10+0"))
        assertEquals(2, lb.bestCleanStreak("10+0"))
        assertEquals("Racha limpia (2)", lb.cleanBadgeLabel("10+0"))
    }

    @Test
    fun pgnGameSummaryDetectsOpeningStatsEndgameAndShareText() {
        val pgn = """
            [Event "Copa Mesa"]
            [White "Ana"]
            [Black "Luis"]
            [Result "1-0"]

            1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 1-0
        """.trimIndent()
        val ucis = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")
        val summary = PgnGameSummaryBuilder.fromPgnAndMoves(
            title = "Ana vs Luis",
            pgn = pgn,
            uciMoves = ucis
        )
        assertEquals("C53", summary.ecoCode)
        assertEquals("Apertura Italiana (Giuoco Piano)", summary.openingName)
        assertEquals(3, summary.fullMoveCount)
        assertEquals(6, summary.plyCount)
        assertEquals("Apertura", summary.phaseOrEndgameLabel)
        assertEquals("1-0", summary.resultLabel)

        val share = summary.formatShareText()
        assertTrue(share.contains("C53 · Apertura Italiana"))
        assertTrue(share.contains("1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 1-0"))

        val rookEndgame = PgnGameSummaryBuilder.fromPgnAndMoves(
            title = "Final Torres",
            pgn = """[Result "1/2-1/2"]""",
            initialFen = "8/5pk1/8/8/8/5K2/2R5/4r3 w - - 0 1",
            uciMoves = listOf("c2c7")
        )
        assertEquals("Final de torres", rookEndgame.phaseOrEndgameLabel)
    }
}
