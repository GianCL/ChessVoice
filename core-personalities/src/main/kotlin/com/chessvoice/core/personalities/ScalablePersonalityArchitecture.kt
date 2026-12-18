package com.chessvoice.core.personalities

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class PersonalityArchetype(val displayName: String) {
    INICIACION("Iniciación"),
    CLASICO("Clásico"),
    ATACANTE("Ataque"),
    DEFENSIVO("Solidez"),
    TACTICO("Táctica"),
    POSICIONAL("Estrategia"),
    CONTRAGOLPEADOR("Contragolpe"),
    FINALISTA("Finales"),
    GAMBITERO("Gambitos"),
    MAESTRO("Élite")
}

/**
 * Paquete serializable preparado para incorporar hasta 200+ personalidades originales
 * con estilos humanos, repertorios de aperturas y fuerza progresiva (sin datos propietarios).
 */
@Serializable
data class PersonalityPackManifest(
    val schemaVersion: Int = 1,
    val packId: String,
    val packName: String,
    val license: String = "Original Chess Voice (código abierto)",
    val openingBooks: List<OpeningRepertoireBook> = emptyList(),
    val personalities: List<PersonalityProfile> = emptyList()
)

sealed interface PackValidationResult {
    data class Valid(val personalityCount: Int, val bookCount: Int) : PackValidationResult
    data class Invalid(val errors: List<String>) : PackValidationResult
}

object PersonalityPackCodec {
    const val RECOMMENDED_MAX_ROSTER_SIZE = 200

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(manifest: PersonalityPackManifest): String = json.encodeToString(manifest)

    fun decode(rawJson: String): Result<PersonalityPackManifest> = runCatching {
        json.decodeFromString<PersonalityPackManifest>(rawJson)
    }

    fun validate(
        manifest: PersonalityPackManifest,
        existingCatalog: PersonalityCatalog = BuiltInPersonalities
    ): PackValidationResult {
        val errors = ArrayList<String>()
        if (manifest.packId.isBlank()) errors.add("packId vacío")
        if (manifest.personalities.isEmpty()) errors.add("El paquete no contiene personalidades")
        if (manifest.personalities.size > RECOMMENDED_MAX_ROSTER_SIZE) {
            errors.add("El paquete excede el máximo recomendado de $RECOMMENDED_MAX_ROSTER_SIZE personalidades")
        }

        val seenIds = HashSet<String>()
        val packBookIds = manifest.openingBooks.map { it.id }.toSet()

        for (p in manifest.personalities) {
            if (p.id.isBlank()) errors.add("Personalidad sin id")
            if (!seenIds.add(p.id)) errors.add("ID duplicado en el paquete: ${p.id}")
            if (p.displayName.isBlank()) errors.add("Nombre vacío en ${p.id}")
            if (p.targetElo !in 400..3200) errors.add("ELO fuera de rango (400..3200) en ${p.id}: ${p.targetElo}")
            val traits = listOf(
                p.aggression, p.defense, p.sacrificeWillingness,
                p.positionalBias, p.tacticalBias, p.endgamePrecision, p.timePressureSensitivity
            )
            if (traits.any { it !in 0..100 }) {
                errors.add("Parámetros fuera de rango 0..100 en ${p.id}")
            }
            if (p.openingBookId != null &&
                p.openingBookId !in packBookIds &&
                existingCatalog.findOpeningBook(p.openingBookId) == null
            ) {
                errors.add("Repertorio de apertura desconocido '${p.openingBookId}' en ${p.id}")
            }
        }

        return if (errors.isEmpty()) {
            PackValidationResult.Valid(manifest.personalities.size, manifest.openingBooks.size)
        } else {
            PackValidationResult.Invalid(errors)
        }
    }

    fun importIntoCatalog(
        manifest: PersonalityPackManifest,
        catalog: PersonalityCatalog
    ): PackValidationResult {
        val validation = validate(manifest, catalog)
        if (validation is PackValidationResult.Valid) {
            for (book in manifest.openingBooks) {
                catalog.registerOpeningBook(book)
            }
            for (profile in manifest.personalities) {
                catalog.registerCustomPersonality(profile)
            }
        }
        return validation
    }

    /**
     * Constructor determinista de perfiles originales por arquetipo y ELO objetivo,
     * pensado para generar o editar futuras colecciones de hasta 200 personalidades humanas.
     */
    fun buildOriginalProfile(
        id: String,
        displayName: String,
        targetElo: Int,
        archetype: PersonalityArchetype,
        shortDescription: String = ""
    ): PersonalityProfile {
        val clampedElo = targetElo.coerceIn(450, 2800)
        val strengthFactor = ((clampedElo - 450).toDouble() / 2350.0).coerceIn(0.0, 1.0)
        val humanNoise = ((1.0 - strengthFactor) * (1.0 - strengthFactor) * 260.0).toInt()
        val maxStyleDrop = (18 + (1.0 - strengthFactor) * 140.0).toInt()
        val skill = (strengthFactor * 20.0).toInt().coerceIn(0, 20)
        val uciElo = if (clampedElo in 1320..2600) clampedElo else null
        val depthCap = when {
            clampedElo < 800 -> 2
            clampedElo < 1100 -> 3
            clampedElo < 1320 -> 4
            else -> null
        }

        val (agg, def, sac, pos, tac, contempt, book) = when (archetype) {
            PersonalityArchetype.INICIACION -> StyleSeed(38, 32, 28, 28, 32, 0, "book_balanced")
            PersonalityArchetype.CLASICO -> StyleSeed(55, 58, 45, 62, 58, 5, "book_balanced")
            PersonalityArchetype.ATACANTE -> StyleSeed(92, 34, 86, 42, 84, 38, "book_attacking")
            PersonalityArchetype.DEFENSIVO -> StyleSeed(24, 94, 14, 82, 48, -15, "book_defensive")
            PersonalityArchetype.TACTICO -> StyleSeed(80, 50, 88, 48, 95, 24, "book_tactical")
            PersonalityArchetype.POSICIONAL -> StyleSeed(44, 78, 26, 95, 60, 10, "book_positional")
            PersonalityArchetype.CONTRAGOLPEADOR -> StyleSeed(62, 84, 52, 72, 82, 12, "book_defensive")
            PersonalityArchetype.FINALISTA -> StyleSeed(38, 82, 20, 90, 62, 5, "book_positional")
            PersonalityArchetype.GAMBITERO -> StyleSeed(96, 25, 95, 32, 90, 45, "book_attacking")
            PersonalityArchetype.MAESTRO -> StyleSeed(70, 85, 65, 92, 95, 20, null)
        }

        return PersonalityProfile(
            id = id,
            displayName = displayName,
            targetElo = clampedElo,
            aggression = agg,
            defense = def,
            sacrificeWillingness = sac,
            positionalBias = pos,
            drawContempt = contempt,
            endgamePrecision = (25 + strengthFactor * 73).toInt().coerceIn(20, 98),
            timePressureSensitivity = (80 - strengthFactor * 68).toInt().coerceIn(10, 85),
            shortDescription = shortDescription.ifBlank { "Oponente original estilo ${archetype.displayName.lowercase()} (~$clampedElo Elo)." },
            styleTag = archetype.displayName,
            tacticalBias = tac,
            humanNoiseCp = humanNoise,
            maxStyleEvalDropCp = maxStyleDrop,
            multiPvBreadth = if (clampedElo >= 2500) 3 else if (clampedElo < 1000) 7 else 5,
            searchDepthCap = depthCap,
            skillLevel = skill,
            uciEloLimit = uciElo,
            openingBookId = book,
            thinkingTimeMultiplier = (0.55f + strengthFactor.toFloat() * 0.85f)
        )
    }

    private data class StyleSeed(
        val agg: Int,
        val def: Int,
        val sac: Int,
        val pos: Int,
        val tac: Int,
        val contempt: Int,
        val book: String?
    )
}
