package com.chessvoice.core.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Tipo de fallo de reconocimiento de voz registrado localmente (AUT-CHESSVOICE-12M).
 */
enum class VoiceFailureKind(val label: String) {
    REPEAT("Repite"),
    UNRECOGNIZED("No reconocida"),
    AMBIGUOUS("Ambigua")
}

/**
 * Entrada individual del reporte local de fallos de voz.
 * NO contiene grabaciones de audio, NO contiene datos personales (PII) y NO se envía a internet.
 */
data class VoiceFailureEntry(
    val timestamp: String = currentTimestamp(),
    val kind: VoiceFailureKind,
    val modality: String,
    val screenState: String,
    val fen: String = "",
    val rawText: String,
    val normalizedText: String,
    val nBestSummary: String,
    val rejectionReason: String,
    val vadMs: Long = 0L,
    val decMs: Long = 0L,
    val totMs: Long = 0L
) {
    fun toTsvLine(): String = listOf(
        timestamp,
        kind.name,
        modality,
        screenState,
        fen,
        rawText,
        normalizedText,
        nBestSummary,
        rejectionReason,
        vadMs.toString(),
        decMs.toString(),
        totMs.toString()
    ).joinToString("\t") { escapeTsv(it) }

    fun toReportBlock(): String {
        val sb = StringBuilder()
        sb.appendLine("[$timestamp] ${kind.label} | mod=$modality | pant=$screenState | vad=${vadMs}ms dec=${decMs}ms tot=${totMs}ms")
        if (fen.isNotBlank()) {
            sb.appendLine("  FEN: $fen")
        }
        sb.appendLine("  Crudo: \"$rawText\" | Norm: \"$normalizedText\"")
        sb.appendLine("  N-best: $nBestSummary")
        sb.appendLine("  Motivo: $rejectionReason")
        return sb.toString().trimEnd()
    }

    companion object {
        fun currentTimestamp(): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())

        fun fromTsvLine(line: String): VoiceFailureEntry? {
            if (line.isBlank()) return null
            val parts = splitEscapedTsv(line)
            if (parts.size < 12) return null
            val kind = runCatching { VoiceFailureKind.valueOf(parts[1]) }.getOrNull() ?: return null
            return VoiceFailureEntry(
                timestamp = parts[0],
                kind = kind,
                modality = parts[2],
                screenState = parts[3],
                fen = parts[4],
                rawText = parts[5],
                normalizedText = parts[6],
                nBestSummary = parts[7],
                rejectionReason = parts[8],
                vadMs = parts[9].toLongOrNull() ?: 0L,
                decMs = parts[10].toLongOrNull() ?: 0L,
                totMs = parts[11].toLongOrNull() ?: 0L
            )
        }

        private fun escapeTsv(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "\\r")

        private fun splitEscapedTsv(line: String): List<String> {
            val out = ArrayList<String>(12)
            val cur = StringBuilder()
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (c == '\\' && i + 1 < line.length) {
                    when (line[i + 1]) {
                        '\\' -> cur.append('\\')
                        't' -> cur.append('\t')
                        'n' -> cur.append('\n')
                        'r' -> cur.append('\r')
                        else -> cur.append(line[i + 1])
                    }
                    i += 2
                } else if (c == '\t') {
                    out.add(cur.toString())
                    cur.setLength(0)
                    i++
                } else {
                    cur.append(c)
                    i++
                }
            }
            out.add(cur.toString())
            return out
        }
    }
}

/**
 * Registro circular y persistente local de fallos de reconocimiento de voz (AUT-CHESSVOICE-12M).
 * - Máximo 200 registros (~40 KB en disco).
 * - Escritura asíncrona en hilo daemon dedicado (nunca bloquea UI ni audio).
 * - Sin grabaciones de audio, sin datos personales, sin envíos automáticos.
 */
class VoiceFailureReportLog(
    private val storageFile: File? = null,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val persistAsync: Boolean = true
) {
    private val lock = Any()
    private val buffer = ArrayDeque<VoiceFailureEntry>(maxEntries)
    private val _entries = MutableStateFlow<List<VoiceFailureEntry>>(emptyList())
    val entries: StateFlow<List<VoiceFailureEntry>> = _entries.asStateFlow()
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    private val ioExecutor = if (storageFile != null && persistAsync) {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "voice-failure-log").apply { isDaemon = true }
        }
    } else null

    init {
        if (storageFile != null) {
            if (ioExecutor != null) {
                ioExecutor.execute { loadFromDisk() }
            } else {
                loadFromDisk()
            }
        }
    }

    fun record(entry: VoiceFailureEntry) {
        val snapshot: List<VoiceFailureEntry>
        synchronized(lock) {
            while (buffer.size >= maxEntries) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            snapshot = buffer.toList()
            _entries.value = snapshot.asReversed()
            _count.value = snapshot.size
        }
        schedulePersist(snapshot)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
            _count.value = 0
        }
        val f = storageFile ?: return
        val task = Runnable {
            runCatching {
                if (f.exists()) f.delete()
            }
        }
        if (ioExecutor != null) {
            ioExecutor.execute(task)
        } else {
            task.run()
        }
    }

    fun flushPendingWrites() {
        val exec = ioExecutor ?: return
        runCatching {
            exec.submit {}.get()
        }
    }

    fun exportTxtReport(
        deviceSummary: String,
        permissionSummary: String,
        runtimeSummary: String
    ): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val snapshot = synchronized(lock) { buffer.toList() }
        val repeatCount = snapshot.count { it.kind == VoiceFailureKind.REPEAT }
        val unrecCount = snapshot.count { it.kind == VoiceFailureKind.UNRECOGNIZED }
        val ambigCount = snapshot.count { it.kind == VoiceFailureKind.AMBIGUOUS }

        val sb = StringBuilder()
        sb.appendLine("=== REYES DEL AJEDREZ — REPORTE DE FALLOS DE VOZ (AUT-12M) ===")
        sb.appendLine("Fecha local: $ts")
        sb.appendLine("Dispositivo: $deviceSummary")
        sb.appendLine("Permisos: $permissionSummary")
        if (permissionSummary.contains("notif=false") || permissionSummary.contains("batSinRestr=false")) {
            sb.appendLine("Aviso permisos: para continuidad real con pantalla apagada, activa Notificaciones y selecciona «Sin restricciones» de batería.")
        }
        sb.appendLine("Estado captura: $runtimeSummary")
        sb.appendLine("Resumen: total=${snapshot.size} (max=$maxEntries) | repite=$repeatCount | no_reconocida=$unrecCount | ambigua=$ambigCount")
        sb.appendLine("Privacidad: SIN grabaciones de audio, SIN datos personales, SIN envíos automáticos.")
        sb.appendLine()
        sb.appendLine("--- EVENTOS DE FALLO (${snapshot.size}) ---")
        if (snapshot.isEmpty()) {
            sb.appendLine("(Sin fallos registrados aún.)")
        } else {
            snapshot.forEach { entry ->
                sb.appendLine(entry.toReportBlock())
                sb.appendLine()
            }
        }
        return sb.toString().trimEnd()
    }

    private fun schedulePersist(snapshot: List<VoiceFailureEntry>) {
        val f = storageFile ?: return
        val task = Runnable {
            runCatching {
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, "${f.name}.tmp")
                tmp.bufferedWriter(Charsets.UTF_8).use { w ->
                    snapshot.forEach { entry ->
                        w.write(entry.toTsvLine())
                        w.newLine()
                    }
                }
                if (f.exists()) f.delete()
                tmp.renameTo(f)
            }
        }
        if (ioExecutor != null) {
            ioExecutor.execute(task)
        } else {
            task.run()
        }
    }

    private fun loadFromDisk() {
        val f = storageFile ?: return
        if (!f.exists()) return
        val loaded = runCatching {
            f.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.mapNotNull { VoiceFailureEntry.fromTsvLine(it) }.toList()
            }
        }.getOrDefault(emptyList())
        if (loaded.isEmpty()) return
        val trimmed = if (loaded.size > maxEntries) loaded.takeLast(maxEntries) else loaded
        synchronized(lock) {
            // Conservar cualquier fallo nuevo que hubiera llegado antes de terminar la carga inicial
            val pending = buffer.toList()
            buffer.clear()
            (trimmed + pending).takeLast(maxEntries).forEach { buffer.addLast(it) }
            val current = buffer.toList()
            _entries.value = current.asReversed()
            _count.value = current.size
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 200
    }
}
