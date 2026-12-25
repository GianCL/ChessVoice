package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.min

/**
 * Modo de transporte para sincronizar 2 celulares en mesa (`AUT-24-MULTI-LINK-AND-LICHESS-BROADCAST`).
 * Nunca detiene `sharedOtbClock` si un enlace falla o cae en modo offline.
 */
@Serializable
enum class MatchTransportMode(val labelEs: String) {
    AUTO("Auto (LAN → Internet)"),
    WIFI_LAN("Red local (LAN/Wi-Fi)"),
    RELAY_ONLY("Internet / Lichess")
}

@Serializable
enum class MatchDeviceRole(val labelEs: String) {
    PLAYER("Jugador / Mesa"),
    ARBITER_BROADCASTER("Árbitro / Emisor")
}

enum class MatchActiveLinkStatus(val badgeEs: String) {
    LOCAL("Desconectado"),
    WIFI_LAN("LAN"),
    RELAY_LIVE("Internet"),
    RECONNECTING("Esperando par")
}

/**
 * Texto explícito de estado de conexión de los 2 celulares para la UI de mesa (`AUT-28`).
 */
fun formatTwoPhoneConnectionBadge(
    status: MatchActiveLinkStatus,
    pendingQueue: Int,
    lastSyncLabel: String = "",
    isLichessRelay: Boolean = false
): String {
    val peerPart = when (status) {
        MatchActiveLinkStatus.WIFI_LAN -> "2/2 conectados · LAN"
        MatchActiveLinkStatus.RELAY_LIVE -> if (isLichessRelay) "2/2 conectados · Lichess" else "2/2 conectados · Internet"
        MatchActiveLinkStatus.RECONNECTING -> "Esperando par"
        MatchActiveLinkStatus.LOCAL -> "Desconectado · Local"
    }
    val queuePart = if (pendingQueue > 0) " · Cola $pendingQueue" else ""
    val syncPart = if (lastSyncLabel.isNotBlank()) " · $lastSyncLabel" else ""
    return "$peerPart$queuePart$syncPart"
}

/**
 * Datos compactos para emparejamiento por QR o código corto (sin secretos ni tokens).
 */
@Serializable
data class MatchPairingInfo(
    val sessionId: String,
    val shortCode: String,
    val round: Int = 1,
    val board: Int = 1,
    val transportMode: MatchTransportMode = MatchTransportMode.AUTO,
    val hostHint: String = ""
) {
    fun toQrPayload(): String {
        val enc = { s: String -> URLEncoder.encode(s, StandardCharsets.UTF_8.name()) }
        return "reyes-match://v1?sid=${enc(sessionId)}&code=${enc(shortCode)}&r=$round&b=$board&t=${transportMode.name}&h=${enc(hostHint)}"
    }

    companion object {
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun generate(
            round: Int = 1,
            board: Int = 1,
            transportMode: MatchTransportMode = MatchTransportMode.AUTO,
            hostHint: String = "",
            seedMs: Long = System.currentTimeMillis()
        ): MatchPairingInfo {
            val mixed = (seedMs xor (round.toLong() shl 16) xor (board.toLong() shl 8)).let { if (it < 0) -it else it }
            val sb = StringBuilder(6)
            var v = mixed + 104729L
            repeat(6) {
                sb.append(CODE_ALPHABET[(v % CODE_ALPHABET.length).toInt()])
                v = (v / 3L) + 17L + it * 31L
            }
            val code = sb.toString()
            return MatchPairingInfo(
                sessionId = "mesa_${round}_${board}_$code",
                shortCode = code,
                round = round.coerceAtLeast(1),
                board = board.coerceAtLeast(1),
                transportMode = transportMode,
                hostHint = hostHint.trim()
            )
        }

        fun parseQrPayload(raw: String): MatchPairingInfo? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (!trimmed.startsWith("reyes-match://")) {
                // Código corto manual (4..8 caracteres alfanuméricos)
                val clean = trimmed.uppercase(Locale.ROOT).filter { it.isLetterOrDigit() }
                return if (clean.length in 4..8) {
                    MatchPairingInfo(sessionId = "mesa_1_1_$clean", shortCode = clean)
                } else {
                    null
                }
            }
            return runCatching {
                val uri = URI(trimmed)
                val params = (uri.rawQuery ?: return null).split("&").mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null else {
                        val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                        val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                        k to v
                    }
                }.toMap()
                val sid = params["sid"]?.takeIf { it.isNotBlank() } ?: return null
                val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
                val round = params["r"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val board = params["b"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val mode = MatchTransportMode.entries.firstOrNull { it.name == params["t"] } ?: MatchTransportMode.AUTO
                val host = params["h"].orEmpty()
                MatchPairingInfo(sid, code, round, board, mode, host)
            }.getOrNull()
        }
    }
}

/**
 * Evento atómico de sincronización entre celulares y relay de transmisión.
 */
@Serializable
data class MatchSyncEvent(
    val seq: Long,
    val sessionId: String,
    val round: Int,
    val board: Int,
    val moveSan: String,
    val moveUci: String = "",
    val ply: Int,
    val whiteClockMs: Long,
    val blackClockMs: Long,
    val clockSwitchMode: String = ClockSwitchMode.AUTO_ON_VOICE_MOVE.name,
    val discrepancyFlag: Boolean = false,
    val discrepancyReason: String = "",
    val senderRole: MatchDeviceRole = MatchDeviceRole.PLAYER,
    val createdAtMs: Long = System.currentTimeMillis(),
    val eventType: String = EVENT_TYPE_MOVE
) {
    companion object {
        const val EVENT_TYPE_MOVE = "MOVE"
        const val EVENT_TYPE_RESET = "RESET"
        const val EVENT_TYPE_SIDE_ASSIGNMENT = "SIDE_ASSIGNMENT"
    }
}

object MatchSyncEventCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(event: MatchSyncEvent): String = json.encodeToString(event)

    fun decode(raw: String): MatchSyncEvent? = runCatching {
        json.decodeFromString<MatchSyncEvent>(raw)
    }.getOrNull()
}

data class JournalIngestResult(
    val accepted: Boolean,
    val duplicate: Boolean,
    val conflictDetected: Boolean,
    val event: MatchSyncEvent
)

/**
 * Diario ordenado por `seq`: deduplica repeticiones, detecta huecos y marca `⚑`
 * en conflictos **sin perder ni descartar jugadas**.
 */
class MatchEventJournal(
    val sessionId: String,
    val round: Int = 1,
    val board: Int = 1
) {
    private val eventsBySeq = LinkedHashMap<Long, MatchSyncEvent>()
    private val conflictEvents = mutableListOf<MatchSyncEvent>()

    fun nextLocalSeq(): Long = (eventsBySeq.keys.maxOrNull() ?: 0L) + 1L

    fun orderedEvents(): List<MatchSyncEvent> = eventsBySeq.values.sortedBy { it.seq }

    fun allConflicts(): List<MatchSyncEvent> = conflictEvents.toList()

    fun discrepancyCount(): Int =
        eventsBySeq.values.count { it.discrepancyFlag } + conflictEvents.size

    fun resetSession() {
        eventsBySeq.clear()
        conflictEvents.clear()
    }

    /**
     * Resuelve un conflicto `⚑` en `seq` conservando la jugada elegida como canónica
     * y manteniendo nota de auditoría sin borrar ni perder jugadas.
     */
    fun resolveConflict(seq: Long, chosenMoveSan: String, chosenMoveUci: String = ""): Boolean {
        val current = eventsBySeq[seq] ?: return false
        val related = conflictEvents.filter { it.seq == seq || (it.ply == current.ply && it.sessionId == sessionId) }
        if (!current.discrepancyFlag && related.isEmpty()) return false
        val chosen = related.firstOrNull { it.moveSan == chosenMoveSan }
        val resolvedUci = chosenMoveUci.ifBlank { chosen?.moveUci ?: current.moveUci }
        eventsBySeq[seq] = current.copy(
            moveSan = chosenMoveSan,
            moveUci = resolvedUci,
            discrepancyFlag = false,
            discrepancyReason = "Conflicto resuelto: $chosenMoveSan"
        )
        conflictEvents.removeAll { it.seq == seq || (it.ply == current.ply && it.sessionId == sessionId) }
        // Limpiar bandera en pareja de distinto seq pero mismo ply si existía
        val samePlyOther = eventsBySeq.entries.firstOrNull { it.key != seq && it.value.ply == current.ply && it.value.discrepancyFlag }
        if (samePlyOther != null) {
            eventsBySeq[samePlyOther.key] = samePlyOther.value.copy(
                discrepancyFlag = false,
                discrepancyReason = "Resuelto a favor de $chosenMoveSan"
            )
        }
        return true
    }

    fun missingSeqs(): List<Long> {
        val maxSeq = eventsBySeq.keys.maxOrNull() ?: return emptyList()
        val missing = mutableListOf<Long>()
        for (s in 1L..maxSeq) {
            if (!eventsBySeq.containsKey(s)) missing.add(s)
        }
        return missing
    }

    fun ingest(incoming: MatchSyncEvent): JournalIngestResult {
        if (incoming.sessionId != sessionId) {
            val flagged = incoming.copy(
                discrepancyFlag = true,
                discrepancyReason = "Sesión distinta (${incoming.sessionId})"
            )
            conflictEvents.add(flagged)
            return JournalIngestResult(accepted = false, duplicate = false, conflictDetected = true, event = flagged)
        }

        val existing = eventsBySeq[incoming.seq]
        if (existing != null) {
            if (existing.moveSan == incoming.moveSan && existing.ply == incoming.ply && existing.moveUci == incoming.moveUci) {
                return JournalIngestResult(accepted = false, duplicate = true, conflictDetected = false, event = existing)
            }
            // Conflicto en la misma secuencia: conservar ambas versiones y marcar ⚑.
            val markedExisting = existing.copy(
                discrepancyFlag = true,
                discrepancyReason = "⚑ Conflicto seq=${existing.seq}: ${existing.moveSan} vs ${incoming.moveSan}"
            )
            eventsBySeq[existing.seq] = markedExisting
            val markedIncoming = incoming.copy(
                discrepancyFlag = true,
                discrepancyReason = "⚑ Conflicto seq=${incoming.seq}: recibido ${incoming.moveSan} (previo ${existing.moveSan})"
            )
            conflictEvents.add(markedIncoming)
            return JournalIngestResult(accepted = true, duplicate = false, conflictDetected = true, event = markedIncoming)
        }

        // Conflicto por misma semijugada (`ply`) con distinta jugada y distinto `seq`.
        val samePlyOther = eventsBySeq.values.firstOrNull { it.ply == incoming.ply && it.moveSan != incoming.moveSan }
        val toStore = if (samePlyOther != null) {
            val updatedOther = samePlyOther.copy(
                discrepancyFlag = true,
                discrepancyReason = "⚑ Conflicto ply=${samePlyOther.ply}: ${samePlyOther.moveSan} vs ${incoming.moveSan}"
            )
            eventsBySeq[samePlyOther.seq] = updatedOther
            val flagged = incoming.copy(
                discrepancyFlag = true,
                discrepancyReason = "⚑ Conflicto ply=${incoming.ply}: ${incoming.moveSan} vs ${samePlyOther.moveSan}"
            )
            conflictEvents.add(flagged)
            flagged
        } else {
            incoming
        }

        eventsBySeq[toStore.seq] = toStore
        return JournalIngestResult(
            accepted = true,
            duplicate = false,
            conflictDetected = toStore.discrepancyFlag,
            event = toStore
        )
    }

    /**
     * Arma PGN consolidado ordenado por `ply` / `seq`, incluyendo comentarios `{⚑ ...}`
     * para cualquier discrepancia detectada.
     */
    fun buildConsolidatedPgn(
        eventName: String = "Partida 2 jugadores",
        siteName: String = "Reyes del Ajedrez",
        dateStr: String = "????.??.??",
        whiteName: String = "Blancas",
        blackName: String = "Negras",
        resultPgn: String = "*",
        timeControlLabel: String = "10+0"
    ): String {
        val ordered = orderedEvents().sortedWith(compareBy<MatchSyncEvent> { it.ply }.thenBy { it.seq })
        val sb = StringBuilder()
        sb.appendLine("""[Event "${eventName.replace("\"", "'")}"]""")
        sb.appendLine("""[Site "${siteName.replace("\"", "'")}"]""")
        sb.appendLine("""[Date "$dateStr"]""")
        sb.appendLine("""[Round "$round.$board"]""")
        sb.appendLine("""[White "${whiteName.replace("\"", "'")}"]""")
        sb.appendLine("""[Black "${blackName.replace("\"", "'")}"]""")
        sb.appendLine("""[TimeControl "$timeControlLabel"]""")
        sb.appendLine("""[Result "$resultPgn"]""")
        if (discrepancyCount() > 0) {
            sb.appendLine("""[Discrepancies "${discrepancyCount()}"]""")
        }
        sb.appendLine()

        val tokens = mutableListOf<String>()
        var lastFullMovePrinted = -1
        for (ev in ordered) {
            val moveNum = ((ev.ply - 1).coerceAtLeast(0) / 2) + 1
            val isWhite = (ev.ply % 2) == 1
            val prefix = when {
                isWhite -> "$moveNum. "
                moveNum != lastFullMovePrinted -> "$moveNum... "
                else -> ""
            }
            val comment = if (ev.discrepancyFlag) {
                val cleanNote = ev.discrepancyReason.ifBlank { "⚑ Revisar discrepancia" }.replace("}", ")")
                " {$cleanNote}"
            } else ""
            tokens.add("$prefix${ev.moveSan}$comment")
            lastFullMovePrinted = moveNum
        }
        tokens.add(resultPgn)
        sb.append(tokens.joinToString(" "))
        return sb.toString().trim()
    }
}

interface MatchTransportAdapter {
    val mode: MatchTransportMode
    fun isAvailable(): Boolean
    fun send(event: MatchSyncEvent): Boolean
    fun close() {}
}

data class MatchRouteResult(
    val deliveredMode: MatchTransportMode?,
    val status: MatchActiveLinkStatus,
    val usedFallback: Boolean,
    val queuedForOutbox: Boolean,
    val detailEs: String
)

/**
 * Enrutador con fallback automático (`AUTO`: `WIFI_LAN → RELAY_ONLY`).
 * Nunca lanza excepciones ni detiene el reloj de la partida.
 */
class MatchTransportRouter(
    private val adapters: List<MatchTransportAdapter>
) {
    fun candidateOrder(requestedMode: MatchTransportMode): List<MatchTransportMode> = when (requestedMode) {
        MatchTransportMode.AUTO -> listOf(
            MatchTransportMode.WIFI_LAN,
            MatchTransportMode.RELAY_ONLY
        )
        MatchTransportMode.WIFI_LAN -> listOf(MatchTransportMode.WIFI_LAN)
        MatchTransportMode.RELAY_ONLY -> listOf(MatchTransportMode.RELAY_ONLY)
    }

    fun dispatch(requestedMode: MatchTransportMode, event: MatchSyncEvent): MatchRouteResult {
        val order = candidateOrder(requestedMode)
        val adapterMap = adapters.associateBy { it.mode }
        for ((index, candidate) in order.withIndex()) {
            val adapter = adapterMap[candidate] ?: continue
            val available = runCatching { adapter.isAvailable() }.getOrDefault(false)
            if (!available) continue
            val ok = runCatching { adapter.send(event) }.getOrDefault(false)
            if (ok) {
                val status = when (candidate) {
                    MatchTransportMode.WIFI_LAN -> MatchActiveLinkStatus.WIFI_LAN
                    MatchTransportMode.RELAY_ONLY -> MatchActiveLinkStatus.RELAY_LIVE
                    MatchTransportMode.AUTO -> MatchActiveLinkStatus.LOCAL
                }
                return MatchRouteResult(
                    deliveredMode = candidate,
                    status = status,
                    usedFallback = index > 0,
                    queuedForOutbox = false,
                    detailEs = if (index > 0) "Enlace alternativo activo: ${candidate.labelEs}." else "Enviado por ${candidate.labelEs}."
                )
            }
        }
        return MatchRouteResult(
            deliveredMode = null,
            status = MatchActiveLinkStatus.RECONNECTING,
            usedFallback = order.size > 1,
            queuedForOutbox = true,
            detailEs = "Esperando par; guardado en cola local (el reloj sigue activo)."
        )
    }
}

sealed interface BroadcastSendOutcome {
    data object Sent : BroadcastSendOutcome
    data class RetryableError(val message: String) : BroadcastSendOutcome
    data class PermanentError(val message: String) : BroadcastSendOutcome
}

data class OutboxEntry(
    val event: MatchSyncEvent,
    val attempts: Int = 0,
    val nextRetryAtMs: Long = 0L,
    val lastError: String = ""
)

data class OutboxFlushReport(
    val sentCount: Int,
    val failedCount: Int,
    val skippedNotDueCount: Int,
    val remainingCount: Int,
    val droppedPermanentCount: Int = 0
)

/**
 * Cola `offline-first` con deduplicación por `(sessionId, seq)` y backoff exponencial
 * (`2 s, 4 s, 8 s, 16 s, 32 s, 60 s`).
 */
class BroadcastOutbox(
    val baseBackoffMs: Long = 2_000L,
    val maxBackoffMs: Long = 60_000L,
    val maxRetries: Int = 6
) {
    private val queue = LinkedHashMap<String, OutboxEntry>()
    private val acknowledgedKeys = HashSet<String>()

    private fun keyOf(event: MatchSyncEvent): String = "${event.sessionId}#${event.seq}"

    fun pendingCount(): Int = queue.size

    fun pendingEntries(): List<OutboxEntry> = queue.values.sortedBy { it.event.seq }

    fun clearSession() {
        queue.clear()
        acknowledgedKeys.clear()
    }

    fun enqueue(event: MatchSyncEvent, nowMs: Long = 0L): Boolean {
        val key = keyOf(event)
        if (key in acknowledgedKeys || key in queue) return false
        queue[key] = OutboxEntry(event = event, attempts = 0, nextRetryAtMs = nowMs)
        return true
    }

    fun nextRetryDelayMs(nowMs: Long): Long? {
        val next = queue.values.minOfOrNull { it.nextRetryAtMs } ?: return null
        return (next - nowMs).coerceAtLeast(0L)
    }

    fun computeBackoffMs(attemptNumber: Int): Long {
        val safeAttempt = (attemptNumber - 1).coerceIn(0, 10)
        val raw = baseBackoffMs shl safeAttempt
        return min(raw, maxBackoffMs)
    }

    fun flushDue(nowMs: Long, sender: (MatchSyncEvent) -> BroadcastSendOutcome): OutboxFlushReport {
        var sent = 0
        var failed = 0
        var skipped = 0
        var droppedPermanent = 0
        val keys = queue.keys.toList()
        for (key in keys) {
            val entry = queue[key] ?: continue
            if (nowMs < entry.nextRetryAtMs) {
                skipped++
                continue
            }
            when (val out = runCatching { sender(entry.event) }.getOrElse { BroadcastSendOutcome.RetryableError(it.message ?: "error") }) {
                is BroadcastSendOutcome.Sent -> {
                    queue.remove(key)
                    acknowledgedKeys.add(key)
                    sent++
                }
                is BroadcastSendOutcome.PermanentError -> {
                    queue.remove(key)
                    droppedPermanent++
                }
                is BroadcastSendOutcome.RetryableError -> {
                    failed++
                    val nextAttempt = entry.attempts + 1
                    val delay = computeBackoffMs(nextAttempt)
                    queue[key] = entry.copy(
                        attempts = nextAttempt.coerceAtMost(maxRetries),
                        nextRetryAtMs = nowMs + delay,
                        lastError = out.message
                    )
                }
            }
        }
        return OutboxFlushReport(
            sentCount = sent,
            failedCount = failed,
            skippedNotDueCount = skipped,
            remainingCount = queue.size,
            droppedPermanentCount = droppedPermanent
        )
    }

    fun statusBadge(baseLink: MatchActiveLinkStatus): String {
        val pending = pendingCount()
        return when {
            pending > 0 -> "Cola $pending"
            else -> baseLink.badgeEs
        }
    }
}

/**
 * Contrato sin secretos hacia un relay compatible con Lichess Broadcast.
 * El token de Lichess Broadcast **nunca** vive en el APK ni en Git: se configura
 * únicamente en el servidor relay externo del club/árbitro.
 */
@Serializable
data class LichessRelayPublishPayload(
    val sessionId: String,
    val round: Int,
    val board: Int,
    val seq: Long,
    val pgn: String,
    val senderRole: MatchDeviceRole,
    val discrepancyCount: Int
)

object LichessRelayContract {
    fun canPublish(role: MatchDeviceRole): Boolean = role == MatchDeviceRole.ARBITER_BROADCASTER

    /**
     * Clasifica el código HTTP del relay para `BroadcastOutbox`:
     * - `2xx`: entregado (o idempotente ya aceptado).
     * - `429` / `5xx`: reintentable con backoff exponencial.
     * - Otros `4xx` (`400`, `403`, `409` sin reintento): error permanente / no reintentar en bucle.
     */
    fun classifyHttpStatus(httpCode: Int, detail: String = ""): BroadcastSendOutcome = when {
        httpCode in 200..299 -> BroadcastSendOutcome.Sent
        httpCode == 429 -> BroadcastSendOutcome.RetryableError("HTTP 429 límite temporal${if (detail.isNotBlank()) ": $detail" else ""}")
        httpCode in 500..599 -> BroadcastSendOutcome.RetryableError("HTTP $httpCode error relay${if (detail.isNotBlank()) ": $detail" else ""}")
        httpCode == 409 -> BroadcastSendOutcome.PermanentError("HTTP 409 conflicto de secuencia${if (detail.isNotBlank()) ": $detail" else ""}")
        else -> BroadcastSendOutcome.PermanentError("HTTP $httpCode rechazado${if (detail.isNotBlank()) ": $detail" else ""}")
    }

    fun isValidRelayUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            when (scheme) {
                "https" -> host.isNotBlank()
                "http" -> isPrivateLanHost(host)
                else -> false
            }
        }.getOrDefault(false)
    }

    private fun isPrivateLanHost(host: String): Boolean =
        host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            Regex("""^172\.(1[6-9]|2\d|3[0-1])\.""").containsMatchIn(host)
}
