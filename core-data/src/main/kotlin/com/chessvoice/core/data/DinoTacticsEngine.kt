package com.chessvoice.core.data

import kotlinx.serialization.Serializable

/**
 * Modos oficiales de **Dino Tácticas** (AUT-CHESSVOICE-20).
 */
enum class DinoTacticsMode(val labelEs: String) {
    COMPETITIVE("Competitivo"),
    FREE_TRAINING("Entrenamiento libre")
}

/**
 * Registro oficial de un resultado en una tarea (local o ranking mundial).
 */
@Serializable
data class DinoTaskRecord(
    val taskId: String,
    val nickname: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long,
    val recordedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isPerfectRun: Boolean
        get() = totalCount > 0 && completedCount >= totalCount && livesLeft == 3
}

/**
 * Comparador oficial e innegociable del Ranking mundial de Dino Tácticas:
 * 1. Mayor progreso (`completedCount` DESC).
 * 2. Mayor cantidad de vidas restantes (`livesLeft` DESC).
 * 3. Menor tiempo acumulado (`elapsedMs` ASC).
 */
object DinoRankingComparator : Comparator<DinoTaskRecord> {
    override fun compare(a: DinoTaskRecord, b: DinoTaskRecord): Int {
        val byProgress = b.completedCount.compareTo(a.completedCount)
        if (byProgress != 0) return byProgress
        val byLives = b.livesLeft.compareTo(a.livesLeft)
        if (byLives != 0) return byLives
        return a.elapsedMs.compareTo(b.elapsedMs)
    }

    /** Devuelve `true` si `candidate` supera estrictamente a `existing`. */
    fun isBetter(candidate: DinoTaskRecord, existing: DinoTaskRecord?): Boolean {
        if (existing == null) return true
        return compare(candidate, existing) < 0
    }
}

/**
 * Estado inmutable de una sesión activa de Dino Tácticas.
 * Garantías oficiales en modo `COMPETITIVE`:
 * - Empieza con 3 vidas.
 * - Un error resta 1 vida y regresa al ejercicio índice `0` (ejercicio #1), incluso desde el último.
 * - `elapsedMs` es monotónico y **NUNCA** se reinicia al perder una vida.
 * - `hintsAllowed` es siempre `false` en `COMPETITIVE`.
 */
data class DinoTacticsSessionState(
    val taskId: String,
    val mode: DinoTacticsMode,
    val totalCount: Int,
    val currentIndex: Int = 0,
    val maxCompletedCount: Int = 0,
    val livesLeft: Int = MAX_LIVES,
    val elapsedMs: Long = 0L,
    val finished: Boolean = false,
    val errorResetTriggered: Boolean = false,
    val wrongExerciseIndexes: Set<Int> = emptySet(),
    val lastFeedbackEs: String = ""
) {
    val hintsAllowed: Boolean get() = mode == DinoTacticsMode.FREE_TRAINING
    val completedCount: Int get() = maxCompletedCount.coerceIn(0, totalCount)

    fun addElapsed(deltaMs: Long): DinoTacticsSessionState {
        if (finished || deltaMs <= 0L) return this
        return copy(elapsedMs = elapsedMs + deltaMs)
    }

    fun onExerciseSolved(): DinoTacticsSessionState {
        if (finished) return this
        val nextIdx = currentIndex + 1
        val nextBest = maxOf(maxCompletedCount, nextIdx).coerceAtMost(totalCount)
        val completedAll = nextIdx >= totalCount
        return copy(
            currentIndex = if (completedAll) currentIndex else nextIdx,
            maxCompletedCount = nextBest,
            finished = completedAll,
            errorResetTriggered = false,
            lastFeedbackEs = if (completedAll) {
                "¡Tarea completada ($nextBest/$totalCount)!"
            } else {
                "¡Correcto! Pasas al ejercicio ${nextIdx + 1} de $totalCount."
            }
        )
    }

    fun onWrongMove(): DinoTacticsSessionState {
        if (finished) return this
        val nextWrong = wrongExerciseIndexes + currentIndex
        if (mode == DinoTacticsMode.FREE_TRAINING) {
            return copy(
                wrongExerciseIndexes = nextWrong,
                errorResetTriggered = false,
                lastFeedbackEs = "No es la jugada correcta. Inténtalo de nuevo o usa una pista."
            )
        }
        val nextLives = (livesLeft - 1).coerceAtLeast(0)
        if (nextLives == 0) {
            return copy(
                livesLeft = 0,
                finished = true,
                wrongExerciseIndexes = nextWrong,
                errorResetTriggered = false,
                lastFeedbackEs = "Sin vidas restantes. Resultado registrado: $completedCount/$totalCount."
            )
        }
        return copy(
            currentIndex = 0, // REGLA OFICIAL: regreso obligatorio al ejercicio 1 incluso desde el último
            livesLeft = nextLives,
            wrongExerciseIndexes = nextWrong,
            errorResetTriggered = true,
            lastFeedbackEs = "Perdiste 1 vida — vuelves al ejercicio 1 · El tiempo sigue corriendo."
        )
    }

    fun canRequestHint(): Boolean = hintsAllowed && !finished

    fun toTaskRecord(nickname: String, timestampMs: Long = System.currentTimeMillis()): DinoTaskRecord =
        DinoTaskRecord(
            taskId = taskId,
            nickname = sanitizeNickname(nickname),
            completedCount = completedCount,
            totalCount = totalCount,
            livesLeft = livesLeft.coerceIn(0, MAX_LIVES),
            elapsedMs = elapsedMs.coerceAtLeast(1L),
            recordedAtEpochMs = timestampMs
        )

    companion object {
        const val MAX_LIVES = 3

        /**
         * Baraja el orden de los ejercicios de una tarea PGN para una nueva sesión (AUT-CHESSVOICE-21).
         * Mantiene el conteo total exacto `N` sin duplicar ni omitir ejercicios.
         */
        fun shuffleExercises(
            exercises: List<DinoExercise>,
            random: kotlin.random.Random = kotlin.random.Random.Default
        ): List<DinoExercise> = exercises.shuffled(random)

        fun sanitizeNickname(raw: String): String {
            val cleaned = raw.trim().replace(Regex("""[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñ_\- ]"""), "").take(20).trim()
            return if (cleaned.length >= 3) cleaned else "Jugador"
        }
    }
}
