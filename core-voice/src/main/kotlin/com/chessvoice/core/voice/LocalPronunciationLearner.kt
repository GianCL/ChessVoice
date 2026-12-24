package com.chessvoice.core.voice

import java.io.File
import java.text.Normalizer
import java.util.Locale

data class LearnedPronunciationEntry(
    val heardNormalized: String,
    val canonicalPhrase: String,
    val confirmations: Int = 1,
    val lastUpdatedEpochMs: Long = 0L,
    val confusionCategory: String = "frase",
    val provisional: Boolean = false,
    val lastAssociatedGameId: String? = null,
    val lastAssociatedPly: Int? = null
)

data class RecurringConfusionSummary(
    val heardToken: String,
    val intendedToken: String,
    val category: String,
    val count: Int
)

/**
 * Perfil local y privado de preferencias de reconocimiento por voz (AUT-CHESSVOICE-12D Sección 7).
 *
 * Qué hace (con total transparencia técnica):
 * - Ajusta preferencias léxicas y priorización de alternativas N-best a partir de correcciones
 *   explícitamente confirmadas por el usuario (NO reentrena ninguna red neuronal ni guarda grabaciones).
 * - Registra confusiones recurrentes entre letras de columnas, filas y piezas (`heard -> intended`).
 * - NUNCA impone una sustitución global ciega que convierta una jugada legal válida (p. ej. `ce tres`)
 *   en otra jugada distinta (`hache tres`) en todas las situaciones: en su lugar, ayuda a reordenar
 *   alternativas N-best o sugerir confirmación segura respetando siempre las reglas legales.
 * - 100 % local, offline y editable/eliminable por entrada o mediante reinicio completo.
 */
class LocalPronunciationLearner(
    private val storageFile: File? = null,
    private val minConfirmationsToAutoApply: Int = 1
) {
    private val entries = LinkedHashMap<String, LearnedPronunciationEntry>()
    private val confirmedMinEvidence = 2

    init {
        load()
    }

    /**
     * Registra una asociación PROVISIONAL tras un "Repite" resuelto exitosamente durante la partida
     * (AUT-CHESSVOICE-12H Sección 6).
     * - No auto-aplica asociaciones provisionales sobre jugadas legales hasta acumular evidencia
     *   independiente (`confirmations >= 2`).
     * - Guarda `gameId` y `ply` para poder invalidarla limpiamente si el usuario dice "Retrocede".
     */
    @Synchronized
    fun recordProvisionalAssociation(
        heardRaw: String,
        canonicalChessPhrase: String,
        gameId: String,
        ply: Int,
        nowMs: Long = System.currentTimeMillis()
    ): LearnedPronunciationEntry? {
        val heard = normalizeKey(heardRaw)
        val canonical = normalizeKey(canonicalChessPhrase)
        if (heard.isBlank() || canonical.isBlank() || heard == canonical) return null
        val category = classifyConfusionCategory(heard, canonical)
        val prev = entries[heard]
        val next = if (prev != null && prev.canonicalPhrase == canonical) {
            val nextCount = prev.confirmations + 1
            prev.copy(
                confirmations = nextCount,
                lastUpdatedEpochMs = nowMs,
                confusionCategory = category,
                provisional = prev.provisional && nextCount < confirmedMinEvidence,
                lastAssociatedGameId = gameId,
                lastAssociatedPly = ply
            )
        } else if (prev != null && !prev.provisional) {
            // No sobrescribir una preferencia ya confirmada con una sola muestra provisional distinta
            return prev
        } else {
            LearnedPronunciationEntry(
                heardNormalized = heard,
                canonicalPhrase = canonical,
                confirmations = 1,
                lastUpdatedEpochMs = nowMs,
                confusionCategory = category,
                provisional = true,
                lastAssociatedGameId = gameId,
                lastAssociatedPly = ply
            )
        }
        entries[heard] = next
        save()
        return next
    }

    /**
     * Invalida únicamente las asociaciones PROVISIONALES asociadas a las jugadas deshechas
     * cuando el usuario ejecuta "Retrocede". No afecta preferencias confirmadas ni marca un
     * retroceso táctico voluntario como error de reconocimiento.
     */
    @Synchronized
    fun discardProvisionalForUndonePlies(gameId: String, undonePlies: Collection<Int>): Int {
        if (undonePlies.isEmpty()) return 0
        val plySet = undonePlies.toSet()
        val toRemove = entries.values.filter {
            it.provisional && it.lastAssociatedGameId == gameId && it.lastAssociatedPly in plySet
        }.map { it.heardNormalized }
        toRemove.forEach { entries.remove(it) }
        if (toRemove.isNotEmpty()) save()
        return toRemove.size
    }

    /**
     * Descarta una asociación provisional si se detecta que fue incorrecta.
     */
    @Synchronized
    fun discardProvisionalForHeard(heardRaw: String): Boolean {
        val key = normalizeKey(heardRaw)
        val existing = entries[key] ?: return false
        if (!existing.provisional) return false
        entries.remove(key)
        save()
        return true
    }

    @Synchronized
    fun confirmedEntries(): List<LearnedPronunciationEntry> =
        entries.values.filter { !it.provisional }.sortedByDescending { it.lastUpdatedEpochMs }

    @Synchronized
    fun provisionalEntries(): List<LearnedPronunciationEntry> =
        entries.values.filter { it.provisional }.sortedByDescending { it.lastUpdatedEpochMs }

    @Synchronized
    fun recordConfirmedCorrection(
        heardRaw: String,
        canonicalChessPhrase: String,
        nowMs: Long = System.currentTimeMillis()
    ): LearnedPronunciationEntry? {
        val heard = normalizeKey(heardRaw)
        val canonical = normalizeKey(canonicalChessPhrase)
        if (heard.isBlank() || canonical.isBlank() || heard == canonical) return null
        val category = classifyConfusionCategory(heard, canonical)
        val prev = entries[heard]
        val next = if (prev != null && prev.canonicalPhrase == canonical) {
            prev.copy(
                confirmations = prev.confirmations + 1,
                lastUpdatedEpochMs = nowMs,
                confusionCategory = category
            )
        } else {
            LearnedPronunciationEntry(
                heardNormalized = heard,
                canonicalPhrase = canonical,
                confirmations = 1,
                lastUpdatedEpochMs = nowMs,
                confusionCategory = category
            )
        }
        entries[heard] = next
        save()
        return next
    }

    /**
     * Calcula una bonificación acotada (`0f..0.24f`) para reordenar alternativas N-best según
     * las correcciones previamente confirmadas por el usuario (sin saltarse nunca la validación legal).
     */
    @Synchronized
    fun scoreBoostForCandidate(topHeardRaw: String, candidateText: String): Float {
        val heard = normalizeKey(topHeardRaw)
        val cand = normalizeKey(candidateText)
        if (heard.isBlank() || cand.isBlank()) return 0f

        // 1) Coincidencia directa con una corrección confirmada exacta (solo entradas NO provisionales)
        val exact = entries[heard]
        if (exact != null && !exact.provisional && exact.confirmations >= minConfirmationsToAutoApply &&
            (cand == exact.canonicalPhrase || cand.endsWith(" ${exact.canonicalPhrase}") || exact.canonicalPhrase.endsWith(" $cand"))
        ) {
            return (0.14f + 0.03f * (exact.confirmations - 1)).coerceAtMost(0.24f)
        }

        // 2) Coincidencia por patrón recurrente de columna/pieza/fila confirmado por el usuario
        val heardTokens = heard.split(' ').filter { it.isNotBlank() }
        val candTokens = cand.split(' ').filter { it.isNotBlank() }
        if (heardTokens.isEmpty() || candTokens.isEmpty()) return 0f

        var bestTokenBoost = 0f
        for (e in entries.values) {
            if (e.provisional || e.confirmations < minConfirmationsToAutoApply) continue
            val (hTok, cTok) = extractDifferingTokenPair(e.heardNormalized, e.canonicalPhrase) ?: continue
            if (hTok in heardTokens && cTok in candTokens && hTok !in candTokens) {
                val boost = (0.08f + 0.02f * (e.confirmations - 1)).coerceAtMost(0.16f)
                if (boost > bestTokenBoost) bestTokenBoost = boost
            }
        }
        return bestTokenBoost
    }

    /**
     * Devuelve la intención canónica aprendida para una transcripción cuando existe coincidencia
     * explícitamente confirmada. El parser decide si usarla para desambiguar ruido/ambigüedad
     * o para ofrecer confirmación segura (nunca sustitución global ciega sobre otra casilla legal).
     */
    @Synchronized
    fun applyLearnedCorrection(rawText: String): String? {
        val norm = normalizeKey(rawText)
        if (norm.isBlank()) return null

        // 1) Coincidencia exacta de frase completa (solo preferencias confirmadas)
        entries[norm]?.let { e ->
            if (!e.provisional && e.confirmations >= minConfirmationsToAutoApply) return e.canonicalPhrase
        }

        // 2) Coincidencia de subfrase aprendida (p. ej. "a ce tres" dentro de "torre a ce tres")
        var rewritten = norm
        var changed = false
        for (e in entries.values) {
            if (e.provisional || e.confirmations < minConfirmationsToAutoApply) continue
            val pattern = Regex("(^|\\s)${Regex.escape(e.heardNormalized)}(\\s|$)")
            if (pattern.containsMatchIn(rewritten)) {
                rewritten = pattern.replace(rewritten) { m ->
                    "${m.groupValues[1]}${e.canonicalPhrase}${m.groupValues[2]}"
                }
                changed = true
            }
        }
        return if (changed && rewritten != norm) rewritten.trim() else null
    }

    /**
     * Resumen de confusiones recurrentes detectadas en el perfil del usuario (para Ajustes y Calibración).
     */
    @Synchronized
    fun topRecurringConfusions(limit: Int = 6): List<RecurringConfusionSummary> {
        val counts = LinkedHashMap<Triple<String, String, String>, Int>()
        for (e in entries.values) {
            val pair = extractDifferingTokenPair(e.heardNormalized, e.canonicalPhrase)
                ?: (e.heardNormalized to e.canonicalPhrase)
            val key = Triple(pair.first, pair.second, e.confusionCategory)
            counts[key] = (counts[key] ?: 0) + e.confirmations
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (k, cnt) ->
                RecurringConfusionSummary(
                    heardToken = k.first,
                    intendedToken = k.second,
                    category = k.third,
                    count = cnt
                )
            }
    }

    @Synchronized
    fun allEntries(): List<LearnedPronunciationEntry> =
        entries.values.sortedByDescending { it.lastUpdatedEpochMs }

    @Synchronized
    fun updateEntry(
        heardNormalized: String,
        newCanonicalPhrase: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val key = normalizeKey(heardNormalized)
        val canonical = normalizeKey(newCanonicalPhrase)
        if (key.isBlank() || canonical.isBlank() || key == canonical) return false
        val existing = entries[key] ?: return false
        entries[key] = existing.copy(
            canonicalPhrase = canonical,
            lastUpdatedEpochMs = nowMs,
            confusionCategory = classifyConfusionCategory(key, canonical)
        )
        save()
        return true
    }

    @Synchronized
    fun deleteEntry(heardNormalized: String): Boolean {
        val key = normalizeKey(heardNormalized)
        val removed = entries.remove(key) != null
        if (removed) save()
        return removed
    }

    @Synchronized
    fun resetProfile() = clear()

    @Synchronized
    fun clear() {
        entries.clear()
        save()
    }

    @Synchronized
    private fun load() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val lines = file.readLines(Charsets.UTF_8)
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val parts = trimmed.split('\t')
                if (parts.size >= 3) {
                    val heard = normalizeKey(parts[0])
                    val canonical = normalizeKey(parts[1])
                    val count = parts[2].toIntOrNull() ?: 1
                    val ts = parts.getOrNull(3)?.toLongOrNull() ?: 0L
                    val cat = parts.getOrNull(4)?.takeIf { it.isNotBlank() }
                        ?: classifyConfusionCategory(heard, canonical)
                    val prov = parts.getOrNull(5)?.toBooleanStrictOrNull() ?: false
                    val gid = parts.getOrNull(6)?.takeIf { it.isNotBlank() }
                    val ply = parts.getOrNull(7)?.toIntOrNull()
                    if (heard.isNotBlank() && canonical.isNotBlank()) {
                        entries[heard] = LearnedPronunciationEntry(heard, canonical, count.coerceAtLeast(1), ts, cat, prov, gid, ply)
                    }
                }
            }
        }
    }

    @Synchronized
    private fun save() {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val sb = StringBuilder()
            sb.appendLine("# ChessVoice local pronunciation preferences v3 (100% offline, private, no audio stored)")
            for (e in entries.values) {
                sb.appendLine(
                    "${e.heardNormalized}\t${e.canonicalPhrase}\t${e.confirmations}\t${e.lastUpdatedEpochMs}\t${e.confusionCategory}\t${e.provisional}\t${e.lastAssociatedGameId.orEmpty()}\t${e.lastAssociatedPly?.toString().orEmpty()}"
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(sb.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        private val FILE_TOKENS = setOf("a", "b", "be", "ve", "c", "ce", "se", "ese", "d", "de", "e", "f", "efe", "g", "ge", "je", "jota", "h", "hache", "ache")
        private val RANK_TOKENS = setOf("1", "2", "3", "4", "5", "6", "7", "8", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho")
        private val PIECE_TOKENS = setOf("peon", "caballo", "alfil", "torre", "dama", "reina", "rey")
        private val CONFIRM_TOKENS = setOf("si", "no", "confirmo", "correcto", "cancela", "cancelar", "corrige", "repite")

        fun normalizeKey(raw: String): String {
            val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            return decomposed
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun extractDifferingTokenPair(heard: String, canonical: String): Pair<String, String>? {
            val ht = heard.split(' ').filter { it.isNotBlank() && it != "a" && it != "peon" }
            val ct = canonical.split(' ').filter { it.isNotBlank() && it != "a" && it != "peon" }
            if (ht.size == ct.size && ht.isNotEmpty()) {
                val diffs = ht.indices.filter { ht[it] != ct[it] }
                if (diffs.size == 1) {
                    val idx = diffs.first()
                    return ht[idx] to ct[idx]
                }
            }
            return null
        }

        private fun classifyConfusionCategory(heard: String, canonical: String): String {
            val pair = extractDifferingTokenPair(heard, canonical)
            if (pair != null) {
                val (a, b) = pair
                return when {
                    a in PIECE_TOKENS || b in PIECE_TOKENS -> "pieza"
                    a in RANK_TOKENS || b in RANK_TOKENS -> "fila"
                    a in FILE_TOKENS || b in FILE_TOKENS -> "columna"
                    a in CONFIRM_TOKENS || b in CONFIRM_TOKENS -> "confirmacion"
                    else -> "frase"
                }
            }
            val toks = (heard.split(' ') + canonical.split(' ')).toSet()
            return when {
                toks.any { it in PIECE_TOKENS } -> "pieza"
                toks.any { it in CONFIRM_TOKENS } -> "confirmacion"
                toks.any { it in FILE_TOKENS } -> "columna"
                toks.any { it in RANK_TOKENS } -> "fila"
                else -> "frase"
            }
        }
    }
}
