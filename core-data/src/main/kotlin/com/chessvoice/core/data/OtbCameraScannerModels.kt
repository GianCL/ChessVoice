package com.chessvoice.core.data

import kotlin.math.abs

/**
 * Coordenada normalizada o en píxeles de imagen de cámara (`CameraX`).
 */
data class Point2D(val x: Float, val y: Float)

/**
 * Cuadrilátero de las 4 esquinas del tablero físico OTB (orden horario desde arriba-izquierda).
 * Permite proyección bilineal / homográfica aproximada para las 64 casillas sin OpenCV.
 */
data class BoardQuad(
    val topLeft: Point2D,
    val topRight: Point2D,
    val bottomRight: Point2D,
    val bottomLeft: Point2D
) {
    /**
     * Comprueba área positiva no degenerada y convexidad básica (tolerante a perspectiva).
     */
    fun isValidQuad(minArea: Float = 100f): Boolean {
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        var signedArea = 0f
        var positiveCross = 0
        var negativeCross = 0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            signedArea += (a.x * b.y - b.x * a.y)
            val abx = b.x - a.x
            val aby = b.y - a.y
            val bcx = c.x - b.x
            val bcy = c.y - b.y
            val cross = abx * bcy - aby * bcx
            if (cross > 0.001f) positiveCross++
            if (cross < -0.001f) negativeCross++
        }
        val area = abs(signedArea) * 0.5f
        val isConvex = (positiveCross == 4) || (negativeCross == 4)
        return isConvex && area >= minArea
    }

    /**
     * Proyecta el centro de una casilla `(file 0..7, rank 0..7)` desde el tablero lógico
     * hacia las coordenadas de cámara (orientación blancas abajo).
     */
    fun projectCellCenter(file: Int, rank: Int): Point2D {
        val u = (file.coerceIn(0, 7) + 0.5f) / 8f
        val v = ((7 - rank.coerceIn(0, 7)) + 0.5f) / 8f
        val topX = topLeft.x + (topRight.x - topLeft.x) * u
        val topY = topLeft.y + (topRight.y - topLeft.y) * u
        val botX = bottomLeft.x + (bottomRight.x - bottomLeft.x) * u
        val botY = bottomLeft.y + (bottomRight.y - bottomLeft.y) * u
        return Point2D(
            x = topX + (botX - topX) * v,
            y = topY + (botY - topY) * v
        )
    }

    fun allCellCenters(): List<Pair<Pair<Int, Int>, Point2D>> {
        val out = ArrayList<Pair<Pair<Int, Int>, Point2D>>(64)
        for (rank in 7 downTo 0) {
            for (file in 0..7) {
                out.add((file to rank) to projectCellCenter(file, rank))
            }
        }
        return out
    }
}

enum class OtbScannerStatus(val displayLabel: String) {
    IDLE("Detenido"),
    CALIBRATING_CORNERS("Calibrando esquinas"),
    OBSERVING("Observando tablero"),
    PAUSED_OCCLUSION("Pausado · Mano detectada"),
    PAUSED_LOW_CONFIDENCE("Pausado · Baja confianza")
}

data class OtbFrameObservation(
    val quad: BoardQuad?,
    val confidence: Float,
    val handOccluded: Boolean,
    val occupancySignature: String,
    val timestampMs: Long
)

data class OtbValidatedMove(
    val uci: String,
    val san: String,
    val spokenSpanish: String,
    val confidence: Float
)

/**
 * Contrato de validación con `:core-chess` antes de permitir que Reina narre una jugada OTB.
 */
fun interface OtbMoveValidator {
    fun validateCandidateTransition(
        previousSignature: String,
        newSignature: String,
        confidence: Float
    ): OtbValidatedMove?
}

data class OtbPipelineResult(
    val status: OtbScannerStatus,
    val detail: String,
    val moveToNarrate: OtbValidatedMove? = null,
    val persistFramesToDisk: Boolean = false
)

/**
 * Fundación del pipeline OTB en memoria (AUT-20):
 * - Nunca guarda fotografías por defecto (`persistFramesToDisk = false`).
 * - Pausa ante oclusión de mano o baja confianza.
 * - Exige estabilización temporal antes de invocar `OtbMoveValidator`.
 * - Solo emite `moveToNarrate` cuando el motor de reglas confirma una jugada legal inequívoca.
 */
class OtbCameraPipelineController(
    private val validator: OtbMoveValidator,
    private val stabilizationMs: Long = 500L,
    private val minConfidence: Float = 0.65f,
    val persistFramesToDisk: Boolean = false
) {
    var status: OtbScannerStatus = OtbScannerStatus.IDLE
        private set
    private var stableSignature: String? = null
    private var pendingSignature: String? = null
    private var pendingSinceMs: Long = 0L

    fun startCalibration(): OtbPipelineResult {
        status = OtbScannerStatus.CALIBRATING_CORNERS
        stableSignature = null
        pendingSignature = null
        return OtbPipelineResult(
            status = status,
            detail = "Alinea las 4 esquinas del tablero físico en la guía de cámara.",
            persistFramesToDisk = persistFramesToDisk
        )
    }

    fun stop(): OtbPipelineResult {
        status = OtbScannerStatus.IDLE
        stableSignature = null
        pendingSignature = null
        return OtbPipelineResult(
            status = status,
            detail = "Escáner OTB detenido.",
            persistFramesToDisk = persistFramesToDisk
        )
    }

    fun onFrame(obs: OtbFrameObservation): OtbPipelineResult {
        if (status == OtbScannerStatus.IDLE) {
            return OtbPipelineResult(status, "Inicia el escáner para observar.", persistFramesToDisk = persistFramesToDisk)
        }
        if (obs.handOccluded) {
            status = OtbScannerStatus.PAUSED_OCCLUSION
            pendingSignature = null
            return OtbPipelineResult(
                status = status,
                detail = "Mano detectada sobre el tablero; esperando a que se despeje.",
                persistFramesToDisk = persistFramesToDisk
            )
        }
        val quad = obs.quad
        if (quad == null || !quad.isValidQuad() || obs.confidence < minConfidence) {
            status = OtbScannerStatus.PAUSED_LOW_CONFIDENCE
            pendingSignature = null
            return OtbPipelineResult(
                status = status,
                detail = "Confianza baja o esquinas no válidas; mejora luz o ángulo (45°–85°).",
                persistFramesToDisk = persistFramesToDisk
            )
        }

        status = OtbScannerStatus.OBSERVING
        val currentStable = stableSignature
        if (currentStable == null) {
            stableSignature = obs.occupancySignature
            return OtbPipelineResult(
                status = status,
                detail = "Posición inicial calibrada en memoria.",
                persistFramesToDisk = persistFramesToDisk
            )
        }

        if (obs.occupancySignature == currentStable) {
            pendingSignature = null
            return OtbPipelineResult(
                status = status,
                detail = "Tablero estable.",
                persistFramesToDisk = persistFramesToDisk
            )
        }

        if (pendingSignature != obs.occupancySignature) {
            pendingSignature = obs.occupancySignature
            pendingSinceMs = obs.timestampMs
            return OtbPipelineResult(
                status = status,
                detail = "Estabilizando posible jugada…",
                persistFramesToDisk = persistFramesToDisk
            )
        }

        val elapsed = obs.timestampMs - pendingSinceMs
        if (elapsed < stabilizationMs) {
            return OtbPipelineResult(
                status = status,
                detail = "Estabilizando (${elapsed} ms / $stabilizationMs ms)…",
                persistFramesToDisk = persistFramesToDisk
            )
        }

        val validated = validator.validateCandidateTransition(
            previousSignature = currentStable,
            newSignature = obs.occupancySignature,
            confidence = obs.confidence
        )
        pendingSignature = null
        return if (validated != null) {
            stableSignature = obs.occupancySignature
            OtbPipelineResult(
                status = status,
                detail = "Jugada validada: ${validated.san}.",
                moveToNarrate = validated,
                persistFramesToDisk = persistFramesToDisk
            )
        } else {
            OtbPipelineResult(
                status = OtbScannerStatus.PAUSED_LOW_CONFIDENCE,
                detail = "Cambio no válido según las reglas; verifica la posición.",
                moveToNarrate = null,
                persistFramesToDisk = persistFramesToDisk
            )
        }
    }
}
