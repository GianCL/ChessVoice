package com.chessvoice.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import java.io.File

/**
 * Avatar circular de cuenta Google (AUT-CHESSVOICE-31):
 * - Si existe una foto local legible (`profile_avatar.jpg`), la muestra recortada en círculo (`Crop`).
 * - Si no existe, falla la lectura o el usuario es invitado, muestra el fallback de iniciales.
 */
@Composable
fun ProfileAvatarImage(
    localAvatarPath: String,
    initials: String,
    isGoogleSignedIn: Boolean,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(localAvatarPath, isGoogleSignedIn) {
        if (!isGoogleSignedIn || localAvatarPath.isBlank()) {
            null
        } else {
            runCatching {
                val f = File(localAvatarPath)
                if (f.exists() && f.isFile && f.length() > 0L) {
                    BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Foto de perfil",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    if (isGoogleSignedIn) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isGoogleSignedIn) initials else "?",
                color = if (isGoogleSignedIn) Color.White else ChessVoiceColors.TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.38f).sp
            )
        }
    }
}
