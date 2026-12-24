package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.AppThemeDefinition
import com.chessvoice.core.data.BoardThemeCatalog

private fun String.hexColor(): Color = Color(BoardThemeCatalog.parseHexColorArgb(this))

/**
 * Selector visual de los **8 temas oficiales de apariencia de `E:\ReyesDelAjedrez-Web`**
 * (`Clásico`, `Bosque`, `Océano`, `Hielo`, `Dorado`, `Rosa`, `Volcán`, `Noche`) +
 * respaldo **`Claro`** para modo diurno (AUT-CHESSVOICE-34).
 */
@Composable
fun AppThemePreviewGrid(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppThemeCatalog.all.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { def ->
                    AppThemeMiniCard(
                        theme = def,
                        selected = def.id == selectedThemeId,
                        onClick = { onSelectTheme(def.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppThemeMiniCard(
    theme: AppThemeDefinition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = theme.backgroundHex.hexColor()
    val surf = theme.surfaceHex.hexColor()
    val accent = theme.accentHex.hexColor()
    val primary = theme.primaryHex.hexColor()
    val textP = theme.textPrimaryHex.hexColor()
    val borderColor = if (selected) accent else theme.borderAccentHex.hexColor().copy(alpha = 0.45f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(7.dp)
    ) {
        // Mini-maqueta de tarjeta + acento + texto real del tema
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(surf)
                .border(0.75.dp, theme.dividerHex.hexColor(), RoundedCornerShape(7.dp))
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(primary))
                    Spacer(modifier = Modifier.weight(1f))
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Activo",
                            tint = accent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(textP.copy(alpha = 0.85f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent.copy(alpha = 0.85f))
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "${theme.icon} ${theme.displayName}",
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textP,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = theme.sourceTag,
            fontSize = 8.sp,
            color = theme.textSecondaryHex.hexColor(),
            maxLines = 1
        )
    }
}

/**
 * Diálogo rápido desde la cabecera de Inicio para cambiar entre los 8 temas oficiales web + Claro.
 */
@Composable
fun AppThemeQuickDialog(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    onSyncBoardTheme: ((String) -> Unit)? = null,
    selectedBackgroundId: String? = null,
    onSelectBackground: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val active = AppThemeCatalog.resolve(selectedThemeId)
    val hasBackgroundTab = selectedBackgroundId != null && onSelectBackground != null
    var activeTab by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Apariencia de la app",
                style = MaterialTheme.typography.titleLarge,
                color = ChessVoiceColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasBackgroundTab) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Tema de color", "Fondo de Inicio").forEachIndexed { idx, label ->
                            val isTab = activeTab == idx
                            Surface(
                                color = if (isTab) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = idx }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTab) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (!hasBackgroundTab || activeTab == 0) {
                    Text(
                        text = "Los 8 temas oficiales de Reyes del Ajedrez Web más el modo Claro. Se aplican al instante en toda la aplicación.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    AppThemePreviewGrid(
                        selectedThemeId = selectedThemeId,
                        onSelectTheme = onSelectTheme,
                        columns = 3
                    )
                    val matchingBoard = active.matchingBoardThemeId
                    if (matchingBoard != null && onSyncBoardTheme != null) {
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                                .clickable { onSyncBoardTheme(matchingBoard) }
                        ) {
                            Text(
                                text = "Aplicar también tablero «${active.displayName}»",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.AccentBlue,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Elige uno de los 9 fondos ilustrados o Liso minimalista. Al cambiar de tema se aplica automáticamente su fondo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    AppBackgroundPreviewGrid(
                        selectedBackgroundId = selectedBackgroundId.orEmpty(),
                        onSelectBackground = { id -> onSelectBackground?.invoke(id) },
                        columns = 3
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = ChessVoiceColors.Surface
    )
}
