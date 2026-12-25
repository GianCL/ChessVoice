package com.chessvoice.app.core.tactics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.chessvoice.core.data.LichessPgnExporter
import com.chessvoice.core.data.LiveEvalPolicy
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.LiveMirrorSnapshot
import com.chessvoice.core.data.RateLimitBackoffPolicy
import com.chessvoice.core.data.TournamentResultProposal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class LiveMirrorPushPayload(
    val roomId: String,
    val mode: String,
    val whiteName: String,
    val blackName: String,
    val eventName: String,
    val round: Int,
    val board: Int,
    val fen: String,
    val pgn: String,
    val result: String,
    val seq: Int,
    val evalCp: Int? = null,
    val mateIn: Int? = null,
    val bestLines: List<String> = emptyList(),
    val tournamentRef: String = "",
    val boardUid: String = ""
)

@Serializable
private data class ResultProposalPayload(
    val tournamentRef: String,
    val boardUid: String,
    val round: Int,
    val whiteName: String,
    val blackName: String,
    val proposedResult: String,
    val pgn: String
)

@Serializable
data class LiveBestMovesResponse(
    val ok: Boolean = false,
    val locked: Boolean = false,
    val evalCp: Int? = null,
    val mateIn: Int? = null,
    val bestLines: List<String> = emptyList()
)

@Serializable
data class LiveMirrorPushResult(
    val ok: Boolean = false,
    val roomId: String = "",
    val viewerUrl: String = "",
    val pgnUrl: String = "",
    val queuedOffline: Boolean = false
)

/**
 * Cliente ligero sin token para salas espejo en vivo (`AUT-53`), con debounce, cola offline
 * y utilidades de copia/compartición para **Lichess Análisis**.
 */
class LiveMirrorClient(
    private val baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL,
    private val outbox: LiveMirrorOutboxQueue = LiveMirrorOutboxQueue(),
    private val backoff: RateLimitBackoffPolicy = RateLimitBackoffPolicy()
) {
    private val json = Json { ignoreUnknownKeys = true }

    val pendingCount: Int get() = outbox.pendingCount()

    fun viewerUrlFor(roomId: String): String = LiveMirrorOutboxQueue.buildViewerUrl(baseUrl, roomId)

    fun pgnUrlFor(roomId: String): String = LiveMirrorOutboxQueue.buildPgnUrl(baseUrl, roomId)

    suspend fun enqueueAndPush(
        snapshot: LiveMirrorSnapshot,
        forceImmediate: Boolean = false
    ): LiveMirrorPushResult {
        val accepted = outbox.enqueue(snapshot, forceImmediate = forceImmediate)
        if (!accepted) {
            return LiveMirrorPushResult(ok = false, roomId = snapshot.roomId)
        }
        return flushNext()
    }

    suspend fun flushNext(): LiveMirrorPushResult = withContext(Dispatchers.IO) {
        val snap = outbox.peekNext() ?: return@withContext LiveMirrorPushResult(ok = true)
        if (!backoff.canSendNow()) {
            return@withContext LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
        }
        if (baseUrl.isBlank()) {
            return@withContext LiveMirrorPushResult(
                ok = false,
                roomId = snap.roomId,
                viewerUrl = viewerUrlFor(snap.roomId),
                pgnUrl = pgnUrlFor(snap.roomId),
                queuedOffline = true
            )
        }
        runCatching {
            val payload = json.encodeToString(
                LiveMirrorPushPayload(
                    roomId = snap.roomId,
                    mode = snap.mode.apiKey,
                    whiteName = LichessPgnExporter.sanitizePgnHeaderValue(snap.whiteName),
                    blackName = LichessPgnExporter.sanitizePgnHeaderValue(snap.blackName),
                    eventName = LichessPgnExporter.sanitizePgnHeaderValue(snap.eventName, "Partida Reyes del Ajedrez"),
                    round = snap.round.coerceAtLeast(1),
                    board = snap.board.coerceAtLeast(1),
                    fen = snap.fen.trim().take(120),
                    pgn = LichessPgnExporter.sanitizeRawPgnForExport(snap.pgn),
                    result = LichessPgnExporter.normalizeResult(snap.result),
                    seq = snap.seq.coerceAtLeast(1),
                    evalCp = LiveEvalPolicy.clampEvalCp(snap.evalCp),
                    mateIn = snap.mateIn?.coerceIn(-99, 99),
                    bestLines = LiveEvalPolicy.sanitizeBestLinesForMode(snap.mode, snap.result, snap.bestLines),
                    tournamentRef = snap.tournamentRef.trim().take(60),
                    boardUid = snap.boardUid.trim().take(40)
                )
            )
            val conn = (URL("${baseUrl.trimEnd('/')}/api/live/push").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                when {
                    conn.responseCode in 200..299 -> {
                        backoff.reset()
                        outbox.markSent(snap.roomId, snap.seq)
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        runCatching { json.decodeFromString<LiveMirrorPushResult>(body) }.getOrElse {
                            LiveMirrorPushResult(
                                ok = true,
                                roomId = snap.roomId,
                                viewerUrl = viewerUrlFor(snap.roomId),
                                pgnUrl = pgnUrlFor(snap.roomId)
                            )
                        }
                    }
                    conn.responseCode == 429 -> {
                        backoff.recordRateLimit(conn.getHeaderField("Retry-After"))
                        LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
                    }
                    else -> LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
        }
    }

    /**
     * Consulta mejores jugadas bajo demanda exclusivamente para una sala seleccionada.
     */
    suspend fun fetchBestMovesForRoom(roomId: String): LiveBestMovesResponse = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext LiveBestMovesResponse(ok = false)
        runCatching {
            val conn = (URL("${baseUrl.trimEnd('/')}/api/live/${roomId.trim()}/best-moves").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
            }
            try {
                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (body.isBlank()) LiveBestMovesResponse(ok = false)
                else json.decodeFromString<LiveBestMovesResponse>(body)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(LiveBestMovesResponse(ok = false))
    }

    /**
     * Envía una propuesta de resultado a la cola del árbitro (`pending_arbiter`, nunca auto-confirmada).
     */
    suspend fun submitResultProposal(proposal: TournamentResultProposal): Boolean = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext false
        if (!outbox.canPublishNames(proposal.whiteName, proposal.blackName)) return@withContext false
        runCatching {
            val payload = json.encodeToString(
                ResultProposalPayload(
                    tournamentRef = proposal.tournamentRef.trim().take(60),
                    boardUid = proposal.boardUid.trim().take(40),
                    round = proposal.round.coerceAtLeast(1),
                    whiteName = LichessPgnExporter.sanitizePgnHeaderValue(proposal.whiteName),
                    blackName = LichessPgnExporter.sanitizePgnHeaderValue(proposal.blackName),
                    proposedResult = proposal.proposedResult,
                    pgn = LichessPgnExporter.sanitizeRawPgnForExport(proposal.pgn)
                )
            )
            val conn = (URL("${baseUrl.trimEnd('/')}/api/tournament/result-proposals").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    companion object {
        fun copyAndSharePgn(context: Context, rawPgn: String, shareTitle: String = "Exportar PGN para Lichess Análisis") {
            val clean = LichessPgnExporter.sanitizeRawPgnForExport(rawPgn)
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText("PGN Reyes del Ajedrez", clean))
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, shareTitle)
                putExtra(Intent.EXTRA_TEXT, clean)
            }
            context.startActivity(Intent.createChooser(sendIntent, shareTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun shareLiveMirrorLink(context: Context, roomId: String, baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL) {
            val url = LiveMirrorOutboxQueue.buildViewerUrl(baseUrl, roomId)
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText("Enlace espejo en vivo", url))
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Partida en vivo — Reyes del Ajedrez")
                putExtra(Intent.EXTRA_TEXT, url)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Compartir espejo en vivo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
