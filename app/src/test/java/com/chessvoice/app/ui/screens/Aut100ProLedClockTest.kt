package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ClockVibrationLevel
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.ProLedClockPrefsCodec
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState
import com.chessvoice.core.data.TimeControlPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut100ProLedClockTest {

    @Test
    fun simpleDelayConsumesDelayBeforeBaseAndResetsOnTurnSwitch() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.SIMPLE_DELAY,
            whiteConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 5_000L),
            blackConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 5_000L)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(nowMs = 1_000L)
        assertEquals(5_000L, clock.delayRemainingMs(ClockSide.WHITE))
        assertEquals(1.0f, clock.delayProgressFraction(ClockSide.WHITE), 0.001f)

        // Tras 3 s: sigue dentro del retardo, base intacta (60 s)
        clock = clock.tick(nowMs = 4_000L)
        assertEquals(60_000L, clock.whiteRemainingMs)
        assertEquals(2_000L, clock.delayRemainingMs(ClockSide.WHITE))
        assertEquals(0.4f, clock.delayProgressFraction(ClockSide.WHITE), 0.01f)

        // Tras 4 s más (total 7 s): consume 2 s de retardo y descuenta 2 s de base
        clock = clock.tick(nowMs = 8_000L)
        assertEquals(58_000L, clock.whiteRemainingMs)
        assertEquals(0L, clock.delayRemainingMs(ClockSide.WHITE))

        // Al pulsar Blancas -> turno Negras con retardo fresco de 5 s
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 8_000L)
        assertEquals(ClockSide.BLACK, clock.activeSide)
        assertEquals(5_000L, clock.delayRemainingMs(ClockSide.BLACK))
        assertEquals(1, clock.whiteMoves)
    }

    @Test
    fun bronsteinRefundsOnlyTimeSpentUpToDelayCap() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.BRONSTEIN,
            whiteConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 5_000L),
            blackConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 5_000L)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(nowMs = 0L)

        // Blancas gasta 3 s (< 5 s): reembolsa exactamente 3 s (nunca supera 60 s)
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 3_000L)
        assertEquals(60_000L, clock.whiteRemainingMs)
        assertEquals(ClockSide.BLACK, clock.activeSide)

        // Negras gasta 9 s (> 5 s): reembolsa máximo 5 s -> pierde neto 4 s (56 s)
        clock = clock.tapSide(ClockSide.BLACK, nowMs = 12_000L)
        assertEquals(56_000L, clock.blackRemainingMs)
        assertEquals(ClockSide.WHITE, clock.activeSide)
    }

    @Test
    fun byoYomiConsumesPeriodsAndFlagsOnlyAfterFinalPeriod() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.BYO_YOMI,
            whiteConfig = ClockSideConfig(baseMs = 10_000L, byoYomiPeriodMs = 30_000L, byoYomiPeriods = 2),
            blackConfig = ClockSideConfig(baseMs = 10_000L, byoYomiPeriodMs = 30_000L, byoYomiPeriods = 2)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(nowMs = 0L)
        assertFalse(clock.isInByoYomi(ClockSide.WHITE))
        assertEquals(2, clock.periodsLeft(ClockSide.WHITE))

        // Agota los 10 s base y entra al período 1 de 2 (quedan 28 s del período)
        clock = clock.tick(nowMs = 12_000L)
        assertTrue(clock.isInByoYomi(ClockSide.WHITE))
        assertEquals(2, clock.periodsLeft(ClockSide.WHITE))
        assertEquals(28_000L, clock.whiteRemainingMs)

        // Jugar dentro del período reinicia el período a 30 s sin perder períodos
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 12_000L)
        assertEquals(30_000L, clock.whiteRemainingMs)
        assertEquals(2, clock.periodsLeft(ClockSide.WHITE))

        // Volver a Blancas y agotar período 1 -> queda 1 período
        clock = clock.tapSide(ClockSide.BLACK, nowMs = 13_000L)
        clock = clock.tick(nowMs = 43_000L)
        assertEquals(1, clock.periodsLeft(ClockSide.WHITE))
        assertEquals(30_000L, clock.whiteRemainingMs)
        assertEquals(ClockPhase.RUNNING, clock.phase)

        // Agotar el último período -> bandera bloqueada
        clock = clock.tick(nowMs = 73_000L)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(ClockSide.WHITE, clock.flaggedSide)
        assertEquals(0L, clock.whiteRemainingMs)
        assertTrue(clock.isFlagLocked)
    }

    @Test
    fun hourglassTransfersExactTimeBetweenSides() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.HOURGLASS,
            whiteConfig = ClockSideConfig(baseMs = 60_000L),
            blackConfig = ClockSideConfig(baseMs = 60_000L)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(nowMs = 0L)
        clock = clock.tick(nowMs = 12_500L)
        assertEquals(47_500L, clock.whiteRemainingMs)
        assertEquals(72_500L, clock.blackRemainingMs)
        assertEquals(120_000L, clock.whiteRemainingMs + clock.blackRemainingMs)

        // Al cambiar turno y gastar tiempo Negras, se devuelve a Blancas
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 12_500L)
        clock = clock.tick(nowMs = 20_000L)
        assertEquals(55_000L, clock.whiteRemainingMs)
        assertEquals(65_000L, clock.blackRemainingMs)
    }

    @Test
    fun asymmetricTimesAndArbitralAdjustmentRespectStateGuards() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.FISCHER,
            asymmetric = true,
            whiteConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 0L),
            blackConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L)
        )
        var clock = ProLedClockState.fromSettings(settings)
        assertEquals(60_000L, clock.whiteRemainingMs)
        assertEquals(300_000L, clock.blackRemainingMs)
        assertTrue(clock.ruleLabelFor(ClockSide.WHITE).contains("Asim."))

        // En READY sí se permite ajuste arbitral
        clock = clock.adjustTime(ClockSide.WHITE, 10_000L)
        assertEquals(70_000L, clock.whiteRemainingMs)

        // En RUNNING está bloqueado
        clock = clock.startIfReady(nowMs = 0L)
        assertFalse(clock.canAdjustArbitral)
        assertEquals(70_000L, clock.adjustTime(ClockSide.WHITE, 60_000L).whiteRemainingMs)

        // En PAUSED vuelve a permitirse
        clock = clock.togglePause(nowMs = 5_000L)
        assertTrue(clock.canAdjustArbitral)
        clock = clock.adjustTime(ClockSide.WHITE, -1_000L)
        assertEquals(64_000L, clock.whiteRemainingMs)

        // No deja bajar de 1 s mediante ajuste arbitral
        assertEquals(1_000L, clock.adjustTime(ClockSide.WHITE, -999_000L).whiteRemainingMs)

        // Bandera bloquea completamente el ajuste arbitral
        clock = clock.togglePause(nowMs = 5_000L).tick(nowMs = 70_000L)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(0L, clock.adjustTime(ClockSide.WHITE, 60_000L).whiteRemainingMs)
    }

    @Test
    fun formatClockPartsTenthsUnlimitedAndCodecCompatWork() {
        // Formatos sin salto de layout
        val hms = ProLedClockState.formatClockParts(3_723_000L, showTenths = true)
        assertEquals("1:02:03", hms.mainText)
        assertNull(hms.tenthsText)
        assertTrue(hms.showsHours)

        val mmss = ProLedClockState.formatClockParts(10 * 60_000L, showTenths = true)
        assertEquals("10:00", mmss.mainText)
        assertNull(mmss.tenthsText)

        val mss = ProLedClockState.formatClockParts(9 * 60_000L + 51_000L, showTenths = true)
        assertEquals("9:51", mss.mainText)

        val tenths = ProLedClockState.formatClockParts(19_450L, showTenths = true)
        assertEquals("19", tenths.mainText)
        assertEquals("4", tenths.tenthsText)
        assertEquals("19.4", tenths.combinedText)

        val zeroTenths = ProLedClockState.formatClockParts(0L, showTenths = true)
        assertEquals("00.0", zeroTenths.combinedText)

        // shouldShowTenths solo bajo 20 s y fuera de UNLIMITED
        val base = ProLedClockState.fromSettings(
            ProLedClockSettings(
                system = ClockSystemType.FISCHER,
                whiteConfig = ClockSideConfig(baseMs = 25_000L)
            )
        ).startIfReady(nowMs = 0L)
        assertFalse(base.shouldShowTenths(ClockSide.WHITE))
        val under20 = base.tick(nowMs = 6_000L)
        assertEquals(19_000L, under20.whiteRemainingMs)
        assertTrue(under20.isLowTime(ClockSide.WHITE))
        assertTrue(under20.shouldShowTenths(ClockSide.WHITE))

        val unlimited = base.applyTimeControlPreset(TimeControlPreset.UNLIMITED).startIfReady(nowMs = 0L)
        assertFalse(unlimited.shouldShowTenths(ClockSide.WHITE))
        assertEquals(ClockPhase.RUNNING, unlimited.tick(nowMs = 999_999L).phase)

        // Round-trip JSON retrocompatible (ignora claves desconocidas)
        val original = ProLedClockSettings(
            system = ClockSystemType.BYO_YOMI,
            visualTheme = ClockVisualTheme.RETRO_GREEN,
            vibrationLevel = ClockVibrationLevel.SOFT,
            final10sBeepEnabled = true
        )
        val encoded = ProLedClockPrefsCodec.encode(original)
        val withUnknown = encoded.dropLast(1) + ""","futureField":42}"""
        assertEquals(original, ProLedClockPrefsCodec.decode(withUnknown))

        // Compatibilidad bidireccional con ChessClockState (`OtbMiniClockStrip`)
        val legacy = ChessClockState(
            preset = ClockPreset.ALL.first { it.id == "3+2" },
            settings = com.chessvoice.core.chess.ClockSettings(timeSystem = com.chessvoice.core.chess.ClockTimeSystem.FISCHER)
        ).startIfReady(nowMs = 0L).tick(nowMs = 5_000L)
        val converted = ProLedClockState.fromChessClockState(legacy)
        assertEquals(175_000L, converted.whiteRemainingMs)
        assertEquals(2_000L, converted.settings.whiteConfig.safeIncrementOrDelayMs)
        val roundTripped = converted.toChessClockState(legacy)
        assertEquals(175_000L, roundTripped.whiteRemainingMs)
        assertEquals(legacy.phase, roundTripped.phase)
    }
}
