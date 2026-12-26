package com.chessvoice.app.core.personalities

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.LichessOpeningCatalog
import com.chessvoice.core.data.LichessOpeningDatabase
import com.chessvoice.core.data.LichessOpeningMatch

/**
 * Cargador singleton perezoso en memoria para `assets/openings/lichess_eco.tsv` (`AUT-87`, CC0 1.0).
 * No altera `repertoires_v1.db` (`opening_guide`, 16 guías en español) ni bloquea el arranque.
 */
object LichessOpeningStore {
    const val ASSET_PATH = "openings/lichess_eco.tsv"

    @Volatile
    private var cached: LichessOpeningDatabase? = null

    fun get(context: Context): LichessOpeningDatabase {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val loaded = runCatching {
                context.applicationContext.assets.open(ASSET_PATH).use { stream ->
                    LichessOpeningCatalog.parseTsvStream(stream)
                }
            }.getOrElse { LichessOpeningDatabase(emptyList(), parseErrors = 1) }
            cached = loaded
            return loaded
        }
    }
}

@Composable
fun rememberLichessOpenings(): LichessOpeningDatabase {
    val context = LocalContext.current
    return remember(context) { LichessOpeningStore.get(context) }
}

/**
 * Chip compacto de 1 línea para mostrar el código ECO y nombre de apertura en **Partida**,
 * **Online PvP** y **Análisis inteligente** sin saturar pantallas de 720 px (`AUT-87`).
 */
@Composable
fun CompactOpeningBadgeChip(
    match: LichessOpeningMatch,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.AccentBlueSoft,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = match.eco,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ChessVoiceColors.AccentBlue,
                maxLines = 1
            )
            Text(
                text = " · ${match.name}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
