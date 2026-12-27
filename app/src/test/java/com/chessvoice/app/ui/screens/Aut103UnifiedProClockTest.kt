package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.ClockPaceAnalyzer
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockStage
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.LedThemeColorResolver
import com.chessvoice.core.data.ProClockConfig
import com.chessvoice.core.data.ProLedClockPrefsCodec
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState
import com.chessvoice.core.data.TimeControlPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut103UnifiedProClockTest {

    @Test
    fun fideThreeStageControlAdvancesAndPreservesLeftoverTime() {
        val stages = listOf(
            ClockStage(movesRequired = 2, baseMs = 60_000L, incrementMs = 0L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
            ClockStage(movesRequired = 4, baseMs = 30_000L, incrementMs = 0L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
            ClockStage(movesRequired = null, baseMs = 15_000L, incrementMs = 5_000L, incrementFromMove = 5, systemType = ClockSystemType.FISCHER)
        )
        var clock = ProLedClockState.fromSettings(ProLedClockSettings(stages = stages)).startIfReady(0L)
        assertEquals(0, clock.stageIndexFor(ClockSide.WHITE))
        assertTrue(clock.ruleLabelFor(ClockSide.WHITE).startsWith("E1/3"))

        // Jugada 1 B (10 s) y N (1 s)
        clock = clock.tapSide(ClockSide.WHITE, 10_000L)
        assertEquals(50_000L, clock.whiteRemainingMs)
        clock = clock.tapSide(ClockSide.BLACK, 11_000L)

        // Jugada 2 B (5 s): completa etapa 1 -> avanza a etapa 2 sumando +30 s al sobrante (45 s + 30 s = 75 s)
        clock = clock.tapSide(ClockSide.WHITE, 16_000L)
        assertEquals(1, clock.stageIndexFor(ClockSide.WHITE))
        assertEquals(75_000L, clock.whiteRemainingMs)
        assertTrue(clock.ruleLabelFor(ClockSide.WHITE).startsWith("E2/3"))

        // Jugadas 2N, 3B, 3N, 4B (avanza a etapa 3 sumando +15 s)
        clock = clock.tapSide(ClockSide.BLACK, 17_000L)
        clock = clock.tapSide(ClockSide.WHITE, 22_000L)
        clock = clock.tapSide(ClockSide.BLACK, 23_000L)
        clock = clock.tapSide(ClockSide.WHITE, 28_000L)
        assertEquals(2, clock.stageIndexFor(ClockSide.WHITE))
        assertEquals(80_000L, clock.whiteRemainingMs)
        assertTrue(clock.ruleLabelFor(ClockSide.WHITE).startsWith("E3/3"))

        // Jugada 5 B (gasta 5 s -> 75 s; aún tiene incrementFromMove=5, así que ya suma +5 s -> 80 s)
        clock = clock.tapSide(ClockSide.BLACK, 29_000L)
        clock = clock.tapSide(ClockSide.WHITE, 34_000L)
        assertEquals(80_000L, clock.whiteRemainingMs)
    }

    @Test
    fun incrementFromMoveOnlyActivatesAtConfiguredMoveNumber() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.FISCHER,
            whiteConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 10_000L, incrementFromMove = 3),
            blackConfig = ClockSideConfig(baseMs = 60_000L, incrementOrDelayMs = 10_000L, incrementFromMove = 3)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(0L)
        // Jugadas 1 y 2: SIN incremento
        clock = clock.tapSide(ClockSide.WHITE, 5_000L)
        assertEquals(55_000L, clock.whiteRemainingMs)
        clock = clock.tapSide(ClockSide.BLACK, 6_000L)
        clock = clock.tapSide(ClockSide.WHITE, 11_000L)
        assertEquals(50_000L, clock.whiteRemainingMs)
        clock = clock.tapSide(ClockSide.BLACK, 12_000L)

        // Jugada 3: YA activa +10 s
        clock = clock.tapSide(ClockSide.WHITE, 17_000L)
        assertEquals(55_000L, clock.whiteRemainingMs)
    }

    @Test
    fun moveTimeSystemResetsPerTurnAndFlagsOnExpiry() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.MOVE_TIME,
            whiteConfig = ClockSideConfig(moveTimeMs = 15_000L),
            blackConfig = ClockSideConfig(moveTimeMs = 15_000L)
        )
        var clock = ProLedClockState.fromSettings(settings).startIfReady(0L)
        assertEquals(15_000L, clock.whiteRemainingMs)
        clock = clock.tick(9_000L)
        assertEquals(6_000L, clock.whiteRemainingMs)
        // Jugar reinicia inmediatamente a 15 s
        clock = clock.tapSide(ClockSide.WHITE, 9_000L)
        assertEquals(15_000L, clock.whiteRemainingMs)
        assertEquals(ClockSide.BLACK, clock.activeSide)
        // Expirar turno Negras -> bandera
        clock = clock.tick(24_000L)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(ClockSide.BLACK, clock.flaggedSide)
    }

    @Test
    fun moveDurationStatsTrackAverageLongestAndLowTimeCountsWithCap() {
        val stats = ClockPaceAnalyzer.analyze(listOf(2_000L, 25_000L, 12_000L, 30_000L))
        assertEquals(4, stats.count)
        assertEquals(17_250L, stats.averageMs)
        assertEquals(4, stats.longestMoveNumber)
        assertEquals(30_000L, stats.longestMoveMs)
        assertEquals(2, stats.lowTimeMovesCount)

        // Verificar tope de lista en estado (`MAX_MOVE_DURATION_ENTRIES = 300`)
        var clock = ProLedClockState.fromSettings(
            ProLedClockSettings(
                system = ClockSystemType.UNLIMITED
            )
        ).startIfReady(0L)
        var t = 0L
        repeat(305) {
            t += 1_000L
            clock = clock.tapSide(ClockSide.WHITE, t)
            t += 1_000L
            clock = clock.tapSide(ClockSide.BLACK, t)
        }
        assertEquals(ProLedClockState.MAX_MOVE_DURATION_ENTRIES, clock.moveDurationsWhiteMs.size)
        assertEquals(ProLedClockState.MAX_MOVE_DURATION_ENTRIES, clock.moveDurationsBlackMs.size)
    }

    @Test
    fun backwardCompatJsonAndAdditiveTcEncodingWorkCleanly() {
        // JSON antiguo sin stages / moveDurations sigue decodificando sin error
        val legacySnap = """{"whiteRemainingMs":120000,"blackRemainingMs":110000,"whiteMoves":2,"blackMoves":1,"phaseName":"PAUSED"}"""
        val decodedSnap = ProLedClockPrefsCodec.decodeSnapshot(legacySnap)
        assertNotNull(decodedSnap)
        assertTrue(decodedSnap!!.moveDurationsWhiteMs.isEmpty())
        assertEquals(0, decodedSnap.whiteStageIndex)

        // Extensión aditiva TC: para pares LAN mantiene compatibilidad con decode clásico
        val preset = TimeControlPreset(10, 0)
        val proCfg = ProClockConfig(
            system = ClockSystemType.FISCHER,
            incrementFromMove = 41,
            stages = ProClockConfig.FIDE_3_STAGE
        )
        val encoded = preset.encodeWithAdvanced(proCfg)
        assertEquals(preset, TimeControlPreset.decode(encoded)) // parser clásico intacto
        val decodedAdv = TimeControlPreset.decodeAdvanced(encoded)
        assertNotNull(decodedAdv)
        assertEquals(3, decodedAdv!!.safeStages.size)
        assertEquals(41, decodedAdv.safeIncrementFromMove)

        // Fallback limpio para strings TC: antiguos
        assertNull(TimeControlPreset.decodeAdvanced("TC:0|5|3"))
    }

    @Test
    fun compactLedPaletteMaintainsWcagContrastAcrossAllThemes() {
        for (appTheme in AppThemeCatalog.all) {
            val accent = BoardThemeCatalog.parseHexColorArgb(appTheme.accentHex).toInt()
            val derived = LedThemeColorResolver.derive(accentArgb = accent, isDarkAppTheme = appTheme.isDark)
            assertTrue(LedThemeColorResolver.contrastRatio(derived.digitActiveArgb, derived.panelFillArgb) >= 4.5)
            assertTrue(LedThemeColorResolver.contrastRatio(derived.accentTextArgb, derived.panelFillArgb) >= 4.5)
        }
    }
}
