package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Modos de juego disponibles para desafiar directamente a otro alumno (`AUT-77`).
 */
@Serializable
enum class ChallengeGameMode(
    val labelEs: String,
    val shortLabelEs: String,
    val requiresTaskId: Boolean = false
) {
    TWO_PLAYER_STANDARD("2 jugadores", "2J"),
    TWO_PLAYER_BLINDFOLD("A ciegas", "A ciegas"),
    DINO_TACTICS_DUEL("Duelo Dino Tácticas", "Dino Duelo", requiresTaskId = true);

    companion object {
        fun fromKey(key: String?): ChallengeGameMode =
            entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: TWO_PLAYER_STANDARD
    }
}

@Serializable
enum class ChallengeSideOption(val labelEs: String) {
    WHITE("Blancas"),
    BLACK("Negras"),
    RANDOM("Aleatorio");

    companion object {
        fun fromKey(key: String?): ChallengeSideOption =
            entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: RANDOM
    }
}

@Serializable
enum class LiveChallengeStatus(val wireValue: String, val labelEs: String) {
    PENDING("pending", "Pendiente"),
    ACCEPTED("accepted", "Aceptado"),
    DECLINED("declined", "Rechazado"),
    BUSY("busy", "Ocupado");

    companion object {
        fun fromWire(value: String?): LiveChallengeStatus {
            val clean = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireValue == clean || it.name.equals(clean, ignoreCase = true) } ?: PENDING
        }
    }
}

@Serializable
data class LiveChallengePayload(
    val challengeId: String = "",
    val fromPlayerId: String = "",
    val fromName: String = "",
    val toPlayerId: String = "",
    val gameMode: ChallengeGameMode = ChallengeGameMode.TWO_PLAYER_STANDARD,
    val timeControl: String = "5+0",
    val suggestedSide: ChallengeSideOption = ChallengeSideOption.RANDOM,
    val taskId: String? = null,
    val status: LiveChallengeStatus = LiveChallengeStatus.PENDING,
    val activeMatchId: String? = null,
    val createdAtMs: Long = 0L
)

@Serializable
data class LiveMatchSnapshot(
    val matchId: String = "",
    val whiteName: String = "Blancas",
    val blackName: String = "Negras",
    val mode: String = "STANDARD",
    val fen: String = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
    val lastMoveUci: String = "",
    val status: String = "active",
    val updatedAtMs: Long = 0L
)

/**
 * Política pura para **Espectador («Ver en vivo»)** y flujo de desafíos (`AUT-77`).
 * - Regla clave de seguridad pedagógica: `resolveHidePiecesForSpectator(...)` devuelve **SIEMPRE `false`**,
 *   incluso cuando la partida remota es **a ciegas (`BLINDFOLD`)**, para que el profesor o espectador
 *   vea todas las piezas y la última jugada resaltada en todo momento.
 */
object LiveSpectatorPolicy {

    const val POLL_INTERVAL_MS: Long = 3_000L
    const val OUTGOING_POLL_INTERVAL_MS: Long = 2_500L
    const val DEFAULT_STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    val DEFAULT_TIME_CONTROLS: List<String> = listOf("1+0", "2+1", "3+2", "5+0", "10+0", "15+10")

    /**
     * Evalúa los desafíos enviados (`GET /api/challenges/outgoing`) y devuelve el primero que
     * deba auto-abrir `OnlineChallengeMatchScreen` (estado `ACCEPTED`, `activeMatchId != null`
     * y aún no consumido).
     */
    fun findFirstAcceptedOutgoing(
        outgoing: List<LiveChallengePayload>,
        trackedIds: Set<String>,
        consumedChallengeIds: Set<String>
    ): LiveChallengePayload? = outgoing.firstOrNull { ch ->
        (trackedIds.isEmpty() || ch.challengeId in trackedIds) &&
            shouldAutoLaunchAccepted(ch, consumedChallengeIds)
    }

    /**
     * Filtra desafíos enviados ya resueltos como `DECLINED` o `BUSY` para limpiar el estado de espera.
     */
    fun findRejectedOutgoing(
        outgoing: List<LiveChallengePayload>,
        trackedIds: Set<String>
    ): LiveChallengePayload? = outgoing.firstOrNull { ch ->
        ch.challengeId in trackedIds &&
            (ch.status == LiveChallengeStatus.DECLINED || ch.status == LiveChallengeStatus.BUSY)
    }

    /**
     * Guarda para evitar abrir dos veces la misma partida al aceptar o detectar por sondeo
     * un desafío en estado `ACCEPTED` con `activeMatchId != null` (`AUT-83`).
     */
    fun shouldAutoLaunchAccepted(
        challenge: LiveChallengePayload,
        consumedChallengeIds: Set<String>
    ): Boolean {
        if (challenge.status != LiveChallengeStatus.ACCEPTED) return false
        val cid = challenge.challengeId.trim()
        if (cid.isEmpty() || cid in consumedChallengeIds) return false
        return LivePresencePolicy.sanitizeMatchId(challenge.activeMatchId) != null
    }

    fun resolveHidePiecesForSpectator(@Suppress("UNUSED_PARAMETER") mode: String): Boolean = false

    fun isBlindfoldMode(mode: String?): Boolean {
        val m = mode?.trim()?.uppercase().orEmpty()
        return m.contains("BLINDFOLD") || m.contains("CIEGAS")
    }

    fun formatSpectatorBadge(mode: String?, status: String?): String {
        val finished = status?.trim()?.equals("finished", ignoreCase = true) == true
        val prefix = if (finished) "FINALIZADA" else "EN VIVO"
        val modeLabel = when {
            isBlindfoldMode(mode) -> "A ciegas (vista espectador)"
            mode?.contains("DINO", ignoreCase = true) == true -> "Duelo Dino Tácticas"
            else -> "2 jugadores"
        }
        return "$prefix · $modeLabel"
    }

    fun parseUciLastMove(uci: String?): Pair<String, String>? {
        val clean = uci?.trim()?.lowercase().orEmpty()
        if (clean.length < 4) return null
        val from = clean.substring(0, 2)
        val to = clean.substring(2, 4)
        val sqRegex = Regex("^[a-h][1-8]$")
        return if (sqRegex.matches(from) && sqRegex.matches(to)) from to to else null
    }

    fun createOutgoingChallenge(
        fromPlayerId: String,
        fromName: String,
        toPlayerId: String,
        gameMode: ChallengeGameMode,
        timeControl: String,
        suggestedSide: ChallengeSideOption,
        taskId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        challengeId: String = "ch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    ): LiveChallengePayload? {
        val cleanFrom = LivePresencePolicy.sanitizeDisplayName(fromName)
        if (fromPlayerId.isBlank() || toPlayerId.isBlank() || !LivePresencePolicy.isValidPresenceName(cleanFrom)) {
            return null
        }
        val cleanTask = if (gameMode == ChallengeGameMode.DINO_TACTICS_DUEL) {
            taskId?.trim()?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{2,48}$")) }
        } else {
            null
        }
        return LiveChallengePayload(
            challengeId = challengeId,
            fromPlayerId = fromPlayerId.trim(),
            fromName = cleanFrom,
            toPlayerId = toPlayerId.trim(),
            gameMode = gameMode,
            timeControl = timeControl.trim().ifBlank { "5+0" }.take(16),
            suggestedSide = suggestedSide,
            taskId = cleanTask,
            status = LiveChallengeStatus.PENDING,
            activeMatchId = null,
            createdAtMs = nowMs
        )
    }

    fun applyChallengeResponse(
        challenge: LiveChallengePayload,
        response: LiveChallengeStatus,
        matchIdGenerator: () -> String = { "live_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
    ): LiveChallengePayload {
        val matchId = if (response == LiveChallengeStatus.ACCEPTED) {
            LivePresencePolicy.sanitizeMatchId(challenge.activeMatchId)
                ?: LivePresencePolicy.sanitizeMatchId(matchIdGenerator())
        } else {
            null
        }
        return challenge.copy(
            status = response,
            activeMatchId = matchId
        )
    }
}
