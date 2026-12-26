package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Categorías oficiales del explorador de temas tácticos inspirado en Lichess (`AUT-91`):
 * `Recomendado` + 10 categorías exactas en español.
 */
enum class TacticsThemeGroup(val titleEs: String) {
    RECOMMENDED("Recomendado"),
    PHASES("Fases"),
    OPENINGS("Por aperturas"),
    THEMES("Temas"),
    ADVANCED("Avanzado"),
    MATES("Mates"),
    MATE_PATTERNS("Temas de mate"),
    SPECIAL_MOVES("Movimientos especiales"),
    OBJECTIVES("Objetivos"),
    LENGTH("Duración"),
    ORIGIN("Origen")
}

data class TacticsThemeEntry(
    val id: String,
    val labelEs: String,
    val group: TacticsThemeGroup,
    val lichessTag: String,
    val openingPrefix: String? = null,
    val isPlayerGames: Boolean = false,
    val isRecommendedMix: Boolean = false,
    val isPopularTop8: Boolean = false
)

@Serializable
data class SupplementaryTacticPuzzle(
    val id: String,
    val fen: String,
    val movesUci: String,
    val rating: Int,
    val themes: String,
    val openingTags: String = "",
    val sourceLabel: String = "Lichess CC0"
)

@Serializable
data class PlayerMistakeRecord(
    val id: String,
    val fen: String,
    val solutionUci: String,
    val rating: Int = 1200,
    val gameTitle: String = "",
    val classificationSymbol: String = "?",
    val createdAtMs: Long = 0L
)

@Serializable
data class PlayerMistakeArchive(
    val schemaVersion: Int = 1,
    val records: List<PlayerMistakeRecord> = emptyList()
)

/**
 * Catálogo completo de temas tácticos (`Recomendado` + 10 categorías, `AUT-91`).
 * Muestra siempre conteos locales reales (sin inventar conteos de la web).
 */
object TacticsThemeCatalog {

    val allThemes: List<TacticsThemeEntry> = listOf(
        // Recomendado
        TacticsThemeEntry("mix", "Mezcla equilibrada", TacticsThemeGroup.RECOMMENDED, "mix", isRecommendedMix = true),

        // Fases
        TacticsThemeEntry("opening", "Apertura", TacticsThemeGroup.PHASES, "opening", isPopularTop8 = true),
        TacticsThemeEntry("middlegame", "Medio juego", TacticsThemeGroup.PHASES, "middlegame"),
        TacticsThemeEntry("endgame", "Final", TacticsThemeGroup.PHASES, "endgame", isPopularTop8 = true),
        TacticsThemeEntry("rookEndgame", "Final de torres", TacticsThemeGroup.PHASES, "rookEndgame"),
        TacticsThemeEntry("bishopEndgame", "Final de alfiles", TacticsThemeGroup.PHASES, "bishopEndgame"),
        TacticsThemeEntry("pawnEndgame", "Final de peones", TacticsThemeGroup.PHASES, "pawnEndgame"),
        TacticsThemeEntry("knightEndgame", "Final de caballos", TacticsThemeGroup.PHASES, "knightEndgame"),
        TacticsThemeEntry("queenEndgame", "Final de damas", TacticsThemeGroup.PHASES, "queenEndgame"),
        TacticsThemeEntry("queenRookEndgame", "Final de dama y torre", TacticsThemeGroup.PHASES, "queenRookEndgame"),

        // Por aperturas (cruzadas con lichess_eco.tsv)
        TacticsThemeEntry("op_sicilian", "Sicilian Defense", TacticsThemeGroup.OPENINGS, "Sicilian_Defense", openingPrefix = "Sicilian"),
        TacticsThemeEntry("op_french", "French Defense", TacticsThemeGroup.OPENINGS, "French_Defense", openingPrefix = "French"),
        TacticsThemeEntry("op_queens_pawn", "Queen's Pawn Game", TacticsThemeGroup.OPENINGS, "Queens_Pawn_Game", openingPrefix = "Queen's Pawn"),
        TacticsThemeEntry("op_italian", "Italian Game", TacticsThemeGroup.OPENINGS, "Italian_Game", openingPrefix = "Italian"),
        TacticsThemeEntry("op_caro_kann", "Caro-Kann Defense", TacticsThemeGroup.OPENINGS, "Caro-Kann_Defense", openingPrefix = "Caro-Kann"),
        TacticsThemeEntry("op_scandinavian", "Scandinavian Defense", TacticsThemeGroup.OPENINGS, "Scandinavian_Defense", openingPrefix = "Scandinavian"),
        TacticsThemeEntry("op_qgd", "Queen's Gambit Declined", TacticsThemeGroup.OPENINGS, "Queens_Gambit_Declined", openingPrefix = "Queen's Gambit Declined"),
        TacticsThemeEntry("op_english", "English Opening", TacticsThemeGroup.OPENINGS, "English_Opening", openingPrefix = "English"),
        TacticsThemeEntry("op_ruy_lopez", "Ruy Lopez", TacticsThemeGroup.OPENINGS, "Ruy_Lopez", openingPrefix = "Ruy Lopez"),
        TacticsThemeEntry("op_scotch", "Scotch Game", TacticsThemeGroup.OPENINGS, "Scotch_Game", openingPrefix = "Scotch"),
        TacticsThemeEntry("op_indian", "Indian Defense", TacticsThemeGroup.OPENINGS, "Indian_Defense", openingPrefix = "Indian"),
        TacticsThemeEntry("op_philidor", "Philidor Defense", TacticsThemeGroup.OPENINGS, "Philidor_Defense", openingPrefix = "Philidor"),

        // Temas
        TacticsThemeEntry("advancedPawn", "Peón avanzado", TacticsThemeGroup.THEMES, "advancedPawn"),
        TacticsThemeEntry("attackingF2F7", "Atacando f2 o f7", TacticsThemeGroup.THEMES, "attackingF2F7"),
        TacticsThemeEntry("capturingDefender", "Capturar al defensor", TacticsThemeGroup.THEMES, "capturingDefender"),
        TacticsThemeEntry("discoveredAttack", "Ataque a la descubierta", TacticsThemeGroup.THEMES, "discoveredAttack"),
        TacticsThemeEntry("doubleCheck", "Jaque doble", TacticsThemeGroup.THEMES, "doubleCheck"),
        TacticsThemeEntry("exposedKing", "Rey expuesto", TacticsThemeGroup.THEMES, "exposedKing"),
        TacticsThemeEntry("fork", "Ataque doble (horquilla)", TacticsThemeGroup.THEMES, "fork", isPopularTop8 = true),
        TacticsThemeEntry("hangingPiece", "Pieza colgada", TacticsThemeGroup.THEMES, "hangingPiece"),
        TacticsThemeEntry("kingsideAttack", "Ataque en el flanco de rey", TacticsThemeGroup.THEMES, "kingsideAttack"),
        TacticsThemeEntry("pin", "Clavada", TacticsThemeGroup.THEMES, "pin", isPopularTop8 = true),
        TacticsThemeEntry("queensideAttack", "Ataque en el flanco de dama", TacticsThemeGroup.THEMES, "queensideAttack"),
        TacticsThemeEntry("sacrifice", "Sacrificio", TacticsThemeGroup.THEMES, "sacrifice", isPopularTop8 = true),
        TacticsThemeEntry("skewer", "Pincho (enfilada)", TacticsThemeGroup.THEMES, "skewer"),
        TacticsThemeEntry("trappedPiece", "Pieza atrapada", TacticsThemeGroup.THEMES, "trappedPiece"),

        // Avanzado
        TacticsThemeEntry("attraction", "Atracción", TacticsThemeGroup.ADVANCED, "attraction"),
        TacticsThemeEntry("clearance", "Despeje", TacticsThemeGroup.ADVANCED, "clearance"),
        TacticsThemeEntry("collinearMove", "Movimiento colinear", TacticsThemeGroup.ADVANCED, "collinearMove"),
        TacticsThemeEntry("discoveredCheck", "Jaque a la descubierta", TacticsThemeGroup.ADVANCED, "discoveredCheck"),
        TacticsThemeEntry("defensiveMove", "Movimiento defensivo", TacticsThemeGroup.ADVANCED, "defensiveMove"),
        TacticsThemeEntry("deflection", "Desviación", TacticsThemeGroup.ADVANCED, "deflection"),
        TacticsThemeEntry("interference", "Interferencia", TacticsThemeGroup.ADVANCED, "interference"),
        TacticsThemeEntry("intermezzo", "Jugada intermedia", TacticsThemeGroup.ADVANCED, "intermezzo"),
        TacticsThemeEntry("quietMove", "Jugada tranquila", TacticsThemeGroup.ADVANCED, "quietMove"),
        TacticsThemeEntry("xRayAttack", "Ataque por rayos X", TacticsThemeGroup.ADVANCED, "xRayAttack"),
        TacticsThemeEntry("zugzwang", "Zugzwang", TacticsThemeGroup.ADVANCED, "zugzwang"),

        // Mates
        TacticsThemeEntry("mate", "Jaque mate", TacticsThemeGroup.MATES, "mate"),
        TacticsThemeEntry("mateIn1", "Mate en 1", TacticsThemeGroup.MATES, "mateIn1", isPopularTop8 = true),
        TacticsThemeEntry("mateIn2", "Mate en 2", TacticsThemeGroup.MATES, "mateIn2", isPopularTop8 = true),
        TacticsThemeEntry("mateIn3", "Mate en 3", TacticsThemeGroup.MATES, "mateIn3"),
        TacticsThemeEntry("mateIn4", "Mate en 4", TacticsThemeGroup.MATES, "mateIn4"),
        TacticsThemeEntry("mateIn5", "Mate en 5 o más", TacticsThemeGroup.MATES, "mateIn5"),

        // Temas de mate
        TacticsThemeEntry("anastasiaMate", "Mate de Anastasia", TacticsThemeGroup.MATE_PATTERNS, "anastasiaMate"),
        TacticsThemeEntry("arabianMate", "Mate árabe", TacticsThemeGroup.MATE_PATTERNS, "arabianMate"),
        TacticsThemeEntry("backRankMate", "Mate del pasillo", TacticsThemeGroup.MATE_PATTERNS, "backRankMate", isPopularTop8 = true),
        TacticsThemeEntry("balestraMate", "Mate de alfil y dama", TacticsThemeGroup.MATE_PATTERNS, "balestraMate"),
        TacticsThemeEntry("blindSwineMate", "Mate del cerdo ciego", TacticsThemeGroup.MATE_PATTERNS, "blindSwineMate"),
        TacticsThemeEntry("bodenMate", "Mate de Boden", TacticsThemeGroup.MATE_PATTERNS, "bodenMate"),
        TacticsThemeEntry("cornerMate", "Mate de la esquina", TacticsThemeGroup.MATE_PATTERNS, "cornerMate"),
        TacticsThemeEntry("doubleBishopMate", "Mate de los dos alfiles", TacticsThemeGroup.MATE_PATTERNS, "doubleBishopMate"),
        TacticsThemeEntry("cozioMate", "Mate de Cozio", TacticsThemeGroup.MATE_PATTERNS, "cozioMate"),
        TacticsThemeEntry("epauletteMate", "Mate de las hombreras", TacticsThemeGroup.MATE_PATTERNS, "epauletteMate"),
        TacticsThemeEntry("hookMate", "Mate del gancho", TacticsThemeGroup.MATE_PATTERNS, "hookMate"),
        TacticsThemeEntry("killBoxMate", "Mate del recuadro mortal", TacticsThemeGroup.MATE_PATTERNS, "killBoxMate"),
        TacticsThemeEntry("pillsburyMate", "Mate de Pillsbury", TacticsThemeGroup.MATE_PATTERNS, "pillsburyMate"),
        TacticsThemeEntry("morphyMate", "Mate de Morphy", TacticsThemeGroup.MATE_PATTERNS, "morphyMate"),
        TacticsThemeEntry("operaMate", "Mate de la Ópera", TacticsThemeGroup.MATE_PATTERNS, "operaMate"),
        TacticsThemeEntry("dovetailMate", "Mate cola de golondrina", TacticsThemeGroup.MATE_PATTERNS, "dovetailMate"),
        TacticsThemeEntry("triangleMate", "Mate del triángulo", TacticsThemeGroup.MATE_PATTERNS, "triangleMate"),
        TacticsThemeEntry("vukovicMate", "Mate de Vukovic", TacticsThemeGroup.MATE_PATTERNS, "vukovicMate"),
        TacticsThemeEntry("smotheredMate", "Mate de la coz", TacticsThemeGroup.MATE_PATTERNS, "smotheredMate"),

        // Movimientos especiales
        TacticsThemeEntry("castling", "Enroque", TacticsThemeGroup.SPECIAL_MOVES, "castling"),
        TacticsThemeEntry("enPassant", "Captura al paso", TacticsThemeGroup.SPECIAL_MOVES, "enPassant"),
        TacticsThemeEntry("promotion", "Promoción", TacticsThemeGroup.SPECIAL_MOVES, "promotion"),
        TacticsThemeEntry("underPromotion", "Subpromoción", TacticsThemeGroup.SPECIAL_MOVES, "underPromotion"),

        // Objetivos
        TacticsThemeEntry("equality", "Igualdad", TacticsThemeGroup.OBJECTIVES, "equality"),
        TacticsThemeEntry("advantage", "Ventaja", TacticsThemeGroup.OBJECTIVES, "advantage"),
        TacticsThemeEntry("crushing", "Aplastante", TacticsThemeGroup.OBJECTIVES, "crushing"),
        TacticsThemeEntry("obj_mate", "Jaque mate", TacticsThemeGroup.OBJECTIVES, "mate"),

        // Duración
        TacticsThemeEntry("oneMove", "Ejercicio de un solo movimiento", TacticsThemeGroup.LENGTH, "oneMove"),
        TacticsThemeEntry("short", "Ejercicio corto", TacticsThemeGroup.LENGTH, "short"),
        TacticsThemeEntry("long", "Ejercicio largo", TacticsThemeGroup.LENGTH, "long"),
        TacticsThemeEntry("veryLong", "Ejercicio muy largo", TacticsThemeGroup.LENGTH, "veryLong"),

        // Origen
        TacticsThemeEntry("master", "Partidas de maestros", TacticsThemeGroup.ORIGIN, "master"),
        TacticsThemeEntry("masterVsMaster", "Partidas entre maestros", TacticsThemeGroup.ORIGIN, "masterVsMaster"),
        TacticsThemeEntry("superGM", "Partidas de súper grandes maestros", TacticsThemeGroup.ORIGIN, "superGM"),
        TacticsThemeEntry("playerGames", "Partidas de jugadores", TacticsThemeGroup.ORIGIN, "playerGames", isPlayerGames = true)
    )

    val byGroup: Map<TacticsThemeGroup, List<TacticsThemeEntry>> =
        allThemes.groupBy { it.group }

    val popularTopEight: List<TacticsThemeEntry> =
        allThemes.filter { it.isPopularTop8 }.take(8)

    val recommendedEntry: TacticsThemeEntry =
        allThemes.first { it.isRecommendedMix }

    fun parseTsv(tsvText: String): List<SupplementaryTacticPuzzle> {
        val out = mutableListOf<SupplementaryTacticPuzzle>()
        val lines = tsvText.lineSequence()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("id\t")) continue
            val cols = line.split('\t')
            if (cols.size < 5) continue
            val pid = cols[0].trim()
            val fen = cols[1].trim()
            val moves = cols[2].trim()
            val rating = cols[3].trim().toIntOrNull() ?: 1200
            val themes = cols[4].trim()
            val openingTags = cols.getOrNull(5)?.trim().orEmpty()
            if (pid.isEmpty() || fen.isEmpty() || moves.isEmpty()) continue
            out += SupplementaryTacticPuzzle(
                id = pid,
                fen = fen,
                movesUci = moves,
                rating = rating,
                themes = themes,
                openingTags = openingTags,
                sourceLabel = "Lichess CC0"
            )
        }
        return out
    }

    fun matchesTheme(puzzle: SupplementaryTacticPuzzle, theme: TacticsThemeEntry): Boolean {
        if (theme.isRecommendedMix) return true
        if (theme.isPlayerGames) return puzzle.sourceLabel == "Partidas de jugadores"
        if (theme.group == TacticsThemeGroup.OPENINGS) {
            return puzzle.openingTags.contains(theme.lichessTag, ignoreCase = true) ||
                (theme.openingPrefix != null && puzzle.openingTags.contains(theme.openingPrefix, ignoreCase = true))
        }
        val tagSet = puzzle.themes.split(' ').filter { it.isNotBlank() }
        return theme.lichessTag in tagSet
    }

    fun filterPuzzlesForTheme(
        cc0Puzzles: List<SupplementaryTacticPuzzle>,
        playerPuzzles: List<SupplementaryTacticPuzzle>,
        theme: TacticsThemeEntry
    ): List<SupplementaryTacticPuzzle> {
        if (theme.isPlayerGames) return playerPuzzles
        if (theme.isRecommendedMix) return cc0Puzzles + playerPuzzles
        val combined = cc0Puzzles + playerPuzzles
        return combined.filter { matchesTheme(it, theme) }
    }

    fun countByTheme(
        cc0Puzzles: List<SupplementaryTacticPuzzle>,
        playerPuzzles: List<SupplementaryTacticPuzzle>
    ): Map<String, Int> = allThemes.associate { theme ->
        theme.id to filterPuzzlesForTheme(cc0Puzzles, playerPuzzles, theme).size
    }

    /**
     * Ajusta la dificultad objetivo según la racha actual cuando **«Dificultad adaptativa»** está activa (`AUT-91`).
     */
    fun computeAdaptiveTargetRating(
        baseRating: Int,
        streak: Int,
        lastSolved: Boolean?
    ): Int {
        val delta = when (lastSolved) {
            true -> (streak.coerceIn(1, 8) * 35)
            false -> -90
            null -> 0
        }
        return (baseRating + delta).coerceIn(600, 2600)
    }

    fun selectNextAdaptive(
        pool: List<SupplementaryTacticPuzzle>,
        targetRating: Int,
        excludeIds: Set<String> = emptySet()
    ): SupplementaryTacticPuzzle? {
        if (pool.isEmpty()) return null
        val fresh = pool.filter { it.id !in excludeIds }.ifEmpty { pool }
        return fresh.minByOrNull { kotlin.math.abs(it.rating - targetRating) }
    }
}

/**
 * Almacén atómico y deduplicado para la colección local **«Partidas de jugadores»** (`AUT-91`).
 */
class PlayerMistakeTacticsStore(
    private val file: File? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var memoryArchive: PlayerMistakeArchive = PlayerMistakeArchive()

    @Synchronized
    fun load(): List<PlayerMistakeRecord> {
        val f = file ?: return memoryArchive.records
        if (!f.exists()) return memoryArchive.records
        return runCatching {
            val decoded = json.decodeFromString<PlayerMistakeArchive>(f.readText(Charsets.UTF_8))
            memoryArchive = decoded
            decoded.records
        }.getOrElse { memoryArchive.records }
    }

    /**
     * Agrega registros deduplicados por `(fen normalizado, solutionUci)` de forma atómica (`tmp → rename`).
     * Devuelve cuántos ejercicios nuevos fueron añadidos.
     */
    @Synchronized
    fun addMistakes(newRecords: List<PlayerMistakeRecord>, maxEntries: Int = 300): Int {
        if (newRecords.isEmpty()) return 0
        val current = load().toMutableList()
        val seenKeys = current.map { dedupKey(it.fen, it.solutionUci) }.toMutableSet()
        var added = 0
        for (rec in newRecords) {
            val key = dedupKey(rec.fen, rec.solutionUci)
            if (rec.fen.isBlank() || rec.solutionUci.length < 4 || !seenKeys.add(key)) continue
            current.add(0, rec)
            added++
        }
        if (added == 0) return 0
        val trimmed = current.take(maxEntries.coerceAtLeast(1))
        val archive = PlayerMistakeArchive(schemaVersion = 1, records = trimmed)
        memoryArchive = archive
        val f = file
        if (f != null) {
            runCatching {
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, "${f.name}.tmp")
                tmp.writeText(json.encodeToString(archive), Charsets.UTF_8)
                if (!tmp.renameTo(f)) {
                    f.writeText(json.encodeToString(archive), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
        return added
    }

    fun toSupplementaryPuzzles(): List<SupplementaryTacticPuzzle> =
        load().map { rec ->
            SupplementaryTacticPuzzle(
                id = rec.id,
                fen = rec.fen,
                movesUci = rec.solutionUci,
                rating = rec.rating,
                themes = "playerGames mistake",
                openingTags = "",
                sourceLabel = "Partidas de jugadores"
            )
        }

    companion object {
        fun dedupKey(fen: String, solutionUci: String): String =
            "${fen.trim().split(' ').take(4).joinToString(" ")}|${solutionUci.trim().lowercase()}"
    }
}
