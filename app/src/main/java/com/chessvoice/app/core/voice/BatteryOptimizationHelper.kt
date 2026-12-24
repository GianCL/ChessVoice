package com.chessvoice.app.core.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.Locale

/**
 * Utilidad estándar y segura (compatible con Android 8–17 y Google Play) para informar
 * y abrir los ajustes oficiales de optimización de batería en Xiaomi/Redmi/POCO, Samsung
 * y Android genérico cuando el usuario activa la continuidad con pantalla apagada.
 */
object BatteryOptimizationHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun buildBatterySettingsIntent(context: Context): Intent {
        val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pm = context.packageManager
        if (batteryListIntent.resolveActivity(pm) != null) {
            return batteryListIntent
        }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildOemGuidance(): String {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.ROOT)
        return when {
            "xiaomi" in brand || "redmi" in brand || "poco" in brand ->
                "En Xiaomi/Redmi: abre Batería → Reyes del Ajedrez → elige «Sin restricciones» para evitar cortes al apagar la pantalla."
            "samsung" in brand ->
                "En Samsung: abre Aplicaciones → Reyes del Ajedrez → Batería → elige «No restringida» para mantener el audio con pantalla apagada."
            else ->
                "Si Android detiene el micrófono al bloquear la pantalla, selecciona «Sin restricciones» de batería para Reyes del Ajedrez."
        }
    }
}
