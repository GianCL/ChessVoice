package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Política de cambio de reloj en el modo Partida 2 jugadores (`AUT-22-TWO-PLAYER-VOICE-PGN`).
 */
enum class ClockSwitchMode(val labelEs: String) {
    AUTO_ON_VOICE_MOVE("Auto al confirmar"),
    MANUAL_TAP("Toque manual")
}

enum class TwoPlayerMatchResult(val pgnValue: String, val labelEs: String) {
    ONGOING("*", "En curso"),
    WHITE_WIN("1-0", "1-0 Blancas"),
    BLACK_WIN("0-1", "0-1 Negras"),
    DRAW("1/2-1/2", "1/2-1/2 Tablas")
}

data class TwoPlayerMoveEntry(
    val ply: Int,
    val moveNumber: Int,
    val color: Color,
    val san: String,
    val uci: String
)

data class TwoPlayerMatchState(
    val initialFen: String = ChessBoard.INITIAL_FEN,
    val moves: List<TwoPlayerMoveEntry> = emptyList(),
    val clockSwitchMode: ClockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE,
    val result: TwoPlayerMatchResult = TwoPlayerMatchResult.ONGOING,
    val whiteName: String = "Blancas",
    val blackName: String = "Negras",
    val lastFeedback: String = "",
    val lastIsError: Boolean = false
) {
    val currentBoard: ChessBoard
        get() {
            val b = ChessBoard.fromFen(initialFen).getOrElse { ChessBoard.initial() }
            for (m in moves) {
                val mv = b.legalMoves().firstOrNull { it.toUci().equals(m.uci, ignoreCase = true) }
                if (mv != null) b.makeMove(mv)
            }
            return b
        }

    val sideToMove: Color get() = currentBoard.sideToMove
    val activeClockSide: ClockSide get() = if (sideToMove == Color.WHITE) ClockSide.WHITE else ClockSide.BLACK
    val moveNumber: Int get() = (moves.size / 2) + 1
    val isFinished: Boolean get() = result != TwoPlayerMatchResult.ONGOING
}

sealed interface TwoPlayerApplyOutcome {
    data class Applied(
        val state: TwoPlayerMatchState,
        val clock: ChessClockState,
        val clockSwitched: Boolean,
        val move: Move,
        val san: String
    ) : TwoPlayerApplyOutcome

    data class PromotionRequired(
        val candidates: List<Move>,
        val displayLabel: String
    ) : TwoPlayerApplyOutcome

    data class Illegal(
        val reason: String
    ) : TwoPlayerApplyOutcome
}

object TwoPlayerMatchEngine {

    /**
     * Resuelve texto dictado o tecleado en **SAN**, **español hablado** o **inglés** sobre `board`.
     */
    fun resolveMoveInput(board: ChessBoard, rawInput: String, moveNumber: Int): MoveResolution {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return MoveResolution.Invalid

        // 1. Intentar SAN directo o UCI directo (e4, Nf3, dxc6, O-O, e7e8q)
        val sanRes = SanCodec.parseSan(board, cleaned)
        if (sanRes is MoveResolution.Resolved || sanRes is MoveResolution.Ambiguous) return sanRes

        val lower = cleaned.lowercase(Locale.ROOT).replace(" ", "")
        val uciMatches = board.legalMoves().filter { it.toUci().equals(lower, ignoreCase = true) }
        if (uciMatches.size == 1) return MoveResolution.Resolved(uciMatches.first())
        if (uciMatches.size > 1) return MoveResolution.Ambiguous(uciMatches)

        // 2. Normalización simple inglés -> SAN/español para frases habladas habituales
        val normalizedEs = cleaned
            .lowercase(Locale.ROOT)
            .replace("castle kingside", "enroque corto")
            .replace("castle queenside", "enroque largo")
            .replace("knight", "caballo")
            .replace("bishop", "alfil")
            .replace("rook", "torre")
            .replace("queen", "dama")
            .replace("king", "rey")
            .replace("pawn", "peon")
            .replace("takes", "por")
            .replace("captures", "por")

        return when (val out = SpanishChessVoiceParser.parse(board, normalizedEs, moveNumber)) {
            is VoiceUtteranceOutcome.MoveAttempt -> out.resolution
            is VoiceUtteranceOutcome.NeedsConfirmation -> {
                if (out.candidates.size == 1) MoveResolution.Resolved(out.candidates.first())
                else MoveResolution.Ambiguous(out.candidates)
            }
            else -> MoveResolution.Invalid
        }
    }

    /**
     * Aplica una jugada desde voz/texto validando legalidad estricta.
     * - Si es ilegal o requiere elegir coronación: **NO cambia el reloj**.
     * - En `AUTO_ON_VOICE_MOVE`: cambia el turno del reloj, aplica incremento Fischer y suma 1 jugada.
     * - En `MANUAL_TAP`: solo registra la jugada en la planilla; el reloj cambia al pulsar manualmente.
     */
    fun applyMoveInput(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        rawInput: String,
        nowMs: Long
    ): TwoPlayerApplyOutcome {
        if (state.isFinished) {
            return TwoPlayerApplyOutcome.Illegal("La partida ya finalizó (${state.result.pgnValue}).")
        }
        val board = state.currentBoard
        val res = resolveMoveInput(board, rawInput, state.moveNumber)
        return when (res) {
            is MoveResolution.Invalid -> TwoPlayerApplyOutcome.Illegal("Jugada ilegal o no reconocida: «${rawInput.trim()}».")
            is MoveResolution.Ambiguous -> {
                val allSameOriginDest = res.candidates.size > 1 &&
                    res.candidates.all { it.from == res.candidates.first().from && it.to == res.candidates.first().to && it.promotion != null }
                if (allSameOriginDest) {
                    TwoPlayerApplyOutcome.PromotionRequired(res.candidates, rawInput.trim())
                } else {
                    TwoPlayerApplyOutcome.Illegal("Jugada ambigua: especifica pieza u origen (${res.candidates.size} opciones).")
                }
            }
            is MoveResolution.Resolved -> applyResolvedMove(state, clock, board, res.move, nowMs)
        }
    }

    fun applyResolvedMove(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        boardBefore: ChessBoard,
        move: Move,
        nowMs: Long
    ): TwoPlayerApplyOutcome {
        val legal = boardBefore.legalMoves().firstOrNull {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: return TwoPlayerApplyOutcome.Illegal("La jugada no es legal en la posición actual.")

        val san = SanCodec.toSan(boardBefore, legal)
        val entry = TwoPlayerMoveEntry(
            ply = state.moves.size + 1,
            moveNumber = state.moveNumber,
            color = boardBefore.sideToMove,
            san = san,
            uci = legal.toUci()
        )
        val turnClockSide = if (boardBefore.sideToMove == Color.WHITE) ClockSide.WHITE else ClockSide.BLACK
        val switched = state.clockSwitchMode == ClockSwitchMode.AUTO_ON_VOICE_MOVE
        val nextClock = if (switched) clock.tapSide(turnClockSide, nowMs) else clock
        val modeNote = if (switched) " · reloj cambiado" else " · toca reloj manualmente"
        return TwoPlayerApplyOutcome.Applied(
            state = state.copy(
                moves = state.moves + entry,
                lastFeedback = "${entry.moveNumber}. ${if (entry.color == Color.BLACK) "... " else ""}$san$modeNote",
                lastIsError = false
            ),
            clock = nextClock,
            clockSwitched = switched,
            move = legal,
            san = san
        )
    }

    fun undoLastMove(state: TwoPlayerMatchState): TwoPlayerMatchState {
        if (state.moves.isEmpty()) return state
        return state.copy(
            moves = state.moves.dropLast(1),
            result = TwoPlayerMatchResult.ONGOING,
            lastFeedback = "Última jugada deshecha.",
            lastIsError = false
        )
    }

    /**
     * Reemplaza manualmente la última jugada de la planilla validando contra el tablero previo.
     */
    fun replaceLastMove(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        newRawInput: String,
        nowMs: Long
    ): TwoPlayerApplyOutcome {
        if (state.moves.isEmpty()) {
            return TwoPlayerApplyOutcome.Illegal("No hay jugadas para editar.")
        }
        val baseState = undoLastMove(state)
        // Al corregir la planilla no debemos volver a descontar/avanzar el reloj automáticamente.
        val outcome = applyMoveInput(
            state = baseState.copy(clockSwitchMode = ClockSwitchMode.MANUAL_TAP),
            clock = clock,
            rawInput = newRawInput,
            nowMs = nowMs
        )
        return when (outcome) {
            is TwoPlayerApplyOutcome.Applied -> outcome.copy(
                state = outcome.state.copy(
                    clockSwitchMode = state.clockSwitchMode,
                    lastFeedback = "Última jugada corregida a ${outcome.san}.",
                    lastIsError = false
                ),
                clockSwitched = false
            )
            else -> outcome
        }
    }

    fun closeWithResult(state: TwoPlayerMatchState, result: TwoPlayerMatchResult): TwoPlayerMatchState =
        state.copy(
            result = result,
            lastFeedback = "Partida cerrada: ${result.labelEs}",
            lastIsError = false
        )

    fun exportPgn(
        state: TwoPlayerMatchState,
        timeControlLabel: String,
        dateStr: String = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""[Event "Partida 2 jugadores"]""")
        sb.appendLine("""[Site "Reyes del Ajedrez"]""")
        sb.appendLine("""[Date "$dateStr"]""")
        sb.appendLine("""[White "${state.whiteName}"]""")
        sb.appendLine("""[Black "${state.blackName}"]""")
        sb.appendLine("""[TimeControl "$timeControlLabel"]""")
        sb.appendLine("""[ClockMode "${state.clockSwitchMode.name}"]""")
        sb.appendLine("""[Result "${state.result.pgnValue}"]""")
        if (state.initialFen != ChessBoard.INITIAL_FEN) {
            sb.appendLine("""[SetUp "1"]""")
            sb.appendLine("""[FEN "${state.initialFen}"]""")
        }
        sb.appendLine()
        val moveTokens = mutableListOf<String>()
        var idx = 0
        while (idx < state.moves.size) {
            val m = state.moves[idx]
            if (m.color == Color.WHITE) {
                val black = state.moves.getOrNull(idx + 1)
                if (black != null && black.color == Color.BLACK) {
                    moveTokens.add("${m.moveNumber}. ${m.san} ${black.san}")
                    idx += 2
                } else {
                    moveTokens.add("${m.moveNumber}. ${m.san}")
                    idx++
                }
            } else {
                moveTokens.add("${m.moveNumber}... ${m.san}")
                idx++
            }
        }
        moveTokens.add(state.result.pgnValue)
        sb.append(moveTokens.joinToString(" "))
        return sb.toString().trim()
    }

    fun toSavedGameRecord(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        id: String = "two_player_${System.currentTimeMillis()}",
        dateStr: String = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
    ): SavedGameRecord {
        val pgn = exportPgn(state, clock.preset.label, dateStr)
        val title = "2J · ${state.whiteName} vs ${state.blackName}"
        val snap = ActiveSessionSnapshot(
            gameId = id,
            title = title,
            modality = TrainingModality.PHYSICAL_BOARD_VOICE,
            userColor = Color.WHITE,
            timeControlEnabled = true,
            clockConfig = PersistedClockConfig(
                initialMinutes = (clock.preset.baseMs / 60_000L).toInt().coerceAtLeast(1),
                incrementSeconds = (clock.preset.incrementMs / 1_000L).toInt().coerceAtLeast(0)
            ),
            whiteRemainingMs = clock.whiteRemainingMs,
            blackRemainingMs = clock.blackRemainingMs,
            initialFen = state.initialFen,
            uciMoves = state.moves.map { it.uci },
            updatedAtEpochMs = System.currentTimeMillis()
        )
        return SavedGameRecord(
            id = id,
            title = title,
            personalityName = "2 jugadores · ${state.clockSwitchMode.labelEs}",
            snapshot = snap,
            pgn = pgn,
            moveCount = state.moves.size,
            resultLabel = state.result.labelEs,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }
}
