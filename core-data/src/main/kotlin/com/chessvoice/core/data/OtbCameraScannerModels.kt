package com.chessvoice.core.data

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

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
     * Desplazamiento máximo entre las 4 esquinas respecto a otro `BoardQuad` válido.
     */
    fun maxCornerDriftFrom(other: BoardQuad): Float = maxOf(
        hypot(topLeft.x - other.topLeft.x, topLeft.y - other.topLeft.y),
        hypot(topRight.x - other.topRight.x, topRight.y - other.topRight.y),
        hypot(bottomRight.x - other.bottomRight.x, bottomRight.y - other.bottomRight.y),
        hypot(bottomLeft.x - other.bottomLeft.x, bottomLeft.y - other.bottomLeft.y)
    )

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
    PAUSED_LOW_CONFIDENCE("Pausado · Baja confianza"),
    PAUSED_THERMAL("Pausado · Temperatura alta"),
    PAUSED_LIFECYCLE("Pausado · Cámara en segundo plano"),
    PAUSED_IDLE("Pausado · Inactividad")
}

enum class OtbThermalLevel {
    NORMAL,
    ELEVATED,
    CRITICAL
}

data class OtbLifecycleContext(
    val cameraScreenActive: Boolean = true,
    val screenInteractive: Boolean = true,
    val thermalLevel: OtbThermalLevel = OtbThermalLevel.NORMAL,
    val lowBattery: Boolean = false
)

data class OtbSamplingConfig(
    val maxWorkingWidth: Int = 320,
    val maxWorkingHeight: Int = 240,
    val idleIntervalMs: Long = 750L,
    val activeIntervalMs: Long = 220L,
    val thermalThrottledIntervalMs: Long = 1500L,
    val lumaDiffThreshold: Float = 6.0f,
    val quadReuseDriftPx: Float = 8.0f,
    val narrationCooldownMs: Long = 1200L,
    val idleAutoPauseMs: Long = DEFAULT_IDLE_AUTO_PAUSE_MS
) {
    companion object {
        const val DEFAULT_IDLE_AUTO_PAUSE_MS: Long = 90_000L
    }

    /**
     * Calcula una resolución reducida segura en memoria (evita procesar captura nativa máxima).
     */
    fun computeWorkingSize(srcWidth: Int, srcHeight: Int): Pair<Int, Int> {
        val w = srcWidth.coerceAtLeast(1)
        val h = srcHeight.coerceAtLeast(1)
        val scale = min(
            1f,
            min(maxWorkingWidth.toFloat() / w, maxWorkingHeight.toFloat() / h)
        )
        return (w * scale).roundToInt().coerceAtLeast(64) to
            (h * scale).roundToInt().coerceAtLeast(48)
    }
}

data class OtbFrameObservation(
    val quad: BoardQuad?,
    val confidence: Float,
    val handOccluded: Boolean,
    val occupancySignature: String,
    val timestampMs: Long,
    val meanLuma: Float? = null,
    val lifecycle: OtbLifecycleContext = OtbLifecycleContext()
)

data class OtbValidatedMove(
    val uci: String,
    val san: String,
    val spokenSpanish: String,
    val confidence: Float
)

enum class OtbBroadcastMode(val label: String) {
    OFF("OFF"),
    DRY_RUN("DRY_RUN"),
    LIVE("LIVE")
}

data class OtbTelemetrySnapshot(
    val framesEvaluated: Long = 0L,
    val framesSkippedIdle: Long = 0L,
    val framesSkippedMotionGate: Long = 0L,
    val framesSkippedThermal: Long = 0L,
    val framesSkippedLifecycle: Long = 0L,
    val quadReuses: Long = 0L,
    val lastPauseReason: String? = null,
    val boardQuadCached: Boolean = false,
    val activeSamplingIntervalMs: Long = 750L,
    val narratedMovesCount: Long = 0L,
    val narrationThrottledCount: Long = 0L,
    val persistFramesToDisk: Boolean = false,
    val pgnMovesCount: Int = 0,
    val broadcastMode: OtbBroadcastMode = OtbBroadcastMode.OFF,
    val broadcastPushCount: Long = 0L,
    val lastBroadcastStatus: String = "Inactivo",
    val calibrationState: OtbBoardCalibrationState = OtbBoardCalibrationState.SEARCHING,
    val autoBoardLocks: Long = 0L,
    val autoBoardResets: Long = 0L,
    val lastAppliedMoveLabel: String = "—",
    val voiceUiState: OtbVoiceUiState = OtbVoiceUiState.SILENCE,
    val autoMovesCommitted: Long = 0L,
    val autoMovesPendingManual: Long = 0L,
    val autoMoveLowConfidenceSkips: Long = 0L,
    val classifierBackend: OtbClassifierBackendKind = OtbClassifierBackendKind.STUB,
    val lastSquareConfidence: Float = 0f,
    val highConfSquaresCount: Int = 0,
    val lastRejectReason: OtbRejectionReason = OtbRejectionReason.NONE,
    val lastPredictMs: Long = 0L
) {
    /**
     * Resumen compacto de telemetría en memoria para pegar en reportes de QA de campo.
     */
    fun toCompactQaReport(status: OtbScannerStatus): String = buildString {
        append("status=").append(status.name)
        append(" | calib=").append(calibrationState.name)
        append(" | locks=").append(autoBoardLocks)
        append(" | resets=").append(autoBoardResets)
        append(" | clf=").append(classifierBackend.displayLabel)
        append(" | sqConf=").append(String.format(java.util.Locale.US, "%.2f", lastSquareConfidence))
        append(" | hiConfSq=").append(highConfSquaresCount)
        append(" | reject=").append(lastRejectReason.code)
        append(" | predictMs=").append(lastPredictMs)
        append(" | eval=").append(framesEvaluated)
        append(" | quadReuses=").append(quadReuses)
        append(" | motionSkip=").append(framesSkippedMotionGate)
        append(" | thermalSkip=").append(framesSkippedThermal)
        append(" | idleSkip=").append(framesSkippedIdle)
        append(" | lifeSkip=").append(framesSkippedLifecycle)
        append(" | intervalMs=").append(activeSamplingIntervalMs)
        append(" | voice=").append(voiceUiState.displayLabel)
        append(" | voiceThrottled=").append(narrationThrottledCount)
        append(" | lastMove=").append(lastAppliedMoveLabel)
        append(" | autoCommit=").append(autoMovesCommitted)
        append(" | autoPend=").append(autoMovesPendingManual)
        append(" | autoLowConf=").append(autoMoveLowConfidenceSkips)
        append(" | pgnMoves=").append(pgnMovesCount)
        append(" | broadcast=").append(broadcastMode.name)
        append(" | pushes=").append(broadcastPushCount)
        append(" | disk=").append(persistFramesToDisk)
        append(" | lastPause=").append(lastPauseReason ?: "-")
    }
}

/**
 * Clasifica luz muy baja vs caída brusca por mano para evitar falsos `PAUSED_OCCLUSION` en cuartos oscuros.
 */
object OtbLightingHeuristics {
    fun evaluate(meanLuma: Float, stdDev: Float, previousMeanLuma: Float?): Pair<Float, Boolean> {
        val sharpDrop = previousMeanLuma != null && (previousMeanLuma - meanLuma) >= 35f
        val confidence = when {
            meanLuma < 32f || meanLuma > 235f -> 0.35f
            stdDev < 12f -> 0.45f
            else -> (0.72f + (stdDev / 200f)).coerceIn(0.65f, 0.96f)
        }
        return confidence to sharpDrop
    }
}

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
    val activeQuad: BoardQuad? = null,
    val skipped: Boolean = false,
    val persistFramesToDisk: Boolean = false,
    val telemetry: OtbTelemetrySnapshot = OtbTelemetrySnapshot()
)

/**
 * Garantiza la liberación inmediata de cada `ImageProxy` / buffer de cámara en `finally`.
 */
inline fun <T> withTransientFrameBuffer(
    frameResource: AutoCloseable,
    block: () -> T
): T = try {
    block()
} finally {
    runCatching { frameResource.close() }
}

/**
 * Pipeline OTB en memoria optimizado térmicamente (AUT-20 / AUT-20-OPT):
 * - Nunca guarda fotografías por defecto (`persistFramesToDisk = false`).
 * - Muestreo adaptativo (`750 ms` reposo, `220 ms` cambio activo, `1500 ms` térmico/batería baja).
 * - Freno inmediato ante `CRITICAL`, pantalla apagada o salida de la vista de cámara.
 * - Puerta rápida por diferencia de luminancia antes de reevaluar las 64 casillas.
 * - Reutilización del último `BoardQuad` válido con tolerancia de deriva (`<= quadReuseDriftPx`).
 * - Cola corta/throttled (`narrationCooldownMs`) para narración de Reina sin bucles.
 */
class OtbCameraPipelineController(
    private val validator: OtbMoveValidator,
    private val stabilizationMs: Long = 500L,
    private val minConfidence: Float = 0.65f,
    val persistFramesToDisk: Boolean = false,
    val samplingConfig: OtbSamplingConfig = OtbSamplingConfig()
) {
    var status: OtbScannerStatus = OtbScannerStatus.IDLE
        private set

    private var cachedQuad: BoardQuad? = null
    private var stableSignature: String? = null
    private var pendingSignature: String? = null
    private var pendingSinceMs: Long = 0L
    private var lastMeanLuma: Float? = null
    private var lastEvaluatedMs: Long = Long.MIN_VALUE
    private var lastNarrationMs: Long = Long.MIN_VALUE
    private var lastActivityMs: Long = Long.MIN_VALUE

    @Volatile
    private var activeIdleAutoPauseMs: Long = samplingConfig.idleAutoPauseMs

    /**
     * Ajusta en caliente el tiempo de apagado automático por inactividad (`<= 0L` lo desactiva).
     */
    fun updateIdleAutoPauseMs(timeoutMs: Long) {
        activeIdleAutoPauseMs = timeoutMs.coerceAtLeast(0L)
    }

    fun idleAutoPauseMs(): Long = activeIdleAutoPauseMs

    /**
     * Registra interacción manual (arrastre de esquina, confirmar/deshacer) para reiniciar el reloj de inactividad.
     */
    fun noteUserActivity(timestampMs: Long) {
        lastActivityMs = timestampMs
    }

    // Contadores mínimos de telemetría exclusivamente en memoria
    private var framesEvaluated: Long = 0L
    private var framesSkippedIdle: Long = 0L
    private var framesSkippedMotionGate: Long = 0L
    private var framesSkippedThermal: Long = 0L
    private var framesSkippedLifecycle: Long = 0L
    private var quadReuses: Long = 0L
    private var lastPauseReason: String? = null
    private var narratedMovesCount: Long = 0L
    private var narrationThrottledCount: Long = 0L
    private var currentIntervalMs: Long = samplingConfig.idleIntervalMs

    fun startCalibration(): OtbPipelineResult {
        status = OtbScannerStatus.CALIBRATING_CORNERS
        cachedQuad = null
        stableSignature = null
        pendingSignature = null
        lastMeanLuma = null
        lastEvaluatedMs = Long.MIN_VALUE
        lastActivityMs = Long.MIN_VALUE
        lastPauseReason = null
        currentIntervalMs = samplingConfig.activeIntervalMs
        return buildResult("Alinea las 4 esquinas del tablero físico en la guía de cámara.")
    }

    /**
     * Cierra limpiamente la sesión de cámara (`CameraX`) y libera cachés en memoria.
     */
    fun onCloseCameraSession(): OtbPipelineResult = stop("Sesión CameraX cerrada y buffers liberados.")

    fun stop(reason: String = "Escáner OTB detenido."): OtbPipelineResult {
        status = OtbScannerStatus.IDLE
        cachedQuad = null
        stableSignature = null
        pendingSignature = null
        lastMeanLuma = null
        lastEvaluatedMs = Long.MIN_VALUE
        lastActivityMs = Long.MIN_VALUE
        lastPauseReason = reason
        currentIntervalMs = samplingConfig.idleIntervalMs
        return buildResult(reason)
    }

    fun telemetrySnapshot(): OtbTelemetrySnapshot = OtbTelemetrySnapshot(
        framesEvaluated = framesEvaluated,
        framesSkippedIdle = framesSkippedIdle,
        framesSkippedMotionGate = framesSkippedMotionGate,
        framesSkippedThermal = framesSkippedThermal,
        framesSkippedLifecycle = framesSkippedLifecycle,
        quadReuses = quadReuses,
        lastPauseReason = lastPauseReason,
        boardQuadCached = cachedQuad != null,
        activeSamplingIntervalMs = currentIntervalMs,
        narratedMovesCount = narratedMovesCount,
        narrationThrottledCount = narrationThrottledCount,
        persistFramesToDisk = persistFramesToDisk
    )

    fun onFrame(obs: OtbFrameObservation): OtbPipelineResult {
        if (status == OtbScannerStatus.IDLE) {
            return buildResult("Inicia el escáner para observar.", skipped = true)
        }
        if (status == OtbScannerStatus.PAUSED_IDLE) {
            return buildResult("Cámara pausada por inactividad; pulsa «Reanudar cámara».", skipped = true)
        }

        // 1. Control de ciclo de vida (pantalla apagada / salida de la vista de cámara)
        if (!obs.lifecycle.cameraScreenActive || !obs.lifecycle.screenInteractive) {
            framesSkippedLifecycle++
            pendingSignature = null
            status = OtbScannerStatus.PAUSED_LIFECYCLE
            lastPauseReason = if (!obs.lifecycle.screenInteractive) "Pantalla apagada" else "Vista de cámara inactiva"
            return buildResult("Pausado: $lastPauseReason.", skipped = true)
        }

        // 2. Freno térmico crítico
        if (obs.lifecycle.thermalLevel == OtbThermalLevel.CRITICAL) {
            framesSkippedThermal++
            pendingSignature = null
            status = OtbScannerStatus.PAUSED_THERMAL
            lastPauseReason = "Presión térmica crítica"
            currentIntervalMs = samplingConfig.thermalThrottledIntervalMs
            return buildResult("Pausado temporalmente por temperatura alta del dispositivo.", skipped = true)
        }

        // 2b. Apagado automático por inactividad prolongada (configurable; <= 0L desactivado)
        val idleLimitMs = activeIdleAutoPauseMs
        if (idleLimitMs > 0L &&
            status == OtbScannerStatus.OBSERVING &&
            !obs.handOccluded &&
            pendingSignature == null &&
            stableSignature != null &&
            obs.occupancySignature == stableSignature &&
            lastActivityMs != Long.MIN_VALUE &&
            (obs.timestampMs - lastActivityMs) >= idleLimitMs
        ) {
            pendingSignature = null
            status = OtbScannerStatus.PAUSED_IDLE
            lastPauseReason = "Inactividad prolongada"
            currentIntervalMs = samplingConfig.idleIntervalMs
            return buildResult("Cámara pausada por inactividad; pulsa «Reanudar cámara».", skipped = true)
        }

        // 3. Intervalo adaptativo de muestreo
        val thermalThrottled = obs.lifecycle.thermalLevel == OtbThermalLevel.ELEVATED || obs.lifecycle.lowBattery
        currentIntervalMs = when {
            thermalThrottled -> samplingConfig.thermalThrottledIntervalMs
            pendingSignature != null || status == OtbScannerStatus.CALIBRATING_CORNERS -> samplingConfig.activeIntervalMs
            else -> samplingConfig.idleIntervalMs
        }

        val hasPriorEval = lastEvaluatedMs != Long.MIN_VALUE
        val isChangePending = pendingSignature != null
        // No omitir si se detecta oclusión de mano (pausa inmediata prioritaria) o transición de estado
        if (!obs.handOccluded &&
            hasPriorEval &&
            !isChangePending &&
            obs.occupancySignature == stableSignature &&
            (obs.timestampMs - lastEvaluatedMs) < currentIntervalMs
        ) {
            if (thermalThrottled) framesSkippedThermal++ else framesSkippedIdle++
            return buildResult("Fotograma omitido por muestreo adaptativo.", skipped = true)
        }

        // 4. Pausa inmediata por oclusión de mano
        if (obs.handOccluded) {
            lastEvaluatedMs = obs.timestampMs
            lastActivityMs = obs.timestampMs
            framesEvaluated++
            status = OtbScannerStatus.PAUSED_OCCLUSION
            pendingSignature = null
            lastPauseReason = "Mano detectada sobre el tablero"
            return buildResult("Mano detectada sobre el tablero; esperando a que se despeje.")
        }

        // 5. Reutilización del último BoardQuad válido cuando la cámara permanece fija
        val resolvedQuad = resolveQuadWithReuse(obs.quad)
        if (resolvedQuad == null || obs.confidence < minConfidence) {
            lastEvaluatedMs = obs.timestampMs
            framesEvaluated++
            status = OtbScannerStatus.PAUSED_LOW_CONFIDENCE
            pendingSignature = null
            lastPauseReason = "Confianza baja o esquinas no válidas"
            return buildResult("Confianza baja o esquinas no válidas; mejora luz o ángulo (45°–85°).")
        }

        // 6. Puerta rápida de luminancia (si ya hay estado estable y no hay cambio pendiente)
        val prevLuma = lastMeanLuma
        if (status == OtbScannerStatus.OBSERVING &&
            stableSignature != null &&
            pendingSignature == null &&
            obs.meanLuma != null &&
            prevLuma != null &&
            obs.occupancySignature == stableSignature &&
            abs(obs.meanLuma - prevLuma) < samplingConfig.lumaDiffThreshold
        ) {
            lastEvaluatedMs = obs.timestampMs
            framesSkippedMotionGate++
            return buildResult("Sin cambio relevante de luminancia (puerta rápida).", skipped = true)
        }

        lastEvaluatedMs = obs.timestampMs
        obs.meanLuma?.let { lastMeanLuma = it }
        framesEvaluated++
        status = OtbScannerStatus.OBSERVING
        lastPauseReason = null

        val currentStable = stableSignature
        if (currentStable == null) {
            stableSignature = obs.occupancySignature
            lastActivityMs = obs.timestampMs
            currentIntervalMs = samplingConfig.idleIntervalMs
            return buildResult("Posición inicial calibrada en memoria.")
        }

        if (obs.occupancySignature == currentStable) {
            pendingSignature = null
            if (lastActivityMs == Long.MIN_VALUE) lastActivityMs = obs.timestampMs
            currentIntervalMs = if (thermalThrottled) samplingConfig.thermalThrottledIntervalMs else samplingConfig.idleIntervalMs
            return buildResult("Tablero estable.")
        }

        if (pendingSignature != obs.occupancySignature) {
            pendingSignature = obs.occupancySignature
            pendingSinceMs = obs.timestampMs
            lastActivityMs = obs.timestampMs
            currentIntervalMs = if (thermalThrottled) samplingConfig.thermalThrottledIntervalMs else samplingConfig.activeIntervalMs
            return buildResult("Estabilizando posible jugada…")
        }

        val elapsed = obs.timestampMs - pendingSinceMs
        if (elapsed < stabilizationMs) {
            return buildResult("Estabilizando (${elapsed} ms / $stabilizationMs ms)…")
        }

        val validated = validator.validateCandidateTransition(
            previousSignature = currentStable,
            newSignature = obs.occupancySignature,
            confidence = obs.confidence
        )
        pendingSignature = null
        currentIntervalMs = if (thermalThrottled) samplingConfig.thermalThrottledIntervalMs else samplingConfig.idleIntervalMs

        return if (validated != null) {
            stableSignature = obs.occupancySignature
            lastActivityMs = obs.timestampMs
            // Cola corta / throttle para narración de Reina (evitar bucles repetitivos)
            val canNarrateNow = lastNarrationMs == Long.MIN_VALUE ||
                (obs.timestampMs - lastNarrationMs) >= samplingConfig.narrationCooldownMs
            if (canNarrateNow) {
                lastNarrationMs = obs.timestampMs
                narratedMovesCount++
                buildResult("Jugada validada: ${validated.san}.", moveToNarrate = validated)
            } else {
                narrationThrottledCount++
                buildResult("Jugada validada (${validated.san}); narración diferida por enfriamiento.", moveToNarrate = null)
            }
        } else {
            status = OtbScannerStatus.PAUSED_LOW_CONFIDENCE
            lastPauseReason = "Cambio no válido según reglas"
            buildResult("Cambio no válido según las reglas; verifica la posición.")
        }
    }

    private fun resolveQuadWithReuse(incoming: BoardQuad?): BoardQuad? {
        val current = cachedQuad
        if (incoming == null) {
            return current
        }
        if (!incoming.isValidQuad()) {
            return null
        }
        if (current != null && current.maxCornerDriftFrom(incoming) <= samplingConfig.quadReuseDriftPx) {
            quadReuses++
            return current
        }
        cachedQuad = incoming
        return incoming
    }

    private fun buildResult(
        detail: String,
        moveToNarrate: OtbValidatedMove? = null,
        skipped: Boolean = false
    ): OtbPipelineResult = OtbPipelineResult(
        status = status,
        detail = detail,
        moveToNarrate = moveToNarrate,
        activeQuad = cachedQuad,
        skipped = skipped,
        persistFramesToDisk = persistFramesToDisk,
        telemetry = telemetrySnapshot()
    )
}
