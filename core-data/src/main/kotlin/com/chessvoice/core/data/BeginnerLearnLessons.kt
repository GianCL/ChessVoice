package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

enum class BeginnerModuleId(val titleEs: String, val subtitleEs: String) {
    PIECES("Módulo 1 · Las piezas", "Domina cada movimiento capturando estrellas"),
    FUNDAMENTALS("Módulo 2 · Fundamentos", "Capturas, defensa, jaque y mate básico"),
    SPECIAL_RULES("Módulo 3 · Reglas especiales", "Enroque, al paso, coronación y ahogado")
}

enum class BeginnerLessonGoalType {
    COLLECT_STARS,
    CAPTURE_TARGET,
    EXACT_MOVE,
    GIVE_CHECK,
    ESCAPE_CHECK,
    CHECKMATE,
    CASTLING,
    EN_PASSANT,
    PROMOTION,
    STALEMATE
}

data class BeginnerLesson(
    val id: String,
    val module: BeginnerModuleId,
    val titleEs: String,
    val objectiveEs: String,
    val hintEs: String,
    val fen: String,
    val goalType: BeginnerLessonGoalType,
    val targetStars: List<String> = emptyList(),
    val expectedMovesUci: Set<String> = emptySet(),
    val parMoves: Int = 1
)

@Serializable
data class BeginnerLearnProgressState(
    val schemaVersion: Int = 1,
    val starsByLessonId: Map<String, Int> = emptyMap()
) {
    fun totalStars(): Int = starsByLessonId.values.sum()
    fun completedCount(): Int = starsByLessonId.values.count { it > 0 }
    fun maxPossibleStars(): Int = BeginnerLearnLessons.all.size * 3
    fun starsFor(lessonId: String): Int = (starsByLessonId[lessonId] ?: 0).coerceIn(0, 3)
}

/**
 * Academia interactiva **«Desde Cero»** (`AUT-91`):
 * 100 % original en español (cero textos, SVGs, audios ni código AGPL de terceros).
 * 3 módulos · 15 lecciones validadas legalmente con `:core-chess`.
 */
object BeginnerLearnLessons {

    val all: List<BeginnerLesson> = listOf(
        // === Módulo 1: Las piezas (capturar estrellas en el mínimo de jugadas) ===
        BeginnerLesson(
            id = "piece_rook",
            module = BeginnerModuleId.PIECES,
            titleEs = "Torre",
            objectiveEs = "La torre avanza en línea recta. Recoge las estrellas b6 y f6.",
            hintEs = "Sube por la columna b hasta b6 y luego cruza hacia f6.",
            fen = "k7/8/8/8/8/8/1R6/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("b6", "f6"),
            parMoves = 2
        ),
        BeginnerLesson(
            id = "piece_bishop",
            module = BeginnerModuleId.PIECES,
            titleEs = "Alfil",
            objectiveEs = "El alfil se desliza por diagonales. Recoge las estrellas f5 y c8.",
            hintEs = "Mantén el color claro: c2 → f5 → c8.",
            fen = "k7/8/8/8/8/8/2B5/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("f5", "c8"),
            parMoves = 2
        ),
        BeginnerLesson(
            id = "piece_queen",
            module = BeginnerModuleId.PIECES,
            titleEs = "Dama",
            objectiveEs = "La dama combina torre y alfil. Recoge las estrellas d7 y g4.",
            hintEs = "Sube recto a d7 y luego baja en diagonal a g4.",
            fen = "k7/8/8/8/8/8/3Q4/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("d7", "g4"),
            parMoves = 2
        ),
        BeginnerLesson(
            id = "piece_king",
            module = BeginnerModuleId.PIECES,
            titleEs = "Rey",
            objectiveEs = "El rey da pasos de una casilla. Recoge las estrellas e3 y f4.",
            hintEs = "Avanza una casilla cada vez: e2 → e3 → f4.",
            fen = "k7/8/8/8/8/8/4K3/8 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("e3", "f4"),
            parMoves = 2
        ),
        BeginnerLesson(
            id = "piece_knight",
            module = BeginnerModuleId.PIECES,
            titleEs = "Caballo",
            objectiveEs = "El caballo salta en forma de L. Recoge las estrellas c4 y e5.",
            hintEs = "Salta dos casillas y gira una: b2 → c4 → e5.",
            fen = "k7/8/8/8/8/8/1N6/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("c4", "e5"),
            parMoves = 2
        ),
        BeginnerLesson(
            id = "piece_pawn",
            module = BeginnerModuleId.PIECES,
            titleEs = "Peón",
            objectiveEs = "El peón avanza hacia adelante; en su salida puede dar dos pasos. Llega a e4 y e5.",
            hintEs = "Aprovecha el doble paso e2 → e4 y luego avanza a e5.",
            fen = "k7/8/8/8/8/8/4P3/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.COLLECT_STARS,
            targetStars = listOf("e4", "e5"),
            parMoves = 2
        ),

        // === Módulo 2: Fundamentos ===
        BeginnerLesson(
            id = "basic_capture",
            module = BeginnerModuleId.FUNDAMENTALS,
            titleEs = "Capturar piezas indefensas",
            objectiveEs = "El caballo negro en e5 no tiene defensa. Captúralo con tu torre.",
            hintEs = "Sube tu torre de e2 hasta e5.",
            fen = "6k1/8/8/4n3/8/8/4R3/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.CAPTURE_TARGET,
            targetStars = listOf("e5"),
            expectedMovesUci = setOf("e2e5"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "basic_protect",
            module = BeginnerModuleId.FUNDAMENTALS,
            titleEs = "Proteger",
            objectiveEs = "La torre negra amenaza tu alfil en d2. Defiéndelo colocando tu torre detrás.",
            hintEs = "Mueve la torre desde a1 a d1 para respaldar al alfil.",
            fen = "6k1/8/8/8/3r4/8/3B4/R3K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.EXACT_MOVE,
            targetStars = listOf("d1"),
            expectedMovesUci = setOf("a1d1"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "basic_check",
            module = BeginnerModuleId.FUNDAMENTALS,
            titleEs = "Dar jaque",
            objectiveEs = "Ataca directamente al rey negro con una jugada de torre.",
            hintEs = "Coloca tu torre en la octava fila (a8) o en la columna e (e2).",
            fen = "4k3/8/8/8/8/8/R7/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.GIVE_CHECK,
            targetStars = listOf("a8", "e2"),
            expectedMovesUci = setOf("a2a8", "a2e2"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "basic_escape_check",
            module = BeginnerModuleId.FUNDAMENTALS,
            titleEs = "Salir del jaque",
            objectiveEs = "Tu rey está en jaque. Captura la torre invasora o sal de la columna e.",
            hintEs = "Puedes capturar en e2 o mover el rey a d1 o f1.",
            fen = "6k1/8/8/8/8/8/4r3/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.ESCAPE_CHECK,
            targetStars = listOf("e2", "d1", "f1"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "basic_mate",
            module = BeginnerModuleId.FUNDAMENTALS,
            titleEs = "Jaque mate básico",
            objectiveEs = "Encierra al rey negro tras sus propios peones en la octava fila.",
            hintEs = "Sube la torre desde a1 hasta a8 para dar mate del pasillo.",
            fen = "6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1",
            goalType = BeginnerLessonGoalType.CHECKMATE,
            targetStars = listOf("a8"),
            expectedMovesUci = setOf("a1a8"),
            parMoves = 1
        ),

        // === Módulo 3: Reglas especiales ===
        BeginnerLesson(
            id = "special_castling",
            module = BeginnerModuleId.SPECIAL_RULES,
            titleEs = "Enroque",
            objectiveEs = "Pon a salvo tu rey y activa una torre con un solo movimiento especial.",
            hintEs = "Desplaza el rey dos casillas hacia la torre (g1 o c1).",
            fen = "4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1",
            goalType = BeginnerLessonGoalType.CASTLING,
            targetStars = listOf("g1", "c1"),
            expectedMovesUci = setOf("e1g1", "e1c1"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "special_en_passant",
            module = BeginnerModuleId.SPECIAL_RULES,
            titleEs = "Captura al paso",
            objectiveEs = "El peón negro acaba de avanzar dos casillas desde d7. Captúralo al paso.",
            hintEs = "Lleva tu peón de e5 en diagonal hasta d6.",
            fen = "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
            goalType = BeginnerLessonGoalType.EN_PASSANT,
            targetStars = listOf("d6"),
            expectedMovesUci = setOf("e5d6"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "special_promotion",
            module = BeginnerModuleId.SPECIAL_RULES,
            titleEs = "Coronación",
            objectiveEs = "Tu peón está a un paso de la octava fila. Promociónalo a una pieza fuerte.",
            hintEs = "Avanza el peón de c7 a c8 y elige dama (o la pieza que prefieras).",
            fen = "6k1/2P5/8/8/8/8/8/4K3 w - - 0 1",
            goalType = BeginnerLessonGoalType.PROMOTION,
            targetStars = listOf("c8"),
            parMoves = 1
        ),
        BeginnerLesson(
            id = "special_stalemate",
            module = BeginnerModuleId.SPECIAL_RULES,
            titleEs = "Ahogado",
            objectiveEs = "Deja al rey negro sin casillas legales y sin darle jaque (tablas por ahogado).",
            hintEs = "Mueve la dama desde g1 a g6 para encerrar al rey en h8 sin atacarlo.",
            fen = "7k/5K2/8/8/8/8/8/6Q1 w - - 0 1",
            goalType = BeginnerLessonGoalType.STALEMATE,
            targetStars = listOf("g6"),
            expectedMovesUci = setOf("g1g6"),
            parMoves = 1
        )
    )

    fun lessonsForModule(module: BeginnerModuleId): List<BeginnerLesson> =
        all.filter { it.module == module }

    fun computeStars(movesUsed: Int, parMoves: Int): Int {
        val safePar = parMoves.coerceAtLeast(1)
        return when {
            movesUsed <= safePar -> 3
            movesUsed <= safePar + 2 -> 2
            else -> 1
        }
    }
}

class BeginnerLearnProgressStore(
    private val file: File? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var memoryState: BeginnerLearnProgressState = BeginnerLearnProgressState()

    @Synchronized
    fun load(): BeginnerLearnProgressState {
        val f = file ?: return memoryState
        if (!f.exists()) return memoryState
        return runCatching {
            val decoded = json.decodeFromString<BeginnerLearnProgressState>(f.readText(Charsets.UTF_8))
            memoryState = decoded
            decoded
        }.getOrElse { memoryState }
    }

    @Synchronized
    fun recordLessonStars(lessonId: String, stars: Int): BeginnerLearnProgressState {
        val current = load()
        val bounded = stars.coerceIn(1, 3)
        val prev = current.starsByLessonId[lessonId] ?: 0
        if (bounded <= prev) return current
        val next = current.copy(starsByLessonId = current.starsByLessonId + (lessonId to bounded))
        memoryState = next
        val f = file
        if (f != null) {
            runCatching {
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, "${f.name}.tmp")
                tmp.writeText(json.encodeToString(next), Charsets.UTF_8)
                if (!tmp.renameTo(f)) {
                    f.writeText(json.encodeToString(next), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
        return next
    }
}
