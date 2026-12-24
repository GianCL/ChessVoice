package com.chessvoice.core.data

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Estado de calibración del cuadrilátero del tablero físico (`AUT-20-AUTO-BOARD-LAB`).
 */
enum class OtbBoardCalibrationState(val displayLabel: String) {
    SEARCHING("SEARCHING"),
    AUTO_LOCKED("AUTO_LOCKED"),
    MANUAL_OVERRIDE("MANUAL_OVERRIDE")
}

/**
 * Estado visible de voz de Reina sincronizado con el enfriamiento de `1200 ms`.
 */
enum class OtbVoiceUiState(val displayLabel: String) {
    SILENCE("SILENCIO"),
    READY("LISTA"),
    COOLDOWN("COOLDOWN")
}

/**
 * Parámetros de estabilidad para detección automática de tablero (`BoardQuad`) en memoria.
 */
data class OtbAutoBoardConfig(
    val requiredStableFrames: Int = 4,
    val stabilityDriftThresholdNorm: Float = 0.035f,
    val lockedDriftResetThresholdNorm: Float = 0.065f,
    val maxOcclusionFramesBeforeReset: Int = 4,
    val minContrastStdDev: Float = 14f,
    val minQuadSizeNorm: Float = 0.35f,
    val maxQuadSizeNorm: Float = 0.94f
)

data class OtbAutoBoardSnapshot(
    val state: OtbBoardCalibrationState,
    val quad: BoardQuad?,
    val stableCount: Int,
    val autoBoardLocks: Long,
    val autoBoardResets: Long,
    val confidence: Float,
    val detail: String
)

/**
 * Detector automático ligero de `BoardQuad` en memoria sobre el plano Y reducido (`<= 320×240`).
 * - Exige `requiredStableFrames` consistentes antes de pasar a `AUTO_LOCKED` (evita vibración).
 * - Si la deriva supera `lockedDriftResetThresholdNorm` o hay oclusión prolongada, vuelve a `SEARCHING`
 *   sin modificar nunca el PGN en curso.
 * - Soporta `MANUAL_OVERRIDE` inmediato al arrastrar esquinas con el dedo.
 */
class OtbAutoBoardDetector(
    val config: OtbAutoBoardConfig = OtbAutoBoardConfig()
) {
    var autoEnabled: Boolean = true
        private set

    var state: OtbBoardCalibrationState = OtbBoardCalibrationState.SEARCHING
        private set

    var lockedQuad: BoardQuad? = null
        private set

    var autoBoardLocks: Long = 0L
        private set

    var autoBoardResets: Long = 0L
        private set

    private var pendingQuad: BoardQuad? = null
    private var stableStreak: Int = 0
    private var driftStreak: Int = 0
    private var occlusionStreak: Int = 0
    private var missedStreak: Int = 0

    fun setAutoEnabled(enabled: Boolean, fallbackQuad: BoardQuad? = null): OtbAutoBoardSnapshot {
        autoEnabled = enabled
        return if (enabled) {
            if (state == OtbBoardCalibrationState.MANUAL_OVERRIDE) {
                resetForAutoSearch("Auto-tablero activado; buscando encuadre.")
            } else {
                snapshot(confidence = 0f, detail = "Buscando tablero automáticamente…")
            }
        } else {
            val chosen = fallbackQuad ?: lockedQuad
            state = OtbBoardCalibrationState.MANUAL_OVERRIDE
            lockedQuad = chosen
            pendingQuad = null
            stableStreak = 0
            driftStreak = 0
            occlusionStreak = 0
            missedStreak = 0
            snapshot(confidence = if (chosen != null) 1f else 0f, detail = "Respaldo manual activo.")
        }
    }

    fun setManualOverride(quad: BoardQuad): OtbAutoBoardSnapshot {
        state = OtbBoardCalibrationState.MANUAL_OVERRIDE
        lockedQuad = quad
        pendingQuad = null
        stableStreak = 0
        driftStreak = 0
        occlusionStreak = 0
        missedStreak = 0
        return snapshot(confidence = 1f, detail = "Esquinas ajustadas manualmente.")
    }

    fun resetForAutoSearch(reason: String = "Re-buscando tablero…"): OtbAutoBoardSnapshot {
        if (state == OtbBoardCalibrationState.AUTO_LOCKED || state == OtbBoardCalibrationState.MANUAL_OVERRIDE) {
            autoBoardResets++
        }
        state = OtbBoardCalibrationState.SEARCHING
        lockedQuad = null
        pendingQuad = null
        stableStreak = 0
        driftStreak = 0
        occlusionStreak = 0
        missedStreak = 0
        return snapshot(confidence = 0f, detail = reason)
    }

    fun updateFromCandidate(
        candidate: BoardQuad?,
        confidence: Float,
        handOccluded: Boolean
    ): OtbAutoBoardSnapshot {
        if (!autoEnabled || state == OtbBoardCalibrationState.MANUAL_OVERRIDE) {
            return snapshot(confidence = if (lockedQuad != null) 1f else 0f, detail = "Ajuste manual activo.")
        }

        if (handOccluded) {
            occlusionStreak++
            stableStreak = 0
            pendingQuad = null
            if (state == OtbBoardCalibrationState.AUTO_LOCKED &&
                occlusionStreak >= config.maxOcclusionFramesBeforeReset
            ) {
                return resetForAutoSearch("Oclusión prolongada; re-buscando tablero sin borrar PGN.")
            }
            return snapshot(confidence = 0f, detail = "Mano detectada; manteniendo último encuadre.")
        }
        occlusionStreak = 0

        if (candidate == null || !candidate.isValidQuad(minArea = 0.04f) || confidence < 0.55f) {
            missedStreak++
            stableStreak = 0
            pendingQuad = null
            if (state == OtbBoardCalibrationState.AUTO_LOCKED &&
                missedStreak >= config.maxOcclusionFramesBeforeReset
            ) {
                return resetForAutoSearch("Encuadre perdido; re-buscando tablero sin borrar PGN.")
            }
            return snapshot(confidence = confidence, detail = "Buscando bordes claros del tablero…")
        }
        missedStreak = 0

        val currentLock = lockedQuad
        if (state == OtbBoardCalibrationState.AUTO_LOCKED && currentLock != null) {
            val drift = currentLock.maxCornerDriftFrom(candidate)
            if (drift <= config.lockedDriftResetThresholdNorm) {
                driftStreak = 0
                return snapshot(confidence = confidence, detail = "Tablero bloqueado automáticamente.")
            }
            driftStreak++
            if (driftStreak >= 2) {
                // La deriva superó el umbral en 2 frames seguidos: re-búsqueda controlada preservando PGN.
                resetForAutoSearch("Deriva detectada; re-buscando encuadre.")
                pendingQuad = candidate
                stableStreak = 1
                return snapshot(confidence = confidence, detail = "Re-alineando tablero (1/${config.requiredStableFrames})…")
            }
            return snapshot(confidence = confidence, detail = "Verificando posible movimiento de cámara…")
        }

        // Estado SEARCHING: acumular frames consistentes antes de bloquear
        val pending = pendingQuad
        if (pending == null || pending.maxCornerDriftFrom(candidate) > config.stabilityDriftThresholdNorm) {
            pendingQuad = candidate
            stableStreak = 1
            return snapshot(
                confidence = confidence,
                detail = "Alineando tablero (1/${config.requiredStableFrames})…"
            )
        }

        val smoothed = blendQuad(pending, candidate, weightNew = 0.35f)
        pendingQuad = smoothed
        stableStreak++
        if (stableStreak >= config.requiredStableFrames) {
            state = OtbBoardCalibrationState.AUTO_LOCKED
            lockedQuad = smoothed
            pendingQuad = null
            driftStreak = 0
            autoBoardLocks++
            return snapshot(
                confidence = confidence,
                detail = "Tablero bloqueado (AUTO_LOCKED)."
            )
        }
        return snapshot(
            confidence = confidence,
            detail = "Estabilizando encuadre ($stableStreak/${config.requiredStableFrames})…"
        )
    }

    /**
     * Estima un cuadrilátero normalizado (`0f..1f`) desde el plano Y en memoria (`width × height`)
     * buscando la región rectangular de mayor densidad de bordes horizontales y verticales.
     */
    fun detectNormalizedQuadFromLuma(
        luma: ByteArray,
        width: Int,
        height: Int
    ): Pair<BoardQuad?, Float> {
        if (width < 16 || height < 16 || luma.size < width * height) {
            return null to 0f
        }

        val cols = width.coerceAtMost(40)
        val rows = height.coerceAtMost(30)
        val stepX = width.toFloat() / cols
        val stepY = height.toFloat() / rows

        // 1. Contraste global para descartar superficies planas o cuarto a oscuras
        var sum = 0.0
        var sqSum = 0.0
        var count = 0
        for (gy in 0 until rows) {
            val y = (gy * stepY).toInt().coerceIn(0, height - 1)
            val rowOff = y * width
            for (gx in 0 until cols) {
                val x = (gx * stepX).toInt().coerceIn(0, width - 1)
                val v = (luma[rowOff + x].toInt() and 0xFF).toDouble()
                sum += v
                sqSum += v * v
                count++
            }
        }
        val mean = sum / count.coerceAtLeast(1)
        val stdDev = sqrt((sqSum / count.coerceAtLeast(1) - mean * mean).coerceAtLeast(0.0)).toFloat()
        if (stdDev < config.minContrastStdDev) {
            return null to 0.2f
        }

        // 2. Energía de gradiente por fila y columna (patrón de tablero / cuadrícula)
        val colEnergy = FloatArray(cols)
        val rowEnergy = FloatArray(rows)
        var maxCellGrad = 1f
        for (gy in 1 until rows - 1) {
            val y = (gy * stepY).toInt().coerceIn(1, height - 2)
            val yUp = ((gy - 1) * stepY).toInt().coerceIn(0, height - 1)
            val yDn = ((gy + 1) * stepY).toInt().coerceIn(0, height - 1)
            for (gx in 1 until cols - 1) {
                val x = (gx * stepX).toInt().coerceIn(1, width - 2)
                val xLt = ((gx - 1) * stepX).toInt().coerceIn(0, width - 1)
                val xRt = ((gx + 1) * stepX).toInt().coerceIn(0, width - 1)
                val dx = abs((luma[y * width + xRt].toInt() and 0xFF) - (luma[y * width + xLt].toInt() and 0xFF))
                val dy = abs((luma[yDn * width + x].toInt() and 0xFF) - (luma[yUp * width + x].toInt() and 0xFF))
                val grad = (dx + dy).toFloat()
                if (grad > maxCellGrad) maxCellGrad = grad
                colEnergy[gx] += grad
                rowEnergy[gy] += grad
            }
        }

        val colMax = colEnergy.maxOrNull() ?: 0f
        val rowMax = rowEnergy.maxOrNull() ?: 0f
        if (colMax < 120f || rowMax < 120f) {
            return null to 0.3f
        }

        val colThresh = colMax * 0.32f
        val rowThresh = rowMax * 0.32f
        val firstCol = colEnergy.indexOfFirst { it >= colThresh }.coerceAtLeast(1)
        val lastCol = colEnergy.indexOfLast { it >= colThresh }.coerceAtLeast(firstCol)
        val firstRow = rowEnergy.indexOfFirst { it >= rowThresh }.coerceAtLeast(1)
        val lastRow = rowEnergy.indexOfLast { it >= rowThresh }.coerceAtLeast(firstRow)

        val rawW = (lastCol - firstCol + 1).toFloat() / cols
        val rawH = (lastRow - firstRow + 1).toFloat() / rows
        if (rawW < config.minQuadSizeNorm || rawH < config.minQuadSizeNorm) {
            return null to 0.35f
        }

        val left = (firstCol.toFloat() / cols).coerceIn(0.03f, 0.45f)
        val right = ((lastCol + 1).toFloat() / cols).coerceIn(0.55f, 0.97f)
        val top = (firstRow.toFloat() / rows).coerceIn(0.04f, 0.45f)
        val bottom = ((lastRow + 1).toFloat() / rows).coerceIn(0.55f, 0.96f)
        val spanW = right - left
        val spanH = bottom - top
        if (spanW > config.maxQuadSizeNorm && spanH > config.maxQuadSizeNorm) {
            // Demasiado abierto: aplicar margen conservador del encuadre
            return BoardQuad(
                topLeft = Point2D(0.08f, 0.14f),
                topRight = Point2D(0.92f, 0.14f),
                bottomRight = Point2D(0.94f, 0.84f),
                bottomLeft = Point2D(0.06f, 0.84f)
            ) to 0.62f
        }

        val quad = BoardQuad(
            topLeft = Point2D(left, top),
            topRight = Point2D(right, top),
            bottomRight = Point2D(right, bottom),
            bottomLeft = Point2D(left, bottom)
        )
        val coverageScore = ((spanW + spanH) * 0.5f).coerceIn(0f, 1f)
        val contrastScore = (stdDev / 70f).coerceIn(0f, 1f)
        val confidence = (0.45f + 0.30f * contrastScore + 0.20f * coverageScore).coerceIn(0.45f, 0.95f)
        return quad to confidence
    }

    private fun blendQuad(a: BoardQuad, b: BoardQuad, weightNew: Float): BoardQuad {
        val wOld = 1f - weightNew
        fun mix(p1: Point2D, p2: Point2D) = Point2D(
            x = p1.x * wOld + p2.x * weightNew,
            y = p1.y * wOld + p2.y * weightNew
        )
        return BoardQuad(
            topLeft = mix(a.topLeft, b.topLeft),
            topRight = mix(a.topRight, b.topRight),
            bottomRight = mix(a.bottomRight, b.bottomRight),
            bottomLeft = mix(a.bottomLeft, b.bottomLeft)
        )
    }

    private fun snapshot(confidence: Float, detail: String): OtbAutoBoardSnapshot = OtbAutoBoardSnapshot(
        state = state,
        quad = lockedQuad ?: pendingQuad,
        stableCount = stableStreak,
        autoBoardLocks = autoBoardLocks,
        autoBoardResets = autoBoardResets,
        confidence = confidence,
        detail = detail
    )
}
