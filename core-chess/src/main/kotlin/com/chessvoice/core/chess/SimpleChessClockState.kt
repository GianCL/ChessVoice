package com.chessvoice.core.chess

/**
 * Lado activo del reloj físico independiente (`AUT-21-SIMPLE-CLOCK-COMPACT`).
 */
enum class ClockSide {
    WHITE,
    BLACK;

    fun other(): ClockSide = if (this == WHITE) BLACK else WHITE
}

/**
 * Estado del ciclo de vida del reloj de ajedrez.
 */
enum class ClockPhase {
    READY,
    RUNNING,
    PAUSED,
    FLAGGED
}

/**
 * Sistemas de control de tiempo (AUT-21-CLOCK-UI-PARITY).
 * `SUDDEN_DEATH` y `FISCHER` están activos; el resto queda reservado para futuras fases.
 */
enum class ClockTimeSystem(
    val displayName: String,
    val implemented: Boolean
) {
    SUDDEN_DEATH("Sudden death", implemented = true),
    FISCHER("Fischer", implemented = true),
    BYO_YOMI("Byo-yomi", implemented = false),
    CANADIAN("Canadian", implemented = false),
    HOURGLASS("Hourglass", implemented = false),
    BRONSTEIN("Bronstein", implemented = false),
    ADDITIONAL_TIME("Additional time", implemented = false)
}

/**
 * Ajustes compactos del reloj independiente.
 */
data class ClockSettings(
    val timeSystem: ClockTimeSystem = ClockTimeSystem.SUDDEN_DEATH,
    val soundsEnabled: Boolean = false,
    val vibratorEnabled: Boolean = true,
    val verticalDisplay: Boolean = false,
    val mainTimeWarningEnabled: Boolean = true,
    val allowClicksEverywhere: Boolean = false
) {
    companion object {
        const val MAIN_TIME_WARNING_MS: Long = 30_000L
        const val FINAL_COUNTDOWN_MS: Long = 10_000L
    }
}

/**
 * Configuración base para sistemas de tiempo adicionales (`Bronstein`, `Byo-yomi`,
 * `Canadian`, `Hourglass`, `Additional time`). No altera `Sudden death` ni `Fischer`.
 */
data class ExtendedClockSystemConfig(
    val bronsteinDelayMs: Long = 5_000L,
    val byoYomiPeriodMs: Long = 30_000L,
    val byoYomiPeriods: Int = 3,
    val canadianPeriodMs: Long = 5 * 60_000L,
    val canadianMovesPerPeriod: Int = 20,
    val additionalTimeAfterMoves: Int = 40,
    val additionalTimeBonusMs: Long = 15 * 60_000L
)

/**
 * Estado puro de soporte para sistemas adicionales (preparado para tests y futura activación en UI).
 */
data class ExtendedClockSystemState(
    val system: ClockTimeSystem,
    val whiteMs: Long,
    val blackMs: Long,
    val activeSide: ClockSide = ClockSide.WHITE,
    val phase: ClockPhase = ClockPhase.READY,
    val flaggedSide: ClockSide? = null,
    val config: ExtendedClockSystemConfig = ExtendedClockSystemConfig(),
    val whiteBronsteinUsedMs: Long = 0L,
    val blackBronsteinUsedMs: Long = 0L,
    val whiteByoYomiPeriodsLeft: Int = config.byoYomiPeriods,
    val blackByoYomiPeriodsLeft: Int = config.byoYomiPeriods,
    val whitePeriodMovesRemaining: Int = config.canadianMovesPerPeriod,
    val blackPeriodMovesRemaining: Int = config.canadianMovesPerPeriod,
    val whiteTotalMoves: Int = 0,
    val blackTotalMoves: Int = 0,
    val whiteAdditionalGranted: Boolean = false,
    val blackAdditionalGranted: Boolean = false
) {
    fun tick(deltaMs: Long): ExtendedClockSystemState {
        if (phase != ClockPhase.RUNNING || deltaMs <= 0L) return this
        val d = deltaMs.coerceAtLeast(0L)
        return when (system) {
            ClockTimeSystem.SUDDEN_DEATH, ClockTimeSystem.FISCHER -> tickStandard(d)
            ClockTimeSystem.BRONSTEIN -> tickBronstein(d)
            ClockTimeSystem.BYO_YOMI -> tickByoYomi(d)
            ClockTimeSystem.CANADIAN -> tickStandard(d)
            ClockTimeSystem.HOURGLASS -> tickHourglass(d)
            ClockTimeSystem.ADDITIONAL_TIME -> tickStandard(d)
        }
    }

    fun completeMove(): ExtendedClockSystemState {
        if (phase != ClockPhase.RUNNING) return this
        return when (system) {
            ClockTimeSystem.BRONSTEIN -> {
                if (activeSide == ClockSide.WHITE) {
                    val refund = minOf(whiteBronsteinUsedMs, config.bronsteinDelayMs)
                    copy(
                        whiteMs = whiteMs + refund,
                        whiteBronsteinUsedMs = 0L,
                        whiteTotalMoves = whiteTotalMoves + 1,
                        activeSide = ClockSide.BLACK
                    )
                } else {
                    val refund = minOf(blackBronsteinUsedMs, config.bronsteinDelayMs)
                    copy(
                        blackMs = blackMs + refund,
                        blackBronsteinUsedMs = 0L,
                        blackTotalMoves = blackTotalMoves + 1,
                        activeSide = ClockSide.WHITE
                    )
                }
            }
            ClockTimeSystem.BYO_YOMI -> {
                if (activeSide == ClockSide.WHITE) {
                    val resetMain = if (whiteMs <= config.byoYomiPeriodMs && whiteByoYomiPeriodsLeft > 0) config.byoYomiPeriodMs else whiteMs
                    copy(whiteMs = resetMain, whiteTotalMoves = whiteTotalMoves + 1, activeSide = ClockSide.BLACK)
                } else {
                    val resetMain = if (blackMs <= config.byoYomiPeriodMs && blackByoYomiPeriodsLeft > 0) config.byoYomiPeriodMs else blackMs
                    copy(blackMs = resetMain, blackTotalMoves = blackTotalMoves + 1, activeSide = ClockSide.WHITE)
                }
            }
            ClockTimeSystem.CANADIAN -> {
                if (activeSide == ClockSide.WHITE) {
                    val nextRem = whitePeriodMovesRemaining - 1
                    val rollover = nextRem <= 0
                    copy(
                        whiteMs = if (rollover) config.canadianPeriodMs else whiteMs,
                        whitePeriodMovesRemaining = if (rollover) config.canadianMovesPerPeriod else nextRem,
                        whiteTotalMoves = whiteTotalMoves + 1,
                        activeSide = ClockSide.BLACK
                    )
                } else {
                    val nextRem = blackPeriodMovesRemaining - 1
                    val rollover = nextRem <= 0
                    copy(
                        blackMs = if (rollover) config.canadianPeriodMs else blackMs,
                        blackPeriodMovesRemaining = if (rollover) config.canadianMovesPerPeriod else nextRem,
                        blackTotalMoves = blackTotalMoves + 1,
                        activeSide = ClockSide.WHITE
                    )
                }
            }
            ClockTimeSystem.ADDITIONAL_TIME -> {
                if (activeSide == ClockSide.WHITE) {
                    val nextMoves = whiteTotalMoves + 1
                    val grant = !whiteAdditionalGranted && nextMoves >= config.additionalTimeAfterMoves
                    copy(
                        whiteMs = if (grant) whiteMs + config.additionalTimeBonusMs else whiteMs,
                        whiteAdditionalGranted = whiteAdditionalGranted || grant,
                        whiteTotalMoves = nextMoves,
                        activeSide = ClockSide.BLACK
                    )
                } else {
                    val nextMoves = blackTotalMoves + 1
                    val grant = !blackAdditionalGranted && nextMoves >= config.additionalTimeAfterMoves
                    copy(
                        blackMs = if (grant) blackMs + config.additionalTimeBonusMs else blackMs,
                        blackAdditionalGranted = blackAdditionalGranted || grant,
                        blackTotalMoves = nextMoves,
                        activeSide = ClockSide.WHITE
                    )
                }
            }
            ClockTimeSystem.HOURGLASS, ClockTimeSystem.SUDDEN_DEATH, ClockTimeSystem.FISCHER -> {
                if (activeSide == ClockSide.WHITE) {
                    copy(whiteTotalMoves = whiteTotalMoves + 1, activeSide = ClockSide.BLACK)
                } else {
                    copy(blackTotalMoves = blackTotalMoves + 1, activeSide = ClockSide.WHITE)
                }
            }
        }
    }

    private fun tickStandard(d: Long): ExtendedClockSystemState {
        return if (activeSide == ClockSide.WHITE) {
            val next = (whiteMs - d).coerceAtLeast(0L)
            copy(
                whiteMs = next,
                phase = if (next == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (next == 0L) ClockSide.WHITE else flaggedSide
            )
        } else {
            val next = (blackMs - d).coerceAtLeast(0L)
            copy(
                blackMs = next,
                phase = if (next == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (next == 0L) ClockSide.BLACK else flaggedSide
            )
        }
    }

    private fun tickBronstein(d: Long): ExtendedClockSystemState {
        return if (activeSide == ClockSide.WHITE) {
            val next = (whiteMs - d).coerceAtLeast(0L)
            copy(
                whiteMs = next,
                whiteBronsteinUsedMs = (whiteBronsteinUsedMs + d).coerceAtMost(config.bronsteinDelayMs),
                phase = if (next == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (next == 0L) ClockSide.WHITE else flaggedSide
            )
        } else {
            val next = (blackMs - d).coerceAtLeast(0L)
            copy(
                blackMs = next,
                blackBronsteinUsedMs = (blackBronsteinUsedMs + d).coerceAtMost(config.bronsteinDelayMs),
                phase = if (next == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (next == 0L) ClockSide.BLACK else flaggedSide
            )
        }
    }

    private fun tickByoYomi(d: Long): ExtendedClockSystemState {
        if (activeSide == ClockSide.WHITE) {
            val next = whiteMs - d
            if (next > 0L) return copy(whiteMs = next)
            val remainingPeriods = whiteByoYomiPeriodsLeft - 1
            return if (remainingPeriods >= 0) {
                copy(whiteMs = config.byoYomiPeriodMs, whiteByoYomiPeriodsLeft = remainingPeriods)
            } else {
                copy(whiteMs = 0L, whiteByoYomiPeriodsLeft = 0, phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.WHITE)
            }
        } else {
            val next = blackMs - d
            if (next > 0L) return copy(blackMs = next)
            val remainingPeriods = blackByoYomiPeriodsLeft - 1
            return if (remainingPeriods >= 0) {
                copy(blackMs = config.byoYomiPeriodMs, blackByoYomiPeriodsLeft = remainingPeriods)
            } else {
                copy(blackMs = 0L, blackByoYomiPeriodsLeft = 0, phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.BLACK)
            }
        }
    }

    private fun tickHourglass(d: Long): ExtendedClockSystemState {
        return if (activeSide == ClockSide.WHITE) {
            val actual = minOf(d, whiteMs)
            val nextW = whiteMs - actual
            val nextB = blackMs + actual
            copy(
                whiteMs = nextW,
                blackMs = nextB,
                phase = if (nextW == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (nextW == 0L) ClockSide.WHITE else flaggedSide
            )
        } else {
            val actual = minOf(d, blackMs)
            val nextB = blackMs - actual
            val nextW = whiteMs + actual
            copy(
                whiteMs = nextW,
                blackMs = nextB,
                phase = if (nextB == 0L) ClockPhase.FLAGGED else phase,
                flaggedSide = if (nextB == 0L) ClockSide.BLACK else flaggedSide
            )
        }
    }
}

/**
 * Control de tiempo predefinido (base + incremento Fischer en milisegundos).
 */
data class ClockPreset(
    val id: String,
    val label: String,
    val baseMs: Long,
    val incrementMs: Long
) {
    companion object {
        val ALL: List<ClockPreset> = listOf(
            ClockPreset("3+0", "3+0", 3 * 60_000L, 0L),
            ClockPreset("3+2", "3+2", 3 * 60_000L, 2_000L),
            ClockPreset("5+0", "5+0", 5 * 60_000L, 0L),
            ClockPreset("5+3", "5+3", 5 * 60_000L, 3_000L),
            ClockPreset("10+0", "10+0", 10 * 60_000L, 0L),
            ClockPreset("15+10", "15+10", 15 * 60_000L, 10_000L)
        )
        val DEFAULT: ClockPreset = ALL[4] // 10+0 (paridad visual inicial con la captura)
    }
}

/**
 * Máquina de estados pura del reloj de torneo con delta monotónico (`elapsedRealtime()`),
 * sistemas `Sudden death` / `Fischer`, aviso de 30 s, bandera en `0 ms` y conteo de jugadas.
 */
data class ChessClockState(
    val preset: ClockPreset = ClockPreset.DEFAULT,
    val settings: ClockSettings = ClockSettings(),
    val whiteRemainingMs: Long = preset.baseMs,
    val blackRemainingMs: Long = preset.baseMs,
    val activeSide: ClockSide? = null,
    val phase: ClockPhase = ClockPhase.READY,
    val whiteMoves: Int = 0,
    val blackMoves: Int = 0,
    val flaggedSide: ClockSide? = null,
    val lastTickAtMs: Long? = null,
    val muted: Boolean = false,
    val arbiterPaused: Boolean = false,
    val arbiterPauseCount: Int = 0
) {
    val effectiveIncrementMs: Long
        get() = if (settings.timeSystem == ClockTimeSystem.FISCHER) preset.incrementMs.coerceAtLeast(0L) else 0L

    val isFlagLocked: Boolean
        get() = phase == ClockPhase.FLAGGED && flaggedSide != null

    fun remainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteRemainingMs else blackRemainingMs

    fun movesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteMoves else blackMoves

    fun isInMainTimeWarning(side: ClockSide): Boolean =
        settings.mainTimeWarningEnabled &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..ClockSettings.MAIN_TIME_WARNING_MS

    fun isInFinalCountdown(side: ClockSide): Boolean =
        phase != ClockPhase.READY &&
            remainingMs(side) in 1L..ClockSettings.FINAL_COUNTDOWN_MS

    fun selectPreset(newPreset: ClockPreset): ChessClockState {
        val nextSystem = if (newPreset.incrementMs > 0L) ClockTimeSystem.FISCHER else ClockTimeSystem.SUDDEN_DEATH
        return ChessClockState(
            preset = newPreset,
            settings = settings.copy(timeSystem = nextSystem),
            muted = muted
        )
    }

    fun selectTimeSystem(system: ClockTimeSystem): ChessClockState {
        if (!system.implemented) return this
        val nextInc = if (system == ClockTimeSystem.SUDDEN_DEATH) 0L else maxOf(preset.incrementMs, 2_000L)
        val label = "${preset.baseMs / 60_000L}+${nextInc / 1_000L}"
        val nextPreset = preset.copy(id = label, label = label, incrementMs = nextInc)
        return ChessClockState(
            preset = nextPreset,
            settings = settings.copy(timeSystem = system),
            muted = muted
        )
    }

    fun adjustMainMinutes(deltaMinutes: Int): ChessClockState {
        val curMin = (preset.baseMs / 60_000L).toInt().coerceIn(1, 180)
        val nextMin = (curMin + deltaMinutes).coerceIn(1, 180)
        val nextIncSec = preset.incrementMs / 1_000L
        val label = "$nextMin+$nextIncSec"
        return ChessClockState(
            preset = ClockPreset(label, label, nextMin * 60_000L, preset.incrementMs),
            settings = settings,
            muted = muted
        )
    }

    fun adjustIncrementSeconds(deltaSeconds: Int): ChessClockState {
        val curSec = (preset.incrementMs / 1_000L).toInt().coerceIn(0, 60)
        val nextSec = (curSec + deltaSeconds).coerceIn(0, 60)
        val baseMin = preset.baseMs / 60_000L
        val label = "$baseMin+$nextSec"
        val nextSystem = if (nextSec > 0) ClockTimeSystem.FISCHER else settings.timeSystem
        return ChessClockState(
            preset = ClockPreset(label, label, preset.baseMs, nextSec * 1_000L),
            settings = settings.copy(timeSystem = nextSystem),
            muted = muted
        )
    }

    fun updateSettings(transform: (ClockSettings) -> ClockSettings): ChessClockState {
        val next = transform(settings)
        return copy(settings = next, muted = !next.soundsEnabled && !next.vibratorEnabled)
    }

    fun reset(): ChessClockState =
        ChessClockState(preset = preset, settings = settings, muted = muted)

    fun toggleMuted(): ChessClockState {
        val nextMuted = !muted
        return copy(
            muted = nextMuted,
            settings = settings.copy(
                vibratorEnabled = !nextMuted,
                soundsEnabled = if (nextMuted) false else settings.soundsEnabled
            )
        )
    }

    /**
     * Botón explícito `START`: arranca el turno de `WHITE` cuando está en `READY`.
     */
    fun startIfReady(nowMs: Long): ChessClockState =
        if (phase == ClockPhase.READY) {
            copy(activeSide = ClockSide.WHITE, phase = ClockPhase.RUNNING, lastTickAtMs = nowMs)
        } else {
            this
        }

    /**
     * Aplica el tiempo transcurrido usando delta monotónico y levanta bandera exactamente en `0 ms`.
     */
    fun tick(nowMs: Long): ChessClockState {
        if (phase != ClockPhase.RUNNING) return this
        val side = activeSide ?: return this
        val last = lastTickAtMs ?: return copy(lastTickAtMs = nowMs)
        val delta = (nowMs - last).coerceAtLeast(0L)
        if (delta == 0L) return this

        val nextRemaining = (remainingMs(side) - delta).coerceAtLeast(0L)
        val updated = if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = nextRemaining, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = nextRemaining, lastTickAtMs = nowMs)
        }
        return if (nextRemaining <= 0L) {
            updated.copy(
                phase = ClockPhase.FLAGGED,
                flaggedSide = side,
                lastTickAtMs = null
            )
        } else {
            updated
        }
    }

    /**
     * Al tocar el lado `side`:
     * - Si está `READY`: arranca el reloj del rival (`side.other()`).
     * - Si está `RUNNING`: termina el turno de `activeSide` si `side == activeSide` o si
     *   `settings.allowClicksEverywhere == true`, aplicando delta + incremento efectivo (`Fischer`)
     *   y sumando 1 al contador de jugadas.
     */
    fun tapSide(side: ClockSide, nowMs: Long): ChessClockState {
        return when (phase) {
            ClockPhase.READY -> copy(
                activeSide = side.other(),
                phase = ClockPhase.RUNNING,
                lastTickAtMs = nowMs
            )
            ClockPhase.RUNNING -> {
                val turnSide = activeSide ?: return this
                if (turnSide != side && !settings.allowClicksEverywhere) return this
                val afterTick = tick(nowMs)
                if (afterTick.phase == ClockPhase.FLAGGED) return afterTick
                val inc = effectiveIncrementMs
                val nextSide = turnSide.other()
                if (turnSide == ClockSide.WHITE) {
                    afterTick.copy(
                        whiteRemainingMs = afterTick.whiteRemainingMs + inc,
                        whiteMoves = afterTick.whiteMoves + 1,
                        activeSide = nextSide,
                        lastTickAtMs = nowMs
                    )
                } else {
                    afterTick.copy(
                        blackRemainingMs = afterTick.blackRemainingMs + inc,
                        blackMoves = afterTick.blackMoves + 1,
                        activeSide = nextSide,
                        lastTickAtMs = nowMs
                    )
                }
            }
            ClockPhase.PAUSED, ClockPhase.FLAGGED -> this
        }
    }

    fun togglePause(nowMs: Long): ChessClockState = when (phase) {
        ClockPhase.RUNNING -> tick(nowMs).let { after ->
            if (after.phase == ClockPhase.FLAGGED) after else after.copy(
                phase = ClockPhase.PAUSED,
                lastTickAtMs = null,
                arbiterPaused = false
            )
        }
        ClockPhase.PAUSED -> if (arbiterPaused) this else copy(
            phase = ClockPhase.RUNNING,
            lastTickAtMs = nowMs
        )
        ClockPhase.READY, ClockPhase.FLAGGED -> this
    }

    /**
     * Pausa arbitral explícita (distinta de `RESET` y bloqueada tras caída de bandera).
     * Conserva tiempos, turno y contador de jugadas exactos.
     */
    fun toggleArbiterPause(nowMs: Long): ChessClockState = when {
        phase == ClockPhase.FLAGGED || phase == ClockPhase.READY -> this
        arbiterPaused -> copy(
            phase = ClockPhase.RUNNING,
            lastTickAtMs = nowMs,
            arbiterPaused = false
        )
        phase == ClockPhase.RUNNING -> tick(nowMs).let { after ->
            if (after.phase == ClockPhase.FLAGGED) after else after.copy(
                phase = ClockPhase.PAUSED,
                lastTickAtMs = null,
                arbiterPaused = true,
                arbiterPauseCount = arbiterPauseCount + 1
            )
        }
        phase == ClockPhase.PAUSED -> copy(
            arbiterPaused = true,
            arbiterPauseCount = arbiterPauseCount + 1
        )
        else -> this
    }

    /**
     * Auto-pausa idempotente para `Lifecycle.Event.ON_PAUSE` / `ON_STOP`.
     */
    fun pauseOnLifecycle(nowMs: Long): ChessClockState =
        if (phase == ClockPhase.RUNNING) togglePause(nowMs) else this

    companion object {
        /**
         * Formato visual exacto de la captura (`9:51`, `10:00`, `0:00`).
         */
        fun formatRemainingMs(ms: Long): String {
            val safe = ms.coerceAtLeast(0L)
            val totalSecs = if (safe == 0L) 0L else (safe + 999L) / 1000L
            val mins = totalSecs / 60L
            val secs = totalSecs % 60L
            return String.format(java.util.Locale.US, "%d:%02d", mins, secs)
        }
    }
}
