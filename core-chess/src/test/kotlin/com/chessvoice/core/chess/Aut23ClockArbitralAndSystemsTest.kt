package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut23ClockArbitralAndSystemsTest {

    @Test
    fun final10sCountdownFlagLockAndArbiterPauseWorkProperly() {
        var clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "3+0" }).startIfReady(nowMs = 1_000L)

        // 11 s restantes: aviso de 30 s activo, pero aún NO últimos 10 s
        clock = clock.tick(nowMs = 170_000L)
        assertEquals(11_000L, clock.whiteRemainingMs)
        assertTrue(clock.isInMainTimeWarning(ClockSide.WHITE))
        assertFalse(clock.isInFinalCountdown(ClockSide.WHITE))

        // 10 s restantes: aviso reforzado de últimos 10 s
        clock = clock.tick(nowMs = 171_000L)
        assertEquals(10_000L, clock.whiteRemainingMs)
        assertTrue(clock.isInFinalCountdown(ClockSide.WHITE))

        // Pausa arbitral distinta de RESET: congela el tiempo y bloquea taps y pausa normal
        clock = clock.toggleArbiterPause(nowMs = 171_000L)
        assertTrue(clock.arbiterPaused)
        assertEquals(1, clock.arbiterPauseCount)
        assertEquals(ClockPhase.PAUSED, clock.phase)
        assertEquals(clock, clock.togglePause(nowMs = 180_000L))
        assertEquals(clock, clock.tapSide(ClockSide.WHITE, nowMs = 180_000L))
        assertEquals(10_000L, clock.tick(nowMs = 250_000L).whiteRemainingMs)

        // Reanudar árbitro mantiene 10 s exactos y turnos intactos
        clock = clock.toggleArbiterPause(nowMs = 250_000L)
        assertFalse(clock.arbiterPaused)
        assertEquals(ClockPhase.RUNNING, clock.phase)
        assertEquals(10_000L, clock.whiteRemainingMs)

        // Bandera en 0 ms -> bloqueo total hasta RESET
        clock = clock.tick(nowMs = 260_000L)
        assertTrue(clock.isFlagLocked)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(ClockSide.WHITE, clock.flaggedSide)
        assertEquals(clock, clock.tapSide(ClockSide.WHITE, nowMs = 261_000L))
        assertEquals(clock, clock.togglePause(nowMs = 261_000L))
        assertEquals(clock, clock.toggleArbiterPause(nowMs = 261_000L))

        val reset = clock.reset()
        assertFalse(reset.isFlagLocked)
        assertFalse(reset.arbiterPaused)
        assertNull(reset.flaggedSide)
        assertEquals(ClockPhase.READY, reset.phase)
    }

    @Test
    fun additionalClockSystemsBaseTransitionsWorkWithoutBreakingCoreModes() {
        // 1. Bronstein: reembolsa solo el tiempo realmente usado hasta bronsteinDelayMs (5 s)
        var br = ExtendedClockSystemState(
            system = ClockTimeSystem.BRONSTEIN,
            whiteMs = 60_000L,
            blackMs = 60_000L,
            phase = ClockPhase.RUNNING
        ).tick(3_000L).completeMove()
        assertEquals(60_000L, br.whiteMs)
        assertEquals(ClockSide.BLACK, br.activeSide)
        br = br.tick(8_000L).completeMove()
        assertEquals(57_000L, br.blackMs)

        // 2. Byo-yomi: al agotarse un periodo consume 1 vida y reinicia periodo
        var byo = ExtendedClockSystemState(
            system = ClockTimeSystem.BYO_YOMI,
            whiteMs = 10_000L,
            blackMs = 10_000L,
            phase = ClockPhase.RUNNING,
            config = ExtendedClockSystemConfig(byoYomiPeriodMs = 30_000L, byoYomiPeriods = 2)
        ).tick(12_000L)
        assertEquals(1, byo.whiteByoYomiPeriodsLeft)
        assertEquals(30_000L, byo.whiteMs)
        byo = byo.tick(35_000L).tick(35_000L)
        assertEquals(ClockPhase.FLAGGED, byo.phase)
        assertEquals(ClockSide.WHITE, byo.flaggedSide)

        // 3. Canadian: al completar el cupo de jugadas renueva el bloque
        val can = ExtendedClockSystemState(
            system = ClockTimeSystem.CANADIAN,
            whiteMs = 12_000L,
            blackMs = 60_000L,
            phase = ClockPhase.RUNNING,
            config = ExtendedClockSystemConfig(canadianPeriodMs = 120_000L, canadianMovesPerPeriod = 2),
            whitePeriodMovesRemaining = 1
        ).completeMove()
        assertEquals(120_000L, can.whiteMs)
        assertEquals(2, can.whitePeriodMovesRemaining)

        // 4. Hourglass: el tiempo perdido por Blancas pasa a Negras
        val hg = ExtendedClockSystemState(
            system = ClockTimeSystem.HOURGLASS,
            whiteMs = 60_000L,
            blackMs = 60_000L,
            phase = ClockPhase.RUNNING
        ).tick(7_000L)
        assertEquals(53_000L, hg.whiteMs)
        assertEquals(67_000L, hg.blackMs)

        // 5. Additional time: añade bono una única vez al cumplir el umbral de jugadas
        val add = ExtendedClockSystemState(
            system = ClockTimeSystem.ADDITIONAL_TIME,
            whiteMs = 30_000L,
            blackMs = 30_000L,
            phase = ClockPhase.RUNNING,
            config = ExtendedClockSystemConfig(additionalTimeAfterMoves = 2, additionalTimeBonusMs = 60_000L),
            whiteTotalMoves = 1
        ).completeMove()
        assertEquals(90_000L, add.whiteMs)
        assertTrue(add.whiteAdditionalGranted)
    }
}
