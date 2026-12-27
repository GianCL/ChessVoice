package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.LedThemeColorResolver
import com.chessvoice.core.data.ProLedClockPrefsCodec
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut101ClockThemeAndArbiterTest {

    @Test
    fun illegalMovePenaltyAddsBonusToOpponentAndFlagsWarningAtTwoWithoutClosing() {
        var clock = ProLedClockState.fromSettings(
            ProLedClockSettings(
                system = ClockSystemType.FISCHER,
                whiteConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
                blackConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L)
            )
        ).startIfReady(nowMs = 0L).togglePause(nowMs = 10_000L)

        // 1.ª ilegal de Blancas (+2 min estándar al rival Negras)
        clock = clock.applyIllegalMovePenalty(ClockSide.WHITE, ProLedClockState.ILLEGAL_STANDARD_BONUS_MS)
        assertEquals(1, clock.whiteIllegalMoves)
        assertEquals(0, clock.blackIllegalMoves)
        assertEquals(7 * 60_000L, clock.blackRemainingMs)
        assertFalse(clock.hasReachedIllegalLimit(ClockSide.WHITE))
        assertEquals(ClockPhase.PAUSED, clock.phase)

        // 2.ª ilegal de Blancas (+1 min blitz al rival Negras) -> aviso 2/2 sin auto-cerrar
        clock = clock.applyIllegalMovePenalty(ClockSide.WHITE, ProLedClockState.ILLEGAL_BLITZ_BONUS_MS)
        assertEquals(2, clock.whiteIllegalMoves)
        assertEquals(8 * 60_000L, clock.blackRemainingMs)
        assertTrue(clock.hasReachedIllegalLimit(ClockSide.WHITE))
        assertFalse(clock.isFlagLocked)
        assertEquals(ClockPhase.PAUSED, clock.phase)

        // Reiniciar limpia contadores de ilegales
        val reset = clock.reset()
        assertEquals(0, reset.whiteIllegalMoves)
        assertEquals(0, reset.blackIllegalMoves)
    }

    @Test
    fun exactTimeMovesAndByoYomiAdjustmentsRespectStateGuards() {
        var clock = ProLedClockState.fromSettings(
            ProLedClockSettings(
                system = ClockSystemType.BYO_YOMI,
                whiteConfig = ClockSideConfig(baseMs = 5 * 60_000L, byoYomiPeriodMs = 30_000L, byoYomiPeriods = 3),
                blackConfig = ClockSideConfig(baseMs = 5 * 60_000L, byoYomiPeriodMs = 30_000L, byoYomiPeriods = 3)
            )
        )

        // READY permite editar tiempo exacto, jugadas y períodos Byo-yomi
        clock = clock.setExactTime(ClockSide.WHITE, 90_000L)
        assertEquals(90_000L, clock.whiteRemainingMs)
        clock = clock.adjustMoves(ClockSide.WHITE, 12)
        assertEquals(12, clock.whiteMoves)
        clock = clock.adjustByoYomiPeriods(ClockSide.WHITE, 2)
        assertEquals(5, clock.whitePeriodsLeft)

        // RUNNING bloquea toda edición arbitral
        clock = clock.startIfReady(nowMs = 0L)
        assertFalse(clock.canAdjustArbitral)
        assertEquals(90_000L, clock.setExactTime(ClockSide.WHITE, 300_000L).whiteRemainingMs)
        assertEquals(12, clock.adjustMoves(ClockSide.WHITE, 5).whiteMoves)
        assertEquals(5, clock.adjustByoYomiPeriods(ClockSide.WHITE, -2).whitePeriodsLeft)
        assertEquals(0, clock.applyIllegalMovePenalty(ClockSide.WHITE).whiteIllegalMoves)

        // PAUSED vuelve a permitir
        clock = clock.togglePause(nowMs = 5_000L)
        assertTrue(clock.canAdjustArbitral)
        clock = clock.setExactTime(ClockSide.BLACK, 2 * 3_600_000L)
        assertEquals(7_200_000L, clock.blackRemainingMs)
        clock = clock.adjustMoves(ClockSide.BLACK, -5)
        assertEquals(0, clock.blackMoves)
        clock = clock.adjustByoYomiPeriods(ClockSide.BLACK, -10)
        assertEquals(1, clock.blackPeriodsLeft)

        // FLAGGED bloquea toda edición arbitral
        val flagged = clock
            .setExactTime(ClockSide.WHITE, 1_000L)
            .adjustByoYomiPeriods(ClockSide.WHITE, -9)
            .togglePause(nowMs = 5_000L)
            .tick(nowMs = 50_000L)
        assertEquals(ClockPhase.FLAGGED, flagged.phase)
        assertFalse(flagged.canAdjustArbitral)
        assertEquals(flagged.whiteRemainingMs, flagged.setExactTime(ClockSide.WHITE, 60_000L).whiteRemainingMs)
        assertEquals(flagged.whiteIllegalMoves, flagged.applyIllegalMovePenalty(ClockSide.WHITE).whiteIllegalMoves)
    }

    @Test
    fun undoLastArbiterEditRevertsTimeMovesAndIllegalsExactly() {
        var clock = ProLedClockState.fromSettings(
            ProLedClockSettings(
                system = ClockSystemType.FISCHER,
                whiteConfig = ClockSideConfig(baseMs = 3 * 60_000L, incrementOrDelayMs = 2_000L),
                blackConfig = ClockSideConfig(baseMs = 3 * 60_000L, incrementOrDelayMs = 2_000L)
            )
        ).startIfReady(nowMs = 0L).togglePause(nowMs = 15_000L)

        val beforeIllegal = clock
        clock = clock.applyIllegalMovePenalty(ClockSide.BLACK, ProLedClockState.ILLEGAL_STANDARD_BONUS_MS)
        assertTrue(clock.hasUndoSnapshot)
        assertEquals(1, clock.blackIllegalMoves)
        assertEquals(beforeIllegal.whiteRemainingMs + 120_000L, clock.whiteRemainingMs)

        val undone = clock.undoLastArbiterEdit()
        assertFalse(undone.hasUndoSnapshot)
        assertEquals(beforeIllegal.whiteRemainingMs, undone.whiteRemainingMs)
        assertEquals(beforeIllegal.blackRemainingMs, undone.blackRemainingMs)
        assertEquals(0, undone.blackIllegalMoves)

        // También revierte ajuste de jugadas
        val withMoves = undone.adjustMoves(ClockSide.WHITE, 7)
        assertEquals(7, withMoves.whiteMoves)
        assertEquals(0, withMoves.undoLastArbiterEdit().whiteMoves)
    }

    @Test
    fun matchAppThemeMaintainsWcagContrastAcrossAllAppAndBoardThemes() {
        val allAppThemes = AppThemeCatalog.all
        assertTrue(allAppThemes.isNotEmpty())
        val boardDarkColors = BoardThemeCatalog.all.map { BoardThemeCatalog.parseHexColorArgb(it.darkSquareHex).toInt() }

        for (appTheme in allAppThemes) {
            val accentArgb = BoardThemeCatalog.parseHexColorArgb(appTheme.accentHex).toInt()
            for (boardDark in boardDarkColors) {
                val derived = LedThemeColorResolver.derive(
                    accentArgb = accentArgb,
                    boardDarkArgb = boardDark,
                    isDarkAppTheme = appTheme.isDark
                )
                val accentContrast = LedThemeColorResolver.contrastRatio(derived.accentTextArgb, derived.panelFillArgb)
                val activeDigitContrast = LedThemeColorResolver.contrastRatio(derived.digitActiveArgb, derived.panelFillArgb)
                val inactiveDigitContrast = LedThemeColorResolver.contrastRatio(derived.digitInactiveArgb, derived.panelFillArgb)
                val onAccentContrast = LedThemeColorResolver.contrastRatio(derived.onAccentArgb, derived.accentTextArgb)

                assertTrue("accent contrast < 4.5 for ${appTheme.id}: $accentContrast", accentContrast >= 4.5)
                assertTrue("active digit contrast < 4.5 for ${appTheme.id}: $activeDigitContrast", activeDigitContrast >= 4.5)
                assertTrue("inactive digit contrast < 4.5 for ${appTheme.id}: $inactiveDigitContrast", inactiveDigitContrast >= 4.5)
                assertTrue("onAccent contrast < 4.5 for ${appTheme.id}: $onAccentContrast", onAccentContrast >= 4.5)
            }
        }
    }

    @Test
    fun defaultVisualThemeIsMatchAppThemeAndAut100JsonRemainsCompatible() {
        assertEquals(ClockVisualTheme.MATCH_APP_THEME, ProLedClockSettings().visualTheme)

        // JSON guardado en AUT-100 sin `arbiterLockEnabled` sigue decodificando intacto
        val aut100Json = """{"system":"FISCHER","visualTheme":"RETRO_GREEN","asymmetric":false,"showTenthsUnder20s":true}"""
        val decoded = ProLedClockPrefsCodec.decode(aut100Json)
        assertEquals(ClockVisualTheme.RETRO_GREEN, decoded.visualTheme)
        assertEquals(ClockSystemType.FISCHER, decoded.system)
        assertFalse(decoded.arbiterLockEnabled)

        // Nuevo tema MATCH_APP_THEME serializa y deserializa limpio
        val encoded = ProLedClockPrefsCodec.encode(ProLedClockSettings(arbiterLockEnabled = true))
        val rt = ProLedClockPrefsCodec.decode(encoded)
        assertEquals(ClockVisualTheme.MATCH_APP_THEME, rt.visualTheme)
        assertTrue(rt.arbiterLockEnabled)
    }
}
