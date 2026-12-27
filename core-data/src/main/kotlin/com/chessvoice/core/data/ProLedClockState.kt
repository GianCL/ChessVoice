package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.ClockTimeSystem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Sistemas de reloj soportados en el Reloj Pro LED de torneo (`AUT-100`).
 * Mantiene `core-chess` (`SimpleChessClockState.kt`) 100 % intacto.
 */
@Serializable
enum class ClockSystemType(
    val labelEs: String,
    val shortTagEs: String
) {
    FISCHER("Fischer", "Fischer"),
    SIMPLE_DELAY("Delay simple", "Retardo"),
    BRONSTEIN("Bronstein", "Bronstein"),
    BYO_YOMI("Byo-yomi", "Byo-yomi"),
    HOURGLASS("Reloj de arena", "Arena"),
    MOVE_TIME("Tiempo por jugada", "Por jugada"),
    UNLIMITED("Ilimitado", "Libre")
}

/**
 * Temas visuales LED para el reloj gigante de torneo (`AUT-100` / `AUT-101`).
 * `MATCH_APP_THEME` es el nuevo valor por defecto y deriva el color LED del tema elegido.
 */
@Serializable
enum class ClockVisualTheme(val labelEs: String) {
    MATCH_APP_THEME("Tema de la app"),
    AMBER_PRO("Ámbar Torneo"),
    OLED_PURE("OLED Puro"),
    RETRO_GREEN("Verde Retro"),
    TOURNAMENT_RED("Rojo Nocturno")
}

/**
 * Intensidad háptica al presionar el panel del reloj.
 */
@Serializable
enum class ClockVibrationLevel(
    val labelEs: String,
    val durationMs: Long
) {
    OFF("Apagada", 0L),
    SOFT("Suave", 28L),
    STRONG("Fuerte", 70L);

    fun next(): ClockVibrationLevel = when (this) {
        OFF -> SOFT
        SOFT -> STRONG
        STRONG -> OFF
    }
}

/**
 * Etapa de un control de tiempo multi-etapa FIDE (hasta 3 etapas, `AUT-103`).
 * Si `movesRequired == null`, es la etapa final hasta terminar la partida.
 */
@Serializable
data class ClockStage(
    val movesRequired: Int? = null,
    val baseMs: Long = 5 * 60_000L,
    val incrementMs: Long = 0L,
    val delayMs: Long = 0L,
    val incrementFromMove: Int = 1,
    val systemType: ClockSystemType = ClockSystemType.FISCHER
) {
    val safeBaseMs: Long get() = baseMs.coerceIn(0L, ClockSideConfig.MAX_BASE_MS)
    val safeIncrementMs: Long get() = incrementMs.coerceIn(0L, ClockSideConfig.MAX_INC_OR_DELAY_MS)
    val safeDelayMs: Long get() = delayMs.coerceIn(0L, ClockSideConfig.MAX_INC_OR_DELAY_MS)
    val safeIncrementFromMove: Int get() = incrementFromMove.coerceIn(1, 200)

    fun summaryEs(): String {
        val movesPart = movesRequired?.let { "$it jug. · " } ?: "Resto · "
        val mins = safeBaseMs / 60_000L
        val incPart = when {
            systemType == ClockSystemType.SIMPLE_DELAY && safeDelayMs > 0L -> " d${safeDelayMs / 1_000L}s"
            safeIncrementMs > 0L && safeIncrementFromMove > 1 -> " +${safeIncrementMs / 1_000L}s (j.$safeIncrementFromMove+)"
            safeIncrementMs > 0L -> " +${safeIncrementMs / 1_000L}s"
            else -> ""
        }
        return "$movesPart${mins}m$incPart"
    }
}

/**
 * Configuración avanzada reutilizable entre `ClassicTimeControlPicker`, `MatchSetupScreen`,
 * `2 jugadores` y `Reloj Pro` (`AUT-103`).
 */
@Serializable
data class ProClockConfig(
    val system: ClockSystemType = ClockSystemType.FISCHER,
    val asymmetric: Boolean = false,
    val incrementFromMove: Int = 1,
    val moveTimeSeconds: Int = 20,
    val stages: List<ClockStage> = emptyList()
) {
    val safeIncrementFromMove: Int get() = incrementFromMove.coerceIn(1, 200)
    val safeMoveTimeMs: Long get() = moveTimeSeconds.coerceIn(5, 300) * 1_000L
    val safeStages: List<ClockStage> get() = stages.take(MAX_FIDE_STAGES)
    val isMultiStage: Boolean get() = safeStages.isNotEmpty()

    fun encodeCompact(): String {
        val stagePart = safeStages.joinToString(",") { st ->
            "${st.movesRequired ?: 0}:${st.safeBaseMs / 60_000L}:${st.safeIncrementMs / 1_000L}:${st.safeDelayMs / 1_000L}:${st.safeIncrementFromMove}:${st.systemType.name}"
        }
        return "P1;${system.name};${if (asymmetric) 1 else 0};$safeIncrementFromMove;$moveTimeSeconds;$stagePart"
    }

    companion object {
        const val MAX_FIDE_STAGES = 3

        val FIDE_CLASSIC_2_STAGE: List<ClockStage> = listOf(
            ClockStage(movesRequired = 40, baseMs = 90 * 60_000L, incrementMs = 30_000L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
            ClockStage(movesRequired = null, baseMs = 30 * 60_000L, incrementMs = 30_000L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER)
        )

        val FIDE_3_STAGE: List<ClockStage> = listOf(
            ClockStage(movesRequired = 40, baseMs = 90 * 60_000L, incrementMs = 0L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
            ClockStage(movesRequired = 60, baseMs = 30 * 60_000L, incrementMs = 0L, incrementFromMove = 1, systemType = ClockSystemType.FISCHER),
            ClockStage(movesRequired = null, baseMs = 15 * 60_000L, incrementMs = 30_000L, incrementFromMove = 61, systemType = ClockSystemType.FISCHER)
        )

        fun decodeCompact(raw: String?): ProClockConfig? {
            if (raw.isNullOrBlank() || !raw.startsWith("P1;")) return null
            val parts = raw.split(";")
            if (parts.size < 5) return null
            val sys = ClockSystemType.entries.firstOrNull { it.name == parts[1] } ?: return null
            val asym = parts[2] == "1" || parts[2] == "true"
            val incFrom = parts[3].toIntOrNull()?.coerceIn(1, 200) ?: 1
            val mtSec = parts[4].toIntOrNull()?.coerceIn(5, 300) ?: 20
            val stagesRaw = parts.getOrNull(5).orEmpty()
            val decodedStages = if (stagesRaw.isBlank()) emptyList() else {
                stagesRaw.split(",").mapNotNull { token ->
                    val f = token.split(":")
                    if (f.size < 6) return@mapNotNull null
                    val req = f[0].toIntOrNull()?.takeIf { it > 0 }
                    val baseM = f[1].toLongOrNull() ?: return@mapNotNull null
                    val incS = f[2].toLongOrNull() ?: 0L
                    val delS = f[3].toLongOrNull() ?: 0L
                    val incFr = f[4].toIntOrNull() ?: 1
                    val sType = ClockSystemType.entries.firstOrNull { it.name == f[5] } ?: ClockSystemType.FISCHER
                    ClockStage(req, baseM * 60_000L, incS * 1_000L, delS * 1_000L, incFr, sType)
                }.take(MAX_FIDE_STAGES)
            }
            return ProClockConfig(sys, asym, incFrom, mtSec, decodedStages)
        }
    }
}

/**
 * Estadísticas ligeras de ritmo de partida (`AUT-103`).
 */
data class ClockPaceStats(
    val count: Int,
    val averageMs: Long,
    val longestMoveNumber: Int,
    val longestMoveMs: Long,
    val lowTimeMovesCount: Int
)

/**
 * Calculador puro JVM de métricas de ritmo a partir de `moveDurations*Ms`.
 */
object ClockPaceAnalyzer {
    const val LOW_TIME_PACE_THRESHOLD_MS: Long = 20_000L

    fun analyze(durationsMs: List<Long>, lowTimeThresholdMs: Long = LOW_TIME_PACE_THRESHOLD_MS): ClockPaceStats {
        if (durationsMs.isEmpty()) return ClockPaceStats(0, 0L, 0, 0L, 0)
        var sum = 0L
        var longest = 0L
        var longestIdx = 0
        var lowCount = 0
        durationsMs.forEachIndexed { idx, ms ->
            val safe = ms.coerceAtLeast(0L)
            sum += safe
            if (safe > longest) {
                longest = safe
                longestIdx = idx + 1
            }
            if (safe >= lowTimeThresholdMs) lowCount++
        }
        return ClockPaceStats(
            count = durationsMs.size,
            averageMs = sum / durationsMs.size,
            longestMoveNumber = longestIdx,
            longestMoveMs = longest,
            lowTimeMovesCount = lowCount
        )
    }
}

/**
 * Configuración independiente por lado (soporta tiempos asimétricos Blancas ≠ Negras).
 */
@Serializable
data class ClockSideConfig(
    val baseMs: Long = 10 * 60_000L,
    val incrementOrDelayMs: Long = 0L,
    val byoYomiPeriodMs: Long = 30_000L,
    val byoYomiPeriods: Int = 3,
    val incrementFromMove: Int = 1,
    val moveTimeMs: Long = 20_000L
) {
    val safeBaseMs: Long get() = baseMs.coerceIn(0L, MAX_BASE_MS)
    val safeIncrementOrDelayMs: Long get() = incrementOrDelayMs.coerceIn(0L, MAX_INC_OR_DELAY_MS)
    val safeByoYomiPeriodMs: Long get() = byoYomiPeriodMs.coerceIn(5_000L, 5 * 60_000L)
    val safeByoYomiPeriods: Int get() = byoYomiPeriods.coerceIn(1, 9)
    val safeIncrementFromMove: Int get() = incrementFromMove.coerceIn(1, 200)
    val safeMoveTimeMs: Long get() = moveTimeMs.coerceIn(5_000L, 300_000L)

    val baseMinutes: Int get() = (safeBaseMs / 60_000L).toInt()
    val incrementOrDelaySeconds: Int get() = (safeIncrementOrDelayMs / 1_000L).toInt()
    val byoYomiPeriodSeconds: Int get() = (safeByoYomiPeriodMs / 1_000L).toInt()
    val moveTimeSeconds: Int get() = (safeMoveTimeMs / 1_000L).toInt()

    fun presetLabel(): String = "${baseMinutes}+${incrementOrDelaySeconds}"

    fun ruleLabel(system: ClockSystemType): String = when (system) {
        ClockSystemType.FISCHER -> when {
            safeIncrementOrDelayMs > 0L && safeIncrementFromMove > 1 -> "+${incrementOrDelaySeconds} s (j.$safeIncrementFromMove+)"
            safeIncrementOrDelayMs > 0L -> "+${incrementOrDelaySeconds} s · Fischer"
            else -> "Muerte súbita"
        }
        ClockSystemType.SIMPLE_DELAY -> "Retardo ${incrementOrDelaySeconds} s"
        ClockSystemType.BRONSTEIN -> "Bronstein ${incrementOrDelaySeconds} s"
        ClockSystemType.BYO_YOMI -> "${safeByoYomiPeriods}×${byoYomiPeriodSeconds} s · Byo-yomi"
        ClockSystemType.HOURGLASS -> "Arena"
        ClockSystemType.MOVE_TIME -> "${moveTimeSeconds} s / jug."
        ClockSystemType.UNLIMITED -> "∞ Libre"
    }

    companion object {
        const val MAX_BASE_MS: Long = 180L * 60_000L
        const val MAX_INC_OR_DELAY_MS: Long = 60_000L
    }
}

/**
 * Modo de etiquetas superiores de bando (`AUT-102`).
 */
@Serializable
enum class ClockLabelMode(val labelEs: String) {
    WHITE_BLACK("Blancas / Negras"),
    NEUTRAL("Jugador 1 / 2"),
    CUSTOM("Personalizado")
}

/**
 * Perfil opcional de tono/volumen para el clic físico del reloj (`AUT-102`).
 */
@Serializable
enum class ClockClickToneProfile(val labelEs: String) {
    SOFT("Suave"),
    TOURNAMENT("Torneo"),
    DISTINCT_BY_SIDE("Por bando");

    fun volumeFor(): Float = when (this) {
        SOFT -> 0.58f
        TOURNAMENT -> 1.0f
        DISTINCT_BY_SIDE -> 0.95f
    }

    fun rateFor(side: ClockSide): Float = when (this) {
        SOFT -> 0.92f
        TOURNAMENT -> 1.0f
        DISTINCT_BY_SIDE -> if (side == ClockSide.WHITE) 1.12f else 0.86f
    }
}

/**
 * Preferencias persistentes del Reloj Pro LED (independientes de `AppPreferences`).
 */
@Serializable
data class ProLedClockSettings(
    val system: ClockSystemType = ClockSystemType.FISCHER,
    val visualTheme: ClockVisualTheme = ClockVisualTheme.MATCH_APP_THEME,
    val asymmetric: Boolean = false,
    val whiteConfig: ClockSideConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
    val blackConfig: ClockSideConfig = ClockSideConfig(baseMs = 5 * 60_000L, incrementOrDelayMs = 2_000L),
    val showTenthsUnder20s: Boolean = true,
    val italicSlantEnabled: Boolean = true,
    val verticalDisplay: Boolean = false,
    val soundsEnabled: Boolean = true,
    val clickToneProfile: ClockClickToneProfile = ClockClickToneProfile.TOURNAMENT,
    val final10sBeepEnabled: Boolean = false,
    val vibrationLevel: ClockVibrationLevel = ClockVibrationLevel.STRONG,
    val allowClicksEverywhere: Boolean = false,
    val sidesSwapped: Boolean = false,
    val arbiterLockEnabled: Boolean = false,
    val labelMode: ClockLabelMode = ClockLabelMode.WHITE_BLACK,
    val customWhiteLabel: String = "",
    val customBlackLabel: String = "",
    val stages: List<ClockStage> = emptyList()
) {
    val safeStages: List<ClockStage> get() = stages.take(ProClockConfig.MAX_FIDE_STAGES)
    val isMultiStage: Boolean get() = safeStages.isNotEmpty()

    fun configFor(side: ClockSide): ClockSideConfig =
        if (!asymmetric || side == ClockSide.WHITE) whiteConfig else blackConfig

    fun toProClockConfig(): ProClockConfig = ProClockConfig(
        system = system,
        asymmetric = asymmetric,
        incrementFromMove = whiteConfig.safeIncrementFromMove,
        moveTimeSeconds = whiteConfig.moveTimeSeconds,
        stages = safeStages
    )

    fun displayLabelFor(side: ClockSide): String = when (labelMode) {
        ClockLabelMode.WHITE_BLACK -> if (side == ClockSide.WHITE) "BLANCAS" else "NEGRAS"
        ClockLabelMode.NEUTRAL -> if (side == ClockSide.WHITE) "JUGADOR 1" else "JUGADOR 2"
        ClockLabelMode.CUSTOM -> {
            val raw = if (side == ClockSide.WHITE) customWhiteLabel else customBlackLabel
            raw.trim().take(MAX_CUSTOM_LABEL_LEN).uppercase(Locale.getDefault())
                .ifBlank { if (side == ClockSide.WHITE) "JUGADOR 1" else "JUGADOR 2" }
        }
    }

    companion object {
        const val MAX_CUSTOM_LABEL_LEN = 14
    }
}

/**
 * Snapshot persistible del último estado de partida para recuperación segura en `PAUSED` (`AUT-102`).
 */
@Serializable
data class ProLedClockSavedGameSnapshot(
    val whiteRemainingMs: Long,
    val blackRemainingMs: Long,
    val whiteDelayRemainingMs: Long = 0L,
    val blackDelayRemainingMs: Long = 0L,
    val whiteBronsteinUsedMs: Long = 0L,
    val blackBronsteinUsedMs: Long = 0L,
    val whiteMoves: Int = 0,
    val blackMoves: Int = 0,
    val whiteIllegalMoves: Int = 0,
    val blackIllegalMoves: Int = 0,
    val whitePeriodsLeft: Int = 3,
    val blackPeriodsLeft: Int = 3,
    val whiteInByoYomi: Boolean = false,
    val blackInByoYomi: Boolean = false,
    val activeSideName: String? = null,
    val phaseName: String = ClockPhase.PAUSED.name,
    val flaggedSideName: String? = null,
    val arbiterPaused: Boolean = false,
    val whiteStageIndex: Int = 0,
    val blackStageIndex: Int = 0,
    val moveDurationsWhiteMs: List<Long> = emptyList(),
    val moveDurationsBlackMs: List<Long> = emptyList()
) {
    val hasActiveProgress: Boolean
        get() = whiteMoves > 0 || blackMoves > 0 || whiteIllegalMoves > 0 || blackIllegalMoves > 0 ||
            phaseName == ClockPhase.RUNNING.name || phaseName == ClockPhase.PAUSED.name ||
            phaseName == ClockPhase.FLAGGED.name
}

/**
 * Instantánea de 1 paso para revertir el último ajuste arbitral (`AUT-101`).
 */
data class ProLedClockArbiterSnapshot(
    val whiteRemainingMs: Long,
    val blackRemainingMs: Long,
    val whiteDelayRemainingMs: Long,
    val blackDelayRemainingMs: Long,
    val whiteMoves: Int,
    val blackMoves: Int,
    val whiteIllegalMoves: Int,
    val blackIllegalMoves: Int,
    val whitePeriodsLeft: Int,
    val blackPeriodsLeft: Int,
    val whiteInByoYomi: Boolean,
    val blackInByoYomi: Boolean
)

/**
 * Colores LED derivados en JVM puro con garantía de contraste WCAG AA (`>= 4.5:1`).
 */
data class DerivedLedThemeArgb(
    val backdropArgb: Int,
    val panelFillArgb: Int,
    val subBarFillArgb: Int,
    val controlSurfaceArgb: Int,
    val inactiveBorderArgb: Int,
    val activeBorderArgb: Int,
    val activeGlowArgb: Int,
    val digitActiveArgb: Int,
    val digitInactiveArgb: Int,
    val ghostSegmentArgb: Int,
    val accentTextArgb: Int,
    val onAccentArgb: Int,
    val mutedTextArgb: Int
)

/**
 * Derivador puro JVM que sincroniza los colores LED del reloj con el tema activo de la app/tablero,
 * ajustando luminancia automáticamente para garantizar contraste WCAG `>= 4.5:1` sobre el panel oscuro.
 */
object LedThemeColorResolver {
    private const val MIN_AA_CONTRAST = 4.5
    private const val DIGIT_ACTIVE_CONTRAST = 7.8
    private const val DIGIT_INACTIVE_CONTRAST = 5.2

    fun derive(
        accentArgb: Int,
        boardDarkArgb: Int = 0xFF2B3640.toInt(),
        isDarkAppTheme: Boolean = true
    ): DerivedLedThemeArgb {
        // Fondo hardware muy oscuro teñido sutilmente con el tono del tema
        val tintBase = if (isDarkAppTheme) mixArgb(0xFF0A0D10.toInt(), boardDarkArgb, 0.16f)
        else mixArgb(0xFF0B0F14.toInt(), accentArgb, 0.10f)
        val panelFill = clampMaxLuminance(tintBase, maxLum = 0.016)
        val backdrop = mixArgb(0xFF050709.toInt(), panelFill, 0.72f)
        val subBarFill = mixArgb(panelFill, 0xFFFFFFFF.toInt(), 0.04f)
        val controlSurface = mixArgb(panelFill, 0xFFFFFFFF.toInt(), 0.06f)
        val inactiveBorder = ensureContrast(mixArgb(panelFill, accentArgb, 0.28f), panelFill, 1.9)

        val activeAccent = ensureContrast(accentArgb, panelFill, MIN_AA_CONTRAST)
        val activeGlow = mixArgb(activeAccent, 0xFFFFFFFF.toInt(), 0.24f)
        val digitActive = ensureContrast(mixArgb(activeAccent, 0xFFFFFFFF.toInt(), 0.56f), panelFill, DIGIT_ACTIVE_CONTRAST)
        val digitInactive = ensureContrast(mixArgb(activeAccent, 0xFFFFFFFF.toInt(), 0.22f), panelFill, DIGIT_INACTIVE_CONTRAST)
        val ghostSegment = withAlpha(activeAccent, alpha = 18) // ~7 %
        val mutedText = ensureContrast(0xFFC5CFD6.toInt(), panelFill, 6.5)

        val darkOn = 0xFF0E1215.toInt()
        val lightOn = 0xFFFFFFFF.toInt()
        val onAccent = if (contrastRatio(darkOn, activeAccent) >= contrastRatio(lightOn, activeAccent)) {
            darkOn
        } else {
            lightOn
        }

        return DerivedLedThemeArgb(
            backdropArgb = backdrop,
            panelFillArgb = panelFill,
            subBarFillArgb = subBarFill,
            controlSurfaceArgb = controlSurface,
            inactiveBorderArgb = inactiveBorder,
            activeBorderArgb = activeAccent,
            activeGlowArgb = activeGlow,
            digitActiveArgb = digitActive,
            digitInactiveArgb = digitInactive,
            ghostSegmentArgb = ghostSegment,
            accentTextArgb = activeAccent,
            onAccentArgb = onAccent,
            mutedTextArgb = mutedText
        )
    }

    fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val s = (c and 0xFF) / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = channel((argb ushr 16) and 0xFF)
        val g = channel((argb ushr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun ensureContrast(colorArgb: Int, bgArgb: Int, minRatio: Double): Int {
        var cur = colorArgb or (0xFF shl 24)
        if (contrastRatio(cur, bgArgb) >= minRatio) return cur
        for (step in 1..20) {
            cur = mixArgb(colorArgb, 0xFFFFFFFF.toInt(), step * 0.05f)
            if (contrastRatio(cur, bgArgb) >= minRatio) return cur
        }
        return 0xFFFFFFFF.toInt()
    }

    private fun clampMaxLuminance(argb: Int, maxLum: Double): Int {
        var cur = argb or (0xFF shl 24)
        if (relativeLuminance(cur) <= maxLum) return cur
        for (step in 1..20) {
            cur = mixArgb(argb, 0xFF000000.toInt(), step * 0.05f)
            if (relativeLuminance(cur) <= maxLum) return cur
        }
        return 0xFF080A0C.toInt()
    }

    private fun mixArgb(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * f).toInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * f).toInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        ((alpha.coerceIn(0, 255)) shl 24) or (argb and 0x00FFFFFF)
}

/**
 * Partes formateadas del display 7-segmentos para evitar saltos horizontales al mostrar décimas.
 */
data class FormattedClockDisplay(
    val mainText: String,
    val tenthsText: String? = null,
    val showsHours: Boolean = false
) {
    val combinedText: String
        get() = if (tenthsText != null) "$mainText.$tenthsText" else mainText
}

/**
 * Máquina de estados pura JVM del Reloj Pro LED de torneo (`AUT-100`).
 * Soporta `FISCHER`, `SIMPLE_DELAY`, `BRONSTEIN`, `BYO_YOMI`, `HOURGLASS`, `UNLIMITED`,
 * tiempos asimétricos, ajuste arbitral en pausa y conversión limpia con `ChessClockState`.
 */
data class ProLedClockState(
    val settings: ProLedClockSettings = ProLedClockSettings(),
    val whiteRemainingMs: Long = settings.configFor(ClockSide.WHITE).safeBaseMs,
    val blackRemainingMs: Long = settings.configFor(ClockSide.BLACK).safeBaseMs,
    val whiteDelayRemainingMs: Long = initialDelayFor(settings, ClockSide.WHITE),
    val blackDelayRemainingMs: Long = initialDelayFor(settings, ClockSide.BLACK),
    val whiteBronsteinUsedMs: Long = 0L,
    val blackBronsteinUsedMs: Long = 0L,
    val whitePeriodsLeft: Int = settings.configFor(ClockSide.WHITE).safeByoYomiPeriods,
    val blackPeriodsLeft: Int = settings.configFor(ClockSide.BLACK).safeByoYomiPeriods,
    val whiteInByoYomi: Boolean = settings.system == ClockSystemType.BYO_YOMI && settings.configFor(ClockSide.WHITE).safeBaseMs == 0L,
    val blackInByoYomi: Boolean = settings.system == ClockSystemType.BYO_YOMI && settings.configFor(ClockSide.BLACK).safeBaseMs == 0L,
    val activeSide: ClockSide? = null,
    val phase: ClockPhase = ClockPhase.READY,
    val whiteMoves: Int = 0,
    val blackMoves: Int = 0,
    val whiteIllegalMoves: Int = 0,
    val blackIllegalMoves: Int = 0,
    val flaggedSide: ClockSide? = null,
    val lastTickAtMs: Long? = null,
    val arbiterPaused: Boolean = false,
    val arbiterPauseCount: Int = 0,
    val lastArbiterSnapshot: ProLedClockArbiterSnapshot? = null,
    val whiteStageIndex: Int = 0,
    val blackStageIndex: Int = 0,
    val moveDurationsWhiteMs: List<Long> = emptyList(),
    val moveDurationsBlackMs: List<Long> = emptyList(),
    val currentTurnElapsedMs: Long = 0L
) {
    val isFlagLocked: Boolean
        get() = phase == ClockPhase.FLAGGED && flaggedSide != null

    val canAdjustArbitral: Boolean
        get() = !isFlagLocked && (phase == ClockPhase.PAUSED || phase == ClockPhase.READY)

    val hasUndoSnapshot: Boolean
        get() = lastArbiterSnapshot != null

    val totalRecordedMoves: Int
        get() = moveDurationsWhiteMs.size + moveDurationsBlackMs.size

    fun stageIndexFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteStageIndex else blackStageIndex

    fun activeStageFor(side: ClockSide): ClockStage? {
        val list = settings.safeStages
        if (list.isEmpty()) return null
        return list[stageIndexFor(side).coerceIn(0, list.lastIndex)]
    }

    fun effectiveSystemFor(side: ClockSide): ClockSystemType =
        activeStageFor(side)?.systemType ?: settings.system

    fun paceStatsFor(side: ClockSide): ClockPaceStats =
        ClockPaceAnalyzer.analyze(if (side == ClockSide.WHITE) moveDurationsWhiteMs else moveDurationsBlackMs)

    fun illegalMovesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteIllegalMoves else blackIllegalMoves

    fun hasReachedIllegalLimit(side: ClockSide): Boolean =
        illegalMovesFor(side) >= MAX_LEGAL_WARNINGS

    private fun captureSnapshot(): ProLedClockArbiterSnapshot = ProLedClockArbiterSnapshot(
        whiteRemainingMs = whiteRemainingMs,
        blackRemainingMs = blackRemainingMs,
        whiteDelayRemainingMs = whiteDelayRemainingMs,
        blackDelayRemainingMs = blackDelayRemainingMs,
        whiteMoves = whiteMoves,
        blackMoves = blackMoves,
        whiteIllegalMoves = whiteIllegalMoves,
        blackIllegalMoves = blackIllegalMoves,
        whitePeriodsLeft = whitePeriodsLeft,
        blackPeriodsLeft = blackPeriodsLeft,
        whiteInByoYomi = whiteInByoYomi,
        blackInByoYomi = blackInByoYomi
    )

    fun remainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteRemainingMs else blackRemainingMs

    fun delayRemainingMs(side: ClockSide): Long =
        if (side == ClockSide.WHITE) whiteDelayRemainingMs else blackDelayRemainingMs

    fun periodsLeft(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whitePeriodsLeft else blackPeriodsLeft

    fun isInByoYomi(side: ClockSide): Boolean =
        settings.system == ClockSystemType.BYO_YOMI &&
            if (side == ClockSide.WHITE) whiteInByoYomi else blackInByoYomi

    fun movesFor(side: ClockSide): Int =
        if (side == ClockSide.WHITE) whiteMoves else blackMoves

    fun isLowTime(side: ClockSide): Boolean =
        settings.system != ClockSystemType.UNLIMITED &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..LOW_TIME_MS

    fun isCriticalTime(side: ClockSide): Boolean =
        settings.system != ClockSystemType.UNLIMITED &&
            phase != ClockPhase.READY &&
            remainingMs(side) in 1L..CRITICAL_TIME_MS

    fun shouldShowTenths(side: ClockSide): Boolean =
        settings.showTenthsUnder20s &&
            settings.system != ClockSystemType.UNLIMITED &&
            remainingMs(side) in 0L until LOW_TIME_MS

    fun delayProgressFraction(side: ClockSide): Float {
        val sys = effectiveSystemFor(side)
        if (sys != ClockSystemType.SIMPLE_DELAY && sys != ClockSystemType.BRONSTEIN) return 0f
        val maxDelay = activeStageFor(side)?.safeDelayMs ?: settings.configFor(side).safeIncrementOrDelayMs
        if (maxDelay <= 0L) return 0f
        val remaining = when (sys) {
            ClockSystemType.SIMPLE_DELAY -> delayRemainingMs(side)
            ClockSystemType.BRONSTEIN -> {
                val used = if (side == ClockSide.WHITE) whiteBronsteinUsedMs else blackBronsteinUsedMs
                (maxDelay - used).coerceIn(0L, maxDelay)
            }
            else -> 0L
        }
        return (remaining.toFloat() / maxDelay.toFloat()).coerceIn(0f, 1f)
    }

    fun ruleLabelFor(side: ClockSide): String {
        val st = activeStageFor(side)
        if (st != null) {
            val idx = stageIndexFor(side) + 1
            return "E$idx/${settings.safeStages.size} · ${st.summaryEs()}"
        }
        val base = settings.configFor(side).ruleLabel(settings.system)
        return if (settings.asymmetric && settings.system != ClockSystemType.UNLIMITED) "$base · Asim." else base
    }

    fun startIfReady(nowMs: Long): ProLedClockState =
        if (phase == ClockPhase.READY) {
            copy(
                activeSide = ClockSide.WHITE,
                phase = ClockPhase.RUNNING,
                lastTickAtMs = nowMs
            )
        } else {
            this
        }

    fun tick(nowMs: Long): ProLedClockState {
        if (phase != ClockPhase.RUNNING) return this
        val side = activeSide ?: return this
        val last = lastTickAtMs ?: return copy(lastTickAtMs = nowMs)
        val delta = (nowMs - last).coerceAtLeast(0L)
        if (delta == 0L) return this

        val withElapsed = copy(currentTurnElapsedMs = currentTurnElapsedMs + delta)
        return when (withElapsed.effectiveSystemFor(side)) {
            ClockSystemType.UNLIMITED -> withElapsed.copy(lastTickAtMs = nowMs)
            ClockSystemType.FISCHER, ClockSystemType.MOVE_TIME -> withElapsed.tickStandard(side, delta, nowMs)
            ClockSystemType.SIMPLE_DELAY -> withElapsed.tickSimpleDelay(side, delta, nowMs)
            ClockSystemType.BRONSTEIN -> withElapsed.tickBronstein(side, delta, nowMs)
            ClockSystemType.BYO_YOMI -> withElapsed.tickByoYomi(side, delta, nowMs)
            ClockSystemType.HOURGLASS -> withElapsed.tickHourglass(side, delta, nowMs)
        }
    }

    fun tapSide(side: ClockSide, nowMs: Long): ProLedClockState {
        return when (phase) {
            ClockPhase.READY -> copy(
                activeSide = side.other(),
                phase = ClockPhase.RUNNING,
                lastTickAtMs = nowMs
            )
            ClockPhase.RUNNING -> {
                val turnSide = activeSide ?: return this
                if (turnSide != side && !settings.allowClicksEverywhere) return this
                val afterTick = tick(nowMs)
                if (afterTick.phase == ClockPhase.FLAGGED) return afterTick
                afterTick.completeTurn(turnSide, nowMs)
            }
            ClockPhase.PAUSED, ClockPhase.FLAGGED -> this
        }
    }

    fun togglePause(nowMs: Long): ProLedClockState = when (phase) {
        ClockPhase.RUNNING -> tick(nowMs).let { after ->
            if (after.phase == ClockPhase.FLAGGED) after else after.copy(
                phase = ClockPhase.PAUSED,
                lastTickAtMs = null,
                arbiterPaused = false
            )
        }
        ClockPhase.PAUSED -> if (arbiterPaused) this else copy(
            phase = ClockPhase.RUNNING,
            lastTickAtMs = nowMs
        )
        ClockPhase.READY, ClockPhase.FLAGGED -> this
    }

    fun toggleArbiterPause(nowMs: Long): ProLedClockState = when {
        phase == ClockPhase.FLAGGED || phase == ClockPhase.READY -> this
        arbiterPaused -> copy(
            phase = ClockPhase.RUNNING,
            lastTickAtMs = nowMs,
            arbiterPaused = false
        )
        phase == ClockPhase.RUNNING -> tick(nowMs).let { after ->
            if (after.phase == ClockPhase.FLAGGED) after else after.copy(
                phase = ClockPhase.PAUSED,
                lastTickAtMs = null,
                arbiterPaused = true,
                arbiterPauseCount = arbiterPauseCount + 1
            )
        }
        phase == ClockPhase.PAUSED -> copy(
            arbiterPaused = true,
            arbiterPauseCount = arbiterPauseCount + 1
        )
        else -> this
    }

    fun pauseOnLifecycle(nowMs: Long): ProLedClockState =
        if (phase == ClockPhase.RUNNING) togglePause(nowMs) else this

    /**
     * Ajuste arbitral de tiempo (`±1 s`, `±10 s`, `±30 s`, `±1 min`, `±2 min`).
     * Permitido exclusivamente en `PAUSED` o `READY` (bloqueado en `RUNNING` y `FLAGGED`).
     */
    fun adjustTime(side: ClockSide, deltaMs: Long): ProLedClockState {
        if (!canAdjustArbitral || settings.system == ClockSystemType.UNLIMITED || deltaMs == 0L) return this
        val current = remainingMs(side)
        val next = (current + deltaMs).coerceIn(MIN_ARBITRAL_MS, ClockSideConfig.MAX_BASE_MS)
        val snap = captureSnapshot()
        return if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = next, lastArbiterSnapshot = snap)
        } else {
            copy(blackRemainingMs = next, lastArbiterSnapshot = snap)
        }
    }

    /**
     * Establece un tiempo exacto (`H:MM:SS` / `MM:SS`) en `PAUSED` o `READY`.
     */
    fun setExactTime(side: ClockSide, newMs: Long): ProLedClockState {
        if (!canAdjustArbitral || settings.system == ClockSystemType.UNLIMITED) return this
        val next = newMs.coerceIn(MIN_ARBITRAL_MS, ClockSideConfig.MAX_BASE_MS)
        val snap = captureSnapshot()
        return if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = next, lastArbiterSnapshot = snap)
        } else {
            copy(blackRemainingMs = next, lastArbiterSnapshot = snap)
        }
    }

    /**
     * Ajusta manualmente el contador de jugadas en `PAUSED` o `READY`.
     */
    fun adjustMoves(side: ClockSide, delta: Int): ProLedClockState {
        if (!canAdjustArbitral || delta == 0) return this
        val snap = captureSnapshot()
        return if (side == ClockSide.WHITE) {
            copy(whiteMoves = (whiteMoves + delta).coerceAtLeast(0), lastArbiterSnapshot = snap)
        } else {
            copy(blackMoves = (blackMoves + delta).coerceAtLeast(0), lastArbiterSnapshot = snap)
        }
    }

    /**
     * Ajusta los períodos Byo-yomi restantes en `PAUSED` o `READY`.
     */
    fun adjustByoYomiPeriods(side: ClockSide, delta: Int): ProLedClockState {
        if (!canAdjustArbitral || settings.system != ClockSystemType.BYO_YOMI || delta == 0) return this
        val snap = captureSnapshot()
        return if (side == ClockSide.WHITE) {
            copy(whitePeriodsLeft = (whitePeriodsLeft + delta).coerceIn(1, 9), lastArbiterSnapshot = snap)
        } else {
            copy(blackPeriodsLeft = (blackPeriodsLeft + delta).coerceIn(1, 9), lastArbiterSnapshot = snap)
        }
    }

    /**
     * Penaliza una jugada ilegal del bando [offender]: suma [bonusMs] (`+2 min` estándar o
     * `+1 min` blitz) al **rival** e incrementa el contador de ilegales del infractor sin cerrar
     * la partida automáticamente (el árbitro decide al llegar a `2/2`).
     */
    fun applyIllegalMovePenalty(
        offender: ClockSide,
        bonusMs: Long = ILLEGAL_STANDARD_BONUS_MS
    ): ProLedClockState {
        if (!canAdjustArbitral) return this
        val safeBonus = bonusMs.coerceAtLeast(0L)
        val snap = captureSnapshot()
        val applyBonus = settings.system != ClockSystemType.UNLIMITED
        return if (offender == ClockSide.WHITE) {
            copy(
                whiteIllegalMoves = whiteIllegalMoves + 1,
                blackRemainingMs = if (applyBonus) {
                    (blackRemainingMs + safeBonus).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
                } else {
                    blackRemainingMs
                },
                lastArbiterSnapshot = snap
            )
        } else {
            copy(
                blackIllegalMoves = blackIllegalMoves + 1,
                whiteRemainingMs = if (applyBonus) {
                    (whiteRemainingMs + safeBonus).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
                } else {
                    whiteRemainingMs
                },
                lastArbiterSnapshot = snap
            )
        }
    }

    /**
     * Genera un snapshot persistible de la partida en curso (`AUT-102`).
     */
    fun toSavedSnapshot(): ProLedClockSavedGameSnapshot = ProLedClockSavedGameSnapshot(
        whiteRemainingMs = whiteRemainingMs,
        blackRemainingMs = blackRemainingMs,
        whiteDelayRemainingMs = whiteDelayRemainingMs,
        blackDelayRemainingMs = blackDelayRemainingMs,
        whiteBronsteinUsedMs = whiteBronsteinUsedMs,
        blackBronsteinUsedMs = blackBronsteinUsedMs,
        whiteMoves = whiteMoves,
        blackMoves = blackMoves,
        whiteIllegalMoves = whiteIllegalMoves,
        blackIllegalMoves = blackIllegalMoves,
        whitePeriodsLeft = whitePeriodsLeft,
        blackPeriodsLeft = blackPeriodsLeft,
        whiteInByoYomi = whiteInByoYomi,
        blackInByoYomi = blackInByoYomi,
        activeSideName = activeSide?.name,
        phaseName = phase.name,
        flaggedSideName = flaggedSide?.name,
        arbiterPaused = arbiterPaused,
        whiteStageIndex = whiteStageIndex,
        blackStageIndex = blackStageIndex,
        moveDurationsWhiteMs = moveDurationsWhiteMs.takeLast(MAX_MOVE_DURATION_ENTRIES),
        moveDurationsBlackMs = moveDurationsBlackMs.takeLast(MAX_MOVE_DURATION_ENTRIES)
    )

    /**
     * Revierte el último ajuste arbitral (`adjustTime`, `setExactTime`, `adjustMoves`,
     * `adjustByoYomiPeriods` o `applyIllegalMovePenalty`).
     */
    fun undoLastArbiterEdit(): ProLedClockState {
        val snap = lastArbiterSnapshot ?: return this
        return copy(
            whiteRemainingMs = snap.whiteRemainingMs,
            blackRemainingMs = snap.blackRemainingMs,
            whiteDelayRemainingMs = snap.whiteDelayRemainingMs,
            blackDelayRemainingMs = snap.blackDelayRemainingMs,
            whiteMoves = snap.whiteMoves,
            blackMoves = snap.blackMoves,
            whiteIllegalMoves = snap.whiteIllegalMoves,
            blackIllegalMoves = snap.blackIllegalMoves,
            whitePeriodsLeft = snap.whitePeriodsLeft,
            blackPeriodsLeft = snap.blackPeriodsLeft,
            whiteInByoYomi = snap.whiteInByoYomi,
            blackInByoYomi = snap.blackInByoYomi,
            lastArbiterSnapshot = null
        )
    }

    fun reset(): ProLedClockState = fromSettings(settings)

    fun swapSides(): ProLedClockState =
        copy(settings = settings.copy(sidesSwapped = !settings.sidesSwapped))

    fun selectSystem(system: ClockSystemType): ProLedClockState {
        val nextSettings = settings.copy(system = system)
        return fromSettings(nextSettings)
    }

    fun applyTimeControlPreset(preset: TimeControlPreset): ProLedClockState {
        if (preset.isUnlimited) {
            return fromSettings(settings.copy(system = ClockSystemType.UNLIMITED))
        }
        val nextSystem = if (settings.system == ClockSystemType.UNLIMITED) {
            ClockSystemType.FISCHER
        } else {
            settings.system
        }
        val nextCfg = ClockSideConfig(
            baseMs = preset.baseMs,
            incrementOrDelayMs = preset.incrementMs,
            byoYomiPeriodMs = settings.whiteConfig.safeByoYomiPeriodMs,
            byoYomiPeriods = settings.whiteConfig.safeByoYomiPeriods
        )
        return fromSettings(
            settings.copy(
                system = nextSystem,
                asymmetric = false,
                whiteConfig = nextCfg,
                blackConfig = nextCfg
            )
        )
    }

    fun updateSideConfig(side: ClockSide, transform: (ClockSideConfig) -> ClockSideConfig): ProLedClockState {
        val nextSettings = if (!settings.asymmetric) {
            val updated = transform(settings.whiteConfig)
            settings.copy(whiteConfig = updated, blackConfig = updated)
        } else if (side == ClockSide.WHITE) {
            settings.copy(whiteConfig = transform(settings.whiteConfig))
        } else {
            settings.copy(blackConfig = transform(settings.blackConfig))
        }
        return fromSettings(nextSettings)
    }

    fun updateSettings(
        resetTimes: Boolean = false,
        transform: (ProLedClockSettings) -> ProLedClockSettings
    ): ProLedClockState {
        val next = transform(settings)
        return if (resetTimes) fromSettings(next) else copy(settings = next)
    }

    fun currentTimeControlPreset(): TimeControlPreset =
        if (settings.system == ClockSystemType.UNLIMITED) {
            TimeControlPreset.UNLIMITED
        } else {
            val cfg = settings.whiteConfig
            TimeControlPreset(
                baseMinutes = cfg.baseMinutes.coerceIn(TimeControlPreset.MIN_MINUTES, TimeControlPreset.MAX_MINUTES),
                incrementSeconds = cfg.incrementOrDelaySeconds.coerceIn(TimeControlPreset.MIN_INCREMENT, TimeControlPreset.MAX_INCREMENT),
                isUnlimited = false
            )
        }

    /**
     * Proyección hacia `ChessClockState` para mantener 100 % sincronizados
     * `OtbMiniClockStrip` y `sharedOtbClock` sin tocar `core-chess`.
     */
    fun toChessClockState(previous: ChessClockState = ChessClockState()): ChessClockState {
        val wCfg = settings.configFor(ClockSide.WHITE)
        val label = if (settings.system == ClockSystemType.UNLIMITED) "∞" else wCfg.presetLabel()
        val preset = ClockPreset(
            id = label,
            label = label,
            baseMs = wCfg.safeBaseMs.coerceAtLeast(if (settings.system == ClockSystemType.UNLIMITED) 0L else 60_000L),
            incrementMs = if (settings.system == ClockSystemType.FISCHER) wCfg.safeIncrementOrDelayMs else 0L
        )
        val mappedSystem = when (settings.system) {
            ClockSystemType.FISCHER -> if (wCfg.safeIncrementOrDelayMs > 0L) ClockTimeSystem.FISCHER else ClockTimeSystem.SUDDEN_DEATH
            else -> ClockTimeSystem.SUDDEN_DEATH
        }
        return previous.copy(
            preset = preset,
            settings = previous.settings.copy(
                timeSystem = mappedSystem,
                soundsEnabled = settings.soundsEnabled,
                vibratorEnabled = settings.vibrationLevel != ClockVibrationLevel.OFF,
                verticalDisplay = settings.verticalDisplay,
                allowClicksEverywhere = settings.allowClicksEverywhere
            ),
            whiteRemainingMs = whiteRemainingMs,
            blackRemainingMs = blackRemainingMs,
            activeSide = activeSide,
            phase = phase,
            whiteMoves = whiteMoves,
            blackMoves = blackMoves,
            flaggedSide = flaggedSide,
            lastTickAtMs = lastTickAtMs,
            muted = !settings.soundsEnabled && settings.vibrationLevel == ClockVibrationLevel.OFF,
            arbiterPaused = arbiterPaused,
            arbiterPauseCount = arbiterPauseCount
        )
    }

    private fun completeTurn(turnSide: ClockSide, nowMs: Long): ProLedClockState {
        val cfg = settings.configFor(turnSide)
        val stageList = settings.safeStages
        val curStageIdx = stageIndexFor(turnSide)
        val curStage = activeStageFor(turnSide)
        val curSys = curStage?.systemType ?: settings.system
        val moveNumberCompleted = movesFor(turnSide) + 1
        val recordedDuration = currentTurnElapsedMs.coerceAtLeast(0L)

        // Incremento desde jugada X (en etapa actual o configuración simple)
        val incFromMove = curStage?.safeIncrementFromMove ?: cfg.safeIncrementFromMove
        val incMs = curStage?.safeIncrementMs ?: cfg.safeIncrementOrDelayMs
        val eligibleForIncrement = moveNumberCompleted >= incFromMove

        // Transición automática multi-etapa FIDE (hasta 3 etapas)
        val shouldAdvanceStage = curStage != null &&
            curStage.movesRequired != null &&
            moveNumberCompleted >= curStage.movesRequired &&
            curStageIdx + 1 < stageList.size
        val nextStageIdx = if (shouldAdvanceStage) curStageIdx + 1 else curStageIdx
        val stageBonusBaseMs = if (shouldAdvanceStage) stageList[nextStageIdx].safeBaseMs else 0L

        val nextSide = turnSide.other()
        val nextCfg = settings.configFor(nextSide)
        val nextStage = activeStageFor(nextSide)
        val nextSys = nextStage?.systemType ?: settings.system
        val nextDelay = if (nextSys == ClockSystemType.SIMPLE_DELAY) {
            nextStage?.safeDelayMs ?: nextCfg.safeIncrementOrDelayMs
        } else {
            0L
        }

        return when (turnSide) {
            ClockSide.WHITE -> {
                val baseAfterMove = when (curSys) {
                    ClockSystemType.FISCHER -> whiteRemainingMs + if (eligibleForIncrement) incMs else 0L
                    ClockSystemType.BRONSTEIN -> whiteRemainingMs + minOf(whiteBronsteinUsedMs, curStage?.safeDelayMs ?: cfg.safeIncrementOrDelayMs)
                    ClockSystemType.BYO_YOMI -> if (whiteInByoYomi && whitePeriodsLeft > 0) cfg.safeByoYomiPeriodMs else whiteRemainingMs
                    ClockSystemType.MOVE_TIME -> cfg.safeMoveTimeMs
                    ClockSystemType.SIMPLE_DELAY, ClockSystemType.HOURGLASS, ClockSystemType.UNLIMITED -> whiteRemainingMs
                }
                copy(
                    whiteRemainingMs = baseAfterMove + stageBonusBaseMs,
                    whiteStageIndex = nextStageIdx,
                    whiteDelayRemainingMs = 0L,
                    blackDelayRemainingMs = nextDelay,
                    whiteBronsteinUsedMs = 0L,
                    whiteMoves = moveNumberCompleted,
                    moveDurationsWhiteMs = (moveDurationsWhiteMs + recordedDuration).takeLast(MAX_MOVE_DURATION_ENTRIES),
                    currentTurnElapsedMs = 0L,
                    activeSide = nextSide,
                    lastTickAtMs = nowMs
                )
            }
            ClockSide.BLACK -> {
                val baseAfterMove = when (curSys) {
                    ClockSystemType.FISCHER -> blackRemainingMs + if (eligibleForIncrement) incMs else 0L
                    ClockSystemType.BRONSTEIN -> blackRemainingMs + minOf(blackBronsteinUsedMs, curStage?.safeDelayMs ?: cfg.safeIncrementOrDelayMs)
                    ClockSystemType.BYO_YOMI -> if (blackInByoYomi && blackPeriodsLeft > 0) cfg.safeByoYomiPeriodMs else blackRemainingMs
                    ClockSystemType.MOVE_TIME -> cfg.safeMoveTimeMs
                    ClockSystemType.SIMPLE_DELAY, ClockSystemType.HOURGLASS, ClockSystemType.UNLIMITED -> blackRemainingMs
                }
                copy(
                    blackRemainingMs = baseAfterMove + stageBonusBaseMs,
                    blackStageIndex = nextStageIdx,
                    blackDelayRemainingMs = 0L,
                    whiteDelayRemainingMs = nextDelay,
                    blackBronsteinUsedMs = 0L,
                    blackMoves = moveNumberCompleted,
                    moveDurationsBlackMs = (moveDurationsBlackMs + recordedDuration).takeLast(MAX_MOVE_DURATION_ENTRIES),
                    currentTurnElapsedMs = 0L,
                    activeSide = nextSide,
                    lastTickAtMs = nowMs
                )
            }
        }
    }

    private fun tickStandard(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val next = (remainingMs(side) - delta).coerceAtLeast(0L)
        val updated = if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = next, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = next, lastTickAtMs = nowMs)
        }
        return if (next == 0L) {
            updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null)
        } else {
            updated
        }
    }

    private fun tickSimpleDelay(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val delayLeft = delayRemainingMs(side)
        val consumedDelay = minOf(delayLeft, delta)
        val newDelay = delayLeft - consumedDelay
        val overflow = delta - consumedDelay
        val nextBase = (remainingMs(side) - overflow).coerceAtLeast(0L)
        val updated = if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = nextBase, whiteDelayRemainingMs = newDelay, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = nextBase, blackDelayRemainingMs = newDelay, lastTickAtMs = nowMs)
        }
        return if (nextBase == 0L) {
            updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null)
        } else {
            updated
        }
    }

    private fun tickBronstein(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val cap = settings.configFor(side).safeIncrementOrDelayMs
        val currentBase = remainingMs(side)
        val actual = minOf(delta, currentBase)
        val nextBase = currentBase - actual
        return if (side == ClockSide.WHITE) {
            val nextUsed = (whiteBronsteinUsedMs + actual).coerceAtMost(cap)
            val updated = copy(whiteRemainingMs = nextBase, whiteBronsteinUsedMs = nextUsed, lastTickAtMs = nowMs)
            if (nextBase == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null) else updated
        } else {
            val nextUsed = (blackBronsteinUsedMs + actual).coerceAtMost(cap)
            val updated = copy(blackRemainingMs = nextBase, blackBronsteinUsedMs = nextUsed, lastTickAtMs = nowMs)
            if (nextBase == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = side, lastTickAtMs = null) else updated
        }
    }

    private fun tickByoYomi(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val cfg = settings.configFor(side)
        val periodMs = cfg.safeByoYomiPeriodMs
        var rem = remainingMs(side) - delta
        var periods = periodsLeft(side)
        var inByo = isInByoYomi(side)

        if (rem > 0L) {
            return if (side == ClockSide.WHITE) {
                copy(whiteRemainingMs = rem, lastTickAtMs = nowMs)
            } else {
                copy(blackRemainingMs = rem, lastTickAtMs = nowMs)
            }
        }

        // Al agotar tiempo principal entra al primer período; luego consume períodos hasta bandera.
        while (rem <= 0L) {
            if (!inByo) {
                inByo = true
                rem += periodMs
            } else {
                periods -= 1
                if (periods <= 0) {
                    return if (side == ClockSide.WHITE) {
                        copy(
                            whiteRemainingMs = 0L,
                            whitePeriodsLeft = 0,
                            whiteInByoYomi = true,
                            phase = ClockPhase.FLAGGED,
                            flaggedSide = ClockSide.WHITE,
                            lastTickAtMs = null
                        )
                    } else {
                        copy(
                            blackRemainingMs = 0L,
                            blackPeriodsLeft = 0,
                            blackInByoYomi = true,
                            phase = ClockPhase.FLAGGED,
                            flaggedSide = ClockSide.BLACK,
                            lastTickAtMs = null
                        )
                    }
                }
                rem += periodMs
            }
        }

        return if (side == ClockSide.WHITE) {
            copy(whiteRemainingMs = rem, whitePeriodsLeft = periods, whiteInByoYomi = inByo, lastTickAtMs = nowMs)
        } else {
            copy(blackRemainingMs = rem, blackPeriodsLeft = periods, blackInByoYomi = inByo, lastTickAtMs = nowMs)
        }
    }

    private fun tickHourglass(side: ClockSide, delta: Long, nowMs: Long): ProLedClockState {
        val actual = minOf(delta, remainingMs(side))
        return if (side == ClockSide.WHITE) {
            val nextW = whiteRemainingMs - actual
            val nextB = (blackRemainingMs + actual).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
            val updated = copy(whiteRemainingMs = nextW, blackRemainingMs = nextB, lastTickAtMs = nowMs)
            if (nextW == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.WHITE, lastTickAtMs = null) else updated
        } else {
            val nextB = blackRemainingMs - actual
            val nextW = (whiteRemainingMs + actual).coerceAtMost(ClockSideConfig.MAX_BASE_MS * 2L)
            val updated = copy(whiteRemainingMs = nextW, blackRemainingMs = nextB, lastTickAtMs = nowMs)
            if (nextB == 0L) updated.copy(phase = ClockPhase.FLAGGED, flaggedSide = ClockSide.BLACK, lastTickAtMs = null) else updated
        }
    }

    companion object {
        const val LOW_TIME_MS: Long = 20_000L
        const val CRITICAL_TIME_MS: Long = 10_000L
        const val ILLEGAL_STANDARD_BONUS_MS: Long = 120_000L
        const val ILLEGAL_BLITZ_BONUS_MS: Long = 60_000L
        const val MAX_LEGAL_WARNINGS: Int = 2
        const val MAX_MOVE_DURATION_ENTRIES: Int = 300
        private const val MIN_ARBITRAL_MS: Long = 1_000L

        private fun initialDelayFor(settings: ProLedClockSettings, side: ClockSide): Long {
            val st = settings.safeStages.firstOrNull()
            val sys = st?.systemType ?: settings.system
            return if (sys == ClockSystemType.SIMPLE_DELAY) {
                st?.safeDelayMs ?: settings.configFor(side).safeIncrementOrDelayMs
            } else {
                0L
            }
        }

        fun fromSettings(settings: ProLedClockSettings): ProLedClockState {
            val wCfg = settings.configFor(ClockSide.WHITE)
            val bCfg = settings.configFor(ClockSide.BLACK)
            val firstStage = settings.safeStages.firstOrNull()
            val wStart = when {
                firstStage != null -> firstStage.safeBaseMs
                settings.system == ClockSystemType.MOVE_TIME -> wCfg.safeMoveTimeMs
                settings.system == ClockSystemType.BYO_YOMI && wCfg.safeBaseMs == 0L -> wCfg.safeByoYomiPeriodMs
                else -> wCfg.safeBaseMs
            }
            val bStart = when {
                firstStage != null -> firstStage.safeBaseMs
                settings.system == ClockSystemType.MOVE_TIME -> bCfg.safeMoveTimeMs
                settings.system == ClockSystemType.BYO_YOMI && bCfg.safeBaseMs == 0L -> bCfg.safeByoYomiPeriodMs
                else -> bCfg.safeBaseMs
            }
            return ProLedClockState(
                settings = settings,
                whiteRemainingMs = wStart,
                blackRemainingMs = bStart,
                whiteDelayRemainingMs = initialDelayFor(settings, ClockSide.WHITE),
                blackDelayRemainingMs = initialDelayFor(settings, ClockSide.BLACK),
                whitePeriodsLeft = wCfg.safeByoYomiPeriods,
                blackPeriodsLeft = bCfg.safeByoYomiPeriods
            )
        }

        fun fromChessClockState(
            clock: ChessClockState,
            visualSettings: ProLedClockSettings = ProLedClockSettings()
        ): ProLedClockState {
            val baseCfg = ClockSideConfig(
                baseMs = clock.preset.baseMs,
                incrementOrDelayMs = clock.effectiveIncrementMs,
                byoYomiPeriodMs = visualSettings.whiteConfig.safeByoYomiPeriodMs,
                byoYomiPeriods = visualSettings.whiteConfig.safeByoYomiPeriods
            )
            val merged = visualSettings.copy(
                system = if (clock.preset.baseMs == 0L && clock.effectiveIncrementMs == 0L) ClockSystemType.UNLIMITED else ClockSystemType.FISCHER,
                asymmetric = false,
                whiteConfig = baseCfg,
                blackConfig = baseCfg,
                soundsEnabled = clock.settings.soundsEnabled && !clock.muted,
                vibrationLevel = if (clock.settings.vibratorEnabled && !clock.muted) {
                    if (visualSettings.vibrationLevel == ClockVibrationLevel.OFF) ClockVibrationLevel.STRONG else visualSettings.vibrationLevel
                } else {
                    ClockVibrationLevel.OFF
                },
                verticalDisplay = clock.settings.verticalDisplay,
                allowClicksEverywhere = clock.settings.allowClicksEverywhere
            )
            return ProLedClockState(
                settings = merged,
                whiteRemainingMs = clock.whiteRemainingMs,
                blackRemainingMs = clock.blackRemainingMs,
                activeSide = clock.activeSide,
                phase = clock.phase,
                whiteMoves = clock.whiteMoves,
                blackMoves = clock.blackMoves,
                flaggedSide = clock.flaggedSide,
                lastTickAtMs = clock.lastTickAtMs,
                arbiterPaused = clock.arbiterPaused,
                arbiterPauseCount = clock.arbiterPauseCount
            )
        }

        /**
         * Restaura un snapshot guardado siempre en `PAUSED` (si estaba corriendo o pausado) para
         * evitar perder un reloj de torneo en curso cuando Android cierra la app (`AUT-102`).
         */
        fun restoreFromSnapshot(
            settings: ProLedClockSettings,
            snapshot: ProLedClockSavedGameSnapshot?
        ): ProLedClockState {
            if (snapshot == null || !snapshot.hasActiveProgress) return fromSettings(settings)
            val savedPhase = runCatching { ClockPhase.valueOf(snapshot.phaseName) }.getOrDefault(ClockPhase.PAUSED)
            val restoredPhase = when (savedPhase) {
                ClockPhase.RUNNING, ClockPhase.PAUSED -> ClockPhase.PAUSED
                ClockPhase.FLAGGED -> ClockPhase.FLAGGED
                ClockPhase.READY -> ClockPhase.READY
            }
            val activeSide = snapshot.activeSideName?.let { name ->
                ClockSide.entries.firstOrNull { it.name == name }
            }
            val flaggedSide = snapshot.flaggedSideName?.let { name ->
                ClockSide.entries.firstOrNull { it.name == name }
            }
            return ProLedClockState(
                settings = settings,
                whiteRemainingMs = snapshot.whiteRemainingMs.coerceIn(0L, ClockSideConfig.MAX_BASE_MS * 2L),
                blackRemainingMs = snapshot.blackRemainingMs.coerceIn(0L, ClockSideConfig.MAX_BASE_MS * 2L),
                whiteDelayRemainingMs = snapshot.whiteDelayRemainingMs.coerceAtLeast(0L),
                blackDelayRemainingMs = snapshot.blackDelayRemainingMs.coerceAtLeast(0L),
                whiteBronsteinUsedMs = snapshot.whiteBronsteinUsedMs.coerceAtLeast(0L),
                blackBronsteinUsedMs = snapshot.blackBronsteinUsedMs.coerceAtLeast(0L),
                whiteMoves = snapshot.whiteMoves.coerceAtLeast(0),
                blackMoves = snapshot.blackMoves.coerceAtLeast(0),
                whiteIllegalMoves = snapshot.whiteIllegalMoves.coerceAtLeast(0),
                blackIllegalMoves = snapshot.blackIllegalMoves.coerceAtLeast(0),
                whitePeriodsLeft = snapshot.whitePeriodsLeft.coerceIn(0, 9),
                blackPeriodsLeft = snapshot.blackPeriodsLeft.coerceIn(0, 9),
                whiteInByoYomi = snapshot.whiteInByoYomi,
                blackInByoYomi = snapshot.blackInByoYomi,
                activeSide = activeSide,
                phase = restoredPhase,
                flaggedSide = if (restoredPhase == ClockPhase.FLAGGED) flaggedSide else null,
                lastTickAtMs = null,
                arbiterPaused = if (restoredPhase == ClockPhase.PAUSED) snapshot.arbiterPaused else false,
                whiteStageIndex = snapshot.whiteStageIndex.coerceAtLeast(0),
                blackStageIndex = snapshot.blackStageIndex.coerceAtLeast(0),
                moveDurationsWhiteMs = snapshot.moveDurationsWhiteMs.takeLast(MAX_MOVE_DURATION_ENTRIES),
                moveDurationsBlackMs = snapshot.moveDurationsBlackMs.takeLast(MAX_MOVE_DURATION_ENTRIES)
            )
        }

        /**
         * Formato estructurado sin saltos de layout:
         * - `< 20 s` con `showTenths == true`: `SS.d` (ej. `19.9`, `05.2`, `00.0`).
         * - `>= 1 h`: `H:MM:SS`.
         * - `>= 10 min`: `MM:SS`.
         * - `< 10 min`: `M:SS`.
         */
        fun formatClockParts(ms: Long, showTenths: Boolean): FormattedClockDisplay {
            val safe = ms.coerceAtLeast(0L)
            if (showTenths && safe < LOW_TIME_MS) {
                val totalTenths = safe / 100L
                val secs = totalTenths / 10L
                val tenths = totalTenths % 10L
                return FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%02d", secs),
                    tenthsText = tenths.toString(),
                    showsHours = false
                )
            }
            val totalSecs = if (safe == 0L) 0L else (safe + 999L) / 1000L
            val hours = totalSecs / 3_600L
            val mins = (totalSecs % 3_600L) / 60L
            val secs = totalSecs % 60L
            return if (hours > 0L) {
                FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs),
                    tenthsText = null,
                    showsHours = true
                )
            } else {
                FormattedClockDisplay(
                    mainText = String.format(Locale.US, "%d:%02d", mins, secs),
                    tenthsText = null,
                    showsHours = false
                )
            }
        }
    }
}

/**
 * Serialización JSON retrocompatible (`ignoreUnknownKeys = true`).
 */
object ProLedClockPrefsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(settings: ProLedClockSettings): String = json.encodeToString(settings)

    fun decode(raw: String?): ProLedClockSettings =
        if (raw.isNullOrBlank()) {
            ProLedClockSettings()
        } else {
            runCatching { json.decodeFromString<ProLedClockSettings>(raw) }
                .getOrDefault(ProLedClockSettings())
        }

    fun encodeSnapshot(snapshot: ProLedClockSavedGameSnapshot): String = json.encodeToString(snapshot)

    fun decodeSnapshot(raw: String?): ProLedClockSavedGameSnapshot? =
        if (raw.isNullOrBlank()) {
            null
        } else {
            runCatching { json.decodeFromString<ProLedClockSavedGameSnapshot>(raw) }.getOrNull()
        }
}
