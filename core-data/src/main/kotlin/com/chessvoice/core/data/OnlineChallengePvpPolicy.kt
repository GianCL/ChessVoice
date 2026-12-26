package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import java.util.UUID

/**
 * Asignación determinista de bandos y nombres cortos para un desafío Online PvP (`AUT-85`).
 * Garantiza que emisor y receptor calculen siempre colores opuestos y coherentes.
 */
data class OnlineChallengeSides(
    val mySide: Color,
    val opponentSide: Color,
    val whiteName: String,
    val blackName: String,
    val opponentShortName: String
)

data class OnlineChallengeWireEvent(
    val isBlindfold: Boolean = false,
    val drawOfferBy: Color? = null,
    val drawAgreed: Boolean = false,
    val resignedBy: Color? = null,
    val illegalsLossBy: Color? = null
)

data class RemoteSyncResult(
    val applied: Boolean,
    val board: ChessBoard,
    val lastMove: Move?,
    val lastMoveUci: String,
    val isNewMove: Boolean,
    val isRemoteFinished: Boolean,
    val event: OnlineChallengeWireEvent
)

/**
 * Color del borde grueso de la última jugada en *A ciegas Online* (`AUT-92`).
 */
enum class BlindfoldLastMoveBorderSide(val hexColor: Long) {
    MINE(0xFF22C55EL),
    OPPONENT(0xFFEF4444L)
}

/**
 * Política pura de sincronización Online persona vs. persona vía Cloudflare Worker (`AUT-85`):
 * - Cero motor / bot / Stockfish / Rodent.
 * - Mantiene la subcadena `"BLINDFOLD"` en el campo `mode` para que `LiveSpectatorDialog`
 *   siga detectando el modo a ciegas y mostrando siempre `hidePieces = false`.
 */
object OnlineChallengePvpPolicy {

    const val POLL_INTERVAL_MS: Long = 1_800L
    const val MAX_BLINDFOLD_ILLEGALS: Int = BlindfoldIllegalLossPolicy.MAX_ILLEGALS
    const val DEFAULT_OPPONENT_FALLBACK: String = "Rival"

    private val COLOR_OR_GENERIC_LABELS: Set<String> = setOf(
        "blancas",
        "negras",
        "white",
        "black",
        "rival",
        "oponente",
        "jugador",
        "invitado",
        "guest"
    )

    fun isMeaningfulPlayerName(raw: String?): Boolean {
        val cleaned = LivePresencePolicy.sanitizeDisplayName(raw.orEmpty())
        if (!LivePresencePolicy.isValidPresenceName(cleaned)) return false
        return cleaned.lowercase() !in COLOR_OR_GENERIC_LABELS
    }

    /**
     * Resuelve el nombre abreviado del oponente garantizando que **jamás** devuelva
     * el color duplicado (`"Blancas"` / `"Negras"`). Si no existe ningún nombre real,
     * cae limpiamente a `"Rival"` (`AUT-92`).
     */
    fun resolveSafeOpponentDisplayName(
        preferred: String?,
        remoteFallback: String? = null
    ): String {
        val fromPreferred = preferred?.takeIf { isMeaningfulPlayerName(it) }
            ?.let { LivePresencePolicy.formatPlayerShortName(it) }
            ?.takeIf { isMeaningfulPlayerName(it) }
        if (fromPreferred != null) return fromPreferred

        val fromRemote = remoteFallback?.takeIf { isMeaningfulPlayerName(it) }
            ?.let { LivePresencePolicy.formatPlayerShortName(it) }
            ?.takeIf { isMeaningfulPlayerName(it) }
        return fromRemote ?: DEFAULT_OPPONENT_FALLBACK
    }

    fun resolveLastMoveByMe(
        board: ChessBoard,
        mySide: Color,
        hasLastMove: Boolean
    ): Boolean? {
        if (!hasLastMove) return null
        return board.sideToMove != mySide
    }

    fun resolveLastMoveBorderSide(lastMoveByMe: Boolean?): BlindfoldLastMoveBorderSide? = when (lastMoveByMe) {
        true -> BlindfoldLastMoveBorderSide.MINE
        false -> BlindfoldLastMoveBorderSide.OPPONENT
        null -> null
    }

    fun resolveSides(
        challenge: LiveChallengePayload,
        localPlayerId: String,
        localDisplayName: String,
        opponentNameFallback: String = ""
    ): OnlineChallengeSides {
        val isSender = localPlayerId.isNotBlank() && localPlayerId == challenge.fromPlayerId
        val senderSide: Color = when (challenge.suggestedSide) {
            ChallengeSideOption.WHITE -> Color.WHITE
            ChallengeSideOption.BLACK -> Color.BLACK
            ChallengeSideOption.RANDOM -> {
                val h = challenge.challengeId.hashCode()
                if ((h and 1) == 0) Color.WHITE else Color.BLACK
            }
        }
        val mySide = if (isSender) senderSide else senderSide.opposite
        val opponentSide = mySide.opposite

        val safeMe = LivePresencePolicy.formatPlayerShortName(localDisplayName).ifBlank {
            if (mySide == Color.WHITE) "Blancas" else "Negras"
        }
        val safeRival = if (isSender) {
            resolveSafeOpponentDisplayName(
                preferred = challenge.toName,
                remoteFallback = opponentNameFallback
            )
        } else {
            resolveSafeOpponentDisplayName(
                preferred = challenge.fromName,
                remoteFallback = opponentNameFallback
            )
        }
        val whiteName = if (mySide == Color.WHITE) safeMe else safeRival
        val blackName = if (mySide == Color.BLACK) safeMe else safeRival
        return OnlineChallengeSides(
            mySide = mySide,
            opponentSide = opponentSide,
            whiteName = whiteName,
            blackName = blackName,
            opponentShortName = safeRival
        )
    }

    fun isMyTurn(board: ChessBoard, mySide: Color, isFinished: Boolean): Boolean =
        !isFinished && board.sideToMove == mySide

    fun flipSide(side: Color): Color = side.opposite

    fun nextRematchMatchId(
        seed: String = UUID.randomUUID().toString().replace("-", "").take(12)
    ): String {
        val clean = seed.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(20)
        return "live_${clean.ifBlank { "rematch" }}"
    }

    fun parseTimeControlMs(raw: String): Pair<Long, Long> {
        val parts = raw.trim().split('+')
        val mins = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(1, 60) ?: 5
        val incSec = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 30) ?: 0
        return (mins * 60_000L) to (incSec * 1_000L)
    }

    fun encodeWireMode(
        gameMode: ChallengeGameMode,
        drawOfferBy: Color? = null,
        drawAgreed: Boolean = false,
        resignedBy: Color? = null,
        illegalsLossBy: Color? = null
    ): String {
        val base = if (gameMode == ChallengeGameMode.TWO_PLAYER_BLINDFOLD) "BLINDFOLD" else "STANDARD"
        val suffix = when {
            drawAgreed -> "_DRW_OK"
            resignedBy == Color.WHITE -> "_RES_W"
            resignedBy == Color.BLACK -> "_RES_B"
            illegalsLossBy == Color.WHITE -> "_ILL_W"
            illegalsLossBy == Color.BLACK -> "_ILL_B"
            drawOfferBy == Color.WHITE -> "_DRW_W"
            drawOfferBy == Color.BLACK -> "_DRW_B"
            else -> ""
        }
        return (base + suffix).take(24)
    }

    fun parseWireModeEvent(rawMode: String?): OnlineChallengeWireEvent {
        val m = rawMode?.trim()?.uppercase().orEmpty()
        return OnlineChallengeWireEvent(
            isBlindfold = LiveSpectatorPolicy.isBlindfoldMode(m),
            drawAgreed = m.endsWith("_DRW_OK"),
            drawOfferBy = when {
                m.endsWith("_DRW_W") -> Color.WHITE
                m.endsWith("_DRW_B") -> Color.BLACK
                else -> null
            },
            resignedBy = when {
                m.endsWith("_RES_W") -> Color.WHITE
                m.endsWith("_RES_B") -> Color.BLACK
                else -> null
            },
            illegalsLossBy = when {
                m.endsWith("_ILL_W") -> Color.WHITE
                m.endsWith("_ILL_B") -> Color.BLACK
                else -> null
            }
        )
    }

    fun parseMoveFromUci(uci: String?): Move? {
        val clean = uci?.trim()?.lowercase().orEmpty()
        if (clean.length < 4) return null
        val from = Square.parse(clean.substring(0, 2)) ?: return null
        val to = Square.parse(clean.substring(2, 4)) ?: return null
        val promo = when (clean.getOrNull(4)) {
            'q' -> PieceType.QUEEN
            'r' -> PieceType.ROOK
            'b' -> PieceType.BISHOP
            'n' -> PieceType.KNIGHT
            else -> null
        }
        return Move(from = from, to = to, promotion = promo)
    }

    fun reconcileRemoteSnapshot(
        localBoard: ChessBoard,
        localFen: String,
        localLastMoveUci: String,
        localFinished: Boolean,
        snapshot: LiveMatchSnapshot
    ): RemoteSyncResult {
        val event = parseWireModeEvent(snapshot.mode)
        val remoteFinished = snapshot.status.equals("finished", ignoreCase = true) ||
            event.drawAgreed || event.resignedBy != null || event.illegalsLossBy != null
        val cleanRemoteFen = snapshot.fen.trim()
        val cleanRemoteUci = snapshot.lastMoveUci.trim().lowercase()

        val fenChanged = cleanRemoteFen.isNotEmpty() && cleanRemoteFen != localFen.trim()
        val uciChanged = cleanRemoteUci.isNotEmpty() && cleanRemoteUci != localLastMoveUci.trim().lowercase()
        val statusChanged = remoteFinished && !localFinished
        val hasWireEvent = event.drawOfferBy != null || event.drawAgreed || event.resignedBy != null || event.illegalsLossBy != null

        if (!fenChanged && !uciChanged && !statusChanged && !hasWireEvent) {
            return RemoteSyncResult(
                applied = false,
                board = localBoard,
                lastMove = parseMoveFromUci(localLastMoveUci),
                lastMoveUci = localLastMoveUci,
                isNewMove = false,
                isRemoteFinished = localFinished,
                event = event
            )
        }

        val parsedBoard = if (fenChanged) {
            ChessBoard.fromFen(cleanRemoteFen).getOrNull() ?: localBoard
        } else {
            localBoard
        }
        val moveObj = parseMoveFromUci(cleanRemoteUci) ?: parseMoveFromUci(localLastMoveUci)
        val effectiveUci = if (cleanRemoteUci.isNotEmpty()) cleanRemoteUci else localLastMoveUci
        return RemoteSyncResult(
            applied = fenChanged || uciChanged || statusChanged || hasWireEvent,
            board = parsedBoard,
            lastMove = moveObj,
            lastMoveUci = effectiveUci,
            isNewMove = fenChanged && uciChanged,
            isRemoteFinished = remoteFinished || parsedBoard.gameStatus() !is GameStatus.Ongoing,
            event = event
        )
    }

    fun formatResultBanner(
        board: ChessBoard,
        mySide: Color,
        event: OnlineChallengeWireEvent,
        timedOutSide: Color? = null
    ): String? {
        event.resignedBy?.let { loser ->
            return if (loser == mySide) "Abandonaste · Derrota" else "El rival abandonó · ¡Victoria!"
        }
        event.illegalsLossBy?.let { loser ->
            return if (loser == mySide) "2/2 — Pierdes por 2 jugadas ilegales" else "Rival alcanzó 2 ilegales · ¡Victoria!"
        }
        if (event.drawAgreed) return "Tablas acordadas (½-½)"
        timedOutSide?.let { loser ->
            return if (loser == mySide) "Se acabó tu tiempo · Derrota" else "Rival sin tiempo · ¡Victoria!"
        }
        return when (val st = board.gameStatus()) {
            is GameStatus.Checkmate -> {
                if (st.winner == mySide) "¡Jaque mate! Victoria" else "Jaque mate · Derrota"
            }
            GameStatus.Stalemate -> "Ahogado · Tablas (½-½)"
            GameStatus.DrawFiftyMoveRule -> "Regla de 50 jugadas · Tablas (½-½)"
            GameStatus.DrawThreefoldRepetition -> "Triple repetición · Tablas (½-½)"
            GameStatus.DrawInsufficientMaterial -> "Material insuficiente · Tablas (½-½)"
            is GameStatus.Ongoing -> null
        }
    }
}
