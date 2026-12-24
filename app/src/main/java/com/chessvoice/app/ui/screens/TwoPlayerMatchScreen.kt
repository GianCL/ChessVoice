package com.chessvoice.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.data.ClockSwitchMode
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.coroutines.delay

/**
 * Modo **Partida 2 jugadores** (`AUT-22-TWO-PLAYER-VOICE-PGN`):
 * - Reutiliza `sharedOtbClock` + `OtbMiniClockStrip` sin duplicar la máquina de estados del reloj.
 * - `clockSwitchMode`: `AUTO_ON_VOICE_MOVE` / `MANUAL_TAP` editable en vivo.
 * - Dictado por turno (SAN/ES+EN), planilla numerada en vivo, deshacer, editar última y cierre `1-0`/`0-1`/`1/2-1/2`.
 * - Guardado PGN local y apertura directa en Análisis/Visor.
 */
@Composable
fun TwoPlayerMatchScreen(
    sharedClock: ChessClockState,
    onSharedClockChange: (ChessClockState) -> Unit,
    voiceState: VoiceBridgeState,
    onMicClick: () -> Unit,
    onSpeakMoveEcho: (String) -> Unit = {},
    onOpenFullClock: () -> Unit,
    onSaveAndOpenAnalysis: (SavedGameRecord) -> Unit,
    onSaveToLibrary: (SavedGameRecord) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var matchState by remember { mutableStateOf(TwoPlayerMatchState()) }
    var moveInput by remember { mutableStateOf("") }
    var pendingPromotions by remember { mutableStateOf<List<Move>>(emptyList()) }
    var showEditLastDialog by remember { mutableStateOf(false) }
    var editLastText by remember { mutableStateOf("") }
    var lastConsumedTranscript by remember { mutableStateOf("") }
    var lastRecognizedText by remember { mutableStateOf("") }
    var voiceEchoEnabled by remember { mutableStateOf(true) }
    var echoGuardNonce by remember { mutableLongStateOf(0L) }
    var localEchoBlocking by remember { mutableStateOf(false) }
    var bannerText by remember { mutableStateOf<String?>(null) }

    // Bloqueo half-duplex local breve mientras TTS arranca para evitar auto-eco en Vosk.
    LaunchedEffect(echoGuardNonce) {
        if (echoGuardNonce > 0L) {
            localEchoBlocking = true
            delay(700L)
            localEchoBlocking = false
        }
    }
    val micBlockedByTts = voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS || localEchoBlocking

    fun speakIfEnabled(text: String) {
        if (voiceEchoEnabled && text.isNotBlank()) {
            echoGuardNonce++
            onSpeakMoveEcho(text)
        }
    }

    fun handleApplyOutcome(outcome: TwoPlayerApplyOutcome, boardBefore: com.chessvoice.core.chess.ChessBoard = matchState.currentBoard) {
        when (outcome) {
            is TwoPlayerApplyOutcome.Applied -> {
                val statusAfter = outcome.state.currentBoard.gameStatus()
                val spoken = runCatching {
                    ChessMoveSpeechFormatter.formatSpokenMove(
                        boardBefore = boardBefore,
                        move = outcome.move,
                        statusAfter = statusAfter,
                        sanHint = outcome.san
                    )
                }.getOrDefault(outcome.san)
                matchState = outcome.state
                if (outcome.clockSwitched) {
                    onSharedClockChange(outcome.clock)
                }
                triggerTwoPlayerHaptic(context, illegal = false, enabled = sharedClock.settings.vibratorEnabled)
                moveInput = ""
                pendingPromotions = emptyList()
                bannerText = outcome.state.lastFeedback
                speakIfEnabled(spoken)
            }
            is TwoPlayerApplyOutcome.PromotionRequired -> {
                pendingPromotions = outcome.candidates
                bannerText = "Elige pieza de coronación (el reloj NO cambia todavía)."
                speakIfEnabled("Elige pieza de coronación.")
            }
            is TwoPlayerApplyOutcome.Illegal -> {
                matchState = matchState.copy(lastFeedback = outcome.reason, lastIsError = true)
                triggerTwoPlayerHaptic(context, illegal = true, enabled = sharedClock.settings.vibratorEnabled)
                bannerText = outcome.reason
                speakIfEnabled(if (outcome.reason.contains("ambigua", ignoreCase = true)) "Jugada ambigua. Especifica pieza." else "Jugada ilegal.")
            }
        }
    }

    // Consume transcripción final de voz si llega desde VoiceBridge (sin cambiar reloj si es ilegal)
    LaunchedEffect(voiceState.lastFinalTranscript) {
        val t = voiceState.lastFinalTranscript.trim()
        if (t.isNotEmpty() && t != lastConsumedTranscript) {
            lastConsumedTranscript = t
            lastRecognizedText = t
            moveInput = t
            val boardBefore = matchState.currentBoard
            val outcome = TwoPlayerMatchEngine.applyMoveInput(
                state = matchState,
                clock = sharedClock,
                rawInput = t,
                nowMs = SystemClock.elapsedRealtime()
            )
            handleApplyOutcome(outcome, boardBefore)
        }
    }

    if (pendingPromotions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingPromotions = emptyList() },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Elige coronación", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    pendingPromotions.forEach { mv ->
                        val p = mv.promotion ?: return@forEach
                        Button(
                            onClick = {
                                val boardBefore = matchState.currentBoard
                                val out = TwoPlayerMatchEngine.applyResolvedMove(
                                    state = matchState,
                                    clock = sharedClock,
                                    boardBefore = boardBefore,
                                    move = mv,
                                    nowMs = SystemClock.elapsedRealtime()
                                )
                                handleApplyOutcome(out, boardBefore)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(p.sanLetter?.toString() ?: "P")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotions = emptyList() }) { Text("Cancelar") }
            }
        )
    }

    if (showEditLastDialog) {
        AlertDialog(
            onDismissRequest = { showEditLastDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Corregir última jugada", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editLastText,
                    onValueChange = { editLastText = it },
                    label = { Text("Nueva jugada (SAN / ES / EN)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val out = TwoPlayerMatchEngine.replaceLastMove(
                            state = matchState,
                            clock = sharedClock,
                            newRawInput = editLastText,
                            nowMs = SystemClock.elapsedRealtime()
                        )
                        showEditLastDialog = false
                        handleApplyOutcome(out)
                    }
                ) { Text("Aplicar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditLastDialog = false }) { Text("Cancelar") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Cabecera
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("2 jugadores · Voz y PGN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                val turnLabel = if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras"
                Text(
                    text = if (matchState.isFinished) "Finalizada · ${matchState.result.labelEs}" else "Turno: $turnLabel · Jugada ${matchState.moveNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            IconButton(
                onClick = {
                    val pgn = TwoPlayerMatchEngine.exportPgn(matchState, sharedClock.preset.label)
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("PGN 2 jugadores", pgn))
                    bannerText = "PGN copiado al portapapeles."
                },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar PGN", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(18.dp))
            }
        }

        // Mini-barra compartida del reloj 7-segmentos (sin duplicar máquina de estados)
        OtbMiniClockStrip(
            clock = sharedClock,
            onOpenFullClock = onOpenFullClock,
            onTogglePause = { onSharedClockChange(sharedClock.togglePause(SystemClock.elapsedRealtime())) }
        )

        // Selector en vivo: AUTO_ON_VOICE_MOVE vs MANUAL_TAP + toggle Eco TTS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClockSwitchMode.entries.forEach { mode ->
                val sel = matchState.clockSwitchMode == mode
                Surface(
                    color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        .clickable {
                            matchState = matchState.copy(clockSwitchMode = mode)
                            bannerText = "Modo de reloj: ${mode.labelEs}"
                        }
                ) {
                    Text(
                        text = mode.labelEs,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
            Surface(
                color = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan.copy(alpha = 0.22f) else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .border(
                        1.dp,
                        if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        voiceEchoEnabled = !voiceEchoEnabled
                        bannerText = if (voiceEchoEnabled) "Eco TTS activado." else "Eco TTS silenciado."
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (voiceEchoEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Eco TTS",
                        tint = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (voiceEchoEnabled) "TTS" else "Mute",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary
                    )
                }
            }
        }
        if (matchState.clockSwitchMode == ClockSwitchMode.MANUAL_TAP) {
            Button(
                onClick = {
                    onSharedClockChange(sharedClock.tapSide(matchState.activeClockSide, SystemClock.elapsedRealtime()))
                    triggerTwoPlayerHaptic(context, illegal = false, enabled = sharedClock.settings.vibratorEnabled)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(34.dp)
            ) {
                Text("Cambiar turno de reloj manualmente", fontSize = 11.5.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        // Dictado por turno (Voz + campo SAN/ES/EN)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = moveInput,
                onValueChange = { moveInput = it },
                placeholder = { Text("e4, Nf3, caballo efe tres…", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onMicClick,
                enabled = !micBlockedByTts,
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        if (micBlockedByTts) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentEmerald,
                        RoundedCornerShape(10.dp)
                    )
            ) {
                Icon(
                    imageVector = if (micBlockedByTts) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = if (micBlockedByTts) "Micrófono bloqueado durante eco TTS" else "Dictar jugada",
                    tint = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald
                )
            }
            IconButton(
                onClick = {
                    val boardBefore = matchState.currentBoard
                    val out = TwoPlayerMatchEngine.applyMoveInput(
                        state = matchState,
                        clock = sharedClock,
                        rawInput = moveInput,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                    handleApplyOutcome(out, boardBefore)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Confirmar jugada", tint = Color.White)
            }
        }

        if (lastRecognizedText.isNotBlank()) {
            Text(
                text = "Reconocido: «$lastRecognizedText»${if (micBlockedByTts) " · Micrófono pausado (eco TTS)" else ""}",
                fontSize = 11.sp,
                color = ChessVoiceColors.AccentCyan
            )
        }

        bannerText?.let { msg ->
            Surface(
                color = if (matchState.lastIsError) ChessVoiceColors.ErrorCoral.copy(alpha = 0.18f) else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    fontSize = 11.5.sp,
                    color = ChessVoiceColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Planilla numerada en vivo
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Planilla en vivo", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.AccentGold)
                if (matchState.moves.isEmpty()) {
                    Text("Sin jugadas todavía. Dicta o escribe la primera jugada.", fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
                } else {
                    matchState.moves.chunked(2).forEach { pair ->
                        val w = pair[0]
                        val b = pair.getOrNull(1)
                        Text(
                            text = "${w.moveNumber}. ${w.san}${b?.let { "   ${it.san}" } ?: ""}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = ChessVoiceColors.TextPrimary
                        )
                    }
                }
            }
        }

        // Controles de corrección: Deshacer / Editar última
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    matchState = TwoPlayerMatchEngine.undoLastMove(matchState)
                    bannerText = matchState.lastFeedback
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Deshacer", fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = {
                    editLastText = matchState.moves.lastOrNull()?.san ?: ""
                    showEditLastDialog = true
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Editar última", fontSize = 11.5.sp)
            }
        }

        // Cierre rápido 1-0 / 0-1 / 1/2-1/2
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                TwoPlayerMatchResult.WHITE_WIN,
                TwoPlayerMatchResult.DRAW,
                TwoPlayerMatchResult.BLACK_WIN
            ).forEach { r ->
                OutlinedButton(
                    onClick = {
                        matchState = TwoPlayerMatchEngine.closeWithResult(matchState, r)
                        bannerText = matchState.lastFeedback
                    },
                    modifier = Modifier.weight(1f).height(34.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(r.pgnValue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Persistencia PGN y apertura directa en análisis/visor
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val rec = TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)
                    onSaveToLibrary(rec)
                    bannerText = "Partida guardada en Historial."
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Guardar PGN", fontSize = 11.5.sp)
            }
            Button(
                onClick = {
                    val rec = TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)
                    onSaveAndOpenAnalysis(rec)
                },
                enabled = matchState.moves.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                modifier = Modifier.weight(1.2f).height(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Abrir en análisis", color = ChessVoiceColors.OnEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

private fun triggerTwoPlayerHaptic(context: Context, illegal: Boolean, enabled: Boolean) {
    if (!enabled) return
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            if (illegal) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 60L, 50L, 90L), -1))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
