package com.chessvoice.app.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Estado adaptativo y universal de permisos y capacidades de voz (Android 8–17).
 * Funciona sin depender de ningún fabricante concreto y sin evadir restricciones de privacidad.
 */
data class VoicePermissionStatus(
    val micPermissionGranted: Boolean = false,
    val notificationsRequired: Boolean = false,
    val notificationsGranted: Boolean = true,
    val batteryUnrestricted: Boolean = true,
    val systemMicMuted: Boolean = false,
    val onDeviceSpeechAvailable: Boolean = false,
    val oemGuidance: String = ""
) {
    val readyForVoice: Boolean get() = micPermissionGranted && !systemMicMuted
    val readyForScreenOff: Boolean
        get() = micPermissionGranted && !systemMicMuted && notificationsGranted && batteryUnrestricted
    val hasAnyAttentionItem: Boolean
        get() = !micPermissionGranted || !notificationsGranted || !batteryUnrestricted || systemMicMuted
}

object VoicePermissionAssistant {

    fun checkStatus(context: Context): VoicePermissionStatus {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notifRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notifGranted = if (notifRequired) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val batteryUnrestricted = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val micMuted = runCatching { am?.isMicrophoneMute == true }.getOrDefault(false)
        val onDeviceSpeech = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        } else {
            runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        }

        return VoicePermissionStatus(
            micPermissionGranted = micGranted,
            notificationsRequired = notifRequired,
            notificationsGranted = notifGranted,
            batteryUnrestricted = batteryUnrestricted,
            systemMicMuted = micMuted,
            onDeviceSpeechAvailable = onDeviceSpeech,
            oemGuidance = BatteryOptimizationHelper.buildOemGuidance()
        )
    }

    fun buildAppNotificationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            buildAppDetailsSettingsIntent(context)
        }
    }

    fun buildAppDetailsSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildBatterySettingsIntent(context: Context): Intent =
        BatteryOptimizationHelper.buildBatterySettingsIntent(context)
}
