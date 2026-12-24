package com.chessvoice.core.data

import kotlinx.serialization.Serializable

enum class ScreenScannerStatus(val displayLabel: String) {
    STOPPED("Detenido"),
    REQUESTING_PERMISSION("Solicitando permiso"),
    OBSERVING("Observando"),
    PAUSED_NO_BOARD("Pausado / Sin tablero")
}

@Serializable
enum class ScannerNarrationMode(val displayName: String) {
    NATURAL("Natural"),
    COMPLETE("Completa"),
    BRIEF("Breve")
}

@Serializable
enum class ScannerColorFilter(val displayName: String) {
    BOTH("Blancas y negras"),
    WHITE_ONLY("Solo blancas"),
    BLACK_ONLY("Solo negras")
}

@Serializable
data class ScreenScannerPreferences(
    val narrationMode: ScannerNarrationMode = ScannerNarrationMode.NATURAL,
    val colorFilter: ScannerColorFilter = ScannerColorFilter.BOTH,
    val speechSpeed: Float = 1.0f,
    val stabilizationWindowMs: Long = 300L
) {
    fun clamped(): ScreenScannerPreferences = copy(
        speechSpeed = speechSpeed.coerceIn(0.75f, 1.50f),
        stabilizationWindowMs = stabilizationWindowMs.coerceIn(200L, 400L)
    )
}

data class ScannerCellRect(
    val file: Int,
    val rank: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

/**
 * Rectángulo geométrico detectado del tablero (en coordenadas de fotograma reducido).
 */
data class DetectedBoardRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float,
    val frameWidth: Int,
    val frameHeight: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)

    /**
     * Genera las 64 casillas (a1..h8, orientadas desde la esquina superior izquierda = a8).
     */
    fun grid64(): List<ScannerCellRect> {
        val cells = ArrayList<ScannerCellRect>(64)
        for (row in 0 until 8) {
            val rank = 7 - row
            val y0 = top + (height * row) / 8
            val y1 = top + (height * (row + 1)) / 8
            for (col in 0 until 8) {
                val x0 = left + (width * col) / 8
                val x1 = left + (width * (col + 1)) / 8
                cells.add(ScannerCellRect(file = col, rank = rank, left = x0, top = y0, right = x1, bottom = y1))
            }
        }
        return cells
    }
}

data class ScreenScannerRuntimeSnapshot(
    val status: ScreenScannerStatus = ScreenScannerStatus.STOPPED,
    val detectedBoard: DetectedBoardRect? = null,
    val framesProcessed: Long = 0L,
    val lastBoardChangeEpochMs: Long = 0L,
    val statusDetail: String = "Escáner listo para iniciar con permiso temporal."
)

/**
 * Máquina de estados pura (testable en JVM) del escáner de pantalla:
 * - Ignora cambios transitorios menores a `stabilizationWindowMs` (ej. piezas en animación).
 * - Tolera pérdidas momentáneas de tablero antes de pasar a `PAUSED_NO_BOARD`.
 */
class ScreenScannerStateMachine(
    private val stabilizationWindowMs: Long = 300L,
    private val maxMissedFramesBeforePause: Int = 2
) {
    var status: ScreenScannerStatus = ScreenScannerStatus.STOPPED
        private set
    var detectedBoard: DetectedBoardRect? = null
        private set
    var framesProcessed: Long = 0L
        private set
    var lastStableChangeEpochMs: Long = 0L
        private set

    private var missedFrames: Int = 0
    private var lastCellHashes: LongArray? = null
    private var pendingHashes: LongArray? = null
    private var pendingSinceEpochMs: Long = 0L

    fun onRequestPermission(): ScreenScannerRuntimeSnapshot {
        status = ScreenScannerStatus.REQUESTING_PERMISSION
        return snapshot("Esperando autorización de captura de un solo uso…")
    }

    fun onPermissionDenied(): ScreenScannerRuntimeSnapshot {
        status = ScreenScannerStatus.STOPPED
        detectedBoard = null
        return snapshot("Permiso cancelado. No se inició la captura.")
    }

    fun onPermissionGranted(): ScreenScannerRuntimeSnapshot {
        status = ScreenScannerStatus.PAUSED_NO_BOARD
        detectedBoard = null
        missedFrames = 0
        lastCellHashes = null
        pendingHashes = null
        return snapshot("Captura activa. Buscando tablero 8×8 en pantalla…")
    }

    fun onStop(reason: String = "Escáner detenido y recursos liberados."): ScreenScannerRuntimeSnapshot {
        status = ScreenScannerStatus.STOPPED
        detectedBoard = null
        missedFrames = 0
        lastCellHashes = null
        pendingHashes = null
        return snapshot(reason)
    }

    /**
     * Evalúa un fotograma procesado y devuelve `(snapshot, changedCellCountIfStable)`.
     */
    fun onFrameEvaluated(
        board: DetectedBoardRect?,
        cellHashes: LongArray?,
        timestampMs: Long
    ): Pair<ScreenScannerRuntimeSnapshot, Int> {
        if (status == ScreenScannerStatus.STOPPED || status == ScreenScannerStatus.REQUESTING_PERMISSION) {
            return snapshot() to 0
        }
        framesProcessed++

        if (board == null) {
            missedFrames++
            if (missedFrames >= maxMissedFramesBeforePause) {
                status = ScreenScannerStatus.PAUSED_NO_BOARD
                detectedBoard = null
                return snapshot("Sin tablero visible (o pantalla protegida con FLAG_SECURE).") to 0
            }
            return snapshot("Reintentando detección del tablero…") to 0
        }

        missedFrames = 0
        detectedBoard = board
        status = ScreenScannerStatus.OBSERVING

        val hashes = cellHashes ?: return snapshot("Tablero 8×8 detectado.") to 0
        val current = lastCellHashes
        if (current == null) {
            lastCellHashes = hashes.copyOf()
            lastStableChangeEpochMs = timestampMs
            return snapshot("Tablero 8×8 calibrado (64 casillas).") to 0
        }

        val diffFromStable = countDifferingCells(current, hashes)
        if (diffFromStable == 0) {
            pendingHashes = null
            return snapshot("Tablero estable (conf. ${(board.confidence * 100).toInt()} %).") to 0
        }

        val pending = pendingHashes
        if (pending == null || countDifferingCells(pending, hashes) > 0) {
            pendingHashes = hashes.copyOf()
            pendingSinceEpochMs = timestampMs
            return snapshot("Estabilizando cambio detectado…") to 0
        }

        val elapsed = timestampMs - pendingSinceEpochMs
        if (elapsed >= stabilizationWindowMs) {
            lastCellHashes = hashes.copyOf()
            pendingHashes = null
            lastStableChangeEpochMs = timestampMs
            return snapshot("Cambio estable en $diffFromStable casilla(s).") to diffFromStable
        }

        return snapshot("Estabilizando (${elapsed} ms)…") to 0
    }

    private fun countDifferingCells(a: LongArray, b: LongArray): Int {
        val len = minOf(a.size, b.size)
        var diffs = 0
        for (i in 0 until len) {
            if (a[i] != b[i]) diffs++
        }
        return diffs
    }

    private fun snapshot(detail: String = ""): ScreenScannerRuntimeSnapshot = ScreenScannerRuntimeSnapshot(
        status = status,
        detectedBoard = detectedBoard,
        framesProcessed = framesProcessed,
        lastBoardChangeEpochMs = lastStableChangeEpochMs,
        statusDetail = detail
    )
}
