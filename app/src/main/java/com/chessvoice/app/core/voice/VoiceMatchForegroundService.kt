package com.chessvoice.app.core.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.chessvoice.app.ChessVoiceApplication
import com.chessvoice.app.MainActivity
import com.chessvoice.app.R
import com.chessvoice.app.ui.ChessVoiceController

/**
 * Servicio en primer plano (`FOREGROUND_SERVICE_TYPE_MICROPHONE`) para continuidad de partida
 * con pantalla apagada, bloqueada o aplicación minimizada exclusivamente en:
 * - Tablero físico
 * - Partida a ciegas
 *
 * Protecciones estrictas (AUT-CHESSVOICE-12F):
 * - Solo arranca desde una partida activa y con autorización explícita del usuario + permiso `RECORD_AUDIO`.
 * - Notificación discreta y silenciosa con acciones: Volver, Pausar/Continuar y Finalizar partida.
 * - `PARTIAL_WAKE_LOCK` solo para CPU mientras la partida no esté pausada (NUNCA mantiene la pantalla encendida).
 * - Gestión de foco de audio para llamadas telefónicas e interrupciones de micrófono.
 * - `START_NOT_STICKY` + `onTaskRemoved`: al retirar la app de recientes o finalizar la partida,
 *   guarda el estado, detiene el servicio, libera el micrófono y NUNCA lo reactiva solo.
 */
class VoiceMatchForegroundService : Service() {

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var foregroundStarted: Boolean = false
    private var pausedByAudioFocus: Boolean = false
    private var screenReceiverRegistered: Boolean = false
    private var screenIsOff: Boolean = false
    private val serviceHandler = Handler(Looper.getMainLooper())

    private val periodicWatchdogRunnable = object : Runnable {
        override fun run() {
            val controller = appControllerOrNull() ?: return
            if (!foregroundStarted || !controller.isBackgroundContinuityRunning()) return
            if (!controller.gameState.value.isGamePaused && !controller.gameState.value.isGameOver) {
                if (wakeLock?.isHeld != true) acquireOrRefreshWakeLock()
                controller.verifyBackgroundVoiceHealth(if (screenIsOff) "watchdog_screen_off" else "watchdog_bg")
                controller.voiceBridge.reportServiceDiagnostics(
                    serviceForegroundActive = foregroundStarted,
                    wakeLockHeld = wakeLock?.isHeld == true
                )
            }
            serviceHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val controller = appControllerOrNull() ?: return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenIsOff = true
                    controller.voiceBridge.reportServiceDiagnostics(
                        serviceForegroundActive = foregroundStarted,
                        wakeLockHeld = wakeLock?.isHeld == true,
                        screenStateLabel = "Apagada"
                    )
                    if (controller.isBackgroundContinuityRunning() && !controller.gameState.value.isGamePaused) {
                        acquireOrRefreshWakeLock()
                        // Verificar salud real del micrófono 1.5 s después de apagar pantalla
                        serviceHandler.postDelayed({
                            if (foregroundStarted && controller.isBackgroundContinuityRunning()) {
                                controller.verifyBackgroundVoiceHealth("screen_off_check")
                            }
                        }, 1_500L)
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenIsOff = false
                    controller.voiceBridge.reportServiceDiagnostics(
                        serviceForegroundActive = foregroundStarted,
                        wakeLockHeld = wakeLock?.isHeld == true,
                        screenStateLabel = "Encendida"
                    )
                }
                Intent.ACTION_USER_PRESENT -> {
                    screenIsOff = false
                    controller.voiceBridge.reportServiceDiagnostics(
                        serviceForegroundActive = foregroundStarted,
                        wakeLockHeld = wakeLock?.isHeld == true,
                        screenStateLabel = "Desbloqueada"
                    )
                    if (controller.isBackgroundContinuityRunning() && !controller.gameState.value.isGamePaused) {
                        controller.verifyBackgroundVoiceHealth("user_present")
                    }
                }
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val controller = appControllerOrNull() ?: return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // AUT-12G ROOT CAUSE FIX: NO pausar la partida ni soltar WakeLock ante sonidos breves/notificaciones
                // (en Xiaomi/Samsung suelen disparar DUCK al bloquear la pantalla).
                controller.voiceBridge.reportServiceDiagnostics(audioFocusLabel = "Ducking")
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val am = audioManager
                val inRealCall = am != null && (
                    am.mode == AudioManager.MODE_IN_CALL ||
                        am.mode == AudioManager.MODE_RINGTONE ||
                        am.mode == AudioManager.MODE_IN_COMMUNICATION
                    )
                controller.voiceBridge.reportServiceDiagnostics(audioFocusLabel = "Pérdida transitoria")
                if (inRealCall && !controller.gameState.value.isGamePaused) {
                    pausedByAudioFocus = true
                    controller.onAudioFocusInterrupted(interrupted = true)
                    releaseWakeLock()
                    refreshNotificationFromController(controller)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                val am = audioManager
                val inRealCall = am != null && (
                    am.mode == AudioManager.MODE_IN_CALL ||
                        am.mode == AudioManager.MODE_RINGTONE ||
                        am.mode == AudioManager.MODE_IN_COMMUNICATION
                    )
                controller.voiceBridge.reportServiceDiagnostics(audioFocusLabel = "Pérdida")
                if (inRealCall && !controller.gameState.value.isGamePaused) {
                    pausedByAudioFocus = true
                    controller.onAudioFocusInterrupted(interrupted = true)
                    releaseWakeLock()
                    refreshNotificationFromController(controller)
                } else if (!controller.gameState.value.isGamePaused) {
                    // Si el sistema envió pérdida de foco sin llamada real (p. ej. al apagar pantalla),
                    // conservar el WakeLock y verificar salud del micrófono en 1.2 s.
                    serviceHandler.postDelayed({
                        if (foregroundStarted && controller.isBackgroundContinuityRunning()) {
                            controller.verifyBackgroundVoiceHealth("focus_loss_no_call")
                        }
                    }, 1_200L)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                controller.voiceBridge.reportServiceDiagnostics(audioFocusLabel = "Activo")
                if (pausedByAudioFocus) {
                    pausedByAudioFocus = false
                    controller.onAudioFocusInterrupted(interrupted = false)
                    if (!controller.gameState.value.isGamePaused && !controller.gameState.value.isGameOver) {
                        acquireOrRefreshWakeLock()
                    }
                    refreshNotificationFromController(controller)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureNotificationChannel(this)
        registerScreenStateReceiver()
    }

    private fun registerScreenStateReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingStartToken = false
        val action = intent?.action ?: ACTION_START
        val controller = appControllerOrNull()

        when (action) {
            ACTION_STOP -> {
                satisfyForegroundContractBrieflyIfNeeded(controller)
                shutdownServiceAndResources()
                return START_NOT_STICKY
            }

            ACTION_END_MATCH -> {
                satisfyForegroundContractBrieflyIfNeeded(controller)
                controller?.endMatchFromBackgroundNotification()
                shutdownServiceAndResources()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PAUSE -> {
                if (controller != null && controller.isBackgroundContinuityRunning()) {
                    pausedByAudioFocus = false
                    controller.togglePauseFromBackgroundNotification()
                    if (controller.gameState.value.isGamePaused) {
                        releaseWakeLock()
                    } else {
                        acquireOrRefreshWakeLock()
                    }
                    refreshNotificationFromController(controller)
                } else {
                    shutdownServiceAndResources()
                }
                return START_NOT_STICKY
            }

            ACTION_UPDATE -> {
                if (controller == null || !controller.isBackgroundContinuityRunning()) {
                    shutdownServiceAndResources()
                    return START_NOT_STICKY
                }
                if (controller.gameState.value.isGamePaused) {
                    releaseWakeLock()
                } else {
                    acquireOrRefreshWakeLock()
                }
                if (foregroundStarted) {
                    refreshNotificationFromController(controller)
                } else {
                    if (!startMicrophoneForeground(controller)) {
                        controller.onBackgroundServiceRejected()
                        shutdownServiceAndResources()
                    }
                }
                return START_NOT_STICKY
            }

            ACTION_START -> {
                if (controller == null || !controller.canStartBackgroundVoiceContinuity() || !hasRecordAudioPermission(this)) {
                    satisfyForegroundContractBrieflyIfNeeded(controller)
                    controller?.onBackgroundServiceRejected()
                    shutdownServiceAndResources()
                    return START_NOT_STICKY
                }
                if (!startMicrophoneForeground(controller)) {
                    satisfyForegroundContractBrieflyIfNeeded(controller)
                    controller.onBackgroundServiceRejected()
                    shutdownServiceAndResources()
                    return START_NOT_STICKY
                }
                requestAudioFocusSafely()
                if (!controller.gameState.value.isGamePaused) {
                    acquireOrRefreshWakeLock()
                }
                controller.voiceBridge.reportServiceDiagnostics(
                    serviceForegroundActive = true,
                    wakeLockHeld = wakeLock?.isHeld == true,
                    audioFocusLabel = "Activo",
                    lastRestartReason = "service_started"
                )
                serviceHandler.removeCallbacks(periodicWatchdogRunnable)
                serviceHandler.postDelayed(periodicWatchdogRunnable, WATCHDOG_INTERVAL_MS)
                // Arrancar/verificar escucha SOLO después de que foregroundServiceType=microphone ya esté activo
                controller.verifyBackgroundVoiceHealth("service_start")
                return START_NOT_STICKY
            }

            else -> return START_NOT_STICKY
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Al retirar la app de recientes: guardar partida, liberar micrófono y motor, detener servicio.
        appControllerOrNull()?.onAppTaskRemovedFromRecents()
        shutdownServiceAndResources()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceHandler.removeCallbacksAndMessages(null)
        unregisterScreenStateReceiver()
        releaseWakeLock()
        abandonAudioFocusSafely()
        appControllerOrNull()?.voiceBridge?.reportServiceDiagnostics(
            serviceForegroundActive = false,
            wakeLockHeld = false,
            audioFocusLabel = "Libre"
        )
        foregroundStarted = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun appControllerOrNull(): ChessVoiceController? =
        (application as? ChessVoiceApplication)?.controllerOrNull()

    private fun satisfyForegroundContractBrieflyIfNeeded(controller: ChessVoiceController?) {
        if (foregroundStarted) return
        val notif = buildNotification(this, controller)
        runCatching {
            // Cumple el contrato obligatorio de Android 12–17 si el usuario canceló/cerró antes de completar onStartCommand()
            startForeground(NOTIFICATION_ID, notif)
            foregroundStarted = true
        }
    }

    private fun startMicrophoneForeground(controller: ChessVoiceController): Boolean {
        val notification = buildNotification(this, controller)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundStarted = true
            true
        }.getOrElse {
            foregroundStarted = false
            false
        }
    }

    private fun refreshNotificationFromController(controller: ChessVoiceController) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.notify(NOTIFICATION_ID, buildNotification(this, controller))
        }
    }

    private fun shutdownServiceAndResources() {
        serviceHandler.removeCallbacksAndMessages(null)
        pausedByAudioFocus = false
        releaseWakeLock()
        abandonAudioFocusSafely()
        appControllerOrNull()?.voiceBridge?.reportServiceDiagnostics(
            serviceForegroundActive = false,
            wakeLockHeld = false,
            audioFocusLabel = "Libre"
        )
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        foregroundStarted = false
        stopSelf()
    }

    private fun acquireOrRefreshWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            val wl = wakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ReyesDelAjedrez:VoiceMatchCpuLock"
            ).apply {
                setReferenceCounted(false)
                wakeLock = this
            }
            // Solo CPU parcial (NUNCA pantalla encendida), con tope de seguridad renovable cada jugada.
            wl.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun requestAudioFocusSafely() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocusSafely() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "chessvoice_voice_match_channel"
        const val NOTIFICATION_ID = 1207
        const val ACTION_START = "com.chessvoice.app.action.VOICE_MATCH_START"
        const val ACTION_UPDATE = "com.chessvoice.app.action.VOICE_MATCH_UPDATE"
        const val ACTION_TOGGLE_PAUSE = "com.chessvoice.app.action.VOICE_MATCH_TOGGLE_PAUSE"
        const val ACTION_END_MATCH = "com.chessvoice.app.action.VOICE_MATCH_END"
        const val ACTION_STOP = "com.chessvoice.app.action.VOICE_MATCH_STOP"
        const val EXTRA_RETURN_TO_ACTIVE_MATCH = "extra_return_to_active_match"

        private const val WAKE_LOCK_TIMEOUT_MS = 45L * 60L * 1000L
        private const val WATCHDOG_INTERVAL_MS = 20_000L

        fun hasRecordAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Partida por voz activa",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene el reconocimiento de voz y anuncios activos en Tablero físico y A ciegas."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        fun buildNotification(context: Context, controller: ChessVoiceController?): Notification {
            ensureNotificationChannel(context)
            val st = controller?.gameState?.value
            val isPaused = st?.isGamePaused == true
            val modeLabel = when (st?.modality) {
                com.chessvoice.core.data.TrainingModality.BLINDFOLD_VOICE -> "Partida a ciegas"
                else -> "Tablero físico"
            }
            val turnLabel = when {
                st == null -> "Voz lista"
                st.isGameOver -> "Partida finalizada"
                isPaused -> "En pausa"
                st.engineThinking -> "${com.chessvoice.core.engine.DifficultyLevels30.closestForElo(st.personality.targetElo).avatarName} pensando…"
                st.isUserTurn -> "Tu turno · Jugada ${(st.moveHistorySan.size / 2) + 1}"
                else -> "Turno de ${com.chessvoice.core.engine.DifficultyLevels30.closestForElo(st.personality.targetElo).avatarName}"
            }
            val lastInfo = st?.lastMachineMoveSan?.takeIf { it.isNotBlank() }?.let { " · Última: $it" } ?: ""
            val title = "Reyes del Ajedrez · $modeLabel"
            val body = "$turnLabel$lastInfo"

            val returnIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_RETURN_TO_ACTIVE_MATCH, true)
            }
            val returnPi = PendingIntent.getActivity(
                context,
                101,
                returnIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val togglePauseIntent = Intent(context, VoiceMatchForegroundService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            val togglePausePi = PendingIntent.getService(
                context,
                102,
                togglePauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val endIntent = Intent(context, VoiceMatchForegroundService::class.java).apply {
                action = ACTION_END_MATCH
            }
            val endPi = PendingIntent.getService(
                context,
                103,
                endIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_chess_voice)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(returnPi)
                .addAction(0, "Volver", returnPi)
                .addAction(0, if (isPaused) "Continuar" else "Pausar", togglePausePi)
                .addAction(0, "Finalizar partida", endPi)
                .build()
        }

        fun start(context: Context): Boolean = runCatching {
            pendingStartToken = true
            val intent = Intent(context, VoiceMatchForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrElse {
            pendingStartToken = false
            false
        }

        fun update(context: Context) {
            runCatching {
                val intent = Intent(context, VoiceMatchForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                }
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, VoiceMatchForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                if (pendingStartToken) {
                    // Evitar ForegroundServiceDidNotStartInTimeException si stop() llega antes de onStartCommand()
                    pendingStartToken = false
                    context.startService(intent)
                } else {
                    context.stopService(intent)
                }
            }
        }

        @Volatile
        private var pendingStartToken: Boolean = false
    }
}
