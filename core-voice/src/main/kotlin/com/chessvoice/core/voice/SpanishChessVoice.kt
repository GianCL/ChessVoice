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
import kotlin.math.abs

enum class VoiceCommand {
    NEW_GAME,
    UNDO_MOVE,
    REDO_MOVE,
    CORRECT_MOVE,
    REPEAT_LAST_MOVE,
    PAUSE_GAME,
    RESUME_GAME,
    QUERY_TURN,
    QUERY_MOVE_NUMBER,
    QUERY_REMAINING_TIME,
    RESIGN_REQUEST,
    CONFIRM_YES,
    CONFIRM_NO,
    HINT,
    SHOW_POSITION,
    HIDE_POSITION,
    SHOW_BOARD_STATUS
}

/**
 * Respuesta especializada durante el estado de confirmación hablada de Reina (AUT-CHESSVOICE-12D).
 * Distingue aceptación, rechazo simple, cancelación, repetición de pregunta y corrección directa
 * en una sola frase (p. ej. "No, hache tres").
 */
sealed interface ConfirmationResponse {
    data object Accept : ConfirmationResponse
    data object RejectOnly : ConfirmationResponse
    data object Cancel : ConfirmationResponse
    data object RepeatQuestion : ConfirmationResponse
    data class SelectCandidateIndex(val index: Int) : ConfirmationResponse
    data class DirectCorrection(
        val correctedText: String,
        val outcome: VoiceUtteranceOutcome
    ) : ConfirmationResponse
    data object Unrecognized : ConfirmationResponse
}

sealed interface VoiceUtteranceOutcome {
    data class MoveAttempt(
        val resolution: MoveResolution,
        val illegalExplanation: String? = null
    ) : VoiceUtteranceOutcome

    /**
     * Se emite cuando existe ambigüedad fonética (p. ej. "a ce tres" vs "hache tres", "ese" vs "ce",
     * "jota" vs "ge", o empate entre hipótesis N-best en efe/de/e) para preguntar al jugador
     * ANTES de ejecutar ningún movimiento.
     */
    data class NeedsConfirmation(
        val spokenInput: String,
        val candidates: List<Move>,
        val confirmationPrompt: String,
        val confusionTag: String
    ) : VoiceUtteranceOutcome

    data class Command(val command: VoiceCommand) : VoiceUtteranceOutcome
    data object Unrecognized : VoiceUtteranceOutcome
}

object SpanishChessGrammar {

    private val FILE_WORDS = arrayOf("a", "be", "ce", "de", "e", "efe", "ge", "hache")
    private val FILE_VARIANTS = mapOf(
        0 to listOf("a", "ah", "ha"),
        1 to listOf("be", "ve", "be larga", "ve corta"),
        2 to listOf("ce", "se", "ese"),
        3 to listOf("de"),
        4 to listOf("e", "eh", "he"),
        5 to listOf("efe"),
        6 to listOf("ge", "je", "jota"),
        7 to listOf("hache", "ache", "a che")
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
     * Gramática universal compacta y ESTÁTICA de ajedrez en español para ejecución en vivo (AUT-12C):
     * - Incluye las 64 casillas con variantes fonéticas LatAm, sondas de confusión (`a ce`, `ese`, `jota`),
     *   piezas, acciones, los 10 comandos, confirmaciones y `[unk]`.
     * - Al no cambiar en cada jugada, Vosk compila el FST UNA SOLA VEZ por sesión y reutiliza
     *   el `Recognizer` mediante `reset()` (< 1 ms) en lugar de recompilar 8–20 KB de FST en cada turno.
     * - Mantiene intacto el rechazo de jugadas ilegales y 0 sustituciones silenciosas.
     */
    private val cachedCompactRuntimeGrammarJson: String by lazy {
        val phrases = LinkedHashSet<String>()
        phrases.addAll(
            listOf(
                "peón", "caballo", "alfil", "torre", "dama", "reina", "rey",
                "a", "en", "por", "equis", "x", "con", "captura", "come", "toma", "mata", "mueve", "mover", "el", "la",
                "corona", "coronar", "coronación", "promociona", "promocionar", "promueve", "promover", "igual",
                "enroque", "enrocar", "enroque corto", "enroque largo", "enrocar corto", "enrocar largo",
                "enroque pequeño", "enroque grande", "cero cero", "cero cero cero",
                "al paso", "peón al paso", "captura al paso", "come al paso", "toma al paso",
                "peón come al paso", "peón captura al paso", "en passant",
                // Expresiones naturales pieza-por-pieza, elípticas y orden invertido (AUT-12G / AUT-12H)
                "peón por peón", "peón come peón", "peón captura peón", "peón por", "por peón",
                "por torre", "por caballo", "por alfil", "por dama",
                "por de cinco", "por e cuatro", "por ce cuatro", "por efe siete",
                "caballo por peón", "caballo come peón", "alfil captura caballo", "alfil por caballo",
                "dama por torre", "dama captura torre", "torre por torre", "torre por peón",
                "come la torre con el alfil", "come el peón con el caballo", "peón por peón en de cinco",
                "con el alfil", "con la dama", "con el caballo", "con la torre",
                "corto", "largo", "el caballo de ge", "el caballo de be", "el caballo de ce", "el caballo de efe",
                // Refuerzo específico columna g (AUT-12M): peón, capturas (gxf6) y piezas hacia/desde g
                "ge tres", "je tres", "ge cuatro", "je cuatro", "ge cinco", "ge seis",
                "peón ge tres", "peón ge cuatro",
                "ge por efe seis", "ge equis efe seis", "je por efe seis", "ge por hache seis", "peón ge por efe seis",
                "caballo ge tres", "alfil ge cinco", "dama ge cuatro", "torre ge uno",
                // Frases cortas de vocal inicial reforzadas (AUT-12H / AUT-12M)
                "a cuatro", "ah cuatro", "e uno", "e dos", "e tres", "e cuatro", "e cinco", "e seis", "e siete", "e ocho",
                "eh uno", "eh dos", "eh tres", "eh cuatro", "eh cinco", "eh seis", "eh siete", "eh ocho",
                "peón e tres",
                // Frases naturales frecuentes SIN preposición "a" (AUT-CHESSVOICE-12D Sección 2)
                "peón e cuatro", "peón de cuatro", "peón de cinco", "peón e cinco",
                "peón hache tres", "peón hache cuatro", "peón ce tres", "peón ce cuatro",
                "peón efe cuatro", "peón be tres", "peón ge tres", "peón a cuatro",
                "peón a e cuatro", "peón a de cuatro", "peón a ce cuatro", "peón a hache tres",
                "caballo efe tres", "caballo a efe tres", "caballo ce seis", "caballo ce tres", "caballo efe seis",
                "caballo de dos", "caballo de siete", "caballo e dos", "caballo e siete",
                "alfil be cinco", "alfil ce cuatro", "alfil e dos", "alfil e siete",
                "alfil efe cuatro", "alfil ge cinco", "alfil por ce cuatro", "alfil captura en ce cuatro", "alfil por efe siete",
                "dama hache cinco", "dama e dos", "dama de dos", "dama efe tres", "dama por de cinco",
                "torre e uno", "torre de uno", "torre e ocho", "torre ce uno", "torre efe uno",
                "rey efe dos", "rey ge uno", "rey e dos", "rey efe uno", "rey hache uno",
                // Correcciones directas frecuentes en confirmación ("No, hache tres")
                "no hache tres", "no ce tres", "no hache cuatro", "no ce cuatro",
                "no e cuatro", "no de cuatro", "no caballo efe tres", "no caballo ce seis",
                "no alfil be cinco", "no dama hache cinco", "quise decir",
                // Comandos naturales completos
                "nueva partida", "empezar nueva partida", "reiniciar partida",
                "retrocede", "retrocede la jugada", "retroceder", "retroceder jugada", "retroceder la jugada",
                "atrás", "volver atrás",
                "deshacer", "deshacer jugada", "deshacer la jugada",
                "adelanta", "adelantar", "adelanta la jugada", "rehacer", "rehacer jugada", "siguiente jugada",
                "corrige", "corregir", "corregir jugada", "me equivoqué",
                "repite", "repetir", "repetir jugada", "repite jugada", "repite la jugada",
                "repite la última jugada", "repite tu jugada", "última jugada",
                "pausa", "pausar", "pausar partida",
                "continúa", "continuar", "reanuda", "reanudar", "sigue",
                "de quién es el turno", "a quién le toca", "quién juega", "turno",
                "en qué jugada estamos", "qué jugada estamos", "qué jugada es", "número de jugada",
                "cuánto tiempo me queda", "cuánto tiempo queda", "tiempo",
                "abandonar", "abandonar partida", "me rindo",
                "ver posición", "mostrar posición", "ver tablero", "mostrar tablero",
                "ocultar posición", "esconder posición", "ocultar tablero", "esconder tablero",
                "pista", "dame una pista", "estado", "tablero",
                // Confirmaciones explícitas de Reina
                "sí", "si", "confirmo", "confirmar", "correcto", "afirmativo", "exacto", "así es",
                "no", "cancelar", "cancela", "negativo", "la primera", "la segunda"
            )
        )
        // Todas las 64 casillas con variantes fonéticas latinoamericanas
        for (file in 0..7) {
            for (rank in 0..7) {
                val sq = Square.of(file, rank)
                for (sqVar in squareVariants(sq)) {
                    phrases.add(sqVar)
                }
            }
        }
        // Sondas explícitas para confusiones fonéticas críticas ("a ce" sin fusionar, "ese", "jota")
        for (rankWord in RANK_WORDS) {
            phrases.add("a ce $rankWord")
            phrases.add("ese $rankWord")
            phrases.add("jota $rankWord")
        }
        // Notación algebraica abreviada de captura de peón (14 pares adyacentes × 4 verbos, FST compacto estático)
        val capVerbs = listOf("por", "equis", "come", "captura")
        for (f in 0..6) {
            val leftVars = listOf(FILE_WORDS[f]) + when (f) {
                1 -> listOf("ve")
                6 -> listOf("je")
                else -> emptyList()
            }
            val rightVars = listOf(FILE_WORDS[f + 1]) + when (f + 1) {
                1 -> listOf("ve")
                6 -> listOf("je")
                else -> emptyList()
            }
            for (v in capVerbs) {
                for (l in leftVars) {
                    phrases.add("$l $v ${FILE_WORDS[f + 1]}")
                }
                for (r in rightVars) {
                    phrases.add("$r $v ${FILE_WORDS[f]}")
                }
            }
        }
        phrases.add("[unk]")
        val escaped = phrases.joinToString(separator = ",") { p ->
            "\"${p.replace("\"", "")}\""
        }
        "[$escaped]"
    }

    fun buildCompactRuntimeChessGrammarJson(): String = cachedCompactRuntimeGrammarJson

    /**
     * Gramática compacta para respuestas de confirmación ("sí", "no", "cancelar", etc.).
     */
    /**
     * Gramática dedicada ultraligera (< 250 B) exclusivamente para la calibración guiada
     * de las 6 piezas y 8 letras aisladas (AUT-CHESSVOICE-12Q).
     * Incluye `ge`, `je`, `ce`, `se`, `de`, `che`, `hache`, `ache`, `torre` y variantes vocálicas
     * para que Vosk capture cada palabra/letra suelta sin exigir frases de 2 palabras.
     */
    fun buildIsolatedCalibrationGrammarJson(): String {
        val tokens = listOf(
            "peón", "caballo", "alfil", "torre", "dama", "rey",
            "a", "ah", "ha",
            "be", "ve",
            "ce", "se", "ese",
            "de",
            "e", "eh", "he",
            "efe",
            "ge", "je", "jota",
            "hache", "ache", "che",
            "[unk]"
        )
        return tokens.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
    }

    fun buildConfirmationGrammarJson(): String {
        val phrases = listOf(
            "sí", "si", "confirmo", "confirmar", "correcto", "afirmativo", "claro", "exacto", "así es",
            "la primera", "la segunda",
            "no", "cancelar", "cancela", "negativo", "anular", "corrige", "corregir", "repite", "repetir", "[unk]"
        )
        return phrases.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
    }

    /**
     * Genera un arreglo JSON estricto de frases y términos legales para Vosk según la posición real.
     * Incluye variantes fonéticas en español latinoamericano, comandos naturales y "[unk]" obligatorio
     * para rechazar ruido fuera de vocabulario sin forzar falsas jugadas.
     */
    fun buildVoskGrammarJson(
        board: ChessBoard,
        includeConfirmationPhrases: Boolean = false
    ): String {
        val phrases = LinkedHashSet<String>()
        val legal = board.legalMoves()
        var hasEnPassant = false

        for (move in legal) {
            if (move.isCastleKingSide) {
                phrases.add("enroque corto")
                phrases.add("enrocar corto")
                phrases.add("enroque pequeño")
                continue
            }
            if (move.isCastleQueenSide) {
                phrases.add("enroque largo")
                phrases.add("enrocar largo")
                phrases.add("enroque grande")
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
                    PieceType.QUEEN -> listOf("dama", "reina", "corona dama", "corona reina", "coronar dama")
                    PieceType.ROOK -> listOf("torre", "corona torre", "coronar torre")
                    PieceType.BISHOP -> listOf("alfil", "corona alfil", "coronar alfil")
                    PieceType.KNIGHT -> listOf("caballo", "corona caballo", "coronar caballo")
                    else -> emptyList()
                }
            } else {
                listOf("")
            }

            // Coordenadas completas ("e dos e cuatro", "de e dos a e cuatro")
            for (fv in fromVariants.take(2)) {
                for (tv in toVariants.take(2)) {
                    for (ps in promoSuffixes) {
                        val base = "$fv $tv"
                        phrases.add(if (ps.isEmpty()) base else "$base $ps")
                        val deBase = "de $fv a $tv"
                        phrases.add(if (ps.isEmpty()) deBase else "$deBase $ps")
                    }
                }
            }

            // Notación natural en español ("caballo efe tres", "peón a hache tres", "alfil captura en ce cuatro")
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
                            for (fw in FILE_VARIANTS[move.from.file].orEmpty().take(2)) {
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
                        for (fw in FILE_VARIANTS[move.from.file].orEmpty().take(2)) {
                            phrases.add("$pn $fw $tv")
                            if (isCapture) phrases.add("$pn $fw por $tv")
                        }
                        phrases.add("$pn ${RANK_WORDS[move.from.rank]} $tv")
                    }
                    for (fv in fromVariants.take(2)) {
                        for (tv in toVariants.take(2)) {
                            phrases.add("$pn $fv $tv")
                            phrases.add("$pn de $fv a $tv")
                        }
                    }
                }
            }
        }

        if (hasEnPassant) {
            phrases.add("al paso")
            phrases.add("peón al paso")
            phrases.add("captura al paso")
            phrases.add("come al paso")
            phrases.add("toma al paso")
        }

        // Comandos de control completos (AUT-CHESSVOICE-12 / AUT-12D / AUT-12F)
        phrases.addAll(
            listOf(
                "nueva partida",
                "retrocede",
                "retrocede la jugada",
                "retroceder",
                "retroceder jugada",
                "retroceder la jugada",
                "atrás",
                "volver atrás",
                "deshacer",
                "deshacer jugada",
                "deshacer la jugada",
                "adelanta",
                "adelantar",
                "adelanta la jugada",
                "rehacer",
                "rehacer jugada",
                "siguiente jugada",
                "corrige",
                "corregir",
                "corregir jugada",
                "me equivoqué",
                "repite",
                "repetir",
                "repetir jugada",
                "repite jugada",
                "repite la jugada",
                "repite la última jugada",
                "repite tu jugada",
                "última jugada",
                "pausa",
                "pausar",
                "pausar partida",
                "continúa",
                "continuar",
                "reanuda",
                "reanudar",
                "sigue",
                "de quién es el turno",
                "a quién le toca",
                "quién juega",
                "turno",
                "en qué jugada estamos",
                "qué jugada estamos",
                "qué jugada es",
                "número de jugada",
                "cuánto tiempo me queda",
                "cuánto tiempo queda",
                "tiempo",
                "abandonar",
                "abandonar partida",
                "me rindo",
                "ver posición",
                "mostrar posición",
                "ver tablero",
                "mostrar tablero",
                "ocultar posición",
                "esconder posición",
                "ocultar tablero",
                "esconder tablero",
                "pista",
                "dame una pista",
                "estado",
                "tablero"
            )
        )

        if (includeConfirmationPhrases) {
            phrases.addAll(
                listOf("sí", "si", "confirmo", "confirmar", "correcto", "exacto", "no", "cancelar", "cancela", "la primera", "la segunda")
            )
        }

        // AUT-CHESSVOICE-12B/12D: Vocabulario completo de las 64 casillas + variantes fonéticas LatAm
        // y sondas de confusión ("a ce uno..ocho", "ese uno..ocho", "jota uno..ocho") + piezas.
        // Evita que Vosk fuerce una jugada ilegal o "hache tres" hacia otra jugada legal distinta!
        phrases.addAll(
            listOf(
                "peón", "caballo", "alfil", "torre", "dama", "reina", "rey",
                "a", "en", "por", "captura", "come", "toma", "coronar", "coronación",
                "enroque corto", "enroque largo", "captura al paso", "al paso",
                "hache", "ache", "a che", "ce", "se", "ese", "be", "ve", "be larga", "ve corta",
                "de", "e", "efe", "ge", "je", "jota",
                "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho"
            )
        )
        for (file in 0..7) {
            for (rank in 0..7) {
                val sq = Square.of(file, rank)
                for (sqVar in squareVariants(sq)) {
                    phrases.add(sqVar)
                }
            }
        }
        // Sondas explícitas para detectar "a ce <fila>" sin confundirlo silenciosamente con "c<fila>"
        for (rankWord in RANK_WORDS) {
            phrases.add("a ce $rankWord")
            phrases.add("ese $rankWord")
            phrases.add("jota $rankWord")
        }

        phrases.add("[unk]")

        val escaped = phrases.joinToString(separator = ",") { p ->
            "\"${p.replace("\"", "")}\""
        }
        return "[$escaped]"
    }

    /**
     * Gramática específica para la calibración voluntaria de 10 frases cortas en español.
     * Incluye todas las 64 casillas, confusiones críticas y comandos para detectar con precisión
     * cómo pronuncia el usuario "hache", "ce", "efe", "de", "be", "ge".
     */
    fun buildCalibrationGrammarJson(): String =
        buildVoskGrammarJson(ChessBoard.initial(), includeConfirmationPhrases = true)

    private fun squareVariants(sq: Square): List<String> {
        val rank = RANK_WORDS[sq.rank]
        return FILE_VARIANTS[sq.file].orEmpty().map { fw -> "$fw $rank" }
    }
}

/**
 * Muestras cortas y voluntarias para calibración inteligente y verificación separada (AUT-CHESSVOICE-12D Sección 8).
 * - `quickItems` (10): calibración rápida natural sin "a" obligatorio (alias `items`).
 * - `advancedItems` (24): cobertura de columnas a–h, filas 1–8, todas las piezas, capturas, enroques, sí/no y comandos.
 * - `heldOutVerificationItems` (10): frases de verificación estrictamente separadas que NUNCA escriben en el perfil aprendido.
 */
data class VoiceCalibrationItem(
    val id: String,
    val promptPhrase: String,
    val canonicalTarget: String,
    val focusArea: String,
    val expectedUciOrCommand: String,
    val testFen: String = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
)

object VoiceCalibrationPrompts {
    private const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private const val MIDGAME_FEN = "r3k2r/ppp2ppp/2n1bn2/1B1pp3/4P3/2N2N2/PPP2PPP/R1BQK2R w KQkq - 0 7"
    private const val QUEEN_KING_FEN = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
    private const val QUEEN_ROOK_FEN = "r3k2r/pppp1ppp/2n2n2/4p3/2B1PP2/5N2/PPPP2PP/R3K2R w KQkq - 0 5"
    private const val CASTLED_ROOK_FEN = "r1bq1rk1/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/R1BQ1RK1 w - - 4 5"

    val quickItems: List<VoiceCalibrationItem> = listOf(
        VoiceCalibrationItem("cal_h3", "Hache tres", "hache tres", "Confusión hache vs ce", "h2h3", INITIAL_FEN),
        VoiceCalibrationItem("cal_c3", "Ce tres", "ce tres", "Confusión ce vs hache/ese", "c2c3", INITIAL_FEN),
        VoiceCalibrationItem("cal_f3", "Caballo efe tres", "caballo efe tres", "Pieza + columna efe (sin 'a')", "g1f3", INITIAL_FEN),
        VoiceCalibrationItem("cal_d4", "De cuatro", "de cuatro", "Columna de vs efe/e", "d2d4", INITIAL_FEN),
        VoiceCalibrationItem("cal_e4", "E cuatro", "e cuatro", "Casilla directa corta", "e2e4", INITIAL_FEN),
        VoiceCalibrationItem("cal_b3", "Be tres", "be tres", "Pronunciación be / ve", "b2b3", INITIAL_FEN),
        VoiceCalibrationItem("cal_g3", "Ge tres", "ge tres", "Confusión ge vs jota", "g2g3", INITIAL_FEN),
        VoiceCalibrationItem("cal_a4", "A cuatro", "a cuatro", "Vocal inicial a", "a2a4", INITIAL_FEN),
        VoiceCalibrationItem("cal_yes", "Sí", "sí", "Confirmación hablada Reina", "CONFIRM_YES", INITIAL_FEN),
        VoiceCalibrationItem("cal_undo", "Retrocede", "retrocede", "Comando de retroceso", "UNDO_MOVE", INITIAL_FEN)
    )

    /** Alias retrocompatible para la calibración rápida de 10 muestras. */
    val items: List<VoiceCalibrationItem> get() = quickItems

    val advancedItems: List<VoiceCalibrationItem> = listOf(
        VoiceCalibrationItem("adv_e4", "E cuatro", "e cuatro", "Columna e + fila 4", "e2e4", INITIAL_FEN),
        VoiceCalibrationItem("adv_d4", "De cuatro", "de cuatro", "Columna de + fila 4", "d2d4", INITIAL_FEN),
        VoiceCalibrationItem("adv_h3", "Hache tres", "hache tres", "Confusión hache vs ce", "h2h3", INITIAL_FEN),
        VoiceCalibrationItem("adv_h4", "Hache cuatro", "hache cuatro", "Hache + fila 4", "h2h4", INITIAL_FEN),
        VoiceCalibrationItem("adv_c3", "Ce tres", "ce tres", "Columna ce vs hache/ese", "c2c3", INITIAL_FEN),
        VoiceCalibrationItem("adv_a4", "A cuatro", "a cuatro", "Columna a + fila 4", "a2a4", INITIAL_FEN),
        VoiceCalibrationItem("adv_b3", "Be tres", "be tres", "Columna be/ve + fila 3", "b2b3", INITIAL_FEN),
        VoiceCalibrationItem("adv_g3", "Ge tres", "ge tres", "Columna ge vs jota", "g2g3", INITIAL_FEN),
        VoiceCalibrationItem("adv_nf3", "Caballo efe tres", "caballo efe tres", "Caballo + efe + 3", "g1f3", INITIAL_FEN),
        VoiceCalibrationItem("adv_nc3", "Caballo ce tres", "caballo ce tres", "Caballo + ce + 3", "b1c3", INITIAL_FEN),
        VoiceCalibrationItem("adv_bb5", "Alfil be cinco", "alfil be cinco", "Alfil + be + 5", "f1b5", QUEEN_KING_FEN),
        VoiceCalibrationItem("adv_qh5", "Dama hache cinco", "dama hache cinco", "Dama + hache + 5", "d1h5", QUEEN_KING_FEN),
        VoiceCalibrationItem("adv_re1", "Torre e uno", "torre e uno", "Torre + e + 1", "f1e1", CASTLED_ROOK_FEN),
        VoiceCalibrationItem("adv_kf2", "Rey efe dos", "rey efe dos", "Rey + efe + 2", "e1f2", QUEEN_ROOK_FEN),
        VoiceCalibrationItem("adv_cap", "Peón por de cinco", "peón por de cinco", "Captura natural", "e4d5", MIDGAME_FEN),
        VoiceCalibrationItem("adv_oo", "Enroque corto", "enroque corto", "Enroque flanco rey", "e1g1", QUEEN_ROOK_FEN),
        VoiceCalibrationItem("adv_ooo", "Enroque largo", "enroque largo", "Enroque flanco dama", "e1c1", QUEEN_ROOK_FEN),
        VoiceCalibrationItem("adv_yes", "Sí", "sí", "Confirmar jugada", "CONFIRM_YES", INITIAL_FEN),
        VoiceCalibrationItem("adv_no", "No", "no", "Rechazar jugada", "CONFIRM_NO", INITIAL_FEN),
        VoiceCalibrationItem("adv_undo", "Retrocede", "retrocede", "Comando retrocede", "UNDO_MOVE", INITIAL_FEN),
        VoiceCalibrationItem("adv_redo", "Adelanta", "adelanta", "Comando adelanta", "REDO_MOVE", INITIAL_FEN),
        VoiceCalibrationItem("adv_repeat", "Repite", "repite", "Comando repite", "REPEAT_LAST_MOVE", INITIAL_FEN),
        VoiceCalibrationItem("adv_pause", "Pausa", "pausa", "Comando pausa", "PAUSE_GAME", INITIAL_FEN),
        VoiceCalibrationItem("adv_move_num", "Qué jugada estamos", "qué jugada estamos", "Consulta de jugada", "QUERY_MOVE_NUMBER", INITIAL_FEN)
    )

    /**
     * Conjunto de verificación estrictamente separado (held-out) para medir mejora real
     * sin contaminar ni sobreajustar el perfil aprendido (AUT-CHESSVOICE-12D Sección 8).
     */
    val heldOutVerificationItems: List<VoiceCalibrationItem> = listOf(
        VoiceCalibrationItem("ver_a3", "A tres", "a tres", "Verificación columna a", "a2a3", INITIAL_FEN),
        VoiceCalibrationItem("ver_b4", "Be cuatro", "be cuatro", "Verificación columna be", "b2b4", INITIAL_FEN),
        VoiceCalibrationItem("ver_c4", "Ce cuatro", "ce cuatro", "Verificación columna ce", "c2c4", INITIAL_FEN),
        VoiceCalibrationItem("ver_d3", "De tres", "de tres", "Verificación columna de", "d2d3", INITIAL_FEN),
        VoiceCalibrationItem("ver_e3", "E tres", "e tres", "Verificación columna e", "e2e3", INITIAL_FEN),
        VoiceCalibrationItem("ver_f4", "Efe cuatro", "efe cuatro", "Verificación columna efe", "f2f4", INITIAL_FEN),
        VoiceCalibrationItem("ver_g4", "Ge cuatro", "ge cuatro", "Verificación columna ge", "g2g4", INITIAL_FEN),
        VoiceCalibrationItem("ver_h4", "Hache cuatro", "hache cuatro", "Verificación columna hache", "h2h4", INITIAL_FEN),
        VoiceCalibrationItem("ver_nh3", "Caballo hache tres", "caballo hache tres", "Verificación pieza + hache", "g1h3", INITIAL_FEN),
        VoiceCalibrationItem("ver_resume", "Continúa", "continúa", "Verificación comando continúa", "RESUME_GAME", INITIAL_FEN)
    )
}

object SpanishChessVoiceParser {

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

    // Pares de columnas fonéticamente confusables en español latinoamericano
    private val CONFUSABLE_FILE_GROUPS: List<Set<Int>> = listOf(
        setOf(7, 2),       // hache/ache/che (7) vs a ce / ce (2)
        setOf(5, 3, 4),    // efe (5), de (3), e (4)
        setOf(1, 3),       // be/ve (1) vs de (3)
        setOf(2, 4),       // ce/ese (2) vs e (4)
        setOf(6, 4),       // ge/je (6) vs e/he (4)
        setOf(6, 5),       // ge/je (6) vs efe (5)
        setOf(6, 2)        // ge/je (6) vs ce/se (2)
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
        "avanza", "avanzar", "el", "la", "mi", "un", "una"
    )

    private val FILLER_WORDS = setOf(
        "a", "al", "la", "el", "en", "de", "del", "desde", "hasta", "con", "hacia", "por", "para",
        "corona", "coronar", "coronacion", "igual", "promociona", "promocionar", "promocion", "pide",
        "jaque", "mate", "muevo", "mover", "mueve", "juego", "jugar", "juega",
        "captura", "capturar", "capturo", "toma", "tomar", "como", "come", "comer", "mata", "matar",
        "casilla", "columna", "fila", "pieza", "larga", "grande", "corta", "chica", "mi", "su"
    )

    private val CAPTURE_CUES = setOf("captura", "capturar", "capturo", "come", "comer", "como", "toma", "tomar", "tomo", "mata", "matar", "mato", "por", "equis", "x")

    /**
     * Entrada N-best oficial de AUT-CHESSVOICE-12D:
     * 1) Reordena/evalúa alternativas N-best con el perfil local (`LocalPronunciationLearner`) SIN
     *    imponer sustituciones globales ciegas sobre otra casilla legal válida (p. ej. si el usuario
     *    corrigió "ce tres -> hache tres", un futuro "ce tres" legal pide confirmación segura en lugar
     *    de sobrescribir `c3` silenciosamente).
     * 2) Si la hipótesis #1 es ambigua/ruidosa ("a ce tres", "ese cuatro") y existe corrección confirmada,
     *    aplica la preferencia del usuario manteniendo validación legal estricta.
     * 3) NUNCA ejecuta silenciosamente otra jugada solo porque sea legal:
     *    - Si la hipótesis #1 es una jugada explícita pero ILEGAL -> devuelve `MoveAttempt(Invalid, explicación)`!
     *    - Si existe confusión fonética o empate cercano entre columnas confusables -> devuelve `NeedsConfirmation`!
     */
    fun parseWithAlternatives(
        board: ChessBoard,
        hypotheses: List<AsrHypothesis>,
        moveNumber: Int = 1,
        learner: LocalPronunciationLearner? = null,
        calibrationProfile: VoiceCalibrationProfile? = null
    ): VoiceUtteranceOutcome {
        val cleaned = hypotheses
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotBlank() && it.text != "[unk]" && it.text.lowercase(Locale.ROOT) != "unk" }
        if (cleaned.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        val top = cleaned.first()

        // 1) Evaluar hipótesis #1 primero para saber si ya representa una jugada legal válida o un comando
        val topOutcome = parseSingle(board, top.text, moveNumber, allowPhoneticPrompts = true)

        // 1b) AUT-CHESSVOICE-12K: Si hipótesis #1 fue Unrecognized (fragmento incompleto como "tres" o "cuatro")
        //     y existen otras alternativas N-best cuya masa agregada literal YA alcanza el consenso estricto
        //     (>= 0.55f, gap >= 0.15f, >= 2 variantes concordantes), devolver esa jugada legal directamente
        //     ANTES de aplicar cualquier corrección aprendida sobre el fragmento parcial ("tres" -> "c2c3").
        if (topOutcome is VoiceUtteranceOutcome.Unrecognized && cleaned.size > 1) {
            val (massByMove, countByMove) = aggregateMoveConfidenceMass(board, cleaned, moveNumber)
            val ranked = massByMove.entries.sortedByDescending { it.value }
            if (ranked.isNotEmpty()) {
                val best = ranked[0]
                val rivalMass = ranked.getOrNull(1)?.value ?: 0f
                val gap = best.value - rivalMass
                val agreeing = countByMove[best.key] ?: 1
                if (gap >= 0.15f && ((agreeing >= 2 && best.value >= 0.55f) || best.value >= 0.60f)) {
                    return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(best.key))
                }
            }
        }

        // 2) Aplicar perfil local con protección no-global (AUT-CHESSVOICE-12D Sección 7)
        //    AUT-CHESSVOICE-12J: NUNCA dejar que una preferencia aprendida previa degrade una jugada
        //    legal inequívoca cuando la certeza de Vosk es alta (>= 0.90f sin rival cercano) ni cuando
        //    múltiples variantes fonéticas equivalentes en N-best ya dominan el umbral estricto (0.55f / gap 0.15f).
        val learnedRewrite = learner?.applyLearnedCorrection(top.text)
        if (learnedRewrite != null) {
            val learnedOutcome = parseSingle(board, learnedRewrite, moveNumber, allowPhoneticPrompts = false)
            when {
                // Si la hipótesis #1 era ambigua/fonética/no reconocida o ilegal, aplicar la preferencia aprendida
                topOutcome is VoiceUtteranceOutcome.NeedsConfirmation ||
                    topOutcome is VoiceUtteranceOutcome.Unrecognized ||
                    (topOutcome is VoiceUtteranceOutcome.MoveAttempt && topOutcome.resolution is MoveResolution.Invalid) -> {
                    if (learnedOutcome !is VoiceUtteranceOutcome.Unrecognized) {
                        return learnedOutcome
                    }
                }
                // Si la hipótesis #1 ya era una jugada legal distinta a la aprendida (p. ej. ce tres vs hache tres),
                // respetar la evidencia acústica clara; solo pedir confirmación si existe duda real.
                topOutcome is VoiceUtteranceOutcome.MoveAttempt &&
                    topOutcome.resolution is MoveResolution.Resolved &&
                    learnedOutcome is VoiceUtteranceOutcome.MoveAttempt &&
                    learnedOutcome.resolution is MoveResolution.Resolved &&
                    topOutcome.resolution.move != learnedOutcome.resolution.move -> {
                    val literalMove = topOutcome.resolution.move
                    val (aggregatedMass, agreeingCount) = aggregateMoveConfidenceMass(board, cleaned, moveNumber)
                    val literalMass = aggregatedMass[literalMove] ?: top.confidence
                    val bestRivalMass = aggregatedMass.entries
                        .filter { it.key != literalMove }
                        .maxOfOrNull { it.value } ?: 0f
                    val literalAgreeing = agreeingCount[literalMove] ?: 1
                    val highCertaintyUnique = NaturalChessIntentResolver.isHighConfidenceUniqueMatch(
                        topConfidence = top.confidence,
                        aggregatedMassByMove = aggregatedMass,
                        primaryMove = literalMove
                    )
                    val nBestConsensusDominates = literalAgreeing >= 2 &&
                        literalMass >= 0.55f &&
                        (literalMass - bestRivalMass) >= 0.15f
                    if (!highCertaintyUnique && !nBestConsensusDominates) {
                        val preferredMove = learnedOutcome.resolution.move
                        val pPref = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, preferredMove)
                        val pLit = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, literalMove)
                        return VoiceUtteranceOutcome.NeedsConfirmation(
                            spokenInput = top.text,
                            candidates = listOf(preferredMove, literalMove),
                            confirmationPrompt = "¿${pPref.replaceFirstChar { it.uppercaseChar() }} o $pLit?",
                            confusionTag = "learned_preference_confirm"
                        )
                    }
                }
            }
        }

        // Comandos, confirmación fonética o jugada ambigua se devuelven directamente sin sustituir
        if (topOutcome is VoiceUtteranceOutcome.Command ||
            topOutcome is VoiceUtteranceOutcome.NeedsConfirmation
        ) {
            return topOutcome
        }

        // REGLA ESTRICTA ANTI-SUSTITUCIÓN SILENCIOSA:
        // Si la hipótesis #1 ya se interpretó como una jugada de ajedrez concreta pero es ILEGAL
        // (p. ej. "peón e cinco" en jugada 1), NO saltamos a la hipótesis #2 solo porque #2 sea legal.
        // AUT-CHESSVOICE-12O: EXCEPCIÓN SEGURA Y DETERMINISTA para confusiones fonéticas del N-best
        // (d vs b/v, g/j vs c/s, h/che vs c/s): si en el N-best existe EXACTAMENTE UNA jugada legal
        // de la misma pieza/captura/fila cuya columna es fonéticamente confusable con la hipótesis #1
        // ilegal y la masa agregada del grupo alcanza el umbral estricto (>= 0.55f, gap >= 0.15f),
        // se resuelve directamente esa única jugada legal.
        if (topOutcome is VoiceUtteranceOutcome.MoveAttempt && topOutcome.resolution is MoveResolution.Invalid) {
            val topSig = extractConfusableTargetSig(board, top.text)
            if (topSig != null && cleaned.size > 1 && top.confidence < 0.55f) {
                val (massByMove, _) = aggregateMoveConfidenceMass(board, cleaned, moveNumber, calibrationProfile)
                val ranked = massByMove.entries.sortedByDescending { it.value }
                if (ranked.isNotEmpty()) {
                    val best = ranked[0]
                    val bestMove = best.key
                    val rivalMass = ranked.getOrNull(1)?.value ?: 0f
                    val gap = best.value - rivalMass
                    val matchesTopConfusableGroup = moveMatchesConfusableSig(board, bestMove, topSig)
                    if (matchesTopConfusableGroup && best.value >= 0.55f && gap >= 0.15f) {
                        return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(bestMove))
                    }
                }
            }
            // AUT-CHESSVOICE-12P: Desempate seguro guiado por VoiceCalibrationProfile cuando la hipótesis #1
            // ilegal coincide con un alias confusable calibrado por el usuario y existe EXACTAMENTE una jugada
            // legal compatible en el tablero dentro de ese grupo confusable.
            if (topSig != null && calibrationProfile?.isCalibrated == true && calibrationProfile.aliasMap.isNotEmpty()) {
                val topFileTok = mergeMultiWordLetters(normalizeText(top.text))
                    .split(Regex("\\s+")).filter { it.isNotBlank() }
                    .let { it.getOrNull(it.size - 2) }
                val calibratedTargetTok = topFileTok?.let { calibrationProfile.resolveConfusableFileAlias(it) }
                val calibratedFileIdx = calibratedTargetTok?.let { FILE_MAP[it] }
                if (calibratedFileIdx != null && areFilesConfusable(topSig.targetFile, calibratedFileIdx)) {
                    val legalMatches = board.legalMoves().filter { m ->
                        val p = board.pieceAt(m.from)?.type ?: return@filter false
                        val isCap = board.pieceAt(m.to) != null || m.isEnPassant
                        p == topSig.pieceType && isCap == topSig.isCapture &&
                            m.to.rank == topSig.targetRank && m.to.file == calibratedFileIdx
                    }
                    if (legalMatches.size == 1 && cleaned.size > 1) {
                        val (massByMove, _) = aggregateMoveConfidenceMass(board, cleaned, moveNumber, calibrationProfile)
                        val m = legalMatches[0]
                        val mMass = massByMove[m] ?: 0f
                        val rival = massByMove.entries.filter { it.key != m }.maxOfOrNull { it.value } ?: 0f
                        if (mMass >= 0.55f && (mMass - rival) >= 0.15f) {
                            return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(m))
                        }
                    }
                }
            }
            val altConfusable = findConfusableLegalAlternative(board, top, cleaned.drop(1), moveNumber, learner)
            if (altConfusable != null) {
                val spokenAlt = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, altConfusable)
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = top.text,
                    candidates = listOf(altConfusable),
                    confirmationPrompt = "Esa jugada no es posible. ¿Quisiste decir $spokenAlt?",
                    confusionTag = "nbest_illegal_vs_phonetic"
                )
            }
            return topOutcome
        }

        // Si hipótesis #1 resolvió una jugada legal, verificar si una alternativa N-best cercana
        // (incluyendo bonificación acotada del perfil aprendido) propone otra jugada legal confusable.
        if (topOutcome is VoiceUtteranceOutcome.MoveAttempt && topOutcome.resolution is MoveResolution.Resolved) {
            val topMove = topOutcome.resolution.move
            // AUT-CHESSVOICE-12O: Si top-1 es una casilla desnuda de peón ("ce tres") que SOLO resolvió
            // a una pieza (p. ej. dama h8c3) vía fallback anyPieceRes, pero en el N-best disperso (<0.55f)
            // existe una ÚNICA jugada legal de PEÓN en un grupo confusable ("ge tres"/"je tres" -> g2g3),
            // priorizar esa única jugada legal de peón si alcanza >= 0.55f y gap >= 0.15f.
            if (cleaned.size > 1 && top.confidence < 0.55f &&
                board.pieceAt(topMove.from)?.type != PieceType.PAWN
            ) {
                val topSig = extractConfusableTargetSig(board, top.text)
                if (topSig != null && topSig.pieceType == PieceType.PAWN && !topSig.isCapture) {
                    val (massByMove, _) = aggregateMoveConfidenceMass(board, cleaned, moveNumber)
                    val rankedPawns = massByMove.entries
                        .filter { (m, _) -> board.pieceAt(m.from)?.type == PieceType.PAWN && moveMatchesConfusableSig(board, m, topSig) }
                        .sortedByDescending { it.value }
                    if (rankedPawns.size == 1) {
                        val bestPawn = rankedPawns[0]
                        val otherMass = massByMove.entries
                            .filter { it.key != bestPawn.key }
                            .maxOfOrNull { it.value } ?: 0f
                        if (bestPawn.value >= 0.55f && (bestPawn.value - otherMass) >= 0.15f) {
                            return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(bestPawn.key))
                        }
                    }
                }
            }
            val rivalMove = findCloseConfusableLegalMove(board, top, topMove, cleaned.drop(1), moveNumber, learner)
            if (rivalMove != null) {
                val p1 = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, topMove)
                val p2 = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, rivalMove)
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = top.text,
                    candidates = listOf(topMove, rivalMove),
                    confirmationPrompt = "¿${p1.replaceFirstChar { it.uppercaseChar() }} o $p2?",
                    confusionTag = "nbest_phonetic_tie"
                )
            }
            return topOutcome
        }

        // Si hipótesis #1 fue Unrecognized (fragmento parcial como "tres" o "cuatro"),
        // AUT-CHESSVOICE-12K: PRIMERO agregar la masa probabilística N-best de TODAS las alternativas
        // literales válidas (p. ej. "tres"=0.35, "e tres"=0.34, "eh tres"=0.31 -> e2e3 = 0.65).
        // Así jamás permitimos que un rewrite antiguo/contaminado del aprendiz desvíe "e tres" a "c2c3".
        if (topOutcome is VoiceUtteranceOutcome.Unrecognized && cleaned.size > 1) {
            val (massByMove, countByMove) = aggregateMoveConfidenceMass(board, cleaned, moveNumber)
            val ranked = massByMove.entries.sortedByDescending { it.value }
            if (ranked.isNotEmpty()) {
                val best = ranked[0]
                val rivalMass = ranked.getOrNull(1)?.value ?: 0f
                val gap = best.value - rivalMass
                val agreeing = countByMove[best.key] ?: 1
                if (gap >= 0.15f && ((agreeing >= 2 && best.value >= 0.55f) || best.value >= 0.60f)) {
                    return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(best.key))
                }
                val bestMove = best.key
                val question = ChessMoveSpeechFormatter.formatConfirmationQuestion(board, bestMove)
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = top.text,
                    candidates = listOf(bestMove),
                    confirmationPrompt = question,
                    confusionTag = "nbest_fallback_confirm"
                )
            }
            for (alt in cleaned.drop(1)) {
                val altOut = parseSingle(board, alt.text, moveNumber, allowPhoneticPrompts = true)
                when (altOut) {
                    is VoiceUtteranceOutcome.Command -> return altOut
                    is VoiceUtteranceOutcome.NeedsConfirmation -> return altOut
                    else -> Unit
                }
            }
        }

        return topOutcome
    }

    /**
     * Interpreta la respuesta del usuario mientras Reina espera confirmación de una jugada pendiente
     * (AUT-CHESSVOICE-12D Secciones 4 y 6).
     * Soporta: "Sí", "Correcto", "Confirmo", "No", "Corrige", "Cancela", "Repite",
     * "La primera / La segunda", y correcciones directas en una sola frase como "No, hache tres".
     */
    fun parseConfirmationResponse(
        board: ChessBoard,
        hypotheses: List<AsrHypothesis>,
        moveNumber: Int = 1,
        learner: LocalPronunciationLearner? = null
    ): ConfirmationResponse {
        val cleaned = hypotheses
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotBlank() && it.text != "[unk]" && it.text.lowercase(Locale.ROOT) != "unk" }
        if (cleaned.isEmpty()) return ConfirmationResponse.Unrecognized

        val topRaw = cleaned.first().text
        val norm = normalizeText(topRaw)
        if (norm.isBlank()) return ConfirmationResponse.Unrecognized

        // 1) Selección explícita de opción en confirmaciones con 2 candidatos
        if (norm == "la primera" || norm == "primera" || norm == "opcion uno") {
            return ConfirmationResponse.SelectCandidateIndex(0)
        }
        if (norm == "la segunda" || norm == "segunda" || norm == "opcion dos") {
            return ConfirmationResponse.SelectCandidateIndex(1)
        }

        // 2) Aceptación pura
        if (norm in setOf("si", "si confirmo", "confirmo", "confirmar", "correcto", "afirmativo", "claro", "dale", "exacto", "asi es", "vale", "ok")) {
            return ConfirmationResponse.Accept
        }

        // 3) Repetir la pregunta de Reina
        if (norm in setOf("repite", "repetir", "repiteme", "repite la pregunta", "que dijiste")) {
            return ConfirmationResponse.RepeatQuestion
        }

        // 4) Cancelación explícita
        if (norm in setOf("cancela", "cancelar", "anular", "anula", "olvidalo", "no cancelar")) {
            return ConfirmationResponse.Cancel
        }

        // 5) Rechazo puro sin corrección adjunta
        if (norm in setOf("no", "negativo", "incorrecto", "mal", "corrige", "corregir", "me equivoque")) {
            return ConfirmationResponse.RejectOnly
        }

        // 6) Corrección directa con prefijo ("No, hache tres", "Corrige caballo efe tres", "Quise decir de cuatro")
        val correctionPrefixRegex = Regex(
            "^(?:no\\s+(?:es\\s+|era\\s+|quise\\s+decir\\s+|digo\\s+|mejor\\s+)?|" +
                "corrige\\s+|corregir\\s+|quise\\s+decir\\s+|digo\\s+|mejor\\s+|era\\s+)(.+)$"
        )
        val prefixMatch = correctionPrefixRegex.matchEntire(norm)
        if (prefixMatch != null) {
            val remainder = prefixMatch.groupValues[1].trim()
            if (remainder.isNotBlank()) {
                val strippedHyps = buildList {
                    add(AsrHypothesis(remainder, cleaned.first().confidence))
                    for (alt in cleaned.drop(1)) {
                        val altNorm = normalizeText(alt.text)
                        val altRem = correctionPrefixRegex.matchEntire(altNorm)?.groupValues?.get(1)?.trim() ?: alt.text
                        if (altRem.isNotBlank()) add(AsrHypothesis(altRem, alt.confidence))
                    }
                }
                val parsed = parseWithAlternatives(board, strippedHyps, moveNumber, learner)
                return when {
                    parsed is VoiceUtteranceOutcome.Command && parsed.command == VoiceCommand.CONFIRM_NO ->
                        ConfirmationResponse.Cancel
                    parsed is VoiceUtteranceOutcome.Command && parsed.command == VoiceCommand.REPEAT_LAST_MOVE ->
                        ConfirmationResponse.RepeatQuestion
                    parsed !is VoiceUtteranceOutcome.Unrecognized ->
                        ConfirmationResponse.DirectCorrection(remainder, parsed)
                    else -> ConfirmationResponse.RejectOnly
                }
            }
        }

        // 7) Si el usuario pronuncia directamente otra jugada o comando sin decir "no" antes
        val directOutcome = parseWithAlternatives(board, cleaned, moveNumber, learner)
        return when (directOutcome) {
            is VoiceUtteranceOutcome.Command -> when (directOutcome.command) {
                VoiceCommand.CONFIRM_YES -> ConfirmationResponse.Accept
                VoiceCommand.CONFIRM_NO -> ConfirmationResponse.Cancel
                VoiceCommand.CORRECT_MOVE -> ConfirmationResponse.RejectOnly
                VoiceCommand.REPEAT_LAST_MOVE -> ConfirmationResponse.RepeatQuestion
                else -> ConfirmationResponse.DirectCorrection(topRaw, directOutcome)
            }
            is VoiceUtteranceOutcome.MoveAttempt,
            is VoiceUtteranceOutcome.NeedsConfirmation ->
                ConfirmationResponse.DirectCorrection(topRaw, directOutcome)
            VoiceUtteranceOutcome.Unrecognized -> ConfirmationResponse.Unrecognized
        }
    }

    /**
     * Determina si una jugada reconocida por voz debe pasar por confirmación o repetición
     * según el modo configurado (`SMART_CONFIRM` [predeterminado], `DIRECT_MODE`, `ALWAYS_CONFIRM`)
     * agregando la masa probabilística N-best por jugada canónica para evitar confirmaciones
     * innecesarias cuando varias variantes ("caballo efe tres" + "caballo a efe tres") coinciden
     * en la MISMA jugada legal (AUT-CHESSVOICE-12E).
     */
    fun shouldAskConfirmationForVoiceMove(
        mode: VoiceConfirmationMode,
        outcome: VoiceUtteranceOutcome,
        hypotheses: List<AsrHypothesis>,
        board: ChessBoard? = null
    ): Boolean {
        if (outcome is VoiceUtteranceOutcome.NeedsConfirmation) return true
        if (outcome !is VoiceUtteranceOutcome.MoveAttempt) return false
        val resolvedMove = (outcome.resolution as? MoveResolution.Resolved)?.move ?: return false

        if (mode == VoiceConfirmationMode.ALWAYS_CONFIRM) return true

        val (resolvedMass, bestRivalMass) = computeMoveConfidenceMass(board, resolvedMove, hypotheses)
        val gap = resolvedMass - bestRivalMass
        val topNorm = normalizeText(hypotheses.firstOrNull()?.text.orEmpty())
        val topMerged = mergeMultiWordLetters(topNorm)
        // Protección anti-falsa-activación (AUT-12H / AUT-12K): expresiones elípticas muy cortas
        // ("corto", "largo") o parciales `<pieza> <columna>` ("alfil ce", "caballo efe")
        // exigen evidencia acústica más alta (>= 0.72f).
        val isSingleWordAmbientRisk = topNorm in setOf("corto", "largo")
        val isPartialPieceFile = NaturalChessIntentResolver.isPartialPieceFileQuery(topMerged)

        return when (mode) {
            VoiceConfirmationMode.ALWAYS_CONFIRM -> true
            VoiceConfirmationMode.SMART_CONFIRM -> {
                if (isSingleWordAmbientRisk) return resolvedMass < 0.72f || gap < 0.20f
                if (isPartialPieceFile) return resolvedMass < 0.72f || gap < 0.15f
                resolvedMass < 0.58f || gap < 0.18f
            }
            VoiceConfirmationMode.DIRECT_MODE -> {
                if (isSingleWordAmbientRisk) return resolvedMass < 0.72f || gap < 0.20f
                if (isPartialPieceFile) return resolvedMass < 0.72f || gap < 0.15f
                // Conserva el umbral de seguridad estricto (0.55f / gap 0.15f); la mejora de
                // "e tres"/"e cuatro"/"peón por peón" proviene de VAD, gramática y agregación N-best.
                resolvedMass < 0.55f || gap < 0.15f
            }
        }
    }

    /**
     * AUT-CHESSVOICE-12J / 12O: Agrega la masa probabilística N-best por jugada legal canónica:
     * 1) Suma variantes fonéticamente equivalentes (p. ej. "e tres" 0.34 + "eh tres" 0.32 = 0.66 -> e2e3).
     * 2) Para hipótesis ilegales que caen en un grupo fonéticamente confusable (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`,
     *    `h`/`che`↔`c`/`s`), solo suma su masa a la jugada legal correspondiente si en la propia lista N-best
     *    hay EXACTAMENTE UNA jugada legal compatible (misma pieza, captura, fila y columna confusable).
     *    Si hay 2+ jugadas legales competidoras o 0 en el N-best, NO mezcla ni adivina.
     */
    internal fun aggregateMoveConfidenceMass(
        board: ChessBoard,
        hypotheses: List<AsrHypothesis>,
        moveNumber: Int = 1,
        calibrationProfile: VoiceCalibrationProfile? = null
    ): Pair<Map<Move, Float>, Map<Move, Int>> {
        val massByMove = LinkedHashMap<Move, Float>()
        val countByMove = LinkedHashMap<Move, Int>()
        val invalidCandidates = ArrayList<Pair<AsrHypothesis, ConfusableTargetSig>>()
        val fallbackNonPawnCandidates = ArrayList<Triple<AsrHypothesis, Move, ConfusableTargetSig>>()
        val topFive = hypotheses.take(5)
        for (hyp in topFive) {
            if (hyp.text.isBlank() || hyp.text == "[unk]") continue
            val out = parseSingle(board, hyp.text, moveNumber, allowPhoneticPrompts = false)
            if (out is VoiceUtteranceOutcome.MoveAttempt && out.resolution is MoveResolution.Resolved) {
                val m = out.resolution.move
                val sig = extractConfusableTargetSig(board, hyp.text)
                val resolvedPiece = board.pieceAt(m.from)?.type
                if (sig != null && sig.pieceType == PieceType.PAWN && !sig.isCapture && resolvedPiece != PieceType.PAWN) {
                    // Casilla desnuda de peón que cayó en fallback de pieza (p. ej. "ce tres" -> dama h8c3)
                    fallbackNonPawnCandidates.add(Triple(hyp, m, sig))
                }
                massByMove[m] = (massByMove[m] ?: 0f) + hyp.confidence
                countByMove[m] = (countByMove[m] ?: 0) + 1
            } else if (out is VoiceUtteranceOutcome.MoveAttempt && out.resolution is MoveResolution.Invalid) {
                extractConfusableTargetSig(board, hyp.text)?.let { sig ->
                    invalidCandidates.add(hyp to sig)
                }
            }
        }
        // Paso 2a (AUT-12O): si una casilla desnuda ("ce tres") solo cayó a fallback de pieza (Qh8-c3)
        // y en la MISMA lista N-best hay exactamente UNA jugada legal de PEÓN confusable (g2g3),
        // transferir la masa acústica a esa jugada legal de peón.
        if (fallbackNonPawnCandidates.isNotEmpty()) {
            val legalPawnMoves = massByMove.keys.filter { board.pieceAt(it.from)?.type == PieceType.PAWN }
            for ((hyp, fallbackMove, sig) in fallbackNonPawnCandidates) {
                val matchingPawns = legalPawnMoves.filter { moveMatchesConfusableSig(board, it, sig) }
                if (matchingPawns.size == 1) {
                    val target = matchingPawns[0]
                    massByMove[fallbackMove] = ((massByMove[fallbackMove] ?: 0f) - hyp.confidence).coerceAtLeast(0f)
                    if ((massByMove[fallbackMove] ?: 0f) <= 0.0001f) {
                        massByMove.remove(fallbackMove)
                        countByMove.remove(fallbackMove)
                    }
                    massByMove[target] = (massByMove[target] ?: 0f) + hyp.confidence
                    countByMove[target] = (countByMove[target] ?: 0) + 1
                }
            }
        }
        // Paso 2b (AUT-12O / AUT-12P): reasignar masa de hipótesis ilegales confusables SOLO si hay exactamente
        // UNA jugada legal ya presente en el N-best que coincida en pieza/captura/fila y columna confusable.
        // Si el perfil calibrado (`VoiceCalibrationProfile`) mapea explícitamente esa columna ilegal hacia la
        // columna de esa única jugada legal, refuerza la evidencia sin alterar el umbral 0.55f / gap 0.15f.
        if (massByMove.isNotEmpty() && invalidCandidates.isNotEmpty()) {
            val literalLegalMoves = massByMove.keys.toList()
            for ((hyp, sig) in invalidCandidates) {
                val matching = literalLegalMoves.filter { move -> moveMatchesConfusableSig(board, move, sig) }
                if (matching.size == 1) {
                    val target = matching[0]
                    val fileTok = mergeMultiWordLetters(normalizeText(hyp.text))
                        .split(Regex("\\s+")).filter { it.isNotBlank() }
                        .let { it.getOrNull(it.size - 2) }
                    val aliasBoost = if (calibrationProfile?.isCalibrated == true && fileTok != null) {
                        val mappedTok = calibrationProfile.resolveConfusableFileAlias(fileTok)
                        val mappedIdx = mappedTok?.let { FILE_MAP[it] }
                        if (mappedIdx == target.to.file) 0.08f else 0f
                    } else 0f
                    massByMove[target] = (massByMove[target] ?: 0f) + hyp.confidence + aliasBoost
                    countByMove[target] = (countByMove[target] ?: 0) + 1
                }
            }
        }
        return massByMove to countByMove
    }

    private data class ConfusableTargetSig(
        val pieceType: PieceType,
        val isCapture: Boolean,
        val targetFile: Int,
        val targetRank: Int
    )

    private fun extractConfusableTargetSig(board: ChessBoard, rawText: String): ConfusableTargetSig? {
        val merged = mergeMultiWordLetters(normalizeText(rawText))
            .replace(Regex("^a\\s+ce\\s+"), "ce ")
            .replace(Regex("^a\\s+se\\s+"), "se ")
            .trim()
        val tokens = merged.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size < 2) return null

        val firstToken = tokens.first()
        val firstPiece = PIECE_MAP[firstToken]
        val isCapture = tokens.any { it in setOf("por", "captura", "capturar", "come", "toma", "equis", "x") }
        val lastRank = RANK_MAP[tokens.last()] ?: return null
        val fileToken = tokens.getOrNull(tokens.size - 2) ?: return null
        val targetFile = FILE_MAP[fileToken] ?: return null

        // Peón simple: "ce tres", "se tres", "che cuatro", "peon ce tres"
        if (tokens.size == 2 && firstPiece == null) {
            return ConfusableTargetSig(PieceType.PAWN, false, targetFile, lastRank)
        }
        if (firstPiece != null) {
            return ConfusableTargetSig(firstPiece, isCapture, targetFile, lastRank)
        }
        // Notación sin nombre de pieza de captura (no reasignar si no especifica pieza)
        return null
    }

    private fun moveMatchesConfusableSig(board: ChessBoard, move: Move, sig: ConfusableTargetSig): Boolean {
        val piece = board.pieceAt(move.from) ?: return false
        if (piece.type != sig.pieceType) return false
        val moveIsCapture = board.pieceAt(move.to) != null || move.isEnPassant
        if (moveIsCapture != sig.isCapture) return false
        if (move.to.rank != sig.targetRank) return false
        return areFilesConfusable(sig.targetFile, move.to.file)
    }

    private fun computeMoveConfidenceMass(
        board: ChessBoard?,
        resolvedMove: Move,
        hypotheses: List<AsrHypothesis>
    ): Pair<Float, Float> {
        val cleaned = hypotheses.filter { it.text.isNotBlank() && it.text != "[unk]" }
        if (cleaned.isEmpty()) return 0f to 0f
        if (board == null || cleaned.size == 1) {
            val top = cleaned.first().confidence
            val second = cleaned.getOrNull(1)?.confidence ?: 0f
            return top to second
        }
        val (massByMove, _) = aggregateMoveConfidenceMass(board, cleaned, moveNumber = 1)
        val myMass = (massByMove[resolvedMove] ?: cleaned.first().confidence).coerceAtMost(1.0f)
        val rivalMass = massByMove.entries
            .filter { it.key != resolvedMove }
            .maxOfOrNull { it.value } ?: 0f
        return myMass to rivalMass
    }

    fun parse(
        board: ChessBoard,
        rawSpokenText: String,
        moveNumber: Int = 1,
        learner: LocalPronunciationLearner? = null
    ): VoiceUtteranceOutcome = parseWithAlternatives(
        board = board,
        hypotheses = listOf(AsrHypothesis(rawSpokenText, 1.0f)),
        moveNumber = moveNumber,
        learner = learner
    )

    private fun parseSingle(
        board: ChessBoard,
        rawSpokenText: String,
        moveNumber: Int,
        allowPhoneticPrompts: Boolean
    ): VoiceUtteranceOutcome {
        val norm = normalizeText(rawSpokenText)
        if (norm.isBlank() || norm == "[unk]" || norm == "unk") {
            return VoiceUtteranceOutcome.Unrecognized
        }

        // 1. Comandos de control naturales (AUT-CHESSVOICE-12 Sección 5)
        detectVoiceCommand(norm)?.let { return VoiceUtteranceOutcome.Command(it) }

        // En `parseSingle` NO aceptamos "corto"/"largo" descontextualizados si el usuario dijo otra frase
        // que contenga "corto"/"largo" — únicamente la palabra aislada (gestionada por NaturalChessIntentResolver).
        // Mantenemos el comportamiento de enroque explícito abajo.
        // 2. Enroques (todas las variantes habituales en español)
        if (norm.contains("enroque corto") ||
            norm.contains("enrocar corto") ||
            norm.contains("enroque en corto") ||
            norm.contains("enroque pequeno") ||
            norm.contains("enroque flanco de rey") ||
            norm == "enroque rey" ||
            norm == "o o" ||
            norm == "cero cero" ||
            norm == "0 0" ||
            norm == "0-0"
        ) {
            val res = SanCodec.parseSan(board, "O-O")
            val explanation = if (res is MoveResolution.Invalid) {
                "Jugada $moveNumber: el enroque corto no es posible en esta posición. Di una nueva jugada."
            } else null
            return VoiceUtteranceOutcome.MoveAttempt(res, explanation)
        }
        if (norm.contains("enroque largo") ||
            norm.contains("enrocar largo") ||
            norm.contains("enroque en largo") ||
            norm.contains("enroque grande") ||
            norm.contains("enroque flanco de dama") ||
            norm == "enroque dama" ||
            norm == "o o o" ||
            norm == "cero cero cero" ||
            norm == "0 0 0" ||
            norm == "0-0-0"
        ) {
            val res = SanCodec.parseSan(board, "O-O-O")
            val explanation = if (res is MoveResolution.Invalid) {
                "Jugada $moveNumber: el enroque largo no es posible en esta posición. Di una nueva jugada."
            } else null
            return VoiceUtteranceOutcome.MoveAttempt(res, explanation)
        }

        // 2b. Captura al paso explícita (AUT-CHESSVOICE-15)
        val isExplicitEnPassantPhrase =
            norm == "al paso" ||
                norm == "peon al paso" ||
                norm == "captura al paso" ||
                norm == "capturar al paso" ||
                norm == "come al paso" ||
                norm == "comer al paso" ||
                norm == "toma al paso" ||
                norm == "tomar al paso" ||
                norm == "peon come al paso" ||
                norm == "peon captura al paso" ||
                norm == "peon por peon al paso" ||
                norm == "en passant" ||
                norm == "peon en passant"
        if (isExplicitEnPassantPhrase) {
            val epMoves = board.legalMoves().filter { it.isEnPassant }
            return when (epMoves.size) {
                0 -> VoiceUtteranceOutcome.MoveAttempt(
                    MoveResolution.Invalid,
                    "Jugada $moveNumber: no hay ninguna captura al paso disponible ahora. Di una nueva jugada."
                )
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(epMoves.first()))
                else -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(epMoves))
            }
        }
        if (norm.endsWith(" al paso") || norm.endsWith(" en passant")) {
            val stripped = norm
                .removeSuffix(" al paso")
                .removeSuffix(" en passant")
                .trim()
            val epMoves = board.legalMoves().filter { it.isEnPassant }
            if (epMoves.isEmpty()) {
                return VoiceUtteranceOutcome.MoveAttempt(
                    MoveResolution.Invalid,
                    "Jugada $moveNumber: no hay ninguna captura al paso disponible ahora. Di una nueva jugada."
                )
            }
            val toksEp = expandSquareTokens(mergeMultiWordLetters(stripped).split(Regex("\\s+")).filter { it.isNotBlank() })
            val firstFile = toksEp.firstOrNull { it != "peon" && it != "come" && it != "captura" && it != "toma" }?.let { FILE_MAP[it] }
            if (firstFile != null) {
                val filteredEp = epMoves.filter { it.from.file == firstFile }
                if (filteredEp.size == 1) {
                    return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(filteredEp.first()))
                }
            }
            val delegated = parseSingle(board, stripped, moveNumber, allowPhoneticPrompts = false)
            if (delegated is VoiceUtteranceOutcome.MoveAttempt &&
                delegated.resolution is MoveResolution.Resolved &&
                delegated.resolution.move.isEnPassant
            ) {
                return delegated
            }
            return when (epMoves.size) {
                1 -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(epMoves.first()))
                else -> VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Ambiguous(epMoves))
            }
        }

        // 3. Detector explícito de confusiones fonéticas críticas en español LatAm ANTES de descartar "a"
        if (allowPhoneticPrompts) {
            checkPhoneticConfusionSpecialCases(board, rawSpokenText, norm)?.let { return it }
        }

        // Pre-fusionar variantes de 2 palabras de "hache": "a che" / "ah che" -> "hache"
        val normalizedMerged = mergeMultiWordLetters(norm)

        // 3b. Resolutor inteligente de lenguaje natural ajedrecístico y notación algebraica abreviada
        //     ("e por de cinco", "e equis de cinco", "peón por peón", "come la torre con el alfil", "enroque")
        NaturalChessIntentResolver.tryResolve(
            board = board,
            rawSpoken = rawSpokenText,
            normMerged = normalizedMerged,
            moveNumber = moveNumber,
            allowPhoneticPrompts = allowPhoneticPrompts
        )?.let { return it }

        // 4. Atajo directo SAN / UCI compacto ("Cf3", "e4", "h3", "e2e4", "exd5")
        val rawTrim = rawSpokenText.trim()
        if (!rawTrim.contains(' ')) {
            val uciMatch = board.legalMoves().firstOrNull { it.toUci().equals(rawTrim, ignoreCase = true) }
            if (uciMatch != null) return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(uciMatch))
            val sanDirect = SanCodec.parseSan(board, rawTrim)
            if (sanDirect !is MoveResolution.Invalid) return VoiceUtteranceOutcome.MoveAttempt(sanDirect)
        }

        val tokens = expandSquareTokens(normalizedMerged.split(Regex("\\s+")).filter { it.isNotBlank() })
        if (tokens.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        val coreTokens = tokens.toMutableList()
        while (coreTokens.isNotEmpty() && coreTokens.first() in LEADING_ACTION_VERBS) {
            coreTokens.removeAt(0)
        }
        if (coreTokens.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        // Pieza de coronación al final
        var promotion: PieceType? = null
        val lastToken = coreTokens.lastOrNull()
        val secondLast = coreTokens.getOrNull(coreTokens.size - 2)
        if (lastToken != null && lastToken in PIECE_MAP && lastToken != "peon" && lastToken != "rey") {
            val hasRankBefore = secondLast != null && secondLast in RANK_MAP
            val hasPromoWordBefore = secondLast in setOf(
                "corona", "coronar", "coronacion", "igual", "a", "en",
                "promociona", "promocionar", "promocion", "promueve", "promover",
                "convierte", "convertir", "pide"
            )
            if (hasRankBefore || hasPromoWordBefore) {
                promotion = PIECE_MAP[lastToken]
                coreTokens.removeAt(coreTokens.lastIndex)
                while (coreTokens.lastOrNull() in setOf(
                        "a", "en", "igual", "corona", "coronar", "coronacion",
                        "promociona", "promocionar", "promocion", "promueve", "promover",
                        "convierte", "convertir", "pide"
                    )
                ) {
                    coreTokens.removeAt(coreTokens.lastIndex)
                }
            }
        }

        var explicitPiece: PieceType? = null
        var startIdx = 0
        if (coreTokens.isNotEmpty() && coreTokens[0] in PIECE_MAP) {
            explicitPiece = PIECE_MAP[coreTokens[0]]
            startIdx = 1
        }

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
            if (tok in PIECE_MAP && i > startIdx) {
                i++
                continue
            }

            // "be larga 3" / "ve chica 4" / "ve corta 5"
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

            // Par estándar columna + fila ("hache tres", "efe tres", "be cuatro")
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

        // Caso A: Dos casillas completas -> origen y destino ("e2 e4", "torre de a1 a d1")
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
                else -> VoiceUtteranceOutcome.MoveAttempt(
                    MoveResolution.Invalid,
                    explainIllegalCoordinateMove(board, moveNumber, from, to, explicitPiece)
                )
            }
        }

        // Caso B: Una casilla destino ("caballo f3", "peón a e4", "alfil captura en c4", "hache tres")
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
            if (sawCaptureCue && res is MoveResolution.Resolved) {
                val m = res.move
                val isActualCapture = board.pieceAt(m.to) != null || m.isEnPassant
                if (!isActualCapture) {
                    return VoiceUtteranceOutcome.MoveAttempt(
                        MoveResolution.Invalid,
                        "Jugada $moveNumber: no hay ninguna pieza rival que capturar en ${SpanishChessGrammar.squarePhrase(target)}. Di una nueva jugada."
                    )
                }
            }
            if (res !is MoveResolution.Invalid) {
                return VoiceUtteranceOutcome.MoveAttempt(res)
            }
            // Fallback seguro solo si el usuario no especificó pieza y existe una jugada legal única a esa casilla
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
            return VoiceUtteranceOutcome.MoveAttempt(
                MoveResolution.Invalid,
                explainIllegalTargetMove(board, moveNumber, explicitPiece ?: PieceType.PAWN, target, sawCaptureCue)
            )
        }

        // AUT-CHESSVOICE-12L: Coronaciones naturales sin casilla explícita ("peón corona caballo", "promueve a dama")
        NaturalChessIntentResolver.tryResolveBarePromotion(board, normalizedMerged, moveNumber)
            ?.let { return it }

        // AUT-CHESSVOICE-12K: Inferencia contextual determinista por restricciones legales
        // ("alfil tres", "caballo tres", "dama cinco", "alfil ce", "caballo efe") cuando falta una letra/sílaba.
        NaturalChessIntentResolver.tryResolveConstrainedPartialMove(board, normalizedMerged, moveNumber)
            ?.let { return it }

        return VoiceUtteranceOutcome.Unrecognized
    }

    /**
     * Resuelve explícitamente las confusiones fonéticas críticas del español latinoamericano
     * SIN ejecutar silenciosamente una jugada distinta:
     * 1) "a ce tres" / "ace tres" / "a se tres" (sin pieza previa) vs "hache tres" (`h3` vs `c3`).
     * 2) "ese <fila>" (`ese cuatro`) confusable con "ce <fila>" (`c4`).
     * 3) "jota <fila>" / "j <fila>" (`jota tres`) confusable con "ge <fila>" (`g3`).
     */
    private fun checkPhoneticConfusionSpecialCases(
        board: ChessBoard,
        rawSpoken: String,
        norm: String
    ): VoiceUtteranceOutcome? {
        val toks = norm.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (toks.isEmpty()) return null

        // Caso 1: "a ce <rank>" / "a se <rank>" / "a c <rank>" / "ace <rank>" al inicio (sin pieza previa)
        val aCeRankIdx = when {
            toks.size == 3 && toks[0] == "a" && toks[1] in setOf("ce", "se", "c") && toks[2] in RANK_MAP -> 2
            toks.size == 2 && toks[0] == "ace" && toks[1] in RANK_MAP -> 1
            else -> -1
        }
        if (aCeRankIdx != -1) {
            val rank = RANK_MAP.getValue(toks[aCeRankIdx])
            val hSq = Square.of(7, rank)
            val cSq = Square.of(2, rank)
            val hMoves = board.legalMoves().filter { it.to == hSq && board.pieceAt(it.from)?.type == PieceType.PAWN }
                .ifEmpty { board.legalMoves().filter { it.to == hSq } }
            val cMoves = board.legalMoves().filter { it.to == cSq && board.pieceAt(it.from)?.type == PieceType.PAWN }
                .ifEmpty { board.legalMoves().filter { it.to == cSq } }

            val hMove = hMoves.firstOrNull()
            val cMove = cMoves.firstOrNull()
            return when {
                hMove != null && cMove != null -> VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = rawSpoken,
                    candidates = listOf(hMove, cMove),
                    confirmationPrompt = "¿Quisiste decir ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, hMove)} o ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, cMove)}?",
                    confusionTag = "hache_vs_ace"
                )
                hMove != null -> VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = rawSpoken,
                    candidates = listOf(hMove),
                    confirmationPrompt = "¿Quisiste decir ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, hMove)}?",
                    confusionTag = "hache_vs_ace"
                )
                cMove != null -> VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = rawSpoken,
                    candidates = listOf(cMove),
                    confirmationPrompt = "Escuché «a ce ${SpanishChessGrammar.rankWord(rank)}». ¿Quisiste decir ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, cMove)}?",
                    confusionTag = "hache_vs_ace"
                )
                else -> null
            }
        }

        // Caso 2: "[pieza opcional] ese <rank>" -> confusión típica entre "ce" y "ese"
        val eseIdx = toks.indexOf("ese")
        if (eseIdx != -1 && toks.getOrNull(eseIdx + 1) in RANK_MAP) {
            val rank = RANK_MAP.getValue(toks[eseIdx + 1])
            val pieceHint = toks.firstOrNull()?.let { PIECE_MAP[it] }
            val cSq = Square.of(2, rank)
            val cCands = board.legalMoves().filter {
                it.to == cSq && (pieceHint == null || board.pieceAt(it.from)?.type == pieceHint)
            }
            if (cCands.isNotEmpty()) {
                val chosen = cCands.first()
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = rawSpoken,
                    candidates = listOf(chosen),
                    confirmationPrompt = "Escuché «ese ${SpanishChessGrammar.rankWord(rank)}». ¿Quisiste decir ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, chosen)}?",
                    confusionTag = "ce_vs_ese"
                )
            }
        }

        // Caso 3: "[pieza opcional] jota/j <rank>" -> en ajedrez no existe columna jota; preguntar si quiso decir ge
        val jIdx = toks.indexOfFirst { it == "jota" || it == "j" }
        if (jIdx != -1 && toks.getOrNull(jIdx + 1) in RANK_MAP) {
            val rank = RANK_MAP.getValue(toks[jIdx + 1])
            val pieceHint = toks.firstOrNull()?.let { PIECE_MAP[it] }
            val gSq = Square.of(6, rank)
            val gCands = board.legalMoves().filter {
                it.to == gSq && (pieceHint == null || board.pieceAt(it.from)?.type == pieceHint)
            }
            if (gCands.isNotEmpty()) {
                val chosen = gCands.first()
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = rawSpoken,
                    candidates = listOf(chosen),
                    confirmationPrompt = "En ajedrez no existe la columna jota. ¿Quisiste decir ${ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, chosen)}?",
                    confusionTag = "ge_vs_jota"
                )
            }
        }

        return null
    }

    private fun findCloseConfusableLegalMove(
        board: ChessBoard,
        top: AsrHypothesis,
        topMove: Move,
        alternatives: List<AsrHypothesis>,
        moveNumber: Int,
        learner: LocalPronunciationLearner? = null
    ): Move? {
        // AUT-CHESSVOICE-12B/12D: agregar la masa probabilística de todas las variantes N-best que
        // decodifican la MISMA jugada canónica (p. ej. "a che tres" + "hache tres" -> h2h3),
        // e incorporar una bonificación acotada del perfil local si el usuario confirmó esa corrección antes.
        val massByMove = LinkedHashMap<Move, Float>()
        massByMove[topMove] = top.confidence
        for (alt in alternatives.take(4)) {
            val altNorm = normalizeText(alt.text)
            // No contar sondas ambiguas ("a ce tres" / "a se tres") como voto inequívoco para columna C
            // cuando la hipótesis principal ya escuchó explícitamente "hache" / "a che".
            if (topMove.to.file == 7 && Regex("^(a\\s+(ce|se|c)|ace)\\s+").containsMatchIn(altNorm)) {
                continue
            }
            val out = parseSingle(board, alt.text, moveNumber, allowPhoneticPrompts = false)
            if (out is VoiceUtteranceOutcome.MoveAttempt && out.resolution is MoveResolution.Resolved) {
                val altMove = out.resolution.move
                // AUT-CHESSVOICE-12O: Si topMove es una jugada legal de PEÓN y una alternativa es una casilla
                // desnuda ("ce tres" / "se tres") que SOLO cayó en fallback de pieza (p. ej. dama h8c3) en una
                // columna confusable, NO la contamos como rival de pieza contra el peón.
                if (board.pieceAt(topMove.from)?.type == PieceType.PAWN &&
                    board.pieceAt(altMove.from)?.type != PieceType.PAWN
                ) {
                    val altSig = extractConfusableTargetSig(board, alt.text)
                    if (altSig != null && altSig.pieceType == PieceType.PAWN && !altSig.isCapture &&
                        moveMatchesConfusableSig(board, topMove, altSig)
                    ) {
                        massByMove[topMove] = (massByMove[topMove] ?: 0f) + alt.confidence
                        continue
                    }
                }
                val boost = learner?.scoreBoostForCandidate(top.text, alt.text) ?: 0f
                massByMove[altMove] = (massByMove[altMove] ?: 0f) + alt.confidence + boost
            }
        }
        val topMass = massByMove[topMove] ?: top.confidence
        val bestRival = massByMove.entries
            .filter { (m, _) ->
                m != topMove &&
                    m.to.rank == topMove.to.rank &&
                    areFilesConfusable(topMove.to.file, m.to.file)
            }
            .maxByOrNull { it.value }
            ?: return null
        return if ((topMass - bestRival.value) <= 0.16f) bestRival.key else null
    }

    private fun findConfusableLegalAlternative(
        board: ChessBoard,
        top: AsrHypothesis,
        alternatives: List<AsrHypothesis>,
        moveNumber: Int,
        learner: LocalPronunciationLearner? = null
    ): Move? {
        val topNorm = normalizeText(top.text)
        // Solo ofrecer confirmación desde alternativa #2 si la diferencia de confianza es pequeña (< 0.18)
        // o cuenta con bonificación confirmada del perfil local, y coincide la fila.
        for (alt in alternatives.take(2)) {
            val boost = learner?.scoreBoostForCandidate(top.text, alt.text) ?: 0f
            if (abs(top.confidence - (alt.confidence + boost)) > 0.18f) continue
            val out = parseSingle(board, alt.text, moveNumber, allowPhoneticPrompts = false)
            if (out is VoiceUtteranceOutcome.MoveAttempt && out.resolution is MoveResolution.Resolved) {
                val m = out.resolution.move
                val rankWord = SpanishChessGrammar.rankWord(m.to.rank)
                val rankDigit = (m.to.rank + 1).toString()
                if (topNorm.contains(rankWord) || topNorm.contains(rankDigit)) {
                    return m
                }
            }
        }
        return null
    }

    private fun areFilesConfusable(f1: Int, f2: Int): Boolean {
        if (f1 == f2) return false
        return CONFUSABLE_FILE_GROUPS.any { f1 in it && f2 in it }
    }

    private fun mergeMultiWordLetters(norm: String): String =
        norm.replace(Regex("\\b(a|ah)\\s+che\\b"), "hache")
            .replace(Regex("\\ba\\s+hache\\b"), "a hache")
            .replace(Regex("\\bal\\s+fin\\b"), "alfil")
            .replace(Regex("\\bfe\\s+(uno|una|dos|tres|cuatro|cinco|seis|siete|ocho|[1-8])\\b"), "efe $1")

    private fun detectVoiceCommand(norm: String): VoiceCommand? = when {
        // Confirmaciones explícitas (sí / no)
        norm == "si" || norm == "si confirmo" || norm == "confirmo" || norm == "confirmar" || norm == "correcto" ||
            norm == "afirmativo" || norm == "claro" || norm == "dale" || norm == "exacto" || norm == "asi es" ||
            norm == "la primera" ->
            VoiceCommand.CONFIRM_YES
        norm == "no" || norm == "no cancelar" || norm == "cancelar" || norm == "cancela" || norm == "negativo" || norm == "anular" ->
            VoiceCommand.CONFIRM_NO

        // 1. Repetir última jugada
        norm == "repetir" || norm == "repite" ||
            norm.contains("repetir jugada") || norm.contains("repite jugada") || norm.contains("repite la jugada") ||
            norm.contains("repite la ultima jugada") || norm.contains("repetir la ultima jugada") ||
            norm.contains("repite tu jugada") || norm.contains("repiteme") ||
            norm.contains("que jugo") || norm.contains("que jugaste") ||
            norm.contains("cual fue tu jugada") || norm == "jugada anterior" || norm == "ultima jugada" ->
            VoiceCommand.REPEAT_LAST_MOVE

        // 2. Retroceder jugada
        norm == "retrocede" || norm == "retroceder" ||
            norm.contains("retrocede la jugada") || norm.contains("retroceder jugada") ||
            norm.contains("retroceder la jugada") ||
            norm == "deshacer" || norm.contains("deshacer jugada") ||
            norm.contains("deshacer la jugada") || norm.contains("deshaz") ||
            norm == "atras" || norm == "volver atras" ->
            VoiceCommand.UNDO_MOVE

        // 2b. Adelantar jugada (AUT-CHESSVOICE-12D)
        norm == "adelanta" || norm == "adelantar" ||
            norm.contains("adelanta la jugada") || norm.contains("adelantar jugada") ||
            norm.contains("adelantar la jugada") || norm == "rehacer" ||
            norm.contains("rehacer jugada") || norm == "siguiente jugada" ->
            VoiceCommand.REDO_MOVE

        // 3. Corregir
        norm == "corrige" || norm == "corregir" ||
            norm.contains("corregir jugada") || norm.contains("corregir la jugada") ||
            norm.contains("corrige la jugada") || norm.contains("me equivoque") ||
            norm.contains("cambia la jugada") ->
            VoiceCommand.CORRECT_MOVE

        // 4. Pausa
        norm == "pausa" || norm == "pausar" || norm == "pausar partida" ||
            norm == "detener escucha" || norm == "silencio" ->
            VoiceCommand.PAUSE_GAME

        // 5. Continúa
        norm == "continua" || norm == "continuar" || norm == "continuar partida" ||
            norm == "reanuda" || norm == "reanudar" || norm == "sigue" || norm == "seguir" ->
            VoiceCommand.RESUME_GAME

        // 6. ¿De quién es el turno?
        norm.contains("de quien es el turno") || norm.contains("a quien le toca") ||
            norm.contains("quien juega") || norm.contains("quien mueve") ||
            norm == "es mi turno" || norm == "turno" ->
            VoiceCommand.QUERY_TURN

        // 7. ¿En qué jugada estamos?
        norm.contains("en que jugada estamos") || norm.contains("que jugada estamos") ||
            norm.contains("que jugada es") || norm.contains("numero de jugada") ||
            norm.contains("cuantas jugadas") ->
            VoiceCommand.QUERY_MOVE_NUMBER

        // 8. ¿Cuánto tiempo me queda?
        norm.contains("cuanto tiempo me queda") || norm.contains("cuanto tiempo queda") ||
            norm.contains("que tiempo me queda") || norm.contains("que tiempo tengo") ||
            norm.contains("tiempo restante") || norm == "tiempo" || norm == "reloj" ->
            VoiceCommand.QUERY_REMAINING_TIME

        // 9. Nueva partida
        norm == "nueva partida" || norm.contains("empezar nueva partida") ||
            norm.contains("otra partida") || norm == "reiniciar partida" || norm == "reiniciar" ->
            VoiceCommand.NEW_GAME

        // 10. Abandonar partida (siempre con confirmación previa en controlador)
        norm == "abandonar" || norm.contains("abandonar partida") ||
            norm.contains("abandonar la partida") || norm == "me rindo" ||
            norm == "rendirse" || norm.contains("salir de la partida") ->
            VoiceCommand.RESIGN_REQUEST

        // 11. Ver / Ocultar posición (Tablero físico y A ciegas - AUT-CHESSVOICE-12F)
        norm == "ver posicion" || norm == "mostrar posicion" ||
            norm == "ver tablero" || norm == "mostrar tablero" ||
            norm.contains("ver la posicion") || norm.contains("mostrar la posicion") ||
            norm.contains("ver el tablero") || norm.contains("mostrar el tablero") ->
            VoiceCommand.SHOW_POSITION
        norm == "ocultar posicion" || norm == "esconder posicion" ||
            norm == "ocultar tablero" || norm == "esconder tablero" ||
            norm.contains("ocultar la posicion") || norm.contains("esconder la posicion") ||
            norm.contains("ocultar el tablero") || norm.contains("esconder el tablero") ->
            VoiceCommand.HIDE_POSITION

        // Extras útiles
        norm == "pista" || norm == "dame una pista" || norm == "ayuda" ->
            VoiceCommand.HINT
        norm == "tablero" || norm == "estado" || norm == "posicion" ->
            VoiceCommand.SHOW_BOARD_STATUS
        else -> null
    }

    private fun explainIllegalCoordinateMove(
        board: ChessBoard,
        moveNumber: Int,
        from: Square,
        to: Square,
        explicitPiece: PieceType?
    ): String {
        val fromStr = SpanishChessGrammar.squarePhrase(from)
        val toStr = SpanishChessGrammar.squarePhrase(to)
        val mover = board.pieceAt(from)
            ?: return "Jugada $moveNumber: no hay ninguna pieza en $fromStr. Di una nueva jugada."
        if (mover.color != board.sideToMove) {
            return "Jugada $moveNumber: la pieza de $fromStr no te pertenece. Di una nueva jugada."
        }
        if (explicitPiece != null && mover.type != explicitPiece) {
            return "Jugada $moveNumber: en $fromStr hay ${SpanishChessGrammar.pieceWord(mover.type)}, no ${SpanishChessGrammar.pieceWord(explicitPiece)}. Di una nueva jugada."
        }
        val destPiece = board.pieceAt(to)
        if (destPiece != null && destPiece.color == board.sideToMove) {
            return "Jugada $moveNumber: la casilla $toStr ya está ocupada por una pieza tuya. Di una nueva jugada."
        }
        if (board.inCheck(board.sideToMove)) {
            return "Jugada $moveNumber: tu rey está en jaque y mover de $fromStr a $toStr no resuelve el jaque. Di una nueva jugada."
        }
        return "Jugada $moveNumber: ${SpanishChessGrammar.pieceWord(mover.type)} de $fromStr a $toStr no es legal en esta posición (puede dejar a tu rey en jaque o tener el camino bloqueado). Di una nueva jugada."
    }

    private fun explainIllegalTargetMove(
        board: ChessBoard,
        moveNumber: Int,
        pieceType: PieceType,
        target: Square,
        sawCaptureCue: Boolean
    ): String {
        val targetStr = SpanishChessGrammar.squarePhrase(target)
        val pieceStr = SpanishChessGrammar.pieceWord(pieceType)
        val destPiece = board.pieceAt(target)
        if (destPiece != null && destPiece.color == board.sideToMove) {
            return "Jugada $moveNumber: la casilla $targetStr está ocupada por tu propio ${SpanishChessGrammar.pieceWord(destPiece.type)}. Di una nueva jugada."
        }
        if (sawCaptureCue && destPiece == null) {
            return "Jugada $moveNumber: no hay ninguna pieza rival que capturar en $targetStr. Di una nueva jugada."
        }
        if (board.inCheck(board.sideToMove)) {
            return "Jugada $moveNumber: tu rey está en jaque y $pieceStr a $targetStr no evita el jaque. Di una nueva jugada."
        }
        return "Jugada $moveNumber: ningún $pieceStr tuyo puede ir legalmente a $targetStr en esta posición. Di una nueva jugada."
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

    fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

object ChessMoveSpeechFormatter {

    private fun isRealCapture(boardBefore: ChessBoard, move: Move, sanHint: String? = null): Boolean {
        if (sanHint != null) return sanHint.contains('x')
        if (move.isEnPassant) return true
        val moving = boardBefore.pieceAt(move.from) ?: return false
        val target = boardBefore.pieceAt(move.to) ?: return false
        return target.color != moving.color
    }

    /**
     * Determina la frase de desambiguación (columna, fila o casilla completa) para jugadas como
     * `Tfe1` -> `"de efe"`, `Cbd2` -> `"de be"`, `T1e3` -> `"de uno"`, `Dh4e1` -> `"de hache cuatro"`.
     * Prioriza la comprobación real de jugadas legales en `boardBefore` y también respeta `sanHint`
     * en español (`T`/`C`/`A`/`D`/`R`) o inglés (`R`/`N`/`B`/`Q`/`K`). (AUT-CHESSVOICE-15)
     */
    private fun resolveDisambiguationPhrase(
        boardBefore: ChessBoard,
        move: Move,
        sanHint: String? = null
    ): String? {
        val piece = boardBefore.pieceAt(move.from) ?: return null
        if (piece.type == PieceType.PAWN || piece.type == PieceType.KING) return null

        // 1) Detección exacta sobre las jugadas legales de la posición real
        val rivals = boardBefore.legalMoves().filter { other ->
            other != move &&
                other.to == move.to &&
                boardBefore.pieceAt(other.from)?.type == piece.type
        }
        if (rivals.isNotEmpty()) {
            val sameFile = rivals.any { it.from.file == move.from.file }
            val sameRank = rivals.any { it.from.rank == move.from.rank }
            return when {
                !sameFile -> "de ${SpanishChessGrammar.fileWord(move.from.file)}"
                !sameRank -> "de ${SpanishChessGrammar.rankWord(move.from.rank)}"
                else -> "de ${SpanishChessGrammar.squarePhrase(move.from)}"
            }
        }

        // 2) Respaldo mediante prefijo de desambiguación en `sanHint` (p. ej. "Tfe1", "Cbd2", "T1e3", "Rfxe1")
        if (!sanHint.isNullOrBlank()) {
            val core = sanHint.trim()
                .replace("+", "")
                .replace("#", "")
                .substringBefore('=')
            if (core.length >= 4 && core[0] in charArrayOf('T', 'C', 'A', 'D', 'R', 'N', 'B', 'Q', 'K')) {
                val body = core.substring(1).replace("x", "")
                // Sin desambiguación, body tiene longitud 2 (p. ej. "e1"). Con columna o fila tiene 3; con casilla completa, 4.
                if (body.length == 3) {
                    val dis = body[0]
                    if (dis in 'a'..'h') {
                        return "de ${SpanishChessGrammar.fileWord(dis - 'a')}"
                    }
                    if (dis in '1'..'8') {
                        return "de ${SpanishChessGrammar.rankWord(dis - '1')}"
                    }
                } else if (body.length == 4 && body[0] in 'a'..'h' && body[1] in '1'..'8') {
                    return "de ${SpanishChessGrammar.squarePhrase(Square.of(body[0] - 'a', body[1] - '1'))}"
                }
            }
        }
        return null
    }

    /**
     * Frase natural y corta en español ajedrecístico SIN preposición "a" innecesaria (AUT-12D Sección 4):
     * p. ej. "caballo efe tres", "peón de cinco", "alfil por ce cuatro", "enroque corto".
     * AUT-12R: solo pronuncia "por" cuando la jugada es realmente una captura (`isRealCapture`).
     * AUT-15: incluye desambiguación de columna/fila cuando aplica (p. ej. `Tfe1` -> "torre de efe e uno").
     */
    fun formatNaturalMovePhrase(
        boardBefore: ChessBoard,
        move: Move,
        sanHint: String? = null
    ): String = when {
        move.isCastleKingSide -> "enroque corto"
        move.isCastleQueenSide -> "enroque largo"
        else -> {
            val piece = boardBefore.pieceAt(move.from)
            val pieceName = piece?.let { SpanishChessGrammar.pieceWord(it.type) } ?: "pieza"
            val isCapture = isRealCapture(boardBefore, move, sanHint)
            val disambiguation = resolveDisambiguationPhrase(boardBefore, move, sanHint)
            val subject = if (disambiguation != null) "$pieceName $disambiguation" else pieceName
            val toText = SpanishChessGrammar.squarePhrase(move.to)
            val core = if (isCapture) "$subject por $toText" else "$subject $toText"
            if (move.promotion != null) {
                "$core corona ${SpanishChessGrammar.pieceWord(move.promotion!!)}"
            } else {
                core
            }
        }
    }

    /**
     * Pregunta breve y natural de Reina antes de ejecutar la jugada (AUT-12D Secciones 4 y 6):
     * «¿Caballo efe tres?», «¿Hache tres?», «¿Enroque corto?».
     */
    fun formatConfirmationQuestion(
        boardBefore: ChessBoard,
        move: Move,
        sanHint: String? = null
    ): String {
        val phrase = when {
            move.isCastleKingSide -> "enroque corto"
            move.isCastleQueenSide -> "enroque largo"
            else -> {
                val piece = boardBefore.pieceAt(move.from)
                val isCapture = isRealCapture(boardBefore, move, sanHint)
                if (piece?.type == PieceType.PAWN && !isCapture && move.promotion == null) {
                    SpanishChessGrammar.squarePhrase(move.to)
                } else {
                    formatNaturalMovePhrase(boardBefore, move, sanHint)
                }
            }
        }
        return "¿${phrase.replaceFirstChar { it.uppercaseChar() }}?"
    }

    /**
     * Confirmación breve de la jugada del usuario (sin "a" innecesaria):
     * «Caballo efe tres.» / «Peón e cuatro.»
     */
    fun formatUserMoveConfirmation(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus,
        sanHint: String? = null
    ): String {
        val phrase = formatNaturalMovePhrase(boardBefore, move, sanHint)
        val suffix = formatStatusSuffix(statusAfter)
        return "${phrase.replaceFirstChar { it.uppercaseChar() }}$suffix."
    }

    /**
     * Anuncio hablado breve y natural de la respuesta del rival (AUT-12D Sección 4):
     * «Peón de cinco.» / «Caballo ce seis.»
     */
    fun formatOpponentReplyAnnouncement(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus,
        sanHint: String? = null
    ): String {
        val phrase = formatNaturalMovePhrase(boardBefore, move, sanHint)
        val suffix = formatStatusSuffix(statusAfter)
        return "${phrase.replaceFirstChar { it.uppercaseChar() }}$suffix."
    }

    fun formatSpokenMove(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus,
        verboseFullAnnouncement: Boolean = false,
        sanHint: String? = null
    ): String {
        val base = when {
            move.isCastleKingSide -> "Enroque corto"
            move.isCastleQueenSide -> "Enroque largo"
            else -> {
                val piece = boardBefore.pieceAt(move.from)
                val pieceName = piece?.let { spanishPieceName(it.type) } ?: "Pieza"
                val colorWord = piece?.let { if (it.color == Color.WHITE) "blanco" else "negro" }
                val isCapture = isRealCapture(boardBefore, move, sanHint)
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
                        "$pieceWithColor de $fromText por $toText"
                    } else {
                        "$pieceWithColor de $fromText $toText"
                    }
                } else {
                    val disambiguation = resolveDisambiguationPhrase(boardBefore, move, sanHint)
                    val subject = if (disambiguation != null) "$pieceName $disambiguation" else pieceName
                    if (isCapture) "$subject por $toText" else "$subject $toText"
                }
                if (move.promotion != null) {
                    "$action, corona ${spanishPieceName(move.promotion!!).lowercase(Locale.ROOT)}"
                } else {
                    action
                }
            }
        }
        return "$base${formatStatusSuffix(statusAfter)}"
    }

    private fun formatStatusSuffix(statusAfter: GameStatus): String = when (statusAfter) {
        is GameStatus.Checkmate -> ", jaque mate"
        is GameStatus.Ongoing -> if (statusAfter.inCheck) ", jaque" else ""
        GameStatus.Stalemate,
        GameStatus.DrawFiftyMoveRule,
        GameStatus.DrawThreefoldRepetition,
        GameStatus.DrawInsufficientMaterial -> ", tablas"
    }

    fun formatAmbiguityQuestion(board: ChessBoard, candidates: List<Move>): String {
        if (candidates.isEmpty()) return "Repite."
        val distinct = candidates.distinct()
        if (distinct.size == 1) {
            return ChessMoveSpeechFormatter.formatConfirmationQuestion(board, distinct.first())
        }
        // 1) Enroque corto vs largo
        val allCastles = distinct.all { it.isCastleKingSide || it.isCastleQueenSide }
        if (allCastles) {
            return "¿Corto o largo?"
        }
        // 2) Ambigüedad únicamente de pieza de coronación
        val isPromotionAmbiguity = distinct.all {
            it.from == distinct.first().from && it.to == distinct.first().to && it.promotion != null
        }
        if (isPromotionAmbiguity) {
            return "¿Coronar dama, torre, alfil o caballo?"
        }
        // 3) Si hay distintos destinos ("peón por peón" -> exd5 vs cxd5 vs dxe5): preguntar solo la casilla o captura mínima
        val uniqueDestinations = distinct.map { it.to }.distinct()
        val uniquePieces = distinct.mapNotNull { board.pieceAt(it.from)?.type }.distinct()
        if (uniqueDestinations.size > 1 && uniquePieces.size == 1) {
            val labels = distinct.take(3).map { m ->
                val sameDestCount = distinct.count { it.to == m.to }
                if (sameDestCount > 1) {
                    val f = SpanishChessGrammar.fileWord(m.from.file)
                    val d = SpanishChessGrammar.squarePhrase(m.to)
                    "$f por $d"
                } else {
                    SpanishChessGrammar.squarePhrase(m.to)
                }
            }.distinct()
            return "¿${labels.joinToString(" o ")}?"
        }
        // 4) Mismo destino y misma pieza -> preguntar solo la columna/casilla de origen
        if (uniqueDestinations.size == 1 && uniquePieces.size == 1) {
            val uniqueFromFiles = distinct.map { it.from.file }.distinct()
            val origins = if (uniqueFromFiles.size == distinct.size) {
                distinct.take(3).map { SpanishChessGrammar.fileWord(it.from.file) }
            } else {
                distinct.take(3).map { SpanishChessGrammar.squarePhrase(it.from) }
            }
            return "¿De ${origins.joinToString(" o ")}?"
        }
        // 5) Diferentes piezas atacantes/capturas -> mencionar la frase natural más corta de cada opción
        val shortPhrases = distinct.take(3).map { formatNaturalMovePhrase(board, it) }.distinct()
        return "¿${shortPhrases.joinToString(" o ")}?"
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
