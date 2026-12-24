package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut21BlindfoldModeTest {

    @Test
    fun illegalLimitClosesGameAtThreeAndSupportsFiveOption() {
        var s = BlindfoldSessionState(timeControlLabel = "5+3", maxIllegalMoves = 3)
        assertFalse(s.finished)
        s = s.onIllegalMove("Cf9").onIllegalMove("e9")
        assertEquals(2, s.illegalMovesCount)
        assertFalse(s.finished)

        s = s.onIllegalMove("Re5")
        assertEquals(3, s.illegalMovesCount)
        assertTrue(s.finished)
        assertEquals(BlindfoldOutcome.MAX_ILLEGALS, s.outcome)
        assertEquals(listOf("Cf9", "e9", "Re5"), s.illegalMoveHistory)

        // Opción de 5 ilegales
        var s5 = BlindfoldSessionState().selectMaxIllegalMoves(5)
        repeat(4) { s5 = s5.onIllegalMove("err$it") }
        assertFalse(s5.finished)
        s5 = s5.onIllegalMove("err4")
        assertTrue(s5.finished)
        assertEquals(5, s5.illegalMovesCount)
    }

    @Test
    fun assistedRunIsExcludedFromMainTopAndVisibilityRulesApply() {
        // HIDDEN no permite ver posición
        val hidden = BlindfoldSessionState(visibilityMode = BlindfoldVisibilityMode.HIDDEN)
        assertFalse(hidden.canPeekNow())
        val afterHiddenPeek = hidden.requestPeek(isScoredRun = true)
        assertFalse(afterHiddenPeek.boardCurrentlyVisible)
        assertFalse(afterHiddenPeek.assistedRun)

        // PEEK_LIMITED marca assistedRun en partida puntuada y respeta cupo
        var peek = BlindfoldSessionState(visibilityMode = BlindfoldVisibilityMode.PEEK_LIMITED, maxPeeks = 1)
        peek = peek.requestPeek(isScoredRun = true)
        assertTrue(peek.boardCurrentlyVisible)
        assertTrue(peek.assistedRun)
        assertEquals(0, peek.peeksRemaining)
        peek = peek.hideBoard()
        assertFalse(peek.canPeekNow())

        // EVERY_N_MOVES siempre es práctica asistida
        val practice = BlindfoldSessionState().selectVisibilityMode(BlindfoldVisibilityMode.EVERY_N_MOVES)
        assertTrue(practice.assistedRun)

        val scoredRec = BlindfoldRecord("10+0", BlindfoldOutcome.WIN.name, 24, 0, 3, assistedRun = false, BlindfoldVisibilityMode.HIDDEN.name, 0, 100L)
        val assistedRec = BlindfoldRecord("10+0", BlindfoldOutcome.WIN.name, 40, 0, 3, assistedRun = true, BlindfoldVisibilityMode.PEEK_LIMITED.name, 1, 50L)

        val lb = BlindfoldLeaderboard().addRecord(assistedRec).addRecord(scoredRec)
        val mainTop = lb.topEntries(timeControlLabel = "10+0", includeAssisted = false)
        assertEquals(1, mainTop.size)
        assertFalse(mainTop.first().assistedRun)

        val withAssisted = lb.topEntries(timeControlLabel = "10+0", includeAssisted = true)
        assertEquals(2, withAssisted.size)
        assertEquals("Asistida", withAssisted.first().displayTagEs)
    }

    @Test
    fun rankingOrderAndAtomicStoreRoundTripWorkProperly() {
        val win0 = BlindfoldRecord("15+10", BlindfoldOutcome.WIN.name, 25, 0, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 200L)
        val win1 = BlindfoldRecord("15+10", BlindfoldOutcome.WIN.name, 40, 1, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 100L)
        val draw0 = BlindfoldRecord("15+10", BlindfoldOutcome.DRAW.name, 50, 0, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 50L)
        val maxIll = BlindfoldRecord("15+10", BlindfoldOutcome.MAX_ILLEGALS.name, 18, 3, 3, false, BlindfoldVisibilityMode.HIDDEN.name, 0, 30L)

        val lb = BlindfoldLeaderboard()
            .addRecord(maxIll)
            .addRecord(draw0)
            .addRecord(win1)
            .addRecord(win0)

        assertEquals(listOf(win0, win1, draw0, maxIll), lb.topEntries("15+10", includeAssisted = false))

        val tmp = File.createTempFile("blindfold_lb_", ".json")
        try {
            tmp.delete()
            val store = FileBlindfoldLeaderboardStore(tmp)
            store.save(lb)
            val loaded = store.load()
            assertEquals(4, loaded.entries.size)
            assertEquals(win0, loaded.topEntries("15+10").first())
        } finally {
            tmp.delete()
        }
    }
}
