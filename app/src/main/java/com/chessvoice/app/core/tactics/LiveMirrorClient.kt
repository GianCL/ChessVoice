package com.chessvoice.app.core.tactics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.chessvoice.core.data.LichessPgnExporter
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.LiveMirrorSnapshot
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
    val seq: Int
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
    private val outbox: LiveMirrorOutboxQueue = LiveMirrorOutboxQueue()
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
                    seq = snap.seq.coerceAtLeast(1)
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
                if (conn.responseCode in 200..299) {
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
                } else {
                    LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true)
        }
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
