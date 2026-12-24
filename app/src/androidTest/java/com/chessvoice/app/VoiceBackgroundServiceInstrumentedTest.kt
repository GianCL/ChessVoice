package com.chessvoice.app

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.core.resources.AndroidDeviceHealthMonitor
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemController
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.app.core.voice.VoiceMatchForegroundService
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.ChessVoiceController
import com.chessvoice.app.ui.ColorChoice
import com.chessvoice.app.ui.NewGameConfig
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.PerformanceMode
import com.chessvoice.core.data.TrainingModality
import com.chessvoice.core.personalities.BuiltInPersonalities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas dirigidas AUT-CHESSVOICE-12F en Android real/emulador:
 * 1. Servicio foreground de tipo `microphone` declarado correctamente y no exportado.
 * 2. Notificación discreta con exactamente 3 acciones: Volver, Pausar/Continuar y Finalizar partida.
 * 3. AppResourceManager: continuidad activa en Tablero físico / A ciegas mantiene Vosk pero libera motores ociosos,
 *    mientras Tablero digital conserva su comportamiento original al pasar a segundo plano.
 * 4. «Ver posición» / «Ocultar posición» (oculto por defecto) no altera partida, FEN, relojes ni estado de pausa.
 * 5. «Nueva partida» conserva configuración previa y `hasMovesInProgress` protege partidas activas.
 * 6. Retirar de recientes (`onAppTaskRemovedFromRecents`) desactiva continuidad y libera recursos.
 */
@RunWith(AndroidJUnit4::class)
class VoiceBackgroundServiceInstrumentedTest {

    private fun appContext(): Context =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    @Test
    fun manifestDeclaresNonExportedMicrophoneForegroundService() {
        val ctx = appContext()
        val cn = ComponentName(ctx, VoiceMatchForegroundService::class.java)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.packageManager.getServiceInfo(cn, PackageManager.ComponentInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getServiceInfo(cn, 0)
        }
        assertFalse("El servicio no debe estar exportado", info.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertTrue(
                "Debe declarar foregroundServiceType=microphone",
                (info.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) != 0
            )
        }
    }

    @Test
    fun discreteNotificationContainsReturnPauseAndFinishActions() {
        val ctx = appContext()
        val notif = VoiceMatchForegroundService.buildNotification(ctx, null)
        assertNotNull(notif)
        val titles = notif.actions?.map { it.title.toString() }.orEmpty()
        assertEquals(3, titles.size)
        assertTrue("Debe incluir acción Volver ($titles)", titles.any { it.contains("Volver", ignoreCase = true) })
        assertTrue(
            "Debe incluir acción Pausar/Continuar ($titles)",
            titles.any { it.contains("Pausar", ignoreCase = true) || it.contains("Continuar", ignoreCase = true) }
        )
        assertTrue("Debe incluir acción Finalizar partida ($titles)", titles.any { it.contains("Finalizar", ignoreCase = true) })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = nm.getNotificationChannel(VoiceMatchForegroundService.CHANNEL_ID)
            assertNotNull("Canal de notificación debe existir", ch)
            assertEquals(NotificationManager.IMPORTANCE_LOW, ch.importance)
        }
    }

    @Test
    fun resourceManagerBackgroundContinuityKeepsVoskButReleasesIdleEngineAndPreservesDigitalBehavior() {
        val ctx = appContext()
        val health = AndroidDeviceHealthMonitor(ctx)
        val rm = AppResourceManager(health, initialMode = PerformanceMode.SMART_AUTO)

        var engineReleased = 0
        var voskReleased = 0

        rm.registerSubsystem(object : ManagedSubsystemController {
            override val id = ManagedSubsystemId.STOCKFISH_19
            override fun cancelActiveWork() = Unit
            override fun releaseResources() { engineReleased++ }
        })
        rm.registerSubsystem(object : ManagedSubsystemController {
            override val id = ManagedSubsystemId.VOSK_ASR
            override fun cancelActiveWork() = Unit
            override fun releaseResources() { voskReleased++ }
        })

        // Caso A: Tablero físico / A ciegas con continuidad autorizada
        rm.setBackgroundVoiceContinuityActive(true)
        rm.reportState(ManagedSubsystemId.STOCKFISH_19, ResourceLifecycleState.READY_IDLE)
        rm.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.READY_IDLE)
        rm.onAppBackgrounded()

        assertEquals("El motor ocioso debe liberarse incluso con continuidad activa", 1, engineReleased)
        assertEquals("Vosk NO debe liberarse cuando la continuidad por voz está autorizada", 0, voskReleased)
        assertEquals(ResourceLifecycleState.OFF, rm.snapshot.value.states[ManagedSubsystemId.STOCKFISH_19])
        assertEquals(ResourceLifecycleState.READY_IDLE, rm.snapshot.value.states[ManagedSubsystemId.VOSK_ASR])

        // Caso B: Tablero digital (continuidad desactivada) conserva liberación completa al minimizar
        rm.setBackgroundVoiceContinuityActive(false)
        rm.reportState(ManagedSubsystemId.STOCKFISH_19, ResourceLifecycleState.READY_IDLE)
        rm.onAppBackgrounded()
        assertEquals("Tablero digital debe liberar motor al minimizar", 2, engineReleased)

        rm.close()
    }

    @Test
    fun showPositionToggleAndNewGameConfigPreserveStateCleanly() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = appContext()
        var controller: ChessVoiceController? = null

        inst.runOnMainSync {
            controller = ChessVoiceController(ctx)
            val c = controller!!
            val cfg = NewGameConfig(
                personalityId = BuiltInPersonalities.PRINCIPIANTE.id,
                colorChoice = ColorChoice.WHITE,
                thinkingTimeMs = 400L,
                timeControlEnabled = true,
                initialMinutes = 15,
                incrementSeconds = 10,
                continuousVoiceEnabled = false,
                physicalBoardMode = false,
                blindfoldMode = true
            )
            c.startNewGame(cfg)

            // Tablero oculto por defecto en A ciegas
            assertEquals(AppScreen.BLINDFOLD, c.screen.value)
            assertEquals(TrainingModality.BLINDFOLD_VOICE, c.gameState.value.modality)
            assertFalse("El tablero debe iniciar oculto en A ciegas", c.gameState.value.showPositionOverlay)
            assertFalse("Sin jugadas todavía, hasMovesInProgress debe ser false", c.gameState.value.hasMovesInProgress)

            // Hacer una jugada legal e2e4 para comprobar protección de partida activa
            c.onGameMoveDragged(Square.of(4, 1), Square.of(4, 3))
            val gameIdBefore = c.gameState.value.gameId
            val fenBefore = c.gameState.value.fen
            val movesBefore = c.gameState.value.moveHistorySan
            val whiteClockBefore = c.clockState.value.whiteRemainingMs
            assertTrue("Con jugada aplicada, hasMovesInProgress debe ser true", c.gameState.value.hasMovesInProgress)

            // Mostrar y ocultar posición NO pierde partida, ni altera FEN ni relojes
            c.toggleShowPositionOverlay()
            assertTrue(c.gameState.value.showPositionOverlay)
            assertEquals(gameIdBefore, c.gameState.value.gameId)
            assertEquals(fenBefore, c.gameState.value.fen)
            assertEquals(movesBefore, c.gameState.value.moveHistorySan)
            assertEquals(whiteClockBefore, c.clockState.value.whiteRemainingMs)

            c.setShowPositionOverlay(false)
            assertFalse(c.gameState.value.showPositionOverlay)
            assertEquals(fenBefore, c.gameState.value.fen)

            // Nueva partida con misma configuración conserva rival, reloj y modalidad
            val preserved = c.buildConfigFromCurrentGame()
            assertEquals(BuiltInPersonalities.PRINCIPIANTE.id, preserved.personalityId)
            assertTrue(preserved.timeControlEnabled)
            assertEquals(15, preserved.initialMinutes)
            assertEquals(10, preserved.incrementSeconds)
            assertTrue(preserved.blindfoldMode)

            c.restartCurrentGameWithSameConfig()
            assertEquals(0, c.gameState.value.moveHistorySan.size)
            assertEquals(TrainingModality.BLINDFOLD_VOICE, c.gameState.value.modality)
            assertFalse("Al reiniciar debe volver a iniciar oculto", c.gameState.value.showPositionOverlay)

            // Retirar de recientes limpia estado y desactiva continuidad
            c.onAppTaskRemovedFromRecents()
            assertFalse(c.gameState.value.backgroundContinuityActive)
            assertFalse(c.resourceManager.isBackgroundVoiceContinuityActive())

            c.destroy()
        }
    }
}
