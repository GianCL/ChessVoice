package com.chessvoice.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.BuildConfig
import com.chessvoice.app.otb.LiteRtOtbModelRunner
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardQuad
import com.chessvoice.core.data.OtbAutoBoardDetector
import com.chessvoice.core.data.OtbAutoCommitOutcomeKind
import com.chessvoice.core.data.OtbAutoMoveCoordinator
import com.chessvoice.core.data.OtbBoardCalibrationState
import com.chessvoice.core.data.OtbBroadcastConfig
import com.chessvoice.core.data.OtbBroadcastMode
import com.chessvoice.core.data.OtbCameraPipelineController
import com.chessvoice.core.data.OtbClassifierBackendKind
import com.chessvoice.core.data.OtbClassifierMoveProvider
import com.chessvoice.core.data.OtbFrameObservation
import com.chessvoice.core.data.OtbLichessBroadcaster
import com.chessvoice.core.data.OtbLifecycleContext
import com.chessvoice.core.data.OtbLightingHeuristics
import com.chessvoice.core.data.OtbPgnRecorder
import com.chessvoice.core.data.OtbPipelineResult
import com.chessvoice.core.data.OtbRejectionReason
import com.chessvoice.core.data.OtbSamplingConfig
import com.chessvoice.core.data.OtbScannerStatus
import com.chessvoice.core.data.OtbSquareCrop
import com.chessvoice.core.data.OtbSquareCropper
import com.chessvoice.core.data.OtbStabilizedFrame
import com.chessvoice.core.data.OptionalModelOtbPieceClassifier
import com.chessvoice.core.data.OtbThermalLevel
import com.chessvoice.core.data.OtbValidatedMove
import com.chessvoice.core.data.OtbVoiceCooldownGate
import com.chessvoice.core.data.OtbVoiceUiState
import com.chessvoice.core.data.PieceSetId
import com.chessvoice.core.data.Point2D
import com.chessvoice.core.data.withTransientFrameBuffer
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Vista de laboratorio **Tablero físico (Beta)** (`AUT-20-CAMERAX-UI` / `AUT-20-QA-CAMPO` /
 * `AUT-20-BROADCAST-LAB` / `AUT-20-AUTO-BOARD-LAB`).
 *
 * - Detección automática `OtbAutoBoardDetector` en memoria (`AUTO_LOCKED` / `SEARCHING` / `MANUAL_OVERRIDE`)
 *   con respaldo manual inmediato al arrastrar cualquier esquina.
 * - Tablero visible en vivo (`ChessBoardView`) sincronizado *antes* de actualizar PGN y narración de Reina.
 * - Deshacer última revierte tablero + PGN y cancela cualquier push de Lichess pendiente.
 * - `persistFramesToDisk = false`, `HAS_MEDIA_PROJECTION = false`, `clearSecrets()` en `onDispose`.
 */
@Composable
fun OtbCameraScreen(
    boardPalette: BoardPalette = AppPreferences().toBoardPalette(),
    pieceSet: PieceSetId = PieceSetId.CBURNETT,
    configuredModelPath: String = "",
    sharedClock: com.chessvoice.core.chess.ChessClockState? = null,
    onOpenFullClock: () -> Unit = {},
    onToggleClockPause: () -> Unit = {},
    onBack: () -> Unit,
    onSpeakValidatedMove: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val cornerTouchRadiusPx = with(LocalDensity.current) { 36.dp.toPx() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraActive by remember { mutableStateOf(true) }
    var idleAutoPauseMs by remember { mutableLongStateOf(OtbSamplingConfig.DEFAULT_IDLE_AUTO_PAUSE_MS) }
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }
    val viewSizeRef = remember { AtomicReference(IntSize(1, 1)) }
    var normCorners by remember { mutableStateOf(defaultNormalizedQuad()) }
    val normCornersRef = remember { AtomicReference(defaultNormalizedQuad()) }
    val prevMeanLumaRef = remember { AtomicReference<Float?>(null) }
    var draggingCornerIdx by remember { mutableIntStateOf(-1) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var bannerIsPositive by remember { mutableStateOf(true) }

    // Interruptor Auto-tablero activo por defecto en laboratorio.
    var autoBoardEnabled by remember { mutableStateOf(BuildConfig.ENABLE_OTB_CAMERA_LAB) }
    val autoBoardEnabledRef = remember { AtomicReference(BuildConfig.ENABLE_OTB_CAMERA_LAB) }
    val autoDetector = remember {
        OtbAutoBoardDetector().also { it.setAutoEnabled(BuildConfig.ENABLE_OTB_CAMERA_LAB) }
    }
    var calibrationState by remember { mutableStateOf(autoDetector.state) }
    var autoBoardLocks by remember { mutableLongStateOf(0L) }
    var autoBoardResets by remember { mutableLongStateOf(0L) }

    // Interruptor Auto-anotar jugadas (activo por defecto en ENABLE_OTB_CAMERA_LAB)
    var autoCommitEnabled by remember { mutableStateOf(BuildConfig.ENABLE_OTB_CAMERA_LAB) }
    var showLabSimulatorSection by remember { mutableStateOf(false) }
    var autoMovesCommitted by remember { mutableLongStateOf(0L) }
    var autoMovesPendingManual by remember { mutableLongStateOf(0L) }
    var autoMoveLowConfidenceSkips by remember { mutableLongStateOf(0L) }
    val wasOccludedRef = remember { AtomicReference(false) }
    val lastPipelineStatusRef = remember { AtomicReference(OtbScannerStatus.IDLE) }

    // Interruptores de flujo OTB (todos apagados por defecto hasta calibrar esquinas).
    var voiceEnabled by remember { mutableStateOf(false) }
    var recordPgnEnabled by remember { mutableStateOf(false) }
    var broadcastEnabled by remember { mutableStateOf(false) }
    var broadcastMode by remember { mutableStateOf(OtbBroadcastMode.DRY_RUN) }
    var roundIdInput by remember { mutableStateOf("") }
    var tokenInput by remember { mutableStateOf("") }

    val voiceEnabledRef = remember { AtomicReference(false) }
    val recordPgnEnabledRef = remember { AtomicReference(false) }
    val broadcastEnabledRef = remember { AtomicReference(false) }
    val pgnRecorder = remember { OtbPgnRecorder(persistFramesToDisk = false) }
    val broadcaster = remember { OtbLichessBroadcaster() }
    val voiceCooldownGate = remember { OtbVoiceCooldownGate(OtbSamplingConfig().narrationCooldownMs) }
    // Cargador condicional: usa LiteRtOtbModelRunner (ELF 16 KiB) con respaldo automático HEURISTIC si falta modelo local.
    val pieceClassifier = remember(configuredModelPath, context) {
        val effectiveModelPath = configuredModelPath.ifBlank {
            LiteRtOtbModelRunner.defaultLabModelPath(context)
        }
        OptionalModelOtbPieceClassifier(
            batchRunner = LiteRtOtbModelRunner(
                LiteRtOtbModelRunner.defaultDescriptor(effectiveModelPath)
            )
        )
    }
    val classifierMoveProvider = remember {
        OtbClassifierMoveProvider(
            pgnRecorder = pgnRecorder,
            classifier = pieceClassifier,
            cropper = OtbSquareCropper(patchSize = 8)
        )
    }
    var lastSquareConfidence by remember { mutableStateOf(0f) }
    var highConfSquaresCount by remember { mutableIntStateOf(0) }
    var lastRejectReason by remember { mutableStateOf(OtbRejectionReason.NONE) }
    var lastPredictMs by remember { mutableLongStateOf(0L) }
    val autoMoveCoordinator = remember {
        OtbAutoMoveCoordinator(
            pgnRecorder = pgnRecorder,
            broadcaster = broadcaster,
            voiceCooldownGate = voiceCooldownGate,
            candidateSource = classifierMoveProvider,
            autoCommitConfidenceThreshold = 0.85f
        ).also { it.autoCommitEnabled = BuildConfig.ENABLE_OTB_CAMERA_LAB }
    }

    // Estado sincronizado del tablero visible en sesión OTB
    var sessionBoard by remember { mutableStateOf(pgnRecorder.currentBoard()) }
    var sessionLastMove by remember { mutableStateOf(pgnRecorder.lastMove()) }
    var lastAppliedMoveLabel by remember { mutableStateOf("—") }
    var voiceUiState by remember { mutableStateOf(OtbVoiceUiState.SILENCE) }
    var voiceCooldownNonce by remember { mutableIntStateOf(0) }

    var pendingCandidate by remember { mutableStateOf<OtbValidatedMove?>(null) }
    var pgnMovesCount by remember { mutableIntStateOf(0) }
    var lastSan by remember { mutableStateOf<String?>(null) }
    var broadcastPushCount by remember { mutableLongStateOf(0L) }
    var lastBroadcastStatus by remember { mutableStateOf("Inactivo") }
    var voiceThrottledUiCount by remember { mutableLongStateOf(0L) }

    // Buffer compacto reutilizable en memoria para muestreo Y reducido (cero escritura a disco).
    val lumaWorkBuffer = remember { ByteArray(64 * 48) }

    val broadcastExecutor = remember { Executors.newSingleThreadExecutor() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val previewViewRef = remember { AtomicReference<PreviewView?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val pendingRebindRef = remember { AtomicReference<Runnable?>(null) }
    val isDisposedRef = remember { AtomicBoolean(false) }
    val isCameraBoundRef = remember { AtomicBoolean(false) }
    val lastUnbindAtMsRef = remember { AtomicLong(0L) }
    val cameraRebindCooldownMs = 320L

    val pipeline = remember {
        OtbCameraPipelineController(
            validator = pgnRecorder.createMoveValidator(),
            stabilizationMs = 500L,
            minConfidence = 0.65f,
            persistFramesToDisk = false,
            samplingConfig = OtbSamplingConfig()
        ).also { it.startCalibration() }
    }

    var latestResult by remember {
        mutableStateOf(
            OtbPipelineResult(
                status = pipeline.status,
                detail = "Alinea las 4 esquinas o deja actuar a Auto-tablero.",
                persistFramesToDisk = false,
                telemetry = pipeline.telemetrySnapshot()
            )
        )
    }

    // Devuelve automáticamente el indicador de voz de COOLDOWN -> LISTA tras los 1200 ms.
    LaunchedEffect(voiceCooldownNonce, voiceEnabled) {
        voiceUiState = voiceCooldownGate.uiState(voiceEnabled)
        if (voiceUiState == OtbVoiceUiState.COOLDOWN) {
            delay(OtbSamplingConfig().narrationCooldownMs + 50L)
            voiceUiState = voiceCooldownGate.uiState(voiceEnabled)
        }
    }

    fun syncBroadcastConfig(
        enabled: Boolean = broadcastEnabled,
        mode: OtbBroadcastMode = broadcastMode,
        roundId: String = roundIdInput,
        token: String = tokenInput
    ) {
        val effectiveMode = if (!enabled) OtbBroadcastMode.OFF else mode
        broadcaster.updateConfig(
            OtbBroadcastConfig(
                mode = effectiveMode,
                roundId = roundId,
                apiToken = token
            )
        )
        lastBroadcastStatus = broadcaster.lastStatus
        broadcastPushCount = broadcaster.pushCount
    }

    fun speakWithCooldown(spoken: String) {
        if (!voiceEnabledRef.get()) {
            voiceUiState = OtbVoiceUiState.SILENCE
            return
        }
        if (voiceCooldownGate.tryAcquire()) {
            onSpeakValidatedMove(spoken)
            voiceCooldownNonce++
        }
        voiceUiState = voiceCooldownGate.uiState(voiceEnabledRef.get())
        voiceThrottledUiCount = voiceCooldownGate.throttledCount
    }

    fun pushPgnIfBroadcastEnabled(pgn: String, moves: Int) {
        if (!broadcastEnabled) return
        val effectiveMode = broadcastMode
        broadcaster.updateConfig(
            OtbBroadcastConfig(
                mode = effectiveMode,
                roundId = roundIdInput,
                apiToken = tokenInput
            )
        )
        broadcastExecutor.execute {
            val res = broadcaster.enqueueAndPush(pgn = pgn, moveCount = moves)
            mainExecutor.execute {
                broadcastPushCount = broadcaster.pushCount
                lastBroadcastStatus = res.summary
            }
        }
    }

    fun applyBoardSnapshotAndPgn(spokenText: String?, sanLabel: String?) {
        // 1. Actualizar siempre tablero visible en memoria *antes* de exportar PGN / narrar.
        sessionBoard = pgnRecorder.currentBoard()
        sessionLastMove = pgnRecorder.lastMove()
        pgnMovesCount = pgnRecorder.moveCount()
        lastSan = pgnRecorder.lastSan()
        lastAppliedMoveLabel = if (sanLabel != null) {
            if (!spokenText.isNullOrBlank()) "$sanLabel · $spokenText" else sanLabel
        } else {
            "—"
        }
    }

    fun confirmPendingMove() {
        val candidate = pendingCandidate ?: run {
            bannerMessage = "Sin jugada candidata. Usa «Simular jugada» para probar el flujo."
            bannerIsPositive = false
            return
        }
        // Validación obligatoria a través de OtbMoveValidator antes de aplicar o narrar.
        val validator = pgnRecorder.createMoveValidator()
        val revalidated = validator.validateCandidateTransition(
            previousSignature = pgnRecorder.currentFen(),
            newSignature = candidate.uci,
            confidence = candidate.confidence
        )
        if (revalidated == null) {
            pendingCandidate = null
            bannerMessage = "La jugada ${candidate.san} ya no es legal en la posición."
            bannerIsPositive = false
            return
        }
        val recorded = pgnRecorder.recordValidatedMove(revalidated) ?: run {
            pendingCandidate = null
            bannerMessage = "No se pudo aplicar ${revalidated.san} al tablero."
            bannerIsPositive = false
            return
        }
        pendingCandidate = null

        // 1. Actualizar tablero visible antes de PGN y voz.
        applyBoardSnapshotAndPgn(revalidated.spokenSpanish, recorded.san)

        // 2. Disparar narración de Reina (respeta cooldown de 1200 ms).
        speakWithCooldown(revalidated.spokenSpanish)

        // 3. Exportar PGN en memoria y encolar Lichess (DRY_RUN por defecto).
        if (recordPgnEnabled || broadcastEnabled) {
            val currentPgn = pgnRecorder.exportPgn()
            if (broadcastEnabled) {
                pushPgnIfBroadcastEnabled(currentPgn, pgnMovesCount)
            }
        }
        val pgnTag = if (recordPgnEnabled) " · PGN #$pgnMovesCount" else ""
        bannerMessage = "Confirmada: ${recorded.san} (${revalidated.spokenSpanish})$pgnTag"
        bannerIsPositive = true
    }

    fun cancelPendingCameraRebind() {
        pendingRebindRef.getAndSet(null)?.let { mainHandler.removeCallbacks(it) }
    }

    fun unbindCameraSafely() {
        cancelPendingCameraRebind()
        if (isCameraBoundRef.getAndSet(false)) {
            runCatching { cameraProviderRef.get()?.unbindAll() }
            lastUnbindAtMsRef.set(SystemClock.elapsedRealtime())
        }
    }

    fun bindCameraSession(pv: PreviewView) {
        if (isDisposedRef.get()) return
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (isDisposedRef.get() || !cameraActive) return@addListener
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@addListener
            val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            cameraProviderRef.set(provider)
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(320, 240),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                withTransientFrameBuffer(imageProxy) {
                    val curStatus = pipeline.status
                    val skipClassifierNow = curStatus == OtbScannerStatus.PAUSED_THERMAL ||
                        curStatus == OtbScannerStatus.PAUSED_LIFECYCLE ||
                        curStatus == OtbScannerStatus.PAUSED_IDLE ||
                        curStatus == OtbScannerStatus.IDLE
                    val obs = analyzeFrameSafely(
                        imageProxy = imageProxy,
                        normQuad = normCornersRef.get(),
                        prevMeanLumaRef = prevMeanLumaRef,
                        lumaWorkBuffer = lumaWorkBuffer,
                        autoDetector = autoDetector,
                        autoEnabled = autoBoardEnabledRef.get(),
                        viewSize = viewSizeRef.get(),
                        classifierMoveProvider = classifierMoveProvider,
                        calibrationStateHint = autoDetector.state,
                        skipClassifier = skipClassifierNow,
                        context = context
                    )
                    val autoSnap = obs.autoSnapshot
                    val activeObs = obs.observation
                    val res = pipeline.onFrame(activeObs)
                    mainExecutor.execute {
                        latestResult = res
                        if (res.status == OtbScannerStatus.PAUSED_IDLE) {
                            lastPredictMs = 0L
                            cameraActive = false
                            unbindCameraSafely()
                            bannerMessage = "Cámara pausada por inactividad. Pulsa «Reanudar cámara»."
                            bannerIsPositive = false
                        } else if (res.status == OtbScannerStatus.PAUSED_THERMAL ||
                            res.status == OtbScannerStatus.PAUSED_LIFECYCLE
                        ) {
                            lastPredictMs = 0L
                        } else {
                            lastPredictMs = classifierMoveProvider.lastPredictDurationMs
                        }
                        lastSquareConfidence = classifierMoveProvider.lastSquareConfidence
                        highConfSquaresCount = classifierMoveProvider.highConfidenceSquaresCount
                        if (classifierMoveProvider.lastRejectionReason != OtbRejectionReason.NONE) {
                            lastRejectReason = classifierMoveProvider.lastRejectionReason
                        }
                        if (autoSnap != null) {
                            calibrationState = autoSnap.state
                            autoBoardLocks = autoSnap.autoBoardLocks
                            autoBoardResets = autoSnap.autoBoardResets
                            val lockedQ = autoSnap.takeIf { it.state == OtbBoardCalibrationState.AUTO_LOCKED }?.quad
                            if (lockedQ != null) {
                                val updated = listOf(lockedQ.topLeft, lockedQ.topRight, lockedQ.bottomRight, lockedQ.bottomLeft)
                                normCorners = updated
                                normCornersRef.set(updated)
                            }
                        }
                        val prevStatus = lastPipelineStatusRef.getAndSet(res.status)
                        if (res.status == OtbScannerStatus.PAUSED_OCCLUSION) {
                            wasOccludedRef.set(true)
                        }
                        val justExitedOcclusion = prevStatus == OtbScannerStatus.PAUSED_OCCLUSION &&
                            res.status == OtbScannerStatus.OBSERVING
                        val activeQ = res.activeQuad
                        if ((justExitedOcclusion || res.moveToNarrate != null) &&
                            activeQ != null &&
                            autoMoveCoordinator.autoCommitEnabled
                        ) {
                            val stabilized = OtbStabilizedFrame(
                                boardQuad = activeQ,
                                calibrationState = calibrationState,
                                previousSignature = pgnRecorder.currentFen(),
                                currentSignature = activeObs.occupancySignature,
                                wasRecentlyOccluded = wasOccludedRef.getAndSet(false),
                                timestampMs = activeObs.timestampMs
                            )
                            val autoOutcome = autoMoveCoordinator.onStabilizedFrame(
                                frame = stabilized,
                                voiceEnabled = voiceEnabledRef.get(),
                                recordPgnEnabled = recordPgnEnabledRef.get(),
                                broadcastEnabled = broadcastEnabledRef.get(),
                                autoEnqueueBroadcast = false
                            )
                            autoMovesCommitted = autoMoveCoordinator.autoMovesCommitted
                            autoMovesPendingManual = autoMoveCoordinator.autoMovesPendingManual
                            autoMoveLowConfidenceSkips = autoMoveCoordinator.autoMoveLowConfidenceSkips
                            lastRejectReason = autoMoveCoordinator.lastRejectionReason
                            when (autoOutcome.kind) {
                                OtbAutoCommitOutcomeKind.COMMITTED -> {
                                    pendingCandidate = null
                                    applyBoardSnapshotAndPgn(autoOutcome.spokenText, autoOutcome.recordedSan)
                                    val spoken = autoOutcome.spokenText
                                    if (autoOutcome.shouldSpeak && spoken != null) {
                                        onSpeakValidatedMove(spoken)
                                        voiceCooldownNonce++
                                    }
                                    voiceUiState = voiceCooldownGate.uiState(voiceEnabledRef.get())
                                    voiceThrottledUiCount = voiceCooldownGate.throttledCount
                                    autoOutcome.pgn?.let { pushPgnIfBroadcastEnabled(it, pgnMovesCount) }
                                    bannerMessage = autoOutcome.detail
                                    bannerIsPositive = true
                                }
                                OtbAutoCommitOutcomeKind.PENDING_MANUAL -> {
                                    pendingCandidate = autoOutcome.candidate
                                    bannerMessage = autoOutcome.detail
                                    bannerIsPositive = false
                                }
                                else -> {
                                    res.moveToNarrate?.let { mv ->
                                        pendingCandidate = mv
                                        bannerMessage = "Candidata detectada: ${mv.san} (${mv.spokenSpanish})."
                                        bannerIsPositive = true
                                    }
                                }
                            }
                        } else {
                            res.moveToNarrate?.let { mv ->
                                pendingCandidate = mv
                                bannerMessage = "Candidata detectada: ${mv.san} (${mv.spokenSpanish})."
                                bannerIsPositive = true
                            }
                        }
                    }
                }
            }
            runCatching {
                if (isCameraBoundRef.getAndSet(false)) {
                    provider.unbindAll()
                }
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                isCameraBoundRef.set(true)
            }
        }, mainExecutor)
    }

    /**
     * Serializa el re-bind de `CameraX` tras `unbindAll()` para evitar contenciones
     * de `CameraDeviceImpl.close()` (224–310 ms) al reanudar rápido con `am start`.
     */
    fun scheduleBindCameraSession(pv: PreviewView) {
        cancelPendingCameraRebind()
        val elapsedSinceUnbind = SystemClock.elapsedRealtime() - lastUnbindAtMsRef.get()
        val delayMs = if (lastUnbindAtMsRef.get() == 0L) 0L else (cameraRebindCooldownMs - elapsedSinceUnbind).coerceAtLeast(0L)
        val task = Runnable {
            pendingRebindRef.set(null)
            if (!isDisposedRef.get() && hasCameraPermission && cameraActive &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            ) {
                bindCameraSession(pv)
            }
        }
        pendingRebindRef.set(task)
        if (delayMs == 0L) {
            mainHandler.post(task)
        } else {
            mainHandler.postDelayed(task, delayMs)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraActive = true
            prevMeanLumaRef.set(null)
            latestResult = pipeline.startCalibration()
            previewViewRef.get()?.let { scheduleBindCameraSession(it) }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    val pausedRes = pipeline.onFrame(
                        OtbFrameObservation(
                            quad = null,
                            confidence = 0f,
                            handOccluded = false,
                            occupancySignature = "",
                            timestampMs = System.currentTimeMillis(),
                            lifecycle = OtbLifecycleContext(cameraScreenActive = false, screenInteractive = false)
                        )
                    )
                    latestResult = pausedRes
                    lastPredictMs = 0L
                    unbindCameraSafely()
                }
                Lifecycle.Event.ON_RESUME -> {
                    val needsRebind = pipeline.status == OtbScannerStatus.PAUSED_LIFECYCLE || !isCameraBoundRef.get()
                    if (hasCameraPermission && cameraActive && needsRebind) {
                        prevMeanLumaRef.set(null)
                        latestResult = pipeline.startCalibration()
                        previewViewRef.get()?.let { scheduleBindCameraSession(it) }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposedRef.set(true)
            lifecycleOwner.lifecycle.removeObserver(observer)
            unbindCameraSafely()
            latestResult = pipeline.onCloseCameraSession()
            tokenInput = ""
            broadcaster.clearSecrets()
            pieceClassifier.close()
            analysisExecutor.shutdown()
            broadcastExecutor.shutdown()
        }
    }

    val statusColor = when (latestResult.status) {
        OtbScannerStatus.OBSERVING -> ChessVoiceColors.AccentEmerald
        OtbScannerStatus.CALIBRATING_CORNERS,
        OtbScannerStatus.PAUSED_OCCLUSION,
        OtbScannerStatus.PAUSED_LOW_CONFIDENCE,
        OtbScannerStatus.PAUSED_THERMAL,
        OtbScannerStatus.PAUSED_LIFECYCLE,
        OtbScannerStatus.PAUSED_IDLE -> ChessVoiceColors.AccentGold
        OtbScannerStatus.IDLE -> ChessVoiceColors.TextSecondary
    }

    val calibColor = when (calibrationState) {
        OtbBoardCalibrationState.AUTO_LOCKED -> ChessVoiceColors.AccentEmerald
        OtbBoardCalibrationState.SEARCHING -> ChessVoiceColors.AccentCyan
        OtbBoardCalibrationState.MANUAL_OVERRIDE -> ChessVoiceColors.AccentGold
    }

    val effectiveBroadcastMode = if (broadcastEnabled) broadcastMode else OtbBroadcastMode.OFF
    val tel = latestResult.telemetry.copy(
        narrationThrottledCount = latestResult.telemetry.narrationThrottledCount + voiceThrottledUiCount,
        pgnMovesCount = pgnMovesCount,
        broadcastMode = effectiveBroadcastMode,
        broadcastPushCount = broadcastPushCount,
        lastBroadcastStatus = lastBroadcastStatus,
        calibrationState = calibrationState,
        autoBoardLocks = autoBoardLocks,
        autoBoardResets = autoBoardResets,
        lastAppliedMoveLabel = lastAppliedMoveLabel,
        voiceUiState = voiceUiState,
        autoMovesCommitted = autoMovesCommitted,
        autoMovesPendingManual = autoMovesPendingManual,
        autoMoveLowConfidenceSkips = autoMoveLowConfidenceSkips,
        classifierBackend = classifierMoveProvider.backendKind,
        lastSquareConfidence = lastSquareConfidence,
        highConfSquaresCount = highConfSquaresCount,
        lastRejectReason = lastRejectReason,
        lastPredictMs = lastPredictMs
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    unbindCameraSafely()
                    pipeline.onCloseCameraSession()
                    tokenInput = ""
                    broadcaster.clearSecrets()
                    onBack()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tablero físico (Beta)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${calibrationState.displayLabel} · Voz ${voiceUiState.displayLabel} · Lichess ${effectiveBroadcastMode.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    val report = tel.toCompactQaReport(latestResult.status)
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("OTB Telemetry", report))
                    bannerMessage = "Telemetría copiada al portapapeles."
                    bannerIsPositive = true
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar telemetría",
                    tint = ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Mini-barra desacoplada del reloj 7-segmentos (no corta PAUSED_IDLE ni pierde turno/incremento)
        if (sharedClock != null) {
            OtbMiniClockStrip(
                clock = sharedClock,
                onOpenFullClock = onOpenFullClock,
                onTogglePause = onToggleClockPause,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }

        // Vista previa de cámara + guía 4 esquinas 8×8
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .heightIn(min = 175.dp)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(1.5.dp, calibColor.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                .onSizeChanged {
                    viewSize = it
                    viewSizeRef.set(it)
                }
                .pointerInput(cornerTouchRadiusPx) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = viewSize.width.coerceAtLeast(1).toFloat()
                            val h = viewSize.height.coerceAtLeast(1).toFloat()
                            var bestIdx = -1
                            var bestDist = cornerTouchRadiusPx
                            normCorners.forEachIndexed { idx, pt ->
                                val d = hypot(start.x - pt.x * w, start.y - pt.y * h)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestIdx = idx
                                }
                            }
                            draggingCornerIdx = bestIdx
                        },
                        onDragEnd = { draggingCornerIdx = -1 },
                        onDragCancel = { draggingCornerIdx = -1 },
                        onDrag = { change, _ ->
                            val idx = draggingCornerIdx
                            if (idx in 0..3) {
                                change.consume()
                                val w = viewSize.width.coerceAtLeast(1).toFloat()
                                val h = viewSize.height.coerceAtLeast(1).toFloat()
                                val nx = (change.position.x / w).coerceIn(0.03f, 0.97f)
                                val ny = (change.position.y / h).coerceIn(0.03f, 0.97f)
                                val updated = normCorners.toMutableList().also { it[idx] = Point2D(nx, ny) }
                                normCorners = updated
                                normCornersRef.set(updated)
                                // Respaldo manual inmediato: cambia a MANUAL_OVERRIDE sin perder PGN.
                                val manualQuad = BoardQuad(updated[0], updated[1], updated[2], updated[3])
                                val snap = autoDetector.setManualOverride(manualQuad)
                                calibrationState = snap.state
                                autoBoardLocks = snap.autoBoardLocks
                                autoBoardResets = snap.autoBoardResets
                                pipeline.noteUserActivity(System.currentTimeMillis())
                            }
                        }
                    )
                }
        ) {
            if (hasCameraPermission && cameraActive) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef.set(this)
                            scheduleBindCameraSession(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (!hasCameraPermission) {
                            "Autoriza la cámara para alinear el tablero físico."
                        } else {
                            "Cámara pausada."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (!hasCameraPermission) {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                cameraActive = true
                                prevMeanLumaRef.set(null)
                                latestResult = pipeline.startCalibration()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                    ) {
                        Text(
                            text = if (!hasCameraPermission) "Conceder permiso" else "Reanudar cámara",
                            color = ChessVoiceColors.OnEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val quad = BoardQuad(
                    topLeft = Point2D(normCorners[0].x * w, normCorners[0].y * h),
                    topRight = Point2D(normCorners[1].x * w, normCorners[1].y * h),
                    bottomRight = Point2D(normCorners[2].x * w, normCorners[2].y * h),
                    bottomLeft = Point2D(normCorners[3].x * w, normCorners[3].y * h)
                )
                val outline = Path().apply {
                    moveTo(quad.topLeft.x, quad.topLeft.y)
                    lineTo(quad.topRight.x, quad.topRight.y)
                    lineTo(quad.bottomRight.x, quad.bottomRight.y)
                    lineTo(quad.bottomLeft.x, quad.bottomLeft.y)
                    close()
                }
                drawPath(outline, color = calibColor, style = Stroke(width = 3.5f))

                val gridColor = calibColor.copy(alpha = 0.48f)
                for (i in 1..7) {
                    val t = i / 8f
                    val tx = quad.topLeft.x + (quad.topRight.x - quad.topLeft.x) * t
                    val ty = quad.topLeft.y + (quad.topRight.y - quad.topLeft.y) * t
                    val bx = quad.bottomLeft.x + (quad.bottomRight.x - quad.bottomLeft.x) * t
                    val by = quad.bottomLeft.y + (quad.bottomRight.y - quad.bottomLeft.y) * t
                    drawLine(gridColor, Offset(tx, ty), Offset(bx, by), strokeWidth = 1.5f)

                    val lx = quad.topLeft.x + (quad.bottomLeft.x - quad.topLeft.x) * t
                    val ly = quad.topLeft.y + (quad.bottomLeft.y - quad.topLeft.y) * t
                    val rx = quad.topRight.x + (quad.bottomRight.x - quad.topRight.x) * t
                    val ry = quad.topRight.y + (quad.bottomRight.y - quad.topRight.y) * t
                    drawLine(gridColor, Offset(lx, ly), Offset(rx, ry), strokeWidth = 1.5f)
                }

                listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).forEach { pt ->
                    drawCircle(color = calibColor, radius = 15f, center = Offset(pt.x, pt.y))
                    drawCircle(color = Color.White, radius = 6.5f, center = Offset(pt.x, pt.y))
                }
            }

            // Etiqueta discreta de calibración en esquina superior de la cámara
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "${calibrationState.displayLabel} · L:$autoBoardLocks R:$autoBoardResets",
                    color = calibColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        // Panel inferior desplazable: tablero visible + interruptores + controles + HUD
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.58f)
                .padding(top = 8.dp)
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Estado general + chip de voz
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
                    Text(
                        text = latestResult.status.displayLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val voiceColor = when (voiceUiState) {
                        OtbVoiceUiState.READY -> ChessVoiceColors.AccentEmerald
                        OtbVoiceUiState.COOLDOWN -> ChessVoiceColors.AccentGold
                        OtbVoiceUiState.SILENCE -> ChessVoiceColors.TextSecondary
                    }
                    Surface(
                        color = voiceColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "VOZ: ${voiceUiState.displayLabel}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = voiceColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Tablero visible de la sesión OTB + último movimiento aplicado + candidata
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                    ) {
                        ChessBoardView(
                            board = sessionBoard,
                            palette = boardPalette,
                            pieceSet = pieceSet,
                            flipped = false,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMove = sessionLastMove,
                            showCoordinates = false,
                            showLegalHints = false,
                            enabled = false,
                            compactPreview = true,
                            onSquareClick = {}
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Última jugada: $lastAppliedMoveLabel",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "PGN: $pgnMovesCount${lastSan?.let { " ($it)" } ?: ""} · ${tel.activeSamplingIntervalMs} ms",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        val pending = pendingCandidate
                        if (pending != null) {
                            Surface(
                                color = ChessVoiceColors.AccentEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = "Candidata: ${pending.san} · ${pending.spokenSpanish}",
                                    fontSize = 11.sp,
                                    color = ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Text(
                                text = bannerMessage ?: latestResult.detail,
                                fontSize = 11.sp,
                                color = when {
                                    bannerMessage != null && bannerIsPositive -> ChessVoiceColors.AccentEmerald
                                    bannerMessage != null -> ChessVoiceColors.AccentGold
                                    else -> ChessVoiceColors.TextSecondary
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Controles rápidos: Confirmar + Deshacer última
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { confirmPendingMove() },
                        enabled = pendingCandidate != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = ChessVoiceColors.OnEmerald)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Confirmar", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.OnEmerald)
                    }
                    OutlinedButton(
                        onClick = {
                            val undone = pgnRecorder.undoLastMove()
                            if (undone != null) {
                                pendingCandidate = null
                                val canceledPushes = broadcaster.cancelPendingPush("Push cancelado por Deshacer")
                                autoMoveCoordinator.resetDuplicateGuard()
                                applyBoardSnapshotAndPgn(
                                    spokenText = null,
                                    sanLabel = pgnRecorder.lastSan()
                                )
                                lastBroadcastStatus = broadcaster.lastStatus
                                bannerMessage = buildString {
                                    append("Deshecha: ${undone.san}.")
                                    if (canceledPushes > 0) append(" ($canceledPushes push cancelado)")
                                }
                                bannerIsPositive = true
                            } else {
                                bannerMessage = "No hay jugadas para deshacer."
                                bannerIsPositive = false
                            }
                        },
                        enabled = pgnMovesCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Deshacer", fontSize = 12.sp)
                    }
                }

                // Interruptores: Auto-tablero + Auto-anotar jugadas + Voz + Grabar PGN + Transmitir a Lichess
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        OtbCompactToggleRow(
                            title = "Auto-tablero",
                            subtitle = "Estado: ${calibrationState.displayLabel} (arrastrar = manual)",
                            checked = autoBoardEnabled,
                            onCheckedChange = { enabled ->
                                autoBoardEnabled = enabled
                                autoBoardEnabledRef.set(enabled)
                                val fallback = BoardQuad(normCorners[0], normCorners[1], normCorners[2], normCorners[3])
                                val snap = autoDetector.setAutoEnabled(enabled, fallbackQuad = fallback)
                                calibrationState = snap.state
                                autoBoardLocks = snap.autoBoardLocks
                                autoBoardResets = snap.autoBoardResets
                                bannerMessage = snap.detail
                                bannerIsPositive = true
                            }
                        )
                        OtbCompactToggleRow(
                            title = "Auto-anotar jugadas",
                            subtitle = "Umbral ${(autoMoveCoordinator.autoCommitConfidenceThreshold * 100).toInt()}% · Backend: ${classifierMoveProvider.backendKind.displayLabel}",
                            checked = autoCommitEnabled,
                            onCheckedChange = { enabled ->
                                autoCommitEnabled = enabled
                                autoMoveCoordinator.autoCommitEnabled = enabled
                                bannerMessage = if (enabled) "Auto-anotación activada (esperando detector de piezas)." else "Auto-anotación en modo manual."
                                bannerIsPositive = true
                            }
                        )
                        OtbCompactToggleRow(
                            title = "Voz (Reina)",
                            subtitle = "Estado: ${voiceUiState.displayLabel} · Enfriamiento 1200 ms",
                            checked = voiceEnabled,
                            onCheckedChange = {
                                voiceEnabled = it
                                voiceEnabledRef.set(it)
                                voiceUiState = voiceCooldownGate.uiState(it)
                            }
                        )
                        OtbCompactToggleRow(
                            title = "Grabar PGN",
                            subtitle = "Solo memoria (:core-chess)",
                            checked = recordPgnEnabled,
                            onCheckedChange = {
                                recordPgnEnabled = it
                                recordPgnEnabledRef.set(it)
                            }
                        )
                        OtbCompactToggleRow(
                            title = "Transmitir a Lichess",
                            subtitle = if (broadcastEnabled) "Modo: ${broadcastMode.name}" else "Por defecto DRY_RUN seguro",
                            checked = broadcastEnabled,
                            onCheckedChange = { enabled ->
                                broadcastEnabled = enabled
                                broadcastEnabledRef.set(enabled)
                                if (enabled && broadcastMode == OtbBroadcastMode.OFF) {
                                    broadcastMode = OtbBroadcastMode.DRY_RUN
                                }
                                syncBroadcastConfig(enabled = enabled, mode = if (enabled) broadcastMode else OtbBroadcastMode.OFF)
                            }
                        )

                        if (broadcastEnabled) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(OtbBroadcastMode.DRY_RUN, OtbBroadcastMode.LIVE).forEach { m ->
                                    val selected = broadcastMode == m
                                    Surface(
                                        color = if (selected) ChessVoiceColors.AccentEmerald.copy(alpha = 0.2f) else ChessVoiceColors.Surface,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                1.dp,
                                                if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                broadcastMode = m
                                                syncBroadcastConfig(mode = m)
                                            }
                                    ) {
                                        Text(
                                            text = if (m == OtbBroadcastMode.DRY_RUN) "DRY_RUN (seguro)" else "LIVE (token)",
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                            if (broadcastMode == OtbBroadcastMode.LIVE) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = roundIdInput,
                                        onValueChange = {
                                            roundIdInput = it
                                            syncBroadcastConfig(roundId = it)
                                        },
                                        label = { Text("ID ronda", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = tokenInput,
                                        onValueChange = {
                                            tokenInput = it
                                            syncBroadcastConfig(token = it)
                                        },
                                        label = { Text("Token (memoria)", fontSize = 10.sp) },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Copiar PGN + Reiniciar partida
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pgn = pgnRecorder.exportPgn()
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("OTB PGN", pgn))
                            bannerMessage = "PGN copiado ($pgnMovesCount jug.)."
                            bannerIsPositive = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copiar PGN", fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            pgnRecorder.reset()
                            broadcaster.resetState()
                            voiceCooldownGate.reset()
                            autoMoveCoordinator.resetAll()
                            classifierMoveProvider.resetBaseline()
                            lastSquareConfidence = 0f
                            highConfSquaresCount = 0
                            lastRejectReason = OtbRejectionReason.NONE
                            lastPredictMs = 0L
                            pendingCandidate = null
                            applyBoardSnapshotAndPgn(spokenText = null, sanLabel = null)
                            broadcastPushCount = 0L
                            lastBroadcastStatus = broadcaster.lastStatus
                            voiceThrottledUiCount = 0L
                            autoMovesCommitted = 0L
                            autoMovesPendingManual = 0L
                            autoMoveLowConfidenceSkips = 0L
                            voiceUiState = voiceCooldownGate.uiState(voiceEnabled)
                            bannerMessage = "Partida reiniciada en memoria."
                            bannerIsPositive = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reiniciar", fontSize = 11.5.sp)
                    }
                }

                // HUD compacto de telemetría
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "calib=${tel.calibrationState.name} · locks=${tel.autoBoardLocks} · resets=${tel.autoBoardResets} · eval=${tel.framesEvaluated}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = calibColor
                        )
                        Text(
                            text = "quadReuses=${tel.quadReuses} · motionSkip=${tel.framesSkippedMotionGate} · thermalSkip=${tel.framesSkippedThermal} · lifeSkip=${tel.framesSkippedLifecycle}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "voz=${tel.voiceUiState.displayLabel} · throttled=${tel.narrationThrottledCount} · idleSkip=${tel.framesSkippedIdle} · disk=${tel.persistFramesToDisk}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Text(
                            text = "clf=${tel.classifierBackend.displayLabel} · sqConf=${String.format(java.util.Locale.US, "%.2f", tel.lastSquareConfidence)} · hiConfSq=${tel.highConfSquaresCount} · reject=${tel.lastRejectReason.code} · predictMs=${tel.lastPredictMs}ms · auto=${tel.autoMovesCommitted}/${tel.autoMovesPendingManual}/${tel.autoMoveLowConfidenceSkips}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Text(
                            text = "pgn=${tel.pgnMovesCount} · broadcast=${tel.broadcastMode.name} · pushes=${tel.broadcastPushCount} · ${tel.lastBroadcastStatus}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.AccentEmerald,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sección colapsable secundaria: Pruebas internas (Lab) — oculta en uso normal.
                if (BuildConfig.ENABLE_OTB_CAMERA_LAB) {
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = if (showLabSimulatorSection) "Pruebas internas (Lab) ▾" else "Pruebas internas (Lab) ▸",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.TextSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLabSimulatorSection = !showLabSimulatorSection }
                                    .padding(vertical = 2.dp)
                            )
                            if (showLabSimulatorSection) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = {
                                        val next = pgnRecorder.pickNextSimulatedCandidate()
                                        if (next == null) {
                                            bannerMessage = "No hay jugadas legales disponibles (fin de partida)."
                                            bannerIsPositive = false
                                        } else {
                                            val validator = pgnRecorder.createMoveValidator()
                                            val validated = validator.validateCandidateTransition(
                                                previousSignature = pgnRecorder.currentFen(),
                                                newSignature = next.uci,
                                                confidence = next.confidence
                                            )
                                            pendingCandidate = validated
                                            bannerMessage = validated?.let {
                                                "Simulada: ${it.san} · Pulsa «Confirmar»."
                                            } ?: "Jugada simulada rechazada por validador."
                                            bannerIsPositive = validated != null
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = ChessVoiceColors.AccentCyan)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Simular jugada (Lab)", fontSize = 12.sp, color = ChessVoiceColors.AccentCyan, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Controles de pausa por inactividad configurable (ahorro térmico/batería)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-pausa:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextSecondary
                    )
                    listOf(
                        60_000L to "60 s",
                        90_000L to "90 s",
                        120_000L to "120 s",
                        0L to "Off"
                    ).forEach { (ms, label) ->
                        val selected = idleAutoPauseMs == ms
                        Surface(
                            color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clickable {
                                    idleAutoPauseMs = ms
                                    pipeline.updateIdleAutoPauseMs(ms)
                                    pipeline.noteUserActivity(System.currentTimeMillis())
                                }
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Controles de cámara y esquinas
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val reset = defaultNormalizedQuad()
                            normCorners = reset
                            normCornersRef.set(reset)
                            classifierMoveProvider.resetBaseline()
                            lastSquareConfidence = 0f
                            highConfSquaresCount = 0
                            lastRejectReason = OtbRejectionReason.NONE
                            lastPredictMs = 0L
                            if (autoBoardEnabled) {
                                val snap = autoDetector.resetForAutoSearch("Esquinas restablecidas; re-buscando tablero sin borrar PGN.")
                                calibrationState = snap.state
                                autoBoardLocks = snap.autoBoardLocks
                                autoBoardResets = snap.autoBoardResets
                                bannerMessage = snap.detail
                            } else {
                                val snap = autoDetector.setManualOverride(BoardQuad(reset[0], reset[1], reset[2], reset[3]))
                                calibrationState = snap.state
                                bannerMessage = "Esquinas restablecidas (modo manual)."
                            }
                            bannerIsPositive = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Esquinas", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            bannerMessage = null
                            if (cameraActive) {
                                cameraActive = false
                                lastPredictMs = 0L
                                unbindCameraSafely()
                                latestResult = pipeline.onCloseCameraSession()
                            } else if (hasCameraPermission) {
                                cameraActive = true
                                prevMeanLumaRef.set(null)
                                pipeline.noteUserActivity(System.currentTimeMillis())
                                latestResult = pipeline.startCalibration()
                            } else {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (cameraActive) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentEmerald
                        ),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Icon(
                            imageVector = if (cameraActive) Icons.Default.Stop else Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (cameraActive) "Detener" else "Reanudar cámara",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OtbCompactToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.80f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ChessVoiceColors.OnEmerald,
                checkedTrackColor = ChessVoiceColors.AccentEmerald
            )
        )
    }
}

private data class FrameAnalysisPacket(
    val observation: OtbFrameObservation,
    val autoSnapshot: com.chessvoice.core.data.OtbAutoBoardSnapshot?
)

private fun defaultNormalizedQuad(): List<Point2D> = listOf(
    Point2D(0.10f, 0.18f),
    Point2D(0.90f, 0.18f),
    Point2D(0.94f, 0.78f),
    Point2D(0.06f, 0.78f)
)

private fun analyzeFrameSafely(
    imageProxy: ImageProxy,
    normQuad: List<Point2D>,
    prevMeanLumaRef: AtomicReference<Float?>,
    lumaWorkBuffer: ByteArray,
    autoDetector: OtbAutoBoardDetector,
    autoEnabled: Boolean,
    viewSize: IntSize,
    classifierMoveProvider: OtbClassifierMoveProvider,
    calibrationStateHint: OtbBoardCalibrationState,
    skipClassifier: Boolean = false,
    context: Context
): FrameAnalysisPacket {
    val w = imageProxy.width.coerceAtLeast(1)
    val h = imageProxy.height.coerceAtLeast(1)
    val rotationDeg = ((imageProxy.imageInfo.rotationDegrees % 360) + 360) % 360
    val uprightW = if (rotationDeg == 90 || rotationDeg == 270) h else w
    val uprightH = if (rotationDeg == 90 || rotationDeg == 270) w else h

    val plane = imageProxy.planes.firstOrNull()
    var meanLuma = 128f
    var variance = 900f

    // Mantener proporción erguida al muestrear el plano Y reducido en memoria
    val workW = if (uprightW >= uprightH) 64 else 48
    val workH = if (uprightW >= uprightH) 48 else 64
    var hasWorkBuffer = false

    if (plane != null) {
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val limit = buf.limit()

        fun sampleRaw(ux: Int, uy: Int): Byte {
            val rx: Int
            val ry: Int
            when (rotationDeg) {
                90 -> { rx = uy; ry = h - 1 - ux }
                180 -> { rx = w - 1 - ux; ry = h - 1 - uy }
                270 -> { rx = w - 1 - uy; ry = ux }
                else -> { rx = ux; ry = uy }
            }
            val cx = rx.coerceIn(0, w - 1)
            val cy = ry.coerceIn(0, h - 1)
            val off = cy * rowStride + cx * pixelStride
            return if (off in 0 until limit) buf.get(off) else 0
        }

        val samples = FloatArray(64)
        var sum = 0f
        var idx = 0
        for (ry in 0 until 8) {
            val uy = (uprightH * (ry * 2 + 1)) / 16
            for (rx in 0 until 8) {
                val ux = (uprightW * (rx * 2 + 1)) / 16
                val v = (sampleRaw(ux, uy).toInt() and 0xFF).toFloat()
                samples[idx++] = v
                sum += v
            }
        }
        meanLuma = sum / 64f
        var sqDiff = 0f
        for (s in samples) sqDiff += (s - meanLuma) * (s - meanLuma)
        variance = sqDiff / 64f

        // Muestreo Y erguido en memoria (cero escritura a disco) para recorte de bordes y 64 casillas.
        if (autoEnabled && autoDetector.state != OtbBoardCalibrationState.MANUAL_OVERRIDE ||
            calibrationStateHint == OtbBoardCalibrationState.MANUAL_OVERRIDE
        ) {
            var outIdx = 0
            for (gy in 0 until workH) {
                val uy = (uprightH * gy) / workH
                for (gx in 0 until workW) {
                    val ux = (uprightW * gx) / workW
                    lumaWorkBuffer[outIdx++] = sampleRaw(ux, uy)
                }
            }
            hasWorkBuffer = true
        }
    }

    val stdDev = sqrt(variance)
    val prevLuma = prevMeanLumaRef.getAndSet(meanLuma)
    val (confidence, handOccluded) = OtbLightingHeuristics.evaluate(
        meanLuma = meanLuma,
        stdDev = stdDev,
        previousMeanLuma = prevLuma
    )

    val autoSnap = if (autoEnabled && hasWorkBuffer && autoDetector.state != OtbBoardCalibrationState.MANUAL_OVERRIDE) {
        val (rawCandQuad, candConf) = autoDetector.detectNormalizedQuadFromLuma(lumaWorkBuffer, workW, workH)
        val mappedQuad = rawCandQuad?.let {
            OtbAutoBoardDetector.mapBufferToPreviewNormalized(
                quad = it,
                bufferWidth = uprightW,
                bufferHeight = uprightH,
                viewWidth = viewSize.width,
                viewHeight = viewSize.height
            )
        }
        autoDetector.updateFromCandidate(
            candidate = mappedQuad,
            confidence = candConf.coerceAtMost(confidence.coerceAtLeast(candConf * 0.85f)),
            handOccluded = handOccluded,
            viewWidth = viewSize.width,
            viewHeight = viewSize.height
        )
    } else {
        null
    }

    val autoQuad = autoSnap?.takeIf { it.state == OtbBoardCalibrationState.AUTO_LOCKED }?.quad
    val activeNorm = if (autoQuad != null) {
        listOf(autoQuad.topLeft, autoQuad.topRight, autoQuad.bottomRight, autoQuad.bottomLeft)
    } else {
        normQuad
    }

    // Alimentar el extractor de 64 casillas solo con encuadre calibrado, sin mano y sin pausa térmica/inactividad.
    val effCalibState = autoSnap?.state ?: calibrationStateHint
    if (hasWorkBuffer && !handOccluded && !skipClassifier &&
        (effCalibState == OtbBoardCalibrationState.AUTO_LOCKED || effCalibState == OtbBoardCalibrationState.MANUAL_OVERRIDE)
    ) {
        val normBoardQuad = BoardQuad(activeNorm[0], activeNorm[1], activeNorm[2], activeNorm[3])
        if (classifierMoveProvider.backendKind == OtbClassifierBackendKind.MODEL && imageProxy.planes.size >= 3) {
            val rgbCrops = crop64RgbSquaresFromYuv(
                imageProxy = imageProxy,
                rotationDeg = rotationDeg,
                normQuad = normBoardQuad,
                patchSize = LiteRtOtbModelRunner.DEFAULT_INPUT_SIZE,
                flipped = false
            )
            classifierMoveProvider.ingestSquareCrops(rgbCrops)
        } else {
            classifierMoveProvider.ingestLumaFrame(
                luma = lumaWorkBuffer,
                width = workW,
                height = workH,
                normQuad = normBoardQuad,
                flipped = false
            )
        }
    }

    val quad = BoardQuad(
        topLeft = Point2D(activeNorm[0].x * w, activeNorm[0].y * h),
        topRight = Point2D(activeNorm[1].x * w, activeNorm[1].y * h),
        bottomRight = Point2D(activeNorm[2].x * w, activeNorm[2].y * h),
        bottomLeft = Point2D(activeNorm[3].x * w, activeNorm[3].y * h)
    )

    val sig = "l${(meanLuma / 12f).roundToInt()}_c${(stdDev / 10f).roundToInt()}_q${(activeNorm[0].x * 20).roundToInt()}"

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val isInteractive = pm?.isInteractive ?: true
    val thermalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
        when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN,
            PowerManager.THERMAL_STATUS_SEVERE -> OtbThermalLevel.CRITICAL
            PowerManager.THERMAL_STATUS_MODERATE -> OtbThermalLevel.ELEVATED
            else -> OtbThermalLevel.NORMAL
        }
    } else {
        OtbThermalLevel.NORMAL
    }

    val batteryIntent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val lowBattery = level in 0..19 && scale > 0 && (level * 100 / scale) < 20

    val obs = OtbFrameObservation(
        quad = quad,
        confidence = confidence,
        handOccluded = handOccluded,
        occupancySignature = sig,
        timestampMs = System.currentTimeMillis(),
        meanLuma = meanLuma,
        lifecycle = OtbLifecycleContext(
            cameraScreenActive = true,
            screenInteractive = isInteractive,
            thermalLevel = thermalLevel,
            lowBattery = lowBattery
        )
    )
    return FrameAnalysisPacket(observation = obs, autoSnapshot = autoSnap)
}

/**
 * Extrae 64 recortes RGB en memoria (`patchSize × patchSize × 3`) directamente desde `YUV_420_888`
 * solo cuando el clasificador neuronal `LiteRT` está activo (`clf=MODEL`). Nunca escribe en disco.
 */
private fun crop64RgbSquaresFromYuv(
    imageProxy: ImageProxy,
    rotationDeg: Int,
    normQuad: BoardQuad,
    patchSize: Int,
    flipped: Boolean
): List<OtbSquareCrop> {
    val w = imageProxy.width.coerceAtLeast(1)
    val h = imageProxy.height.coerceAtLeast(1)
    val uprightW = if (rotationDeg == 90 || rotationDeg == 270) h else w
    val uprightH = if (rotationDeg == 90 || rotationDeg == 270) w else h

    val yPlane = imageProxy.planes[0]
    val uPlane = imageProxy.planes[1]
    val vPlane = imageProxy.planes[2]
    val yBuf = yPlane.buffer
    val uBuf = uPlane.buffer
    val vBuf = vPlane.buffer
    val yLimit = yBuf.limit()
    val uLimit = uBuf.limit()
    val vLimit = vBuf.limit()

    val out = ArrayList<OtbSquareCrop>(64)
    val pixelCount = patchSize * patchSize
    for (rank in 0..7) {
        for (file in 0..7) {
            val lumaArr = FloatArray(pixelCount)
            val rgbArr = ByteArray(pixelCount * 3)
            val gridX = if (flipped) 7 - file else file
            val gridY = if (flipped) rank else 7 - rank
            var pIdx = 0
            var rgbIdx = 0
            for (py in 0 until patchSize) {
                val vCoord = (gridY + (py + 0.5f) / patchSize) / 8f
                for (px in 0 until patchSize) {
                    val uCoord = (gridX + (px + 0.5f) / patchSize) / 8f
                    val topX = normQuad.topLeft.x + (normQuad.topRight.x - normQuad.topLeft.x) * uCoord
                    val topY = normQuad.topLeft.y + (normQuad.topRight.y - normQuad.topLeft.y) * uCoord
                    val botX = normQuad.bottomLeft.x + (normQuad.bottomRight.x - normQuad.bottomLeft.x) * uCoord
                    val botY = normQuad.bottomLeft.y + (normQuad.bottomRight.y - normQuad.bottomLeft.y) * uCoord
                    val nx = (topX + (botX - topX) * vCoord).coerceIn(0f, 1f)
                    val ny = (topY + (botY - topY) * vCoord).coerceIn(0f, 1f)
                    val ux = (nx * (uprightW - 1)).toInt().coerceIn(0, uprightW - 1)
                    val uy = (ny * (uprightH - 1)).toInt().coerceIn(0, uprightH - 1)
                    val rx: Int
                    val ry: Int
                    when (rotationDeg) {
                        90 -> { rx = uy; ry = h - 1 - ux }
                        180 -> { rx = w - 1 - ux; ry = h - 1 - uy }
                        270 -> { rx = w - 1 - uy; ry = ux }
                        else -> { rx = ux; ry = uy }
                    }
                    val cx = rx.coerceIn(0, w - 1)
                    val cy = ry.coerceIn(0, h - 1)
                    val yOff = cy * yPlane.rowStride + cx * yPlane.pixelStride
                    val yVal = if (yOff in 0 until yLimit) (yBuf.get(yOff).toInt() and 0xFF) else 0
                    val uvx = cx ushr 1
                    val uvy = cy ushr 1
                    val uOff = uvy * uPlane.rowStride + uvx * uPlane.pixelStride
                    val vOff = uvy * vPlane.rowStride + uvx * vPlane.pixelStride
                    val uVal = (if (uOff in 0 until uLimit) (uBuf.get(uOff).toInt() and 0xFF) else 128) - 128
                    val vVal = (if (vOff in 0 until vLimit) (vBuf.get(vOff).toInt() and 0xFF) else 128) - 128
                    val r = (yVal + (1.402f * vVal).toInt()).coerceIn(0, 255)
                    val g = (yVal - (0.344136f * uVal).toInt() - (0.714136f * vVal).toInt()).coerceIn(0, 255)
                    val b = (yVal + (1.772f * uVal).toInt()).coerceIn(0, 255)
                    lumaArr[pIdx++] = yVal.toFloat()
                    rgbArr[rgbIdx++] = r.toByte()
                    rgbArr[rgbIdx++] = g.toByte()
                    rgbArr[rgbIdx++] = b.toByte()
                }
            }
            out.add(OtbSquareCrop(file = file, rank = rank, luma = lumaArr, size = patchSize, rgb = rgbArr))
        }
    }
    return out
}
