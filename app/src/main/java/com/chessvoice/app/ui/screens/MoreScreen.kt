package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chessvoice.app.BuildConfig
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.UpdaterUiState
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.ChessVoiceLogoMark
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.SavedGameRecord

/**
 * Pestaña «Más» inspirada directamente en el menú «Más» de Lichess Mobile:
 * secciones agrupadas limpias para Herramientas, Entrenamiento y Preferencias/Actualizador.
 */
@Composable
fun MoreScreen(
    savedGames: List<SavedGameRecord>,
    engineDiagnostics: EngineRuntimeDiagnostics,
    updaterState: UpdaterUiState,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenCoordinates: () -> Unit,
    onOpenPhysicalBoard: () -> Unit,
    onOpenClock: () -> Unit = {},
    onOpenBlindfold: () -> Unit,
    onOpenOpponents: () -> Unit,
    onOpenOtbCameraLab: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera sobria con emblema Chess Voice
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChessVoiceLogoMark(size = 32.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Reyes del Ajedrez",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ChessVoiceColors.TextPrimary
                )
                Text(
                    text = "Entrena como un maestro · Tecnología Chess Voice · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Preferencias / Ajustes",
                    tint = ChessVoiceColors.TextPrimary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LichessSectionHeader(title = "Herramientas")
            LichessListSection {
                LichessListRow(
                    title = "Reloj de ajedrez",
                    subtitle = "Reloj LED de torneo: Fischer, Delay, Bronstein, Byo-yomi y Arena",
                    icon = Icons.Default.Timer,
                    iconTint = androidx.compose.ui.graphics.Color(0xFFF5A623),
                    showChevron = true,
                    onClick = onOpenClock
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Tablero de análisis e historial",
                    subtitle = "Revisa partidas guardadas, exporta PGN y evalúa con Stockfish",
                    icon = Icons.Default.Analytics,
                    iconTint = ChessVoiceColors.AccentBlue,
                    trailingText = if (savedGames.isNotEmpty()) "${savedGames.size}" else null,
                    showChevron = true,
                    onClick = onOpenHistory
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Estadísticas reales",
                    subtitle = "Elo estimado, resultados, precisión de voz y tiempo en tablero físico",
                    icon = Icons.Default.BarChart,
                    iconTint = ChessVoiceColors.AccentEmerald,
                    showChevron = true,
                    onClick = onOpenStats
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Entrenar coordenadas",
                    subtitle = "Identifica casillas al instante por tacto o voz en español",
                    icon = Icons.Default.GridOn,
                    iconTint = ChessVoiceColors.AccentCyan,
                    showChevron = true,
                    onClick = onOpenCoordinates
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Modo tablero físico",
                    subtitle = "Interfaz manos libres optimizada para jugar sobre tablero real",
                    icon = Icons.Default.GraphicEq,
                    iconTint = ChessVoiceColors.AccentEmerald,
                    showChevron = true,
                    onClick = onOpenPhysicalBoard
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Partida a ciegas",
                    subtitle = "Entrenamiento sin tablero con confirmación hablada dual y comandos",
                    icon = Icons.Default.VisibilityOff,
                    iconTint = ChessVoiceColors.AccentGold,
                    showChevron = true,
                    onClick = onOpenBlindfold
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Catálogo de oponentes",
                    subtitle = "${com.chessvoice.core.personalities.BuiltInPersonalities.allPersonalities().size} oponentes con estilos únicos",
                    icon = Icons.Default.Groups,
                    iconTint = ChessVoiceColors.AccentGold,
                    showChevron = true,
                    onClick = onOpenOpponents
                )
                if (BuildConfig.ENABLE_OTB_CAMERA_LAB) {
                    LichessInsetDivider()
                    LichessListRow(
                        title = "Tablero físico (Beta)",
                        subtitle = "Cámara · Voz Reina · PGN en memoria · Lichess Broadcast (DRY_RUN)",
                        icon = Icons.Default.CameraAlt,
                        iconTint = ChessVoiceColors.AccentCyan,
                        trailingText = "LAB",
                        showChevron = true,
                        onClick = onOpenOtbCameraLab
                    )
                }
            }

            LichessSectionHeader(title = "Aplicación")
            LichessListSection {
                LichessListRow(
                    title = "Preferencias / Ajustes",
                    subtitle = "Tema, piezas, tablero y voz",
                    icon = Icons.Default.Settings,
                    iconTint = ChessVoiceColors.AccentBlue,
                    showChevron = true,
                    onClick = onOpenSettings
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Actualizaciones oficiales",
                    subtitle = updaterState.availableRelease?.let {
                        "Nueva versión ${it.versionName} disponible en GitHub Releases"
                    } ?: "github.com/GianCL/ChessVoice · Verificación criptográfica v2/v3",
                    icon = Icons.Default.SystemUpdate,
                    iconTint = if (updaterState.availableRelease != null) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    trailingText = "v${BuildConfig.VERSION_NAME}",
                    showChevron = true,
                    onClick = onOpenSettings
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.MORE,
            onNavigate = onNavigateTab
        )
    }
}
