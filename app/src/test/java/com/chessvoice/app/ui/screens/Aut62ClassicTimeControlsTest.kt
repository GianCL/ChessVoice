package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.data.ChallengeModeProposal
import com.chessvoice.core.data.TimeControlMode
import com.chessvoice.core.data.TimeControlPreset
import com.chessvoice.core.data.TwoPlayerInputMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut62ClassicTimeControlsTest {

    @After
    fun tearDown() {
        LiveMirrorSessionConfigState.selectedTimeControl = TimeControlPreset.DEFAULT
        LiveMirrorSessionConfigState.challengeModeProposal = ChallengeModeProposal()
    }

    @Test
    fun `only real time and unlimited modes exist without correspondence`() {
        val modes = TimeControlMode.entries
        assertEquals(2, modes.size)
        assertEquals(listOf(TimeControlMode.REAL_TIME, TimeControlMode.UNLIMITED), modes)
        assertTrue(modes.none { it.labelEs.contains("Correspond", ignoreCase = true) })
        assertTrue(modes.none { it.name.contains("CORRESPOND", ignoreCase = true) })
    }

    @Test
    fun `exact 2x5 classic presets and millisecond math`() {
        assertEquals(listOf("1+0", "2+1", "3+0", "3+2", "5+0"), TimeControlPreset.CLASSIC_ROW_1.map { it.labelEs })
        assertEquals(listOf("5+3", "10+0", "10+5", "15+10", "30+0"), TimeControlPreset.CLASSIC_ROW_2.map { it.labelEs })
        assertEquals(10, TimeControlPreset.CLASSIC_ALL.size)

        val fifteenTen = TimeControlPreset(15, 10)
        assertEquals(15 * 60_000L, fifteenTen.baseMs)
        assertEquals(10_000L, fifteenTen.incrementMs)
        assertEquals("15+10", fifteenTen.labelEs)
        assertEquals(TimeControlMode.REAL_TIME, fifteenTen.mode)

        // Clamping seguro para sliders (1..60 min, 0..30 seg)
        val clamped = TimeControlPreset(99, -5)
        assertEquals(60, clamped.safeMinutes)
        assertEquals(0, clamped.safeIncrementSeconds)
        assertEquals(60 * 60_000L, clamped.baseMs)
        assertEquals(0L, clamped.incrementMs)
        assertEquals("60+0", clamped.labelEs)

        val baseClock = ChessClockState()
        val applied = fifteenTen.applyToClock(baseClock)
        assertEquals(15 * 60_000L, applied.whiteRemainingMs)
        assertEquals(15 * 60_000L, applied.blackRemainingMs)
        assertEquals(10_000L, applied.preset.incrementMs)
        assertEquals(ClockPhase.READY, applied.phase)
    }

    @Test
    fun `unlimited mode disables clock base and increment cleanly`() {
        val unl = TimeControlPreset.UNLIMITED
        assertTrue(unl.isUnlimited)
        assertEquals(TimeControlMode.UNLIMITED, unl.mode)
        assertEquals("Ilimitado", unl.labelEs)
        assertEquals(0L, unl.baseMs)
        assertEquals(0L, unl.incrementMs)

        val applied = unl.applyToClock(ChessClockState())
        assertEquals(0L, applied.whiteRemainingMs)
        assertEquals(0L, applied.blackRemainingMs)
        assertEquals("Ilimitado", applied.preset.label)
    }

    @Test
    fun `challenge and reset payloads sync time control and preserve legacy 4-part decode`() {
        val customTc = TimeControlPreset(3, 2)
        val proposal = ChallengeModeProposal(
            inputMode = TwoPlayerInputMode.VOICE,
            blindfoldEnabled = true,
            officialTournament = true,
            epoch = 4L,
            timeControl = customTc
        )
        val encoded = proposal.encode()
        val decoded = ChallengeModeProposal.decode(encoded)
        assertNotNull(decoded)
        assertEquals(TwoPlayerInputMode.VOICE, decoded!!.inputMode)
        assertTrue(decoded.blindfoldEnabled)
        assertTrue(decoded.officialTournament)
        assertEquals(4L, decoded.epoch)
        assertEquals(customTc, decoded.timeControl)
        assertTrue(decoded.labelEs.contains("3+2"))

        // Compatibilidad con formato previo de 4 partes (AUT-60)
        val legacy = ChallengeModeProposal.decode("MODE:SCORE_BOARD|0|1|2")
        assertNotNull(legacy)
        assertEquals(TimeControlPreset.DEFAULT, legacy!!.timeControl)

        // Round-trip de RESET payload (TC:...)
        val resetEnc = TimeControlPreset.UNLIMITED.encode()
        assertEquals(TimeControlPreset.UNLIMITED, TimeControlPreset.decode(resetEnc))
        val rtEnc = TimeControlPreset(5, 3).encode()
        assertEquals(TimeControlPreset(5, 3), TimeControlPreset.decode(rtEnc))
    }

    @Test
    fun `active match lock prevents hot switching time control in offline and online`() {
        assertTrue(LiveMirrorSessionConfigState.selectTimeControl(TimeControlPreset(3, 2), isLocked = false))
        assertEquals(TimeControlPreset(3, 2), LiveMirrorSessionConfigState.selectedTimeControl)
        assertEquals(TimeControlPreset(3, 2), LiveMirrorSessionConfigState.currentChallengeProposal().timeControl)

        // Bloqueado mientras moves.isNotEmpty() && !isFinished
        assertFalse(LiveMirrorSessionConfigState.selectTimeControl(TimeControlPreset(30, 0), isLocked = true))
        assertEquals(TimeControlPreset(3, 2), LiveMirrorSessionConfigState.selectedTimeControl)
    }

    @Test
    fun `clock pauses cleanly on game finish without losing remaining time`() {
        val ready = TimeControlPreset(10, 0).applyToClock(ChessClockState())
        assertEquals(ClockPhase.READY, ready.pauseOnLifecycle(1_000L).phase)

        val running = ready.tapSide(com.chessvoice.core.chess.ClockSide.WHITE, 1_000L)
        assertEquals(ClockPhase.RUNNING, running.phase)

        val ticked = running.tick(4_500L)
        val pausedOnFinish = ticked.pauseOnLifecycle(4_500L)
        assertEquals(ClockPhase.PAUSED, pausedOnFinish.phase)
        assertEquals(ticked.blackRemainingMs, pausedOnFinish.blackRemainingMs)
        assertEquals(ticked.whiteRemainingMs, pausedOnFinish.whiteRemainingMs)

        // Idempotente si ya está pausado
        assertEquals(pausedOnFinish, pausedOnFinish.pauseOnLifecycle(9_000L))
    }
}
