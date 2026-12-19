package com.chessvoice.core.voice

import java.io.File
import java.text.Normalizer
import java.util.Locale

data class LearnedPronunciationEntry(
    val heardNormalized: String,
    val canonicalPhrase: String,
    val confirmations: Int = 1,
    val lastUpdatedEpochMs: Long = 0L
)

/**
 * Aprendizaje local privado de correcciones de pronunciación (100 % offline, nunca sale del dispositivo).
 *
 * Ejemplo: si el usuario dice «hache tres», Vosk transcribe «a ce tres» y el usuario confirma
 * «hache tres» (o corrige hacia esa casilla), el sistema aprende localmente `a ce tres -> hache tres`.
 *
 * Garantías de seguridad:
 * - Nunca ejecuta una jugada ilegal: la frase aprendida vuelve a pasar siempre por el validador
 *   estricto de jugadas legales sobre el tablero real.
 * - Solo aplica correcciones confirmadas explícitamente por el usuario (por defecto >= 1 confirmación
 *   explícita, configurable).
 * - Puede borrarse por completo en cualquier momento.
 */
class LocalPronunciationLearner(
    private val storageFile: File? = null,
    private val minConfirmationsToAutoApply: Int = 1
) {
    private val entries = LinkedHashMap<String, LearnedPronunciationEntry>()

    init {
        load()
    }

    @Synchronized
    fun recordConfirmedCorrection(
        heardRaw: String,
        canonicalChessPhrase: String,
        nowMs: Long = System.currentTimeMillis()
    ): LearnedPronunciationEntry? {
        val heard = normalizeKey(heardRaw)
        val canonical = normalizeKey(canonicalChessPhrase)
        if (heard.isBlank() || canonical.isBlank() || heard == canonical) return null
        val prev = entries[heard]
        val next = if (prev != null && prev.canonicalPhrase == canonical) {
            prev.copy(confirmations = prev.confirmations + 1, lastUpdatedEpochMs = nowMs)
        } else {
            LearnedPronunciationEntry(
                heardNormalized = heard,
                canonicalPhrase = canonical,
                confirmations = 1,
                lastUpdatedEpochMs = nowMs
            )
        }
        entries[heard] = next
        save()
        return next
    }

    /**
     * Devuelve la transcripción corregida si existe un mapeo exacto o de subfrase de casilla
     * confirmado localmente por el usuario.
     */
    @Synchronized
    fun applyLearnedCorrection(rawText: String): String? {
        val norm = normalizeKey(rawText)
        if (norm.isBlank()) return null

        // 1) Coincidencia exacta de frase completa
        entries[norm]?.let { e ->
            if (e.confirmations >= minConfirmationsToAutoApply) return e.canonicalPhrase
        }

        // 2) Coincidencia de subfrase aprendida (p. ej. "ace tres" dentro de "torre ace tres")
        var rewritten = norm
        var changed = false
        for (e in entries.values) {
            if (e.confirmations < minConfirmationsToAutoApply) continue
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

    @Synchronized
    fun allEntries(): List<LearnedPronunciationEntry> = entries.values.toList()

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
                    if (heard.isNotBlank() && canonical.isNotBlank()) {
                        entries[heard] = LearnedPronunciationEntry(heard, canonical, count.coerceAtLeast(1), ts)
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
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.bufferedWriter(Charsets.UTF_8).use { w ->
                w.write("# Chess Voice local pronunciation profile v1 (100% offline)\n")
                for (e in entries.values) {
                    w.write("${e.heardNormalized}\t${e.canonicalPhrase}\t${e.confirmations}\t${e.lastUpdatedEpochMs}\n")
                }
            }
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        fun normalizeKey(raw: String): String {
            val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            return decomposed
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
