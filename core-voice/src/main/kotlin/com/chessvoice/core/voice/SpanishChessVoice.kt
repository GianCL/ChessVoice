package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
import java.text.Normalizer
import java.util.Locale

enum class VoiceCommand {
    REPEAT_LAST_MOVE,
    UNDO_MOVE,
    HINT,
    SHOW_BOARD_STATUS,
    PAUSE_GAME,
    RESIGN_OR_NEW_GAME_PROMPT
}

sealed interface VoiceUtteranceOutcome {
    data class MoveAttempt(val resolution: MoveResolution) : VoiceUtteranceOutcome
    data class Command(val command: VoiceCommand) : VoiceUtteranceOutcome
    data object Unrecognized : VoiceUtteranceOutcome
}

object SpanishChessGrammar {

    private val FILE_WORDS = arrayOf("a", "be", "ce", "de", "e", "efe", "ge", "hache")
    private val FILE_VARIANTS = mapOf(
        0 to listOf("a"),
        1 to listOf("be", "ve"),
        2 to listOf("ce", "se"),
        3 to listOf("de"),
        4 to listOf("e"),
        5 to listOf("efe"),
        6 to listOf("ge", "je"),
        7 to listOf("hache")
    )
    private val RANK_WORDS = arrayOf("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho")

    fun fileWord(file: Int): String = FILE_WORDS[file]
    fun rankWord(rank: Int): String = RANK_WORDS[rank]
    fun squarePhrase(sq: Square): String = "${FILE_WORDS[sq.file]} ${RANK_WORDS[sq.rank]}"

    fun pieceWord(type: PieceType): String = when (type) {
        PieceType.PAWN -> "peón"
        PieceType.KNIGHT -> "caballo"
        PieceType.BISHOP -> "alfil"
        PieceType.ROOK -> "torre"
        PieceType.QUEEN -> "dama"
        PieceType.KING -> "rey"
    }

    /**
     * Genera un arreglo JSON estricto de frases y términos legales para Vosk según la posición actual.
     * Solo incluye palabras presentes en el modelo acústico `vosk-model-small-es`.
     */
    fun buildVoskGrammarJson(board: ChessBoard): String {
        val phrases = LinkedHashSet<String>()
        val legal = board.legalMoves()
        var hasEnPassant = false

        for (move in legal) {
            if (move.isCastleKingSide) {
                phrases.add("enroque corto")
                phrases.add("enrocar corto")
                continue
            }
            if (move.isCastleQueenSide) {
                phrases.add("enroque largo")
                phrases.add("enrocar largo")
                continue
            }
            if (move.isEnPassant) {
                hasEnPassant = true
            }

            val movingPiece = board.pieceAt(move.from) ?: continue
            val isCapture = board.pieceAt(move.to) != null || move.isEnPassant

            val fromVariants = squareVariants(move.from)
            val toVariants = squareVariants(move.to)

            val pieceNames = when (movingPiece.type) {
                PieceType.QUEEN -> listOf("dama", "reina")
                else -> listOf(pieceWord(movingPiece.type))
            }

            val promoSuffixes = if (move.promotion != null) {
                when (move.promotion!!) {
                    PieceType.QUEEN -> listOf("dama", "reina", "corona dama", "corona reina")
                    PieceType.ROOK -> listOf("torre", "corona torre")
                    PieceType.BISHOP -> listOf("alfil", "corona alfil")
                    PieceType.KNIGHT -> listOf("caballo", "corona caballo")
                    else -> emptyList()
                }
            } else {
                listOf("")
            }

            // Full coordinates ("e dos e cuatro", "de e dos a e cuatro")
            for (fv in fromVariants) {
                for (tv in toVariants) {
                    for (ps in promoSuffixes) {
                        val base = "$fv $tv"
                        phrases.add(if (ps.isEmpty()) base else "$base $ps")
                        val deBase = "de $fv a $tv"
                        phrases.add(if (ps.isEmpty()) deBase else "$deBase $ps")
                    }
                }
            }

            // Short SAN & natural Spanish ("caballo efe tres", "peón a e cuatro", "alfil captura en ce cuatro")
            if (movingPiece.type == PieceType.PAWN) {
                for (tv in toVariants) {
                    for (ps in promoSuffixes) {
                        if (!isCapture) {
                            phrases.add(if (ps.isEmpty()) tv else "$tv $ps")
                            phrases.add(if (ps.isEmpty()) "peón $tv" else "peón $tv $ps")
                            phrases.add(if (ps.isEmpty()) "peón a $tv" else "peón a $tv $ps")
                        } else {
                            phrases.add(if (ps.isEmpty()) "peón por $tv" else "peón por $tv $ps")
                            phrases.add(if (ps.isEmpty()) "peón captura en $tv" else "peón captura en $tv $ps")
                            phrases.add(if (ps.isEmpty()) "peón come en $tv" else "peón come en $tv $ps")
                            for (fw in FILE_VARIANTS[move.from.file].orEmpty()) {
                                val cap = "$fw por $tv"
                                phrases.add(if (ps.isEmpty()) cap else "$cap $ps")
                            }
                        }
                    }
                }
            } else {
                for (pn in pieceNames) {
                    for (tv in toVariants) {
                        phrases.add("$pn $tv")
                        phrases.add("$pn a $tv")
                        if (isCapture) {
                            phrases.add("$pn por $tv")
                            phrases.add("$pn captura $tv")
                            phrases.add("$pn captura en $tv")
                            phrases.add("$pn come $tv")
                            phrases.add("$pn come en $tv")
                        }
                        for (fw in FILE_VARIANTS[move.from.file].orEmpty()) {
                            phrases.add("$pn $fw $tv")
                            if (isCapture) phrases.add("$pn $fw por $tv")
                        }
                        phrases.add("$pn ${RANK_WORDS[move.from.rank]} $tv")
                    }
                    for (fv in fromVariants) {
                        for (tv in toVariants) {
                            phrases.add("$pn $fv $tv")
                            phrases.add("$pn de $fv a $tv")
                        }
                    }
                }
            }
        }

        if (hasEnPassant) {
            phrases.add("al paso")
            phrases.add("captura al paso")
        }

        // Core offline voice commands
        phrases.addAll(
            listOf(
                "repetir",
                "repite",
                "repetir jugada",
                "repite la jugada",
                "repite tu jugada",
                "jugada anterior",
                "última jugada",
                "deshacer",
                "deshacer jugada",
                "deshacer la jugada",
                "corregir",
                "corregir jugada",
                "atrás",
                "pista",
                "dame una pista",
                "estado",
                "tablero",
                "[unk]"
            )
        )

        val escaped = phrases.joinToString(separator = ",") { p ->
            "\"${p.replace("\"", "")}\""
        }
        return "[$escaped]"
    }

    private fun squareVariants(sq: Square): List<String> {
        val rank = RANK_WORDS[sq.rank]
        return FILE_VARIANTS[sq.file].orEmpty().map { fw -> "$fw $rank" }
    }
}

object SpanishChessVoiceParser {

    private val FILE_MAP = mapOf(
        "a" to 0, "ha" to 0,
        "b" to 1, "be" to 1, "ve" to 1, "v" to 1,
        "c" to 2, "ce" to 2, "se" to 2, "ze" to 2,
        "d" to 3, "de" to 3,
        "e" to 4, "eh" to 4, "he" to 4,
        "f" to 5, "efe" to 5,
        "g" to 6, "ge" to 6, "je" to 6,
        "h" to 7, "hache" to 7, "ache" to 7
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
        "caballo" to PieceType.KNIGHT,
        "alfil" to PieceType.BISHOP,
        "torre" to PieceType.ROOK,
        "dama" to PieceType.QUEEN,
        "reina" to PieceType.QUEEN,
        "reyna" to PieceType.QUEEN,
        "rey" to PieceType.KING
    )

    private val LEADING_ACTION_VERBS = setOf(
        "mueve", "mover", "muevo", "juega", "jugar", "juego",
        "lleva", "llevar", "pon", "poner", "saca", "sacar",
        "el", "la", "mi", "un", "una"
    )

    private val FILLER_WORDS = setOf(
        "a", "al", "la", "el", "en", "de", "del", "desde", "hasta", "con", "hacia", "por", "para",
        "corona", "coronar", "coronacion", "igual", "promociona", "promocionar", "promocion", "pide",
        "jaque", "mate", "muevo", "mover", "mueve", "juego", "jugar", "juega",
        "captura", "capturar", "capturo", "toma", "tomar", "como", "come", "comer", "mata", "matar",
        "casilla", "columna", "fila", "pieza", "larga", "grande", "corta", "chica", "mi", "su"
    )

    private val CAPTURE_CUES = setOf("captura", "capturar", "capturo", "come", "comer", "como", "toma", "tomar", "mata", "por")

    fun parse(board: ChessBoard, rawSpokenText: String): VoiceUtteranceOutcome {
        val norm = normalizeText(rawSpokenText)
        if (norm.isBlank() || norm == "[unk]" || norm == "unk") {
            return VoiceUtteranceOutcome.Unrecognized
        }

        // 1. Voice commands (incluye variantes naturales para repetir la jugada de la máquina)
        when {
            norm == "repetir" ||
                norm == "repite" ||
                norm.contains("repetir jugada") ||
                norm.contains("repite la jugada") ||
                norm.contains("repite la ultima jugada") ||
                norm.contains("repite tu jugada") ||
                norm.contains("repiteme") ||
                norm.contains("que jugo") ||
                norm.contains("que jugaste") ||
                norm.contains("cual fue tu jugada") ||
                norm == "jugada anterior" ||
                norm == "ultima jugada" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.REPEAT_LAST_MOVE)
            norm == "deshacer" ||
                norm.contains("deshacer jugada") ||
                norm.contains("deshacer la jugada") ||
                norm.contains("deshaz") ||
                norm == "corregir" ||
                norm.contains("corregir jugada") ||
                norm.contains("me equivoque") ||
                norm == "atras" ||
                norm == "volver atras" ||
                norm == "retroceder" ||
                norm == "retroceder jugada" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.UNDO_MOVE)
            norm == "pista" || norm == "dame una pista" || norm == "ayuda" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.HINT)
            norm == "tablero" || norm == "estado" || norm == "turno" || norm == "posicion" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.SHOW_BOARD_STATUS)
            norm == "pausa" || norm == "pausar" || norm == "pausar partida" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.PAUSE_GAME)
            norm == "nueva partida" || norm == "reiniciar" || norm == "reiniciar partida" ->
                return VoiceUtteranceOutcome.Command(VoiceCommand.RESIGN_OR_NEW_GAME_PROMPT)
        }

        // 2. Castling (todas las variantes habituales en español)
        if (norm.contains("enroque corto") ||
            norm.contains("enrocar corto") ||
            norm.contains("enroque en corto") ||
            norm.contains("enroque pequeno") ||
            norm.contains("enroque flanco de rey") ||
            norm == "enroque rey" ||
            norm == "o o"
        ) {
            return VoiceUtteranceOutcome.MoveAttempt(SanCodec.parseSan(board, "O-O"))
        }
        if (norm.contains("enroque largo") ||
            norm.contains("enrocar largo") ||
            norm.contains("enroque en largo") ||
            norm.contains("enroque grande") ||
            norm.contains("enroque flanco de dama") ||
            norm == "enroque dama" ||
            norm == "o o o"
        ) {
            return VoiceUtteranceOutcome.MoveAttempt(SanCodec.parseSan(board, "O-O-O"))
        }

        // 2b. Captura al paso explícita ("al paso", "captura al paso")
        if (norm == "al paso" || norm == "captura al paso" || norm == "comer al paso") {
            val epMoves = board.legalMoves().filter { it.isEnPassant }
            return when (epMoves.size) {
                0 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Invalid)
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(epMoves.first()))
                else -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(epMoves))
            }
        }

        // 3. Direct SAN / UCI shortcut if text was compact like "Cf3", "e4", "e2e4"
        val rawTrim = rawSpokenText.trim()
        if (!rawTrim.contains(' ')) {
            val uciMatch = board.legalMoves().firstOrNull { it.toUci().equals(rawTrim, ignoreCase = true) }
            if (uciMatch != null) return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(uciMatch))
            val sanDirect = SanCodec.parseSan(board, rawTrim)
            if (sanDirect !is MoveResolution.Invalid) return VoiceUtteranceOutcome.MoveAttempt(sanDirect)
        }

        val tokens = expandSquareTokens(norm.split(Regex("\\s+")).filter { it.isNotBlank() })
        if (tokens.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        // Quitar verbos/artículos iniciales ("mueve el caballo a f3" -> "caballo a f3")
        val coreTokens = tokens.toMutableList()
        while (coreTokens.isNotEmpty() && coreTokens.first() in LEADING_ACTION_VERBS) {
            // Cuidado con "una" si viene justo después de una letra (aquí es primer token, seguro quitarlo)
            coreTokens.removeAt(0)
        }
        if (coreTokens.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        // Extraer pieza de coronación al final si aparece tras casilla destino o palabra de coronación
        var promotion: PieceType? = null
        val lastToken = coreTokens.lastOrNull()
        val secondLast = coreTokens.getOrNull(coreTokens.size - 2)
        if (lastToken != null && lastToken in PIECE_MAP && lastToken != "peon" && lastToken != "rey") {
            val hasRankBefore = secondLast != null && secondLast in RANK_MAP
            val hasPromoWordBefore = secondLast in setOf(
                "corona", "coronar", "coronacion", "igual", "a", "en", "promociona", "promocionar", "promocion", "pide"
            )
            if (hasRankBefore || hasPromoWordBefore) {
                promotion = PIECE_MAP[lastToken]
                coreTokens.removeAt(coreTokens.lastIndex)
                while (coreTokens.lastOrNull() in setOf(
                        "a", "en", "igual", "corona", "coronar", "coronacion",
                        "promociona", "promocionar", "promocion", "pide"
                    )
                ) {
                    coreTokens.removeAt(coreTokens.lastIndex)
                }
            }
        }

        // Pieza explícita al principio ("caballo", "alfil", "peon", etc.)
        var explicitPiece: PieceType? = null
        var startIdx = 0
        if (coreTokens.isNotEmpty() && coreTokens[0] in PIECE_MAP) {
            explicitPiece = PIECE_MAP[coreTokens[0]]
            startIdx = 1
        }

        // Detectar casillas completas (columna + fila) y pistas de desambiguación (columna/fila suelta)
        val detectedSquares = ArrayList<Square>()
        val looseFiles = ArrayList<Int>()
        val looseRanks = ArrayList<Int>()
        var sawAmbiguousFileAOrPreposition = false
        var sawCaptureCue = false

        var i = startIdx
        while (i < coreTokens.size) {
            val tok = coreTokens[i]
            val next = coreTokens.getOrNull(i + 1)

            if (tok in CAPTURE_CUES) {
                sawCaptureCue = true
            }

            // Ignorar nombre de pieza capturada en frases como "alfil captura caballo en c4"
            if (tok in PIECE_MAP && i > startIdx) {
                i++
                continue
            }

            // Soportar "be larga 3" / "ve chica 4" -> saltar adjetivo "larga/grande/corta/chica" entre letra y número
            if (tok in FILE_MAP &&
                next in setOf("larga", "grande", "corta", "chica") &&
                coreTokens.getOrNull(i + 2) in RANK_MAP
            ) {
                val f = FILE_MAP.getValue(tok)
                val r = RANK_MAP.getValue(coreTokens[i + 2])
                detectedSquares.add(Square.of(f, r))
                i += 3
                continue
            }

            // Par estándar columna + fila ("e cuatro", "ce cuatro", "de cinco")
            if (tok in FILE_MAP && next != null && next in RANK_MAP) {
                val f = FILE_MAP.getValue(tok)
                val r = RANK_MAP.getValue(next)
                detectedSquares.add(Square.of(f, r))
                i += 2
                continue
            }

            if (tok in FILLER_WORDS && !(tok == "a" && next != null && next in RANK_MAP)) {
                if (tok == "a") {
                    sawAmbiguousFileAOrPreposition = true
                }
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

        // Case A: Dos casillas completas -> origen y destino ("e2 e4", "torre de a1 a d1")
        if (detectedSquares.size >= 2) {
            val from = detectedSquares[detectedSquares.size - 2]
            val to = detectedSquares.last()
            val candidates = board.legalMoves().filter { move ->
                move.from == from &&
                    move.to == to &&
                    (explicitPiece == null || board.pieceAt(move.from)?.type == explicitPiece) &&
                    (promotion == null || move.promotion == promotion)
            }
            return when (candidates.size) {
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(candidates.first()))
                in 2..4 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(candidates))
                else -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Invalid)
            }
        }

        // Case B: Una casilla destino ("caballo f3", "peón a e4", "alfil captura en c4", "torre a d1")
        if (detectedSquares.size == 1) {
            val target = detectedSquares[0]
            val pieceFilter = explicitPiece ?: PieceType.PAWN
            val fromFile = looseFiles.firstOrNull()
            val fromRank = looseRanks.firstOrNull()
            var res = SanCodec.resolveMoveQuery(
                board = board,
                pieceType = pieceFilter,
                targetSquare = target,
                fromFileHint = fromFile,
                fromRankHint = fromRank,
                promotion = promotion
            )
            if (res is MoveResolution.Ambiguous && fromFile == null && sawAmbiguousFileAOrPreposition) {
                val disambigByA = SanCodec.resolveMoveQuery(
                    board = board,
                    pieceType = pieceFilter,
                    targetSquare = target,
                    fromFileHint = 0,
                    fromRankHint = fromRank,
                    promotion = promotion
                )
                if (disambigByA is MoveResolution.Resolved) {
                    res = disambigByA
                }
            }
            // Si el usuario indicó explícitamente "captura/come/toma/por", verificar que sea realmente captura
            if (sawCaptureCue && res is MoveResolution.Resolved) {
                val m = res.move
                val isActualCapture = board.pieceAt(m.to) != null || m.isEnPassant
                if (!isActualCapture) {
                    return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Invalid)
                }
            }
            if (res !is MoveResolution.Invalid) {
                return VoiceUtteranceOutcome.MoveAttempt(res)
            }
            // Fallback seguro solo si el usuario no dijo pieza explícita y existe una jugada única legal a esa casilla
            if (explicitPiece == null && !sawCaptureCue) {
                var anyPieceRes = SanCodec.resolveMoveQuery(
                    board = board,
                    pieceType = null,
                    targetSquare = target,
                    fromFileHint = fromFile,
                    fromRankHint = fromRank,
                    promotion = promotion
                )
                if (anyPieceRes is MoveResolution.Ambiguous && fromFile == null && sawAmbiguousFileAOrPreposition) {
                    val disambigByA = SanCodec.resolveMoveQuery(
                        board = board,
                        pieceType = null,
                        targetSquare = target,
                        fromFileHint = 0,
                        fromRankHint = fromRank,
                        promotion = promotion
                    )
                    if (disambigByA is MoveResolution.Resolved) {
                        anyPieceRes = disambigByA
                    }
                }
                if (anyPieceRes !is MoveResolution.Invalid) {
                    return VoiceUtteranceOutcome.MoveAttempt(anyPieceRes)
                }
            }
            return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Invalid)
        }

        return VoiceUtteranceOutcome.Unrecognized
    }

    private fun expandSquareTokens(rawTokens: List<String>): List<String> {
        val out = ArrayList<String>(rawTokens.size)
        for (tok in rawTokens) {
            if (tok.length == 2 && tok[0] in 'a'..'h' && tok[1] in '1'..'8') {
                out.add(tok[0].toString())
                out.add(tok[1].toString())
            } else {
                out.add(tok)
            }
        }
        return out
    }

    private fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

object ChessMoveSpeechFormatter {

    fun formatSpokenMove(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus,
        verboseFullAnnouncement: Boolean = false
    ): String {
        val base = when {
            move.isCastleKingSide -> "Enroque corto"
            move.isCastleQueenSide -> "Enroque largo"
            else -> {
                val piece = boardBefore.pieceAt(move.from)
                val pieceName = piece?.let { spanishPieceName(it.type) } ?: "Pieza"
                val colorWord = piece?.let { if (it.color == Color.WHITE) "blanco" else "negro" }
                val isCapture = boardBefore.pieceAt(move.to) != null || move.isEnPassant
                val fromText = SpanishChessGrammar.squarePhrase(move.from)
                val toText = SpanishChessGrammar.squarePhrase(move.to)
                val action = if (verboseFullAnnouncement && piece != null) {
                    val pieceWithColor = if (piece.type == PieceType.QUEEN || piece.type == PieceType.ROOK) {
                        val femColor = if (piece.color == Color.WHITE) "blanca" else "negra"
                        "$pieceName $femColor"
                    } else {
                        "$pieceName $colorWord"
                    }
                    if (isCapture) {
                        "$pieceWithColor de $fromText captura $toText"
                    } else {
                        "$pieceWithColor de $fromText a $toText"
                    }
                } else {
                    if (isCapture) "$pieceName por $toText" else "$pieceName a $toText"
                }
                if (move.promotion != null) {
                    "$action, corona ${spanishPieceName(move.promotion!!).lowercase(Locale.ROOT)}"
                } else {
                    action
                }
            }
        }

        val suffix = when (statusAfter) {
            is GameStatus.Checkmate -> ", jaque mate"
            is GameStatus.Ongoing -> if (statusAfter.inCheck) ", jaque" else ""
            GameStatus.Stalemate -> ", tablas por ahogado"
            GameStatus.DrawFiftyMoveRule -> ", tablas por cincuenta jugadas"
            GameStatus.DrawThreefoldRepetition -> ", tablas por repetición"
            GameStatus.DrawInsufficientMaterial -> ", tablas por material insuficiente"
        }
        return "$base$suffix"
    }

    fun formatAmbiguityQuestion(board: ChessBoard, candidates: List<Move>): String {
        if (candidates.isEmpty()) return "Jugada ambigua. Repite indicando la casilla de origen."
        val isPromotionAmbiguity = candidates.all {
            it.from == candidates.first().from && it.to == candidates.first().to && it.promotion != null
        }
        if (isPromotionAmbiguity) {
            val dest = SpanishChessGrammar.squarePhrase(candidates.first().to)
            return "Coronación en $dest. ¿A qué pieza deseas coronar: dama, torre, alfil o caballo?"
        }
        val pieceName = board.pieceAt(candidates.first().from)?.let { spanishPieceName(it.type) } ?: "Pieza"
        val origins = candidates.take(3).joinToString(" o ") { move ->
            "$pieceName de ${SpanishChessGrammar.squarePhrase(move.from)}"
        }
        return "Jugada ambigua. ¿$origins?"
    }

    fun formatDisambiguationChipLabel(board: ChessBoard, move: Move): String {
        if (move.promotion != null) {
            return "${move.from.algebraic}→${move.to.algebraic} = ${spanishPieceName(move.promotion!!)}"
        }
        val piece = board.pieceAt(move.from)?.let { spanishPieceName(it.type) } ?: ""
        return "$piece ${move.from.algebraic}→${move.to.algebraic}".trim()
    }

    private fun spanishPieceName(type: PieceType): String = when (type) {
        PieceType.PAWN -> "Peón"
        PieceType.KNIGHT -> "Caballo"
        PieceType.BISHOP -> "Alfil"
        PieceType.ROOK -> "Torre"
        PieceType.QUEEN -> "Dama"
        PieceType.KING -> "Rey"
    }
}
