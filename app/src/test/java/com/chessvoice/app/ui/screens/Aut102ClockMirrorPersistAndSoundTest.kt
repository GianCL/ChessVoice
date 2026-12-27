package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.ClockClickToneProfile
import com.chessvoice.core.data.ClockLabelMode
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ProLedClockPrefsCodec
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut102ClockMirrorPersistAndSoundTest {

    @Test
    fun sideLabelModesSupportWhiteBlackNeutralAndCustomShortNames() {
        val wb = ProLedClockSettings(labelMode = ClockLabelMode.WHITE_BLACK)
        assertEquals("BLANCAS", wb.displayLabelFor(ClockSide.WHITE))
        assertEquals("NEGRAS", wb.displayLabelFor(ClockSide.BLACK))

        val neutral = ProLedClockSettings(labelMode = ClockLabelMode.NEUTRAL)
        assertEquals("JUGADOR 1", neutral.displayLabelFor(ClockSide.WHITE))
        assertEquals("JUGADOR 2", neutral.displayLabelFor(ClockSide.BLACK))

        val custom = ProLedClockSettings(
            labelMode = ClockLabelMode.CUSTOM,
            customWhiteLabel = "  Mateo García Muy Largo  ",
            customBlackLabel = ""
        )
        assertEquals(ProLedClockSettings.MAX_CUSTOM_LABEL_LEN, custom.displayLabelFor(ClockSide.WHITE).length)
        assertTrue(custom.displayLabelFor(ClockSide.WHITE).startsWith("MATEO"))
        assertEquals("JUGADOR 2", custom.displayLabelFor(ClockSide.BLACK))
    }

    @Test
    fun clickToneProfilesProvideDistinctRatesAndRespectSoftVolume() {
        assertTrue(ClockClickToneProfile.SOFT.volumeFor() < ClockClickToneProfile.TOURNAMENT.volumeFor())
        assertEquals(1.0f, ClockClickToneProfile.TOURNAMENT.rateFor(ClockSide.WHITE), 0.001f)
        assertEquals(1.0f, ClockClickToneProfile.TOURNAMENT.rateFor(ClockSide.BLACK), 0.001f)
        assertNotEquals(
            ClockClickToneProfile.DISTINCT_BY_SIDE.rateFor(ClockSide.WHITE),
            ClockClickToneProfile.DISTINCT_BY_SIDE.rateFor(ClockSide.BLACK)
        )
        assertTrue(
            ClockClickToneProfile.DISTINCT_BY_SIDE.rateFor(ClockSide.WHITE) >
                ClockClickToneProfile.DISTINCT_BY_SIDE.rateFor(ClockSide.BLACK)
        )
    }

    @Test
    fun savedGameSnapshotRestoresAlwaysPausedWithExactTimesMovesAndIllegals() {
        val settings = ProLedClockSettings(
            system = ClockSystemType.FISCHER,
            whiteConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
            blackConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L)
        )
        var running = ProLedClockState.fromSettings(settings)
            .startIfReady(nowMs = 0L)
            .tapSide(ClockSide.WHITE, nowMs = 4_000L)
            .togglePause(nowMs = 10_000L)
            .applyIllegalMovePenalty(ClockSide.BLACK, ProLedClockState.ILLEGAL_STANDARD_BONUS_MS)
            .togglePause(nowMs = 10_000L) // vuelve a RUNNING

        assertEquals(ClockPhase.RUNNING, running.phase)
        val snap = running.toSavedSnapshot()
        assertTrue(snap.hasActiveProgress)

        val encoded = ProLedClockPrefsCodec.encodeSnapshot(snap)
        val decoded = ProLedClockPrefsCodec.decodeSnapshot(encoded)
        assertNotNull(decoded)

        val restored = ProLedClockState.restoreFromSnapshot(settings, decoded)
        // Aunque se guardó en RUNNING, siempre se restaura en PAUSED para proteger el torneo
        assertEquals(ClockPhase.PAUSED, restored.phase)
        assertNull(restored.lastTickAtMs)
        assertEquals(running.whiteRemainingMs, restored.whiteRemainingMs)
        assertEquals(running.blackRemainingMs, restored.blackRemainingMs)
        assertEquals(running.whiteMoves, restored.whiteMoves)
        assertEquals(running.blackMoves, restored.blackMoves)
        assertEquals(1, restored.blackIllegalMoves)
        assertEquals(running.activeSide, restored.activeSide)
    }

    @Test
    fun aut101SettingsJsonRemainsCompatibleWithAut102Defaults() {
        val aut101Json = """{"system":"BRONSTEIN","visualTheme":"MATCH_APP_THEME","arbiterLockEnabled":true}"""
        val decoded = ProLedClockPrefsCodec.decode(aut101Json)
        assertEquals(ClockSystemType.BRONSTEIN, decoded.system)
        assertTrue(decoded.arbiterLockEnabled)
        assertEquals(ClockLabelMode.WHITE_BLACK, decoded.labelMode)
        assertEquals(ClockClickToneProfile.TOURNAMENT, decoded.clickToneProfile)
    }
}
