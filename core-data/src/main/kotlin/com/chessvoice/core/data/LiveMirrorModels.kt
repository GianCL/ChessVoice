package com.chessvoice.core.data

import kotlinx.serialization.Serializable

/**
 * Modalidades de sala espejo en vivo sin token (`AUT-53`).
 */
@Serializable
enum class LiveMirrorMode(val apiKey: String, val labelEs: String, val ttlHours: Int) {
    CASUAL("casual", "Amistosa", 1),
    TOURNAMENT("tournament", "Torneo", 24),
    SIMUL("simul", "Simultánea", 12)
}

@Serializable
data class LiveMirrorSnapshot(
    val roomId: String,
    val mode: LiveMirrorMode = LiveMirrorMode.CASUAL,
    val whiteName: String,
    val blackName: String,
    val eventName: String = "Partida Reyes del Ajedrez",
    val round: Int = 1,
    val board: Int = 1,
    val fen: String,
    val pgn: String,
    val result: String = "*",
    val seq: Int = 1,
    val evalCp: Int? = null,
    val mateIn: Int? = null,
    val bestLines: List<String> = emptyList(),
    val tournamentRef: String = "",
    val boardUid: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isFinalResult: Boolean
        get() = result == "1-0" || result == "0-1" || result == "1/2-1/2"
}

/**
 * Política de evaluación en vivo y *fair play* (`AUT-54`):
 * - Barra de evaluación derivada de `evalCp` / `mateIn`.
 * - En torneos en curso (`result == "*"`), jamás se exponen mejores jugadas en vivo.
 */
object LiveEvalPolicy {
    fun clampEvalCp(cp: Int?): Int? = cp?.coerceIn(-10_000, 10_000)

    fun whiteAdvantageFraction(evalCp: Int?, mateIn: Int?): Float = when {
        mateIn != null && mateIn > 0 -> 1.0f
        mateIn != null && mateIn < 0 -> 0.0f
        evalCp == null -> 0.5f
        else -> {
            val clamped = evalCp.coerceIn(-1000, 1000)
            (0.5f + (clamped / 2000f)).coerceIn(0.02f, 0.98f)
        }
    }

    fun canShowLiveBestMoves(mode: LiveMirrorMode, result: String): Boolean {
        val norm = LichessPgnExporter.normalizeResult(result)
        return mode != LiveMirrorMode.TOURNAMENT || norm != "*"
    }

    fun sanitizeBestLinesForMode(
        mode: LiveMirrorMode,
        result: String,
        lines: List<String>,
        maxLines: Int = 3
    ): List<String> {
        if (!canShowLiveBestMoves(mode, result)) return emptyList()
        return lines
            .map { it.trim().take(60) }
            .filter { it.isNotEmpty() }
            .take(maxLines.coerceAtLeast(1))
    }
}

/**
 * Exportador PGN estándar compatible con **Lichess Análisis** (`AUT-53`),
 * con sanitización estricta contra correos, saltos de línea y comillas malformadas.
 */
object LichessPgnExporter {
    private val emailRegex = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val validResults = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun normalizeResult(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        return if (clean in validResults) clean else "*"
    }

    fun sanitizePgnHeaderValue(raw: String?, fallback: String = "—"): String {
        val cleaned = raw
            ?.replace(emailRegex, "")
            ?.replace('"', '\'')
            ?.replace('[', '(')
            ?.replace(']', ')')
            ?.replace(Regex("""[\r\n]+"""), " ")
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            .orEmpty()
        return cleaned.ifBlank { fallback }
    }

    fun sanitizeRawPgnForExport(rawPgn: String): String =
        rawPgn
            .lines()
            .filterNot { line ->
                val l = line.trim().lowercase()
                l.startsWith("[email ") || l.startsWith("[whiteemail ") || l.startsWith("[blackemail ")
            }
            .joinToString("\n") { line -> line.replace(emailRegex, "") }
            .trim()

    fun formatStandardPgn(
        event: String,
        site: String = "Reyes del Ajedrez",
        dateIso: String,
        white: String,
        black: String,
        result: String = "*",
        movesSan: List<String>,
        round: Int? = null,
        initialFen: String? = null
    ): String {
        val normRes = normalizeResult(result)
        val normDate = dateIso.trim().replace('-', '.').ifBlank { "????.??.??" }
        val sb = StringBuilder()
        sb.appendLine("""[Event "${sanitizePgnHeaderValue(event, "Partida Reyes del Ajedrez")}"]""")
        sb.appendLine("""[Site "${sanitizePgnHeaderValue(site, "Reyes del Ajedrez")}"]""")
        sb.appendLine("""[Date "${sanitizePgnHeaderValue(normDate, "????.??.??")}"]""")
        if (round != null && round > 0) {
            sb.appendLine("""[Round "$round"]""")
        }
        sb.appendLine("""[White "${sanitizePgnHeaderValue(white, "Blancas")}"]""")
        sb.appendLine("""[Black "${sanitizePgnHeaderValue(black, "Negras")}"]""")
        sb.appendLine("""[Result "$normRes"]""")
        if (!initialFen.isNullOrBlank()) {
            sb.appendLine("""[SetUp "1"]""")
            sb.appendLine("""[FEN "${sanitizePgnHeaderValue(initialFen)}"]""")
        }
        sb.appendLine()
        if (movesSan.isNotEmpty()) {
            val moveLine = movesSan.chunked(2).mapIndexed { idx, pair ->
                val num = idx + 1
                if (pair.size == 2) "$num. ${pair[0]} ${pair[1]}" else "$num. ${pair[0]}"
            }.joinToString(" ")
            sb.append(moveLine).append(' ').append(normRes)
        } else {
            sb.append(normRes)
        }
        return sb.toString().trimEnd()
    }
}

/**
 * Cola en memoria con **debounce** y reintento offline para espejo en vivo (`AUT-53`).
 * Los cierres de partida (`1-0`, `0-1`, `1/2-1/2`) omiten el debounce para publicarse de inmediato.
 */
class LiveMirrorOutboxQueue(
    private val debounceMs: Long = 800L
) {
    private val pendingByRoom = LinkedHashMap<String, LiveMirrorSnapshot>()
    private val lastEnqueuedMsByRoom = HashMap<String, Long>()
    private val lastSentSeqByRoom = HashMap<String, Int>()

    @Synchronized
    fun canPublishNames(whiteName: String, blackName: String): Boolean =
        DinoLeaderboardGuards.isValidRankedName(whiteName) &&
            DinoLeaderboardGuards.isValidRankedName(blackName)

    @Synchronized
    fun enqueue(
        snapshot: LiveMirrorSnapshot,
        nowMs: Long = System.currentTimeMillis(),
        forceImmediate: Boolean = false
    ): Boolean {
        val room = snapshot.roomId.trim()
        if (!ROOM_ID_REGEX.matches(room)) return false
        if (!canPublishNames(snapshot.whiteName, snapshot.blackName)) return false
        val lastSentSeq = lastSentSeqByRoom[room] ?: 0
        if (snapshot.seq < lastSentSeq) return false

        val lastTime = lastEnqueuedMsByRoom[room] ?: Long.MIN_VALUE
        val bypassDebounce = forceImmediate || snapshot.isFinalResult
        if (!bypassDebounce && lastTime != Long.MIN_VALUE && (nowMs - lastTime) < debounceMs) {
            return false
        }
        pendingByRoom[room] = snapshot.copy(
            roomId = room,
            result = LichessPgnExporter.normalizeResult(snapshot.result),
            evalCp = LiveEvalPolicy.clampEvalCp(snapshot.evalCp),
            bestLines = LiveEvalPolicy.sanitizeBestLinesForMode(snapshot.mode, snapshot.result, snapshot.bestLines),
            pgn = LichessPgnExporter.sanitizeRawPgnForExport(snapshot.pgn)
        )
        lastEnqueuedMsByRoom[room] = nowMs
        return true
    }

    @Synchronized
    fun pendingCount(): Int = pendingByRoom.size

    @Synchronized
    fun peekNext(): LiveMirrorSnapshot? = pendingByRoom.values.firstOrNull()

    @Synchronized
    fun markSent(roomId: String, seq: Int) {
        val cur = pendingByRoom[roomId]
        if (cur != null && cur.seq <= seq) {
            pendingByRoom.remove(roomId)
        }
        val prev = lastSentSeqByRoom[roomId] ?: 0
        if (seq > prev) lastSentSeqByRoom[roomId] = seq
    }

    companion object {
        val ROOM_ID_REGEX = Regex("""^[A-Za-z0-9_-]{4,48}$""")

        fun buildViewerUrl(baseUrl: String, roomId: String): String =
            "${baseUrl.trimEnd('/')}/api/live/${roomId.trim()}"

        fun buildPgnUrl(baseUrl: String, roomId: String): String =
            "${baseUrl.trimEnd('/')}/api/live/${roomId.trim()}.pgn"
    }
}
