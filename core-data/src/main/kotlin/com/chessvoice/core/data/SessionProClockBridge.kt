package com.chessvoice.core.data

import com.chessvoice.core.chess.Color as ChessColor

/**
 * Resultado puro de aplicar una jugada sobre un reloj de sesión con soporte `ProClockConfig` (`AUT-104`):
 * `MOVE_TIME`, `incrementFromMove` y multi-etapa FIDE (hasta 3 etapas).
 */
data class SessionClockTransitionResult(
    val nextWhiteMs: Long,
    val nextBlackMs: Long,
    val nextWhiteStageIndex: Int,
    val nextBlackStageIndex: Int,
    val whiteDurationsMs: List<Long>,
    val blackDurationsMs: List<Long>,
    val stageAdvanced: Boolean
)

/**
 * Puente puro JVM que ejecuta `ProClockConfig` (`MOVE_TIME`, `incrementFromMove`, FIDE 1–3 etapas)
 * en `GameScreen` / `PhysicalBoardScreen` / `BlindfoldGameScreen` y `2 jugadores · Offline`
 * sin alterar `core-chess` ni `ProLedClockSavedGameSnapshot`.
 */
object SessionProClockBridge {
    fun resolveInitialBaseMs(
        defaultBaseMs: Long,
        proConfig: ProClockConfig
    ): Long {
        val firstStage = proConfig.safeStages.firstOrNull()
        return when {
            firstStage != null -> firstStage.safeBaseMs.coerceAtLeast(1_000L)
            proConfig.system == ClockSystemType.MOVE_TIME -> proConfig.safeMoveTimeMs
            else -> defaultBaseMs.coerceAtLeast(0L)
        }
    }

    fun applyMoveTransition(
        proConfig: ProClockConfig,
        defaultIncrementMs: Long,
        mover: ChessColor,
        moveNumberCompleted: Int,
        turnElapsedMs: Long,
        whiteRemainingMs: Long,
        blackRemainingMs: Long,
        whiteStageIndex: Int,
        blackStageIndex: Int,
        whiteDurationsMs: List<Long>,
        blackDurationsMs: List<Long>
    ): SessionClockTransitionResult {
        val stages = proConfig.safeStages
        val curStageIdx = if (mover == ChessColor.WHITE) whiteStageIndex else blackStageIndex
        val curStage = stages.getOrNull(curStageIdx.coerceIn(0, (stages.size - 1).coerceAtLeast(0)))
        val curSys = curStage?.systemType ?: proConfig.system
        val incFromMove = curStage?.safeIncrementFromMove ?: proConfig.safeIncrementFromMove
        val incMs = curStage?.safeIncrementMs ?: defaultIncrementMs.coerceAtLeast(0L)
        val eligibleForInc = moveNumberCompleted >= incFromMove

        val advanceStage = curStage != null &&
            curStage.movesRequired != null &&
            moveNumberCompleted >= curStage.movesRequired &&
            curStageIdx + 1 < stages.size
        val nextStageIdx = if (advanceStage) curStageIdx + 1 else curStageIdx
        val bonusStageBaseMs = if (advanceStage) stages[nextStageIdx].safeBaseMs else 0L

        val safeElapsed = turnElapsedMs.coerceAtLeast(0L)
        val nextMoverMs = when (curSys) {
            ClockSystemType.MOVE_TIME -> proConfig.safeMoveTimeMs
            ClockSystemType.FISCHER -> (if (mover == ChessColor.WHITE) whiteRemainingMs else blackRemainingMs) +
                (if (eligibleForInc) incMs else 0L) + bonusStageBaseMs
            else -> (if (mover == ChessColor.WHITE) whiteRemainingMs else blackRemainingMs) + bonusStageBaseMs
        }

        return if (mover == ChessColor.WHITE) {
            SessionClockTransitionResult(
                nextWhiteMs = nextMoverMs,
                nextBlackMs = blackRemainingMs,
                nextWhiteStageIndex = nextStageIdx,
                nextBlackStageIndex = blackStageIndex,
                whiteDurationsMs = (whiteDurationsMs + safeElapsed).takeLast(ProLedClockState.MAX_MOVE_DURATION_ENTRIES),
                blackDurationsMs = blackDurationsMs,
                stageAdvanced = advanceStage
            )
        } else {
            SessionClockTransitionResult(
                nextWhiteMs = whiteRemainingMs,
                nextBlackMs = nextMoverMs,
                nextWhiteStageIndex = whiteStageIndex,
                nextBlackStageIndex = nextStageIdx,
                whiteDurationsMs = whiteDurationsMs,
                blackDurationsMs = (blackDurationsMs + safeElapsed).takeLast(ProLedClockState.MAX_MOVE_DURATION_ENTRIES),
                stageAdvanced = advanceStage
            )
        }
    }
}

/**
 * Estado ligero en memoria de `proConfig` y tiempos por jugada para sesiones locales
 * (completamente aislado de `ProLedClockSavedGameSnapshot` y sin añadir `remember` en `TwoPlayerMatchScreen`).
 */
object ActiveSessionProClockHolder {
    var pendingSetupProConfig: ProClockConfig = ProClockConfig()
    var activeGameProConfig: ProClockConfig = ProClockConfig()
    var activeGameWhiteStageIndex: Int = 0
    var activeGameBlackStageIndex: Int = 0
    var activeGameWhiteDurationsMs: List<Long> = emptyList()
    var activeGameBlackDurationsMs: List<Long> = emptyList()
    var activeGameLastTurnAtMs: Long = 0L

    var twoPlayerProConfig: ProClockConfig = ProClockConfig()
    var twoPlayerWhiteDurationsMs: List<Long> = emptyList()
    var twoPlayerBlackDurationsMs: List<Long> = emptyList()
    var twoPlayerLastTurnAtMs: Long = 0L

    fun resetActiveGame(proConfig: ProClockConfig, nowMs: Long) {
        activeGameProConfig = proConfig
        activeGameWhiteStageIndex = 0
        activeGameBlackStageIndex = 0
        activeGameWhiteDurationsMs = emptyList()
        activeGameBlackDurationsMs = emptyList()
        activeGameLastTurnAtMs = nowMs
    }

    fun resetTwoPlayerPace(nowMs: Long = 0L) {
        twoPlayerWhiteDurationsMs = emptyList()
        twoPlayerBlackDurationsMs = emptyList()
        twoPlayerLastTurnAtMs = nowMs
    }

    fun recordTwoPlayerMoveDuration(mover: ChessColor, nowMs: Long) {
        if (twoPlayerLastTurnAtMs > 0L && nowMs >= twoPlayerLastTurnAtMs) {
            val spent = (nowMs - twoPlayerLastTurnAtMs).coerceAtLeast(0L)
            if (mover == ChessColor.WHITE) {
                twoPlayerWhiteDurationsMs = (twoPlayerWhiteDurationsMs + spent).takeLast(ProLedClockState.MAX_MOVE_DURATION_ENTRIES)
            } else {
                twoPlayerBlackDurationsMs = (twoPlayerBlackDurationsMs + spent).takeLast(ProLedClockState.MAX_MOVE_DURATION_ENTRIES)
            }
        }
        twoPlayerLastTurnAtMs = nowMs
    }
}
