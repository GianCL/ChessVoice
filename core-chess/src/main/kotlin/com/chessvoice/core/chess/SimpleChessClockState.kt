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
    val muted: Boolean = false
) {
    val effectiveIncrementMs: Long
        get() = if (settings.timeSystem == ClockTimeSystem.FISCHER) preset.incrementMs.coerceAtLeast(0L) else 0L

    fun remainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteRemainingMs else blackRemainingMs

    fun movesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteMoves else blackMoves

    fun isInMainTimeWarning(side: ClockSide): Boolean =
        settings.mainTimeWarningEnabled &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..ClockSettings.MAIN_TIME_WARNING_MS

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
                lastTickAtMs = null
            )
        }
        ClockPhase.PAUSED -> copy(
            phase = ClockPhase.RUNNING,
            lastTickAtMs = nowMs
        )
        ClockPhase.READY, ClockPhase.FLAGGED -> this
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
