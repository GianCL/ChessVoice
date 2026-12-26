package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import java.text.Normalizer

@Serializable
enum class UserPresenceStatus(val labelEs: String) {
    ONLINE("Conectado"),
    OFFLINE("Desconectado")
}

@Serializable
enum class LiveActivityType(val labelEs: String) {
    IDLE("Disponible"),
    PLAYING_BLINDFOLD("Jugando a ciegas"),
    PLAYING_2P("Partida 2 jugadores"),
    PLAYING_BOT("Jugando vs motor"),
    DINO_TACTICS("Dino Tácticas"),
    ACADEMY("Academia");

    companion object {
        fun fromKey(key: String?): LiveActivityType =
            entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: IDLE
    }
}

@Serializable
data class PresenceUser(
    val playerId: String,
    val displayName: String,
    val countryCode: String = "",
    val status: UserPresenceStatus = UserPresenceStatus.OFFLINE,
    val lastSeenMs: Long = 0L,
    val activityType: LiveActivityType = LiveActivityType.IDLE,
    val activityLabel: String = "",
    val activeMatchId: String? = null
)

enum class PresenceListFilter(val labelEs: String) {
    ALL("Todos"),
    ONLINE("Conectados")
}

data class CombinedPresenceEntry(
    val id: String,
    val displayName: String,
    val countryCode: String = "",
    val status: UserPresenceStatus,
    val lastSeenMs: Long,
    val isLanLocal: Boolean = false,
    val lanPeer: DiscoveredLanPeer? = null,
    val busy: Boolean = false,
    val activityType: LiveActivityType = LiveActivityType.IDLE,
    val activityLabel: String = "",
    val activeMatchId: String? = null
)

data class PresenceSummary(
    val onlineCount: Int = 0,
    val activeTodayCount: Int = 0
)

@Serializable
data class PresenceListSnapshot(
    val users: List<PresenceUser> = emptyList(),
    val serverNowMs: Long = 0L,
    val onlineWindowMs: Long = LivePresencePolicy.ONLINE_WINDOW_MS
)

/**
 * Política pura de presencia en vivo (`AUT-70` / `AUT-97`):
 * - Umbral `ONLINE`: `<= 90_000 ms` desde el último latido (tolerando 3–4 pings perdidos / microcortes OEM).
 * - Latido global en primer plano (`RESUMED`): cada `20 s`, con reintento rápido `6 s` tras fallo transitorio.
 * - Cálculo de estado con reloj del servidor (`serverNowMs`) y tolerancia de `-5 s` ante jitter.
 * - Excluye estrictamente invitados/genéricos y elimina cualquier correo o PII.
 * - Orden: `ONLINE` primero (alfabético) y luego `OFFLINE` por `lastSeenMs DESC` (máx. 50).
 */
object LivePresencePolicy {

    const val ONLINE_WINDOW_MS: Long = 90_000L
    const val CLOCK_FUTURE_JITTER_MS: Long = 5_000L
    const val ACTIVE_TODAY_WINDOW_MS: Long = 86_400_000L
    const val HOME_POLL_INTERVAL_MS: Long = 12_000L
    const val PING_INTERVAL_MS: Long = 20_000L
    const val PING_RETRY_DELAY_MS: Long = 6_000L
    const val MAX_LIST_LIMIT: Int = 50

    /**
     * Resuelve el tiempo de referencia usando **`serverNowMs`** si el Worker lo devolvió,
     * con fallback seguro al reloj local solo para respuestas legacy sin `nowMs`.
     */
    fun resolveServerReferenceNowMs(
        serverNowMs: Long,
        localFallbackMs: Long
    ): Long = if (serverNowMs > 0L) serverNowMs else localFallbackMs

    /**
     * Calcula el resumen compacto para la tarjeta del Menú Principal (`AUT-73`):
     * - `onlineCount`: usuarios actualmente `ONLINE` (`<= 60 s`).
     * - `activeTodayCount`: usuarios vistos en las últimas 24 h (`<= 86_400_000 ms`, incl. online).
     */
    fun computeSummary(
        entries: List<CombinedPresenceEntry>,
        nowMs: Long
    ): PresenceSummary {
        var online = 0
        var activeToday = 0
        for (e in entries) {
            val isOnline = e.status == UserPresenceStatus.ONLINE
            if (isOnline) {
                online++
                activeToday++
            } else if (e.lastSeenMs > 0L) {
                val diff = nowMs - e.lastSeenMs
                if (diff in 0L..ACTIVE_TODAY_WINDOW_MS) {
                    activeToday++
                }
            }
        }
        return PresenceSummary(onlineCount = online, activeTodayCount = activeToday)
    }

    private val EMAIL_REGEX = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val UNSAFE_CHARS_REGEX = Regex("""[\r\n"\[\]<>]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val GENERIC_NAMES: Set<String> = setOf(
        "jugador",
        "invitado",
        "guest",
        "anonimo",
        "anonymous",
        "player",
        "usuario",
        "user",
        "sin nombre",
        "n/a",
        "-",
        "—"
    )

    private fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .lowercase()
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun sanitizeDisplayName(raw: String): String =
        raw
            .replace(EMAIL_REGEX, "")
            .replace(UNSAFE_CHARS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .take(40)

    /**
     * Formatea nombre visible con **hasta 2 apellidos abreviados** (`AUT-83`), sin exponer PII:
     * - `"Mateo Gómez Rojas"` → `"Mateo G. R."`
     * - `"Ana Pérez"` → `"Ana P."`
     * - `"Diego"` → `"Diego"`
     */
    fun formatPlayerShortName(fullName: String): String {
        val cleaned = sanitizeDisplayName(fullName)
        if (cleaned.isEmpty()) return ""
        val parts = cleaned.split(' ').filter { it.isNotBlank() }
        if (parts.isEmpty()) return ""
        val first = parts[0]
        if (parts.size == 1) return first
        val s1 = parts[1].first().uppercaseChar()
        return if (parts.size >= 3) {
            val s2 = parts[2].first().uppercaseChar()
            "$first $s1. $s2."
        } else {
            "$first $s1."
        }
    }

    fun sanitizeActivityLabel(raw: String): String =
        raw
            .replace(EMAIL_REGEX, "")
            .replace(UNSAFE_CHARS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .take(48)

    fun sanitizeMatchId(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        return if (clean.matches(Regex("^[A-Za-z0-9_-]{4,64}$"))) clean else null
    }

    fun formatActivitySubtitle(
        status: UserPresenceStatus,
        activityType: LiveActivityType,
        activityLabel: String,
        lastSeenMs: Long,
        nowMs: Long,
        isLanLocal: Boolean = false
    ): String {
        if (status != UserPresenceStatus.ONLINE) {
            return formatRelativeLastSeen(lastSeenMs, nowMs)
        }
        val cleanLabel = sanitizeActivityLabel(activityLabel)
        val actText = when {
            cleanLabel.isNotEmpty() -> cleanLabel
            activityType != LiveActivityType.IDLE -> activityType.labelEs
            else -> ""
        }
        val prefix = if (isLanLocal) "En línea · Wi-Fi" else "En línea"
        return if (actText.isNotEmpty()) "$prefix · $actText" else prefix
    }

    fun isValidPresenceName(raw: String): Boolean {
        val cleaned = sanitizeDisplayName(raw)
        val norm = normalize(cleaned)
        if (norm.length < 2) return false
        return norm !in GENERIC_NAMES
    }

    fun resolveStatus(
        lastSeenMs: Long,
        nowMs: Long,
        windowMs: Long = ONLINE_WINDOW_MS
    ): UserPresenceStatus {
        if (lastSeenMs <= 0L) return UserPresenceStatus.OFFLINE
        val safeWindow = windowMs.coerceAtLeast(1_000L)
        val diff = nowMs - lastSeenMs
        return if (diff in -CLOCK_FUTURE_JITTER_MS..safeWindow) {
            UserPresenceStatus.ONLINE
        } else {
            UserPresenceStatus.OFFLINE
        }
    }

    /**
     * Formatea el tiempo relativo de última conexión en español:
     * - `<= windowMs` (`90 s` por defecto) → `"En línea"`
     * - `< 60 min` → `"Visto hace X min"`
     * - `< 24 h` → `"Visto hace X h"`
     * - `1 d` → `"Visto ayer"`
     * - `>= 2 d` → `"Visto hace X d"`
     */
    fun formatRelativeLastSeen(
        lastSeenMs: Long,
        nowMs: Long,
        windowMs: Long = ONLINE_WINDOW_MS
    ): String {
        if (lastSeenMs <= 0L) return "Desconectado"
        val safeWindow = windowMs.coerceAtLeast(1_000L)
        val diff = (nowMs - lastSeenMs).coerceAtLeast(0L)
        if (diff <= safeWindow) return "En línea"
        val minutes = diff / 60_000L
        if (minutes < 60L) return "Visto hace ${minutes.coerceAtLeast(1L)} min"
        val hours = diff / 3_600_000L
        if (hours < 24L) return "Visto hace $hours h"
        val days = diff / 86_400_000L
        if (days == 1L) return "Visto ayer"
        return "Visto hace $days d"
    }

    fun sanitizeAndSortUsers(
        rawUsers: List<PresenceUser>,
        nowMs: Long,
        excludePlayerId: String = "",
        limit: Int = MAX_LIST_LIMIT,
        windowMs: Long = ONLINE_WINDOW_MS
    ): List<PresenceUser> {
        val seenIds = mutableSetOf<String>()
        val cleaned = mutableListOf<PresenceUser>()
        for (u in rawUsers) {
            val id = u.playerId.trim()
            if (id.isEmpty() || id == excludePlayerId || !seenIds.add(id)) continue
            val name = sanitizeDisplayName(u.displayName)
            if (!isValidPresenceName(name)) continue
            val cc = u.countryCode.trim().uppercase().take(2).takeIf { it.matches(Regex("^[A-Z]{2}$")) }.orEmpty()
            cleaned += PresenceUser(
                playerId = id,
                displayName = name,
                countryCode = cc,
                status = resolveStatus(u.lastSeenMs, nowMs, windowMs),
                lastSeenMs = u.lastSeenMs,
                activityType = u.activityType,
                activityLabel = sanitizeActivityLabel(u.activityLabel),
                activeMatchId = sanitizeMatchId(u.activeMatchId)
            )
        }
        return cleaned
            .sortedWith(
                Comparator { a, b ->
                    if (a.status != b.status) {
                        if (a.status == UserPresenceStatus.ONLINE) -1 else 1
                    } else if (a.status == UserPresenceStatus.ONLINE) {
                        normalize(a.displayName).compareTo(normalize(b.displayName))
                    } else {
                        b.lastSeenMs.compareTo(a.lastSeenMs)
                    }
                }
            )
            .take(limit.coerceIn(0, MAX_LIST_LIMIT))
    }

    /**
     * Combina pares descubiertos por **LAN/Wi-Fi** con usuarios remotos de **presencia en vivo**.
     * Si el Worker no está disponible (`remoteUsers = emptyList()`), degrada limpiamente a solo LAN.
     */
    fun mergeLanAndRemote(
        lanPeers: List<DiscoveredLanPeer>,
        remoteUsers: List<PresenceUser>,
        nowMs: Long,
        query: String = "",
        filter: PresenceListFilter = PresenceListFilter.ALL,
        excludePlayerId: String = "",
        windowMs: Long = ONLINE_WINDOW_MS
    ): List<CombinedPresenceEntry> {
        val entries = mutableListOf<CombinedPresenceEntry>()
        val coveredNormNames = mutableSetOf<String>()
        val coveredIds = mutableSetOf<String>()

        for (peer in lanPeers) {
            val safeName = sanitizeDisplayName(peer.safeDisplayName).ifBlank { peer.safeDisplayName }
            val normName = normalize(safeName)
            if (normName.isNotEmpty()) coveredNormNames += normName
            coveredIds += peer.peerId
            val peerStatus = if (peer.lastSeenMs <= 0L) UserPresenceStatus.ONLINE else resolveStatus(peer.lastSeenMs, nowMs, windowMs)
            entries += CombinedPresenceEntry(
                id = "lan:${peer.peerId}",
                displayName = safeName,
                countryCode = "",
                status = peerStatus,
                lastSeenMs = if (peer.lastSeenMs <= 0L) nowMs else peer.lastSeenMs,
                isLanLocal = true,
                lanPeer = peer,
                busy = peer.busy
            )
        }

        val sortedRemote = sanitizeAndSortUsers(remoteUsers, nowMs, excludePlayerId, MAX_LIST_LIMIT, windowMs)
        for (u in sortedRemote) {
            val normName = normalize(u.displayName)
            if (u.playerId in coveredIds || (normName.isNotEmpty() && normName in coveredNormNames)) continue
            entries += CombinedPresenceEntry(
                id = "rem:${u.playerId}",
                displayName = u.displayName,
                countryCode = u.countryCode,
                status = u.status,
                lastSeenMs = u.lastSeenMs,
                isLanLocal = false,
                lanPeer = null,
                busy = u.activeMatchId != null,
                activityType = u.activityType,
                activityLabel = u.activityLabel,
                activeMatchId = u.activeMatchId
            )
        }

        val qNorm = normalize(query)
        return entries
            .asSequence()
            .filter { entry ->
                if (filter == PresenceListFilter.ONLINE && entry.status != UserPresenceStatus.ONLINE) return@filter false
                if (qNorm.isEmpty()) return@filter true
                val nameMatch = normalize(entry.displayName).contains(qNorm)
                val ccMatch = entry.countryCode.isNotBlank() && entry.countryCode.lowercase().contains(qNorm)
                val hashMatch = entry.lanPeer?.accountHash?.lowercase()?.contains(qNorm) == true
                nameMatch || ccMatch || hashMatch
            }
            .sortedWith(
                Comparator { a, b ->
                    if (a.status != b.status) {
                        if (a.status == UserPresenceStatus.ONLINE) -1 else 1
                    } else if (a.status == UserPresenceStatus.ONLINE) {
                        normalize(a.displayName).compareTo(normalize(b.displayName))
                    } else {
                        b.lastSeenMs.compareTo(a.lastSeenMs)
                    }
                }
            )
            .take(MAX_LIST_LIMIT)
            .toList()
    }
}
