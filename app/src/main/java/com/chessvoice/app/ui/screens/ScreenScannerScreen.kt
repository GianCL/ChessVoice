package com.chessvoice.app.ui.screens

import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.chessvoice.app.core.scanner.ScreenScannerBus
import com.chessvoice.app.core.scanner.ScreenScannerForegroundService
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ScannerColorFilter
import com.chessvoice.core.data.ScannerNarrationMode
import com.chessvoice.core.data.ScreenScannerPreferences
import com.chessvoice.core.data.ScreenScannerStatus
import kotlin.math.roundToInt

/**
 * Pantalla conectada del **Escáner universal de tableros digitales (Beta)** — AUT-CHESSVOICE-12J.
 * - Solicita permiso temporal de un solo uso vía `ActivityResultContracts.StartActivityForResult`.
 * - Muestra estado vivo, rectángulo 8×8 detectado y confianza.
 * - Guarda preferencias de narración con Reina (`Modo`, `Filtro`, `Velocidad`, `Estabilización`).
 */
@Composable
fun ScreenScannerScreen(
    scannerPrefs: ScreenScannerPreferences,
    onUpdateScannerPrefs: ((ScreenScannerPreferences) -> ScreenScannerPreferences) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snapshot by ScreenScannerBus.snapshot.collectAsState()

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val startIntent = ScreenScannerForegroundService.buildStartIntent(
                context = context,
                resultCode = result.resultCode,
                data = data,
                stabilizationMs = scannerPrefs.stabilizationWindowMs
            )
            ContextCompat.startForegroundService(context, startIntent)
        } else {
            ScreenScannerBus.setPermissionDenied()
        }
    }

    val isRunning = snapshot.status == ScreenScannerStatus.OBSERVING ||
        snapshot.status == ScreenScannerStatus.PAUSED_NO_BOARD
    val statusColor = when (snapshot.status) {
        ScreenScannerStatus.OBSERVING -> ChessVoiceColors.AccentEmerald
        ScreenScannerStatus.REQUESTING_PERMISSION,
        ScreenScannerStatus.PAUSED_NO_BOARD -> ChessVoiceColors.AccentGold
        ScreenScannerStatus.STOPPED -> ChessVoiceColors.TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Escáner de pantalla (Beta)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Detección geométrica 8×8 · Solo lectura local",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Tarjeta de estado en vivo
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = snapshot.status.displayLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Radar, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = snapshot.statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    val board = snapshot.detectedBoard
                    if (board != null) {
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Tablero 8×8 · [${board.left},${board.top} → ${board.right},${board.bottom}] · Conf. ${(board.confidence * 100).roundToInt()} % · Frames: ${snapshot.framesProcessed}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ChessVoiceColors.AccentEmerald,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (snapshot.framesProcessed > 0) {
                        Text(
                            text = "Fotogramas evaluados en memoria: ${snapshot.framesProcessed}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val mpManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                if (mpManager != null) {
                                    ScreenScannerBus.setRequestingPermission()
                                    projectionLauncher.launch(mpManager.createScreenCaptureIntent())
                                }
                            },
                            enabled = !isRunning,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Iniciar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                context.startService(ScreenScannerForegroundService.buildStopIntent(context))
                            },
                            enabled = isRunning || snapshot.status == ScreenScannerStatus.REQUESTING_PERMISSION,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = ChessVoiceColors.ErrorCoral, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Detener", color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. Preferencias persistentes de narración con Reina
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Narración con Reina",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )

                    Text("Modo", style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScannerNarrationMode.entries.forEach { mode ->
                            val active = scannerPrefs.narrationMode == mode
                            Surface(
                                color = if (active) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onUpdateScannerPrefs { it.copy(narrationMode = mode) } }
                            ) {
                                Text(
                                    text = mode.displayName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }

                    Text("Filtro de color", style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScannerColorFilter.entries.forEach { filter ->
                            val active = scannerPrefs.colorFilter == filter
                            Surface(
                                color = if (active) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onUpdateScannerPrefs { it.copy(colorFilter = filter) } }
                            ) {
                                Text(
                                    text = filter.displayName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Velocidad de voz", style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.TextSecondary)
                        Text(
                            text = "${"%.2f".format(scannerPrefs.speechSpeed)}×",
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentEmerald
                        )
                    }
                    Slider(
                        value = scannerPrefs.speechSpeed,
                        onValueChange = { v -> onUpdateScannerPrefs { it.copy(speechSpeed = v).clamped() } },
                        valueRange = 0.75f..1.50f
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ventana de estabilización", style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.TextSecondary)
                        Text(
                            text = "${scannerPrefs.stabilizationWindowMs} ms",
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentEmerald
                        )
                    }
                    Slider(
                        value = scannerPrefs.stabilizationWindowMs.toFloat(),
                        onValueChange = { v -> onUpdateScannerPrefs { it.copy(stabilizationWindowMs = v.roundToInt().toLong()).clamped() } },
                        valueRange = 200f..400f
                    )
                }
            }

            // 3. Aviso estricto de privacidad y FLAG_SECURE
            Surface(
                color = ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Privacidad y seguridad",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "Las capturas jamás se guardan en disco ni se envían a internet. Cada fotograma se libera tras procesarse. Se respeta FLAG_SECURE y no se realiza ninguna automatización de toques.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
