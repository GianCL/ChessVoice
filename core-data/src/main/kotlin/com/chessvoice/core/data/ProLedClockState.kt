package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.ClockTimeSystem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Sistemas de reloj soportados en el Reloj Pro LED de torneo (`AUT-100`).
 * Mantiene `core-chess` (`SimpleChessClockState.kt`) 100 % intacto.
 */
@Serializable
enum class ClockSystemType(
    val labelEs: String,
    val shortTagEs: String
) {
    FISCHER("Fischer", "Fischer"),
    SIMPLE_DELAY("Delay simple", "Retardo"),
    BRONSTEIN("Bronstein", "Bronstein"),
    BYO_YOMI("Byo-yomi", "Byo-yomi"),
    HOURGLASS("Reloj de arena", "Arena"),
    UNLIMITED("Ilimitado", "Libre")
}

/**
 * 4 temas visuales LED para el reloj gigante de torneo (`AUT-100`).
 */
@Serializable
enum class ClockVisualTheme(val labelEs: String) {
    AMBER_PRO("Ámbar Torneo"),
    OLED_PURE("OLED Puro"),
    RETRO_GREEN("Verde Retro"),
    TOURNAMENT_RED("Rojo Nocturno")
}

/**
 * Intensidad háptica al presionar el panel del reloj.
 */
@Serializable
enum class ClockVibrationLevel(
    val labelEs: String,
    val durationMs: Long
) {
    OFF("Apagada", 0L),
    SOFT("Suave", 28L),
    STRONG("Fuerte", 70L);

    fun next(): ClockVibrationLevel = when (this) {
        OFF -> SOFT
        SOFT -> STRONG
        STRONG -> OFF
    }
}

/**
 * Configuración independiente por lado (soporta tiempos asimétricos Blancas ≠ Negras).
 */
@Serializable
data class ClockSideConfig(
    val baseMs: Long = 10 * 60_000L,
    val incrementOrDelayMs: Long = 0L,
    val byoYomiPeriodMs: Long = 30_000L,
    val byoYomiPeriods: Int = 3
) {
    val safeBaseMs: Long get() = baseMs.coerceIn(0L, MAX_BASE_MS)
    val safeIncrementOrDelayMs: Long get() = incrementOrDelayMs.coerceIn(0L, MAX_INC_OR_DELAY_MS)
    val safeByoYomiPeriodMs: Long get() = byoYomiPeriodMs.coerceIn(5_000L, 5 * 60_000L)
    val safeByoYomiPeriods: Int get() = byoYomiPeriods.coerceIn(1, 9)

    val baseMinutes: Int get() = (safeBaseMs / 60_000L).toInt()
    val incrementOrDelaySeconds: Int get() = (safeIncrementOrDelayMs / 1_000L).toInt()
    val byoYomiPeriodSeconds: Int get() = (safeByoYomiPeriodMs / 1_000L).toInt()

    fun presetLabel(): String = "${baseMinutes}+${incrementOrDelaySeconds}"

    fun ruleLabel(system: ClockSystemType): String = when (system) {
        ClockSystemType.FISCHER -> if (safeIncrementOrDelayMs > 0L) "+${incrementOrDelaySeconds} s · Fischer" else "Muerte súbita"
        ClockSystemType.SIMPLE_DELAY -> "Retardo ${incrementOrDelaySeconds} s"
        ClockSystemType.BRONSTEIN -> "Bronstein ${incrementOrDelaySeconds} s"
        ClockSystemType.BYO_YOMI -> "${safeByoYomiPeriods}×${byoYomiPeriodSeconds} s · Byo-yomi"
        ClockSystemType.HOURGLASS -> "Arena"
        ClockSystemType.UNLIMITED -> "∞ Libre"
    }

    companion object {
        const val MAX_BASE_MS: Long = 180L * 60_000L
        const val MAX_INC_OR_DELAY_MS: Long = 60_000L
    }
}

/**
 * Preferencias persistentes del Reloj Pro LED (independientes de `AppPreferences`).
 */
@Serializable
data class ProLedClockSettings(
    val system: ClockSystemType = ClockSystemType.FISCHER,
    val visualTheme: ClockVisualTheme = ClockVisualTheme.AMBER_PRO,
    val asymmetric: Boolean = false,
    val whiteConfig: ClockSideConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
    val blackConfig: ClockSideConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
    val showTenthsUnder20s: Boolean = true,
    val italicSlantEnabled: Boolean = true,
    val verticalDisplay: Boolean = false,
    val soundsEnabled: Boolean = true,
    val final10sBeepEnabled: Boolean = false,
    val vibrationLevel: ClockVibrationLevel = ClockVibrationLevel.STRONG,
    val allowClicksEverywhere: Boolean = false,
    val sidesSwapped: Boolean = false
) {
    fun configFor(side: ClockSide): ClockSideConfig =
        if (!asymmetric || side == ClockSide.WHITE) whiteConfig else blackConfig
}

/**
 * Partes formateadas del display 7-segmentos para evitar saltos horizontales al mostrar décimas.
 */
data class FormattedClockDisplay(
    val mainText: String,
    val tenthsText: String? = null,
    val showsHours: Boolean = false
) {
    val combinedText: String
        get() = if (tenthsText != null) "$mainText.$tenthsText" else mainText
}

/**
 * Máquina de estados pura JVM del Reloj Pro LED de torneo (`AUT-100`).
 * Soporta `FISCHER`, `SIMPLE_DELAY`, `BRONSTEIN`, `BYO_YOMI`, `HOURGLASS`, `UNLIMITED`,
 * tiempos asimétricos, ajuste arbitral en pausa y conversión limpia con `ChessClockState`.
 */
data class ProLedClockState(
    val settings: ProLedClockSettings = ProLedClockSettings(),
    val whiteRemainingMs: Long = settings.configFor(ClockSide.WHITE).safeBaseMs,
    val blackRemainingMs: Long = settings.configFor(ClockSide.BLACK).safeBaseMs,
    val whiteDelayRemainingMs: Long = initialDelayFor(settings, ClockSide.WHITE),
    val blackDelayRemainingMs: Long = initialDelayFor(settings, ClockSide.BLACK),
    val whiteBronsteinUsedMs: Long = 0L,
    val blackBronsteinUsedMs: Long = 0L,
    val whitePeriodsLeft: Int = settings.configFor(ClockSide.WHITE).safeByoYomiPeriods,
    val blackPeriodsLeft: Int = settings.configFor(ClockSide.BLACK).safeByoYomiPeriods,
    val whiteInByoYomi: Boolean = settings.system == ClockSystemType.BYO_YOMI && settings.configFor(ClockSide.WHITE).safeBaseMs == 0L,
    val blackInByoYomi: Boolean = settings.system == ClockSystemType.BYO_YOMI && settings.configFor(ClockSide.BLACK).safeBaseMs == 0L,
    val activeSide: ClockSide? = null,
    val phase: ClockPhase = ClockPhase.READY,
    val whiteMoves: Int = 0,
    val blackMoves: Int = 0,
    val flaggedSide: ClockSide? = null,
    val lastTickAtMs: Long? = null,
    val arbiterPaused: Boolean = false,
    val arbiterPauseCount: Int = 0
) {
    val isFlagLocked: Boolean
        get() = phase == ClockPhase.FLAGGED && flaggedSide != null

    val canAdjustArbitral: Boolean
        get() = !isFlagLocked && (phase == ClockPhase.PAUSED || phase == ClockPhase.READY)

    fun remainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteRemainingMs else blackRemainingMs

    fun delayRemainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteDelayRemainingMs else blackDelayRemainingMs

    fun periodsLeft(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whitePeriodsLeft else blackPeriodsLeft

    fun isInByoYomi(side: ClockSide): Boolean =
        settings.system == ClockSystemType.BYO_YOMI &&
            if (side == ClockSide.WHITE) whiteInByoYomi else blackInByoYomi

    fun movesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteMoves else blackMoves

    fun isLowTime(side: ClockSide): Boolean =
        settings.system != ClockSystemType.UNLIMITED &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..LOW_TIME_MS

    fun isCriticalTime(side: ClockSide): Boolean =
        settings.system != ClockSystemType.UNLIMITED &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..CRITICAL_TIME_MS

    fun shouldShowTenths(side: ClockSide): Boolean =
        settings.showTenthsUnder20s &&
            settings.system != ClockSystemType.UNLIMITED &&
            remainingMs(side) in 0L until LOW_TIME_MS

    fun delayProgressFraction(side: ClockSide): Float {
        if (settings.system != ClockSystemType.SIMPLE_DELAY && settings.system != ClockSystemType.BRONSTEIN) return 0f
        val maxDelay = settings.configFor(side).safeIncrementOrDelayMs
        if (maxDelay <= 0L) return 0f
        val remaining = when (settings.system) {
            ClockSystemType.SIMPLE_DELAY -> delayRemainingMs(side)
            ClockSystemType.BRONSTEIN -> {
                val used = if (side == ClockSide.WHITE) whiteBronsteinUsedMs else blackBronsteinUsedMs
                (maxDelay - used).coerceIn(0L, maxDelay)
            }
            else -> 0L
        }
        return (remaining.toFloat() / maxDelay.toFloat()).coerceIn(0f, 1f)
    }

    fun ruleLabelFor(side: ClockSide): String {
        val base = settings.configFor(side).ruleLabel(settings.system)
        return if (settings.asymmetric && settings.system != ClockSystemType.UNLIMITED) "$base · Asim." else base
    }

    fun startIfReady(nowMs: Long): ProLedClockState =
        if (phase == ClockPhase.READY) {
            copy(
                activeSide = ClockSide.WHITE,
                phase = ClockPhase.RUNNING,
                lastTickAtMs = nowMs
            )
        } else {
            this
        }

    fun tick(nowMs: Long): ProLedClockState {
        if (phase != ClockPhase.RUNNING) return this
        val side = activeSide ?: return this
        val last = lastTickAtMs ?: return copy(lastTickAtMs = nowMs)
        val delta = (nowMs - last).coerceAtLeast(0L)
        if (delta == 0L) return this

        return when (settings.system) {
            ClockSystemType.UNLIMITED -> copy(lastTickAtMs = nowMs)
            ClockSystemType.FISCHER -> tickStandard(side, delta, nowMs)
            ClockSystemType.SIMPLE_DELAY -> tickSimpleDelay(side, delta, nowMs)
            ClockSystemType.BRONSTEIN -> tickBronstein(side, delta, nowMs)
            ClockSystemType.BYO_YOMI -> tickByoYomi(side, delta, nowMs)
            ClockSystemType.HOURGLASS -> tickHourglass(side, delta, nowMs)
        }
    }

    fun tapSide(side: ClockSide, nowMs: Long): ProLedClockState {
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
                afterTick.completeTurn(turnSide, nowMs)
            }
            ClockPhase.PAUSED, ClockPhase.FLAGGED -> this
        }
    }

    fun togglePause(nowMs: Long): ProLedClockState = when (phase) {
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

    fun toggleArbiterPause(nowMs: Long): ProLedClockState = when {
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

    fun pauseOnLifecycle(nowMs: Long): ProLedClockState =
        if (phase == ClockPhase.RUNNING) togglePause(nowMs) else this

    /**
     * Ajuste arbitral de tiempo (`±1 s`, `±10 s`, `±1 min`).
     * Permitido exclusivamente en `PAUSED` o `READY` (bloqueado en `RUNNING` y `FLAGGED`).
     */
    fun adjustTime(side: ClockSide, deltaMs: Long): ProLedClockState {
        if (!canAdjustArbitral || settings.system == ClockSystemType.UNLIMITED || deltaMs == 0L) return this
        val current = remainingMs(side)
        val next = (current + deltaMs).coerceIn(MIN_ARBITRAL_MS, ClockSideConfig.MAX_BASE_MS)
        return if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = next)
        } else {
            copy(blackRemainingMs = next)
        }
    }

    fun reset(): ProLedClockState = fromSettings(settings)

    fun swapSides(): ProLedClockState =
        copy(settings = settings.copy(sidesSwapped = !settings.sidesSwapped))

    fun selectSystem(system: ClockSystemType): ProLedClockState {
        val nextSettings = settings.copy(system = system)
        return fromSettings(nextSettings)
    }

    fun applyTimeControlPreset(preset: TimeControlPreset): ProLedClockState {
        if (preset.isUnlimited) {
            return fromSettings(settings.copy(system = ClockSystemType.UNLIMITED))
        }
        val nextSystem = if (settings.system == ClockSystemType.UNLIMITED) {
            ClockSystemType.FISCHER
        } else {
            settings.system
        }
        val nextCfg = ClockSideConfig(
            baseMs = preset.baseMs,
            incrementOrDelayMs = preset.incrementMs,
            byoYomiPeriodMs = settings.whiteConfig.safeByoYomiPeriodMs,
            byoYomiPeriods = settings.whiteConfig.safeByoYomiPeriods
        )
        return fromSettings(
            settings.copy(
                system = nextSystem,
                asymmetric = false,
                whiteConfig = nextCfg,
                blackConfig = nextCfg
            )
        )
    }

    fun updateSideConfig(side: ClockSide, transform: (ClockSideConfig) -> ClockSideConfig): ProLedClockState {
        val nextSettings = if (!settings.asymmetric) {
            val updated = transform(settings.whiteConfig)
            settings.copy(whiteConfig = updated, blackConfig = updated)
        } else if (side == ClockSide.WHITE) {
            settings.copy(whiteConfig = transform(settings.whiteConfig))
        } else {
            settings.copy(blackConfig = transform(settings.blackConfig))
        }
        return fromSettings(nextSettings)
    }

    fun updateSettings(
        resetTimes: Boolean = false,
        transform: (ProLedClockSettings) -> ProLedClockSettings
    ): ProLedClockState {
        val next = transform(settings)
        return if (resetTimes) fromSettings(next) else copy(settings = next)
    }

    fun currentTimeControlPreset(): TimeControlPreset =
        if (settings.system == ClockSystemType.UNLIMITED) {
            TimeControlPreset.UNLIMITED
        } else {
            val cfg = settings.whiteConfig
            TimeControlPreset(
                baseMinutes = cfg.baseMinutes.coerceIn(TimeControlPreset.MIN_MINUTES, TimeControlPreset.MAX_MINUTES),
                incrementSeconds = cfg.incrementOrDelaySeconds.coerceIn(TimeControlPreset.MIN_INCREMENT, TimeControlPreset.MAX_INCREMENT),
                isUnlimited = false
            )
        }

    /**
     * Proyección hacia `ChessClockState` para mantener 100 % sincronizados
     * `OtbMiniClockStrip` y `sharedOtbClock` sin tocar `core-chess`.
     */
    fun toChessClockState(previous: ChessClockState = ChessClockState()): ChessClockState {
        val wCfg = settings.configFor(ClockSide.WHITE)
        val label = if (settings.system == ClockSystemType.UNLIMITED) "∞" else wCfg.presetLabel()
        val preset = ClockPreset(
            id = label,
            label = label,
            baseMs = wCfg.safeBaseMs.coerceAtLeast(if (settings.system == ClockSystemType.UNLIMITED) 0L else 60_000L),
            incrementMs = if (settings.system == ClockSystemType.FISCHER) wCfg.safeIncrementOrDelayMs else 0L
        )
        val mappedSystem = when (settings.system) {
            ClockSystemType.FISCHER -> if (wCfg.safeIncrementOrDelayMs > 0L) ClockTimeSystem.FISCHER else ClockTimeSystem.SUDDEN_DEATH
            else -> ClockTimeSystem.SUDDEN_DEATH
        }
        return previous.copy(
            preset = preset,
            settings = previous.settings.copy(
                timeSystem = mappedSystem,
                soundsEnabled = settings.soundsEnabled,
                vibratorEnabled = settings.vibrationLevel != ClockVibrationLevel.OFF,
                verticalDisplay = settings.verticalDisplay,
                allowClicksEverywhere = settings.allowClicksEverywhere
            ),
            whiteRemainingMs = whiteRemainingMs,
            blackRemainingMs = blackRemainingMs,
            activeSide = activeSide,
            phase = phase,
            whiteMoves = whiteMoves,
            blackMoves = blackMoves,
            flaggedSide = flaggedSide,
            lastTickAtMs = lastTickAtMs,
            muted = !settings.soundsEnabled && settings.vibrationLevel == ClockVibrationLevel.OFF,
            arbiterPaused = arbiterPaused,
            arbiterPauseCount = arbiterPauseCount
        )
    }

    private fun completeTurn(turnSide: ClockSide, nowMs: Long): ProLedClockState {
        val cfg = settings.configFor(turnSide)
        val nextSide = turnSide.other()
        val nextCfg = settings.configFor(nextSide)
        val nextDelay = if (settings.system == ClockSystemType.SIMPLE_DELAY) nextCfg.safeIncrementOrDelayMs else 0L

        return when (turnSide) {
            ClockSide.WHITE -> {
                val nextW = when (settings.system) {
                    ClockSystemType.FISCHER -> whiteRemainingMs + cfg.safeIncrementOrDelayMs
                    ClockSystemType.BRONSTEIN -> whiteRemainingMs + minOf(whiteBronsteinUsedMs, cfg.safeIncrementOrDelayMs)
                    ClockSystemType.BYO_YOMI -> if (whiteInByoYomi && whitePeriodsLeft > 0) cfg.safeByoYomiPeriodMs else whiteRemainingMs
                    ClockSystemType.SIMPLE_DELAY, ClockSystemType.HOURGLASS, ClockSystemType.UNLIMITED -> whiteRemainingMs
                }
                copy(
                    whiteRemainingMs = nextW,
                    whiteDelayRemainingMs = 0L,
                    blackDelayRemainingMs = nextDelay,
                    whiteBronsteinUsedMs = 0L,
                    whiteMoves = whiteMoves + 1,
                    activeSide = nextSide,
                    lastTickAtMs = nowMs
                )
            }
            ClockSide.BLACK -> {
                val nextB = when (settings.system) {
                    ClockSystemType.FISCHER -> blackRemainingMs + cfg.safeIncrementOrDelayMs
                    ClockSystemType.BRONSTEIN -> blackRemainingMs + minOf(blackBronsteinUsedMs, cfg.safeIncrementOrDelayMs)
                    ClockSystemType.BYO_YOMI -> if (blackInByoYomi && blackPeriodsLeft > 0) cfg.safeByoYomiPeriodMs else blackRemainingMs
                    ClockSystemType.SIMPLE_DELAY, ClockSystemType.HOURGLASS, ClockSystemType.UNLIMITED -> blackRemainingMs
                }
                copy(
                    blackRemainingMs = nextB,
                    blackDelayRemainingMs = 0L,
                    whiteDelayRemainingMs = nextDelay,
                    blackBronsteinUsedMs = 0L,
                    blackMoves = blackMoves + 1,
                    activeSide = nextSide,
                    lastTickAtMs = nowMs
                )
            }
        }
    }

    private fun tickStandard(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val next = (remainingMs(side) - delta).coerceAtLeast(0L)
        val updated = if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = next, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = next, lastTickAtMs = nowMs)
        }
        return if (next == 0L) {
            updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null)
        } else {
            updated
        }
    }

    private fun tickSimpleDelay(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val delayLeft = delayRemainingMs(side)
        val consumedDelay = minOf(delayLeft, delta)
        val newDelay = delayLeft - consumedDelay
        val overflow = delta - consumedDelay
        val nextBase = (remainingMs(side) - overflow).coerceAtLeast(0L)
        val updated = if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = nextBase, whiteDelayRemainingMs = newDelay, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = nextBase, blackDelayRemainingMs = newDelay, lastTickAtMs = nowMs)
        }
        return if (nextBase == 0L) {
            updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null)
        } else {
            updated
        }
    }

    private fun tickBronstein(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val cap = settings.configFor(side).safeIncrementOrDelayMs
        val currentBase = remainingMs(side)
        val actual = minOf(delta, currentBase)
        val nextBase = currentBase - actual
        return if (side == ClockSide.WHITE) {
            val nextUsed = (whiteBronsteinUsedMs + actual).coerceAtMost(cap)
            val updated = copy(whiteRemainingMs = nextBase, whiteBronsteinUsedMs = nextUsed, lastTickAtMs = nowMs)
            if (nextBase == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null) else updated
        } else {
            val nextUsed = (blackBronsteinUsedMs + actual).coerceAtMost(cap)
            val updated = copy(blackRemainingMs = nextBase, blackBronsteinUsedMs = nextUsed, lastTickAtMs = nowMs)
            if (nextBase == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null) else updated
        }
    }

    private fun tickByoYomi(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val cfg = settings.configFor(side)
        val periodMs = cfg.safeByoYomiPeriodMs
        var rem = remainingMs(side) - delta
        var periods = periodsLeft(side)
        var inByo = isInByoYomi(side)

        if (rem > 0L) {
            return if (side == ClockSide.WHITE) {
                copy(whiteRemainingMs = rem, lastTickAtMs = nowMs)
            } else {
                copy(blackRemainingMs = rem, lastTickAtMs = nowMs)
            }
        }

        // Al agotar tiempo principal entra al primer período; luego consume períodos hasta bandera.
        while (rem <= 0L) {
            if (!inByo) {
                inByo = true
                rem += periodMs
            } else {
                periods -= 1
                if (periods <= 0) {
                    return if (side == ClockSide.WHITE) {
                        copy(
                            whiteRemainingMs = 0L,
                            whitePeriodsLeft = 0,
                            whiteInByoYomi = true,
                            phase = ClockPhase.FLAGGED,
                            flaggedSide = ClockSide.WHITE,
                            lastTickAtMs = null
                        )
                    } else {
                        copy(
                            blackRemainingMs = 0L,
                            blackPeriodsLeft = 0,
                            blackInByoYomi = true,
                            phase = ClockPhase.FLAGGED,
                            flaggedSide = ClockSide.BLACK,
                            lastTickAtMs = null
                        )
                    }
                }
                rem += periodMs
            }
        }

        return if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = rem, whitePeriodsLeft = periods, whiteInByoYomi = inByo, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = rem, blackPeriodsLeft = periods, blackInByoYomi = inByo, lastTickAtMs = nowMs)
        }
    }

    private fun tickHourglass(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val actual = minOf(delta, remainingMs(side))
        return if (side == ClockSide.WHITE) {
            val nextW = whiteRemainingMs - actual
            val nextB = (blackRemainingMs + actual).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
            val updated = copy(whiteRemainingMs = nextW, blackRemainingMs = nextB, lastTickAtMs = nowMs)
            if (nextW == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.WHITE, lastTickAtMs = null) else updated
        } else {
            val nextB = blackRemainingMs - actual
            val nextW = (whiteRemainingMs + actual).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
            val updated = copy(whiteRemainingMs = nextW, blackRemainingMs = nextB, lastTickAtMs = nowMs)
            if (nextB == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.BLACK, lastTickAtMs = null) else updated
        }
    }

    companion object {
        const val LOW_TIME_MS: Long = 20_000L
        const val CRITICAL_TIME_MS: Long = 10_000L
        private const val MIN_ARBITRAL_MS: Long = 1_000L

        private fun initialDelayFor(settings: ProLedClockSettings, side: ClockSide): Long =
            if (settings.system == ClockSystemType.SIMPLE_DELAY) settings.configFor(side).safeIncrementOrDelayMs else 0L

        fun fromSettings(settings: ProLedClockSettings): ProLedClockState {
            val wCfg = settings.configFor(ClockSide.WHITE)
            val bCfg = settings.configFor(ClockSide.BLACK)
            val wStart = if (settings.system == ClockSystemType.BYO_YOMI && wCfg.safeBaseMs == 0L) wCfg.safeByoYomiPeriodMs else wCfg.safeBaseMs
            val bStart = if (settings.system == ClockSystemType.BYO_YOMI && bCfg.safeBaseMs == 0L) bCfg.safeByoYomiPeriodMs else bCfg.safeBaseMs
            return ProLedClockState(
                settings = settings,
                whiteRemainingMs = wStart,
                blackRemainingMs = bStart,
                whiteDelayRemainingMs = initialDelayFor(settings, ClockSide.WHITE),
                blackDelayRemainingMs = initialDelayFor(settings, ClockSide.BLACK),
                whitePeriodsLeft = wCfg.safeByoYomiPeriods,
                blackPeriodsLeft = bCfg.safeByoYomiPeriods
            )
        }

        fun fromChessClockState(
            clock: ChessClockState,
            visualSettings: ProLedClockSettings = ProLedClockSettings()
        ): ProLedClockState {
            val baseCfg = ClockSideConfig(
                baseMs = clock.preset.baseMs,
                incrementOrDelayMs = clock.effectiveIncrementMs,
                byoYomiPeriodMs = visualSettings.whiteConfig.safeByoYomiPeriodMs,
                byoYomiPeriods = visualSettings.whiteConfig.safeByoYomiPeriods
            )
            val merged = visualSettings.copy(
                system = if (clock.preset.baseMs == 0L && clock.effectiveIncrementMs == 0L) ClockSystemType.UNLIMITED else ClockSystemType.FISCHER,
                asymmetric = false,
                whiteConfig = baseCfg,
                blackConfig = baseCfg,
                soundsEnabled = clock.settings.soundsEnabled && !clock.muted,
                vibrationLevel = if (clock.settings.vibratorEnabled && !clock.muted) {
                    if (visualSettings.vibrationLevel == ClockVibrationLevel.OFF) ClockVibrationLevel.STRONG else visualSettings.vibrationLevel
                } else {
                    ClockVibrationLevel.OFF
                },
                verticalDisplay = clock.settings.verticalDisplay,
                allowClicksEverywhere = clock.settings.allowClicksEverywhere
            )
            return ProLedClockState(
                settings = merged,
                whiteRemainingMs = clock.whiteRemainingMs,
                blackRemainingMs = clock.blackRemainingMs,
                activeSide = clock.activeSide,
                phase = clock.phase,
                whiteMoves = clock.whiteMoves,
                blackMoves = clock.blackMoves,
                flaggedSide = clock.flaggedSide,
                lastTickAtMs = clock.lastTickAtMs,
                arbiterPaused = clock.arbiterPaused,
                arbiterPauseCount = clock.arbiterPauseCount
            )
        }

        /**
         * Formato estructurado sin saltos de layout:
         * - `< 20 s` con `showTenths == true`: `SS.d` (ej. `19.9`, `05.2`, `00.0`).
         * - `>= 1 h`: `H:MM:SS`.
         * - `>= 10 min`: `MM:SS`.
         * - `< 10 min`: `M:SS`.
         */
        fun formatClockParts(ms: Long, showTenths: Boolean): FormattedClockDisplay {
            val safe = ms.coerceAtLeast(0L)
            if (showTenths && safe < LOW_TIME_MS) {
                val totalTenths = safe / 100L
                val secs = totalTenths / 10L
                val tenths = totalTenths % 10L
                return FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%02d", secs),
                    tenthsText = tenths.toString(),
                    showsHours = false
                )
            }
            val totalSecs = if (safe == 0L) 0L else (safe + 999L) / 1000L
            val hours = totalSecs / 3_600L
            val mins = (totalSecs % 3_600L) / 60L
            val secs = totalSecs % 60L
            return if (hours > 0L) {
                FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs),
                    tenthsText = null,
                    showsHours = true
                )
            } else {
                FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%d:%02d", mins, secs),
                    tenthsText = null,
                    showsHours = false
                )
            }
        }
    }
}

/**
 * Serialización JSON retrocompatible (`ignoreUnknownKeys = true`).
 */
object ProLedClockPrefsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(settings: ProLedClockSettings): String = json.encodeToString(settings)

    fun decode(raw: String?): ProLedClockSettings =
        if (raw.isNullOrBlank()) {
            ProLedClockSettings()
        } else {
            runCatching { json.decodeFromString<ProLedClockSettings>(raw) }
                .getOrDefault(ProLedClockSettings())
        }
}
