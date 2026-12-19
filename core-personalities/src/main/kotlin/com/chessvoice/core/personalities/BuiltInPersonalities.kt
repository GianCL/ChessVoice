package com.chessvoice.core.personalities

import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID

/**
 * Catálogo integrado de 19 personalidades originales de Reyes del Ajedrez:
 * - 3 nuevas personalidades infantiles calibradas (`child_300` Dani Sol, `child_400` Mía Luz,
 *   `child_500` Hugo Rey).
 * - 8 identidades originales conservadas (`principiante`, `equilibrado`, `atacante`,
 *   `defensivo`, `tactico`, `posicional`, `avanzado`, `maestro`).
 * - 8 personalidades avanzadas originales (`lab08_nora` .. `lab08_bruno`).
 *
 * Arquitectura multimotor en 4 capas (objetivos provisionales de calibración en escala interna):
 * - Capa 1 (200–650 Elo): `HumanizedBeginnerEngine` (Kotlin 1-ply humanizado, sin quiescence).
 * - Capa 2 (700–1300 Elo): `LocalAlphaBetaEngine` (Kotlin búsqueda selectiva acotada + estilo).
 * - Capa 3 (1350–2400 Elo): Rodent IV 0.33 (GPLv3, `Threads=1` + presupuesto por nodos).
 * - Capa 4 (2450–3200+ Elo): Stockfish 19 NNUE (GPLv3, `UCI_LimitStrength` + `go nodes`).
 *
 * Todos los `targetElo` son estimaciones internas orientativas, no Elo FIDE certificado.
 */
object BuiltInPersonalities : PersonalityCatalog {

    // === CAPA 1: INFANTIL E INICIACIÓN (200–650 Elo orientativos · Kotlin humanizado) ===

    val DANI_SOL = PersonalityProfile(
        id = "child_300",
        displayName = "Pequeño Peón",
        targetElo = 300,
        aggression = 45,
        defense = 25,
        sacrificeWillingness = 20,
        positionalBias = 20,
        drawContempt = 0,
        endgamePrecision = 15,
        timePressureSensitivity = 80,
        shortDescription = "Primer rival para niños y principiantes absolutos: mueve con sentido y comete descuidos naturales (Elo orientativo).",
        styleTag = "Curioso",
        tacticalBias = 20,
        humanNoiseCp = 215,
        maxStyleEvalDropCp = 300,
        multiPvBreadth = 1,
        searchDepthCap = 1,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_child_basic",
        maxOpeningBookPlies = 2,
        thinkingTimeMultiplier = 0.4f,
        personaName = "Dani Sol",
        levelTier = "Infantil",
        engineId = HUMANIZED_BEGINNER_ID,
        engineOptions = mapOf(
            "TempCp" to "215",
            "CaptureOversightPct" to "42",
            "RecaptureCheckPct" to "20",
            "StyleBias" to "curious"
        )
    )

    val MIA_LUZ = PersonalityProfile(
        id = "child_400",
        displayName = "Alfil Alegre",
        targetElo = 400,
        aggression = 40,
        defense = 35,
        sacrificeWillingness = 22,
        positionalBias = 28,
        drawContempt = 0,
        endgamePrecision = 20,
        timePressureSensitivity = 78,
        shortDescription = "Desarrolla sus alfiles con alegría y aprovecha capturas sencillas, dejando oportunidades claras (Elo orientativo).",
        styleTag = "Alegre",
        tacticalBias = 25,
        humanNoiseCp = 165,
        maxStyleEvalDropCp = 280,
        multiPvBreadth = 1,
        searchDepthCap = 1,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_child_basic",
        maxOpeningBookPlies = 3,
        thinkingTimeMultiplier = 0.45f,
        personaName = "Mía Luz",
        levelTier = "Infantil",
        engineId = HUMANIZED_BEGINNER_ID,
        engineOptions = mapOf(
            "TempCp" to "165",
            "CaptureOversightPct" to "32",
            "RecaptureCheckPct" to "36",
            "StyleBias" to "cheerful"
        )
    )

    val HUGO_REY = PersonalityProfile(
        id = "child_500",
        displayName = "Caballo Valiente",
        targetElo = 500,
        aggression = 58,
        defense = 32,
        sacrificeWillingness = 30,
        positionalBias = 26,
        drawContempt = 5,
        endgamePrecision = 24,
        timePressureSensitivity = 76,
        shortDescription = "Le encantan los saltos de caballo y los jaques tempranos; cuida más sus piezas que los niveles iniciales (Elo orientativo).",
        styleTag = "Valiente",
        tacticalBias = 34,
        humanNoiseCp = 125,
        maxStyleEvalDropCp = 250,
        multiPvBreadth = 1,
        searchDepthCap = 1,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_child_basic",
        maxOpeningBookPlies = 4,
        thinkingTimeMultiplier = 0.48f,
        personaName = "Hugo Rey",
        levelTier = "Infantil",
        engineId = HUMANIZED_BEGINNER_ID,
        engineOptions = mapOf(
            "TempCp" to "125",
            "CaptureOversightPct" to "22",
            "RecaptureCheckPct" to "54",
            "StyleBias" to "brave"
        )
    )

    val PRINCIPIANTE = PersonalityProfile(
        id = "principiante",
        displayName = "Principiante",
        targetElo = 650,
        aggression = 38,
        defense = 34,
        sacrificeWillingness = 25,
        positionalBias = 30,
        drawContempt = 0,
        endgamePrecision = 28,
        timePressureSensitivity = 75,
        shortDescription = "Ideal para empezar: juega líneas sencillas, protege piezas básicas y comete imprecisiones naturales (Elo orientativo).",
        styleTag = "Iniciación",
        tacticalBias = 34,
        humanNoiseCp = 72,
        maxStyleEvalDropCp = 220,
        multiPvBreadth = 1,
        searchDepthCap = 1,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_balanced",
        maxOpeningBookPlies = 4,
        thinkingTimeMultiplier = 0.5f,
        personaName = "Lucas Soto",
        levelTier = "Iniciación",
        engineId = HUMANIZED_BEGINNER_ID,
        engineOptions = mapOf(
            "TempCp" to "72",
            "CaptureOversightPct" to "10",
            "RecaptureCheckPct" to "78",
            "StyleBias" to "balanced"
        )
    )

    val NORA_ALBA = PersonalityProfile(
        id = "lab08_nora",
        displayName = "Materialista",
        targetElo = 650,
        aggression = 45,
        defense = 44,
        sacrificeWillingness = 10,
        positionalBias = 32,
        drawContempt = -5,
        endgamePrecision = 34,
        timePressureSensitivity = 72,
        shortDescription = "Valora cada peón y pieza: busca capturas seguras y evita riesgos innecesarios (Elo orientativo).",
        styleTag = "Materialista",
        tacticalBias = 44,
        humanNoiseCp = 64,
        maxStyleEvalDropCp = 210,
        multiPvBreadth = 1,
        searchDepthCap = 1,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_balanced",
        whiteOpeningBookId = "book_tactical",
        blackOpeningBookId = "book_balanced",
        maxOpeningBookPlies = 4,
        thinkingTimeMultiplier = 0.52f,
        personaName = "Nora Alba",
        levelTier = "Iniciación",
        engineId = HUMANIZED_BEGINNER_ID,
        engineOptions = mapOf(
            "TempCp" to "64",
            "CaptureOversightPct" to "6",
            "RecaptureCheckPct" to "84",
            "CaptureBiasCp" to "36",
            "StyleBias" to "materialist"
        )
    )

    // === CAPA 2: INICIACIÓN AVANZADA (700–1300 Elo orientativos · Kotlin búsqueda selectiva) ===

    val TOMAS_LAGO = PersonalityProfile(
        id = "lab08_tomas",
        displayName = "Activo",
        targetElo = 950,
        aggression = 82,
        defense = 32,
        sacrificeWillingness = 64,
        positionalBias = 38,
        drawContempt = 24,
        endgamePrecision = 42,
        timePressureSensitivity = 65,
        shortDescription = "Empuja peones pronto, busca iniciativa y partidas abiertas desde el inicio (Elo orientativo).",
        styleTag = "Activo",
        tacticalBias = 70,
        humanNoiseCp = 82,
        maxStyleEvalDropCp = 125,
        multiPvBreadth = 5,
        searchDepthCap = 3,
        skillLevel = 6,
        uciEloLimit = null,
        openingBookId = "book_attacking",
        whiteOpeningBookId = "book_balanced",
        blackOpeningBookId = "book_attacking",
        maxOpeningBookPlies = 6,
        thinkingTimeMultiplier = 0.65f,
        personaName = "Tomás Lago",
        levelTier = "Iniciación",
        engineId = KOTLIN_ENGINE_ID,
        engineOptions = mapOf(
            "QuiesceMaxPly" to "2"
        )
    )

    val ELISA_ROBLES = PersonalityProfile(
        id = "lab08_elisa",
        displayName = "Sólido",
        targetElo = 950,
        aggression = 26,
        defense = 86,
        sacrificeWillingness = 14,
        positionalBias = 72,
        drawContempt = -14,
        endgamePrecision = 54,
        timePressureSensitivity = 58,
        shortDescription = "Prioriza el enroque temprano, estructuras ordenadas y seguridad del rey (Elo orientativo).",
        styleTag = "Solidez",
        tacticalBias = 42,
        humanNoiseCp = 78,
        maxStyleEvalDropCp = 120,
        multiPvBreadth = 5,
        searchDepthCap = 3,
        skillLevel = 6,
        uciEloLimit = null,
        openingBookId = "book_defensive",
        maxOpeningBookPlies = 6,
        thinkingTimeMultiplier = 0.68f,
        personaName = "Elisa Robles",
        levelTier = "Iniciación",
        engineId = KOTLIN_ENGINE_ID,
        engineOptions = mapOf(
            "QuiesceMaxPly" to "2"
        )
    )

    // === CAPA 3: CLUB Y TORNEO (1350–2400 Elo orientativos · Rodent IV 0.33, 1T + nodos sin Sleep throttle) ===

    val EQUILIBRADO = PersonalityProfile(
        id = "equilibrado",
        displayName = "Equilibrado",
        targetElo = 1450,
        aggression = 55,
        defense = 58,
        sacrificeWillingness = 45,
        positionalBias = 60,
        drawContempt = 5,
        endgamePrecision = 62,
        timePressureSensitivity = 50,
        shortDescription = "Oponente completo de nivel club que combina estrategia clásica y táctica.",
        styleTag = "Clásico",
        tacticalBias = 58,
        humanNoiseCp = 18,
        maxStyleEvalDropCp = 50,
        multiPvBreadth = 1,
        searchDepthCap = null,
        skillLevel = 8,
        uciEloLimit = null,
        openingBookId = "book_balanced",
        maxOpeningBookPlies = 8,
        thinkingTimeMultiplier = 0.85f,
        personaName = "Sofía Ríos",
        levelTier = "Club",
        engineId = RODENT_ID,
        searchNodesBudget = 8_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "105",
            "OppAttack" to "105",
            "OwnMobility" to "108",
            "PawnStructure" to "110",
            "SearchSkill" to "4",
            "Contempt" to "5"
        )
    )

    val ATACANTE = PersonalityProfile(
        id = "atacante",
        displayName = "Atacante",
        targetElo = 1550,
        aggression = 95,
        defense = 35,
        sacrificeWillingness = 88,
        positionalBias = 40,
        drawContempt = 40,
        endgamePrecision = 55,
        timePressureSensitivity = 45,
        shortDescription = "Busca iniciativa, presión al rey, gambitos y sacrificios dinámicos.",
        styleTag = "Ataque",
        tacticalBias = 85,
        humanNoiseCp = 12,
        maxStyleEvalDropCp = 45,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 10,
        uciEloLimit = null,
        openingBookId = "book_attacking",
        maxOpeningBookPlies = 10,
        thinkingTimeMultiplier = 0.85f,
        personaName = "Mateo Vega",
        levelTier = "Club",
        engineId = RODENT_ID,
        searchNodesBudget = 18_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "220",
            "OppAttack" to "75",
            "OwnMobility" to "135",
            "KeepQueen" to "100",
            "KingTropism" to "55",
            "PawnStorm" to "160",
            "SearchSkill" to "6",
            "Contempt" to "35"
        )
    )

    val LEO_RIVAS = PersonalityProfile(
        id = "lab08_leo",
        displayName = "Simplificación",
        targetElo = 1550,
        aggression = 36,
        defense = 80,
        sacrificeWillingness = 18,
        positionalBias = 76,
        drawContempt = -15,
        endgamePrecision = 82,
        timePressureSensitivity = 38,
        shortDescription = "Busca cambios limpios de damas y piezas para imponer técnica en finales claros.",
        styleTag = "Simplificación",
        tacticalBias = 50,
        humanNoiseCp = 12,
        maxStyleEvalDropCp = 40,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 10,
        uciEloLimit = null,
        openingBookId = "book_positional",
        whiteOpeningBookId = "book_positional",
        blackOpeningBookId = "book_defensive",
        maxOpeningBookPlies = 9,
        thinkingTimeMultiplier = 0.9f,
        personaName = "Leo Rivas",
        levelTier = "Club",
        engineId = RODENT_ID,
        searchNodesBudget = 18_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "75",
            "OppAttack" to "150",
            "KeepQueen" to "0",
            "KeepRook" to "10",
            "PassedPawns" to "145",
            "PawnStructure" to "135",
            "SearchSkill" to "6",
            "Contempt" to "-15"
        )
    )

    val DEFENSIVO = PersonalityProfile(
        id = "defensivo",
        displayName = "Defensivo",
        targetElo = 1600,
        aggression = 22,
        defense = 95,
        sacrificeWillingness = 12,
        positionalBias = 80,
        drawContempt = -15,
        endgamePrecision = 80,
        timePressureSensitivity = 35,
        shortDescription = "Prioriza la seguridad del rey, estructuras firmes y simplificaciones seguras.",
        styleTag = "Solidez",
        tacticalBias = 48,
        humanNoiseCp = 10,
        maxStyleEvalDropCp = 38,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 11,
        uciEloLimit = null,
        openingBookId = "book_defensive",
        maxOpeningBookPlies = 10,
        thinkingTimeMultiplier = 0.95f,
        personaName = "Elena Cruz",
        levelTier = "Club",
        engineId = RODENT_ID,
        searchNodesBudget = 24_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "65",
            "OppAttack" to "210",
            "PawnShield" to "175",
            "PawnStructure" to "150",
            "KeepQueen" to "15",
            "SearchSkill" to "7",
            "Contempt" to "-20"
        )
    )

    val INES_MONTES = PersonalityProfile(
        id = "lab08_ines",
        displayName = "Contragolpe",
        targetElo = 1600,
        aggression = 66,
        defense = 82,
        sacrificeWillingness = 55,
        positionalBias = 70,
        drawContempt = 15,
        endgamePrecision = 72,
        timePressureSensitivity = 36,
        shortDescription = "Absorbe la presión inicial y lanza contraataques dinámicos en centro y flanco.",
        styleTag = "Contragolpe",
        tacticalBias = 82,
        humanNoiseCp = 10,
        maxStyleEvalDropCp = 38,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 11,
        uciEloLimit = null,
        openingBookId = "book_tactical",
        whiteOpeningBookId = "book_positional",
        blackOpeningBookId = "book_tactical",
        maxOpeningBookPlies = 10,
        thinkingTimeMultiplier = 0.95f,
        personaName = "Inés Montes",
        levelTier = "Club",
        engineId = RODENT_ID,
        searchNodesBudget = 24_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "135",
            "OppAttack" to "165",
            "OwnMobility" to "140",
            "Outposts" to "140",
            "Selectivity" to "185",
            "SearchSkill" to "7",
            "Contempt" to "15"
        )
    )

    val TACTICO = PersonalityProfile(
        id = "tactico",
        displayName = "Táctico",
        targetElo = 1800,
        aggression = 82,
        defense = 50,
        sacrificeWillingness = 90,
        positionalBias = 45,
        drawContempt = 25,
        endgamePrecision = 68,
        timePressureSensitivity = 40,
        shortDescription = "Calculador agudo que prefiere combinaciones, jaques y líneas forzadas.",
        styleTag = "Táctica",
        tacticalBias = 96,
        humanNoiseCp = 6,
        maxStyleEvalDropCp = 30,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 14,
        uciEloLimit = null,
        openingBookId = "book_tactical",
        maxOpeningBookPlies = 10,
        thinkingTimeMultiplier = 0.95f,
        personaName = "Diego Lara",
        levelTier = "Avanzado",
        engineId = RODENT_ID,
        searchNodesBudget = 50_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "185",
            "OppAttack" to "110",
            "OwnMobility" to "150",
            "OppMobility" to "135",
            "KeepQueen" to "90",
            "Selectivity" to "200",
            "SearchSkill" to "8",
            "Contempt" to "25"
        )
    )

    val POSICIONAL = PersonalityProfile(
        id = "posicional",
        displayName = "Posicional",
        targetElo = 1850,
        aggression = 42,
        defense = 78,
        sacrificeWillingness = 25,
        positionalBias = 96,
        drawContempt = 10,
        endgamePrecision = 90,
        timePressureSensitivity = 30,
        shortDescription = "Domina el centro, coordina piezas menores y aprieta en el final.",
        styleTag = "Estrategia",
        tacticalBias = 60,
        humanNoiseCp = 5,
        maxStyleEvalDropCp = 28,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 15,
        uciEloLimit = null,
        openingBookId = "book_positional",
        maxOpeningBookPlies = 12,
        thinkingTimeMultiplier = 0.95f,
        personaName = "Clara Solís",
        levelTier = "Avanzado",
        engineId = RODENT_ID,
        searchNodesBudget = 60_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "90",
            "OwnMobility" to "135",
            "Outposts" to "155",
            "Lines" to "140",
            "PawnStructure" to "150",
            "BishopPairMg" to "75",
            "BishopPairEg" to "95",
            "SearchSkill" to "9",
            "Contempt" to "10"
        )
    )

    val AVANZADO = PersonalityProfile(
        id = "avanzado",
        displayName = "Avanzado",
        targetElo = 2100,
        aggression = 68,
        defense = 75,
        sacrificeWillingness = 60,
        positionalBias = 82,
        drawContempt = 15,
        endgamePrecision = 88,
        timePressureSensitivity = 20,
        shortDescription = "Jugador fuerte de torneo con cálculo preciso y técnica sólida.",
        styleTag = "Torneo",
        tacticalBias = 84,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 20,
        multiPvBreadth = 1,
        searchDepthCap = null,
        skillLevel = 17,
        uciEloLimit = null,
        openingBookId = "book_positional",
        whiteOpeningBookId = "book_balanced",
        blackOpeningBookId = "book_positional",
        maxOpeningBookPlies = 12,
        thinkingTimeMultiplier = 1.0f,
        personaName = "Andrés Mora",
        levelTier = "Avanzado",
        engineId = RODENT_ID,
        searchNodesBudget = 130_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "120",
            "OppAttack" to "115",
            "OwnMobility" to "125",
            "Outposts" to "135",
            "PassedPawns" to "145",
            "PawnStructure" to "130",
            "BishopPairEg" to "85",
            "SearchSkill" to "10",
            "Contempt" to "15"
        )
    )

    val SAUL_VIDAL = PersonalityProfile(
        id = "lab08_saul",
        displayName = "Gambitos",
        targetElo = 2100,
        aggression = 96,
        defense = 32,
        sacrificeWillingness = 96,
        positionalBias = 42,
        drawContempt = 45,
        endgamePrecision = 66,
        timePressureSensitivity = 28,
        shortDescription = "Invierte peones por actividad, columnas abiertas y ataques compensados al rey.",
        styleTag = "Gambitos",
        tacticalBias = 92,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 28,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 17,
        uciEloLimit = null,
        openingBookId = "book_attacking",
        maxOpeningBookPlies = 12,
        thinkingTimeMultiplier = 1.0f,
        personaName = "Saúl Vidal",
        levelTier = "Avanzado",
        engineId = RODENT_ID,
        searchNodesBudget = 150_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "235",
            "OppAttack" to "70",
            "OwnMobility" to "150",
            "KingTropism" to "65",
            "PawnStorm" to "165",
            "KeepPawn" to "0",
            "KeepQueen" to "100",
            "SearchSkill" to "10",
            "Contempt" to "45"
        )
    )

    val ADA_BERNAL = PersonalityProfile(
        id = "lab08_ada",
        displayName = "Finalista",
        targetElo = 2300,
        aggression = 40,
        defense = 86,
        sacrificeWillingness = 22,
        positionalBias = 94,
        drawContempt = 8,
        endgamePrecision = 97,
        timePressureSensitivity = 18,
        shortDescription = "Especialista en finales, peones pasados y ventajas estructurales duraderas.",
        styleTag = "Finales",
        tacticalBias = 72,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 15,
        multiPvBreadth = 1,
        searchDepthCap = null,
        skillLevel = 18,
        uciEloLimit = null,
        openingBookId = "book_positional",
        whiteOpeningBookId = "book_positional",
        blackOpeningBookId = "book_defensive",
        maxOpeningBookPlies = 14,
        thinkingTimeMultiplier = 1.15f,
        personaName = "Ada Bernal",
        levelTier = "Maestro",
        engineId = RODENT_ID,
        searchNodesBudget = 280_000L,
        preferredThreads = 1,
        engineOptions = mapOf(
            "OwnAttack" to "85",
            "OppAttack" to "135",
            "KeepQueen" to "10",
            "PassedPawns" to "175",
            "PawnStructure" to "155",
            "BishopPairEg" to "100",
            "Outposts" to "135",
            "SearchSkill" to "10",
            "Contempt" to "8"
        )
    )

    // === CAPA 4: MAESTRO Y ÉLITE (2450–3200+ Elo orientativos · Stockfish 19 NNUE, sin jitter artificial) ===

    val BRUNO_PAZOS = PersonalityProfile(
        id = "lab08_bruno",
        displayName = "Cerrado",
        targetElo = 2500,
        aggression = 44,
        defense = 88,
        sacrificeWillingness = 26,
        positionalBias = 96,
        drawContempt = 10,
        endgamePrecision = 94,
        timePressureSensitivity = 14,
        shortDescription = "Maestro de estructuras cerradas, maniobras de caballo y rupturas preparadas.",
        styleTag = "Cerrado",
        tacticalBias = 78,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 16,
        multiPvBreadth = 2,
        searchDepthCap = null,
        skillLevel = 20,
        uciEloLimit = null,
        openingBookId = "book_positional",
        maxOpeningBookPlies = 14,
        thinkingTimeMultiplier = 1.4f,
        personaName = "Bruno Pazos",
        levelTier = "Maestro",
        engineId = STOCKFISH_ID,
        searchNodesBudget = 140_000L,
        preferredThreads = 1,
        engineOptions = emptyMap()
    )

    val MAESTRO = PersonalityProfile(
        id = "maestro",
        displayName = "Maestro",
        targetElo = 2700,
        aggression = 70,
        defense = 85,
        sacrificeWillingness = 65,
        positionalBias = 92,
        drawContempt = 20,
        endgamePrecision = 98,
        timePressureSensitivity = 10,
        shortDescription = "Fuerza magistral impulsada por Stockfish 19 NNUE a plena precisión sin limitaciones artificiales.",
        styleTag = "Élite",
        tacticalBias = 95,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 0,
        multiPvBreadth = 1,
        searchDepthCap = null,
        skillLevel = 20,
        uciEloLimit = null,
        openingBookId = "book_positional",
        maxOpeningBookPlies = 16,
        thinkingTimeMultiplier = 1.6f,
        personaName = "Valeria Paz",
        levelTier = "Maestro",
        engineId = STOCKFISH_ID,
        searchNodesBudget = 450_000L,
        preferredThreads = 1,
        engineOptions = emptyMap()
    )

    private val builtInList: List<PersonalityProfile> = listOf(
        DANI_SOL,
        MIA_LUZ,
        HUGO_REY,
        PRINCIPIANTE,
        NORA_ALBA,
        TOMAS_LAGO,
        ELISA_ROBLES,
        EQUILIBRADO,
        ATACANTE,
        LEO_RIVAS,
        DEFENSIVO,
        INES_MONTES,
        TACTICO,
        POSICIONAL,
        AVANZADO,
        SAUL_VIDAL,
        ADA_BERNAL,
        BRUNO_PAZOS,
        MAESTRO
    )

    private val builtInBooks: Map<String, OpeningRepertoireBook> = listOf(
        OpeningRepertoireBook(
            id = "book_child_basic",
            name = "Repertorio Infantil Básico",
            movesByHistoryKey = mapOf(
                "" to listOf("e2e4", "d2d4"),
                "e2e4" to listOf("e7e5"),
                "d2d4" to listOf("d7d5"),
                "e2e4 e7e5" to listOf("g1f3", "f1c4"),
                "e2e4 e7e5 g1f3" to listOf("b8c6"),
                "d2d4 d7d5" to listOf("g1f3", "b1c3")
            )
        ),
        OpeningRepertoireBook(
            id = "book_attacking",
            name = "Repertorio Agudo",
            movesByHistoryKey = mapOf(
                "" to listOf("e2e4"),
                "e2e4" to listOf("c7c5", "e7e5"),
                "d2d4" to listOf("g8f6", "f7f5"),
                "c2c4" to listOf("e7e5", "g8f6"),
                "g1f3" to listOf("d7d5", "c7c5"),
                "e2e4 e7e5" to listOf("f2f4", "g1f3"),
                "e2e4 e7e5 g1f3 b8c6" to listOf("f1c4", "d2d4"),
                "e2e4 c7c5" to listOf("g1f3", "b1c3"),
                "e2e4 c7c5 g1f3 d7d6" to listOf("d2d4"),
                "d2d4 g8f6 c2c4" to listOf("g7g6", "c7c5")
            )
        ),
        OpeningRepertoireBook(
            id = "book_defensive",
            name = "Repertorio Sólido",
            movesByHistoryKey = mapOf(
                "" to listOf("d2d4", "g1f3"),
                "e2e4" to listOf("c7c6", "e7e6"),
                "d2d4" to listOf("d7d5", "c7c6"),
                "c2c4" to listOf("c7c6", "e7e6"),
                "g1f3" to listOf("d7d5", "g8f6"),
                "d2d4 d7d5" to listOf("c1f4", "g1f3"),
                "e2e4 c7c6 d2d4" to listOf("d7d5"),
                "e2e4 e7e6 d2d4" to listOf("d7d5"),
                "e2e4 e7e5" to listOf("g1f3"),
                "e2e4 e7e5 g1f3" to listOf("g8f6", "b8c6")
            )
        ),
        OpeningRepertoireBook(
            id = "book_tactical",
            name = "Repertorio Táctico",
            movesByHistoryKey = mapOf(
                "" to listOf("e2e4"),
                "e2e4" to listOf("c7c5", "e7e5"),
                "d2d4" to listOf("g8f6"),
                "c2c4" to listOf("g8f6", "e7e5"),
                "e2e4 e7e5 g1f3 b8c6" to listOf("d2d4", "f1c4"),
                "e2e4 c7c5 g1f3" to listOf("d7d6", "b8c6"),
                "d2d4 g8f6 c2c4" to listOf("g7g6"),
                "d2d4 g8f6 c2c4 g7g6 b1c3" to listOf("f8g7")
            )
        ),
        OpeningRepertoireBook(
            id = "book_positional",
            name = "Repertorio Posicional",
            movesByHistoryKey = mapOf(
                "" to listOf("d2d4", "c2c4", "e2e4"),
                "e2e4" to listOf("e7e5", "e7e6", "c7c5"),
                "e2e4 e7e5 g1f3" to listOf("g8f6", "b8c6"),
                "d2d4 d7d5 c2c4" to listOf("c7c6", "e7e6"),
                "d2d4 g8f6" to listOf("c2c4", "g1f3"),
                "d2d4 g8f6 c2c4 e7e6" to listOf("g2g3", "b1c3"),
                "d2d4" to listOf("g8f6", "d7d5"),
                "c2c4" to listOf("e7e6", "g8f6"),
                "d2d4 d7d5" to listOf("c2c4"),
                "e2e4 e7e5 g1f3 b8c6" to listOf("f1b5"),
                "d2d4 g8f6 c2c4" to listOf("e7e6"),
                "d2d4 g8f6 c2c4 e7e6 b1c3" to listOf("f8b4")
            )
        ),
        OpeningRepertoireBook(
            id = "book_balanced",
            name = "Repertorio Clásico",
            movesByHistoryKey = mapOf(
                "" to listOf("e2e4", "d2d4"),
                "e2e4" to listOf("e7e5", "c7c5"),
                "d2d4" to listOf("d7d5", "g8f6"),
                "c2c4" to listOf("e7e5", "g8f6"),
                "e2e4 e7e5" to listOf("g1f3"),
                "e2e4 e7e5 g1f3 b8c6" to listOf("f1c4", "f1b5"),
                "d2d4 d7d5 c2c4" to listOf("e7e6", "c7c6")
            )
        )
    ).associateBy { it.id }

    fun allBuiltInBooks(): List<OpeningRepertoireBook> = builtInBooks.values.toList()

    private val customPersonalities = LinkedHashMap<String, PersonalityProfile>()
    private val customBooks = LinkedHashMap<String, OpeningRepertoireBook>()

    override fun allPersonalities(): List<PersonalityProfile> =
        builtInList + customPersonalities.values

    override fun findById(id: String?): PersonalityProfile =
        customPersonalities[id]
            ?: builtInList.firstOrNull { it.id == id }
            ?: EQUILIBRADO

    override fun findOpeningBook(bookId: String?): OpeningRepertoireBook? {
        if (bookId == null) return null
        return customBooks[bookId] ?: builtInBooks[bookId]
    }

    override fun registerCustomPersonality(profile: PersonalityProfile) {
        customPersonalities[profile.id] = profile
    }

    override fun registerOpeningBook(book: OpeningRepertoireBook) {
        customBooks[book.id] = book
    }
}
