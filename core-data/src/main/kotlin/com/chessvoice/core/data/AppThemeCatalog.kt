package com.chessvoice.core.data

import kotlin.math.max
import kotlin.math.min

/**
 * Definición portable de un tema global de apariencia de Reyes del Ajedrez (AUT-CHESSVOICE-34).
 *
 * Los 8 temas principales (`clasico`, `bosque`, `oceano`, `hielo`, `dorado`, `rosa`, `volcan`,
 * `noche`) reflejan exactamente los nombres, iconos y paletas de
 * **`E:\ReyesDelAjedrez-Web\src\themes.ts`**, con tonos de fondo/superficie ajustados únicamente
 * cuando es necesario para asegurar contraste legible WCAG AA en móviles.
 * Se conserva además `claro` como respaldo retrocompatible de `AppThemeMode.LIGHT`.
 */
data class AppThemeDefinition(
    val id: String,
    val displayName: String,
    val icon: String,
    val sourceTag: String,
    val isDark: Boolean,
    val backgroundHex: String,
    val backgroundTopGlowHex: String,
    val surfaceHex: String,
    val surfaceElevatedHex: String,
    val surfaceHighlightHex: String,
    val navBarBackgroundHex: String,
    val navIndicatorHex: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String,
    val accentTextHex: String,
    val goldHex: String,
    val onGoldHex: String,
    val emeraldHex: String,
    val onEmeraldHex: String,
    val cyanHex: String,
    val errorHex: String,
    val textPrimaryHex: String,
    val textSecondaryHex: String,
    val dividerHex: String,
    val borderAccentHex: String,
    val matchingBoardThemeId: String? = null
)

object AppThemeCatalog {
    const val DEFAULT_DARK_THEME_ID = "clasico"
    const val DEFAULT_LIGHT_THEME_ID = "claro"

    /** Exact web theme IDs from `E:\ReyesDelAjedrez-Web\src\themes.ts`. */
    val webThemeIds: List<String> = listOf(
        "clasico", "bosque", "oceano", "hielo", "dorado", "rosa", "volcan", "noche"
    )

    val all: List<AppThemeDefinition> = listOf(
        // === 8 TEMAS OFICIALES DE E:\ReyesDelAjedrez-Web\src\themes.ts ===
        AppThemeDefinition(
            id = "clasico",
            displayName = "Clásico",
            icon = "♟️",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#0F1F2E",
            backgroundTopGlowHex = "#0B2D44",
            surfaceHex = "#1E293B",
            surfaceElevatedHex = "#25364C",
            surfaceHighlightHex = "#2E4460",
            navBarBackgroundHex = "#0A2438",
            navIndicatorHex = "#164E63",
            primaryHex = "#0E7490",
            secondaryHex = "#1D4ED8",
            accentHex = "#38BDF8",
            accentTextHex = "#042036",
            goldHex = "#E5B44C",
            onGoldHex = "#161C22",
            emeraldHex = "#4ADE80",
            onEmeraldHex = "#052E16",
            cyanHex = "#38BDF8",
            errorHex = "#F87171",
            textPrimaryHex = "#F0F9FF",
            textSecondaryHex = "#B4D4E7",
            dividerHex = "#334155",
            borderAccentHex = "#38BDF8",
            matchingBoardThemeId = "web_clasico"
        ),
        AppThemeDefinition(
            id = "bosque",
            displayName = "Bosque",
            icon = "🌲",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#072419",
            backgroundTopGlowHex = "#11422B",
            surfaceHex = "#185337",
            surfaceElevatedHex = "#14462E",
            surfaceHighlightHex = "#1E6644",
            navBarBackgroundHex = "#051F14",
            navIndicatorHex = "#2F855A",
            primaryHex = "#2F855A",
            secondaryHex = "#84CC16",
            accentHex = "#84CC16",
            accentTextHex = "#052E16",
            goldHex = "#EAB308",
            onGoldHex = "#1A1202",
            emeraldHex = "#A3E635",
            onEmeraldHex = "#052E16",
            cyanHex = "#5EEAD4",
            errorHex = "#FCA5A5",
            textPrimaryHex = "#F2FBE9",
            textSecondaryHex = "#D9F99D",
            dividerHex = "#3C7A4D",
            borderAccentHex = "#BEF264",
            matchingBoardThemeId = "web_bosque"
        ),
        AppThemeDefinition(
            id = "oceano",
            displayName = "Océano",
            icon = "🌊",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#06243A",
            backgroundTopGlowHex = "#083A5C",
            surfaceHex = "#07496E",
            surfaceElevatedHex = "#0A5882",
            surfaceHighlightHex = "#0D6B9B",
            navBarBackgroundHex = "#041B2D",
            navIndicatorHex = "#0284C7",
            primaryHex = "#0284C7",
            secondaryHex = "#14B8A6",
            accentHex = "#2DD4BF",
            accentTextHex = "#042F2E",
            goldHex = "#FBBF24",
            onGoldHex = "#1C1002",
            emeraldHex = "#34D399",
            onEmeraldHex = "#022C22",
            cyanHex = "#38BDF8",
            errorHex = "#FCA5A5",
            textPrimaryHex = "#ECFEFF",
            textSecondaryHex = "#BAE6FD",
            dividerHex = "#1C6E94",
            borderAccentHex = "#A5F3FC",
            matchingBoardThemeId = "web_oceano"
        ),
        AppThemeDefinition(
            id = "hielo",
            displayName = "Hielo",
            icon = "❄️",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#172554",
            backgroundTopGlowHex = "#1E4068",
            surfaceHex = "#1E4A6B",
            surfaceElevatedHex = "#27557B",
            surfaceHighlightHex = "#344E8F",
            navBarBackgroundHex = "#111B3F",
            navIndicatorHex = "#2E5E8A",
            primaryHex = "#38BDF8",
            secondaryHex = "#A5B4FC",
            accentHex = "#38BDF8",
            accentTextHex = "#042036",
            goldHex = "#FDE047",
            onGoldHex = "#1C1703",
            emeraldHex = "#4ADE80",
            onEmeraldHex = "#052E16",
            cyanHex = "#7DD3FC",
            errorHex = "#FCA5A5",
            textPrimaryHex = "#F0F9FF",
            textSecondaryHex = "#DBEAFE",
            dividerHex = "#3C6C96",
            borderAccentHex = "#E0F2FE",
            matchingBoardThemeId = "web_hielo"
        ),
        AppThemeDefinition(
            id = "dorado",
            displayName = "Dorado",
            icon = "👑",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#2A1506",
            backgroundTopGlowHex = "#45230A",
            surfaceHex = "#49260A",
            surfaceElevatedHex = "#5C310C",
            surfaceHighlightHex = "#78400E",
            navBarBackgroundHex = "#1F0F04",
            navIndicatorHex = "#864910",
            primaryHex = "#D97706",
            secondaryHex = "#FBBF24",
            accentHex = "#FBBF24",
            accentTextHex = "#451A03",
            goldHex = "#FCD34D",
            onGoldHex = "#451A03",
            emeraldHex = "#86EFAC",
            onEmeraldHex = "#052E16",
            cyanHex = "#7DD3FC",
            errorHex = "#FCA5A5",
            textPrimaryHex = "#FFFBEB",
            textSecondaryHex = "#FDE68A",
            dividerHex = "#854D0E",
            borderAccentHex = "#FEF08A",
            matchingBoardThemeId = "web_dorado"
        ),
        AppThemeDefinition(
            id = "rosa",
            displayName = "Rosa",
            icon = "🌸",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#2E0B29",
            backgroundTopGlowHex = "#4A1438",
            surfaceHex = "#4C1D4E",
            surfaceElevatedHex = "#661A46",
            surfaceHighlightHex = "#831843",
            navBarBackgroundHex = "#21081D",
            navIndicatorHex = "#9D174D",
            primaryHex = "#DB2777",
            secondaryHex = "#F9A8D4",
            accentHex = "#F472B6",
            accentTextHex = "#4A0429",
            goldHex = "#FDE047",
            onGoldHex = "#2B1902",
            emeraldHex = "#6EE7B7",
            onEmeraldHex = "#022C22",
            cyanHex = "#A5F3FC",
            errorHex = "#FDE68A",
            textPrimaryHex = "#FDF2F8",
            textSecondaryHex = "#FBCFE8",
            dividerHex = "#8E3466",
            borderAccentHex = "#FBCFE8",
            matchingBoardThemeId = "web_rosa"
        ),
        AppThemeDefinition(
            id = "volcan",
            displayName = "Volcán",
            icon = "🔥",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#280908",
            backgroundTopGlowHex = "#450A0A",
            surfaceHex = "#43140D",
            surfaceElevatedHex = "#5C1B12",
            surfaceHighlightHex = "#7F1D1D",
            navBarBackgroundHex = "#1D0605",
            navIndicatorHex = "#991B1B",
            primaryHex = "#DC2626",
            secondaryHex = "#F97316",
            accentHex = "#FB923C",
            accentTextHex = "#431407",
            goldHex = "#FCD34D",
            onGoldHex = "#2B1402",
            emeraldHex = "#86EFAC",
            onEmeraldHex = "#052E16",
            cyanHex = "#7DD3FC",
            errorHex = "#FECACA",
            textPrimaryHex = "#FFF7ED",
            textSecondaryHex = "#FED7AA",
            dividerHex = "#7E2A22",
            borderAccentHex = "#FECACA",
            matchingBoardThemeId = "web_volcan"
        ),
        AppThemeDefinition(
            id = "noche",
            displayName = "Noche",
            icon = "🌙",
            sourceTag = "Web",
            isDark = true,
            backgroundHex = "#090D24",
            backgroundTopGlowHex = "#1E1B4B",
            surfaceHex = "#1E1B4B",
            surfaceElevatedHex = "#272462",
            surfaceHighlightHex = "#312E81",
            navBarBackgroundHex = "#020617",
            navIndicatorHex = "#3730A3",
            primaryHex = "#3730A3",
            secondaryHex = "#818CF8",
            accentHex = "#818CF8",
            accentTextHex = "#0F172A",
            goldHex = "#FBBF24",
            onGoldHex = "#1C1002",
            emeraldHex = "#4ADE80",
            onEmeraldHex = "#052E16",
            cyanHex = "#7DD3FC",
            errorHex = "#F87171",
            textPrimaryHex = "#EEF2FF",
            textSecondaryHex = "#C7D2FE",
            dividerHex = "#3D3A82",
            borderAccentHex = "#A5B4FC",
            matchingBoardThemeId = "web_noche"
        ),
        // === RESPALDO RETROCOMPATIBLE PARA `AppThemeMode.LIGHT` ===
        AppThemeDefinition(
            id = "claro",
            displayName = "Claro",
            icon = "☀️",
            sourceTag = "Día",
            isDark = false,
            backgroundHex = "#EDECEA",
            backgroundTopGlowHex = "#E6E5E2",
            surfaceHex = "#FFFFFF",
            surfaceElevatedHex = "#F3F4F6",
            surfaceHighlightHex = "#E5EAF0",
            navBarBackgroundHex = "#FFFFFF",
            navIndicatorHex = "#DCE8F6",
            primaryHex = "#0E7490",
            secondaryHex = "#1B78D0",
            accentHex = "#1B78D0",
            accentTextHex = "#FFFFFF",
            goldHex = "#B45309",
            onGoldHex = "#FFFFFF",
            emeraldHex = "#15803D",
            onEmeraldHex = "#FFFFFF",
            cyanHex = "#0369A1",
            errorHex = "#B91C1C",
            textPrimaryHex = "#1E252B",
            textSecondaryHex = "#475569",
            dividerHex = "#DDE2E7",
            borderAccentHex = "#CBD5E1",
            matchingBoardThemeId = null
        )
    )

    private val byId: Map<String, AppThemeDefinition> = all.associateBy { it.id }

    fun findById(id: String?): AppThemeDefinition? =
        id?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { byId[it] }

    fun resolve(selectedId: String?, legacyMode: AppThemeMode = AppThemeMode.DARK): AppThemeDefinition {
        findById(selectedId)?.let { return it }
        val fallbackId = if (legacyMode == AppThemeMode.LIGHT) DEFAULT_LIGHT_THEME_ID else DEFAULT_DARK_THEME_ID
        return byId.getValue(fallbackId)
    }

    fun contrastRatioHex(fgHex: String, bgHex: String): Double {
        val l1 = relativeLuminance(BoardThemeCatalog.parseHexColorArgb(fgHex))
        val l2 = relativeLuminance(BoardThemeCatalog.parseHexColorArgb(bgHex))
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(argb: Long): Double {
        fun channel(v: Long): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = channel((argb shr 16) and 0xFFL)
        val g = channel((argb shr 8) and 0xFFL)
        val b = channel(argb and 0xFFL)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
