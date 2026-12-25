package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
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

/**
 * Selector explícito de modo de entrada en Partida 2 jugadores (`AUT-28`).
 */
enum class TwoPlayerInputMode(val labelEs: String) {
    VOICE("Voz"),
    SCORE_BOARD("Anotar / Tablero")
}

/**
 * Asignación de bando para partida enlazada de 2 celulares (`AUT-28B`).
 */
enum class LocalPlayerSide(val labelEs: String, val color: Color?) {
    BOTH("Ambos (local)", null),
    WHITE("Blancas", Color.WHITE),
    BLACK("Negras", Color.BLACK);

    fun opposite(): LocalPlayerSide = when (this) {
        WHITE -> BLACK
        BLACK -> WHITE
        BOTH -> BOTH
    }

    fun canMoveNow(sideToMove: Color): Boolean = color == null || color == sideToMove
}

enum class TwoPlayerMatchResult(val pgnValue: String, val labelEs: String) {
    ONGOING("*", "En curso"),
    WHITE_WIN("1-0", "1-0 Blancas"),
    BLACK_WIN("0-1", "0-1 Negras"),
    DRAW("1/2-1/2", "1/2-1/2 Tablas")
}

/**
 * Perfil breve de sensibilidad/ruido para dictado en mesa (`AUT-23-MESA-Y-ANALISIS`).
 */
enum class TableVoiceSensitivity(
    val labelEs: String,
    val descriptionEs: String,
    val minTokenLength: Int,
    val postTtsGuardMs: Long,
    val rejectSingleSyllableNoise: Boolean
) {
    QUIET(
        labelEs = "Silenciosa",
        descriptionEs = "Acepta dictados cortos y responde rápido.",
        minTokenLength = 2,
        postTtsGuardMs = 550L,
        rejectSingleSyllableNoise = false
    ),
    BALANCED(
        labelEs = "Mesa normal",
        descriptionEs = "Filtra ruidos breves manteniendo fluidez.",
        minTokenLength = 2,
        postTtsGuardMs = 750L,
        rejectSingleSyllableNoise = true
    ),
    NOISY(
        labelEs = "Ruidosa",
        descriptionEs = "Exige frases claras y mayor pausa anti-eco.",
        minTokenLength = 3,
        postTtsGuardMs = 1_100L,
        rejectSingleSyllableNoise = true
    );

    fun acceptsTranscript(raw: String): Boolean {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.length < minTokenLength) return false
        if (rejectSingleSyllableNoise && cleaned in NOISE_TOKENS) return false
        return true
    }

    companion object {
        private val NOISE_TOKENS = setOf("eh", "em", "ah", "mm", "mmm", "ok", "um", "uy", "si?", "no?", "hm")
        val QUICK_WHITE_PROFILES: List<String> = listOf("Blancas", "Jugador 1", "Local", "Alumno")
        val QUICK_BLACK_PROFILES: List<String> = listOf("Negras", "Jugador 2", "Visitante", "Entrenador")
        val QUICK_EVENT_PROFILES: List<String> = listOf("Partida 2 jugadores", "Amistosa en mesa", "Torneo local", "Clase práctica")
    }
}

data class TwoPlayerMoveEntry(
    val ply: Int,
    val moveNumber: Int,
    val color: Color,
    val san: String,
    val uci: String,
    val flaggedForReview: Boolean = false,
    val note: String = ""
)

data class TwoPlayerMatchState(
    val initialFen: String = ChessBoard.INITIAL_FEN,
    val moves: List<TwoPlayerMoveEntry> = emptyList(),
    val clockSwitchMode: ClockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE,
    val inputMode: TwoPlayerInputMode = TwoPlayerInputMode.SCORE_BOARD,
    val localSide: LocalPlayerSide = LocalPlayerSide.BOTH,
    val result: TwoPlayerMatchResult = TwoPlayerMatchResult.ONGOING,
    val whiteName: String = "Blancas",
    val blackName: String = "Negras",
    val eventName: String = "Partida 2 jugadores",
    val siteName: String = "Reyes del Ajedrez",
    val voiceSensitivity: TableVoiceSensitivity = TableVoiceSensitivity.BALANCED,
    val clockSoundEnabled: Boolean = true,
    val autoMicOnTurn: Boolean = true,
    val blindfoldEnabled: Boolean = false,
    val revealBoardOnGameOver: Boolean = true,
    val lastFeedback: String = "",
    val lastIsError: Boolean = false
) {
    val currentBoard: ChessBoard
        get() = boardAtPly(moves.size)

    fun boardAtPly(ply: Int): ChessBoard {
        val b = ChessBoard.fromFen(initialFen).getOrElse { ChessBoard.initial() }
        val limit = ply.coerceIn(0, moves.size)
        for (i in 0 until limit) {
            val m = moves[i]
            val mv = b.legalMoves().firstOrNull { it.toUci().equals(m.uci, ignoreCase = true) }
            if (mv != null) b.makeMove(mv)
        }
        return b
    }

    val flaggedMoveCount: Int get() = moves.count { it.flaggedForReview }
    val lastMove: Move?
        get() = lastMoveAtPly(moves.size)

    fun lastMoveAtPly(ply: Int): Move? {
        val limit = ply.coerceIn(0, moves.size)
        if (limit == 0) return null
        val target = moves[limit - 1]
        val before = boardAtPly(limit - 1)
        return before.legalMoves().firstOrNull { it.toUci().equals(target.uci, ignoreCase = true) }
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

    data class DisambiguationRequired(
        val candidates: List<Move>,
        val displayLabel: String
    ) : TwoPlayerApplyOutcome

    data class Illegal(
        val reason: String
    ) : TwoPlayerApplyOutcome
}

sealed interface TwoPlayerSquareTapOutcome {
    data class Selected(
        val square: Square,
        val legalTargets: Set<Square>
    ) : TwoPlayerSquareTapOutcome

    data object Deselected : TwoPlayerSquareTapOutcome

    data class MoveOutcome(
        val outcome: TwoPlayerApplyOutcome
    ) : TwoPlayerSquareTapOutcome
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

        // 1b. Intentar SAN compacto en español (Ce2, Af4, Tfe1, Dd3, Re2) si no coincidió en inglés
        val esSanCandidate = mapCompactSpanishSanToEnglish(cleaned)
        if (esSanCandidate != null) {
            val esSanRes = SanCodec.parseSan(board, esSanCandidate)
            if (esSanRes is MoveResolution.Resolved || esSanRes is MoveResolution.Ambiguous) return esSanRes
        }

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
     * Determina si debe reproducirse `chess_clock_click.wav` (`AUT-30`) al cambiar el reloj
     * en jugada local o remota (`applyRemoteMoveEvent`), evitando colisión con eco TTS.
     */
    fun shouldPlayClockClick(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        ttsActiveOrEchoBlocked: Boolean,
        clockSwitched: Boolean = true
    ): Boolean =
        clockSwitched &&
            state.clockSoundEnabled &&
            !clock.muted &&
            !ttsActiveOrEchoBlocked

    private fun mapCompactSpanishSanToEnglish(input: String): String? {
        if (input.length < 2) return null
        val mapped = when (input[0]) {
            'C' -> 'N'
            'A' -> 'B'
            'T' -> 'R'
            'D' -> 'Q'
            'R' -> 'K'
            else -> return null
        }
        val tail = input.substring(1)
        if (!tail.matches(Regex("^[a-h]?[1-8]?x?[a-h][1-8](=[CATDRNBRQ])?[+#]?$"))) return null
        return mapped + tail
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
                    TwoPlayerApplyOutcome.DisambiguationRequired(res.candidates, rawInput.trim())
                }
            }
            is MoveResolution.Resolved -> applyResolvedMove(state, clock, board, res.move, nowMs)
        }
    }

    /**
     * Flujo táctil origen → destino para el tablero digital de 2 jugadores (`AUT-26`).
     * Reutiliza la misma validación legal, reloj, coronación y `TwoPlayerApplyOutcome`.
     */
    fun handleSquareTap(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        selectedSquare: Square?,
        tappedSquare: Square,
        nowMs: Long
    ): TwoPlayerSquareTapOutcome {
        if (state.isFinished) {
            return TwoPlayerSquareTapOutcome.MoveOutcome(
                TwoPlayerApplyOutcome.Illegal("La partida ya finalizó (${state.result.pgnValue}).")
            )
        }
        val board = state.currentBoard
        if (!state.localSide.canMoveNow(board.sideToMove)) {
            val turnEs = if (board.sideToMove == Color.WHITE) "Blancas" else "Negras"
            return TwoPlayerSquareTapOutcome.MoveOutcome(
                TwoPlayerApplyOutcome.Illegal("Turno del par ($turnEs). Eres ${state.localSide.labelEs}.")
            )
        }
        // En modo a ciegas (Online/Offline), nunca exponer legalTargets ni filtrar piezas al primer toque
        if (state.blindfoldEnabled) {
            return when (val res = BlindfoldTapPolicy.handleTap(board, selectedSquare, tappedSquare, allowOneTapWhenNonStrict = false)) {
                is BlindfoldTapResolution.Selected -> TwoPlayerSquareTapOutcome.Selected(res.square, emptySet())
                BlindfoldTapResolution.Deselected -> TwoPlayerSquareTapOutcome.Deselected
                is BlindfoldTapResolution.LegalMove -> TwoPlayerSquareTapOutcome.MoveOutcome(
                    applyResolvedMove(state, clock, board, res.move, nowMs)
                )
                is BlindfoldTapResolution.PromotionRequired -> TwoPlayerSquareTapOutcome.MoveOutcome(
                    TwoPlayerApplyOutcome.PromotionRequired(res.moves, "${selectedSquare?.algebraic.orEmpty()}${tappedSquare.algebraic}")
                )
                is BlindfoldTapResolution.IllegalAttempt -> TwoPlayerSquareTapOutcome.MoveOutcome(
                    TwoPlayerApplyOutcome.Illegal(res.reasonEs)
                )
            }
        }
        val legalMoves = board.legalMoves()
        val tappedPiece = board.pieceAt(tappedSquare)

        if (selectedSquare == null) {
            if (tappedPiece != null && tappedPiece.color == board.sideToMove) {
                val targets = legalMoves.filter { it.from == tappedSquare }.map { it.to }.toSet()
                if (targets.isNotEmpty()) {
                    return TwoPlayerSquareTapOutcome.Selected(tappedSquare, targets)
                }
            }
            return TwoPlayerSquareTapOutcome.Deselected
        }

        if (tappedSquare == selectedSquare) {
            return TwoPlayerSquareTapOutcome.Deselected
        }

        val matching = legalMoves.filter { it.from == selectedSquare && it.to == tappedSquare }
        if (matching.size == 1) {
            return TwoPlayerSquareTapOutcome.MoveOutcome(
                applyResolvedMove(state, clock, board, matching.first(), nowMs)
            )
        }
        if (matching.size > 1) {
            return TwoPlayerSquareTapOutcome.MoveOutcome(
                TwoPlayerApplyOutcome.PromotionRequired(matching, "${selectedSquare.algebraic}${tappedSquare.algebraic}")
            )
        }

        // Si toca otra pieza propia con jugadas legales, cambia la selección limpiamente.
        if (tappedPiece != null && tappedPiece.color == board.sideToMove) {
            val targets = legalMoves.filter { it.from == tappedSquare }.map { it.to }.toSet()
            if (targets.isNotEmpty()) {
                return TwoPlayerSquareTapOutcome.Selected(tappedSquare, targets)
            }
        }
        return TwoPlayerSquareTapOutcome.Deselected
    }

    /**
     * Aplica una jugada válida recibida desde el celular par por LAN/Relay (`AUT-28B`),
     * sincronizando tablero, planilla y reloj sin alterar la política ni reenviar en bucle.
     */
    fun applyRemoteMoveEvent(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        moveUci: String,
        moveSan: String,
        remoteWhiteClockMs: Long,
        remoteBlackClockMs: Long,
        nowMs: Long
    ): TwoPlayerApplyOutcome {
        if (state.isFinished) {
            return TwoPlayerApplyOutcome.Illegal("La partida ya finalizó (${state.result.pgnValue}).")
        }
        val boardBefore = state.currentBoard
        val uciClean = moveUci.trim().lowercase(Locale.ROOT)
        val legal = (if (uciClean.isNotEmpty()) {
            boardBefore.legalMoves().firstOrNull { it.toUci().equals(uciClean, ignoreCase = true) }
        } else null) ?: run {
            when (val res = resolveMoveInput(boardBefore, moveSan, state.moveNumber)) {
                is MoveResolution.Resolved -> res.move
                else -> null
            }
        } ?: return TwoPlayerApplyOutcome.Illegal("Jugada remota ilegal: «${moveSan.ifBlank { moveUci }}».")

        val san = SanCodec.toSan(boardBefore, legal)
        val entry = TwoPlayerMoveEntry(
            ply = state.moves.size + 1,
            moveNumber = state.moveNumber,
            color = boardBefore.sideToMove,
            san = san,
            uci = legal.toUci()
        )
        val nextActiveSide = if (boardBefore.sideToMove == Color.WHITE) ClockSide.BLACK else ClockSide.WHITE
        val nextClock = clock.copy(
            whiteRemainingMs = remoteWhiteClockMs.coerceAtLeast(0L),
            blackRemainingMs = remoteBlackClockMs.coerceAtLeast(0L),
            whiteMoves = if (boardBefore.sideToMove == Color.WHITE) clock.whiteMoves + 1 else clock.whiteMoves,
            blackMoves = if (boardBefore.sideToMove == Color.BLACK) clock.blackMoves + 1 else clock.blackMoves,
            activeSide = nextActiveSide,
            phase = if (clock.phase == com.chessvoice.core.chess.ClockPhase.FLAGGED) clock.phase else com.chessvoice.core.chess.ClockPhase.RUNNING,
            lastTickAtMs = if (clock.phase == com.chessvoice.core.chess.ClockPhase.FLAGGED) null else nowMs
        )
        return TwoPlayerApplyOutcome.Applied(
            state = state.copy(
                moves = state.moves + entry,
                lastFeedback = "Par: ${entry.moveNumber}. ${if (entry.color == Color.BLACK) "... " else ""}$san",
                lastIsError = false
            ),
            clock = nextClock,
            clockSwitched = true,
            move = legal,
            san = san
        )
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
     * Reinicia la partida conservando nombres, evento, modo de reloj, sensibilidad y modo de entrada.
     */
    fun resetMatch(state: TwoPlayerMatchState): TwoPlayerMatchState =
        TwoPlayerMatchState(
            clockSwitchMode = state.clockSwitchMode,
            inputMode = state.inputMode,
            localSide = state.localSide,
            whiteName = state.whiteName,
            blackName = state.blackName,
            eventName = state.eventName,
            siteName = state.siteName,
            voiceSensitivity = state.voiceSensitivity,
            lastFeedback = "Nueva partida iniciada.",
            lastIsError = false
        )

    fun swapLocalSide(state: TwoPlayerMatchState): TwoPlayerMatchState {
        val nextSide = when (state.localSide) {
            LocalPlayerSide.WHITE -> LocalPlayerSide.BLACK
            LocalPlayerSide.BLACK -> LocalPlayerSide.WHITE
            LocalPlayerSide.BOTH -> LocalPlayerSide.WHITE
        }
        return state.copy(
            localSide = nextSide,
            lastFeedback = "Bando asignado: ${nextSide.labelEs}.",
            lastIsError = false
        )
    }

    /**
     * Cierra la partida por abandono (`AUT-31`). El bando opuesto gana.
     */
    fun resign(state: TwoPlayerMatchState, resigningSide: LocalPlayerSide): TwoPlayerMatchState {
        if (state.isFinished) return state
        val effectiveSide = when (resigningSide) {
            LocalPlayerSide.WHITE, LocalPlayerSide.BLACK -> resigningSide
            LocalPlayerSide.BOTH -> if (state.sideToMove == Color.WHITE) LocalPlayerSide.WHITE else LocalPlayerSide.BLACK
        }
        val res = if (effectiveSide == LocalPlayerSide.WHITE) {
            TwoPlayerMatchResult.BLACK_WIN
        } else {
            TwoPlayerMatchResult.WHITE_WIN
        }
        val whoEs = if (effectiveSide == LocalPlayerSide.WHITE) "Blancas" else "Negras"
        return state.copy(
            result = res,
            lastFeedback = "$whoEs abandonan · ${res.pgnValue}",
            lastIsError = false
        )
    }

    /**
     * Inicia una revancha (`AUT-31`) limpiando tablero/planilla/resultado e invirtiendo
     * Blancas ↔ Negras (y nombres) mientras conserva preferencias de mesa.
     */
    fun startRematchSwapColors(state: TwoPlayerMatchState): TwoPlayerMatchState =
        state.copy(
            initialFen = ChessBoard.INITIAL_FEN,
            moves = emptyList(),
            result = TwoPlayerMatchResult.ONGOING,
            localSide = state.localSide.opposite(),
            whiteName = state.blackName,
            blackName = state.whiteName,
            lastFeedback = "Revancha iniciada (colores invertidos: ${state.localSide.opposite().labelEs}).",
            lastIsError = false
        )

    /**
     * Determina si deben ocultarse las piezas en el tablero local de 2 jugadores (`AUT-32`):
     * - Si `blindfoldEnabled == false`, nunca oculta piezas.
     * - Al reproducir historial o al terminar con `revealBoardOnGameOver == true`, revela piezas y `lastMove`.
     */
    fun shouldHideBoardPieces(
        state: TwoPlayerMatchState,
        isReviewingHistory: Boolean = false
    ): Boolean = when {
        !state.blindfoldEnabled -> false
        isReviewingHistory -> false
        state.isFinished && state.revealBoardOnGameOver -> false
        else -> true
    }

    fun updateHeaders(
        state: TwoPlayerMatchState,
        whiteName: String = state.whiteName,
        blackName: String = state.blackName,
        eventName: String = state.eventName,
        siteName: String = state.siteName
    ): TwoPlayerMatchState = state.copy(
        whiteName = whiteName.trim().ifBlank { "Blancas" },
        blackName = blackName.trim().ifBlank { "Negras" },
        eventName = eventName.trim().ifBlank { "Partida 2 jugadores" },
        siteName = siteName.trim().ifBlank { "Reyes del Ajedrez" },
        lastFeedback = "Cabeceras PGN actualizadas.",
        lastIsError = false
    )

    fun toggleMoveFlag(state: TwoPlayerMatchState, ply: Int, note: String? = null): TwoPlayerMatchState {
        val idx = state.moves.indexOfFirst { it.ply == ply }
        if (idx < 0) return state
        val target = state.moves[idx]
        val nextFlag = !target.flaggedForReview
        val updated = state.moves.toMutableList()
        updated[idx] = target.copy(
            flaggedForReview = nextFlag,
            note = note?.trim() ?: target.note
        )
        return state.copy(
            moves = updated,
            lastFeedback = if (nextFlag) "Jugada #${target.ply} (${target.san}) marcada para revisar." else "Marca quitada de #${target.ply} (${target.san}).",
            lastIsError = false
        )
    }

    fun setMoveNote(state: TwoPlayerMatchState, ply: Int, note: String): TwoPlayerMatchState {
        val idx = state.moves.indexOfFirst { it.ply == ply }
        if (idx < 0) return state
        val target = state.moves[idx]
        val updated = state.moves.toMutableList()
        updated[idx] = target.copy(note = note.trim())
        return state.copy(moves = updated, lastFeedback = "Nota guardada en #${target.ply}.", lastIsError = false)
    }

    /**
     * Corrige una jugada intermedia (`ply` 1-indexed) **conservando todo el historial posterior**.
     * - Si alguna jugada posterior deja de ser legal, **no modifica ni trunca** el historial y devuelve `Illegal`.
     * - No altera el reloj (corrección administrativa de planilla).
     */
    fun replaceMoveAt(
        state: TwoPlayerMatchState,
        clock: ChessClockState,
        ply: Int,
        newRawInput: String,
        nowMs: Long
    ): TwoPlayerApplyOutcome {
        val idx = state.moves.indexOfFirst { it.ply == ply }
        if (idx < 0) return TwoPlayerApplyOutcome.Illegal("No existe la jugada #$ply en la planilla.")
        val target = state.moves[idx]
        val boardBefore = state.boardAtPly(idx)
        val res = resolveMoveInput(boardBefore, newRawInput, target.moveNumber)
        return when (res) {
            is MoveResolution.Invalid -> TwoPlayerApplyOutcome.Illegal("Jugada ilegal o no reconocida en #$ply: «${newRawInput.trim()}».")
            is MoveResolution.Ambiguous -> {
                val allSameOriginDest = res.candidates.size > 1 &&
                    res.candidates.all { it.from == res.candidates.first().from && it.to == res.candidates.first().to && it.promotion != null }
                if (allSameOriginDest) TwoPlayerApplyOutcome.PromotionRequired(res.candidates, newRawInput.trim())
                else TwoPlayerApplyOutcome.DisambiguationRequired(res.candidates, newRawInput.trim())
            }
            is MoveResolution.Resolved -> {
                val newSan = SanCodec.toSan(boardBefore, res.move)
                val replayBoard = boardBefore.copy()
                replayBoard.makeMove(res.move)

                val rebuiltSuffix = mutableListOf<TwoPlayerMoveEntry>()
                for (subIdx in (idx + 1) until state.moves.size) {
                    val sub = state.moves[subIdx]
                    val match = replayBoard.legalMoves().firstOrNull { it.toUci().equals(sub.uci, ignoreCase = true) }
                        ?: return TwoPlayerApplyOutcome.Illegal(
                            "Corregir #$ply a $newSan invalida la jugada posterior ${sub.moveNumber}. ${sub.san}; el historial se conservó intacto."
                        )
                    val refreshedSan = SanCodec.toSan(replayBoard, match)
                    replayBoard.makeMove(match)
                    rebuiltSuffix.add(sub.copy(san = refreshedSan, uci = match.toUci()))
                }

                val nextMoves = buildList {
                    addAll(state.moves.subList(0, idx))
                    add(target.copy(san = newSan, uci = res.move.toUci()))
                    addAll(rebuiltSuffix)
                }
                TwoPlayerApplyOutcome.Applied(
                    state = state.copy(
                        moves = nextMoves,
                        lastFeedback = "Jugada #$ply corregida a $newSan (${rebuiltSuffix.size} posteriores conservadas).",
                        lastIsError = false
                    ),
                    clock = clock,
                    clockSwitched = false,
                    move = res.move,
                    san = newSan
                )
            }
        }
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
        return replaceMoveAt(state, clock, state.moves.last().ply, newRawInput, nowMs)
    }

    fun closeWithResult(state: TwoPlayerMatchState, result: TwoPlayerMatchResult): TwoPlayerMatchState =
        state.copy(
            result = result,
            lastFeedback = "Partida cerrada: ${result.labelEs}",
            lastIsError = false
        )

    fun closeWithDrawAgreement(state: TwoPlayerMatchState): TwoPlayerMatchState =
        state.copy(
            result = TwoPlayerMatchResult.DRAW,
            lastFeedback = "Tablas acordadas (1/2-1/2).",
            lastIsError = false
        )

    fun resignSide(state: TwoPlayerMatchState, resigningColor: Color): TwoPlayerMatchState {
        val outcome = if (resigningColor == Color.WHITE) {
            TwoPlayerMatchResult.BLACK_WIN
        } else {
            TwoPlayerMatchResult.WHITE_WIN
        }
        val label = if (resigningColor == Color.WHITE) "Blancas" else "Negras"
        return state.copy(
            result = outcome,
            lastFeedback = "$label abandonaron (${outcome.pgnValue}).",
            lastIsError = false
        )
    }

    fun exportPgn(
        state: TwoPlayerMatchState,
        timeControlLabel: String,
        dateStr: String = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""[Event "${state.eventName.replace("\"", "'")}"]""")
        sb.appendLine("""[Site "${state.siteName.replace("\"", "'")}"]""")
        sb.appendLine("""[Date "$dateStr"]""")
        sb.appendLine("""[White "${state.whiteName.replace("\"", "'")}"]""")
        sb.appendLine("""[Black "${state.blackName.replace("\"", "'")}"]""")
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
