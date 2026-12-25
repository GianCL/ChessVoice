package com.chessvoice.core.data

import kotlinx.serialization.Serializable

@Serializable
enum class BroadcastChannelMode(val apiKey: String, val labelEs: String) {
    CASUAL_MIRROR("casual_mirror", "Amistosa (TTL 1 h)"),
    OFFICIAL_BROADCAST("official_broadcast", "Oficial (Torneo)")
}

@Serializable
enum class ArbiterProposalStatus(val apiKey: String) {
    PENDING_ARBITER("pending_arbiter"),
    APPROVED("approved"),
    REJECTED("rejected")
}

/**
 * Propuesta de resultado de torneo enviada por una mesa (`AUT-54`).
 * Siempre nace en estado `pending_arbiter` y jamás se auto-confirma.
 */
@Serializable
data class TournamentResultProposal(
    val id: String = "",
    val tournamentRef: String,
    val boardUid: String,
    val round: Int = 1,
    val whiteName: String,
    val blackName: String,
    val proposedResult: String,
    val pgn: String = "",
    val status: ArbiterProposalStatus = ArbiterProposalStatus.PENDING_ARBITER,
    val updatedAtEpochMs: Long = 0L
)

/**
 * Generador de lote XML compatible con `UpdResult` de Chess-Results (`AUT-54`).
 * Solo exporta propuestas explícitamente `APPROVED` por el árbitro y jamás expone `sid`.
 */
object ChessResultsXmlExporter {
    fun escapeXml(raw: String?): String = raw.orEmpty()
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun formatUpdResultBatchXml(
        tournamentRef: String,
        round: Int,
        proposals: List<TournamentResultProposal>
    ): String {
        val approved = proposals.filter {
            it.status == ArbiterProposalStatus.APPROVED &&
                it.proposedResult in setOf("1-0", "0-1", "1/2-1/2")
        }
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<UpdResult tournamentRef="${escapeXml(tournamentRef.trim())}" round="${round.coerceAtLeast(1)}">""")
        for (p in approved) {
            sb.appendLine(
                """  <Game boardUid="${escapeXml(p.boardUid.trim())}" white="${escapeXml(p.whiteName.trim())}" black="${escapeXml(p.blackName.trim())}" result="${escapeXml(p.proposedResult)}" />"""
            )
        }
        sb.append("</UpdResult>")
        return sb.toString()
    }
}

/**
 * Política de backoff respetuosa de `HTTP 429` (`Retry-After`, acotada entre 2 y 60 s).
 */
class RateLimitBackoffPolicy {
    @Volatile
    var nextAllowedEpochMs: Long = 0L
        private set

    fun canSendNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= nextAllowedEpochMs

    fun recordRateLimit(retryAfterHeader: String?, nowMs: Long = System.currentTimeMillis()): Long {
        val seconds = retryAfterHeader?.trim()?.toLongOrNull()?.coerceIn(2L, 60L) ?: 8L
        val until = nowMs + seconds * 1_000L
        nextAllowedEpochMs = until
        return seconds
    }

    fun reset() {
        nextAllowedEpochMs = 0L
    }
}
