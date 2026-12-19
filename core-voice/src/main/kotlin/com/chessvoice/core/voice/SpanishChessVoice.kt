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
    SHOW_BOARD_STATUS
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
        0 to listOf("a"),
        1 to listOf("be", "ve", "be larga", "ve corta"),
        2 to listOf("ce", "se", "ese"),
        3 to listOf("de"),
        4 to listOf("e"),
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
                "a", "de", "en", "por", "captura", "come", "toma", "mueve", "mover", "el", "la",
                "corona", "coronar", "coronación", "promociona", "promocionar",
                "enroque corto", "enroque largo", "enrocar corto", "enrocar largo",
                "enroque pequeño", "enroque grande", "al paso", "captura al paso",
                "hache", "ache", "a che", "ce", "se", "ese", "be", "ve", "be larga", "ve corta",
                "de", "e", "efe", "ge", "je", "jota",
                "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho",
                // Comandos naturales completos
                "nueva partida", "empezar nueva partida", "reiniciar partida",
                "retrocede", "retrocede la jugada", "retroceder", "retroceder jugada",
                "deshacer", "deshacer jugada", "deshacer la jugada",
                "corrige", "corregir", "corregir jugada", "me equivoqué",
                "repite", "repetir", "repetir jugada", "repite la jugada",
                "repite la última jugada", "repite tu jugada", "última jugada",
                "pausa", "pausar", "pausar partida",
                "continúa", "continuar", "reanuda", "reanudar", "sigue",
                "de quién es el turno", "a quién le toca", "quién juega", "turno",
                "en qué jugada estamos", "qué jugada es", "número de jugada",
                "cuánto tiempo me queda", "cuánto tiempo queda", "tiempo",
                "abandonar", "abandonar partida", "me rindo",
                "pista", "dame una pista", "estado", "tablero",
                // Confirmaciones explícitas
                "sí", "si", "confirmo", "confirmar", "correcto", "afirmativo",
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
        // Sondas explícitas para confusiones fonéticas críticas ("hache" vs "a ce", "ese", "jota")
        for (rankWord in RANK_WORDS) {
            phrases.add("a ce $rankWord")
            phrases.add("ace $rankWord")
            phrases.add("ese $rankWord")
            phrases.add("jota $rankWord")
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
    fun buildConfirmationGrammarJson(): String {
        val phrases = listOf(
            "sí", "si", "confirmo", "confirmar", "correcto", "afirmativo", "claro", "la primera", "la segunda",
            "no", "cancelar", "cancela", "negativo", "anular", "corrige", "repetir", "[unk]"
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
            phrases.add("captura al paso")
        }

        // Comandos de control completos (AUT-CHESSVOICE-12)
        phrases.addAll(
            listOf(
                "nueva partida",
                "retrocede",
                "retrocede la jugada",
                "retroceder",
                "retroceder jugada",
                "deshacer",
                "deshacer jugada",
                "deshacer la jugada",
                "corrige",
                "corregir",
                "corregir jugada",
                "me equivoqué",
                "repite",
                "repetir",
                "repetir jugada",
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
                "qué jugada es",
                "número de jugada",
                "cuánto tiempo me queda",
                "cuánto tiempo queda",
                "tiempo",
                "abandonar",
                "abandonar partida",
                "me rindo",
                "pista",
                "dame una pista",
                "estado",
                "tablero"
            )
        )

        if (includeConfirmationPhrases) {
            phrases.addAll(
                listOf("sí", "si", "confirmo", "confirmar", "correcto", "no", "cancelar", "cancela", "la primera", "la segunda")
            )
        }

        // AUT-CHESSVOICE-12B: Vocabulario completo de las 64 casillas + variantes fonéticas LatAm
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
            phrases.add("ace $rankWord")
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
 * Muestras cortas y voluntarias para personalizar y diagnosticar el reconocimiento de voz
 * en el celular físico del usuario (AUT-CHESSVOICE-12B Sección 3 y 6).
 */
data class VoiceCalibrationItem(
    val id: String,
    val promptPhrase: String,
    val canonicalTarget: String,
    val focusArea: String,
    val expectedUciOrCommand: String
)

object VoiceCalibrationPrompts {
    val items: List<VoiceCalibrationItem> = listOf(
        VoiceCalibrationItem("cal_h3", "Hache tres", "peón a hache tres", "Confusión hache vs ce", "h2h3"),
        VoiceCalibrationItem("cal_c3", "Ce tres", "peón a ce tres", "Confusión ce vs hache/ese", "c2c3"),
        VoiceCalibrationItem("cal_f3", "Caballo a efe tres", "caballo a efe tres", "Pieza + columna efe", "g1f3"),
        VoiceCalibrationItem("cal_d4", "Peón a de cuatro", "peón a de cuatro", "Columna de vs efe/e", "d2d4"),
        VoiceCalibrationItem("cal_e4", "E cuatro", "peón a e cuatro", "Casilla directa corta", "e2e4"),
        VoiceCalibrationItem("cal_b3", "Be tres", "peón a be tres", "Pronunciación be / ve", "b2b3"),
        VoiceCalibrationItem("cal_g3", "Ge tres", "peón a ge tres", "Confusión ge vs jota", "g2g3"),
        VoiceCalibrationItem("cal_a4", "A cuatro", "peón a a cuatro", "Vocal inicial a", "a2a4"),
        VoiceCalibrationItem("cal_undo", "Retrocede la jugada", "retrocede la jugada", "Comando de retroceso", "UNDO_MOVE"),
        VoiceCalibrationItem("cal_repeat", "Repite la última jugada", "repite la última jugada", "Comando de repetición", "REPEAT_LAST_MOVE")
    )
}

object SpanishChessVoiceParser {

    private val FILE_MAP = mapOf(
        "a" to 0, "ha" to 0,
        "b" to 1, "be" to 1, "ve" to 1, "v" to 1, "uve" to 1,
        "c" to 2, "ce" to 2, "se" to 2, "ze" to 2,
        "d" to 3, "de" to 3,
        "e" to 4, "eh" to 4, "he" to 4,
        "f" to 5, "efe" to 5,
        "g" to 6, "ge" to 6, "je" to 6,
        "h" to 7, "hache" to 7, "ache" to 7, "hacha" to 7
    )

    // Pares de columnas fonéticamente confusables en español latinoamericano
    private val CONFUSABLE_FILE_GROUPS: List<Set<Int>> = listOf(
        setOf(7, 2),       // hache (7) vs a ce / ce (2)
        setOf(5, 3, 4),    // efe (5), de (3), e (4)
        setOf(1, 3),       // be/ve (1) vs de (3)
        setOf(2, 4),       // ce/ese (2) vs e (4)
        setOf(6, 4)        // ge/je (6) vs e/he (4)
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

    private val CAPTURE_CUES = setOf("captura", "capturar", "capturo", "come", "comer", "como", "toma", "tomar", "mata", "por")

    /**
     * Entrada N-best oficial de AUT-CHESSVOICE-12:
     * 1) Aplica el aprendizaje local privado si el usuario enseñó una corrección confirmada.
     * 2) Evalúa la hipótesis principal y alternativas N-best con confianza.
     * 3) NUNCA ejecuta silenciosamente otra jugada solo porque sea legal:
     *    - Si la hipótesis #1 es una jugada explícita pero ILEGAL -> devuelve `MoveAttempt(Invalid, explicación)`!
     *    - Si existe confusión fonética (`a ce 3` vs `hache 3`, `ese 4` vs `ce 4`, `jota 4` vs `ge 4`,
     *      o dos jugadas legales distintas en columnas confusables con confianza cercana) -> devuelve `NeedsConfirmation`!
     */
    fun parseWithAlternatives(
        board: ChessBoard,
        hypotheses: List<AsrHypothesis>,
        moveNumber: Int = 1,
        learner: LocalPronunciationLearner? = null
    ): VoiceUtteranceOutcome {
        val cleaned = hypotheses
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotBlank() && it.text != "[unk]" && it.text.lowercase(Locale.ROOT) != "unk" }
        if (cleaned.isEmpty()) return VoiceUtteranceOutcome.Unrecognized

        val top = cleaned.first()

        // 1) Comprobar aprendizaje local confirmado por el usuario antes de evaluar confusiones
        val learnedRewrite = learner?.applyLearnedCorrection(top.text)
        if (learnedRewrite != null) {
            return parseSingle(board, learnedRewrite, moveNumber, allowPhoneticPrompts = false)
        }

        // 2) Evaluar hipótesis #1
        val topOutcome = parseSingle(board, top.text, moveNumber, allowPhoneticPrompts = true)

        // Comandos, confirmación fonética o jugada ambigua se devuelven directamente sin sustituir
        if (topOutcome is VoiceUtteranceOutcome.Command ||
            topOutcome is VoiceUtteranceOutcome.NeedsConfirmation
        ) {
            return topOutcome
        }

        // REGLA ESTRICTA ANTI-SUSTITUCIÓN SILENCIOSA:
        // Si la hipótesis #1 ya se interpretó como una jugada de ajedrez concreta pero es ILEGAL
        // (p. ej. "peón a e cinco" en jugada 1), NO saltamos a la hipótesis #2 solo porque #2 sea legal.
        // Solo si la hipótesis #2 es una confusión fonética directa con alta confianza preguntamos confirmación.
        if (topOutcome is VoiceUtteranceOutcome.MoveAttempt && topOutcome.resolution is MoveResolution.Invalid) {
            val altConfusable = findConfusableLegalAlternative(board, top, cleaned.drop(1), moveNumber)
            if (altConfusable != null) {
                val spokenAlt = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, altConfusable)
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = top.text,
                    candidates = listOf(altConfusable),
                    confirmationPrompt = "No es posible esa jugada. ¿Quisiste decir $spokenAlt?",
                    confusionTag = "nbest_illegal_vs_phonetic"
                )
            }
            return topOutcome
        }

        // Si hipótesis #1 resolvió una jugada legal, verificar si la alternativa #2 (con confianza cercana)
        // propone OTRA jugada legal distinta sobre columnas fonéticamente confusables (efe/de/e, h/c, b/d, g/e).
        if (topOutcome is VoiceUtteranceOutcome.MoveAttempt && topOutcome.resolution is MoveResolution.Resolved) {
            val topMove = topOutcome.resolution.move
            val rivalMove = findCloseConfusableLegalMove(board, top, topMove, cleaned.drop(1), moveNumber)
            if (rivalMove != null) {
                val p1 = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, topMove)
                val p2 = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, rivalMove)
                return VoiceUtteranceOutcome.NeedsConfirmation(
                    spokenInput = top.text,
                    candidates = listOf(topMove, rivalMove),
                    confirmationPrompt = "¿Quisiste decir $p1 o $p2?",
                    confusionTag = "nbest_phonetic_tie"
                )
            }
            return topOutcome
        }

        // Si hipótesis #1 fue Unrecognized (ruido parcial), revisar si hipótesis #2 es un comando o jugada clara
        if (topOutcome is VoiceUtteranceOutcome.Unrecognized && cleaned.size > 1) {
            for (alt in cleaned.drop(1)) {
                val altLearned = learner?.applyLearnedCorrection(alt.text)
                val altOut = parseSingle(board, altLearned ?: alt.text, moveNumber, allowPhoneticPrompts = true)
                when (altOut) {
                    is VoiceUtteranceOutcome.Command -> return altOut
                    is VoiceUtteranceOutcome.MoveAttempt -> {
                        if (altOut.resolution is MoveResolution.Resolved) {
                            val phrase = ChessMoveSpeechFormatter.formatNaturalMovePhrase(board, altOut.resolution.move)
                            // Si vino de alternativa secundaria, pedir confirmación salvo confianza muy alta
                            return if (alt.confidence >= 0.85f && altLearned != null) {
                                altOut
                            } else {
                                VoiceUtteranceOutcome.NeedsConfirmation(
                                    spokenInput = top.text,
                                    candidates = listOf(altOut.resolution.move),
                                    confirmationPrompt = "¿Quisiste decir $phrase?",
                                    confusionTag = "nbest_fallback_confirm"
                                )
                            }
                        }
                    }
                    is VoiceUtteranceOutcome.NeedsConfirmation -> return altOut
                    VoiceUtteranceOutcome.Unrecognized -> Unit
                }
            }
        }

        return topOutcome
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

        // 2. Enroques (todas las variantes habituales en español)
        if (norm.contains("enroque corto") ||
            norm.contains("enrocar corto") ||
            norm.contains("enroque en corto") ||
            norm.contains("enroque pequeno") ||
            norm.contains("enroque flanco de rey") ||
            norm == "enroque rey" ||
            norm == "o o"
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
            norm == "o o o"
        ) {
            val res = SanCodec.parseSan(board, "O-O-O")
            val explanation = if (res is MoveResolution.Invalid) {
                "Jugada $moveNumber: el enroque largo no es posible en esta posición. Di una nueva jugada."
            } else null
            return VoiceUtteranceOutcome.MoveAttempt(res, explanation)
        }

        // 2b. Captura al paso explícita
        if (norm == "al paso" || norm == "captura al paso" || norm == "comer al paso") {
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

        // 3. Detector explícito de confusiones fonéticas críticas en español LatAm ANTES de descartar "a"
        if (allowPhoneticPrompts) {
            checkPhoneticConfusionSpecialCases(board, rawSpokenText, norm)?.let { return it }
        }

        // 4. Atajo directo SAN / UCI compacto ("Cf3", "e4", "h3", "e2e4")
        val rawTrim = rawSpokenText.trim()
        if (!rawTrim.contains(' ')) {
            val uciMatch = board.legalMoves().firstOrNull { it.toUci().equals(rawTrim, ignoreCase = true) }
            if (uciMatch != null) return VoiceUtteranceOutcome.MoveAttempt(MoveResolution.Resolved(uciMatch))
            val sanDirect = SanCodec.parseSan(board, rawTrim)
            if (sanDirect !is MoveResolution.Invalid) return VoiceUtteranceOutcome.MoveAttempt(sanDirect)
        }

        // Pre-fusionar variantes de 2 palabras de "hache": "a che" / "ah che" -> "hache"
        val normalizedMerged = mergeMultiWordLetters(norm)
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
        moveNumber: Int
    ): Move? {
        // AUT-CHESSVOICE-12B: agregar la masa probabilística de todas las variantes N-best que
        // decodifican la MISMA jugada canónica (p. ej. "a che tres" + "hache tres" -> h2h3),
        // evitando confirmaciones innecesarias cuando la jugada principal domina claramente.
        val massByMove = LinkedHashMap<Move, Float>()
        massByMove[topMove] = top.confidence
        for (alt in alternatives.take(4)) {
            val out = parseSingle(board, alt.text, moveNumber, allowPhoneticPrompts = false)
            if (out is VoiceUtteranceOutcome.MoveAttempt && out.resolution is MoveResolution.Resolved) {
                val altMove = out.resolution.move
                massByMove[altMove] = (massByMove[altMove] ?: 0f) + alt.confidence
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
        moveNumber: Int
    ): Move? {
        val topNorm = normalizeText(top.text)
        // Solo ofrecer confirmación desde alternativa #2 si la diferencia de confianza es pequeña (< 0.18)
        // y la alternativa está en una columna fonéticamente confusable
        for (alt in alternatives.take(2)) {
            if (abs(top.confidence - alt.confidence) > 0.18f) continue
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

    private fun detectVoiceCommand(norm: String): VoiceCommand? = when {
        // Confirmaciones explícitas (sí / no)
        norm == "si" || norm == "si confirmo" || norm == "confirmo" || norm == "confirmar" || norm == "correcto" ||
            norm == "afirmativo" || norm == "claro" || norm == "dale" || norm == "la primera" ->
            VoiceCommand.CONFIRM_YES
        norm == "no" || norm == "no cancelar" || norm == "cancelar" || norm == "cancela" || norm == "negativo" || norm == "anular" ->
            VoiceCommand.CONFIRM_NO

        // 1. Repetir última jugada
        norm == "repetir" || norm == "repite" ||
            norm.contains("repetir jugada") || norm.contains("repite la jugada") ||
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
        norm.contains("en que jugada estamos") || norm.contains("que jugada es") ||
            norm.contains("numero de jugada") || norm.contains("cuantas jugadas") ->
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

    /**
     * Frase natural en minúsculas para insertar dentro de confirmaciones habladas:
     * p. ej. "caballo a efe tres", "alfil captura en ce cuatro", "enroque corto".
     */
    fun formatNaturalMovePhrase(
        boardBefore: ChessBoard,
        move: Move
    ): String = when {
        move.isCastleKingSide -> "enroque corto"
        move.isCastleQueenSide -> "enroque largo"
        else -> {
            val piece = boardBefore.pieceAt(move.from)
            val pieceName = piece?.let { SpanishChessGrammar.pieceWord(it.type) } ?: "pieza"
            val isCapture = boardBefore.pieceAt(move.to) != null || move.isEnPassant
            val toText = SpanishChessGrammar.squarePhrase(move.to)
            val core = if (isCapture) "$pieceName captura en $toText" else "$pieceName a $toText"
            if (move.promotion != null) {
                "$core coronando ${SpanishChessGrammar.pieceWord(move.promotion!!)}"
            } else {
                core
            }
        }
    }

    /**
     * Confirmación hablada de la jugada del usuario (Sección 4):
     * «Has jugado caballo a efe tres».
     */
    fun formatUserMoveConfirmation(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus
    ): String {
        val phrase = formatNaturalMovePhrase(boardBefore, move)
        val suffix = formatStatusSuffix(statusAfter)
        return "Has jugado $phrase$suffix."
    }

    /**
     * Anuncio hablado de la respuesta del rival (Sección 4):
     * «Mi respuesta es caballo a ce seis».
     */
    fun formatOpponentReplyAnnouncement(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus
    ): String {
        val phrase = formatNaturalMovePhrase(boardBefore, move)
        val suffix = formatStatusSuffix(statusAfter)
        return "Mi respuesta es $phrase$suffix."
    }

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
        return "$base${formatStatusSuffix(statusAfter)}"
    }

    private fun formatStatusSuffix(statusAfter: GameStatus): String = when (statusAfter) {
        is GameStatus.Checkmate -> ", jaque mate"
        is GameStatus.Ongoing -> if (statusAfter.inCheck) ", jaque" else ""
        GameStatus.Stalemate -> ", tablas por ahogado"
        GameStatus.DrawFiftyMoveRule -> ", tablas por cincuenta jugadas"
        GameStatus.DrawThreefoldRepetition -> ", tablas por repetición"
        GameStatus.DrawInsufficientMaterial -> ", tablas por material insuficiente"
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
