package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square

/**
 * Resolutor inteligente de lenguaje natural ajedrecístico y notación algebraica abreviada
 * hablada en español latinoamericano (AUT-CHESSVOICE-12G).
 *
 * Opera EXCLUSIVAMENTE contra `board.legalMoves()`:
 * - Nunca elige una jugada arbitrariamente si hay >1 coincidencia legal.
 * - Nunca usa evaluación de Stockfish para adivinar la intención del usuario.
 * - Nunca sustituye una captura explícita ilegal por otra jugada legal diferente.
 */
object NaturalChessIntentResolver {

    val CAPTURE_VERBS = setOf(
        "por", "equis", "x",
        "come", "comer", "como", "comio", "comiendo",
        "captura", "capturar", "capturo", "capturaen",
        "toma", "tomar", "tomo",
        "mata", "matar", "mato"
    )

    private val FILE_MAP = mapOf(
        "a" to 0, "ah" to 0, "ha" to 0,
        "b" to 1, "be" to 1, "ve" to 1, "v" to 1, "uve" to 1,
        "c" to 2, "ce" to 2, "se" to 2, "ze" to 2,
        "d" to 3, "de" to 3,
        "e" to 4, "eh" to 4, "he" to 4,
        "f" to 5, "efe" to 5,
        "g" to 6, "ge" to 6, "je" to 6,
        "h" to 7, "hache" to 7, "ache" to 7, "hacha" to 7, "che" to 7
    )

    private val RANK_MAP = mapOf(
        "1" to 0, "uno" to 0, "una" to 0,
        "2" to 1, "dos" to 1,
        "3" to 2, "tres" to 2,
        "4" to 3, "cuatro" to 3,
        "5" to 4, "cinco" to 4,
        "6" to 5, "seis" to 5,
        "7" to 6, "siete" to 6,
        "8" to 7, "ocho" to 7
    )

    private val PIECE_MAP = mapOf(
        "peon" to PieceType.PAWN,
        "peones" to PieceType.PAWN,
        "caballo" to PieceType.KNIGHT,
        "alfil" to PieceType.BISHOP,
        "torre" to PieceType.ROOK,
        "dama" to PieceType.QUEEN,
        "reina" to PieceType.QUEEN,
        "reyna" to PieceType.QUEEN,
        "rey" to PieceType.KING
    )

    private val PROMO_KEYWORDS = setOf(
        "corona", "coronar", "coronacion", "promociona", "promocionar", "promocion",
        "promueve", "promover", "convierte", "convertir", "igual", "pide", "para"
    )

    private val NOISE_WORDS = setOf(
        "el", "la", "los", "las", "un", "una", "mi", "su", "tu",
        "al", "a", "en", "de", "del", "le", "se", "me", "que",
        "mueve", "mover", "muevo", "juega", "jugar", "juego",
        "haz", "hacer", "hago", "quiero", "casilla", "columna", "fila",
        "larga", "grande", "corta", "chica", "jaque", "mate", "alpaso"
    )

    /**
     * Intenta resolver:
     * 1. Enroque genérico ("enroque", "enrocar") y formas cortas ("corto", "largo") contra enroques legales.
     * 2. Capturas en orden invertido ("come la torre con el alfil", "con el alfil come la torre").
     * 3. Notación algebraica abreviada hablada ("e por de cinco", "e equis de cinco", "exd5",
     *    "be por ce cuatro", "hache por ge cinco", "e por de ocho dama", "e por de").
     * 4. Expresiones naturales pieza-por-pieza y capturas elípticas ("peón por peón",
     *    "caballo por peón", "alfil captura caballo", "dama por torre",
     *    "por de cinco", "por torre", "por peón").
     *
     * Devuelve `null` si la frase no corresponde a ninguno de estos patrones para que el
     * parser general (`SpanishChessVoiceParser`) continúe normalmente.
     */
    fun tryResolve(
        board: ChessBoard,
        rawSpoken: String,
        normMerged: String,
        moveNumber: Int,
        allowPhoneticPrompts: Boolean
    ): VoiceUtteranceOutcome? {
        val rawTokens = tokenizeCompactAlgebraic(normMerged)
        if (rawTokens.isEmpty()) return null

        // 1) Enroque genérico ("enroque", "enrocar") y expresiones elípticas ("corto", "largo")
        tryResolveBareCastling(board, rawTokens, moveNumber)?.let { return it }

        // Detectar presencia de verbo de captura
        val hasCaptureVerb = rawTokens.any { it in CAPTURE_VERBS }
        if (!hasCaptureVerb) return null

        // 2) Sondas fonéticas en capturas abreviadas ("a ce por de cinco", "ese por de cinco", "e por ese cuatro")
        if (allowPhoneticPrompts) {
            tryResolvePhoneticCaptureConfusion(board, rawSpoken, rawTokens)?.let { return it }
        }

        // 3) Orden invertido con "con" ("come la torre con el alfil" / "con el alfil come la torre")
        if ("con" in rawTokens) {
            tryResolveInstrumentClauseCapture(board, rawTokens, moveNumber)?.let { return it }
        }

        // 4) Notación algebraica abreviada de captura de peón SIN decir "peón"
        //    ("e por de cinco", "e equis de cinco", "be por ce cuatro", "e por de ocho dama", "e por de")
        tryResolveAbbreviatedPawnCapture(board, rawTokens, moveNumber)?.let { return it }

        // 5) Expresiones naturales con pieza atacante y/o víctima
        //    ("peón por peón", "caballo por peón", "alfil captura caballo", "dama por torre",
        //     "peón por peón en de cinco", "caballo be por peón", "alfil captura en ce cuatro")
        tryResolvePieceOrVictimCapture(board, rawTokens, moveNumber)?.let { return it }

        // 6) Capturas elípticas contextuales SIN pieza atacante ni columna de origen
        //    ("por de cinco", "equis de cinco", "come en ce cuatro", "captura en de cinco")
        tryResolveEllipticalTargetCapture(board, rawTokens, moveNumber)?.let { return it }

        return null
    }

    /**
     * AUT-CHESSVOICE-12J: Verifica si la hipótesis principal del N-best de Vosk corresponde
     * a una única jugada legal con certeza muy alta (`>= 0.92f`) y sin un competidor real cercano,
     * evitando que un historial/preferencia previa degrade expresiones inequívocas como «de cuatro» = 1.00,
     * preservando a la vez el test AUT-12D de seguridad no-global cuando hay confianza intermedia (0.90f).
     */
    fun isHighConfidenceUniqueMatch(
        topConfidence: Float,
        aggregatedMassByMove: Map<Move, Float>,
        primaryMove: Move,
        minTopConfidence: Float = 0.92f,
        minLeadGap: Float = 0.16f
    ): Boolean {
        if (topConfidence < minTopConfidence) return false
        val primaryMass = aggregatedMassByMove[primaryMove] ?: topConfidence
        val bestRivalMass = aggregatedMassByMove.entries
            .filter { it.key != primaryMove }
            .maxOfOrNull { it.value } ?: 0f
        return (primaryMass - bestRivalMass) >= minLeadGap
    }

    /**
     * AUT-CHESSVOICE-12K: Detecta si la expresión normalizada corresponde a un patrón parcial
     * `<pieza> <columna>` (sin fila, p. ej. «alfil ce», «caballo efe»), que exige evidencia acústica
     * reforzada (`>= 0.72f`) en `DIRECT_MODE`.
     */
    fun isPartialPieceFileQuery(normMerged: String): Boolean {
        val tokens = tokenizeCompactAlgebraic(normMerged).filterNot { it in NOISE_WORDS }
        return tokens.size == 2 && tokens[0] in PIECE_MAP && tokens[1] in FILE_MAP
    }

    /**
     * AUT-CHESSVOICE-12K: Inferencia contextual 100 % determinista por restricciones legales
     * (SIN LLM y SIN Stockfish) cuando Vosk pierde una letra o sílaba:
     * - `<pieza> <fila>` (ej. «alfil tres», «caballo tres», «dama cinco», «torre cuatro», «peón cuatro»).
     * - `<pieza> <columna>` (ej. «alfil ce», «caballo efe»).
     *
     * Reglas de seguridad:
     * - Nunca acepta una palabra suelta sin pieza (ej. «tres», «cuatro», «efe» -> null).
     * - 1 jugada legal compatible -> `Resolved`.
     * - 2+ jugadas legales compatibles -> `Ambiguous` (pide aclaración breve).
     * - 0 jugadas legales compatibles -> `Invalid` (explicación en español).
     */
    fun tryResolveConstrainedPartialMove(
        board: ChessBoard,
        normMerged: String,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val tokens = tokenizeCompactAlgebraic(normMerged).filterNot { it in NOISE_WORDS }
        if (tokens.size != 2) return null
        val pieceType = PIECE_MAP[tokens[0]] ?: return null
        val second = tokens[1]

        // Caso A: <pieza> <fila> (ej. "alfil tres", "caballo tres", "dama cinco")
        val targetRank = RANK_MAP[second]
        if (targetRank != null) {
            val matches = board.legalMoves().filter { move ->
                board.pieceAt(move.from)?.type == pieceType && move.to.rank == targetRank
            }
            val pieceWord = SpanishChessGrammar.pieceWord(pieceType)
            return when (matches.size) {
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(matches.first()))
                in 2..16 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(matches))
                else -> VoiceUtteranceOutcome.MoveAttempt(
                    MoveResolution.Invalid,
                    "Jugada $moveNumber: no hay jugada legal de $pieceWord hacia la fila ${targetRank + 1}."
                )
            }
        }

        // Caso B: <pieza> <columna> (ej. "alfil ce", "caballo efe")
        val targetFile = FILE_MAP[second]
        if (targetFile != null) {
            val matches = board.legalMoves().filter { move ->
                board.pieceAt(move.from)?.type == pieceType && move.to.file == targetFile
            }
            val pieceWord = SpanishChessGrammar.pieceWord(pieceType)
            val fileWord = SpanishChessGrammar.fileWord(targetFile)
            return when (matches.size) {
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(matches.first()))
                in 2..16 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(matches))
                else -> VoiceUtteranceOutcome.MoveAttempt(
                    MoveResolution.Invalid,
                    "Jugada $moveNumber: no hay jugada legal de $pieceWord hacia la columna $fileWord."
                )
            }
        }

        return null
    }

    /**
     * AUT-CHESSVOICE-12L: Resuelve coronaciones naturales sin casilla explícita
     * («peón corona caballo», «corona dama», «promueve a dama», «promociona torre»)
     * filtrando exclusivamente `board.legalMoves()`.
     */
    fun tryResolveBarePromotion(
        board: ChessBoard,
        normMerged: String,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val tokens = tokenizeCompactAlgebraic(normMerged).filterNot { it in NOISE_WORDS }
        val promoIdx = tokens.indexOfFirst { it in PROMO_KEYWORDS && it != "igual" && it != "para" }
        if (promoIdx < 0) return null
        val targetPiece = tokens.drop(promoIdx + 1).firstOrNull { it in PIECE_MAP && it != "peon" && it != "rey" }
            ?.let { PIECE_MAP[it] } ?: return null
        val matches = board.legalMoves().filter { it.promotion == targetPiece }
        val pieceWord = SpanishChessGrammar.pieceWord(targetPiece)
        return when (matches.size) {
            1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(matches.first()))
            in 2..16 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(matches))
            else -> VoiceUtteranceOutcome.MoveAttempt(
                MoveResolution.Invalid,
                "Jugada $moveNumber: no hay ninguna coronación legal a $pieceWord en esta posición."
            )
        }
    }

    private fun tryResolveBareCastling(
        board: ChessBoard,
        tokens: List<String>,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val stripped = tokens.filterNot { it in NOISE_WORDS }
        if (stripped.size != 1) return null
        return when (stripped[0]) {
            "enroque", "enrocar" -> {
                val castleMoves = board.legalMoves().filter { it.isCastleKingSide || it.isCastleQueenSide }
                when (castleMoves.size) {
                    1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(castleMoves.first()))
                    2 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(castleMoves))
                    else -> VoiceUtteranceOutcome.MoveAttempt(
                        MoveResolution.Invalid,
                        "Jugada $moveNumber: el enroque no es legal en esta posición."
                    )
                }
            }
            "corto" -> {
                val m = board.legalMoves().firstOrNull { it.isCastleKingSide }
                if (m != null) VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(m))
                else null
            }
            "largo" -> {
                val m = board.legalMoves().firstOrNull { it.isCastleQueenSide }
                if (m != null) VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(m))
                else null
            }
            else -> null
        }
    }

    private fun tryResolveEllipticalTargetCapture(
        board: ChessBoard,
        tokens: List<String>,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val trimmed = tokens.dropWhile { it in setOf("mueve", "mover", "juega", "jugar") }
        val firstVerb = trimmed.indexOfFirst { it in CAPTURE_VERBS }
        if (firstVerb != 0) return null
        val afterRaw = trimmed.subList(1, trimmed.size)
        val (promo, afterNoPromo) = stripTrailingPromotion(afterRaw)
        val (vicPieces, dstSquares, dstFiles, dstRanks, _) = parseSemanticChunk(afterNoPromo)
        val destSquare = dstSquares.firstOrNull()
        val victimType = vicPieces.firstOrNull()
        if (destSquare == null && victimType == null) return null

        return filterCapturesAndBuildOutcome(
            board = board,
            moveNumber = moveNumber,
            attackerType = null,
            victimType = victimType,
            originSquare = null,
            originFile = null,
            originRank = null,
            destSquare = destSquare,
            destFile = destSquare?.file ?: dstFiles.firstOrNull(),
            destRank = destSquare?.rank ?: dstRanks.firstOrNull(),
            promotion = promo
        )
    }

    private fun tryResolvePhoneticCaptureConfusion(
        board: ChessBoard,
        rawSpoken: String,
        tokens: List<String>
    ): VoiceUtteranceOutcome? {
        // Detectar "a ce por ...", "ese por ...", "jota por ..."
        val verbIdx = tokens.indexOfFirst { it in CAPTURE_VERBS }
        if (verbIdx <= 0) return null

        val before = tokens.subList(0, verbIdx)
        val after = tokens.subList(verbIdx + 1, tokens.size)

        val srcConfusableFiles: List<Int>? = when {
            before == listOf("a", "ce") || before == listOf("a", "se") || before == listOf("ace") -> listOf(7, 2) // h vs c
            before == listOf("ese") -> listOf(2) // c
            before == listOf("jota") || before == listOf("j") -> listOf(6) // g
            else -> null
        }

        val dstConfusable = extractTargetFromPhoneticSlice(after)
        if (srcConfusableFiles == null && dstConfusable == null) return null

        val legalCaptures = legalCaptures(board)
        val candidates = legalCaptures.filter { m ->
            val srcOk = if (srcConfusableFiles != null) {
                board.pieceAt(m.from)?.type == PieceType.PAWN && m.from.file in srcConfusableFiles
            } else {
                val f = before.firstOrNull()?.let { FILE_MAP[it] }
                f == null || m.from.file == f
            }
            val dstOk = if (dstConfusable != null) {
                m.to.file in dstConfusable.first && (dstConfusable.second == null || m.to.rank == dstConfusable.second)
            } else {
                val sq = parseSingleSquare(after)
                val df = after.firstOrNull { it in FILE_MAP }?.let { FILE_MAP[it] }
                when {
                    sq != null -> m.to == sq
                    df != null -> m.to.file == df
                    else -> true
                }
            }
            srcOk && dstOk
        }

        if (candidates.isEmpty()) return null
        val prompt = ChessMoveSpeechFormatter.formatAmbiguityQuestion(board, candidates)
        return VoiceUtteranceOutcome.NeedsConfirmation(
            spokenInput = rawSpoken,
            candidates = candidates.take(4),
            confirmationPrompt = prompt,
            confusionTag = "capture_phonetic_confusion"
        )
    }

    private fun extractTargetFromPhoneticSlice(slice: List<String>): Pair<List<Int>, Int?>? {
        val clean = slice.filterNot { it in setOf("en", "la", "casilla") }
        val rank = clean.firstOrNull { it in RANK_MAP }?.let { RANK_MAP[it] }
        return when {
            clean.size >= 2 && clean[0] == "a" && clean[1] in setOf("ce", "se") -> listOf(7, 2) to rank
            clean.firstOrNull() == "ace" -> listOf(7, 2) to rank
            clean.firstOrNull() == "ese" -> listOf(2) to rank
            clean.firstOrNull() in setOf("jota", "j") -> listOf(6) to rank
            else -> null
        }
    }

    private fun tryResolveInstrumentClauseCapture(
        board: ChessBoard,
        tokens: List<String>,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val conIdx = tokens.indexOf("con")
        if (conIdx < 0) return null

        val verbIdx = tokens.indexOfFirst { it in CAPTURE_VERBS }
        if (verbIdx < 0) return null

        // Separar cláusula de víctima/destino y cláusula de instrumento ("con el alfil [de ce cuatro]")
        val (instrumentSlice, actionSlice) = if (conIdx > verbIdx) {
            // "come la torre con el alfil" / "captura en de cinco con el caballo"
            tokens.subList(conIdx + 1, tokens.size) to tokens.subList(verbIdx + 1, conIdx)
        } else {
            // "con el alfil come la torre"
            tokens.subList(conIdx + 1, verbIdx) to tokens.subList(verbIdx + 1, tokens.size)
        }

        val (instPieces, instSquares, instFiles, instRanks, _) = parseSemanticChunk(instrumentSlice)
        val (actPieces, actSquares, actFiles, actRanks, promoFromAction) = parseSemanticChunk(actionSlice)
        val promo = promoFromAction ?: parseTrailingPromotion(tokens)

        val attackerType = instPieces.firstOrNull()
        val victimType = actPieces.firstOrNull()
        val originSquare = instSquares.firstOrNull()
        val originFile = originSquare?.file ?: instFiles.firstOrNull()
        val originRank = originSquare?.rank ?: instRanks.firstOrNull()
        val destSquare = actSquares.firstOrNull()
        val destFile = destSquare?.file ?: actFiles.firstOrNull()
        val destRank = destSquare?.rank ?: actRanks.firstOrNull()

        return filterCapturesAndBuildOutcome(
            board = board,
            moveNumber = moveNumber,
            attackerType = attackerType,
            victimType = victimType,
            originSquare = originSquare,
            originFile = originFile,
            originRank = originRank,
            destSquare = destSquare,
            destFile = destFile,
            destRank = destRank,
            promotion = promo
        )
    }

    private fun tryResolveAbbreviatedPawnCapture(
        board: ChessBoard,
        tokens: List<String>,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        // Ignorar verbos iniciales de acción ("mueve e por de cinco", "juega e equis de cinco")
        val trimmed = tokens.dropWhile { it in setOf("mueve", "mover", "muevo", "juega", "jugar", "juego") }
        val verbIdx = trimmed.indexOfFirst { it in CAPTURE_VERBS }
        if (verbIdx < 1) return null

        val rawBefore = trimmed.subList(0, verbIdx).filterNot { it in setOf("el", "la", "mi") }
        // AUT-CHESSVOICE-12L: NO eliminar "de" cuando es la columna d en "de por ce seis" /
        // "de equis ce seis" / "de come en ce seis"; solo quitarlo si precede a otra letra de columna.
        val before = if (rawBefore.size >= 2 && rawBefore[0] == "de" && rawBefore[1] in FILE_MAP) {
            rawBefore.drop(1)
        } else {
            rawBefore
        }
        // Debe empezar SOLO por una letra de columna (SIN nombre de pieza!), p. ej. ["d"], ["de"], ["e"], ["be"], ["hache"]
        if (before.any { it in PIECE_MAP }) return null
        val srcFile = when {
            before.size == 1 && before[0] in FILE_MAP -> FILE_MAP.getValue(before[0])
            before.size == 2 && before[0] in FILE_MAP && before[1] in setOf("larga", "grande", "corta", "chica") ->
                FILE_MAP.getValue(before[0])
            else -> return null
        }

        val afterRaw = trimmed.subList(verbIdx + 1, trimmed.size)
        val (promo, afterNoPromo) = stripTrailingPromotion(afterRaw)
        val (victimPieces, destSquares, destFiles, destRanks, _) = parseSemanticChunk(afterNoPromo)

        val destSq = destSquares.firstOrNull()
        val destFile = destSq?.file ?: destFiles.firstOrNull()
        val destRank = destSq?.rank ?: destRanks.firstOrNull()
        val victimType = victimPieces.firstOrNull()

        // Debe existir destino (casilla o columna) o tipo de pieza víctima ("e por peón", "e por de cinco", "e por de")
        if (destSq == null && destFile == null && victimType == null) return null

        return filterCapturesAndBuildOutcome(
            board = board,
            moveNumber = moveNumber,
            attackerType = PieceType.PAWN,
            victimType = victimType,
            originSquare = null,
            originFile = srcFile,
            originRank = null,
            destSquare = destSq,
            destFile = destFile,
            destRank = destRank,
            promotion = promo
        )
    }

    private fun tryResolvePieceOrVictimCapture(
        board: ChessBoard,
        tokens: List<String>,
        moveNumber: Int
    ): VoiceUtteranceOutcome? {
        val trimmed = tokens.dropWhile { it in setOf("mueve", "mover", "muevo", "juega", "jugar", "juego", "el", "la", "mi") }
        val verbIdx = trimmed.indexOfFirst { it in CAPTURE_VERBS }
        if (verbIdx < 0) return null

        val beforeSlice = trimmed.subList(0, verbIdx)
        val afterRaw = trimmed.subList(verbIdx + 1, trimmed.size)
        val (promo, afterNoPromo) = stripTrailingPromotion(afterRaw)

        val (attPieces, attSquares, attFiles, attRanks, _) = parseSemanticChunk(beforeSlice)
        val (vicPieces, dstSquares, dstFiles, dstRanks, _) = parseSemanticChunk(afterNoPromo)

        val attackerType = attPieces.firstOrNull()
        val victimType = vicPieces.firstOrNull()
        val originSquare = attSquares.firstOrNull()
        val originFile = originSquare?.file ?: attFiles.firstOrNull()
        val originRank = originSquare?.rank ?: attRanks.firstOrNull()
        val destSquare = dstSquares.firstOrNull()
        val destFile = destSquare?.file ?: dstFiles.firstOrNull()
        val destRank = destSquare?.rank ?: dstRanks.firstOrNull()

        // Si no hay ni pieza atacante ni víctima identificada, delegar al parser general
        if (attackerType == null && victimType == null) return null

        return filterCapturesAndBuildOutcome(
            board = board,
            moveNumber = moveNumber,
            attackerType = attackerType,
            victimType = victimType,
            originSquare = originSquare,
            originFile = originFile,
            originRank = originRank,
            destSquare = destSquare,
            destFile = destFile,
            destRank = destRank,
            promotion = promo
        )
    }

    private fun filterCapturesAndBuildOutcome(
        board: ChessBoard,
        moveNumber: Int,
        attackerType: PieceType?,
        victimType: PieceType?,
        originSquare: Square?,
        originFile: Int?,
        originRank: Int?,
        destSquare: Square?,
        destFile: Int?,
        destRank: Int?,
        promotion: PieceType?
    ): VoiceUtteranceOutcome {
        val matches = legalCaptures(board).filter { move ->
            val moving = board.pieceAt(move.from) ?: return@filter false
            val capturedType = capturedPieceType(board, move) ?: return@filter false

            (attackerType == null || moving.type == attackerType) &&
                (victimType == null || capturedType == victimType) &&
                (originSquare == null || move.from == originSquare) &&
                (originFile == null || move.from.file == originFile) &&
                (originRank == null || move.from.rank == originRank) &&
                (destSquare == null || move.to == destSquare) &&
                (destFile == null || move.to.file == destFile) &&
                (destRank == null || move.to.rank == destRank) &&
                (promotion == null || move.promotion == promotion)
        }

        // Si es una coronación con captura y el usuario no dijo la pieza, se devuelven las 4 opciones
        // en `Ambiguous(matches)` para preguntar únicamente "¿Dama, torre, alfil o caballo?".
        return when (matches.size) {
            1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(matches.first()))
            in 2..16 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(matches))
            else -> VoiceUtteranceOutcome.MoveAttempt(
                MoveResolution.Invalid,
                buildIllegalCaptureExplanation(moveNumber, attackerType, victimType, originFile, destSquare, destFile)
            )
        }
    }

    private fun legalCaptures(board: ChessBoard): List<Move> =
        board.legalMoves().filter { board.pieceAt(it.to) != null || it.isEnPassant }

    private fun capturedPieceType(board: ChessBoard, move: Move): PieceType? = when {
        move.isEnPassant -> PieceType.PAWN
        else -> board.pieceAt(move.to)?.type
    }

    private fun buildIllegalCaptureExplanation(
        moveNumber: Int,
        attackerType: PieceType?,
        victimType: PieceType?,
        originFile: Int?,
        destSquare: Square?,
        destFile: Int?
    ): String {
        val attText = attackerType?.let { SpanishChessGrammar.pieceWord(it) } ?: "pieza"
        val vicText = victimType?.let { SpanishChessGrammar.pieceWord(it) }
        val dstText = when {
            destSquare != null -> " en ${SpanishChessGrammar.squarePhrase(destSquare)}"
            destFile != null -> " en la columna ${SpanishChessGrammar.fileWord(destFile)}"
            else -> ""
        }
        val origText = if (attackerType == PieceType.PAWN && originFile != null) {
            " desde ${SpanishChessGrammar.fileWord(originFile)}"
        } else {
            ""
        }
        return if (vicText != null) {
            "Jugada $moveNumber: no hay captura legal de $attText$origText por $vicText$dstText."
        } else {
            "Jugada $moveNumber: no hay captura legal de $attText$origText$dstText."
        }
    }

    private data class ParsedChunk(
        val pieces: List<PieceType>,
        val squares: List<Square>,
        val looseFiles: List<Int>,
        val looseRanks: List<Int>,
        val trailingPromo: PieceType?
    )

    private fun parseSemanticChunk(slice: List<String>): ParsedChunk {
        val pieces = ArrayList<PieceType>()
        val squares = ArrayList<Square>()
        val looseFiles = ArrayList<Int>()
        val looseRanks = ArrayList<Int>()

        var i = 0
        while (i < slice.size) {
            val tok = slice[i]
            val next = slice.getOrNull(i + 1)
            val next2 = slice.getOrNull(i + 2)

            if (tok in PIECE_MAP) {
                pieces.add(PIECE_MAP.getValue(tok))
                i++
                continue
            }

            // "be larga cuatro" / "ve corta tres"
            if (tok in FILE_MAP &&
                next in setOf("larga", "grande", "corta", "chica") &&
                next2 in RANK_MAP
            ) {
                squares.add(Square.of(FILE_MAP.getValue(tok), RANK_MAP.getValue(next2!!)))
                i += 3
                continue
            }

            // Par estándar columna + fila ("de cinco", "e cuatro", "hache siete")
            if (tok in FILE_MAP && next != null && next in RANK_MAP) {
                squares.add(Square.of(FILE_MAP.getValue(tok), RANK_MAP.getValue(next)))
                i += 2
                continue
            }

            // "de" y "a" son letras de columna cuando están solas (p. ej. "e por de", "peón de por ce seis", "be por a")
            // Solo se tratan como preposiciones si van seguidas de otra columna, pieza, artículo o sustantivo.
            if (tok in setOf("de", "a")) {
                val followedByTargetOrPhrase = next != null && (
                    next in FILE_MAP ||
                        next in PIECE_MAP ||
                        next in setOf("la", "el", "las", "los", "un", "una", "mi", "su", "casilla", "columna", "fila")
                    )
                if (!followedByTargetOrPhrase) {
                    looseFiles.add(FILE_MAP.getValue(tok))
                }
                i++
                continue
            }

            if (tok in NOISE_WORDS || tok in PROMO_KEYWORDS) {
                i++
                continue
            }

            if (tok in FILE_MAP) {
                looseFiles.add(FILE_MAP.getValue(tok))
            } else if (tok in RANK_MAP) {
                looseRanks.add(RANK_MAP.getValue(tok))
            }
            i++
        }

        return ParsedChunk(pieces, squares, looseFiles, looseRanks, null)
    }

    private fun stripTrailingPromotion(slice: List<String>): Pair<PieceType?, List<String>> {
        if (slice.isEmpty()) return null to slice
        val last = slice.last()
        if (last !in PIECE_MAP || last == "peon" || last == "rey") return null to slice
        val prev = slice.getOrNull(slice.size - 2)
        // Solo tratar como coronación si antes hay una fila (1..8) o una palabra explícita de promoción
        // (evita confundir "peón por dama" con una coronación a dama!).
        val isPromo = (prev != null && prev in RANK_MAP) || (prev != null && prev in PROMO_KEYWORDS)
        if (!isPromo) return null to slice
        val promo = PIECE_MAP.getValue(last)
        val cut = slice.dropLast(1).dropLastWhile { it in PROMO_KEYWORDS || it in setOf("a", "en") }
        return promo to cut
    }

    private fun parseTrailingPromotion(tokens: List<String>): PieceType? =
        stripTrailingPromotion(tokens).first

    private fun parseSingleSquare(slice: List<String>): Square? =
        parseSemanticChunk(slice).squares.firstOrNull()

    /**
     * Tokeniza expresiones naturales Y notación algebraica compacta pegada como `"exd5"`, `"bxc4"`, `"Nxf3"`, `"d5"`.
     */
    fun tokenizeCompactAlgebraic(normMerged: String): List<String> {
        val out = ArrayList<String>()
        for (raw in normMerged.split(Regex("\\s+")).filter { it.isNotBlank() }) {
            // "exd5" -> ["e", "x", "d", "5"]
            val compactPawnCap = Regex("^([a-h])x([a-h])([1-8])([qrbn])?$").matchEntire(raw)
            if (compactPawnCap != null) {
                out.add(compactPawnCap.groupValues[1])
                out.add("x")
                out.add(compactPawnCap.groupValues[2])
                out.add(compactPawnCap.groupValues[3])
                when (compactPawnCap.groupValues[4]) {
                    "q" -> out.add("dama")
                    "r" -> out.add("torre")
                    "b" -> out.add("alfil")
                    "n" -> out.add("caballo")
                }
                continue
            }
            // "e4", "d5", "c6" -> ["e", "4"]
            if (raw.length == 2 && raw[0] in 'a'..'h' && raw[1] in '1'..'8') {
                out.add(raw[0].toString())
                out.add(raw[1].toString())
                continue
            }
            // "xd5" -> ["x", "d", "5"]
            if (raw.length == 3 && raw[0] == 'x' && raw[1] in 'a'..'h' && raw[2] in '1'..'8') {
                out.add("x")
                out.add(raw[1].toString())
                out.add(raw[2].toString())
                continue
            }
            out.add(raw)
        }
        return out
    }
}
