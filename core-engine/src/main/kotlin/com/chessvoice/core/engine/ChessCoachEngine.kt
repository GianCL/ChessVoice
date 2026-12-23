package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
import java.util.Locale

/**
 * Fase de la partida detectada de forma determinista desde la posición real del tablero.
 */
enum class GamePhase(val labelEs: String) {
    OPENING("Apertura"),
    MIDDLEGAME("Medio juego"),
    ENDGAME("Final")
}

/**
 * Motivo principal de un error o imprecisión detectado sobre el tablero real (AUT-CHESSVOICE-18).
 */
enum class ErrorMotif(
    val labelEs: String,
    val trainingTipEs: String,
    val suggestedOpeningKeyword: String
) {
    MISSED_MATE(
        labelEs = "Mate no visto",
        trainingTipEs = "Antes de mover, revisa todos los jaques forzados y las casillas de escape del rey rival.",
        suggestedOpeningKeyword = "Italiana"
    ),
    ALLOWED_MATE(
        labelEs = "Mate permitido",
        trainingTipEs = "Comprueba primero las amenazas de mate del rival y protege las casillas débiles alrededor de tu rey.",
        suggestedOpeningKeyword = "Londres"
    ),
    HANGING_PIECE(
        labelEs = "Pieza colgada o mal defendida",
        trainingTipEs = "Aplica la regla rápida: pieza movida, pieza defendida; evita dejar piezas sin protección.",
        suggestedOpeningKeyword = "Italiana"
    ),
    MISSED_CAPTURE(
        labelEs = "Captura táctica perdida",
        trainingTipEs = "En cada turno revisa capturas, jaques y amenazas antes de elegir una jugada tranquila.",
        suggestedOpeningKeyword = "Siciliana"
    ),
    KING_SAFETY(
        labelEs = "Seguridad del rey",
        trainingTipEs = "Enrócate temprano y evita abrir líneas delante de tu rey mientras haya damas en el tablero.",
        suggestedOpeningKeyword = "Londres"
    ),
    DEVELOPMENT_CENTER(
        labelEs = "Desarrollo y control del centro",
        trainingTipEs = "En apertura prioriza sacar caballos y alfiles, controlar el centro y evitar mover la misma pieza dos veces.",
        suggestedOpeningKeyword = "Ruy"
    ),
    ENDGAME_TECHNIQUE(
        labelEs = "Técnica de final",
        trainingTipEs = "En los finales activa tu rey hacia el centro y apoya tus peones pasados.",
        suggestedOpeningKeyword = "Queen"
    ),
    POSITIONAL_LOSS(
        labelEs = "Imprecisión posicional",
        trainingTipEs = "Busca mejorar la pieza menos activa y evitar debilidades permanentes en tu estructura de peones.",
        suggestedOpeningKeyword = "Caro"
    )
}

/**
 * Explicación determinista en español de un error real basada en `GameReviewAnalyzer` y el tablero.
 */
data class CoachErrorExplanation(
    val ply: Int,
    val moveNumber: Int,
    val isWhite: Boolean,
    val playedSan: String,
    val classification: MoveClassification,
    val phase: GamePhase,
    val motif: ErrorMotif,
    val headlineEs: String,
    val reasonEs: String,
    val bestMoveSan: String?,
    val bestMoveUci: String?,
    val comprehensionQuestionEs: String?,
    val voiceScriptEs: String,
    val isVerifiedLegalBestMove: Boolean
)

/**
 * Nivel progresivo de pista ofrecido por el Profesor durante la partida.
 */
enum class HintLevel(val step: Int, val labelEs: String) {
    LEVEL_1_CONCEPTUAL(1, "Idea"),
    LEVEL_2_PIECE_OR_SECTOR(2, "Pieza / Zona"),
    LEVEL_3_EXACT_MOVE(3, "Jugada exacta")
}

/**
 * Pista progresiva validada contra el tablero legal.
 */
data class ProgressiveHint(
    val level: HintLevel,
    val titleEs: String,
    val messageEs: String,
    val voiceScriptEs: String,
    val fromSquare: Square? = null,
    val toSquare: Square? = null,
    val san: String? = null,
    val uci: String? = null
)

/**
 * Recomendación personalizada de entrenamiento generada por el Profesor offline.
 */
data class CoachRecommendation(
    val overallAccuracy: Double?,
    val strengthEs: String,
    val weaknessEs: String,
    val focusTipEs: String,
    val recommendedDinoLevel: Int,
    val recommendedOpeningKeyword: String,
    val voiceSummaryEs: String
)

/**
 * Motor del Profesor de ajedrez con IA 100 % offline y coste $0 (AUT-CHESSVOICE-18).
 *
 * Garantías:
 * - Determinista y basado exclusivamente en reglas legales de `core-chess` + evaluaciones reales.
 * - Nunca inventa ni muestra variantes ilegales.
 * - Pistas progresivas estrictas: Niveles 1 y 2 no revelan la casilla exacta de destino ni SAN/UCI.
 */
object ChessCoachEngine {

    /**
     * Detecta la fase actual de la partida a partir del material real y el número de jugada.
     */
    fun detectGamePhase(board: ChessBoard, moveNumber: Int = board.fullMoveNumber): GamePhase {
        var nonPawnKingWhite = 0
        var nonPawnKingBlack = 0
        var queensCount = 0
        var developedMinors = 0

        for (i in 0..63) {
            val p = board.pieceAt(i) ?: continue
            when (p.type) {
                PieceType.QUEEN -> {
                    queensCount++
                    if (p.color == Color.WHITE) nonPawnKingWhite += 900 else nonPawnKingBlack += 900
                }
                PieceType.ROOK -> if (p.color == Color.WHITE) nonPawnKingWhite += 500 else nonPawnKingBlack += 500
                PieceType.BISHOP -> {
                    if (p.color == Color.WHITE) nonPawnKingWhite += 330 else nonPawnKingBlack += 330
                    if ((p.color == Color.WHITE && i != 2 && i != 5) || (p.color == Color.BLACK && i != 58 && i != 61)) {
                        developedMinors++
                    }
                }
                PieceType.KNIGHT -> {
                    if (p.color == Color.WHITE) nonPawnKingWhite += 320 else nonPawnKingBlack += 320
                    if ((p.color == Color.WHITE && i != 1 && i != 6) || (p.color == Color.BLACK && i != 57 && i != 62)) {
                        developedMinors++
                    }
                }
                else -> {}
            }
        }

        if (queensCount == 0 && nonPawnKingWhite <= 1300 && nonPawnKingBlack <= 1300) {
            return GamePhase.ENDGAME
        }
        if (nonPawnKingWhite <= 900 && nonPawnKingBlack <= 900) {
            return GamePhase.ENDGAME
        }
        if (moveNumber <= 10 && developedMinors <= 6 && queensCount >= 2) {
            return GamePhase.OPENING
        }
        return GamePhase.MIDDLEGAME
    }

    /**
     * Genera una explicación determinista en español para cualquier semijugada analizada.
     * Valida estrictamente que `bestMove` sea legal en `boardBefore`.
     */
    fun explainMoveError(
        boardBefore: ChessBoard,
        playedMove: Move,
        entry: MoveReviewEntry
    ): CoachErrorExplanation {
        val legalBefore = boardBefore.legalMoves()
        val moverColor = boardBefore.sideToMove
        val opponentColor = moverColor.opposite
        val phase = detectGamePhase(boardBefore, entry.moveNumber)
        val playedPiece = boardBefore.pieceAt(playedMove.from)
        val playedSan = entry.san.ifBlank { SanCodec.toSan(boardBefore, playedMove) }

        val verifiedBestMove = entry.bestMoveUci?.let { uci ->
            legalBefore.firstOrNull { it.toUci().equals(uci, ignoreCase = true) }
        }
        val bestSan = if (verifiedBestMove != null) SanCodec.toSan(boardBefore, verifiedBestMove) else null
        val bestUci = verifiedBestMove?.toUci()

        val sign = if (moverColor == Color.WHITE) 1 else -1
        val mateBeforeMover = entry.mateBeforeWhite?.let { it * sign }
        val mateAfterMover = entry.mateAfterWhite?.let { it * sign }

        val afterPlayed = boardBefore.copy()
        val playedOk = afterPlayed.makeMove(playedMove)
        val hangingPieceInfo = if (playedOk && playedPiece != null) {
            findMostValuableHangingPiece(afterPlayed, moverColor)
        } else null
        val movedPieceIsHanging = if (playedOk && playedPiece != null && playedPiece.type != PieceType.PAWN && playedPiece.type != PieceType.KING) {
            isPieceHanging(afterPlayed, playedMove.to, opponentColor, moverColor, pieceValueCp(playedPiece.type))
        } else false

        val bestCapturesPiece = verifiedBestMove?.let { best ->
            if (best.isEnPassant) PieceType.PAWN else boardBefore.pieceAt(best.to)?.type
        }
        val bestGivesCheck = verifiedBestMove?.let { best ->
            val testBoard = boardBefore.copy()
            testBoard.makeMove(best) && testBoard.inCheck(opponentColor)
        } ?: false
        val bestCastles = verifiedBestMove?.let { it.isCastleKingSide || it.isCastleQueenSide } ?: false
        val bestDevelopsMinor = verifiedBestMove?.let { best ->
            val p = boardBefore.pieceAt(best.from) ?: return@let false
            (p.type == PieceType.KNIGHT || p.type == PieceType.BISHOP) && isStartingMinorSquare(best.from, moverColor)
        } ?: false

        val motif = when {
            mateBeforeMover != null && mateBeforeMover > 0 && (mateAfterMover == null || mateAfterMover <= 0) ->
                ErrorMotif.MISSED_MATE
            mateAfterMover != null && mateAfterMover < 0 && (mateBeforeMover == null || mateBeforeMover >= 0) ->
                ErrorMotif.ALLOWED_MATE
            movedPieceIsHanging || hangingPieceInfo != null ->
                ErrorMotif.HANGING_PIECE
            bestCapturesPiece != null && pieceValueCp(bestCapturesPiece) >= 300 ->
                ErrorMotif.MISSED_CAPTURE
            bestCastles || (playedPiece?.type == PieceType.PAWN && isKingShieldSquare(playedMove.from, moverColor) && phase != GamePhase.ENDGAME) ->
                ErrorMotif.KING_SAFETY
            phase == GamePhase.OPENING && (bestDevelopsMinor || (playedPiece?.type == PieceType.QUEEN && entry.moveNumber <= 6)) ->
                ErrorMotif.DEVELOPMENT_CENTER
            phase == GamePhase.ENDGAME ->
                ErrorMotif.ENDGAME_TECHNIQUE
            else ->
                ErrorMotif.POSITIONAL_LOSS
        }

        val lossFormatted = String.format(Locale.US, "%.0f", entry.winProbLoss)
        val bestPieceName = verifiedBestMove?.let { boardBefore.pieceAt(it.from)?.type?.let(::pieceNameEs) }
        val headline = "${entry.classification.labelEs}: ${motif.labelEs}"

        val reason = when (motif) {
            ErrorMotif.MISSED_MATE -> {
                val mateNum = mateBeforeMover ?: 1
                if (bestSan != null) {
                    "Tenías mate forzado en $mateNum jugada${if (mateNum == 1) "" else "s"} con $bestSan, pero $playedSan dejó escapar el remate."
                } else {
                    "Existía un mate forzado disponible en esta posición que $playedSan dejó escapar."
                }
            }
            ErrorMotif.ALLOWED_MATE -> {
                val mateNum = -(mateAfterMover ?: -1)
                val fix = bestSan?.let { " Con $it evitabas el peligro." } ?: ""
                "Después de $playedSan, el rival tiene mate forzado en $mateNum jugada${if (mateNum == 1) "" else "s"}.$fix"
            }
            ErrorMotif.HANGING_PIECE -> {
                val targetDesc = if (movedPieceIsHanging && playedPiece != null) {
                    "tu ${pieceNameEs(playedPiece.type)} en ${playedMove.to.algebraic}"
                } else if (hangingPieceInfo != null) {
                    "tu ${pieceNameEs(hangingPieceInfo.second.type)} en ${hangingPieceInfo.first.algebraic}"
                } else {
                    "una de tus piezas"
                }
                val fix = bestSan?.let { " Era mejor $it." } ?: ""
                "$playedSan dejó expuesta $targetDesc (caída aprox. de $lossFormatted puntos de expectativa).$fix"
            }
            ErrorMotif.MISSED_CAPTURE -> {
                val capName = bestCapturesPiece?.let(::pieceNameEs) ?: "material"
                if (bestSan != null) {
                    "Con $bestSan podías capturar $capName y mejorar claramente tu posición."
                } else {
                    "Había una captura táctica favorable que se pasó por alto."
                }
            }
            ErrorMotif.KING_SAFETY -> {
                when {
                    bestCastles && bestSan != null ->
                        "Conviene asegurar primero el rey con $bestSan antes de iniciar otras maniobras."
                    bestSan != null ->
                        "$playedSan debilita la protección de tu rey. Con $bestSan mantenías una posición más segura."
                    else ->
                        "$playedSan deja tu rey más expuesto a ataques rivales."
                }
            }
            ErrorMotif.DEVELOPMENT_CENTER -> {
                when {
                    bestDevelopsMinor && bestSan != null && bestPieceName != null ->
                        "En apertura conviene desarrollar piezas menores. $bestSan activaba tu $bestPieceName y mejoraba el control del centro."
                    bestSan != null ->
                        "$playedSan retrasa tu desarrollo en la apertura. Mejor era $bestSan."
                    else ->
                        "$playedSan cede tiempo valioso de desarrollo en la apertura."
                }
            }
            ErrorMotif.ENDGAME_TECHNIQUE -> {
                if (bestSan != null) {
                    "En el final cada tiempo cuenta. $bestSan mantenía mejor actividad o control de los peones que $playedSan."
                } else {
                    "$playedSan pierde precisión técnica en el final."
                }
            }
            ErrorMotif.POSITIONAL_LOSS -> {
                val extra = if (bestGivesCheck && bestSan != null) {
                    " Con $bestSan además dabas jaque tomando la iniciativa."
                } else if (bestSan != null) {
                    " La mejor opción era $bestSan para conservar actividad y solidez."
                } else {
                    ""
                }
                "$playedSan cede iniciativa en ${phase.labelEs.lowercase()} (caída aprox. de $lossFormatted puntos).$extra"
            }
        }

        val question = when (motif) {
            ErrorMotif.MISSED_MATE -> "Antes de jugar $playedSan, ¿revisaste qué jaques dejaban sin escape al rey rival?"
            ErrorMotif.ALLOWED_MATE -> "¿Qué casilla crítica alrededor de tu rey quedó sin defensa tras $playedSan?"
            ErrorMotif.HANGING_PIECE -> {
                val sq = if (movedPieceIsHanging) playedMove.to.algebraic else hangingPieceInfo?.first?.algebraic ?: "tu campo"
                "¿Qué pieza rival está atacando ahora $sq y quién la defiende?"
            }
            ErrorMotif.MISSED_CAPTURE -> "¿Qué pieza rival quedó indefensa o mal protegida antes de tu jugada?"
            ErrorMotif.KING_SAFETY -> "¿Cómo podías resguardar mejor tu rey antes de abrir el juego?"
            ErrorMotif.DEVELOPMENT_CENTER -> "¿Qué pieza menor seguía sin salir de su casilla inicial?"
            ErrorMotif.ENDGAME_TECHNIQUE -> "¿Tu rey o un peón pasado podían activarse más rápido en este final?"
            ErrorMotif.POSITIONAL_LOSS -> "¿Cuál de tus piezas tenía mejor futuro si jugabas ${bestSan ?: "más activo"}?"
        }

        val voiceScript = buildString {
            append("${entry.classification.labelEs}. ${motif.labelEs}. ")
            append(reason)
        }

        return CoachErrorExplanation(
            ply = entry.ply,
            moveNumber = entry.moveNumber,
            isWhite = entry.isWhite,
            playedSan = playedSan,
            classification = entry.classification,
            phase = phase,
            motif = motif,
            headlineEs = headline,
            reasonEs = reason,
            bestMoveSan = bestSan,
            bestMoveUci = bestUci,
            comprehensionQuestionEs = question,
            voiceScriptEs = voiceScript,
            isVerifiedLegalBestMove = verifiedBestMove != null
        )
    }

    /**
     * Genera una pista progresiva de 3 niveles validando que `bestMove` sea legal.
     * - Nivel 1 (`LEVEL_1_CONCEPTUAL`): idea general sin revelar pieza ni casilla destino.
     * - Nivel 2 (`LEVEL_2_PIECE_OR_SECTOR`): pieza y sector del tablero sin revelar casilla exacta ni SAN/UCI.
     * - Nivel 3 (`LEVEL_3_EXACT_MOVE`): casillas `from`/`to`, `SAN`, `UCI` y explicación breve.
     */
    fun generateProgressiveHint(
        board: ChessBoard,
        bestMove: Move,
        level: HintLevel
    ): ProgressiveHint {
        val legal = board.legalMoves().firstOrNull { it == bestMove }
            ?: throw IllegalArgumentException("La jugada de pista ${bestMove.toUci()} no es legal en ${board.toFen()}")
        val piece = board.pieceAt(legal.from)
            ?: throw IllegalStateException("No hay pieza en ${legal.from.algebraic}")
        val moverColor = board.sideToMove
        val opponentColor = moverColor.opposite
        val isCapture = legal.isEnPassant || board.pieceAt(legal.to) != null
        val isCastle = legal.isCastleKingSide || legal.isCastleQueenSide
        val isPromotion = legal.promotion != null
        val testAfter = board.copy()
        val givesCheck = testAfter.makeMove(legal) && testAfter.inCheck(opponentColor)
        val phase = detectGamePhase(board, board.fullMoveNumber)
        val san = SanCodec.toSan(board, legal)

        return when (level) {
            HintLevel.LEVEL_1_CONCEPTUAL -> {
                val idea = when {
                    givesCheck -> "Busca una jugada forzada que ponga en jaque al rey rival."
                    isCastle -> "Es un buen momento para proteger tu rey y conectar tus torres."
                    isPromotion -> "Tienes una oportunidad decisiva avanzando hacia la coronación."
                    isCapture -> "Observa las piezas rivales que pueden estar mal defendidas o expuestas."
                    phase == GamePhase.OPENING -> "Prioriza desarrollar una pieza hacia el centro y mejorar tu actividad."
                    phase == GamePhase.ENDGAME -> "Busca activar tu rey o empujar tu peón más peligroso."
                    else -> "Busca mejorar tu pieza menos activa o crear una amenaza concreta."
                }
                ProgressiveHint(
                    level = level,
                    titleEs = "Pista 1/3 · Idea",
                    messageEs = idea,
                    voiceScriptEs = "Pista uno de tres. $idea"
                )
            }
            HintLevel.LEVEL_2_PIECE_OR_SECTOR -> {
                val pieceEs = pieceNameEs(piece.type)
                val sector = sectorLabelEs(legal.to)
                val msg = when {
                    isCastle -> "Mira tu rey y las torres: el enroque hacia el $sector resguarda tu posición."
                    isCapture -> "Observa tu $pieceEs: tiene una captura interesante en el $sector."
                    givesCheck -> "Revisa los jaques disponibles con tu $pieceEs hacia el $sector."
                    else -> "Fíjate en tu $pieceEs y en cómo puede influir en el $sector."
                }
                ProgressiveHint(
                    level = level,
                    titleEs = "Pista 2/3 · Pieza y zona",
                    messageEs = msg,
                    voiceScriptEs = "Pista dos de tres. $msg"
                )
            }
            HintLevel.LEVEL_3_EXACT_MOVE -> {
                val actionDesc = when {
                    isCastle -> if (legal.isCastleKingSide) "para asegurar el rey con enroque corto" else "para asegurar el rey con enroque largo"
                    isPromotion -> "para coronar tu peón"
                    givesCheck && isCapture -> "capturando con jaque"
                    givesCheck -> "dando jaque y tomando la iniciativa"
                    isCapture -> "capturando una pieza clave"
                    else -> "mejorando la actividad de tu ${pieceNameEs(piece.type)}"
                }
                val msg = "Juega $san ($actionDesc)."
                ProgressiveHint(
                    level = level,
                    titleEs = "Pista 3/3 · Jugada exacta",
                    messageEs = msg,
                    voiceScriptEs = "Pista tres de tres. Juega $san, $actionDesc.",
                    fromSquare = legal.from,
                    toSquare = legal.to,
                    san = san,
                    uci = legal.toUci()
                )
            }
        }
    }

    /**
     * Genera un plan de entrenamiento offline en función de las estadísticas acumuladas del jugador.
     */
    fun buildRecommendation(
        overallAccuracy: Double?,
        openingAccuracy: Double?,
        middlegameAccuracy: Double?,
        endgameAccuracy: Double?,
        topWeaknessMotifName: String?,
        currentEstimatedElo: Int?
    ): CoachRecommendation {
        val baseElo = currentEstimatedElo ?: when {
            overallAccuracy == null -> 850
            overallAccuracy >= 90.0 -> 2000
            overallAccuracy >= 80.0 -> 1500
            overallAccuracy >= 70.0 -> 1150
            overallAccuracy >= 60.0 -> 850
            else -> 600
        }
        val targetDino = DifficultyLevels30.closestForElo(baseElo)

        val phases = listOfNotNull(
            openingAccuracy?.let { GamePhase.OPENING to it },
            middlegameAccuracy?.let { GamePhase.MIDDLEGAME to it },
            endgameAccuracy?.let { GamePhase.ENDGAME to it }
        )
        val weakestPhase = phases.minByOrNull { it.second }
        val strongestPhase = phases.maxByOrNull { it.second }

        val topMotif = topWeaknessMotifName?.let { name ->
            ErrorMotif.entries.firstOrNull { it.name == name }
        }

        val strengthEs = when {
            strongestPhase != null && strongestPhase.second >= 75.0 ->
                "${strongestPhase.first.labelEs} (${String.format(Locale.US, "%.0f%%", strongestPhase.second)})"
            overallAccuracy != null ->
                "Precisión global ${String.format(Locale.US, "%.0f%%", overallAccuracy)}"
            else ->
                "Analiza tu primera partida para medir tus fortalezas"
        }

        val weaknessEs = when {
            topMotif != null -> topMotif.labelEs
            weakestPhase != null -> "${weakestPhase.first.labelEs} (${String.format(Locale.US, "%.0f%%", weakestPhase.second)})"
            else -> "Sin debilidades registradas todavía"
        }

        val focusTipEs = when {
            topMotif != null -> topMotif.trainingTipEs
            weakestPhase?.first == GamePhase.OPENING ->
                "Repasa un repertorio básico de apertura para salir con tus piezas desarrolladas."
            weakestPhase?.first == GamePhase.ENDGAME ->
                "Practica finales sencillos activando el rey y calculando coronaciones."
            weakestPhase?.first == GamePhase.MIDDLEGAME ->
                "Antes de mover, haz una revisión rápida de jaques, capturas y amenazas."
            else ->
                "Termina una partida y pulsa «Analizar partida» para que el Profesor cree tu diagnóstico."
        }

        val openingKeyword = topMotif?.suggestedOpeningKeyword ?: when (weakestPhase?.first) {
            GamePhase.OPENING -> "Italiana"
            GamePhase.MIDDLEGAME -> "Londres"
            GamePhase.ENDGAME -> "Caro"
            null -> "Italiana"
        }

        val voiceSummary = buildString {
            append("Diagnóstico del profesor. ")
            if (overallAccuracy != null) {
                append("Precisión media: ${String.format(Locale.US, "%.0f", overallAccuracy)} por ciento. ")
            }
            append("Enfoque principal: $weaknessEs. ")
            append(focusTipEs)
            append(" Próximo rival sugerido: ${targetDino.avatarName}, nivel ${targetDino.level}.")
        }

        return CoachRecommendation(
            overallAccuracy = overallAccuracy,
            strengthEs = strengthEs,
            weaknessEs = weaknessEs,
            focusTipEs = focusTipEs,
            recommendedDinoLevel = targetDino.level,
            recommendedOpeningKeyword = openingKeyword,
            voiceSummaryEs = voiceSummary
        )
    }

    private fun findMostValuableHangingPiece(
        boardAfter: ChessBoard,
        ownerColor: Color
    ): Pair<Square, com.chessvoice.core.chess.Piece>? {
        val opp = ownerColor.opposite
        var bestSq: Square? = null
        var bestPiece: com.chessvoice.core.chess.Piece? = null
        var bestVal = 0
        for (i in 0..63) {
            val p = boardAfter.pieceAt(i) ?: continue
            if (p.color != ownerColor || p.type == PieceType.PAWN || p.type == PieceType.KING) continue
            val valCp = pieceValueCp(p.type)
            val sq = Square(i)
            if (isPieceHanging(boardAfter, sq, opp, ownerColor, valCp) && valCp > bestVal) {
                bestVal = valCp
                bestSq = sq
                bestPiece = p
            }
        }
        return if (bestSq != null && bestPiece != null) bestSq to bestPiece else null
    }

    private fun isPieceHanging(
        board: ChessBoard,
        sq: Square,
        attackerColor: Color,
        defenderColor: Color,
        pieceValCp: Int
    ): Boolean {
        if (!board.isSquareAttackedBy(sq.index, attackerColor)) return false
        val defended = board.isSquareAttackedBy(sq.index, defenderColor)
        if (!defended) return true
        // Si está defendida, comprobar si la ataca un peón siendo pieza mayor/menor
        return pieceValCp >= 300 && isAttackedByPawn(board, sq, attackerColor)
    }

    private fun isAttackedByPawn(board: ChessBoard, target: Square, attackerColor: Color): Boolean {
        val pawnRank = if (attackerColor == Color.WHITE) target.rank - 1 else target.rank + 1
        if (pawnRank !in 0..7) return false
        for (df in intArrayOf(-1, 1)) {
            val f = target.file + df
            if (f in 0..7) {
                val p = board.pieceAt(Square.of(f, pawnRank))
                if (p != null && p.color == attackerColor && p.type == PieceType.PAWN) return true
            }
        }
        return false
    }

    private fun isStartingMinorSquare(sq: Square, color: Color): Boolean {
        return if (color == Color.WHITE) {
            sq.rank == 0 && sq.file in setOf(1, 2, 5, 6)
        } else {
            sq.rank == 7 && sq.file in setOf(1, 2, 5, 6)
        }
    }

    private fun isKingShieldSquare(sq: Square, color: Color): Boolean {
        return if (color == Color.WHITE) {
            sq.rank == 1 && sq.file in setOf(5, 6, 7)
        } else {
            sq.rank == 6 && sq.file in setOf(5, 6, 7)
        }
    }

    private fun sectorLabelEs(sq: Square): String = when (sq.file) {
        0, 1, 2 -> "flanco de dama"
        3, 4 -> "centro"
        else -> "flanco de rey"
    }

    private fun pieceNameEs(type: PieceType): String = when (type) {
        PieceType.PAWN -> "peón"
        PieceType.KNIGHT -> "caballo"
        PieceType.BISHOP -> "alfil"
        PieceType.ROOK -> "torre"
        PieceType.QUEEN -> "dama"
        PieceType.KING -> "rey"
    }

    private fun pieceValueCp(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 10_000
    }
}
