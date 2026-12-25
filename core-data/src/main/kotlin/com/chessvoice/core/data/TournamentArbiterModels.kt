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

/**
 * Estado compartido y sanitizado de configuración de transmisión en vivo (`AUT-55`).
 * Permite propagar modo (`Amistosa` / `Oficial`), `tournamentRef` y `boardUid` sin añadir
 * presión de registros ni campos a `TwoPlayerMatchScreen`.
 */
@Serializable
data class LiveMirrorChannelConfig(
    val mode: BroadcastChannelMode = BroadcastChannelMode.CASUAL_MIRROR,
    val tournamentRef: String = "",
    val boardUid: String = ""
) {
    val mirrorMode: LiveMirrorMode
        get() = if (mode == BroadcastChannelMode.OFFICIAL_BROADCAST) {
            LiveMirrorMode.TOURNAMENT
        } else {
            LiveMirrorMode.CASUAL
        }

    val summaryLabelEs: String
        get() = when {
            mode == BroadcastChannelMode.OFFICIAL_BROADCAST && boardUid.isNotBlank() ->
                "Oficial · ${boardUid.take(12)}"
            mode == BroadcastChannelMode.OFFICIAL_BROADCAST && tournamentRef.isNotBlank() ->
                "Oficial · ${tournamentRef.take(12)}"
            else -> mode.labelEs
        }

    fun withMode(next: BroadcastChannelMode): LiveMirrorChannelConfig = copy(mode = next)

    fun withTournamentRef(raw: String): LiveMirrorChannelConfig =
        copy(tournamentRef = LiveMirrorShareHelper.sanitizeToken(raw, maxLen = 60, allowSpaces = true))

    fun withBoardUid(raw: String): LiveMirrorChannelConfig =
        copy(boardUid = LiveMirrorShareHelper.sanitizeToken(raw, maxLen = 40, allowSpaces = false))

    fun buildSafeRoomId(whiteName: String, blackName: String, moveCount: Int): String =
        LiveMirrorShareHelper.buildSafeRoomId(
            whiteName = whiteName,
            blackName = blackName,
            moveCount = moveCount,
            config = this
        )

    fun buildLiveRoomId(whiteName: String, blackName: String): String =
        LiveMirrorShareHelper.buildLiveRoomId(
            whiteName = whiteName,
            blackName = blackName,
            config = this
        )
}

/**
 * Carga útil lista y sanitizada para compartir vía `Intent.ACTION_SEND` / portapapeles (`AUT-55`).
 */
data class LiveMirrorSharePayload(
    val clipLabel: String,
    val subject: String,
    val text: String,
    val chooserTitle: String,
    val mode: BroadcastChannelMode = BroadcastChannelMode.CASUAL_MIRROR,
    val roomId: String = ""
)

/**
 * Política pura para lanzar el chooser de compartir sin colisionar con modales o banners (`AUT-55`).
 */
object LiveMirrorChooserPolicy {
    const val DIALOG_DISMISS_DELAY_MS: Long = 120L

    fun shouldAddNewTaskFlag(hasActivityContext: Boolean): Boolean = !hasActivityContext

    fun resolveLaunchDelayMs(afterOverlayDismiss: Boolean): Long =
        if (afterOverlayDismiss) DIALOG_DISMISS_DELAY_MS else 0L

    fun canLaunchOnActivity(hasActivity: Boolean, isFinishing: Boolean, isDestroyed: Boolean): Boolean =
        !hasActivity || (!isFinishing && !isDestroyed)
}

/**
 * Helpers puros de sanitización PII y armado de enlaces/PGN para `Espejo` y `Lichess` (`AUT-55`).
 */
object LiveMirrorShareHelper {
    private val emailRegex = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val roomBadChars = Regex("""[^A-Za-z0-9_-]""")

    fun sanitizeToken(raw: String?, maxLen: Int, allowSpaces: Boolean): String {
        val noEmail = raw.orEmpty()
            .replace(emailRegex, "")
            .replace(Regex("""[\r\n\t]+"""), " ")
        val cleaned = if (allowSpaces) {
            noEmail.replace(Regex("""\s+"""), " ").trim()
        } else {
            noEmail.replace(roomBadChars, "").trim()
        }
        return cleaned.take(maxLen.coerceAtLeast(1))
    }

    private fun safeNameSlug(raw: String?, fallback: String): String {
        val withoutEmail = raw.orEmpty().replace(emailRegex, "").trim()
        if (!DinoLeaderboardGuards.isValidRankedName(withoutEmail)) return fallback
        val slug = withoutEmail.replace(roomBadChars, "").take(8)
        return slug.ifBlank { fallback }
    }

    fun buildSafeRoomId(
        whiteName: String,
        blackName: String,
        moveCount: Int,
        config: LiveMirrorChannelConfig = LiveMirrorChannelConfig()
    ): String {
        val moves = moveCount.coerceAtLeast(0)
        val rawCandidate = if (config.mode == BroadcastChannelMode.OFFICIAL_BROADCAST &&
            (config.boardUid.isNotBlank() || config.tournamentRef.isNotBlank())
        ) {
            val tSlug = config.tournamentRef.replace(roomBadChars, "").take(16)
            val bSlug = config.boardUid.replace(roomBadChars, "").take(16)
            listOf(tSlug, bSlug, "m$moves").filter { it.isNotBlank() }.joinToString("_")
        } else {
            val w = safeNameSlug(whiteName, "b")
            val b = safeNameSlug(blackName, "n")
            "${w}_${b}_$moves"
        }
        return rawCandidate
            .replace(roomBadChars, "")
            .trim('_')
            .ifBlank { "mesa_$moves" }
            .padEnd(4, '0')
            .take(48)
    }

    /**
     * Genera un `roomId` estable durante toda la partida (`AUT-56`) para que `POST /api/live/push`
     * actualice siempre la misma URL espejo en vivo sin fragmentar por número de jugada.
     */
    fun buildLiveRoomId(
        whiteName: String,
        blackName: String,
        config: LiveMirrorChannelConfig = LiveMirrorChannelConfig()
    ): String {
        val rawCandidate = if (config.mode == BroadcastChannelMode.OFFICIAL_BROADCAST &&
            (config.boardUid.isNotBlank() || config.tournamentRef.isNotBlank())
        ) {
            val tSlug = config.tournamentRef.replace(roomBadChars, "").take(20)
            val bSlug = config.boardUid.replace(roomBadChars, "").take(20)
            listOf(tSlug, bSlug).filter { it.isNotBlank() }.joinToString("_")
        } else {
            val w = safeNameSlug(whiteName, "b")
            val b = safeNameSlug(blackName, "n")
            "${w}_${b}_live"
        }
        return rawCandidate
            .replace(roomBadChars, "")
            .trim('_')
            .ifBlank { "mesa_live" }
            .padEnd(4, '0')
            .take(48)
    }

    fun canPublishOnline(whiteName: String, blackName: String): Boolean =
        DinoLeaderboardGuards.isValidRankedName(whiteName) &&
            DinoLeaderboardGuards.isValidRankedName(blackName)

    fun buildMirrorLinkSharePayload(
        baseUrl: String,
        roomId: String,
        config: LiveMirrorChannelConfig = LiveMirrorChannelConfig()
    ): LiveMirrorSharePayload {
        val safeRoom = roomId.replace(roomBadChars, "").ifBlank { "mesa0" }.padEnd(4, '0').take(48)
        val url = LiveMirrorOutboxQueue.buildViewerUrl(baseUrl, safeRoom)
        val isOfficial = config.mode == BroadcastChannelMode.OFFICIAL_BROADCAST
        val suffix = if (isOfficial && config.tournamentRef.isNotBlank()) {
            " · ${sanitizeToken(config.tournamentRef, 40, allowSpaces = true)}"
        } else {
            ""
        }
        return LiveMirrorSharePayload(
            clipLabel = "Enlace espejo en vivo",
            subject = if (isOfficial) {
                "Torneo en vivo$suffix — Reyes del Ajedrez"
            } else {
                "Partida en vivo — Reyes del Ajedrez"
            },
            text = url,
            chooserTitle = if (isOfficial) "Compartir mesa oficial en vivo" else "Compartir espejo en vivo",
            mode = config.mode,
            roomId = safeRoom
        )
    }

    fun buildPgnSharePayload(
        rawPgn: String,
        shareTitle: String = "Exportar PGN para Lichess Análisis"
    ): LiveMirrorSharePayload {
        val cleanPgn = LichessPgnExporter.sanitizeRawPgnForExport(rawPgn)
        return LiveMirrorSharePayload(
            clipLabel = "PGN Reyes del Ajedrez",
            subject = shareTitle,
            text = cleanPgn,
            chooserTitle = shareTitle
        )
    }
}
