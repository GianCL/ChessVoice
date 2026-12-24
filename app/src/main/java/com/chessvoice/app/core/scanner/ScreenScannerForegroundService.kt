package com.chessvoice.app.core.scanner

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.chessvoice.app.MainActivity
import com.chessvoice.app.R
import com.chessvoice.core.data.BoardRectDetector
import com.chessvoice.core.data.ScreenScannerRuntimeSnapshot
import com.chessvoice.core.data.ScreenScannerStateMachine
import com.chessvoice.core.data.ScreenScannerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Bus en memoria con el estado vivo del escáner de pantalla (cero imágenes en disco).
 */
object ScreenScannerBus {
    private val _snapshot = MutableStateFlow(ScreenScannerRuntimeSnapshot())
    val snapshot: StateFlow<ScreenScannerRuntimeSnapshot> = _snapshot.asStateFlow()

    fun update(value: ScreenScannerRuntimeSnapshot) {
        _snapshot.value = value
    }

    fun setRequestingPermission() {
        val sm = ScreenScannerStateMachine()
        _snapshot.value = sm.onRequestPermission()
    }

    fun setPermissionDenied() {
        val sm = ScreenScannerStateMachine()
        _snapshot.value = sm.onPermissionDenied()
    }
}

/**
 * Servicio en primer plano compatible con Android 14+ (`foregroundServiceType="mediaProjection"`).
 *
 * Garantías de seguridad y ciclo de vida (AUT-CHESSVOICE-12J):
 * 1. Llama a `startForeground(...)` ANTES de invocar `getMediaProjection(...)`.
 * 2. Registra `MediaProjection.Callback.onStop()` ANTES de crear `VirtualDisplay`.
 * 3. Token de consentimiento de un solo uso (jamás se persiste ni se reutiliza).
 * 4. Libera cada `Image` en `finally { image.close() }` — cero escrituras a disco.
 * 5. Respeta `FLAG_SECURE` (los fotogramas negros se tratan como `PAUSED_NO_BOARD`).
 */
class ScreenScannerForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.chessvoice.app.scanner.START"
        const val ACTION_STOP = "com.chessvoice.app.scanner.STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_STABILIZATION_MS = "extra_stabilization_ms"

        private const val CHANNEL_ID = "screen_scanner_channel"
        private const val NOTIFICATION_ID = 4120
        private const val CAPTURE_MAX_WIDTH = 360
        private const val SAMPLE_INTERVAL_MS = 320L

        fun buildStartIntent(
            context: Context,
            resultCode: Int,
            data: Intent,
            stabilizationMs: Long
        ): Intent = Intent(context, ScreenScannerForegroundService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, data)
            putExtra(EXTRA_STABILIZATION_MS, stabilizationMs.coerceIn(200L, 400L))
        }

        fun buildStopIntent(context: Context): Intent =
            Intent(context, ScreenScannerForegroundService::class.java).apply {
                action = ACTION_STOP
            }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var stateMachine = ScreenScannerStateMachine()
    private var callbackRegistered = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseResourcesAndStop("Captura finalizada por el sistema o usuario.")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseResourcesAndStop("Escáner detenido por el usuario.")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val stabMs = intent.getLongExtra(EXTRA_STABILIZATION_MS, 300L).coerceIn(200L, 400L)

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenScannerBus.setPermissionDenied()
                    stopSelf()
                    return START_NOT_STICKY
                }

                // 1. Iniciar notificación en primer plano ANTES de getMediaProjection (obligatorio API 34+)
                ensureChannel()
                val notif = buildNotification("Buscando tablero 8×8 en pantalla…")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notif)
                }

                startCaptureSession(resultCode, resultData, stabMs)
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startCaptureSession(resultCode: Int, resultData: Intent, stabMs: Long) {
        releaseProjectionObjects()
        stateMachine = ScreenScannerStateMachine(stabilizationWindowMs = stabMs)
        ScreenScannerBus.update(stateMachine.onPermissionGranted())

        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: run {
                releaseResourcesAndStop("MediaProjection no está disponible en este dispositivo.")
                return
            }

        val projection = runCatching {
            mpManager.getMediaProjection(resultCode, resultData)
        }.getOrNull() ?: run {
            releaseResourcesAndStop("No se pudo iniciar la captura de pantalla.")
            return
        }
        mediaProjection = projection

        // 2. Registrar Callback.onStop() ANTES de createVirtualDisplay (obligatorio API 34+)
        projection.registerCallback(projectionCallback, null)
        callbackRegistered = true

        val (rawW, rawH, densityDpi) = readWindowMetrics()
        val scale = (CAPTURE_MAX_WIDTH.toFloat() / rawW.coerceAtLeast(1)).coerceAtMost(1f)
        val capW = (rawW * scale).roundToInt().coerceAtLeast(120)
        val capH = (rawH * scale).roundToInt().coerceAtLeast(120)

        val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        val vd = runCatching {
            projection.createVirtualDisplay(
                "ChessVoiceBoardScanner",
                capW,
                capH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                null
            )
        }.getOrNull()

        if (vd == null) {
            releaseResourcesAndStop("No se pudo crear VirtualDisplay.")
            return
        }
        virtualDisplay = vd

        captureJob = serviceScope.launch {
            var lastStatus: ScreenScannerStatus? = null
            while (isActive) {
                val img = runCatching { reader.acquireLatestImage() }.getOrNull()
                if (img != null) {
                    val luma = try {
                        extractLuma(img, capW, capH)
                    } finally {
                        // Siempre liberar cada fotograma de inmediato (cero fugas, cero disco)
                        img.close()
                    }
                    if (luma != null) {
                        val board = BoardRectDetector.detect(luma, capW, capH)
                        val hashes = board?.let { BoardRectDetector.computeBoardCellHashes(luma, capW, it) }
                        val (snap, _changed) = stateMachine.onFrameEvaluated(
                            board = board,
                            cellHashes = hashes,
                            timestampMs = System.currentTimeMillis()
                        )
                        ScreenScannerBus.update(snap)
                        if (snap.status != lastStatus) {
                            lastStatus = snap.status
                            updateNotification(snap.status.displayLabel + " · " + snap.statusDetail)
                        }
                    }
                }
                delay(SAMPLE_INTERVAL_MS)
            }
        }
    }

    private fun extractLuma(image: Image, width: Int, height: Int): IntArray? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride < 3) return null

        val out = IntArray(width * height)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            val outOff = y * width
            for (x in 0 until width) {
                val idx = rowStart + x * pixelStride
                if (idx + 2 >= buffer.limit()) break
                val r = buffer.get(idx).toInt() and 0xFF
                val g = buffer.get(idx + 1).toInt() and 0xFF
                val b = buffer.get(idx + 2).toInt() and 0xFF
                out[outOff + x] = (r * 77 + g * 150 + b * 29) shr 8
            }
        }
        return out
    }

    private fun readWindowMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val densityDpi = resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(1), bounds.height().coerceAtLeast(1), densityDpi)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Triple(dm.widthPixels.coerceAtLeast(1), dm.heightPixels.coerceAtLeast(1), dm.densityDpi)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Escáner de pantalla (Beta)",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Observación local temporal de tableros digitales 8×8"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            buildStopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_chess_voice)
            .setContentTitle("Escáner de pantalla (Beta)")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Detener", stopPending)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun releaseProjectionObjects() {
        captureJob?.cancel()
        captureJob = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        val mp = mediaProjection
        mediaProjection = null
        if (mp != null) {
            if (callbackRegistered) {
                runCatching { mp.unregisterCallback(projectionCallback) }
                callbackRegistered = false
            }
            runCatching { mp.stop() }
        }
    }

    private fun releaseResourcesAndStop(reason: String) {
        releaseProjectionObjects()
        ScreenScannerBus.update(stateMachine.onStop(reason))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseProjectionObjects()
        serviceScope.cancel()
        super.onDestroy()
    }
}
