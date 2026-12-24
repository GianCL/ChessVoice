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
 * Parámetros de estabilidad y recorte de bordes para detección automática de `BoardQuad`.
 */
data class OtbAutoBoardConfig(
    val requiredStableFrames: Int = 4,
    val stabilityDriftThresholdNorm: Float = 0.032f,
    val lockedDriftResetThresholdNorm: Float = 0.085f,
    val driftResetFrames: Int = 4,
    val maxOcclusionFramesBeforeReset: Int = 6,
    val minContrastStdDev: Float = 16f,
    val minQuadSizeNorm: Float = 0.30f,
    val maxQuadWidthNorm: Float = 0.88f,
    val maxQuadHeightNorm: Float = 0.88f,
    val minAspectRatio: Float = 0.58f,
    val maxAspectRatio: Float = 1.65f,
    val edgeTrimRatio: Float = 0.44f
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
 * Detector automático refinado de `BoardQuad` en memoria sobre el plano Y reducido (`<= 320×240`).
 *
 * Refinamiento `AUT-20-AUTO-BOARD-REFINE`:
 * - Combina energía de gradiente horizontal/vertical con densidad de alternancia (patrón de tablero)
 *   para recortar los 4 costados (L/R/T/B) sin invadir el fondo lateral.
 * - Rechaza cuadriláteros desbordados hacia ambos bordes laterales o con proporción extrema.
 * - Exige `driftResetFrames` consecutivos antes de soltar `AUTO_LOCKED` (evita ciclos `L:47 / R:46`).
 * - Incluye `mapBufferToPreviewNormalized(...)` para respetar `PreviewView` (`FILL_CENTER`) sin estirar.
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
        handOccluded: Boolean,
        viewWidth: Int = 1,
        viewHeight: Int = 1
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

        val aspectOk = candidate != null && isReasonableBoardAspect(
            quad = candidate,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            minAspect = config.minAspectRatio,
            maxAspect = config.maxAspectRatio
        )
        val boundsOk = candidate != null && !isOverflowingBothSides(candidate, config.maxQuadWidthNorm)
        if (candidate == null || !candidate.isValidQuad(minArea = 0.04f) || !aspectOk || !boundsOk || confidence < 0.55f) {
            missedStreak++
            stableStreak = 0
            pendingQuad = null
            if (state == OtbBoardCalibrationState.AUTO_LOCKED &&
                missedStreak >= config.maxOcclusionFramesBeforeReset
            ) {
                return resetForAutoSearch("Encuadre perdido; re-buscando tablero sin borrar PGN.")
            }
            return snapshot(confidence = confidence, detail = "Ajustando bordes del tablero…")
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
            if (driftStreak >= config.driftResetFrames) {
                resetForAutoSearch("Deriva sostenida; re-buscando encuadre.")
                pendingQuad = candidate
                stableStreak = 1
                return snapshot(confidence = confidence, detail = "Re-alineando tablero (1/${config.requiredStableFrames})…")
            }
            return snapshot(confidence = confidence, detail = "Confirmando estabilidad de encuadre…")
        }

        val pending = pendingQuad
        if (pending == null || pending.maxCornerDriftFrom(candidate) > config.stabilityDriftThresholdNorm) {
            pendingQuad = candidate
            stableStreak = 1
            return snapshot(
                confidence = confidence,
                detail = "Alineando tablero (1/${config.requiredStableFrames})…"
            )
        }

        val smoothed = blendQuad(pending, candidate, weightNew = 0.25f)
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
     * Estima y recorta los 4 costados (L/R/T/B) del tablero sobre el plano Y erguido (`width × height`)
     * priorizando zonas con densidad de transiciones alternadas (patrón de casillas), y descarta
     * cajas demasiado anchas que invaden los márgenes laterales del fondo.
     */
    fun detectNormalizedQuadFromLuma(
        luma: ByteArray,
        width: Int,
        height: Int
    ): Pair<BoardQuad?, Float> {
        if (width < 16 || height < 16 || luma.size < width * height) {
            return null to 0f
        }

        val cols = width.coerceAtMost(48)
        val rows = height.coerceAtMost(36)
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

        // 2. Energía combinada: gradiente local + alternancia de contraste por fila/columna
        val colRaw = FloatArray(cols)
        val rowRaw = FloatArray(rows)
        val colTrans = FloatArray(cols)
        val rowTrans = FloatArray(rows)
        val edgeStepThresh = (stdDev * 0.42f).coerceIn(14f, 45f)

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
                colRaw[gx] += grad
                rowRaw[gy] += grad
                if (dy >= edgeStepThresh) colTrans[gx] += 1f
                if (dx >= edgeStepThresh) rowTrans[gy] += 1f
            }
        }

        // Puntuación combinada suavizada (favorece cuadrícula densa frente a un borde único del fondo)
        val colScore = smooth3(FloatArray(cols) { i ->
            val bonus = 1f + (colTrans[i] / rows.coerceAtLeast(1)) * 1.4f
            colRaw[i] * bonus
        })
        val rowScore = smooth3(FloatArray(rows) { i ->
            val bonus = 1f + (rowTrans[i] / cols.coerceAtLeast(1)) * 1.4f
            rowRaw[i] * bonus
        })

        val colSpan = findCoreBand(colScore, config.edgeTrimRatio) ?: return null to 0.3f
        val rowSpan = findCoreBand(rowScore, config.edgeTrimRatio) ?: return null to 0.3f

        val left = (colSpan.first.toFloat() / cols).coerceIn(0.02f, 0.48f)
        val right = ((colSpan.second + 1).toFloat() / cols).coerceIn(0.52f, 0.98f)
        val top = (rowSpan.first.toFloat() / rows).coerceIn(0.03f, 0.48f)
        val bottom = ((rowSpan.second + 1).toFloat() / rows).coerceIn(0.52f, 0.97f)

        val spanW = right - left
        val spanH = bottom - top

        // Rechazar cajas demasiado pequeñas o desbordadas sobre el fondo lateral/vertical
        if (spanW < config.minQuadSizeNorm || spanH < config.minQuadSizeNorm) {
            return null to 0.35f
        }
        if (spanW > config.maxQuadWidthNorm || spanH > config.maxQuadHeightNorm) {
            return null to 0.32f
        }
        if (left <= 0.04f && right >= 0.96f) {
            return null to 0.30f
        }

        val quad = BoardQuad(
            topLeft = Point2D(left, top),
            topRight = Point2D(right, top),
            bottomRight = Point2D(right, bottom),
            bottomLeft = Point2D(left, bottom)
        )
        val balance = (minOf(spanW, spanH) / maxOf(spanW, spanH)).coerceIn(0f, 1f)
        val contrastScore = (stdDev / 70f).coerceIn(0f, 1f)
        val confidence = (0.48f + 0.27f * contrastScore + 0.20f * balance).coerceIn(0.45f, 0.96f)
        return quad to confidence
    }

    /**
     * Localiza la banda contigua de mayor energía alrededor del pico central,
     * recortando costados débiles que suelen pertenecer a la mesa o el fondo.
     */
    private fun findCoreBand(profile: FloatArray, trimRatio: Float): Pair<Int, Int>? {
        val n = profile.size
        if (n < 6) return null
        val peak = profile.maxOrNull() ?: 0f
        if (peak < 160f) return null

        // Usar mediana como suelo de ruido para evitar que un fondo brillante ensanche el marco
        val sorted = profile.copyOf().also { it.sort() }
        val floor = sorted[n / 4]
        val dynamicThresh = floor + (peak - floor) * trimRatio

        var bestStart = -1
        var bestEnd = -1
        var bestEnergy = -1f
        var curStart = -1
        var curEnergy = 0f

        for (i in 1 until n - 1) {
            if (profile[i] >= dynamicThresh) {
                if (curStart < 0) {
                    curStart = i
                    curEnergy = 0f
                }
                curEnergy += profile[i]
            } else if (curStart >= 0) {
                val end = i - 1
                if (curEnergy > bestEnergy) {
                    bestEnergy = curEnergy
                    bestStart = curStart
                    bestEnd = end
                }
                curStart = -1
            }
        }
        if (curStart >= 0 && curEnergy > bestEnergy) {
            bestStart = curStart
            bestEnd = n - 2
        }
        if (bestStart < 0 || bestEnd <= bestStart) return null
        return bestStart to bestEnd
    }

    private fun smooth3(src: FloatArray): FloatArray {
        val out = FloatArray(src.size)
        for (i in src.indices) {
            val l = if (i > 0) src[i - 1] else src[i]
            val r = if (i + 1 < src.size) src[i + 1] else src[i]
            out[i] = (l + src[i] * 2f + r) * 0.25f
        }
        return out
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

    companion object {
        /**
         * Proyecta un `BoardQuad` normalizado del buffer de cámara erguido (`bufferWidth × bufferHeight`)
         * al espacio normalizado del `PreviewView` (`viewWidth × viewHeight`) usando recorte `FILL_CENTER`
         * sin estiramiento horizontal ni vertical.
         */
        fun mapBufferToPreviewNormalized(
            quad: BoardQuad,
            bufferWidth: Int,
            bufferHeight: Int,
            viewWidth: Int,
            viewHeight: Int
        ): BoardQuad {
            if (bufferWidth <= 0 || bufferHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
                return quad
            }
            val srcAspect = bufferWidth.toFloat() / bufferHeight.toFloat()
            val dstAspect = viewWidth.toFloat() / viewHeight.toFloat()
            fun mapPt(pt: Point2D): Point2D {
                return if (srcAspect > dstAspect) {
                    val visibleW = dstAspect / srcAspect
                    val cropX = (1f - visibleW) * 0.5f
                    Point2D(
                        x = ((pt.x - cropX) / visibleW).coerceIn(0.02f, 0.98f),
                        y = pt.y.coerceIn(0.02f, 0.98f)
                    )
                } else {
                    val visibleH = srcAspect / dstAspect
                    val cropY = (1f - visibleH) * 0.5f
                    Point2D(
                        x = pt.x.coerceIn(0.02f, 0.98f),
                        y = ((pt.y - cropY) / visibleH).coerceIn(0.02f, 0.98f)
                    )
                }
            }
            return BoardQuad(
                topLeft = mapPt(quad.topLeft),
                topRight = mapPt(quad.topRight),
                bottomRight = mapPt(quad.bottomRight),
                bottomLeft = mapPt(quad.bottomLeft)
            )
        }

        /**
         * Comprueba que la proporción real en píxeles dentro del `PreviewView` corresponda a un tablero
         * razonable (evitando marcos exageradamente anchos sobre el fondo).
         */
        fun isReasonableBoardAspect(
            quad: BoardQuad,
            viewWidth: Int,
            viewHeight: Int,
            minAspect: Float = 0.58f,
            maxAspect: Float = 1.65f
        ): Boolean {
            val w = viewWidth.coerceAtLeast(1).toFloat()
            val h = viewHeight.coerceAtLeast(1).toFloat()
            val topW = kotlin.math.hypot((quad.topRight.x - quad.topLeft.x) * w, (quad.topRight.y - quad.topLeft.y) * h)
            val botW = kotlin.math.hypot((quad.bottomRight.x - quad.bottomLeft.x) * w, (quad.bottomRight.y - quad.bottomLeft.y) * h)
            val leftH = kotlin.math.hypot((quad.bottomLeft.x - quad.topLeft.x) * w, (quad.bottomLeft.y - quad.topLeft.y) * h)
            val rightH = kotlin.math.hypot((quad.bottomRight.x - quad.topRight.x) * w, (quad.bottomRight.y - quad.topRight.y) * h)
            val avgW = (topW + botW) * 0.5f
            val avgH = (leftH + rightH) * 0.5f
            val minDim = if (w <= 1f && h <= 1f) 0.01f else 1f
            if (avgH <= minDim || avgW <= minDim) return false
            val aspect = avgW / avgH
            return aspect in minAspect..maxAspect
        }

        fun isOverflowingBothSides(quad: BoardQuad, maxSpanNorm: Float = 0.88f): Boolean {
            val minX = minOf(quad.topLeft.x, quad.bottomLeft.x)
            val maxX = maxOf(quad.topRight.x, quad.bottomRight.x)
            val spanW = maxX - minX
            return spanW > maxSpanNorm || (minX <= 0.04f && maxX >= 0.96f)
        }
    }
}
