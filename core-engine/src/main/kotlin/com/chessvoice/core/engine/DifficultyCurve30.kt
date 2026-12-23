package com.chessvoice.core.engine

/**
 * Escalón calibrado de la curva progresiva de **30 niveles** (AUT-CHESSVOICE-14).
 *
 * Todos los `approximateElo` son estimaciones internas orientativas (no Elo FIDE certificado).
 * La progresión garantiza:
 * - `approximateElo` estrictamente creciente (`400` → `3190`).
 * - `skillLevel` monótono no decreciente (`0` → `20`).
 * - `uciLimitStrengthElo` nulo en niveles `1..10` (por debajo del mínimo `1320` de Stockfish),
 *   estrictamente creciente (`1320` → `2950`) en `11..29`, y nulo (fuerza máxima) en el nivel `30`.
 * - `moveTimeMs` estrictamente creciente (`120 ms` → `1200 ms`).
 * - `softmaxTemperatureCp` monótono no creciente (`260.0` → `0.0`).
 */
data class DifficultyTier30(
    val level: Int,
    val id: String,
    val tierNameEs: String,
    val approximateElo: Int,
    val skillLevel: Int,
    val uciLimitStrengthElo: Int?,
    val searchDepth: Int?,
    val moveTimeMs: Long,
    val multiPv: Int,
    val softmaxTemperatureCp: Double,
    val recommendedPersonalityId: String,
    val descriptionEs: String,
    val avatarName: String,
    val avatarResKey: String
) {
    /** Etiqueta visual limpia de 100 en 100 (`100, 200, ..., 3000`). */
    val displayElo: Int
        get() = level * 100

    /** Etiqueta principal visible (`Nivel 1 · 100` hasta `Nivel 30 · 3000`). */
    val displayLabel: String
        get() = "Nivel $level · $displayElo"

    /** Etiqueta descriptiva con categoría en español (`Iniciación`, `Escolar`, `Club`, `Avanzado`, `Maestro`). */
    val detailedLabel: String
        get() = "Nivel $level · $displayElo · $tierNameEs"

    fun toSearchConfig(threads: Int = 2, hashMb: Int = 32): EngineSearchConfig =
        EngineSearchConfig(
            depthLimit = searchDepth,
            moveTimeMs = moveTimeMs,
            multiPv = multiPv,
            threads = threads,
            hashMb = hashMb,
            skillLevel = skillLevel,
            targetElo = uciLimitStrengthElo
        )

    fun toDifficultyLevel(): DifficultyLevel = when {
        approximateElo <= 700 -> DifficultyLevel.PRINCIPIANTE_600
        approximateElo <= 1000 -> DifficultyLevel.INICIADO_900
        approximateElo <= 1250 -> DifficultyLevel.AFICIONADO_1150
        approximateElo <= 1500 -> DifficultyLevel.CLUB_1350
        approximateElo <= 1780 -> DifficultyLevel.INTERMEDIO_1600
        approximateElo <= 2080 -> DifficultyLevel.AVANZADO_1900
        approximateElo <= 2550 -> DifficultyLevel.EXPERTO_2200
        else -> DifficultyLevel.MAESTRO_MAX
    }

    fun toUciConfigureCommands(threads: Int = 2, hashMb: Int = 32): List<String> {
        val commands = ArrayList<String>(5)
        commands.add("setoption name Threads value ${threads.coerceIn(1, 4)}")
        commands.add("setoption name Hash value ${hashMb.coerceIn(16, 256)}")
        commands.add("setoption name MultiPV value ${multiPv.coerceAtLeast(1)}")
        if (uciLimitStrengthElo != null) {
            commands.add("setoption name UCI_LimitStrength value true")
            commands.add("setoption name UCI_Elo value ${uciLimitStrengthElo.coerceIn(1320, 3190)}")
        } else {
            commands.add("setoption name UCI_LimitStrength value false")
            commands.add("setoption name Skill Level value ${skillLevel.coerceIn(0, 20)}")
        }
        return commands
    }
}

object DifficultyLevels30 {

    val all: List<DifficultyTier30> = listOf(
        // Bloque 1: Iniciación e infantil (niveles 1–6 · 400–820 Elo reales; etiquetas visuales 100–600)
        // Nota AUT-14B: calibrado Bot-vs-Bot — Stockfish NNUE requiere depth=1 y temp alta en 1–6 para evitar fuerza >1200 Elo.
        DifficultyTier30(1,  "tier_01", "Iniciación",   400,  0, null, 1, 120L, 12, 420.0, "child_300",    "Primeros pasos: reglas básicas y descuidos frecuentes.",       "Dino Bebé",             "dino_bebe"),
        DifficultyTier30(2,  "tier_02", "Iniciación",   480,  0, null, 1, 140L, 12, 375.0, "child_400",    "Mueve piezas con intención y deja capturas visibles.",         "Compsognathus",         "dino_compsognathus"),
        DifficultyTier30(3,  "tier_03", "Aprendiz",     560,  0, null, 1, 160L, 10, 335.0, "child_500",    "Busca jaques sencillos y capturas directas.",                  "Microraptor",           "dino_microraptor"),
        DifficultyTier30(4,  "tier_04", "Principiante", 640,  0, null, 1, 180L, 10, 295.0, "principiante", "Juego accesible que protege piezas básicas.",                  "Protoceratops",         "dino_protoceratops"),
        DifficultyTier30(5,  "tier_05", "Principiante", 730,  0, null, 1, 200L,  9, 265.0, "lab08_nora",   "Prioriza material y castiga piezas sueltas sencillas.",        "Oviraptor",             "dino_oviraptor"),
        DifficultyTier30(6,  "tier_06", "Escolar",      820,  0, null, 1, 220L,  8, 240.0, "lab08_tomas",  "Desarrollo activo con errores tácticos ocasionales.",          "Gallimimus",            "dino_gallimimus"),

        // Bloque 2: Escolar y Aficionado (niveles 7–10 · 910–1220 Elo reales; etiquetas visuales 700–1000)
        DifficultyTier30(7,  "tier_07", "Escolar",      910,  1, null, 1, 240L,  8, 215.0, "lab08_tomas",  "Mejor coordinación de piezas y enroque regular.",              "Pachycephalosaurus",    "dino_pachycephalosaurus"),
        DifficultyTier30(8,  "tier_08", "Aficionado",  1010,  1, null, 2, 260L,  7, 195.0, "lab08_elisa",  "Juego prudente que evita trampas obvias.",                     "Parasaurolophus",       "dino_parasaurolophus"),
        DifficultyTier30(9,  "tier_09", "Aficionado",  1110,  2, null, 2, 280L,  6, 170.0, "lab08_elisa",  "Reconoce dobles y clavadas elementales.",                      "Iguanodonte",           "dino_iguanodon"),
        DifficultyTier30(10, "tier_10", "Aficionado",  1220,  2, null, 2, 300L,  6, 145.0, "equilibrado",  "Base sólida de aficionado con pocas imprecisiones.",           "Stegosaurus",           "dino_stegosaurus"),

        // Bloque 3: Club (niveles 11–16 · 1320–1760 Elo · UCI_LimitStrength)
        DifficultyTier30(11, "tier_11", "Club",        1320,  5, 1320, null, 325L, 1, 0.0, "equilibrado", "Entrada a nivel de club con límite UCI interno.",              "Ankylosaurus",          "dino_ankylosaurus"),
        DifficultyTier30(12, "tier_12", "Club",        1400,  6, 1400, null, 350L, 1, 0.0, "equilibrado", "Estructura equilibrada en apertura y medio juego.",            "Triceratops",           "dino_triceratops"),
        DifficultyTier30(13, "tier_13", "Club",        1490,  7, 1490, null, 380L, 1, 0.0, "atacante",    "Busca iniciativa y actividad sobre el rey rival.",             "Diplodocus",            "dino_diplodocus"),
        DifficultyTier30(14, "tier_14", "Club",        1580,  8, 1580, null, 410L, 1, 0.0, "defensivo",   "Defensa ordenada y manejo atento de amenazas.",                "Brachiosaurus",         "dino_brachiosaurus"),
        DifficultyTier30(15, "tier_15", "Intermedio",  1670,  9, 1670, null, 445L, 1, 0.0, "lab08_leo",   "Sólido en finales simples y control central.",                 "Plesiosaurio",          "dino_plesiosaurus"),
        DifficultyTier30(16, "tier_16", "Intermedio",  1760, 10, 1760, null, 480L, 1, 0.0, "tactico",     "Cálculo táctico firme de 2 a 3 jugadas.",                      "Pteranodon",            "dino_pteranodon"),

        // Bloque 4: Avanzado y Experto (niveles 17–23 · 1850–2390 Elo)
        DifficultyTier30(17, "tier_17", "Intermedio",  1850, 11, 1850, null, 520L, 1, 0.0, "tactico",     "Exige precisión táctica en posiciones abiertas.",              "Dilophosaurus",         "dino_dilophosaurus"),
        DifficultyTier30(18, "tier_18", "Avanzado",    1940, 12, 1940, null, 560L, 1, 0.0, "lab08_ines",  "Planes dinámicos con compensación posicional.",                "Velociraptor",          "dino_velociraptor"),
        DifficultyTier30(19, "tier_19", "Avanzado",    2030, 13, 2030, null, 600L, 1, 0.0, "posicional",  "Juego de maniobra, debilidades y columnas abiertas.",          "Deinonychus",           "dino_deinonychus"),
        DifficultyTier30(20, "tier_20", "Avanzado",    2120, 14, 2120, null, 645L, 1, 0.0, "avanzado",    "Repertorio consistente y técnica refinada de finales.",        "Baryonyx",              "dino_baryonyx"),
        DifficultyTier30(21, "tier_21", "Experto",     2210, 15, 2210, null, 690L, 1, 0.0, "lab08_saul",  "Alta presión táctica y aprovechamiento de errores.",           "Carnotaurus",           "dino_carnotaurus"),
        DifficultyTier30(22, "tier_22", "Experto",     2300, 16, 2300, null, 740L, 1, 0.0, "lab08_ada",   "Precisión estratégica en todas las fases.",                    "Allosaurus",            "dino_allosaurus"),
        DifficultyTier30(23, "tier_23", "Experto",     2390, 17, 2390, null, 790L, 1, 0.0, "lab08_ada",   "Gran solvencia defensiva y técnica en finales.",               "Carcharodontosaurus",   "dino_carcharodontosaurus"),

        // Bloque 5: Candidato y Maestro (niveles 24–30 · 2480–3190 Elo)
        DifficultyTier30(24, "tier_24", "Candidato",   2480, 17, 2480, null,  840L, 1, 0.0, "lab08_bruno", "Control profundo de estructura y perfil de torneo.",           "Giganotosaurus",        "dino_giganotosaurus"),
        DifficultyTier30(25, "tier_25", "Candidato",   2570, 18, 2570, null,  890L, 1, 0.0, "lab08_bruno", "Cálculo riguroso con muy bajo margen de error.",               "Spinosaurus",           "dino_spinosaurus"),
        DifficultyTier30(26, "tier_26", "Maestro",     2660, 18, 2660, null,  945L, 1, 0.0, "maestro",     "Nivel maestro de entrenamiento con planes profundos.",         "Tyrannosaurus rex",     "dino_tyrannosaurus_rex"),
        DifficultyTier30(27, "tier_27", "Maestro",     2750, 19, 2750, null, 1000L, 1, 0.0, "maestro",     "Exigencia muy alta en táctica y finales complejos.",           "Mosasaurus",            "dino_mosasaurus"),
        DifficultyTier30(28, "tier_28", "Gran Maestro",2850, 19, 2850, null, 1060L, 1, 0.0, "maestro",     "Precisión de élite con evaluación NNUE profunda.",             "Quetzalcoatlus",        "dino_quetzalcoatlus"),
        DifficultyTier30(29, "tier_29", "Gran Maestro",2950, 20, 2950, null, 1130L, 1, 0.0, "maestro",     "Casi fuerza total con límite UCI en 2950.",                    "Indoraptor",            "dino_indoraptor"),
        DifficultyTier30(30, "tier_30", "Maestro",     3190, 20, null, null, 1200L, 1, 0.0, "maestro",     "Fuerza máxima de Stockfish 19 NNUE en el dispositivo.",        "Indominus Rex",         "dino_indominus_rex")
    )

    fun byLevel(level: Int): DifficultyTier30 =
        all[(level - 1).coerceIn(0, all.lastIndex)]

    fun closestForElo(elo: Int): DifficultyTier30 =
        all.minBy { kotlin.math.abs(it.approximateElo - elo) }
}
