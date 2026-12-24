package com.chessvoice.core.data

/**
 * Catálogo de fondos vectoriales ligeros (0 KB de imágenes) para la pantalla de Inicio (AUT-38).
 * Se dibujan en Compose `Canvas` adaptándose automáticamente a la paleta clara u oscura del tema activo.
 */
data class AppBackgroundDefinition(
    val id: String,
    val displayName: String,
    val icon: String,
    val subtitle: String
)

object AppBackgroundCatalog {
    const val DEFAULT_BACKGROUND_ID = "chessboard"

    val all: List<AppBackgroundDefinition> = listOf(
        AppBackgroundDefinition(
            id = "chessboard",
            displayName = "Tablero clásico",
            icon = "♟️",
            subtitle = "Cuadrícula sutil"
        ),
        AppBackgroundDefinition(
            id = "starry_night",
            displayName = "Noche estrellada",
            icon = "✨",
            subtitle = "Estrellas y destellos"
        ),
        AppBackgroundDefinition(
            id = "jurassic_jungle",
            displayName = "Jungla jurásica",
            icon = "🌿",
            subtitle = "Hojas y curvas"
        ),
        AppBackgroundDefinition(
            id = "adventure_sky",
            displayName = "Cielo de aventura",
            icon = "☁️",
            subtitle = "Nubes y luz suave"
        ),
        AppBackgroundDefinition(
            id = "royal_kingdom",
            displayName = "Reino real",
            icon = "👑",
            subtitle = "Ondas y coronas"
        ),
        AppBackgroundDefinition(
            id = "minimal_smooth",
            displayName = "Liso minimalista",
            icon = "◯",
            subtitle = "Degradado limpio"
        )
    )

    private val byId: Map<String, AppBackgroundDefinition> = all.associateBy { it.id }

    fun findById(id: String?): AppBackgroundDefinition? =
        id?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { byId[it] }

    fun resolve(id: String?): AppBackgroundDefinition =
        findById(id) ?: byId.getValue(DEFAULT_BACKGROUND_ID)
}
