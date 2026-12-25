package com.chessvoice.app.core.tactics

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.chessvoice.core.data.ArbiterProposalStatus
import com.chessvoice.core.data.BroadcastChannelMode
import com.chessvoice.core.data.LichessPgnExporter
import com.chessvoice.core.data.LiveEvalPolicy
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LiveMirrorChooserPolicy
import com.chessvoice.core.data.LiveMirrorOutboxQueue
import com.chessvoice.core.data.LiveMirrorShareHelper
import com.chessvoice.core.data.LiveMirrorSharePayload
import com.chessvoice.core.data.LiveMirrorSnapshot
import com.chessvoice.core.data.RateLimitBackoffPolicy
import com.chessvoice.core.data.TournamentResultProposal
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
    val queuedOffline: Boolean = false,
    val relayStatus: String = ""
)

data class LiveMirrorHttpReply(
    val code: Int,
    val body: String = "",
    val retryAfterHeader: String? = null
)

data class LiveMirrorPublishOutcome(
    val pushResult: LiveMirrorPushResult,
    val proposalSubmitted: Boolean = false,
    val debouncedOrBlocked: Boolean = false
)

/**
 * Cliente ligero sin token para salas espejo en vivo (`AUT-53`..`AUT-56`), con debounce,
 * cola offline, backoff `HTTP 429` y utilidades de copia/compartición para **Lichess Análisis**.
 */
class LiveMirrorClient(
    private val baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL,
    private val outbox: LiveMirrorOutboxQueue = LiveMirrorOutboxQueue(),
    private val backoff: RateLimitBackoffPolicy = RateLimitBackoffPolicy(),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val httpPost: (url: String, jsonBody: String) -> LiveMirrorHttpReply = ::defaultHttpPost
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    var lastRelayStatus: String = "idle"
        private set

    @Volatile
    var lastRelayUpdatedAtMs: Long? = null
        private set

    @Volatile
    var lastQueuedOffline: Boolean = false
        private set

    @Volatile
    var lastProposalSubmitted: Boolean = false
        private set

    val pendingCount: Int get() = outbox.pendingCount()

    fun viewerUrlFor(roomId: String): String = LiveMirrorOutboxQueue.buildViewerUrl(baseUrl, roomId)

    fun pgnUrlFor(roomId: String): String = LiveMirrorOutboxQueue.buildPgnUrl(baseUrl, roomId)

    suspend fun enqueueAndPush(
        snapshot: LiveMirrorSnapshot,
        forceImmediate: Boolean = false
    ): LiveMirrorPushResult {
        val now = clockMs()
        val accepted = outbox.enqueue(snapshot, nowMs = now, forceImmediate = forceImmediate)
        if (!accepted) {
            return LiveMirrorPushResult(ok = false, roomId = snapshot.roomId)
        }
        return flushNext()
    }

    /**
     * Encola y publica un snapshot de partida (`AUT-56`). Si el modo es `OFFICIAL_BROADCAST`
     * y la partida ya terminó (`result != "*"`), también envía la propuesta a `pending_arbiter`
     * (bloqueando invitados y sin lanzar excepciones).
     */
    suspend fun publishMatchSnapshot(
        snapshot: LiveMirrorSnapshot,
        config: LiveMirrorChannelConfig,
        forceImmediate: Boolean = false
    ): LiveMirrorPublishOutcome {
        val now = clockMs()
        val bypassDebounce = forceImmediate || snapshot.isFinalResult
        val accepted = outbox.enqueue(snapshot, nowMs = now, forceImmediate = bypassDebounce)
        if (!accepted) {
            return LiveMirrorPublishOutcome(
                pushResult = LiveMirrorPushResult(ok = false, roomId = snapshot.roomId),
                proposalSubmitted = false,
                debouncedOrBlocked = true
            )
        }
        val pushRes = flushNext()
        var propSent = false
        if (config.mode == BroadcastChannelMode.OFFICIAL_BROADCAST && snapshot.isFinalResult) {
            val proposal = TournamentResultProposal(
                tournamentRef = config.tournamentRef.ifBlank { snapshot.eventName }.take(60),
                boardUid = config.boardUid.ifBlank { snapshot.roomId }.take(40),
                round = snapshot.round.coerceAtLeast(1),
                whiteName = snapshot.whiteName,
                blackName = snapshot.blackName,
                proposedResult = snapshot.result,
                pgn = snapshot.pgn,
                status = ArbiterProposalStatus.PENDING_ARBITER
            )
            propSent = submitResultProposal(proposal)
            lastProposalSubmitted = propSent
        }
        return LiveMirrorPublishOutcome(pushResult = pushRes, proposalSubmitted = propSent)
    }

    suspend fun flushNext(): LiveMirrorPushResult = withContext(Dispatchers.IO) {
        val snap = outbox.peekNext() ?: return@withContext LiveMirrorPushResult(ok = true)
        val now = clockMs()
        if (!backoff.canSendNow(now)) {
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
            val reply = httpPost("${baseUrl.trimEnd('/')}/api/live/push", payload)
            when {
                reply.code in 200..299 -> {
                    backoff.reset()
                    outbox.markSent(snap.roomId, snap.seq)
                    val parsed = runCatching { json.decodeFromString<LiveMirrorPushResult>(reply.body) }.getOrElse {
                        LiveMirrorPushResult(
                            ok = true,
                            roomId = snap.roomId,
                            viewerUrl = viewerUrlFor(snap.roomId),
                            pgnUrl = pgnUrlFor(snap.roomId)
                        )
                    }
                    lastQueuedOffline = false
                    if (parsed.relayStatus.isNotBlank()) {
                        lastRelayStatus = sanitizeRelayStatus(parsed.relayStatus)
                        lastRelayUpdatedAtMs = clockMs()
                    }
                    parsed
                }
                reply.code == 429 -> {
                    backoff.recordRateLimit(reply.retryAfterHeader, nowMs = clockMs())
                    lastQueuedOffline = true
                    lastRelayStatus = "rate_limited"
                    lastRelayUpdatedAtMs = clockMs()
                    LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true, relayStatus = "rate_limited")
                }
                else -> {
                    lastQueuedOffline = true
                    lastRelayStatus = "queued_offline"
                    LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true, relayStatus = "queued_offline")
                }
            }
        }.getOrElse {
            lastQueuedOffline = true
            lastRelayStatus = "queued_offline"
            LiveMirrorPushResult(ok = false, roomId = snap.roomId, queuedOffline = true, relayStatus = "queued_offline")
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
        if (!backoff.canSendNow(clockMs())) return@withContext false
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
            val reply = httpPost("${baseUrl.trimEnd('/')}/api/tournament/result-proposals", payload)
            when {
                reply.code in 200..299 -> true
                reply.code == 429 -> {
                    backoff.recordRateLimit(reply.retryAfterHeader, nowMs = clockMs())
                    false
                }
                else -> false
            }
        }.getOrDefault(false)
    }

    companion object {
        val shared: LiveMirrorClient by lazy { LiveMirrorClient() }
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

        fun sanitizeRelayStatus(raw: String?): String =
            raw.orEmpty().trim().lowercase().replace(Regex("[^a-z0-9_]"), "").take(24).ifBlank { "idle" }

        fun relayStatusLabelEs(rawStatus: String?): String = when (sanitizeRelayStatus(rawStatus)) {
            "sent" -> "Enviado a Lichess"
            "queued" -> "Encolado hacia Lichess"
            "unconfigured" -> "Espejo activo (sin token Lichess)"
            "unmapped" -> "Espejo activo (sin mapeo)"
            "rate_limited", "backoff" -> "Espera por límite (HTTP 429)"
            "debounced" -> "Espera breve (debounce)"
            "queued_offline" -> "En cola offline"
            "error" -> "Error temporal de relé"
            "not_applicable" -> "Solo espejo local/web"
            else -> "En espera"
        }

        private fun defaultHttpPost(url: String, jsonBody: String): LiveMirrorHttpReply {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            return try {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                LiveMirrorHttpReply(
                    code = code,
                    body = body,
                    retryAfterHeader = conn.getHeaderField("Retry-After")
                )
            } finally {
                conn.disconnect()
            }
        }

        fun buildSnapshotFromMatch(
            matchState: TwoPlayerMatchState,
            clockLabel: String,
            config: LiveMirrorChannelConfig,
            evalCp: Int? = null,
            mateIn: Int? = null,
            bestLines: List<String> = emptyList()
        ): LiveMirrorSnapshot {
            val roomId = config.buildLiveRoomId(matchState.whiteName, matchState.blackName)
            val rawPgn = TwoPlayerMatchEngine.exportPgn(matchState, clockLabel)
            val seq = (matchState.moves.size + if (matchState.isFinished) 1 else 0).coerceAtLeast(1)
            return LiveMirrorSnapshot(
                roomId = roomId,
                mode = config.mirrorMode,
                whiteName = LichessPgnExporter.sanitizePgnHeaderValue(matchState.whiteName),
                blackName = LichessPgnExporter.sanitizePgnHeaderValue(matchState.blackName),
                eventName = LichessPgnExporter.sanitizePgnHeaderValue(matchState.eventName, "Partida Reyes del Ajedrez"),
                fen = matchState.currentBoard.toFen(),
                pgn = LichessPgnExporter.sanitizeRawPgnForExport(rawPgn),
                result = matchState.result.pgnValue,
                seq = seq,
                evalCp = LiveEvalPolicy.clampEvalCp(evalCp),
                mateIn = mateIn?.coerceIn(-99, 99),
                bestLines = LiveEvalPolicy.sanitizeBestLinesForMode(
                    mode = config.mirrorMode,
                    result = matchState.result.pgnValue,
                    lines = bestLines
                ),
                tournamentRef = config.tournamentRef,
                boardUid = config.boardUid
            )
        }

        fun autoSyncMatchSnapshotAsync(
            matchState: TwoPlayerMatchState,
            clockLabel: String,
            config: LiveMirrorChannelConfig,
            evalCp: Int? = null,
            mateIn: Int? = null,
            bestLines: List<String> = emptyList()
        ) {
            if (matchState.moves.isEmpty() && !matchState.isFinished) return
            val snapshot = buildSnapshotFromMatch(matchState, clockLabel, config, evalCp, mateIn, bestLines)
            ioScope.launch {
                shared.publishMatchSnapshot(snapshot, config, forceImmediate = matchState.isFinished)
            }
        }

        fun shareAndPushMatchMirror(
            context: Context,
            matchState: TwoPlayerMatchState,
            clockLabel: String,
            config: LiveMirrorChannelConfig,
            baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL,
            evalCp: Int? = null,
            mateIn: Int? = null,
            bestLines: List<String> = emptyList(),
            afterOverlayDismiss: Boolean = false
        ): Boolean {
            val snapshot = buildSnapshotFromMatch(matchState, clockLabel, config, evalCp, mateIn, bestLines)
            val launched = shareLiveMirrorLink(
                context = context,
                roomId = snapshot.roomId,
                baseUrl = baseUrl,
                config = config,
                afterOverlayDismiss = afterOverlayDismiss
            )
            ioScope.launch {
                shared.publishMatchSnapshot(snapshot, config, forceImmediate = true)
            }
            return launched
        }

        private tailrec fun findActivity(context: Context): Activity? = when (context) {
            is Activity -> context
            is ContextWrapper -> {
                val base = context.baseContext ?: return null
                if (base === context) null else findActivity(base)
            }
            else -> null
        }

        fun copyToClipboard(context: Context, label: String, text: String) {
            runCatching {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cb?.setPrimaryClip(ClipData.newPlainText(label, text))
            }
        }

        /**
         * Lanza `Intent.ACTION_SEND` / chooser desacoplado de modales o banners.
         * - Copia al portapapeles de inmediato (sanitizado).
         * - Solo añade `FLAG_ACTIVITY_NEW_TASK` cuando no hay `Activity` (evita glitches de foco en MIUI).
         * - Con `afterOverlayDismiss = true`, espera `DIALOG_DISMISS_DELAY_MS` tras cerrar el diálogo.
         */
        fun launchShareChooser(
            context: Context,
            payload: LiveMirrorSharePayload,
            afterOverlayDismiss: Boolean = false
        ): Boolean {
            copyToClipboard(context, payload.clipLabel, payload.text)
            val activity = findActivity(context)
            val targetContext: Context = activity ?: context.applicationContext ?: context
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, payload.subject)
                putExtra(Intent.EXTRA_TEXT, payload.text)
            }
            val chooser = Intent.createChooser(sendIntent, payload.chooserTitle)
            if (LiveMirrorChooserPolicy.shouldAddNewTaskFlag(hasActivityContext = activity != null)) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val dispatch = Runnable {
                val alive = LiveMirrorChooserPolicy.canLaunchOnActivity(
                    hasActivity = activity != null,
                    isFinishing = activity?.isFinishing == true,
                    isDestroyed = activity?.isDestroyed == true
                )
                if (alive) {
                    runCatching { targetContext.startActivity(chooser) }
                }
            }
            val delayMs = LiveMirrorChooserPolicy.resolveLaunchDelayMs(afterOverlayDismiss)
            if (delayMs > 0L) {
                mainHandler.postDelayed(dispatch, delayMs)
                return true
            }
            return runCatching {
                val alive = LiveMirrorChooserPolicy.canLaunchOnActivity(
                    hasActivity = activity != null,
                    isFinishing = activity?.isFinishing == true,
                    isDestroyed = activity?.isDestroyed == true
                )
                if (alive) {
                    targetContext.startActivity(chooser)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }

        fun copyAndSharePgn(
            context: Context,
            rawPgn: String,
            shareTitle: String = "Exportar PGN para Lichess Análisis",
            afterOverlayDismiss: Boolean = false
        ): Boolean {
            val payload = LiveMirrorShareHelper.buildPgnSharePayload(rawPgn, shareTitle)
            return launchShareChooser(context, payload, afterOverlayDismiss = afterOverlayDismiss)
        }

        fun shareLiveMirrorLink(
            context: Context,
            roomId: String,
            baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL,
            config: LiveMirrorChannelConfig = LiveMirrorChannelConfig(),
            afterOverlayDismiss: Boolean = false
        ): Boolean {
            val payload = LiveMirrorShareHelper.buildMirrorLinkSharePayload(
                baseUrl = baseUrl,
                roomId = roomId,
                config = config
            )
            return launchShareChooser(context, payload, afterOverlayDismiss = afterOverlayDismiss)
        }

        fun shareConfiguredMirrorForMatch(
            context: Context,
            whiteName: String,
            blackName: String,
            moveCount: Int,
            config: LiveMirrorChannelConfig,
            baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL,
            afterOverlayDismiss: Boolean = false
        ): Boolean {
            val safeRoom = config.buildSafeRoomId(whiteName, blackName, moveCount)
            return shareLiveMirrorLink(
                context = context,
                roomId = safeRoom,
                baseUrl = baseUrl,
                config = config,
                afterOverlayDismiss = afterOverlayDismiss
            )
        }

        fun canPublishModeOnline(whiteName: String, blackName: String, mode: BroadcastChannelMode): Boolean {
            val allowed = LiveMirrorShareHelper.canPublishOnline(whiteName, blackName)
            return allowed && (mode == BroadcastChannelMode.CASUAL_MIRROR || mode == BroadcastChannelMode.OFFICIAL_BROADCAST)
        }
    }
}
