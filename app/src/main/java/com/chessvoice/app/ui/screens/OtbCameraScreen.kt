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
import android.os.PowerManager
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.BoardQuad
import com.chessvoice.core.data.OtbCameraPipelineController
import com.chessvoice.core.data.OtbFrameObservation
import com.chessvoice.core.data.OtbLifecycleContext
import com.chessvoice.core.data.OtbLightingHeuristics
import com.chessvoice.core.data.OtbMoveValidator
import com.chessvoice.core.data.OtbPipelineResult
import com.chessvoice.core.data.OtbSamplingConfig
import com.chessvoice.core.data.OtbScannerStatus
import com.chessvoice.core.data.OtbThermalLevel
import com.chessvoice.core.data.Point2D
import com.chessvoice.core.data.withTransientFrameBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Vista de prueba CameraX para el escáner OTB de tablero físico (AUT-20-CAMERAX-UI / AUT-20-QA-CAMPO).
 *
 * Correcciones aplicadas en AUT-20-QA-CAMPO:
 * 1. `AtomicReference` para `normCorners`: el analizador lee siempre las esquinas arrastradas actuales.
 * 2. Rebind limpio de `CameraX` al volver de `PAUSED_LIFECYCLE` (`ON_RESUME`), evitando vista previa congelada.
 * 3. Actualización de `latestResult` en hilo principal (`ContextCompat.getMainExecutor`).
 * 4. Radio táctil de esquinas en `dp` (`36.dp`) y botón «Copiar» telemetría para QA de campo.
 * 5. `OtbLightingHeuristics`: distingue baja luz (`PAUSED_LOW_CONFIDENCE`) de caída brusca por mano (`PAUSED_OCCLUSION`).
 */
@Composable
fun OtbCameraScreen(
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
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }
    var normCorners by remember { mutableStateOf(defaultNormalizedQuad()) }
    val normCornersRef = remember { AtomicReference(defaultNormalizedQuad()) }
    val prevMeanLumaRef = remember { AtomicReference<Float?>(null) }
    var draggingCornerIdx by remember { mutableIntStateOf(-1) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val pipeline = remember {
        OtbCameraPipelineController(
            validator = OtbMoveValidator { _, _, _ ->
                // Sin clasificador neuronal en esta fase; mantiene gate de validación seguro.
                null
            },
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
                detail = "Alinea las 4 esquinas del tablero físico sobre la guía.",
                persistFramesToDisk = false,
                telemetry = pipeline.telemetrySnapshot()
            )
        )
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val previewViewRef = remember { AtomicReference<PreviewView?>(null) }

    fun bindCameraSession(pv: PreviewView) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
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
                    val obs = analyzeFrameSafely(
                        imageProxy = imageProxy,
                        normQuad = normCornersRef.get(),
                        prevMeanLumaRef = prevMeanLumaRef,
                        context = context
                    )
                    val res = pipeline.onFrame(obs)
                    mainExecutor.execute {
                        latestResult = res
                        res.moveToNarrate?.let { mv ->
                            onSpeakValidatedMove(mv.spokenSpanish)
                        }
                    }
                }
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }
        }, mainExecutor)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraActive = true
            prevMeanLumaRef.set(null)
            latestResult = pipeline.startCalibration()
            previewViewRef.get()?.let { bindCameraSession(it) }
        }
    }

    // Ciclo de vida estricto: desvincular en PAUSE/STOP y re-vincular limpiamente en RESUME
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
                    runCatching { cameraProviderRef.get()?.unbindAll() }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (hasCameraPermission && cameraActive && pipeline.status == OtbScannerStatus.PAUSED_LIFECYCLE) {
                        prevMeanLumaRef.set(null)
                        latestResult = pipeline.startCalibration()
                        previewViewRef.get()?.let { bindCameraSession(it) }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { cameraProviderRef.get()?.unbindAll() }
            latestResult = pipeline.onCloseCameraSession()
            analysisExecutor.shutdown()
        }
    }

    val statusColor = when (latestResult.status) {
        OtbScannerStatus.OBSERVING -> ChessVoiceColors.AccentEmerald
        OtbScannerStatus.CALIBRATING_CORNERS,
        OtbScannerStatus.PAUSED_OCCLUSION,
        OtbScannerStatus.PAUSED_LOW_CONFIDENCE,
        OtbScannerStatus.PAUSED_THERMAL,
        OtbScannerStatus.PAUSED_LIFECYCLE -> ChessVoiceColors.AccentGold
        OtbScannerStatus.IDLE -> ChessVoiceColors.TextSecondary
    }

    val tel = latestResult.telemetry

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    runCatching { cameraProviderRef.get()?.unbindAll() }
                    pipeline.onCloseCameraSession()
                    onBack()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cámara OTB (Beta)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tablero físico · Solo memoria (sin guardar fotos)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            IconButton(
                onClick = {
                    val report = tel.toCompactQaReport(latestResult.status)
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("OTB Telemetry", report))
                    copiedFeedback = true
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar telemetría",
                    tint = if (copiedFeedback) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(1.5.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .onSizeChanged { viewSize = it }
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
                            bindCameraSession(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (!hasCameraPermission) {
                            "Autoriza el acceso a la cámara para alinear tu tablero físico."
                        } else {
                            "Cámara pausada."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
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
                            text = if (!hasCameraPermission) "Conceder permiso" else "Activar cámara",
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
                drawPath(outline, color = statusColor, style = Stroke(width = 3.5f))

                val gridColor = statusColor.copy(alpha = 0.50f)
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
                    drawCircle(color = statusColor, radius = 16f, center = Offset(pt.x, pt.y))
                    drawCircle(color = Color.White, radius = 7f, center = Offset(pt.x, pt.y))
                }
            }
        }

        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
                    Text(
                        text = latestResult.status.displayLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = statusColor
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "${tel.activeSamplingIntervalMs} ms",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }

                Text(
                    text = if (copiedFeedback) "Telemetría copiada al portapapeles." else latestResult.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (copiedFeedback) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                )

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
                            text = "eval=${tel.framesEvaluated} · quadReuses=${tel.quadReuses} · motionSkip=${tel.framesSkippedMotionGate} · thermalSkip=${tel.framesSkippedThermal}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "idleSkip=${tel.framesSkippedIdle} · lifeSkip=${tel.framesSkippedLifecycle} · voiceThrottled=${tel.narrationThrottledCount} · disk=${tel.persistFramesToDisk}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Text(
                            text = "lastPauseReason=${tel.lastPauseReason ?: "—"} · quadCached=${tel.boardQuadCached}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.AccentEmerald
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val reset = defaultNormalizedQuad()
                            normCorners = reset
                            normCornersRef.set(reset)
                            copiedFeedback = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Esquinas", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            copiedFeedback = false
                            if (cameraActive) {
                                cameraActive = false
                                runCatching { cameraProviderRef.get()?.unbindAll() }
                                latestResult = pipeline.onCloseCameraSession()
                            } else if (hasCameraPermission) {
                                cameraActive = true
                                prevMeanLumaRef.set(null)
                                latestResult = pipeline.startCalibration()
                            } else {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (cameraActive) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentEmerald
                        ),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(
                            imageVector = if (cameraActive) Icons.Default.Stop else Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (cameraActive) "Detener" else "Iniciar",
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
    context: Context
): OtbFrameObservation {
    val w = imageProxy.width.coerceAtLeast(1)
    val h = imageProxy.height.coerceAtLeast(1)
    val plane = imageProxy.planes.firstOrNull()
    var meanLuma = 128f
    var variance = 900f
    if (plane != null) {
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val samples = FloatArray(64)
        var sum = 0f
        var idx = 0
        for (ry in 0 until 8) {
            val y = (h * (ry * 2 + 1)) / 16
            for (rx in 0 until 8) {
                val x = (w * (rx * 2 + 1)) / 16
                val off = y * rowStride + x * pixelStride
                val v = if (off in 0 until buf.limit()) (buf.get(off).toInt() and 0xFF).toFloat() else 128f
                samples[idx++] = v
                sum += v
            }
        }
        meanLuma = sum / 64f
        var sqDiff = 0f
        for (s in samples) sqDiff += (s - meanLuma) * (s - meanLuma)
        variance = sqDiff / 64f
    }

    val quad = BoardQuad(
        topLeft = Point2D(normQuad[0].x * w, normQuad[0].y * h),
        topRight = Point2D(normQuad[1].x * w, normQuad[1].y * h),
        bottomRight = Point2D(normQuad[2].x * w, normQuad[2].y * h),
        bottomLeft = Point2D(normQuad[3].x * w, normQuad[3].y * h)
    )

    val stdDev = sqrt(variance)
    val prevLuma = prevMeanLumaRef.getAndSet(meanLuma)
    val (confidence, handOccluded) = OtbLightingHeuristics.evaluate(
        meanLuma = meanLuma,
        stdDev = stdDev,
        previousMeanLuma = prevLuma
    )

    val sig = "l${(meanLuma / 12f).roundToInt()}_c${(stdDev / 10f).roundToInt()}_q${(normQuad[0].x * 20).roundToInt()}"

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

    return OtbFrameObservation(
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
}
