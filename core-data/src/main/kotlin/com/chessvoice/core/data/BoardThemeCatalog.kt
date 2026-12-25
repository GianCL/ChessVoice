package com.chessvoice.core.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Definición portable de un tema de tablero (AUT-CHESSVOICE-25).
 * Incluye los **8 temas oficiales auditados de `E:\ReyesDelAjedrez-Web\src\themes.ts`**
 * más los **5 presets históricos de Android** para garantizar 100 % de retrocompatibilidad.
 */
data class BoardThemeDefinition(
    val id: String,
    val displayName: String,
    val sourceTag: String,
    val lightSquareHex: String,
    val darkSquareHex: String,
    val lastMoveLightHex: String,
    val lastMoveDarkHex: String,
    val selectedSquareHex: String,
    val checkColorHex: String,
    val legalMoveDotHex: String,
    val arrowColorHex: String,
    val frameBorderHex: String,
    val woodGrain: Boolean = false,
    val legacyEnum: BoardThemeId? = null
) {
    /**
     * Color de coordenadas adaptativo sobre casilla clara (WCAG ≥ 3.0).
     */
    val coordOnLightHex: String
        get() = BoardThemeCatalog.adaptiveCoordinateColorHex(lightSquareHex, darkSquareHex)

    /**
     * Color de coordenadas adaptativo sobre casilla oscura (WCAG ≥ 3.0).
     */
    val coordOnDarkHex: String
        get() = BoardThemeCatalog.adaptiveCoordinateColorHex(darkSquareHex, lightSquareHex)
}

object BoardThemeCatalog {
    const val DEFAULT_THEME_ID = "tournament_green"

    private const val FALLBACK_DARK_TEXT = "#182026"
    private const val FALLBACK_LIGHT_TEXT = "#F8FAFC"
    const val MIN_COORD_CONTRAST_RATIO = 3.0

    /**
     * Catálogo global único de temas de tablero:
     * - 8 temas oficiales auditados de **Reyes del Ajedrez Web** (`src/themes.ts` + `src/index.css`).
     * - 5 presets originales de **Reyes del Ajedrez Android** (conservados para actualizaciones).
     */
    val all: List<BoardThemeDefinition> = listOf(
        // === 8 TEMAS EDITORIALES PRINCIPALES ===
        BoardThemeDefinition(
            id = "web_clasico",
            displayName = "Azul clásico",
            sourceTag = "Editorial",
            lightSquareHex = "#D9EDF2",
            darkSquareHex = "#4F8DA6",
            // color-mix(in srgb, accent #38BDF8 18%/28%, square)
            lastMoveLightHex = "#BCE4F3",
            lastMoveDarkHex = "#499BBD",
            selectedSquareHex = "#6B38BDF8",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#AD0E7490",
            arrowColorHex = "#38BDF8",
            frameBorderHex = "#FEF08A"
        ),
        BoardThemeDefinition(
            id = "web_bosque",
            displayName = "Bosque",
            sourceTag = "Natural",
            lightSquareHex = "#DCE8BD",
            darkSquareHex = "#5D8747",
            // color-mix(in srgb, accent #84CC16 18%/28%, square)
            lastMoveLightHex = "#CCE39F",
            lastMoveDarkHex = "#689A39",
            selectedSquareHex = "#6B84CC16",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#AD2F855A",
            arrowColorHex = "#84CC16",
            frameBorderHex = "#D9F99D"
        ),
        BoardThemeDefinition(
            id = "web_oceano",
            displayName = "Océano",
            sourceTag = "Fresco",
            lightSquareHex = "#CCEFF3",
            darkSquareHex = "#317F9D",
            // color-mix(in srgb, accent #14B8A6 18%/28%, square)
            lastMoveLightHex = "#ABE5E5",
            lastMoveDarkHex = "#298FA0",
            selectedSquareHex = "#6B14B8A6",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#AD0284C7",
            arrowColorHex = "#14B8A6",
            frameBorderHex = "#A5F3FC"
        ),
        BoardThemeDefinition(
            id = "web_hielo",
            displayName = "Hielo",
            sourceTag = "Suave",
            lightSquareHex = "#E7F7FF",
            darkSquareHex = "#78AAC7",
            // color-mix(in srgb, accent #38BDF8 18%/28%, square)
            lastMoveLightHex = "#C8ECFD",
            lastMoveDarkHex = "#66AFD5",
            selectedSquareHex = "#6B38BDF8",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#AD0284C7",
            arrowColorHex = "#38BDF8",
            frameBorderHex = "#F0F9FF"
        ),
        BoardThemeDefinition(
            id = "web_dorado",
            displayName = "Dorado",
            sourceTag = "Cálido",
            lightSquareHex = "#F8E7B0",
            darkSquareHex = "#BF7F33",
            // color-mix(in srgb, accent #FBBF24 18%/28%, square)
            lastMoveLightHex = "#F9E097",
            lastMoveDarkHex = "#D0912F",
            selectedSquareHex = "#6BFBBF24",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#ADD97706",
            arrowColorHex = "#FBBF24",
            frameBorderHex = "#FEF08A"
        ),
        BoardThemeDefinition(
            id = "web_rosa",
            displayName = "Rosa",
            sourceTag = "Alegre",
            lightSquareHex = "#F8D6E4",
            darkSquareHex = "#CF6F9E",
            // color-mix(in srgb, accent #F472B6 18%/28%, square)
            lastMoveLightHex = "#F7C4DC",
            lastMoveDarkHex = "#D970A5",
            selectedSquareHex = "#6BF472B6",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#ADDB2777",
            arrowColorHex = "#F472B6",
            frameBorderHex = "#FBCFE8"
        ),
        BoardThemeDefinition(
            id = "web_volcan",
            displayName = "Volcán",
            sourceTag = "Intenso",
            lightSquareHex = "#F6C29A",
            darkSquareHex = "#A94332",
            // color-mix(in srgb, accent #F97316 18%/28%, square)
            lastMoveLightHex = "#F7B482",
            lastMoveDarkHex = "#BF502A",
            selectedSquareHex = "#6BF97316",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#ADDC2626",
            arrowColorHex = "#F97316",
            frameBorderHex = "#FDBA74"
        ),
        BoardThemeDefinition(
            id = "web_noche",
            displayName = "Noche",
            sourceTag = "Nocturno",
            lightSquareHex = "#B7C5D9",
            darkSquareHex = "#34445F",
            // color-mix(in srgb, accent #818CF8 18%/28%, square)
            lastMoveLightHex = "#ADBBE0",
            lastMoveDarkHex = "#4A588A",
            selectedSquareHex = "#6B818CF8",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#AD3730A3",
            arrowColorHex = "#818CF8",
            frameBorderHex = "#A5B4FC"
        ),

        // === 5 PRESETS HISTÓRICOS DE ANDROID (RETROCOMPATIBILIDAD) ===
        BoardThemeDefinition(
            id = "tournament_green",
            displayName = "Verde y Crema",
            sourceTag = "Torneo",
            lightSquareHex = "#EEEED2",
            darkSquareHex = "#4E7D5B",
            lastMoveLightHex = "#F5F682",
            lastMoveDarkHex = "#9BC052",
            selectedSquareHex = "#8014551E",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#4014551E",
            arrowColorHex = "#D59B38",
            frameBorderHex = "#3E6649",
            legacyEnum = BoardThemeId.TOURNAMENT_GREEN
        ),
        BoardThemeDefinition(
            id = "classic_wood",
            displayName = "Madera",
            sourceTag = "Artesanal",
            lightSquareHex = "#F0D9B5",
            darkSquareHex = "#B58863",
            lastMoveLightHex = "#CDD16A",
            lastMoveDarkHex = "#AAA23B",
            selectedSquareHex = "#8014551E",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#4014551E",
            arrowColorHex = "#D59B38",
            frameBorderHex = "#8C6239",
            woodGrain = true,
            legacyEnum = BoardThemeId.CLASSIC_WOOD
        ),
        BoardThemeDefinition(
            id = "slate_blue",
            displayName = "Azul Pizarra",
            sourceTag = "Sobrio",
            lightSquareHex = "#DEE3E6",
            darkSquareHex = "#8CA2AD",
            lastMoveLightHex = "#C3D887",
            lastMoveDarkHex = "#9BB462",
            selectedSquareHex = "#8014551E",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#4014551E",
            arrowColorHex = "#D59B38",
            frameBorderHex = "#5A707C",
            legacyEnum = BoardThemeId.SLATE_BLUE
        ),
        BoardThemeDefinition(
            id = "dark_walnut",
            displayName = "Nogal",
            sourceTag = "Madera oscura",
            lightSquareHex = "#D7C4A8",
            darkSquareHex = "#7B563A",
            lastMoveLightHex = "#E7D07B",
            lastMoveDarkHex = "#A88940",
            selectedSquareHex = "#8014551E",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#4514551E",
            arrowColorHex = "#D59B38",
            frameBorderHex = "#5C3E28",
            woodGrain = true,
            legacyEnum = BoardThemeId.DARK_WALNUT
        ),
        BoardThemeDefinition(
            id = "soft_olive",
            displayName = "Oliva",
            sourceTag = "Sereno",
            lightSquareHex = "#E8EBD2",
            darkSquareHex = "#7C8F5B",
            lastMoveLightHex = "#EDF08C",
            lastMoveDarkHex = "#B3C24A",
            selectedSquareHex = "#8014551E",
            checkColorHex = "#EF4444",
            legalMoveDotHex = "#4014551E",
            arrowColorHex = "#D59B38",
            frameBorderHex = "#586A3D",
            legacyEnum = BoardThemeId.SOFT_OLIVE
        )
    )

    private val byId: Map<String, BoardThemeDefinition> = all.associateBy { it.id }

    fun idForLegacy(themeId: BoardThemeId): String = when (themeId) {
        BoardThemeId.TOURNAMENT_GREEN -> "tournament_green"
        BoardThemeId.CLASSIC_WOOD -> "classic_wood"
        BoardThemeId.SLATE_BLUE -> "slate_blue"
        BoardThemeId.DARK_WALNUT -> "dark_walnut"
        BoardThemeId.SOFT_OLIVE -> "soft_olive"
    }

    /**
     * Resuelve de forma segura cualquier ID de tema; si es desconocido o está vacío,
     * cae al preset equivalente de `legacyFallback`.
     */
    fun resolve(
        themeId: String?,
        legacyFallback: BoardThemeId = BoardThemeId.TOURNAMENT_GREEN
    ): BoardThemeDefinition {
        val clean = themeId?.trim().orEmpty()
        if (clean.isNotEmpty()) {
            byId[clean]?.let { return it }
            // Aceptar alias sin prefijo "web_" por compatibilidad (ej. "bosque" -> "web_bosque").
            byId["web_${clean.lowercase()}"]?.let { return it }
        }
        return byId[idForLegacy(legacyFallback)] ?: byId.getValue(DEFAULT_THEME_ID)
    }

    fun isValidHexColor(hex: String): Boolean =
        HEX_COLOR_REGEX.matches(hex.trim())

    fun parseHexColorArgb(hex: String): Long {
        val clean = hex.trim().removePrefix("#")
        require(clean.length == 6 || clean.length == 8) { "Color hex inválido: $hex" }
        val normalized = if (clean.length == 6) "FF$clean" else clean
        return normalized.toLong(16)
    }

    /**
     * Luminancia relativa WCAG 2.1 (0.0 = negro, 1.0 = blanco).
     */
    fun relativeLuminance(hex: String): Double {
        val argb = parseHexColorArgb(hex)
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    fun contrastRatio(hexA: String, hexB: String): Double {
        val lumA = relativeLuminance(hexA)
        val lumB = relativeLuminance(hexB)
        val lighter = max(lumA, lumB)
        val darker = min(lumA, lumB)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Elige el color de coordenadas con contraste garantizado (WCAG ≥ 3.0).
     * Si el color opuesto preferido ya cumple, se conserva; si no, selecciona
     * el de mayor contraste entre oscuro `#182026` y claro `#F8FAFC`.
     */
    fun adaptiveCoordinateColorHex(
        squareHex: String,
        preferredOppositeHex: String,
        minContrast: Double = MIN_COORD_CONTRAST_RATIO
    ): String {
        if (isValidHexColor(preferredOppositeHex) &&
            contrastRatio(squareHex, preferredOppositeHex) >= minContrast
        ) {
            return preferredOppositeHex.uppercase()
        }
        val darkRatio = contrastRatio(squareHex, FALLBACK_DARK_TEXT)
        val lightRatio = contrastRatio(squareHex, FALLBACK_LIGHT_TEXT)
        return if (darkRatio >= lightRatio) FALLBACK_DARK_TEXT else FALLBACK_LIGHT_TEXT
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private val HEX_COLOR_REGEX = Regex("""^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$""")
}
