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
        const val EVENT_TYPE_CHALLENGE_INVITE = "CHALLENGE_INVITE"
        const val EVENT_TYPE_CHALLENGE_ACCEPT = "CHALLENGE_ACCEPT"
        const val EVENT_TYPE_CHALLENGE_REJECT = "CHALLENGE_REJECT"
        const val EVENT_TYPE_CHALLENGE_BUSY = "CHALLENGE_BUSY"
        const val EVENT_TYPE_UNLINK = "UNLINK"
        const val EVENT_TYPE_RESIGN = "RESIGN"
        const val EVENT_TYPE_REMATCH_REQUEST = "REMATCH_REQUEST"
        const val EVENT_TYPE_REMATCH_ACCEPT = "REMATCH_ACCEPT"
        const val EVENT_TYPE_REMATCH_DECLINE = "REMATCH_DECLINE"
        const val EVENT_TYPE_MODE_SYNC = "MODE_SYNC"
        const val EVENT_TYPE_MODE_SYNC_ACK = "MODE_SYNC_ACK"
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

/**
 * Estado del ciclo de desafío sin código obligatorio (`AUT-29`).
 */
enum class MatchChallengeStatus(val labelEs: String) {
    IDLE("Sin desafío"),
    PENDING("Pendiente"),
    ACCEPTED("Aceptado"),
    REJECTED("Rechazado"),
    BUSY("Ocupado")
}

enum class MatchRematchStatus(val labelEs: String) {
    IDLE("Sin revancha"),
    PENDING_OUTGOING("Revancha enviada"),
    PENDING_INCOMING("Revancha recibida"),
    DECLINED("Revancha rechazada")
}

/**
 * Par descubierto en red local (LAN/Wi-Fi). Nunca transporta correo en claro ni tokens:
 * solo `displayName` público (ej. `Mateo G.`) y un hash corto SHA-256 opcional para búsqueda.
 */
data class DiscoveredLanPeer(
    val peerId: String,
    val displayName: String,
    val endpoint: String,
    val accountHash: String = "",
    val lastSeenMs: Long = 0L,
    val busy: Boolean = false
) {
    val hostOnly: String
        get() = endpoint.substringBefore(':').trim()

    val safeDisplayName: String
        get() = displayName.trim().ifBlank { "Jugador" }
}

data class PendingChallenge(
    val sessionId: String,
    val peerDisplayName: String,
    val peerEndpoint: String,
    val incoming: Boolean,
    val status: MatchChallengeStatus,
    val challengerSide: String = "WHITE",
    val round: Int = 1,
    val board: Int = 1,
    val updatedAtMs: Long = 0L
)

data class ChallengeEventDecision(
    val status: MatchChallengeStatus,
    val replyEvent: MatchSyncEvent? = null,
    val acceptedSessionId: String? = null,
    val assignedLocalSideName: String? = null,
    val peerEndpoint: String? = null,
    val peerDisplayName: String? = null,
    val messageEs: String = ""
)

data class UnlinkResult(
    val previousSessionId: String,
    val previousPeerEndpoint: String,
    val newPairingInfo: MatchPairingInfo,
    val unlinkEvent: MatchSyncEvent?
)

/**
 * Codec compacto de descubrimiento LAN UDP (`AUT-29`), sin PII ni correos en texto plano.
 */
object MatchPeerDiscoveryCodec {
    const val DEFAULT_DISCOVERY_PORT = 48788
    const val MAX_PEER_AGE_MS = 12_000L
    private const val PREFIX = "REYES_PEER|v1|"

    fun sanitizeName(raw: String): String =
        raw.replace('|', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
            .take(28)
            .ifBlank { "Jugador" }

    fun hashAccountKey(rawEmailOrHandle: String): String {
        val norm = rawEmailOrHandle.trim().lowercase(Locale.ROOT)
        if (norm.isEmpty()) return ""
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(norm.toByteArray(StandardCharsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                val b = digest[i].toInt() and 0xFF
                append(b.toString(16).padStart(2, '0'))
            }
        }
    }

    fun encodeBeacon(
        peerId: String,
        displayName: String,
        tcpPort: Int,
        accountHash: String = "",
        busy: Boolean = false
    ): String {
        val safeId = peerId.replace('|', '_').trim().take(24)
        val safeName = sanitizeName(displayName)
        val safeHash = accountHash.lowercase(Locale.ROOT).filter { it in '0'..'9' || it in 'a'..'f' }.take(16)
        val busyFlag = if (busy) "1" else "0"
        return "$PREFIX$safeId|$safeName|${tcpPort.coerceIn(1, 65535)}|$safeHash|$busyFlag"
    }

    fun decodeBeacon(raw: String, sourceIp: String, nowMs: Long): DiscoveredLanPeer? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(PREFIX)) return null
        val parts = trimmed.removePrefix(PREFIX).split('|')
        if (parts.size < 5) return null
        val peerId = parts[0].trim()
        val displayName = sanitizeName(parts[1])
        val tcpPort = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val accountHash = parts[3].lowercase(Locale.ROOT).filter { it in '0'..'9' || it in 'a'..'f' }.take(16)
        val busy = parts[4] == "1"
        val cleanIp = sourceIp.trim().removePrefix("/")
        if (peerId.isEmpty() || cleanIp.isEmpty()) return null
        return DiscoveredLanPeer(
            peerId = peerId,
            displayName = displayName,
            endpoint = "$cleanIp:$tcpPort",
            accountHash = accountHash,
            lastSeenMs = nowMs,
            busy = busy
        )
    }

    fun pruneStale(
        peers: List<DiscoveredLanPeer>,
        nowMs: Long,
        maxAgeMs: Long = MAX_PEER_AGE_MS
    ): List<DiscoveredLanPeer> = peers.filter { nowMs - it.lastSeenMs <= maxAgeMs }

    /**
     * Indica si el endpoint (`ip` o `ip:puerto`) pertenece a una red LAN privada o Hotspot AP
     * sin salida a internet (`192.168.*`, `10.*`, `172.16-31.*`, `127.0.0.1`, `localhost`).
     */
    fun isPrivateLanEndpoint(endpoint: String): Boolean {
        val host = endpoint.trim().substringBefore(':').trim().lowercase(Locale.ROOT)
        if (host.isEmpty()) return false
        return host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            Regex("""^172\.(1[6-9]|2\d|3[0-1])\.""").containsMatchIn(host)
    }

    /**
     * Busca pares por nombre público, IP o correo (comparando hash SHA-256 sin exponer el correo).
     */
    fun findMatchingPeers(peers: List<DiscoveredLanPeer>, rawQuery: String): List<DiscoveredLanPeer> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return peers
        val lower = q.lowercase(Locale.ROOT)
        val emailHash = if (lower.contains('@')) hashAccountKey(lower) else ""
        return peers.filter { peer ->
            peer.safeDisplayName.lowercase(Locale.ROOT).contains(lower) ||
                peer.hostOnly.contains(lower) ||
                (emailHash.isNotEmpty() && peer.accountHash == emailHash) ||
                (peer.accountHash.isNotEmpty() && lower.length >= 6 && peer.accountHash.startsWith(lower))
        }
    }
}

/**
 * Coordinador puro JVM de desafío, rechazo/ocupado, desvinculación e invalidación de `seq`/`sessionId`.
 */
class TwoPlayerChallengeCoordinator(
    initialPairing: MatchPairingInfo = MatchPairingInfo.generate()
) {
    var pairingInfo: MatchPairingInfo = initialPairing
        private set

    var status: MatchChallengeStatus = MatchChallengeStatus.IDLE
        private set

    var pendingChallenge: PendingChallenge? = null
        private set

    var linkedPeerEndpoint: String = ""
        private set

    var linkedPeerName: String = ""
        private set

    var sessionGeneration: Long = 1L
        private set

    var rematchStatus: MatchRematchStatus = MatchRematchStatus.IDLE
        private set

    private val revokedSessionIds = linkedSetOf<String>()

    val isLinked: Boolean
        get() = status == MatchChallengeStatus.ACCEPTED && linkedPeerEndpoint.isNotBlank()

    fun isSessionRevoked(sessionId: String): Boolean = sessionId in revokedSessionIds

    /**
     * Crea un desafío saliente auto-negociando una sala nueva sin pedir código manual al usuario.
     */
    fun startOutgoingChallenge(
        peer: DiscoveredLanPeer,
        senderDisplayName: String,
        senderEndpoint: String,
        challengerSide: String = "WHITE",
        round: Int = 1,
        board: Int = 1,
        nowMs: Long = System.currentTimeMillis()
    ): MatchSyncEvent {
        val nextPairing = MatchPairingInfo.generate(round = round, board = board, seedMs = nowMs + sessionGeneration)
        pairingInfo = nextPairing
        status = MatchChallengeStatus.PENDING
        pendingChallenge = PendingChallenge(
            sessionId = nextPairing.sessionId,
            peerDisplayName = peer.safeDisplayName,
            peerEndpoint = peer.endpoint,
            incoming = false,
            status = MatchChallengeStatus.PENDING,
            challengerSide = challengerSide,
            round = nextPairing.round,
            board = nextPairing.board,
            updatedAtMs = nowMs
        )
        return MatchSyncEvent(
            seq = 0L,
            sessionId = nextPairing.sessionId,
            round = nextPairing.round,
            board = nextPairing.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(senderDisplayName),
            moveUci = senderEndpoint.trim(),
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            clockSwitchMode = challengerSide,
            eventType = MatchSyncEvent.EVENT_TYPE_CHALLENGE_INVITE,
            createdAtMs = nowMs
        )
    }

    /**
     * Procesa un desafío entrante; si ya está vinculado o con desafío activo, responde `BUSY`.
     */
    fun onIncomingChallenge(
        event: MatchSyncEvent,
        localDisplayName: String,
        localEndpoint: String,
        isBusyOverride: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): ChallengeEventDecision {
        val busy = isBusyOverride || isLinked || (status == MatchChallengeStatus.PENDING && pendingChallenge != null)
        if (busy) {
            return ChallengeEventDecision(
                status = MatchChallengeStatus.BUSY,
                replyEvent = MatchSyncEvent(
                    seq = 0L,
                    sessionId = event.sessionId,
                    round = event.round,
                    board = event.board,
                    moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
                    moveUci = localEndpoint.trim(),
                    ply = 0,
                    whiteClockMs = event.whiteClockMs,
                    blackClockMs = event.blackClockMs,
                    eventType = MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY,
                    createdAtMs = nowMs
                ),
                messageEs = "Desafío rechazado automáticamente (ocupado)."
            )
        }
        val incomingName = MatchPeerDiscoveryCodec.sanitizeName(event.moveSan)
        val incomingEp = event.moveUci.trim()
        pendingChallenge = PendingChallenge(
            sessionId = event.sessionId,
            peerDisplayName = incomingName,
            peerEndpoint = incomingEp,
            incoming = true,
            status = MatchChallengeStatus.PENDING,
            challengerSide = event.clockSwitchMode.ifBlank { "WHITE" },
            round = event.round,
            board = event.board,
            updatedAtMs = nowMs
        )
        status = MatchChallengeStatus.PENDING
        return ChallengeEventDecision(
            status = MatchChallengeStatus.PENDING,
            peerEndpoint = incomingEp,
            peerDisplayName = incomingName,
            messageEs = "Desafío recibido de $incomingName."
        )
    }

    fun acceptIncomingChallenge(
        localDisplayName: String,
        localEndpoint: String,
        nowMs: Long = System.currentTimeMillis()
    ): ChallengeEventDecision? {
        val ch = pendingChallenge ?: return null
        if (!ch.incoming || ch.status != MatchChallengeStatus.PENDING) return null
        val shortCode = ch.sessionId.substringAfterLast('_', "AUTO").take(8)
        pairingInfo = MatchPairingInfo(
            sessionId = ch.sessionId,
            shortCode = shortCode,
            round = ch.round,
            board = ch.board,
            hostHint = ch.peerEndpoint
        )
        revokedSessionIds.remove(ch.sessionId)
        linkedPeerEndpoint = ch.peerEndpoint
        linkedPeerName = ch.peerDisplayName
        status = MatchChallengeStatus.ACCEPTED
        pendingChallenge = ch.copy(status = MatchChallengeStatus.ACCEPTED, updatedAtMs = nowMs)
        val mySide = when (ch.challengerSide) {
            "WHITE" -> "BLACK"
            "BLACK" -> "WHITE"
            else -> "BOTH"
        }
        val reply = MatchSyncEvent(
            seq = 0L,
            sessionId = ch.sessionId,
            round = ch.round,
            board = ch.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
            moveUci = localEndpoint.trim(),
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            clockSwitchMode = mySide,
            eventType = MatchSyncEvent.EVENT_TYPE_CHALLENGE_ACCEPT,
            createdAtMs = nowMs
        )
        return ChallengeEventDecision(
            status = MatchChallengeStatus.ACCEPTED,
            replyEvent = reply,
            acceptedSessionId = ch.sessionId,
            assignedLocalSideName = mySide,
            peerEndpoint = ch.peerEndpoint,
            peerDisplayName = ch.peerDisplayName,
            messageEs = "Conectado con ${ch.peerDisplayName} (juegas con ${if (mySide == "WHITE") "Blancas" else if (mySide == "BLACK") "Negras" else "Ambos"})."
        )
    }

    fun rejectIncomingChallenge(
        localDisplayName: String,
        localEndpoint: String,
        busy: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): ChallengeEventDecision? {
        val ch = pendingChallenge ?: return null
        val targetStatus = if (busy) MatchChallengeStatus.BUSY else MatchChallengeStatus.REJECTED
        val evType = if (busy) MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY else MatchSyncEvent.EVENT_TYPE_CHALLENGE_REJECT
        pendingChallenge = null
        status = MatchChallengeStatus.IDLE
        val reply = MatchSyncEvent(
            seq = 0L,
            sessionId = ch.sessionId,
            round = ch.round,
            board = ch.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
            moveUci = localEndpoint.trim(),
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            eventType = evType,
            createdAtMs = nowMs
        )
        return ChallengeEventDecision(
            status = targetStatus,
            replyEvent = reply,
            peerEndpoint = ch.peerEndpoint,
            peerDisplayName = ch.peerDisplayName,
            messageEs = if (busy) "Marcado como ocupado ante ${ch.peerDisplayName}." else "Desafío rechazado."
        )
    }

    fun onChallengeResponse(event: MatchSyncEvent, nowMs: Long = System.currentTimeMillis()): ChallengeEventDecision {
        val peerName = MatchPeerDiscoveryCodec.sanitizeName(event.moveSan)
        val peerEp = event.moveUci.trim().ifBlank { pendingChallenge?.peerEndpoint.orEmpty() }
        return when (event.eventType) {
            MatchSyncEvent.EVENT_TYPE_CHALLENGE_ACCEPT -> {
                val ch = pendingChallenge
                if (ch != null && ch.sessionId != event.sessionId) {
                    return ChallengeEventDecision(status = status, messageEs = "Respuesta de sesión distinta ignorada.")
                }
                linkedPeerEndpoint = peerEp
                linkedPeerName = peerName
                status = MatchChallengeStatus.ACCEPTED
                revokedSessionIds.remove(event.sessionId)
                pendingChallenge = ch?.copy(status = MatchChallengeStatus.ACCEPTED, peerEndpoint = peerEp, peerDisplayName = peerName, updatedAtMs = nowMs)
                val mySide = ch?.challengerSide ?: "WHITE"
                ChallengeEventDecision(
                    status = MatchChallengeStatus.ACCEPTED,
                    acceptedSessionId = event.sessionId,
                    assignedLocalSideName = mySide,
                    peerEndpoint = peerEp,
                    peerDisplayName = peerName,
                    messageEs = "$peerName aceptó el desafío (juegas con ${if (mySide == "WHITE") "Blancas" else if (mySide == "BLACK") "Negras" else "Ambos"})."
                )
            }
            MatchSyncEvent.EVENT_TYPE_CHALLENGE_REJECT -> {
                status = MatchChallengeStatus.REJECTED
                pendingChallenge = pendingChallenge?.copy(status = MatchChallengeStatus.REJECTED, updatedAtMs = nowMs)
                ChallengeEventDecision(
                    status = MatchChallengeStatus.REJECTED,
                    peerEndpoint = peerEp,
                    peerDisplayName = peerName,
                    messageEs = "$peerName rechazó el desafío."
                )
            }
            MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY -> {
                status = MatchChallengeStatus.BUSY
                pendingChallenge = pendingChallenge?.copy(status = MatchChallengeStatus.BUSY, updatedAtMs = nowMs)
                ChallengeEventDecision(
                    status = MatchChallengeStatus.BUSY,
                    peerEndpoint = peerEp,
                    peerDisplayName = peerName,
                    messageEs = "$peerName está ocupado en otra partida."
                )
            }
            else -> ChallengeEventDecision(status = status)
        }
    }

    /**
     * Desvincula la sesión actual, invalida su `sessionId` y sus `seq` previos,
     * limpia el par y genera una sesión nueva para que paquetes tardíos no afecten la mesa.
     */
    fun unlink(
        localDisplayName: String = "Jugador",
        notifyPeer: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): UnlinkResult {
        val prevSession = pairingInfo.sessionId
        val prevEp = linkedPeerEndpoint.ifBlank { pendingChallenge?.peerEndpoint.orEmpty() }
        val unlinkEv = if (notifyPeer && prevEp.isNotBlank()) {
            MatchSyncEvent(
                seq = 0L,
                sessionId = prevSession,
                round = pairingInfo.round,
                board = pairingInfo.board,
                moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
                moveUci = "",
                ply = 0,
                whiteClockMs = 600_000L,
                blackClockMs = 600_000L,
                eventType = MatchSyncEvent.EVENT_TYPE_UNLINK,
                createdAtMs = nowMs
            )
        } else null
        revokedSessionIds.add(prevSession)
        sessionGeneration++
        linkedPeerEndpoint = ""
        linkedPeerName = ""
        pendingChallenge = null
        status = MatchChallengeStatus.IDLE
        pairingInfo = MatchPairingInfo.generate(round = pairingInfo.round, board = pairingInfo.board, seedMs = nowMs + sessionGeneration * 97L)
        return UnlinkResult(
            previousSessionId = prevSession,
            previousPeerEndpoint = prevEp,
            newPairingInfo = pairingInfo,
            unlinkEvent = unlinkEv
        )
    }

    /**
     * Acepta eventos de partida únicamente si pertenecen a la sesión activa no revocada.
     */
    fun shouldAcceptMatchEvent(event: MatchSyncEvent): Boolean =
        event.sessionId == pairingInfo.sessionId && !isSessionRevoked(event.sessionId)

    /**
     * Inicia una solicitud de revancha sobre el par actualmente vinculado.
     */
    fun startRematchRequest(
        localDisplayName: String,
        nextRound: Int = pairingInfo.round + 1,
        nowMs: Long = System.currentTimeMillis()
    ): MatchSyncEvent {
        rematchStatus = MatchRematchStatus.PENDING_OUTGOING
        return MatchSyncEvent(
            seq = 0L,
            sessionId = pairingInfo.sessionId,
            round = nextRound,
            board = pairingInfo.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
            moveUci = "",
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            eventType = MatchSyncEvent.EVENT_TYPE_REMATCH_REQUEST,
            createdAtMs = nowMs
        )
    }

    fun onIncomingRematchRequest() {
        rematchStatus = MatchRematchStatus.PENDING_INCOMING
    }

    /**
     * Acepta una revancha manteniendo el par vinculado pero rotando `sessionId` (limpia `seq` previo)
     * e invalidando el `sessionId` anterior.
     */
    fun acceptRematch(
        localDisplayName: String,
        nextSessionId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<MatchPairingInfo, MatchSyncEvent> {
        val oldSession = pairingInfo.sessionId
        revokedSessionIds.add(oldSession)
        sessionGeneration++
        val nextPairing = if (!nextSessionId.isNullOrBlank()) {
            MatchPairingInfo(
                sessionId = nextSessionId,
                shortCode = nextSessionId.substringAfterLast('_', "REV").take(8),
                round = pairingInfo.round + 1,
                board = pairingInfo.board,
                transportMode = pairingInfo.transportMode,
                hostHint = linkedPeerEndpoint
            )
        } else {
            MatchPairingInfo.generate(
                round = pairingInfo.round + 1,
                board = pairingInfo.board,
                transportMode = pairingInfo.transportMode,
                hostHint = linkedPeerEndpoint,
                seedMs = nowMs + sessionGeneration * 131L
            )
        }
        pairingInfo = nextPairing
        rematchStatus = MatchRematchStatus.IDLE
        val ev = MatchSyncEvent(
            seq = 0L,
            sessionId = nextPairing.sessionId,
            round = nextPairing.round,
            board = nextPairing.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
            moveUci = oldSession,
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            eventType = MatchSyncEvent.EVENT_TYPE_REMATCH_ACCEPT,
            createdAtMs = nowMs
        )
        return nextPairing to ev
    }

    fun declineRematch(
        localDisplayName: String,
        nowMs: Long = System.currentTimeMillis()
    ): MatchSyncEvent {
        rematchStatus = MatchRematchStatus.IDLE
        return MatchSyncEvent(
            seq = 0L,
            sessionId = pairingInfo.sessionId,
            round = pairingInfo.round,
            board = pairingInfo.board,
            moveSan = MatchPeerDiscoveryCodec.sanitizeName(localDisplayName),
            moveUci = "",
            ply = 0,
            whiteClockMs = 600_000L,
            blackClockMs = 600_000L,
            eventType = MatchSyncEvent.EVENT_TYPE_REMATCH_DECLINE,
            createdAtMs = nowMs
        )
    }

    fun onRematchAcceptedFromPeer(event: MatchSyncEvent) {
        val oldSession = pairingInfo.sessionId
        revokedSessionIds.add(oldSession)
        sessionGeneration++
        pairingInfo = MatchPairingInfo(
            sessionId = event.sessionId,
            shortCode = event.sessionId.substringAfterLast('_', "REV").take(8),
            round = event.round.coerceAtLeast(pairingInfo.round + 1),
            board = event.board.coerceAtLeast(1),
            transportMode = pairingInfo.transportMode,
            hostHint = linkedPeerEndpoint
        )
        rematchStatus = MatchRematchStatus.IDLE
    }

    fun onRematchDeclinedFromPeer() {
        rematchStatus = MatchRematchStatus.DECLINED
    }
}

/**
 * Estado de bloqueo y sincronización de modo entre los 2 celulares (`AUT-60`).
 */
enum class SharedMatchModeLockStatus(val labelEs: String) {
    SYNCED("Modo sincronizado"),
    PENDING_PEER("Esperando confirmación del par"),
    PEER_OFFLINE("Par desconectado · solo local"),
    LOCKED_IN_GAME("Modo fijado durante la partida")
}

data class SharedModeSelection(
    val inputMode: TwoPlayerInputMode,
    val blindfoldEnabled: Boolean
) {
    fun encodeToken(): String = "${inputMode.name}|${if (blindfoldEnabled) 1 else 0}"

    companion object {
        fun decodeToken(raw: String): SharedModeSelection? {
            val parts = raw.trim().split("|")
            if (parts.size != 2) return null
            val mode = TwoPlayerInputMode.entries.firstOrNull { it.name == parts[0] } ?: return null
            val blind = when (parts[1]) {
                "1", "true" -> true
                "0", "false" -> false
                else -> return null
            }
            return SharedModeSelection(inputMode = mode, blindfoldEnabled = blind)
        }
    }
}

data class LocalModeSelectOutcome(
    val state: TwoPlayerMatchState,
    val syncEvent: MatchSyncEvent?,
    val changed: Boolean,
    val blocked: Boolean,
    val status: SharedMatchModeLockStatus
)

data class RemoteModeSyncOutcome(
    val accepted: Boolean,
    val state: TwoPlayerMatchState,
    val ackEvent: MatchSyncEvent?,
    val status: SharedMatchModeLockStatus
)

/**
 * Coordinador puro de modo único por partida (`AUT-60`):
 * - Bloquea cambios (`Voz`, `Tablero`, `A ciegas`) mientras `moves.isNotEmpty() && !isFinished`.
 * - Permite cambiar solo antes de la 1.ª jugada o al iniciar/aceptar **Revancha / Nueva partida**.
 * - Incluye guarda anti-rebote por `sessionEpoch` y clave de evento.
 */
class SharedModeSyncCoordinator(initialEpoch: Long = 1L) {
    var sessionEpoch: Long = initialEpoch.coerceAtLeast(1L)
        private set
    var syncStatus: SharedMatchModeLockStatus = SharedMatchModeLockStatus.SYNCED
        private set
    private var lastAppliedEventKey: String = ""

    fun isModeLocked(state: TwoPlayerMatchState): Boolean =
        state.moves.isNotEmpty() && !state.isFinished

    fun rotateEpochForNewMatch(): Long {
        sessionEpoch += 1L
        lastAppliedEventKey = ""
        syncStatus = SharedMatchModeLockStatus.SYNCED
        return sessionEpoch
    }

    fun trySelectLocalMode(
        state: TwoPlayerMatchState,
        nextInputMode: TwoPlayerInputMode,
        nextBlindfold: Boolean,
        isPeerConnected: Boolean,
        sessionId: String,
        round: Int = 1,
        board: Int = 1,
        senderRole: MatchDeviceRole = MatchDeviceRole.PLAYER
    ): LocalModeSelectOutcome {
        if (isModeLocked(state)) {
            syncStatus = SharedMatchModeLockStatus.LOCKED_IN_GAME
            return LocalModeSelectOutcome(
                state = state.copy(lastFeedback = MODE_LOCKED_MESSAGE, lastIsError = false),
                syncEvent = null,
                changed = false,
                blocked = true,
                status = syncStatus
            )
        }
        val selection = SharedModeSelection(nextInputMode, nextBlindfold)
        val status = if (isPeerConnected) SharedMatchModeLockStatus.PENDING_PEER else SharedMatchModeLockStatus.PEER_OFFLINE
        syncStatus = status
        val token = selection.encodeToken()
        val ev = MatchSyncEvent(
            seq = sessionEpoch,
            sessionId = sessionId,
            round = round,
            board = board,
            moveSan = token,
            moveUci = "epoch:$sessionEpoch",
            ply = 0,
            whiteClockMs = 0L,
            blackClockMs = 0L,
            senderRole = senderRole,
            eventType = MatchSyncEvent.EVENT_TYPE_MODE_SYNC
        )
        lastAppliedEventKey = "${sessionId}#${sessionEpoch}#${token}"
        val feedback = buildString {
            append(if (nextInputMode == TwoPlayerInputMode.VOICE) "Modo Voz" else "Modo Tablero")
            if (nextBlindfold) append(" + A ciegas")
            append(" · ${status.labelEs}")
        }
        return LocalModeSelectOutcome(
            state = state.copy(
                inputMode = nextInputMode,
                blindfoldEnabled = nextBlindfold,
                lastFeedback = feedback,
                lastIsError = false
            ),
            syncEvent = if (isPeerConnected) ev else null,
            changed = true,
            blocked = false,
            status = status
        )
    }

    fun onIncomingModeSync(state: TwoPlayerMatchState, event: MatchSyncEvent): RemoteModeSyncOutcome {
        if (event.eventType != MatchSyncEvent.EVENT_TYPE_MODE_SYNC) {
            return RemoteModeSyncOutcome(false, state, null, syncStatus)
        }
        val sel = SharedModeSelection.decodeToken(event.moveSan)
            ?: return RemoteModeSyncOutcome(false, state, null, syncStatus)
        if (isModeLocked(state)) {
            syncStatus = SharedMatchModeLockStatus.LOCKED_IN_GAME
            return RemoteModeSyncOutcome(false, state, null, syncStatus)
        }
        if (event.seq < sessionEpoch) {
            return RemoteModeSyncOutcome(false, state, null, syncStatus)
        }
        val dedupeKey = "${event.sessionId}#${event.seq}#${sel.encodeToken()}"
        if (dedupeKey == lastAppliedEventKey) {
            return RemoteModeSyncOutcome(false, state, null, syncStatus)
        }
        sessionEpoch = event.seq.coerceAtLeast(sessionEpoch)
        lastAppliedEventKey = dedupeKey
        syncStatus = SharedMatchModeLockStatus.SYNCED
        val ack = MatchSyncEvent(
            seq = sessionEpoch,
            sessionId = event.sessionId,
            round = event.round,
            board = event.board,
            moveSan = sel.encodeToken(),
            moveUci = "epoch:$sessionEpoch",
            ply = 0,
            whiteClockMs = 0L,
            blackClockMs = 0L,
            senderRole = MatchDeviceRole.PLAYER,
            eventType = MatchSyncEvent.EVENT_TYPE_MODE_SYNC_ACK
        )
        val label = buildString {
            append("Modo sincronizado con el par: ")
            append(if (sel.inputMode == TwoPlayerInputMode.VOICE) "Voz" else "Tablero")
            if (sel.blindfoldEnabled) append(" + A ciegas")
        }
        return RemoteModeSyncOutcome(
            accepted = true,
            state = state.copy(
                inputMode = sel.inputMode,
                blindfoldEnabled = sel.blindfoldEnabled,
                lastFeedback = label,
                lastIsError = false
            ),
            ackEvent = ack,
            status = syncStatus
        )
    }

    fun onIncomingModeAck(event: MatchSyncEvent): Boolean {
        if (event.eventType != MatchSyncEvent.EVENT_TYPE_MODE_SYNC_ACK) return false
        if (event.seq != sessionEpoch) return false
        syncStatus = SharedMatchModeLockStatus.SYNCED
        return true
    }

    companion object {
        const val MODE_LOCKED_MESSAGE = "Modo fijado durante la partida"
    }
}

/**
 * Modos de control de tiempo permitidos (`AUT-62-CLASSIC-TIME-CONTROLS`):
 * únicamente **Tiempo real** e **Ilimitado** (sin Correspondencia).
 */
enum class TimeControlMode(val labelEs: String) {
    REAL_TIME("Tiempo real"),
    UNLIMITED("Ilimitado")
}

/**
 * Modelo puro de control de tiempo clásico unificado (`AUT-62`):
 * - 10 presets clásicos en cuadrícula 2×5 (`1+0`, `2+1`, `3+0`, `3+2`, `5+0` / `5+3`, `10+0`, `10+5`, `15+10`, `30+0`).
 * - Sliders personalizados de minutos (`1..60`) e incremento (`0..30`).
 * - Modo `Ilimitado` sin bandera ni reloj activo.
 */
data class TimeControlPreset(
    val baseMinutes: Int = 10,
    val incrementSeconds: Int = 0,
    val isUnlimited: Boolean = false
) {
    val safeMinutes: Int
        get() = if (isUnlimited) 0 else baseMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)

    val safeIncrementSeconds: Int
        get() = if (isUnlimited) 0 else incrementSeconds.coerceIn(MIN_INCREMENT, MAX_INCREMENT)

    val mode: TimeControlMode
        get() = if (isUnlimited) TimeControlMode.UNLIMITED else TimeControlMode.REAL_TIME

    val baseMs: Long
        get() = if (isUnlimited) 0L else safeMinutes * 60_000L

    val incrementMs: Long
        get() = if (isUnlimited) 0L else safeIncrementSeconds * 1_000L

    val labelEs: String
        get() = if (isUnlimited) "Ilimitado" else "${safeMinutes}+${safeIncrementSeconds}"

    fun toClockPreset(): com.chessvoice.core.chess.ClockPreset =
        com.chessvoice.core.chess.ClockPreset(
            id = labelEs,
            label = labelEs,
            baseMs = baseMs,
            incrementMs = incrementMs
        )

    fun applyToClock(clock: com.chessvoice.core.chess.ChessClockState): com.chessvoice.core.chess.ChessClockState =
        clock.selectPreset(toClockPreset())

    fun encode(): String =
        "TC:${if (isUnlimited) 1 else 0}|${safeMinutes}|${safeIncrementSeconds}"

    /**
     * Codificación aditiva retrocompatible (`AUT-103`): añade `|ADV:<payload>` al final para
     * pares con soporte avanzado; los APKs previos siguen leyendo `parts[0..2]` sin error.
     */
    fun encodeWithAdvanced(proConfig: ProClockConfig?): String =
        if (proConfig == null || (!proConfig.isMultiStage && proConfig.system == ClockSystemType.FISCHER && proConfig.safeIncrementFromMove == 1 && !proConfig.asymmetric)) {
            encode()
        } else {
            "${encode()}|ADV:${proConfig.encodeCompact()}"
        }

    companion object {
        const val MIN_MINUTES: Int = 1
        const val MAX_MINUTES: Int = 60
        const val MIN_INCREMENT: Int = 0
        const val MAX_INCREMENT: Int = 30

        val CLASSIC_ROW_1: List<TimeControlPreset> = listOf(
            TimeControlPreset(1, 0),
            TimeControlPreset(2, 1),
            TimeControlPreset(3, 0),
            TimeControlPreset(3, 2),
            TimeControlPreset(5, 0)
        )
        val CLASSIC_ROW_2: List<TimeControlPreset> = listOf(
            TimeControlPreset(5, 3),
            TimeControlPreset(10, 0),
            TimeControlPreset(10, 5),
            TimeControlPreset(15, 10),
            TimeControlPreset(30, 0)
        )
        val CLASSIC_ALL: List<TimeControlPreset> = CLASSIC_ROW_1 + CLASSIC_ROW_2
        val UNLIMITED: TimeControlPreset = TimeControlPreset(0, 0, isUnlimited = true)
        val DEFAULT: TimeControlPreset = TimeControlPreset(10, 0, isUnlimited = false)

        fun decode(raw: String?): TimeControlPreset? {
            if (raw.isNullOrBlank() || !raw.startsWith("TC:")) return null
            val parts = raw.removePrefix("TC:").split("|")
            if (parts.size < 3) return null
            val unlimited = parts[0] == "1" || parts[0] == "true"
            val mins = parts[1].toIntOrNull() ?: return null
            val inc = parts[2].toIntOrNull() ?: return null
            return if (unlimited) UNLIMITED else TimeControlPreset(mins.coerceIn(MIN_MINUTES, MAX_MINUTES), inc.coerceIn(MIN_INCREMENT, MAX_INCREMENT), false)
        }

        fun decodeAdvanced(raw: String?): ProClockConfig? {
            if (raw.isNullOrBlank() || !raw.contains("|ADV:")) return null
            val advPayload = raw.substringAfter("|ADV:")
            return ProClockConfig.decodeCompact(advPayload)
        }
    }
}

/**
 * Contrato de modo propuesto en desafíos (`AUT-60` + `AUT-62` ritmo de reloj).
 * Se serializa dentro de `MatchSyncEvent.discrepancyReason` para mantener 100 % compatibilidad JSON.
 */
data class ChallengeModeProposal(
    val inputMode: TwoPlayerInputMode = TwoPlayerInputMode.SCORE_BOARD,
    val blindfoldEnabled: Boolean = false,
    val officialTournament: Boolean = false,
    val epoch: Long = 1L,
    val timeControl: TimeControlPreset = TimeControlPreset.DEFAULT,
    val blindfoldStrict: Boolean = false
) {
    fun encode(): String =
        "MODE:${inputMode.name}|${if (blindfoldEnabled || blindfoldStrict) 1 else 0}|${if (officialTournament) 1 else 0}|${epoch.coerceAtLeast(1L)}|${if (timeControl.isUnlimited) 1 else 0}|${timeControl.safeMinutes}|${timeControl.safeIncrementSeconds}|${if (blindfoldStrict) 1 else 0}"

    val labelEs: String
        get() = buildString {
            append(if (inputMode == TwoPlayerInputMode.VOICE) "Voz" else "Tablero")
            if (blindfoldStrict) {
                append(" + A ciegas pactado")
            } else if (blindfoldEnabled) {
                append(" + A ciegas")
            }
            append(if (officialTournament) " · Oficial (Torneo)" else " · Amistosa")
            if (timeControl != TimeControlPreset.DEFAULT) append(" · ${timeControl.labelEs}")
        }

    fun applyToState(state: TwoPlayerMatchState): TwoPlayerMatchState = state.copy(
        inputMode = inputMode,
        blindfoldEnabled = blindfoldEnabled || blindfoldStrict,
        lastFeedback = "Modo acordado: $labelEs",
        lastIsError = false
    )

    companion object {
        fun decode(raw: String?): ChallengeModeProposal? {
            if (raw.isNullOrBlank() || !raw.startsWith("MODE:")) return null
            val parts = raw.removePrefix("MODE:").split("|")
            if (parts.size < 4) return null
            val mode = TwoPlayerInputMode.entries.firstOrNull { it.name == parts[0] } ?: return null
            val blind = parts[1] == "1" || parts[1] == "true"
            val official = parts[2] == "1" || parts[2] == "true"
            val ep = parts[3].toLongOrNull()?.coerceAtLeast(1L) ?: return null
            val tc = if (parts.size >= 7) {
                val unl = parts[4] == "1" || parts[4] == "true"
                val m = parts[5].toIntOrNull() ?: TimeControlPreset.DEFAULT.safeMinutes
                val inc = parts[6].toIntOrNull() ?: 0
                if (unl) TimeControlPreset.UNLIMITED else TimeControlPreset(m.coerceIn(TimeControlPreset.MIN_MINUTES, TimeControlPreset.MAX_MINUTES), inc.coerceIn(TimeControlPreset.MIN_INCREMENT, TimeControlPreset.MAX_INCREMENT))
            } else {
                TimeControlPreset.DEFAULT
            }
            val strict = parts.size >= 8 && (parts[7] == "1" || parts[7] == "true")
            return ChallengeModeProposal(
                inputMode = mode,
                blindfoldEnabled = blind || strict,
                officialTournament = official,
                epoch = ep,
                timeControl = tc,
                blindfoldStrict = strict
            )
        }
    }
}

/**
 * Separación explícita de entrada para **2 jugadores** (`AUT-61`):
 * - `ONLINE_TWO_DEVICES`: 2 celulares por Wi-Fi/LAN, Internet o Lichess (contrato `AUT-60`).
 * - `OFFLINE_SAME_DEVICE`: 1 celular en mesa compartida, sin sockets ni descubrimiento LAN.
 */
enum class TwoPlayerEntryMode(
    val labelEs: String,
    val shortLabelEs: String,
    val requiresNetwork: Boolean
) {
    ONLINE_TWO_DEVICES("2 jugadores (Online)", "Online", requiresNetwork = true),
    OFFLINE_SAME_DEVICE("2 jugadores (Offline · 1 celular)", "Offline", requiresNetwork = false)
}

/**
 * Orientación en modo **2 jugadores en 1 celular** (`AUT-61`):
 * - `FIXED`: orientación fija manual.
 * - `AUTO_FLIP_TURN`: auto-giro 180° por turno (piezas activas siempre abajo).
 * - `FACE_TO_FACE`: frente a frente en mesa compartida (piezas y cabecera/reloj superiores rotados 180°).
 */
enum class SameDeviceOrientationMode(val labelEs: String) {
    AUTO_FLIP_TURN("Auto-giro 180°"),
    FACE_TO_FACE("Frente a frente"),
    FIXED("Fijo")
}

object SameDeviceBoardOrientationPolicy {
    fun shouldStartLanStack(entryMode: TwoPlayerEntryMode): Boolean = entryMode.requiresNetwork

    fun resolveTopColor(boardFlipped: Boolean): com.chessvoice.core.chess.Color =
        if (boardFlipped) com.chessvoice.core.chess.Color.WHITE else com.chessvoice.core.chess.Color.BLACK

    fun resolveBottomColor(boardFlipped: Boolean): com.chessvoice.core.chess.Color =
        if (boardFlipped) com.chessvoice.core.chess.Color.BLACK else com.chessvoice.core.chess.Color.WHITE

    fun resolveTopHeaderRotationDegrees(
        entryMode: TwoPlayerEntryMode,
        mode: SameDeviceOrientationMode
    ): Float = if (entryMode == TwoPlayerEntryMode.OFFLINE_SAME_DEVICE && mode == SameDeviceOrientationMode.FACE_TO_FACE) {
        180f
    } else {
        0f
    }

    fun resolveBoardFlipped(
        sameDeviceEnabled: Boolean,
        mode: SameDeviceOrientationMode,
        sideToMove: com.chessvoice.core.chess.Color,
        manualFlipped: Boolean
    ): Boolean = if (!sameDeviceEnabled) {
        manualFlipped
    } else {
        when (mode) {
            SameDeviceOrientationMode.AUTO_FLIP_TURN -> sideToMove == com.chessvoice.core.chess.Color.BLACK
            SameDeviceOrientationMode.FACE_TO_FACE -> false
            SameDeviceOrientationMode.FIXED -> manualFlipped
        }
    }

    fun resolvePieceRotationDegrees(
        sameDeviceEnabled: Boolean,
        mode: SameDeviceOrientationMode,
        pieceColor: com.chessvoice.core.chess.Color,
        boardFlipped: Boolean = false
    ): Float {
        if (!sameDeviceEnabled || mode != SameDeviceOrientationMode.FACE_TO_FACE) return 0f
        return if (pieceColor == resolveTopColor(boardFlipped)) 180f else 0f
    }

    fun shouldSkipLanPairing(sameDeviceEnabled: Boolean): Boolean = sameDeviceEnabled
}
