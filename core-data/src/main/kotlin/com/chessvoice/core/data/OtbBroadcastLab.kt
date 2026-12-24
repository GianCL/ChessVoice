package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PgnHeaders
import com.chessvoice.core.chess.RecordedMove
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI

/**
 * Grabador PGN en memoria respaldado exclusivamente por `:core-chess` (`AUT-20-BROADCAST-LAB`).
 * Nunca persiste fotografías ni PGN en disco (`persistFramesToDisk = false`).
 */
class OtbPgnRecorder(
    private val headers: PgnHeaders = PgnHeaders(
        event = "Tablero físico (Beta)",
        site = "Reyes del Ajedrez OTB",
        white = "Blancas",
        black = "Negras",
        result = "*"
    ),
    val persistFramesToDisk: Boolean = false
) {
    private val game: ChessGame = ChessGame.newGame().getOrThrow()

    fun currentFen(): String = game.toFen()
    fun currentBoard(): ChessBoard = ChessBoard.fromFen(game.toFen()).getOrThrow()
    fun lastMove(): Move? = game.history.lastOrNull()?.move
    fun moveCount(): Int = game.history.size
    fun lastSan(): String? = game.history.lastOrNull()?.san
    fun canUndo(): Boolean = game.canUndo()
    fun status(): GameStatus = game.status()
    fun legalMoves(): List<Move> = game.legalMoves()

    /**
     * Valida una jugada UCI candidata contra la posición actual sin mutar el tablero.
     */
    fun validateCandidateUci(uci: String, confidence: Float = 1.0f): OtbValidatedMove? {
        val norm = uci.trim().lowercase()
        val boardBefore = game.currentBoard
        val match = boardBefore.legalMoves().firstOrNull { it.toUci() == norm } ?: return null
        val san = SanCodec.toSan(boardBefore, match)
        val probeBoard = ChessBoard.fromFen(boardBefore.toFen()).getOrNull() ?: return null
        probeBoard.makeMove(match)
        val spoken = ChessMoveSpeechFormatter.formatUserMoveConfirmation(
            boardBefore = boardBefore,
            move = match,
            statusAfter = probeBoard.gameStatus(),
            sanHint = san
        )
        return OtbValidatedMove(
            uci = match.toUci(),
            san = san,
            spokenSpanish = spoken,
            confidence = confidence
        )
    }

    /**
     * Crea un `OtbMoveValidator` que acepta transiciones cuyo `newSignature` contenga una jugada UCI legal.
     */
    fun createMoveValidator(): OtbMoveValidator = OtbMoveValidator { _, newSignature, confidence ->
        validateCandidateUci(newSignature, confidence)
    }

    /**
     * Aplica y registra una jugada UCI legal. Devuelve `null` si es ilegal.
     */
    fun recordValidatedMove(move: OtbValidatedMove): RecordedMove? = game.playUci(move.uci)

    /**
     * Aplica y registra directamente una jugada UCI legal si es válida en `:core-chess`.
     */
    fun recordUci(uci: String): RecordedMove? = game.playUci(uci)

    /**
     * Deshace la última jugada registrada en memoria.
     */
    fun undoLastMove(): RecordedMove? = game.undo()

    /**
     * Exporta el PGN actual con cabeceras básicas y resultado real de la posición.
     */
    fun exportPgn(): String = game.toPgn(headers.copy(result = game.pgnResultToken()))

    /**
     * Reinicia la partida en memoria a la posición inicial.
     */
    fun reset() {
        game.reset()
    }

    /**
     * Devuelve la siguiente jugada legal para el simulador de laboratorio (`ENABLE_OTB_CAMERA_LAB`),
     * siguiendo una línea clásica conocida y cayendo al primer movimiento legal si la posición difiere.
     */
    fun pickNextSimulatedCandidate(confidence: Float = 0.98f): OtbValidatedMove? {
        val scripted = listOf(
            "e2e4", "e7e5",
            "g1f3", "b8c6",
            "f1c4", "g8f6",
            "d2d3", "f8c5",
            "c2c3", "e8g8",
            "e1g1", "d7d6"
        )
        val legal = game.legalMoves()
        if (legal.isEmpty()) return null
        val preferredUci = scripted.getOrNull(game.history.size)
        val chosen = legal.firstOrNull { it.toUci() == preferredUci } ?: legal.first()
        return validateCandidateUci(chosen.toUci(), confidence)
    }
}

/**
 * Configuración en memoria para transmisión de PGN a Lichess Broadcast.
 * No almacenar `apiToken` en disco, logs ni control de versiones.
 */
data class OtbBroadcastConfig(
    val mode: OtbBroadcastMode = OtbBroadcastMode.OFF,
    val roundId: String = "",
    val apiToken: String = "",
    val minPushIntervalMs: Long = 2000L,
    val maxQueueSize: Int = 4,
    val maxRetries: Int = 2
) {
    fun hasLiveCredentials(): Boolean = roundId.isNotBlank() && apiToken.isNotBlank()
}

/**
 * Carga útil enviada al transporte. No incluye `apiToken` para impedir fugas en logs o telemetría.
 */
data class OtbBroadcastPushRequest(
    val roundId: String,
    val pgn: String,
    val moveCount: Int,
    val timestampMs: Long
)

data class OtbBroadcastPushResult(
    val ok: Boolean,
    val statusCode: Int = 0,
    val summary: String,
    val dryRun: Boolean = false,
    val throttled: Boolean = false
)

fun interface OtbBroadcastTransport {
    fun pushPgn(request: OtbBroadcastPushRequest, apiToken: String): OtbBroadcastPushResult
}

/**
 * Transporte seguro por defecto (`DRY_RUN`): nunca hace llamadas de red ni exige token real.
 */
class DryRunBroadcastTransport : OtbBroadcastTransport {
    override fun pushPgn(request: OtbBroadcastPushRequest, apiToken: String): OtbBroadcastPushResult {
        val roundLabel = request.roundId.trim().ifBlank { "sin-id" }
        return OtbBroadcastPushResult(
            ok = true,
            statusCode = 200,
            summary = "DRY_RUN OK · ${request.moveCount} jug. (${request.pgn.length} B) → $roundLabel",
            dryRun = true
        )
    }
}

/**
 * Transporte HTTP mínimo hacia `POST /api/broadcast/round/{roundId}/push` de Lichess.
 * Solo se invoca en modo `LIVE` con credenciales proporcionadas en memoria.
 */
class LichessBroadcastHttpTransport(
    private val baseUrl: String = "https://lichess.org",
    private val connectTimeoutMs: Int = 5000,
    private val readTimeoutMs: Int = 5000
) : OtbBroadcastTransport {
    override fun pushPgn(request: OtbBroadcastPushRequest, apiToken: String): OtbBroadcastPushResult {
        val cleanRound = request.roundId.trim()
        if (cleanRound.isEmpty() || apiToken.isBlank()) {
            return OtbBroadcastPushResult(
                ok = false,
                statusCode = 0,
                summary = "Credenciales incompletas (usa DRY_RUN)."
            )
        }
        if (!ROUND_ID_REGEX.matches(cleanRound)) {
            return OtbBroadcastPushResult(
                ok = false,
                statusCode = 0,
                summary = "ID de ronda no válido."
            )
        }
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = URI.create("${baseUrl.trimEnd('/')}/api/broadcast/round/$cleanRound/push").toURL()
            conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${apiToken.trim()}")
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(request.pgn)
                writer.flush()
            }
            val code = conn.responseCode
            val ok = code in 200..299
            val summary = if (ok) {
                "LIVE OK (HTTP $code) · ${request.moveCount} jug."
            } else {
                "LIVE HTTP $code · reintento disponible"
            }
            OtbBroadcastPushResult(ok = ok, statusCode = code, summary = summary, dryRun = false)
        } catch (e: Exception) {
            // Nunca incluir token ni cabeceras en el mensaje de error.
            val reason = e.javaClass.simpleName
            OtbBroadcastPushResult(
                ok = false,
                statusCode = 0,
                summary = "Error de red ($reason)"
            )
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private val ROUND_ID_REGEX = Regex("^[A-Za-z0-9_-]{3,32}$")
    }
}

/**
 * Conector de transmisión PGN con cola corta, throttle, manejo de errores/reintentos y modo `DRY_RUN`.
 */
class OtbLichessBroadcaster(
    private val liveTransport: OtbBroadcastTransport = LichessBroadcastHttpTransport(),
    private val dryRunTransport: OtbBroadcastTransport = DryRunBroadcastTransport(),
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val queue = ArrayDeque<OtbBroadcastPushRequest>()
    private val logEntries = ArrayDeque<String>()

    @Volatile
    var config: OtbBroadcastConfig = OtbBroadcastConfig()
        private set

    @Volatile
    var pushCount: Long = 0L
        private set

    @Volatile
    var lastStatus: String = "Inactivo"
        private set

    @Volatile
    var failedAttempts: Int = 0
        private set

    private var lastPushTimestampMs: Long = Long.MIN_VALUE

    fun updateConfig(newConfig: OtbBroadcastConfig) {
        synchronized(lock) {
            config = newConfig
            if (newConfig.mode == OtbBroadcastMode.OFF) {
                queue.clear()
                failedAttempts = 0
                lastStatus = "Inactivo"
            } else if (lastStatus == "Inactivo") {
                lastStatus = "Listo (${newConfig.mode.name})"
            }
        }
    }

    fun pendingQueueSize(): Int = synchronized(lock) { queue.size }

    fun recentLog(): List<String> = synchronized(lock) { logEntries.toList() }

    /**
     * Encola el PGN más reciente y lo envía si respeta la ventana de throttle (rate limit).
     */
    fun enqueueAndPush(pgn: String, moveCount: Int, forceImmediate: Boolean = false): OtbBroadcastPushResult {
        synchronized(lock) {
            val cfg = config
            if (cfg.mode == OtbBroadcastMode.OFF) {
                lastStatus = "Inactivo"
                return OtbBroadcastPushResult(ok = false, summary = "Transmisión desactivada.")
            }

            val now = timeProviderMs()
            val maxQ = cfg.maxQueueSize.coerceAtLeast(1)
            while (queue.size >= maxQ) {
                queue.removeFirst()
            }
            queue.addLast(
                OtbBroadcastPushRequest(
                    roundId = cfg.roundId.trim(),
                    pgn = pgn,
                    moveCount = moveCount,
                    timestampMs = now
                )
            )
            return flushLocked(now = now, forceImmediate = forceImmediate)
        }
    }

    /**
     * Intenta enviar el elemento más reciente pendiente respetando `minPushIntervalMs` y `maxRetries`.
     */
    fun flushPending(forceImmediate: Boolean = false): OtbBroadcastPushResult? {
        synchronized(lock) {
            if (config.mode == OtbBroadcastMode.OFF || queue.isEmpty()) return null
            return flushLocked(now = timeProviderMs(), forceImmediate = forceImmediate)
        }
    }

    private fun flushLocked(now: Long, forceImmediate: Boolean): OtbBroadcastPushResult {
        val cfg = config
        if (queue.isEmpty()) {
            return OtbBroadcastPushResult(ok = true, summary = lastStatus, dryRun = cfg.mode == OtbBroadcastMode.DRY_RUN)
        }

        val elapsed = if (lastPushTimestampMs == Long.MIN_VALUE) Long.MAX_VALUE else now - lastPushTimestampMs
        if (!forceImmediate && elapsed < cfg.minPushIntervalMs) {
            val remaining = (cfg.minPushIntervalMs - elapsed).coerceAtLeast(0L)
            lastStatus = "En cola (throttle ${remaining} ms)"
            return OtbBroadcastPushResult(
                ok = true,
                summary = lastStatus,
                dryRun = cfg.mode == OtbBroadcastMode.DRY_RUN,
                throttled = true
            )
        }

        // Como cada PGN contiene la partida acumulada, priorizar el snapshot más reciente.
        val latest = queue.last()
        val result = when (cfg.mode) {
            OtbBroadcastMode.DRY_RUN -> dryRunTransport.pushPgn(latest, apiToken = "")
            OtbBroadcastMode.LIVE -> {
                if (!cfg.hasLiveCredentials()) {
                    OtbBroadcastPushResult(
                        ok = false,
                        summary = "LIVE sin ID/token (usa DRY_RUN)."
                    )
                } else {
                    liveTransport.pushPgn(latest, apiToken = cfg.apiToken)
                }
            }
            OtbBroadcastMode.OFF -> OtbBroadcastPushResult(ok = false, summary = "Inactivo")
        }

        lastStatus = result.summary
        appendLogLocked(result.summary)

        if (result.ok) {
            queue.clear()
            failedAttempts = 0
            pushCount++
            lastPushTimestampMs = now
        } else {
            failedAttempts++
            if (failedAttempts > cfg.maxRetries) {
                queue.clear()
                lastStatus = "${result.summary} · límite de reintentos"
                appendLogLocked(lastStatus)
            }
        }
        return result
    }

    private fun appendLogLocked(entry: String) {
        while (logEntries.size >= MAX_LOG_ENTRIES) {
            logEntries.removeFirst()
        }
        logEntries.addLast(entry)
    }

    /**
     * Cancela cualquier push de Lichess que aún esté en cola sin enviarse (p. ej. tras Deshacer última).
     */
    fun cancelPendingPush(reason: String = "Push pendiente cancelado por Deshacer"): Int {
        synchronized(lock) {
            val canceled = queue.size
            if (canceled > 0) {
                queue.clear()
                failedAttempts = 0
                lastStatus = "$reason ($canceled)"
                appendLogLocked(lastStatus)
            }
            return canceled
        }
    }

    fun resetState() {
        synchronized(lock) {
            queue.clear()
            logEntries.clear()
            failedAttempts = 0
            pushCount = 0L
            lastPushTimestampMs = Long.MIN_VALUE
            lastStatus = if (config.mode == OtbBroadcastMode.OFF) "Inactivo" else "Listo (${config.mode.name})"
        }
    }

    /**
     * Limpia el token API de la memoria al salir de la pantalla.
     */
    fun clearSecrets() {
        synchronized(lock) {
            config = config.copy(apiToken = "")
            queue.clear()
        }
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 12
    }
}

/**
 * Controlador de enfriamiento ligero para la narración de Reina en el panel de Tablero físico (Beta).
 */
class OtbVoiceCooldownGate(
    private val cooldownMs: Long = OtbSamplingConfig().narrationCooldownMs,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) {
    private var lastSpokenAtMs: Long = Long.MIN_VALUE
    var throttledCount: Long = 0L
        private set

    fun tryAcquire(): Boolean {
        val now = timeProviderMs()
        val canSpeak = lastSpokenAtMs == Long.MIN_VALUE || (now - lastSpokenAtMs) >= cooldownMs
        if (canSpeak) {
            lastSpokenAtMs = now
            return true
        }
        throttledCount++
        return false
    }

    fun uiState(voiceEnabled: Boolean): OtbVoiceUiState {
        if (!voiceEnabled) return OtbVoiceUiState.SILENCE
        val now = timeProviderMs()
        val inCooldown = lastSpokenAtMs != Long.MIN_VALUE && (now - lastSpokenAtMs) < cooldownMs
        return if (inCooldown) OtbVoiceUiState.COOLDOWN else OtbVoiceUiState.READY
    }

    fun reset() {
        lastSpokenAtMs = Long.MIN_VALUE
        throttledCount = 0L
    }
}
