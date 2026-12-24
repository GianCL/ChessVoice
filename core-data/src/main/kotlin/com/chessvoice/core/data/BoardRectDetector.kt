package com.chessvoice.core.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Detector geométrico puro en Kotlin (0 `.so` extra, 100 % testable en JVM) para localizar
 * un tablero de ajedrez digital 8×8 alineado a ejes en un fotograma reducido de luminancia.
 *
 * Algoritmo ligero:
 * 1. Proyección de energía de bordes horizontales y verticales.
 * 2. Localización de la región cuadrada dominante de mayor contraste.
 * 3. Validación estricta de paridad alternante 8×8 (64 casillas) para descartar pantallas
 *    lisas, textos, fotos o ventanas protegidas (`FLAG_SECURE` en negro).
 */
object BoardRectDetector {
    const val MIN_CONFIDENCE = 0.55f

    /**
     * Detecta el rectángulo `(left, top, right, bottom)` del tablero sobre `luma` (`0..255`).
     * Devuelve `null` si no hay tablero suficientemente claro.
     */
    fun detect(
        luma: IntArray,
        width: Int,
        height: Int
    ): DetectedBoardRect? {
        if (width < 48 || height < 48 || luma.size < width * height) return null

        val minSide = min(width, height)
        val minBoard = (minSide * 0.42f).toInt().coerceAtLeast(40)
        val maxBoard = (minSide * 0.99f).toInt()

        // Proyección vertical de energía de bordes horizontales (detecta filas del tablero)
        val rowEnergy = FloatArray(height)
        for (y in 1 until height - 1) {
            var sum = 0f
            val rowOff = y * width
            for (x in 1 until width - 1) {
                val dx = abs(luma[rowOff + x + 1] - luma[rowOff + x - 1])
                val dy = abs(luma[rowOff + width + x] - luma[rowOff - width + x])
                sum += dx + dy
            }
            rowEnergy[y] = sum / width.toFloat()
        }

        // Búsqueda rápida multi-escala centrada y desplazada (soporta cualquier altura/rotación)
        var best: DetectedBoardRect? = null
        val stepSize = max(4, minBoard / 10)
        val stepPos = max(4, minSide / 24)

        var size = minBoard
        while (size <= maxBoard) {
            val maxLeft = (width - size).coerceAtLeast(0)
            val maxTop = (height - size).coerceAtLeast(0)

            var top = 0
            while (top <= maxTop) {
                // Filtro rápido de energía vertical para saltar zonas vacías (barras/fondos lisos)
                var bandEnergy = 0f
                val sampleStep = max(1, size / 8)
                var count = 0
                var ry = top
                while (ry < top + size) {
                    bandEnergy += rowEnergy[ry]
                    count++
                    ry += sampleStep
                }
                if (count == 0 || bandEnergy / count < 4.0f) {
                    top += stepPos
                    continue
                }

                var left = 0
                while (left <= maxLeft) {
                    val conf = scoreCheckerboard(luma, width, left, top, size, size)
                    if (conf >= MIN_CONFIDENCE && (best == null || conf > best.confidence || (conf == best.confidence && size > best.width))) {
                        best = DetectedBoardRect(
                            left = left,
                            top = top,
                            right = left + size,
                            bottom = top + size,
                            confidence = conf,
                            frameWidth = width,
                            frameHeight = height
                        )
                    }
                    left += stepPos
                }
                top += stepPos
            }
            size += stepSize
        }

        return best?.let { refineBounds(luma, width, height, it) }
    }

    /**
     * Evalúa qué tanto coincide un cuadrado con una cuadrícula 8×8 de dos paridades alternantes.
     */
    internal fun scoreCheckerboard(
        luma: IntArray,
        stride: Int,
        left: Int,
        top: Int,
        boardW: Int,
        boardH: Int
    ): Float {
        if (boardW < 32 || boardH < 32) return 0f
        val means = FloatArray(64)
        var evenSum = 0f
        var oddSum = 0f
        var evenCount = 0
        var oddCount = 0

        for (r in 0 until 8) {
            val y0 = top + (boardH * r) / 8
            val y1 = top + (boardH * (r + 1)) / 8
            val sy0 = y0 + max(1, (y1 - y0) / 4)
            val sy1 = max(sy0 + 1, y1 - max(1, (y1 - y0) / 4))
            for (c in 0 until 8) {
                val x0 = left + (boardW * c) / 8
                val x1 = left + (boardW * (c + 1)) / 8
                val sx0 = x0 + max(1, (x1 - x0) / 4)
                val sx1 = max(sx0 + 1, x1 - max(1, (x1 - x0) / 4))

                var sum = 0L
                var n = 0
                for (y in sy0 until sy1) {
                    val rowOff = y * stride
                    for (x in sx0 until sx1) {
                        sum += luma[rowOff + x]
                        n++
                    }
                }
                val avg = if (n > 0) sum.toFloat() / n else 0f
                means[r * 8 + c] = avg
                if ((r + c) % 2 == 0) {
                    evenSum += avg
                    evenCount++
                } else {
                    oddSum += avg
                    oddCount++
                }
            }
        }

        val evenMean = evenSum / max(1, evenCount)
        val oddMean = oddSum / max(1, oddCount)
        val separation = abs(evenMean - oddMean)
        if (separation < 18f) return 0f

        // Fracción de casillas que siguen correctamente la paridad dominante
        val evenIsLighter = evenMean > oddMean
        val threshold = (evenMean + oddMean) * 0.5f
        var matching = 0
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val v = means[r * 8 + c]
                val isEven = (r + c) % 2 == 0
                val expectedLight = if (evenIsLighter) isEven else !isEven
                val actualLight = v >= threshold
                if (expectedLight == actualLight) matching++
            }
        }

        val parityRatio = matching / 64f
        val contrastScore = ((separation - 18f) / 70f).coerceIn(0f, 1f)
        // Rechazar ruido o franjas sin alternancia horizontal y vertical
        var altOk = 0
        for (r in 0 until 8) {
            for (c in 0 until 7) {
                if (abs(means[r * 8 + c] - means[r * 8 + c + 1]) >= separation * 0.35f) altOk++
            }
        }
        val altRatio = altOk / 56f

        return (parityRatio * 0.55f + altRatio * 0.30f + contrastScore * 0.15f).coerceIn(0f, 1f)
    }

    private fun refineBounds(
        luma: IntArray,
        width: Int,
        height: Int,
        initial: DetectedBoardRect
    ): DetectedBoardRect {
        var best = initial
        val delta = max(2, initial.width / 28)
        for (dl in -delta..delta step 2) {
            for (dt in -delta..delta step 2) {
                val nl = (initial.left + dl).coerceIn(0, width - 32)
                val nt = (initial.top + dt).coerceIn(0, height - 32)
                val maxSize = min(width - nl, height - nt)
                for (ds in -delta..delta step 2) {
                    val ns = (initial.width + ds).coerceIn(32, maxSize)
                    val score = scoreCheckerboard(luma, width, nl, nt, ns, ns)
                    if (score > best.confidence) {
                        best = DetectedBoardRect(nl, nt, nl + ns, nt + ns, score, width, height)
                    }
                }
            }
        }
        return best
    }

    /**
     * Genera una huella perceptual compacta (64 longs) de las 64 casillas para detectar cambios
     * estables entre fotogramas sin almacenar imágenes.
     */
    fun computeBoardCellHashes(
        luma: IntArray,
        stride: Int,
        board: DetectedBoardRect
    ): LongArray {
        val hashes = LongArray(64)
        for (cell in board.grid64()) {
            val cw = (cell.right - cell.left).coerceAtLeast(1)
            val ch = (cell.bottom - cell.top).coerceAtLeast(1)
            val samples = IntArray(16)
            var sum = 0L
            var idx = 0
            for (sy in 0 until 4) {
                val py = (cell.top + (ch * (sy * 2 + 1)) / 8).coerceIn(0, board.frameHeight - 1)
                for (sx in 0 until 4) {
                    val px = (cell.left + (cw * (sx * 2 + 1)) / 8).coerceIn(0, board.frameWidth - 1)
                    val v = luma[py * stride + px]
                    samples[idx++] = v
                    sum += v
                }
            }
            val avg = (sum / 16L).toInt()
            var bits = 0L
            for (i in 0 until 16) {
                if (samples[i] >= avg) bits = bits or (1L shl i)
            }
            // Incluir nivel de brillo medio cuantizado (pasos de 8) para detectar capturas/piezas sobre casilla
            val bucket = (avg / 8).toLong() and 0x1FL
            hashes[(7 - cell.rank) * 8 + cell.file] = (bucket shl 16) or bits
        }
        return hashes
    }
}
