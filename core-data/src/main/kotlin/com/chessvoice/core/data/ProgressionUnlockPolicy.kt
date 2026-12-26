package com.chessvoice.core.data

import kotlinx.serialization.Serializable

/**
 * Resultado persistido contra cada uno de los **30 Dinosaurios (`L1..L30`)** (`AUT-94`).
 * **SIN estrellas**: únicamente `NONE`, `DRAWN` o `WON` (`WON` nunca degrada a `DRAWN`).
 */
@Serializable
enum class DinosaurMatchOutcome(val rank: Int, val labelEs: String) {
    NONE(0, "Pendiente"),
    DRAWN(1, "Tablas"),
    WON(2, "Ganado")
}

/**
 * Reglas puras y deterministas de progresión, candados secuenciales y fusión monótona (`AUT-94`):
 * - **30 Dinosaurios:** `L1` siempre abierto; `L_n` requiere **`WON`** en `L_{n-1}` (las tablas NO desbloquean).
 * - **Dino Tácticas:** tarea `#1` de cada categoría siempre abierta; la siguiente requiere **`3 ⭐`**
 *   (`completedCount == totalCount` y **`livesLeft == 3`**).
 * - **Academia «Desde Cero»:** lección `#1` de cada módulo siempre abierta; la siguiente requiere **`3 ⭐`**.
 * - Todas las reglas incluyen guarda retrocompatible para nunca arrebatar progreso ya existente.
 */
object ProgressionUnlockPolicy {

    const val REQUIRED_STARS_TO_UNLOCK = 3
    const val AUTO_PULL_COOLDOWN_MS = 30_000L

    fun mergeDinosaurOutcome(
        existing: DinosaurMatchOutcome?,
        incoming: DinosaurMatchOutcome?
    ): DinosaurMatchOutcome {
        val a = existing ?: DinosaurMatchOutcome.NONE
        val b = incoming ?: DinosaurMatchOutcome.NONE
        return if (b.rank > a.rank) b else a
    }

    fun mergeDinosaurResults(
        local: Map<Int, DinosaurMatchOutcome>,
        remote: Map<Int, DinosaurMatchOutcome>
    ): Map<Int, DinosaurMatchOutcome> {
        val keys = (local.keys + remote.keys).filter { it in 1..30 }.toSortedSet()
        val out = LinkedHashMap<Int, DinosaurMatchOutcome>(keys.size)
        for (lvl in keys) {
            val merged = mergeDinosaurOutcome(local[lvl], remote[lvl])
            if (merged != DinosaurMatchOutcome.NONE) out[lvl] = merged
        }
        return out
    }

    fun mergeBeginnerStars(
        local: Map<String, Int>,
        remote: Map<String, Int>
    ): Map<String, Int> {
        val keys = local.keys + remote.keys
        val out = LinkedHashMap<String, Int>(keys.size)
        for (k in keys) {
            val best = maxOf(local[k] ?: 0, remote[k] ?: 0).coerceIn(0, 3)
            if (best > 0) out[k] = best
        }
        return out
    }

    fun mergePlayerMistakes(
        local: List<PlayerMistakeRecord>,
        remote: List<PlayerMistakeRecord>,
        maxEntries: Int = 300
    ): List<PlayerMistakeRecord> {
        val seen = LinkedHashSet<String>()
        val combined = ArrayList<PlayerMistakeRecord>()
        for (rec in (local + remote).sortedByDescending { it.createdAtMs }) {
            if (rec.fen.isBlank() || rec.solutionUci.length < 4) continue
            val key = PlayerMistakeTacticsStore.dedupKey(rec.fen, rec.solutionUci)
            if (seen.add(key)) combined.add(rec)
            if (combined.size >= maxEntries.coerceAtLeast(1)) break
        }
        return combined
    }

    fun isDinosaurLevelUnlocked(
        level: Int,
        results: Map<Int, DinosaurMatchOutcome>
    ): Boolean {
        if (level <= 1) return true
        // Guarda retrocompatible: si el jugador ya jugó >= level en un save previo, mantener abierto
        if (results.entries.any { (lvl, out) -> lvl >= level && out != DinosaurMatchOutcome.NONE }) {
            return true
        }
        return results[level - 1] == DinosaurMatchOutcome.WON
    }

    /**
     * Estrellas estrictas en Dino Tácticas (`AUT-94`):
     * - **`3 ⭐`:** `100 %` completado con **`livesLeft == 3`** (sin perder vidas en Competitivo).
     * - **`2 ⭐`:** `>= 50 %` completado (o `100 %` con `<= 2` vidas).
     * - **`1 ⭐`:** progreso inicial `> 0`.
     */
    fun computeDinoTaskStarsStrict(best: DinoTaskRecord?, fallbackTotal: Int): Int {
        if (best == null || best.completedCount <= 0) return 0
        val total = best.totalCount.coerceAtLeast(fallbackTotal).coerceAtLeast(1)
        val pct = ((best.completedCount.coerceIn(0, total) * 100L) / total).toInt()
        return when {
            pct >= 100 && best.livesLeft >= 3 -> 3
            pct >= 50 -> 2
            else -> 1
        }
    }

    /**
     * Desbloqueo secuencial dentro de la **misma colección/categoría** de Dino Tácticas (`AUT-94`).
     */
    fun isDinoTaskUnlocked(
        categoryTasksInOrder: List<DinoTaskIndexEntry>,
        taskId: String,
        bestByTask: Map<String, DinoTaskRecord>
    ): Boolean {
        val idx = categoryTasksInOrder.indexOfFirst { it.id == taskId }
        if (idx <= 0) return true
        // Guarda retrocompatible: no bloquear tareas que ya tenían progreso guardado
        if ((bestByTask[taskId]?.completedCount ?: 0) > 0) return true
        val prev = categoryTasksInOrder[idx - 1]
        return computeDinoTaskStarsStrict(bestByTask[prev.id], prev.exerciseCount) >= REQUIRED_STARS_TO_UNLOCK
    }

    /**
     * Desbloqueo secuencial dentro de cada módulo de **Academia «Desde Cero»** (`AUT-94`).
     */
    fun isBeginnerLessonUnlocked(
        moduleLessons: List<BeginnerLesson>,
        lessonId: String,
        progress: BeginnerLearnProgressState
    ): Boolean {
        val idx = moduleLessons.indexOfFirst { it.id == lessonId }
        if (idx <= 0) return true
        if (progress.starsFor(lessonId) > 0) return true
        val prev = moduleLessons[idx - 1]
        return progress.starsFor(prev.id) >= REQUIRED_STARS_TO_UNLOCK
    }
}
