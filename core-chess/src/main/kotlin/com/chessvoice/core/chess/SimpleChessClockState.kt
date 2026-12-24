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
        val DEFAULT: ClockPreset = ALL[2] // 5+0
    }
}

/**
 * Máquina de estados pura del reloj de torneo con delta monotónico (`elapsedRealtime()`),
 * incremento Fischer, detección de bandera en `0 ms` y conteo de jugadas por lado.
 */
data class ChessClockState(
    val preset: ClockPreset = ClockPreset.DEFAULT,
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
    fun remainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteRemainingMs else blackRemainingMs

    fun movesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteMoves else blackMoves

    fun selectPreset(newPreset: ClockPreset): ChessClockState =
        ChessClockState(preset = newPreset, muted = muted)

    fun reset(): ChessClockState =
        ChessClockState(preset = preset, muted = muted)

    fun toggleMuted(): ChessClockState =
        copy(muted = !muted)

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
     * - Si está `RUNNING` y `side == activeSide`: aplica delta, suma incremento Fischer a `side`,
     *   incrementa su contador de jugadas y pasa el turno a `side.other()`.
     */
    fun tapSide(side: ClockSide, nowMs: Long): ChessClockState {
        return when (phase) {
            ClockPhase.READY -> copy(
                activeSide = side.other(),
                phase = ClockPhase.RUNNING,
                lastTickAtMs = nowMs
            )
            ClockPhase.RUNNING -> {
                if (activeSide != side) return this
                val afterTick = tick(nowMs)
                if (afterTick.phase == ClockPhase.FLAGGED) return afterTick
                val nextSide = side.other()
                if (side == ClockSide.WHITE) {
                    afterTick.copy(
                        whiteRemainingMs = afterTick.whiteRemainingMs + preset.incrementMs,
                        whiteMoves = afterTick.whiteMoves + 1,
                        activeSide = nextSide,
                        lastTickAtMs = nowMs
                    )
                } else {
                    afterTick.copy(
                        blackRemainingMs = afterTick.blackRemainingMs + preset.incrementMs,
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
        fun formatRemainingMs(ms: Long): String {
            val safe = ms.coerceAtLeast(0L)
            if (safe < 10_000L) {
                val secs = safe / 1000L
                val tenths = (safe % 1000L) / 100L
                return String.format(java.util.Locale.US, "%d.%d", secs, tenths)
            }
            val totalSecs = (safe + 999L) / 1000L
            val mins = totalSecs / 60L
            val secs = totalSecs % 60L
            return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
