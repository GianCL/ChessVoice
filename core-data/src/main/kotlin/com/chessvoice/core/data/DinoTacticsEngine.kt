package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import java.text.Normalizer

/**
 * Modos oficiales de **Dino Tácticas** (AUT-CHESSVOICE-20).
 */
enum class DinoTacticsMode(val labelEs: String) {
    COMPETITIVE("Competitivo"),
    FREE_TRAINING("Entrenamiento libre")
}

/**
 * 4 ámbitos oficiales del Ranking de Dino Tácticas (AUT-CHESSVOICE-22).
 */
enum class DinoRankingScope(val apiKey: String, val labelEs: String) {
    LOCAL("local", "Local"),
    CITY("city", "Ciudad"),
    COUNTRY("country", "País"),
    GLOBAL("global", "Mundial")
}

/**
 * Registro oficial de un resultado en una tarea (local o ranking online).
 */
@Serializable
data class DinoTaskRecord(
    val taskId: String,
    val nickname: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long,
    val recordedAtEpochMs: Long = System.currentTimeMillis(),
    val playerId: String = "",
    val countryCode: String = "PE",
    val city: String = "Lima",
    val email: String = "",
    val fullName: String = "",
    val displayName: String = "",
    val age: Int = 0,
    val category: String = "Libre",
    val academy: String = PlayerProfileState.DEFAULT_ACADEMY,
    val givenNames: String = "",
    val paternalSurname: String = "",
    val maternalSurname: String = "",
    val fideId: String = "",
    val fideTitle: String = ""
) {
    val publicName: String
        get() = displayName.ifBlank {
            if (fullName.isNotBlank()) PlayerProfileState.formatPublicDisplayName(fullName) else nickname
        }
    val isPerfectRun: Boolean
        get() = totalCount > 0 && completedCount >= totalCount && livesLeft == 3

    val cityNorm: String
        get() = DinoRankingComparator.normalizeCity(city)
}

/**
 * Comparador oficial e innegociable del Ranking de Dino Tácticas:
 * 1. Mayor progreso (`completedCount` DESC).
 * 2. Mayor cantidad de vidas restantes (`livesLeft` DESC).
 * 3. Menor tiempo acumulado (`elapsedMs` ASC).
 * 4. Desempate estable (`recordedAtEpochMs` ASC: quien logró primero la marca).
 */
object DinoRankingComparator : Comparator<DinoTaskRecord> {
    const val MAX_TOP_RANK = 100

    override fun compare(a: DinoTaskRecord, b: DinoTaskRecord): Int {
        val byProgress = b.completedCount.compareTo(a.completedCount)
        if (byProgress != 0) return byProgress
        val byLives = b.livesLeft.compareTo(a.livesLeft)
        if (byLives != 0) return byLives
        val byTime = a.elapsedMs.compareTo(b.elapsedMs)
        if (byTime != 0) return byTime
        return a.recordedAtEpochMs.compareTo(b.recordedAtEpochMs)
    }

    /** Devuelve `true` si `candidate` supera estrictamente a `existing`. */
    fun isBetter(candidate: DinoTaskRecord, existing: DinoTaskRecord?): Boolean {
        if (existing == null) return true
        return compare(candidate, existing) < 0
    }

    fun normalizeCity(raw: String): String {
        val nfd = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return nfd
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .lowercase()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun normalizeCountryCode(raw: String): String {
        val cleaned = raw.trim().uppercase().filter { it in 'A'..'Z' }.take(2)
        return if (cleaned.length == 2) cleaned else "PE"
    }

    fun cleanCityDisplay(raw: String): String {
        val cleaned = raw.trim().replace(Regex("""\s+"""), " ").take(40)
        return if (cleaned.length >= 2) cleaned else "Lima"
    }

    /**
     * Lógica pura equivalente a la poda automática del Worker Cloudflare D1:
     * conserva únicamente las filas que estén dentro del Top 100 de **Mundial**,
     * **su País** o **su Ciudad** (el #101+ desaparece automáticamente).
     */
    fun pruneOutsideAllTop100(records: List<DinoTaskRecord>): List<DinoTaskRecord> {
        val sortedAll = records.sortedWith(this)
        val keepKeys = HashSet<String>()

        fun keyOf(r: DinoTaskRecord): String = "${r.taskId}|${r.playerId.ifBlank { r.nickname }}"

        // Top 100 Mundial por tarea
        sortedAll.groupBy { it.taskId }.values.forEach { taskRows ->
            taskRows.take(MAX_TOP_RANK).forEach { keepKeys.add(keyOf(it)) }
        }
        // Top 100 País por (tarea, país)
        sortedAll.groupBy { it.taskId to normalizeCountryCode(it.countryCode) }.values.forEach { rows ->
            rows.take(MAX_TOP_RANK).forEach { keepKeys.add(keyOf(it)) }
        }
        // Top 100 Ciudad por (tarea, país, ciudad normalizada)
        sortedAll.groupBy { Triple(it.taskId, normalizeCountryCode(it.countryCode), normalizeCity(it.city)) }.values.forEach { rows ->
            rows.take(MAX_TOP_RANK).forEach { keepKeys.add(keyOf(it)) }
        }

        return sortedAll.filter { keyOf(it) in keepKeys }
    }
}

/**
 * Estado inmutable de una sesión activa de Dino Tácticas.
 * Garantías oficiales en modo `COMPETITIVE` (AUT-21-UX-POLISH-EXERCISES):
 * - Empieza con 3 vidas.
 * - Un error o tiempo agotado resta 1 vida y **mantiene al alumno en el MISMO ejercicio** para reintentarlo.
 * - El mazo de la sesión NO repite ejercicios (cola única por archivo PGN).
 * - Al llegar a 0 vidas se guarda el ranking/puntaje obtenido y finaliza la partida en pantalla de resumen.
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
    val exerciseRemainingMs: Long = COMPETITIVE_EXERCISE_TIME_LIMIT_MS,
    val finished: Boolean = false,
    val errorResetTriggered: Boolean = false,
    val wrongExerciseIndexes: Set<Int> = emptySet(),
    val lastFeedbackEs: String = ""
) {
    val hintsAllowed: Boolean get() = mode == DinoTacticsMode.FREE_TRAINING
    val completedCount: Int get() = maxCompletedCount.coerceIn(0, totalCount)
    val exerciseRemainingSeconds: Int get() = ((exerciseRemainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)
    val exerciseTimeFraction: Float
        get() = (exerciseRemainingMs.toFloat() / COMPETITIVE_EXERCISE_TIME_LIMIT_MS.toFloat()).coerceIn(0f, 1f)

    fun addElapsed(deltaMs: Long): DinoTacticsSessionState {
        if (finished || deltaMs <= 0L) return this
        val nextRemaining = if (mode == DinoTacticsMode.COMPETITIVE) {
            (exerciseRemainingMs - deltaMs).coerceAtLeast(0L)
        } else {
            exerciseRemainingMs
        }
        return copy(
            elapsedMs = elapsedMs + deltaMs,
            exerciseRemainingMs = nextRemaining
        )
    }

    fun onExerciseSolved(): DinoTacticsSessionState {
        if (finished) return this
        val nextIdx = currentIndex + 1
        val nextBest = maxOf(maxCompletedCount, nextIdx).coerceAtMost(totalCount)
        val completedAll = nextIdx >= totalCount
        return copy(
            currentIndex = if (completedAll) currentIndex else nextIdx,
            maxCompletedCount = nextBest,
            exerciseRemainingMs = if (completedAll) exerciseRemainingMs else COMPETITIVE_EXERCISE_TIME_LIMIT_MS,
            finished = completedAll,
            errorResetTriggered = false,
            lastFeedbackEs = if (completedAll) {
                "¡Tarea completada ($nextBest/$totalCount)!"
            } else {
                "¡Correcto! Pasas al ejercicio ${nextIdx + 1} de $totalCount."
            }
        )
    }

    fun onExerciseTimeout(): DinoTacticsSessionState {
        if (finished || mode != DinoTacticsMode.COMPETITIVE) return this
        val nextWrong = wrongExerciseIndexes + currentIndex
        val nextLives = (livesLeft - 1).coerceAtLeast(0)
        if (nextLives == 0) {
            return copy(
                livesLeft = 0,
                exerciseRemainingMs = 0L,
                finished = true,
                wrongExerciseIndexes = nextWrong,
                errorResetTriggered = false,
                lastFeedbackEs = "¡Tiempo agotado! Sin vidas restantes. Puntaje guardado: $completedCount/$totalCount."
            )
        }
        return copy(
            // AUT-21-UX-POLISH-EXERCISES: mantener en el MISMO ejercicio para reintentar
            currentIndex = currentIndex,
            livesLeft = nextLives,
            exerciseRemainingMs = COMPETITIVE_EXERCISE_TIME_LIMIT_MS,
            wrongExerciseIndexes = nextWrong,
            errorResetTriggered = false,
            lastFeedbackEs = "¡Tiempo agotado! Pierdes 1 vida ($nextLives/$MAX_LIVES). Reintenta este mismo ejercicio · El tiempo sigue corriendo."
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
                lastFeedbackEs = "Sin vidas restantes. Puntaje guardado: $completedCount/$totalCount."
            )
        }
        return copy(
            // AUT-21-UX-POLISH-EXERCISES: mantener en el MISMO ejercicio para reintentar (nunca reiniciar al #1)
            currentIndex = currentIndex,
            livesLeft = nextLives,
            exerciseRemainingMs = COMPETITIVE_EXERCISE_TIME_LIMIT_MS,
            wrongExerciseIndexes = nextWrong,
            errorResetTriggered = false,
            lastFeedbackEs = "Perdiste 1 vida ($nextLives/$MAX_LIVES). Reintenta este mismo ejercicio · El tiempo sigue corriendo."
        )
    }

    fun canRequestHint(): Boolean = hintsAllowed && !finished

    fun toTaskRecord(
        nickname: String,
        playerId: String = "",
        countryCode: String = "PE",
        city: String = "Lima",
        timestampMs: Long = System.currentTimeMillis(),
        email: String = "",
        fullName: String = "",
        age: Int = 0,
        academy: String = PlayerProfileState.DEFAULT_ACADEMY,
        givenNames: String = "",
        paternalSurname: String = "",
        maternalSurname: String = "",
        fideId: String = "",
        fideTitle: String = ""
    ): DinoTaskRecord =
        DinoTaskRecord(
            taskId = taskId,
            nickname = if (fullName.isNotBlank()) PlayerProfileState.formatPublicDisplayName(fullName) else sanitizeNickname(nickname),
            completedCount = completedCount,
            totalCount = totalCount,
            livesLeft = livesLeft.coerceIn(0, MAX_LIVES),
            elapsedMs = elapsedMs.coerceAtLeast(1L),
            recordedAtEpochMs = timestampMs,
            playerId = playerId,
            countryCode = DinoRankingComparator.normalizeCountryCode(countryCode),
            city = DinoRankingComparator.cleanCityDisplay(city),
            email = email.trim(),
            fullName = fullName.trim().replace(Regex("""\s+"""), " "),
            displayName = if (fullName.isNotBlank()) PlayerProfileState.formatPublicDisplayName(fullName) else sanitizeNickname(nickname),
            age = age,
            category = PlayerProfileState.categoryForAge(age),
            academy = PlayerProfileState.cleanAcademy(academy),
            givenNames = givenNames.trim(),
            paternalSurname = paternalSurname.trim(),
            maternalSurname = maternalSurname.trim(),
            fideId = fideId.filter(Char::isDigit).take(10),
            fideTitle = PlayerProfileState.sanitizeFideTitle(fideTitle, fideId)
        )

    companion object {
        const val MAX_LIVES = 3
        const val COMPETITIVE_EXERCISE_TIME_LIMIT_MS = 60_000L

        /**
         * Baraja el orden de los ejercicios de una tarea PGN para una nueva sesión (AUT-CHESSVOICE-21).
         * Deduplica por índice para garantizar cola sin repeticiones hasta completar los `N` ejercicios.
         */
        fun shuffleExercises(
            exercises: List<DinoExercise>,
            random: kotlin.random.Random = kotlin.random.Random.Default
        ): List<DinoExercise> = exercises.distinctBy { it.index }.shuffled(random)

        /**
         * Construye una cola única sin repeticiones por mazo PGN (evita repetir el ejercicio inicial
         * entre sesiones consecutivas cuando `size > 1`).
         */
        fun buildUniqueDeckQueue(
            exercises: List<DinoExercise>,
            previousFirstIndex: Int? = null,
            random: kotlin.random.Random = kotlin.random.Random.Default
        ): List<DinoExercise> = shuffleAvoidingSameFirst(
            exercises = exercises.distinctBy { it.index },
            previousFirstIndex = previousFirstIndex,
            random = random
        )

        /**
         * AUT-CHESSVOICE-30: baraja el mazo evitando repetir el mismo ejercicio inicial
         * (`problemIndex`) cuando hay más de 1 ejercicio en la lista.
         */
        fun shuffleAvoidingSameFirst(
            exercises: List<DinoExercise>,
            previousFirstIndex: Int?,
            random: kotlin.random.Random = kotlin.random.Random.Default
        ): List<DinoExercise> {
            if (exercises.size <= 1) return exercises.toList()
            var candidate = exercises.shuffled(random)
            if (previousFirstIndex != null) {
                var attempts = 0
                while (candidate.first().index == previousFirstIndex && attempts < 8) {
                    candidate = exercises.shuffled(random)
                    attempts++
                }
                if (candidate.first().index == previousFirstIndex) {
                    val swapIdx = candidate.indexOfFirst { it.index != previousFirstIndex }
                    if (swapIdx > 0) {
                        val mutable = candidate.toMutableList()
                        val first = mutable[0]
                        mutable[0] = mutable[swapIdx]
                        mutable[swapIdx] = first
                        candidate = mutable
                    }
                }
            }
            return candidate
        }

        fun sanitizeNickname(raw: String): String {
            val cleaned = raw.trim().replace(Regex("""[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñ_\- ]"""), "").take(20).trim()
            return if (cleaned.length >= 3) cleaned else "Jugador"
        }
    }
}
