package com.chessvoice.app.ui.components

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Política pura para el modo inmersivo de barras del sistema (`AUT-59`).
 * Oculta únicamente `navigationBars()` con gestos transitorios por deslizamiento,
 * respetando `display cutouts` (barra de estado superior) y teclado virtual (`IME`).
 */
object ImmersiveBarsPolicy {
    fun shouldHideNavigationBars(
        immersiveEnabled: Boolean,
        isKeyboardVisible: Boolean = false
    ): Boolean = immersiveEnabled && !isKeyboardVisible

    fun shouldApplyTransientSwipeBehavior(immersiveEnabled: Boolean): Boolean = immersiveEnabled
}

/**
 * Helper desacoplado de Activity/Compose para no añadir presión de registros en
 * `TwoPlayerMatchScreen` (`MAX_DEX_REGISTERS < 256`).
 */
object ImmersiveSystemBarsHelper {
    fun applyImmersiveNavigation(
        window: Window,
        view: View,
        isLightTheme: Boolean,
        immersiveEnabled: Boolean = true
    ) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = isLightTheme
            controller.isAppearanceLightNavigationBars = isLightTheme
            if (ImmersiveBarsPolicy.shouldApplyTransientSwipeBehavior(immersiveEnabled)) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            if (ImmersiveBarsPolicy.shouldHideNavigationBars(immersiveEnabled)) {
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}
