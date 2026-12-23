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
 * Tipo de fallo de reconocimiento de voz registrado localmente (AUT-CHESSVOICE-12M / 12P).
 */
enum class VoiceFailureKind(val label: String) {
    REPEAT("Repite"),
    UNRECOGNIZED("No reconocida"),
    AMBIGUOUS("Ambigua")
}

/**
 * Resumen reactivo de sesiones de fallo para la UI de Ajustes y Laboratorio (AUT-CHESSVOICE-12P).
 */
data class VoiceFailureSessionSummary(
    val sessionsWithFailures: Int = 0,
    val maxSessions: Int = VoiceFailureReportLog.DEFAULT_MAX_SESSIONS,
    val lastSessionId: Int = 0,
    val lastSessionFailureCount: Int = 0,
    val totalFailures: Int = 0
) {
    fun toUiLabel(): String = if (sessionsWithFailures == 0) {
        "Partidas con fallos: 0/$maxSessions"
    } else {
        "Partidas con fallos: $sessionsWithFailures/$maxSessions · Última: Partida $lastSessionId ($lastSessionFailureCount ${if (lastSessionFailureCount == 1) "fallo" else "fallos"})"
    }
}

/**
 * Entrada individual del reporte local de fallos de voz, agrupada por partida.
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
    val totMs: Long = 0L,
    val gameSessionId: Int = 1,
    val buildTag: String = VoiceFailureReportLog.BUILD_TAG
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
        totMs.toString(),
        gameSessionId.toString(),
        buildTag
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
            val sessionId = parts.getOrNull(12)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val tag = parts.getOrNull(13)?.takeIf { it.isNotBlank() } ?: "LEGACY"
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
                totMs = parts[11].toLongOrNull() ?: 0L,
                gameSessionId = sessionId,
                buildTag = tag
            )
        }

        private fun escapeTsv(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "\\r")

        private fun splitEscapedTsv(line: String): List<String> {
            val out = ArrayList<String>(14)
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
 * Registro circular persistente local de fallos de voz agrupado por partida (AUT-CHESSVOICE-12P).
 * - Rotación automática FIFO al superar 100 partidas (elimina los registros de la partida más antigua).
 * - Tope de seguridad de tamaño en disco (< 200 KB).
 * - Contador persistente de partidas (`Partida N` no se reinicia al cerrar la app).
 * - Sin grabaciones de audio, sin datos personales, sin envíos automáticos.
 */
class VoiceFailureReportLog(
    private val storageFile: File? = null,
    private val maxSessions: Int = DEFAULT_MAX_SESSIONS,
    private val maxTotalEntries: Int = DEFAULT_MAX_TOTAL_ENTRIES,
    private val maxDiskBytes: Long = DEFAULT_MAX_DISK_BYTES,
    private val persistAsync: Boolean = true,
    private val defaultBuildTag: String = BUILD_TAG
) {
    private val lock = Any()
    private val buffer = ArrayDeque<VoiceFailureEntry>()
    private var currentSessionId: Int = 1
    private val seqFile: File? = storageFile?.let { File(it.parentFile, "${it.name}.seq") }

    private val _entries = MutableStateFlow<List<VoiceFailureEntry>>(emptyList())
    val entries: StateFlow<List<VoiceFailureEntry>> = _entries.asStateFlow()
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()
    private val _sessionSummary = MutableStateFlow(VoiceFailureSessionSummary(maxSessions = maxSessions))
    val sessionSummary: StateFlow<VoiceFailureSessionSummary> = _sessionSummary.asStateFlow()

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

    /**
     * Inicia una nueva partida (`Partida N`) persistiendo el contador para no reiniciarlo
     * tras cerrar la app. Si ya existían 100+ partidas con fallos, la rotación FIFO elimina
     * la más antigua al entrar el siguiente fallo o inmediatamente al exceder el límite.
     */
    fun startNewSession(): Int {
        val nextId: Int
        val snapshot: List<VoiceFailureEntry>
        synchronized(lock) {
            val maxExisting = buffer.maxOfOrNull { it.gameSessionId } ?: 0
            currentSessionId = maxOf(currentSessionId, maxExisting) + 1
            nextId = currentSessionId
            trimLocked()
            snapshot = buffer.toList()
            publishLocked(snapshot)
        }
        persistSessionSeq(nextId)
        return nextId
    }

    fun getCurrentSessionId(): Int = synchronized(lock) { currentSessionId }

    fun record(entry: VoiceFailureEntry) {
        val snapshot: List<VoiceFailureEntry>
        val assignedSession: Int
        synchronized(lock) {
            val effectiveSessionId = if (entry.gameSessionId > 0) entry.gameSessionId else currentSessionId
            if (effectiveSessionId > currentSessionId) currentSessionId = effectiveSessionId
            assignedSession = currentSessionId
            val enriched = entry.copy(
                gameSessionId = effectiveSessionId,
                buildTag = entry.buildTag.ifBlank { defaultBuildTag }
            )
            buffer.addLast(enriched)
            trimLocked()
            snapshot = buffer.toList()
            publishLocked(snapshot)
        }
        persistSessionSeq(assignedSession)
        schedulePersist(snapshot)
    }

    /**
     * Atajo cómodo para registrar un fallo en la partida activa actual.
     */
    fun recordInCurrentSession(
        kind: VoiceFailureKind,
        modality: String,
        screenState: String,
        fen: String,
        rawText: String,
        normalizedText: String,
        nBestSummary: String,
        rejectionReason: String,
        vadMs: Long = 0L,
        decMs: Long = 0L,
        totMs: Long = 0L
    ) {
        val sid = getCurrentSessionId()
        record(
            VoiceFailureEntry(
                kind = kind,
                modality = modality,
                screenState = screenState,
                fen = fen,
                rawText = rawText,
                normalizedText = normalizedText,
                nBestSummary = nBestSummary,
                rejectionReason = rejectionReason,
                vadMs = vadMs,
                decMs = decMs,
                totMs = totMs,
                gameSessionId = sid,
                buildTag = defaultBuildTag
            )
        )
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            currentSessionId = 0
            publishLocked(emptyList())
        }
        val f = storageFile
        val sf = seqFile
        val task = Runnable {
            runCatching {
                if (f != null && f.exists()) f.delete()
                if (sf != null && sf.exists()) sf.delete()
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
        runCatching { exec.submit {}.get() }
    }

    fun exportTxtReport(
        deviceSummary: String,
        permissionSummary: String,
        runtimeSummary: String,
        onlyLastSession: Boolean = false
    ): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val (fullSnapshot, activeSid) = synchronized(lock) {
            buffer.toList() to currentSessionId
        }
        val groupedAll = fullSnapshot.groupBy { it.gameSessionId }.toSortedMap()
        val lastSessionWithFailures = groupedAll.keys.lastOrNull()
        val selectedGroups = if (onlyLastSession) {
            if (lastSessionWithFailures != null) {
                sortedMapOf(lastSessionWithFailures to groupedAll.getValue(lastSessionWithFailures))
            } else {
                sortedMapOf()
            }
        } else {
            groupedAll
        }
        val selectedEntries = selectedGroups.values.flatten()
        val repeatCount = selectedEntries.count { it.kind == VoiceFailureKind.REPEAT }
        val unrecCount = selectedEntries.count { it.kind == VoiceFailureKind.UNRECOGNIZED }
        val ambigCount = selectedEntries.count { it.kind == VoiceFailureKind.AMBIGUOUS }
        val scopeLabel = if (onlyLastSession) {
            val targetId = lastSessionWithFailures ?: maxOf(activeSid, 1)
            "Última partida (Partida $targetId)"
        } else {
            "Historial completo (${groupedAll.size}/$maxSessions partidas FIFO)"
        }

        val sb = StringBuilder()
        sb.appendLine("=== REYES DEL AJEDREZ — REPORTE DE FALLOS DE VOZ ($defaultBuildTag) ===")
        sb.appendLine("Fecha local: $ts")
        sb.appendLine("Alcance: $scopeLabel")
        sb.appendLine("Dispositivo: $deviceSummary")
        sb.appendLine("Permisos: $permissionSummary")
        if (permissionSummary.contains("notif=false") || permissionSummary.contains("batSinRestr=false")) {
            sb.appendLine("Aviso permisos: para continuidad real con pantalla apagada, activa Notificaciones y selecciona «Sin restricciones» de batería.")
        }
        sb.appendLine("Estado captura: $runtimeSummary")
        sb.appendLine("Resumen: total=${selectedEntries.size} | partidas=${selectedGroups.size}/$maxSessions | repite=$repeatCount | no_reconocida=$unrecCount | ambigua=$ambigCount")
        sb.appendLine("Privacidad: SIN grabaciones de audio, SIN datos personales, SIN envíos automáticos.")
        sb.appendLine()

        if (selectedGroups.isEmpty()) {
            sb.appendLine("(Sin fallos registrados aún.)")
        } else {
            selectedGroups.forEach { (sid, list) ->
                val tag = list.lastOrNull()?.buildTag ?: defaultBuildTag
                sb.appendLine("--- PARTIDA $sid [$tag] (${list.size} ${if (list.size == 1) "fallo" else "fallos"}) ---")
                list.forEach { entry ->
                    sb.appendLine(entry.toReportBlock())
                    sb.appendLine()
                }
            }
        }
        return sb.toString().trimEnd()
    }

    private fun trimLocked() {
        // 1) Rotación FIFO estricta por número máximo de partidas (100)
        val distinctIds = linkedSetOf<Int>()
        buffer.forEach { distinctIds.add(it.gameSessionId) }
        while (distinctIds.size > maxSessions) {
            val oldestId = distinctIds.first()
            val it = buffer.iterator()
            while (it.hasNext()) {
                if (it.next().gameSessionId == oldestId) it.remove()
            }
            distinctIds.remove(oldestId)
        }
        // 2) Tope de seguridad por total de entradas
        while (buffer.size > maxTotalEntries) {
            buffer.removeFirst()
        }
        // 3) Tope de seguridad aproximado en disco (< 200 KB) eliminando la partida más antigua
        var approxBytes = buffer.sumOf { it.toTsvLine().toByteArray(Charsets.UTF_8).size.toLong() + 1L }
        while (approxBytes > maxDiskBytes && buffer.isNotEmpty()) {
            val oldestSession = buffer.first().gameSessionId
            val it = buffer.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.gameSessionId == oldestSession) {
                    approxBytes -= e.toTsvLine().toByteArray(Charsets.UTF_8).size.toLong() + 1L
                    it.remove()
                } else {
                    break
                }
            }
            // Si una sola partida superase el tope, quitar el registro más antiguo
            if (approxBytes > maxDiskBytes && buffer.isNotEmpty() && buffer.first().gameSessionId == oldestSession) {
                val removed = buffer.removeFirst()
                approxBytes -= removed.toTsvLine().toByteArray(Charsets.UTF_8).size.toLong() + 1L
            }
        }
    }

    private fun publishLocked(snapshot: List<VoiceFailureEntry>) {
        _entries.value = snapshot.asReversed()
        _count.value = snapshot.size
        val distinctSessions = snapshot.map { it.gameSessionId }.distinct()
        val lastSid = distinctSessions.maxOrNull() ?: 0
        val lastCount = if (lastSid > 0) snapshot.count { it.gameSessionId == lastSid } else 0
        _sessionSummary.value = VoiceFailureSessionSummary(
            sessionsWithFailures = distinctSessions.size,
            maxSessions = maxSessions,
            lastSessionId = lastSid,
            lastSessionFailureCount = lastCount,
            totalFailures = snapshot.size
        )
    }

    private fun persistSessionSeq(seq: Int) {
        val sf = seqFile ?: return
        val task = Runnable {
            runCatching {
                sf.parentFile?.mkdirs()
                sf.writeText(seq.toString(), Charsets.UTF_8)
            }
        }
        if (ioExecutor != null) {
            ioExecutor.execute(task)
        } else {
            task.run()
        }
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
        val loadedSeq = seqFile?.takeIf { it.exists() }?.let {
            runCatching { it.readText(Charsets.UTF_8).trim().toIntOrNull() }.getOrNull()
        } ?: 0
        val loaded = if (f.exists()) {
            runCatching {
                f.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.mapNotNull { VoiceFailureEntry.fromTsvLine(it) }.toList()
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        synchronized(lock) {
            val pending = buffer.toList()
            buffer.clear()
            loaded.forEach { buffer.addLast(it) }
            pending.forEach { buffer.addLast(it) }
            val maxExisting = buffer.maxOfOrNull { it.gameSessionId } ?: 0
            currentSessionId = maxOf(currentSessionId, loadedSeq, maxExisting).coerceAtLeast(1)
            trimLocked()
            publishLocked(buffer.toList())
        }
    }

    companion object {
        const val BUILD_TAG = "AUT-14E"
        const val DEFAULT_MAX_SESSIONS = 100
        const val DEFAULT_MAX_TOTAL_ENTRIES = 1_000
        const val DEFAULT_MAX_DISK_BYTES = 200_000L
    }
}
