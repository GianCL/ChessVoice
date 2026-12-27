package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.data.ActiveSessionProClockHolder
import com.chessvoice.core.data.ClockStage
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PresenceListFilter
import com.chessvoice.core.data.PresenceUser
import com.chessvoice.core.data.ProClockConfig
import com.chessvoice.core.data.SessionProClockBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut104CloseDebtsTest {

    @Test
    fun sessionProClockBridgeExecutesMoveTimeIncrementFromMoveAndFideStages() {
        // 1. MOVE_TIME: base inicial y reinicio al tope en cada jugada
        val moveTimeCfg = ProClockConfig(system = ClockSystemType.MOVE_TIME, moveTimeSeconds = 15)
        assertEquals(15_000L, SessionProClockBridge.resolveInitialBaseMs(300_000L, moveTimeCfg))
        val mtRes = SessionProClockBridge.applyMoveTransition(
            proConfig = moveTimeCfg,
            defaultIncrementMs = 0L,
            mover = ChessColor.WHITE,
            moveNumberCompleted = 1,
            turnElapsedMs = 8_000L,
            whiteRemainingMs = 7_000L,
            blackRemainingMs = 15_000L,
            whiteStageIndex = 0,
            blackStageIndex = 0,
            whiteDurationsMs = emptyList(),
            blackDurationsMs = emptyList()
        )
        assertEquals(15_000L, mtRes.nextWhiteMs)
        assertEquals(listOf(8_000L), mtRes.whiteDurationsMs)

        // 2. incrementFromMove: sin incremento antes de jugada X, con incremento desde X
        val incCfg = ProClockConfig(system = ClockSystemType.FISCHER, incrementFromMove = 3)
        val beforeX = SessionProClockBridge.applyMoveTransition(
            proConfig = incCfg,
            defaultIncrementMs = 5_000L,
            mover = ChessColor.WHITE,
            moveNumberCompleted = 2,
            turnElapsedMs = 4_000L,
            whiteRemainingMs = 56_000L,
            blackRemainingMs = 60_000L,
            whiteStageIndex = 0,
            blackStageIndex = 0,
            whiteDurationsMs = emptyList(),
            blackDurationsMs = emptyList()
        )
        assertEquals(56_000L, beforeX.nextWhiteMs)

        val atX = SessionProClockBridge.applyMoveTransition(
            proConfig = incCfg,
            defaultIncrementMs = 5_000L,
            mover = ChessColor.WHITE,
            moveNumberCompleted = 3,
            turnElapsedMs = 3_000L,
            whiteRemainingMs = 53_000L,
            blackRemainingMs = 60_000L,
            whiteStageIndex = 0,
            blackStageIndex = 0,
            whiteDurationsMs = beforeX.whiteDurationsMs,
            blackDurationsMs = emptyList()
        )
        assertEquals(58_000L, atX.nextWhiteMs)

        // 3. Multi-etapa FIDE: avanza etapa sumando tiempo base al sobrante
        val fideCfg = ProClockConfig(
            stages = listOf(
                ClockStage(movesRequired = 2, baseMs = 60_000L, incrementMs = 0L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
                ClockStage(movesRequired = null, baseMs = 30_000L, incrementMs = 10_000L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER)
            )
        )
        assertEquals(60_000L, SessionProClockBridge.resolveInitialBaseMs(300_000L, fideCfg))
        val adv = SessionProClockBridge.applyMoveTransition(
            proConfig = fideCfg,
            defaultIncrementMs = 0L,
            mover = ChessColor.BLACK,
            moveNumberCompleted = 2,
            turnElapsedMs = 10_000L,
            whiteRemainingMs = 50_000L,
            blackRemainingMs = 45_000L,
            whiteStageIndex = 0,
            blackStageIndex = 0,
            whiteDurationsMs = emptyList(),
            blackDurationsMs = emptyList()
        )
        assertTrue(adv.stageAdvanced)
        assertEquals(1, adv.nextBlackStageIndex)
        assertEquals(75_000L, adv.nextBlackMs)
    }

    @Test
    fun twoPlayerPaceHolderTracksAndResetsIndependently() {
        ActiveSessionProClockHolder.resetTwoPlayerPace(nowMs = 1_000L)
        ActiveSessionProClockHolder.recordTwoPlayerMoveDuration(ChessColor.WHITE, nowMs = 4_500L)
        ActiveSessionProClockHolder.recordTwoPlayerMoveDuration(ChessColor.BLACK, nowMs = 9_500L)
        assertEquals(listOf(3_500L), ActiveSessionProClockHolder.twoPlayerWhiteDurationsMs)
        assertEquals(listOf(5_000L), ActiveSessionProClockHolder.twoPlayerBlackDurationsMs)
        ActiveSessionProClockHolder.resetTwoPlayerPace(nowMs = 10_000L)
        assertTrue(ActiveSessionProClockHolder.twoPlayerWhiteDurationsMs.isEmpty())
        assertTrue(ActiveSessionProClockHolder.twoPlayerBlackDurationsMs.isEmpty())
    }

    @Test
    fun serverNowMsPreventsFalseOfflineWithSkewedDeviceClock() {
        val serverNow = 1_700_000_000_000L
        val skewedLocalNow = serverNow + 300_000L // reloj local adelantado 5 minutos
        val remoteUser = PresenceUser(
            playerId = "u_skew_1",
            displayName = "Mateo G.",
            lastSeenMs = serverNow - 10_000L
        )
        // Con serverNowMs -> ONLINE
        val usingServer = LivePresencePolicy.mergeLanAndRemote(
            lanPeers = emptyList(),
            remoteUsers = listOf(remoteUser),
            nowMs = serverNow,
            filter = PresenceListFilter.ONLINE,
            windowMs = 90_000L
        )
        assertEquals(1, usingServer.size)
        // Con reloj local adelantado -> falso OFFLINE (lo que corregimos en TwoPlayerMatchDialogs)
        val usingSkewed = LivePresencePolicy.mergeLanAndRemote(
            lanPeers = emptyList(),
            remoteUsers = listOf(remoteUser),
            nowMs = skewedLocalNow,
            filter = PresenceListFilter.ONLINE,
            windowMs = 90_000L
        )
        assertFalse(usingSkewed.isNotEmpty())
    }
}
