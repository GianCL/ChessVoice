package com.chessvoice.core.data

/**
 * Catálogo de los 9 fondos ilustrados en WebP (`res/drawable-nodpi/bg_theme_*.webp`)
 * emparejados automáticamente con los 8 temas web + Claro, más `minimal_smooth` (AUT-39).
 */
data class AppBackgroundDefinition(
    val id: String,
    val displayName: String,
    val icon: String,
    val subtitle: String,
    val drawableKey: String? = null,
    val pairedThemeId: String? = null
)

object AppBackgroundCatalog {
    const val DEFAULT_BACKGROUND_ID = "theme_clasico"

    val all: List<AppBackgroundDefinition> = listOf(
        AppBackgroundDefinition("theme_clasico", "Clásico", "♟️", "Tablero y piezas", "bg_theme_clasico", "clasico"),
        AppBackgroundDefinition("theme_bosque", "Bosque", "🌲", "Selva jurásica", "bg_theme_bosque", "bosque"),
        AppBackgroundDefinition("theme_oceano", "Océano", "🌊", "Fondo marino", "bg_theme_oceano", "oceano"),
        AppBackgroundDefinition("theme_hielo", "Hielo", "❄️", "Nieve y aurora", "bg_theme_hielo", "hielo"),
        AppBackgroundDefinition("theme_dorado", "Dorado", "👑", "Castillo real", "bg_theme_dorado", "dorado"),
        AppBackgroundDefinition("theme_rosa", "Rosa", "🌸", "Nubes y pétalos", "bg_theme_rosa", "rosa"),
        AppBackgroundDefinition("theme_volcan", "Volcán", "🔥", "Lava y dinos", "bg_theme_volcan", "volcan"),
        AppBackgroundDefinition("theme_noche", "Noche", "🌙", "Luna y estrellas", "bg_theme_noche", "noche"),
        AppBackgroundDefinition("theme_claro", "Claro", "☀️", "Cielo y castillo", "bg_theme_claro", "claro"),
        AppBackgroundDefinition("minimal_smooth", "Liso", "◯", "Degradado limpio", null, null)
    )

    private val byId: Map<String, AppBackgroundDefinition> = all.associateBy { it.id }

    private val legacyAliases: Map<String, String> = mapOf(
        "chessboard" to "theme_clasico",
        "starry_night" to "theme_noche",
        "jurassic_jungle" to "theme_bosque",
        "adventure_sky" to "theme_claro",
        "royal_kingdom" to "theme_dorado"
    )

    private val byPairedTheme: Map<String, AppBackgroundDefinition> =
        all.mapNotNull { def -> def.pairedThemeId?.let { it to def } }.toMap()

    private val boardThemeAliases: Map<String, String> = mapOf(
        "tournament_green" to "theme_bosque",
        "soft_olive" to "theme_bosque",
        "slate_blue" to "theme_oceano",
        "classic_wood" to "theme_dorado",
        "dark_walnut" to "theme_dorado"
    )

    private val boardToAppTheme: Map<String, String> = mapOf(
        "tournament_green" to "bosque",
        "soft_olive" to "bosque",
        "slate_blue" to "oceano",
        "classic_wood" to "dorado",
        "dark_walnut" to "dorado"
    )

    fun findById(id: String?): AppBackgroundDefinition? {
        val clean = id?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return byId[clean] ?: legacyAliases[clean]?.let { byId[it] }
    }

    fun resolve(id: String?): AppBackgroundDefinition =
        findById(id) ?: byId.getValue(DEFAULT_BACKGROUND_ID)

    fun backgroundIdForTheme(themeId: String?): String {
        val clean = themeId?.trim()?.lowercase().orEmpty()
        val normalized = clean.removePrefix("web_")
        return byPairedTheme[normalized]?.id
            ?: boardThemeAliases[clean]
            ?: DEFAULT_BACKGROUND_ID
    }

    fun backgroundIdForBoardTheme(boardThemeId: String?): String =
        backgroundIdForTheme(boardThemeId)

    /**
     * AUT-47: resuelve el ID de `AppThemeCatalog` emparejado con un tema de tablero.
     */
    fun appThemeIdForBoardTheme(boardThemeId: String?): String {
        val clean = boardThemeId?.trim()?.lowercase().orEmpty()
        val normalized = clean.removePrefix("web_")
        return byPairedTheme[normalized]?.pairedThemeId
            ?: boardToAppTheme[clean]
            ?: AppThemeCatalog.DEFAULT_DARK_THEME_ID
    }

    /**
     * AUT-47: resuelve el ID de `BoardThemeCatalog` emparejado con un tema de apariencia.
     */
    fun boardThemeIdForAppTheme(appThemeId: String?): String? =
        AppThemeCatalog.findById(appThemeId)?.matchingBoardThemeId
}
