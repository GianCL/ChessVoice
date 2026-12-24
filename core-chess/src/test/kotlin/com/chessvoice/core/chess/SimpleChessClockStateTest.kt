package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleChessClockStateTest {

    @Test
    fun presetsAndTimeSystemsMatchParitySpec() {
        assertEquals(
            listOf("3+0", "3+2", "5+0", "5+3", "10+0", "15+10"),
            ClockPreset.ALL.map { it.label }
        )
        assertTrue(ClockTimeSystem.SUDDEN_DEATH.implemented)
        assertTrue(ClockTimeSystem.FISCHER.implemented)
        assertFalse(ClockTimeSystem.BYO_YOMI.implemented)
        assertFalse(ClockTimeSystem.CANADIAN.implemented)
        assertFalse(ClockTimeSystem.HOURGLASS.implemented)
        assertFalse(ClockTimeSystem.BRONSTEIN.implemented)
        assertFalse(ClockTimeSystem.ADDITIONAL_TIME.implemented)

        // Formato visual estilo 7 segmentos (9:51 / 10:00)
        assertEquals("9:51", ChessClockState.formatRemainingMs(9 * 60_000L + 51_000L))
        assertEquals("10:00", ChessClockState.formatRemainingMs(10 * 60_000L))
        assertEquals("0:00", ChessClockState.formatRemainingMs(0L))
    }

    @Test
    fun allowClicksEverywhereAndFischerVsSuddenDeathWorkProperly() {
        val fischerPreset = ClockPreset.ALL.first { it.id == "3+2" }
        var clock = ChessClockState(
            preset = fischerPreset,
            settings = ClockSettings(timeSystem = ClockTimeSystem.FISCHER, allowClicksEverywhere = false)
        )
        // Primer toque blancas -> turno negras
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 1_000L)
        assertEquals(ClockSide.BLACK, clock.activeSide)

        // Con allowClicksEverywhere = false, tocar BLANCAS no cambia el turno de NEGRAS
        assertEquals(clock, clock.tapSide(ClockSide.WHITE, nowMs = 2_000L))

        // Tocar NEGRAS tras 5 s -> pierde 5 s, gana +2 s incremento Fischer
        clock = clock.tapSide(ClockSide.BLACK, nowMs = 6_000L)
        assertEquals(ClockSide.WHITE, clock.activeSide)
        assertEquals(180_000L - 5_000L + 2_000L, clock.blackRemainingMs)
        assertEquals(1, clock.blackMoves)

        // Con allowClicksEverywhere = true, tocar NEGRAS sí cierra el turno de BLANCAS
        clock = clock.updateSettings { it.copy(allowClicksEverywhere = true) }
        clock = clock.tapSide(ClockSide.BLACK, nowMs = 8_000L)
        assertEquals(ClockSide.BLACK, clock.activeSide)
        assertEquals(180_000L - 2_000L + 2_000L, clock.whiteRemainingMs)
        assertEquals(1, clock.whiteMoves)

        // En Sudden death el incremento efectivo siempre es 0 ms
        val sd = clock.selectTimeSystem(ClockTimeSystem.SUDDEN_DEATH)
        assertEquals(0L, sd.effectiveIncrementMs)
    }

    @Test
    fun mainTimeWarningAt30sFlagAtZeroAndPauseResumeWork() {
        val preset = ClockPreset.ALL.first { it.id == "3+0" }
        var clock = ChessClockState(preset = preset).startIfReady(nowMs = 1_000L)
        assertEquals(ClockPhase.RUNNING, clock.phase)
        assertEquals(ClockSide.WHITE, clock.activeSide)
        assertFalse(clock.isInMainTimeWarning(ClockSide.WHITE))

        // A los 30 s restantes se activa el aviso de tiempo principal
        clock = clock.tick(nowMs = 151_000L)
        assertEquals(30_000L, clock.whiteRemainingMs)
        assertTrue(clock.isInMainTimeWarning(ClockSide.WHITE))

        // Pausa y reanudación en ciclo de vida sin descontar tiempo pausado
        clock = clock.pauseOnLifecycle(nowMs = 151_000L)
        assertEquals(ClockPhase.PAUSED, clock.phase)
        clock = clock.tick(nowMs = 400_000L)
        assertEquals(30_000L, clock.whiteRemainingMs)
        clock = clock.togglePause(nowMs = 400_000L)
        assertEquals(ClockPhase.RUNNING, clock.phase)

        // Bandera exactamente en 0 ms
        clock = clock.tick(nowMs = 430_000L)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(ClockSide.WHITE, clock.flaggedSide)
        assertEquals(0L, clock.whiteRemainingMs)

        // Steppers - / +
        val adjusted = clock.reset().adjustMainMinutes(2).adjustIncrementSeconds(5)
        assertEquals(5 * 60_000L, adjusted.preset.baseMs)
        assertEquals(5_000L, adjusted.preset.incrementMs)
        assertEquals(ClockTimeSystem.FISCHER, adjusted.settings.timeSystem)
        assertNull(adjusted.flaggedSide)
    }
}
