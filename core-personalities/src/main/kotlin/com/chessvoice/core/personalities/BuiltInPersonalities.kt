package com.chessvoice.core.personalities

/**
 * Catálogo inicial de 8 personalidades originales de Chess Voice con parámetros
 * diferenciados de fuerza, estilo, cálculo y repertorio de aperturas.
 */
object BuiltInPersonalities : PersonalityCatalog {

    val PRINCIPIANTE = PersonalityProfile(
        id = "principiante",
        displayName = "Principiante",
        targetElo = 650,
        aggression = 35,
        defense = 30,
        sacrificeWillingness = 25,
        positionalBias = 25,
        drawContempt = 0,
        endgamePrecision = 25,
        timePressureSensitivity = 75,
        shortDescription = "Ideal para empezar: juega líneas sencillas y comete imprecisiones naturales.",
        styleTag = "Iniciación",
        tacticalBias = 30,
        humanNoiseCp = 220,
        maxStyleEvalDropCp = 160,
        multiPvBreadth = 8,
        searchDepthCap = 2,
        skillLevel = 0,
        uciEloLimit = null,
        openingBookId = "book_balanced",
        thinkingTimeMultiplier = 0.5f,
        personaName = "Lucas Soto",
        levelTier = "Iniciación"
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
        humanNoiseCp = 30,
        maxStyleEvalDropCp = 115,
        multiPvBreadth = 5,
        searchDepthCap = null,
        skillLevel = 10,
        uciEloLimit = 1550,
        openingBookId = "book_attacking",
        thinkingTimeMultiplier = 0.9f,
        personaName = "Mateo Vega",
        levelTier = "Club"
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
        humanNoiseCp = 22,
        maxStyleEvalDropCp = 100,
        multiPvBreadth = 5,
        searchDepthCap = null,
        skillLevel = 11,
        uciEloLimit = 1600,
        openingBookId = "book_defensive",
        thinkingTimeMultiplier = 0.95f,
        personaName = "Elena Cruz",
        levelTier = "Club"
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
        humanNoiseCp = 18,
        maxStyleEvalDropCp = 85,
        multiPvBreadth = 5,
        searchDepthCap = null,
        skillLevel = 14,
        uciEloLimit = 1800,
        openingBookId = "book_tactical",
        thinkingTimeMultiplier = 1.05f,
        personaName = "Diego Lara",
        levelTier = "Avanzado"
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
        humanNoiseCp = 16,
        maxStyleEvalDropCp = 80,
        multiPvBreadth = 5,
        searchDepthCap = null,
        skillLevel = 15,
        uciEloLimit = 1850,
        openingBookId = "book_positional",
        thinkingTimeMultiplier = 1.1f,
        personaName = "Clara Solís",
        levelTier = "Avanzado"
    )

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
        humanNoiseCp = 42,
        maxStyleEvalDropCp = 70,
        multiPvBreadth = 4,
        searchDepthCap = null,
        skillLevel = 8,
        uciEloLimit = 1450,
        openingBookId = "book_balanced",
        thinkingTimeMultiplier = 0.85f,
        personaName = "Sofía Ríos",
        levelTier = "Club"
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
        shortDescription = "Jugador fuerte de torneo con cálculo preciso y pocos errores.",
        styleTag = "Torneo",
        tacticalBias = 84,
        humanNoiseCp = 10,
        maxStyleEvalDropCp = 38,
        multiPvBreadth = 3,
        searchDepthCap = null,
        skillLevel = 17,
        uciEloLimit = 2100,
        openingBookId = "book_positional",
        thinkingTimeMultiplier = 1.2f,
        personaName = "Andrés Mora",
        levelTier = "Avanzado"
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
        shortDescription = "Fuerza magistral con precisión casi total en táctica, estrategia y finales.",
        styleTag = "Élite",
        tacticalBias = 95,
        humanNoiseCp = 0,
        maxStyleEvalDropCp = 10,
        multiPvBreadth = 3,
        searchDepthCap = null,
        skillLevel = 20,
        uciEloLimit = null,
        openingBookId = "book_positional",
        thinkingTimeMultiplier = 1.4f,
        personaName = "Valeria Paz",
        levelTier = "Maestro"
    )

    private val builtInList: List<PersonalityProfile> = listOf(
        PRINCIPIANTE,
        EQUILIBRADO,
        ATACANTE,
        DEFENSIVO,
        TACTICO,
        POSICIONAL,
        AVANZADO,
        MAESTRO
    )

    private val builtInBooks: Map<String, OpeningRepertoireBook> = listOf(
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
