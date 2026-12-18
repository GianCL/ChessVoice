package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class TacticsDifficulty(
    val displayName: String,
    val minRating: Int,
    val maxRating: Int
) {
    BASICO("Básico", 700, 1050),
    INTERMEDIO("Intermedio", 1051, 1400),
    AVANZADO("Avanzado", 1401, 1750),
    EXPERTO("Experto", 1751, 2200)
}

@Serializable
data class TacticsPuzzle(
    val id: String,
    val title: String,
    val theme: String,
    val difficulty: TacticsDifficulty,
    val rating: Int,
    val fen: String,
    /**
     * Secuencia UCI completa: índice par (0, 2, 4...) = jugada del usuario;
     * índice impar (1, 3...) = respuesta forzada del rival.
     */
    val solutionUci: List<String>,
    val hintText: String,
    val expectsCheckmateAtEnd: Boolean = false,
    val sourceLicense: String = "CC0 / Dominio público (motivos tácticos abiertos)"
)

@Serializable
data class TacticsProgress(
    val schemaVersion: Int = 1,
    val solvedPuzzleIds: Set<String> = emptySet(),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalAttempts: Int = 0,
    val tacticalRating: Int = 900
)

class FileTacticsProgressStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): TacticsProgress {
        if (!file.exists() || !file.isFile) return TacticsProgress()
        return runCatching {
            json.decodeFromString<TacticsProgress>(file.readText(Charsets.UTF_8))
        }.getOrElse { TacticsProgress() }
    }

    @Synchronized
    fun save(progress: TacticsProgress) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(progress), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}

/**
 * Colección táctica inicial progresiva (100 % libre, dominio público / motivos clásicos,
 * verificada algorítmicamente en pruebas unitarias).
 * Arquitectura preparada para importar paquetes externos CC0 de Lichess en futuras versiones.
 */
object BuiltInTacticsPack {

    val puzzles: List<TacticsPuzzle> = listOf(
        // === BÁSICO (700 - 1050) ===
        TacticsPuzzle(
            id = "tac_001",
            title = "Mate del pasillo",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.BASICO,
            rating = 750,
            fen = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
            solutionUci = listOf("d1d8"),
            hintText = "Aprovecha la debilidad en la octava fila bajando con tu torre.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_002",
            title = "Mate del beso de la dama",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.BASICO,
            rating = 800,
            fen = "7k/5K2/8/8/8/8/6Q1/8 w - - 0 1",
            solutionUci = listOf("g2g7"),
            hintText = "Tu rey protege g7; acerca la dama frente al rey rival para dar jaque mate.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_003",
            title = "Dama apoyada por alfil",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.BASICO,
            rating = 840,
            fen = "r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
            solutionUci = listOf("f3f7"),
            hintText = "El punto f7 solo está defendido por el rey negro; atácalo con la dama.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_004",
            title = "Mate con torre en la esquina",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.BASICO,
            rating = 880,
            fen = "7k/5K1p/8/8/8/8/8/R7 w - - 0 1",
            solutionUci = listOf("a1a8"),
            hintText = "Tu rey corta la salida al rey rival; lleva la torre a la última fila.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_005",
            title = "Captura de dama indefensa",
            theme = "Pieza colgada",
            difficulty = TacticsDifficulty.BASICO,
            rating = 920,
            fen = "4k3/8/8/3q4/8/4N3/8/4K3 w - - 0 1",
            solutionUci = listOf("e3d5"),
            hintText = "La dama negra está sin defensa al alcance de tu caballo.",
            expectsCheckmateAtEnd = false
        ),
        TacticsPuzzle(
            id = "tac_006",
            title = "Mate del pasillo con negras",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.BASICO,
            rating = 980,
            fen = "4r1k1/5ppp/8/8/8/8/5PPP/6K1 b - - 0 1",
            solutionUci = listOf("e8e1"),
            hintText = "Juegas con negras: el rey blanco está encerrado detrás de sus peones.",
            expectsCheckmateAtEnd = true
        ),

        // === INTERMEDIO (1051 - 1400) ===
        TacticsPuzzle(
            id = "tac_007",
            title = "Horquilla real de caballo",
            theme = "Doble ataque",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1120,
            fen = "4k3/1q6/8/8/4N3/8/8/4K3 w - - 0 1",
            solutionUci = listOf("e4d6", "e8d7", "d6b7"),
            hintText = "Salta con el caballo a una casilla que dé jaque al rey y ataque la dama.",
            expectsCheckmateAtEnd = false
        ),
        TacticsPuzzle(
            id = "tac_008",
            title = "Clavada mortal con alfil",
            theme = "Clavada",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1180,
            fen = "6k1/8/4q3/8/8/8/P1B5/6K1 w - - 0 1",
            solutionUci = listOf("c2b3", "e6b3", "a2b3"),
            hintText = "Coloca tu alfil en la gran diagonal para clavar la dama negra contra su rey.",
            expectsCheckmateAtEnd = false
        ),
        TacticsPuzzle(
            id = "tac_009",
            title = "Escalera de torres",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1230,
            fen = "3k4/R7/8/8/8/8/1R6/4K3 w - - 0 1",
            solutionUci = listOf("b2b8"),
            hintText = "Una torre corta la séptima fila; remata con la otra torre en la octava.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_010",
            title = "Coronación con jaque mate",
            theme = "Coronación",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1280,
            fen = "7k/4P3/6K1/8/8/8/8/8 w - - 0 1",
            solutionUci = listOf("e7e8q"),
            hintText = "Corona tu peón en dama para dar mate inmediato en la octava fila.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_011",
            title = "Mate árabe",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1330,
            fen = "7k/2R5/5N2/8/8/8/8/6K1 w - - 0 1",
            solutionUci = listOf("c7h7"),
            hintText = "El caballo controla g8 y protege h7; remata con tu torre.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_012",
            title = "Mate de la coz",
            theme = "Mate en 1",
            difficulty = TacticsDifficulty.INTERMEDIO,
            rating = 1380,
            fen = "6rk/6pp/7N/8/8/8/8/6K1 w - - 0 1",
            solutionUci = listOf("h6f7"),
            hintText = "El rey negro está rodeado por sus propias piezas; salta con el caballo.",
            expectsCheckmateAtEnd = true
        ),

        // === AVANZADO (1401 - 1750) ===
        TacticsPuzzle(
            id = "tac_013",
            title = "Sacrificio de dama y pasillo",
            theme = "Desviación",
            difficulty = TacticsDifficulty.AVANZADO,
            rating = 1480,
            fen = "2r3k1/5ppp/8/8/8/8/3Q1PPP/3R2K1 w - - 0 1",
            solutionUci = listOf("d2d8", "c8d8", "d1d8"),
            hintText = "Desvía la torre negra de la octava fila sacrificando tu dama en d8.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_014",
            title = "Mate de Légal",
            theme = "Mate en 2",
            difficulty = TacticsDifficulty.AVANZADO,
            rating = 1550,
            fen = "r2qkbnr/ppp2ppp/2np4/4N3/2B1P3/2N5/PPPP1PPP/R1BbK2R w KQkq - 0 6",
            solutionUci = listOf("c4f7", "e8e7", "c3d5"),
            hintText = "Comienza con un jaque de alfil en f7 y remata con tu caballo central.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_015",
            title = "Mate de Anastasia",
            theme = "Mate en 2",
            difficulty = TacticsDifficulty.AVANZADO,
            rating = 1630,
            fen = "5r1k/4Nppp/8/7Q/8/4R3/5PPP/6K1 w - - 0 1",
            solutionUci = listOf("h5h7", "h8h7", "e3h3"),
            hintText = "Sacrifica la dama en h7 para abrir paso a la torre por la columna h.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_016",
            title = "Subpromoción con horquilla",
            theme = "Subpromoción",
            difficulty = TacticsDifficulty.AVANZADO,
            rating = 1710,
            fen = "8/q1P1k3/8/8/8/8/8/4K3 w - - 0 1",
            solutionUci = listOf("c7c8n", "e7d7", "c8a7"),
            hintText = "Promociona a caballo para dar jaque al rey y ganar la dama en a7.",
            expectsCheckmateAtEnd = false
        ),

        // === EXPERTO (1751 - 2200) ===
        TacticsPuzzle(
            id = "tac_017",
            title = "Sacrificio de dama para coz",
            theme = "Mate en 2",
            difficulty = TacticsDifficulty.EXPERTO,
            rating = 1850,
            fen = "5r1k/6pp/7N/8/8/1Q6/8/6K1 w - - 0 1",
            solutionUci = listOf("b3g8", "f8g8", "h6f7"),
            hintText = "Sacrifica tu dama en g8 para obligar a la torre negra a encerrar a su rey.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_018",
            title = "Mate de Boden",
            theme = "Mate en 2",
            difficulty = TacticsDifficulty.EXPERTO,
            rating = 1940,
            fen = "2kr4/pp1n1ppp/2p5/8/5B2/2QB4/PPP2PPP/2KR4 w - - 0 1",
            solutionUci = listOf("c3c6", "b7c6", "d3a6"),
            hintText = "Sacrifica la dama en c6 para abrir la diagonal decisiva a tus dos alfiles.",
            expectsCheckmateAtEnd = true
        ),
        TacticsPuzzle(
            id = "tac_019",
            title = "Desviación y clavada en octava",
            theme = "Clavada táctica",
            difficulty = TacticsDifficulty.EXPERTO,
            rating = 2020,
            fen = "4r1k1/3q1ppp/8/8/8/8/5PPP/3RR1K1 w - - 0 1",
            solutionUci = listOf("e1e8", "d7e8", "d1d8"),
            hintText = "Elimina la torre en e8 para atraer la dama negra y clavarla con tu segunda torre.",
            expectsCheckmateAtEnd = false
        ),
        TacticsPuzzle(
            id = "tac_020",
            title = "Mate de la Ópera (Morphy)",
            theme = "Mate en 2",
            difficulty = TacticsDifficulty.EXPERTO,
            rating = 2120,
            fen = "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 1 16",
            solutionUci = listOf("b3b8", "d7b8", "d1d8"),
            hintText = "Sacrifica la dama en b8 para desviar al caballo y rematar con la torre en d8.",
            expectsCheckmateAtEnd = true
        )
    )

    fun byDifficulty(difficulty: TacticsDifficulty?): List<TacticsPuzzle> =
        if (difficulty == null) puzzles else puzzles.filter { it.difficulty == difficulty }
}
