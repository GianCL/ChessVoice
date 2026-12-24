package com.chessvoice.app.core.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Caché local **offline-first** para la foto de perfil de Google (AUT-CHESSVOICE-31).
 * - Sin librerías externas pesadas (usa `HttpURLConnection` + `BitmapFactory` con `inSampleSize`).
 * - Limita la descarga a `512 KB`, timeouts de `5 s` y dimensión máxima de `256 px` para cuidar la RAM.
 * - La foto jamás se envía ni se devuelve en `/api/tactics/leaderboard`.
 */
object ProfileAvatarCache {
    private const val FILE_NAME = "profile_avatar.jpg"
    private const val MAX_BYTES = 512 * 1024
    private const val MAX_DIM_PX = 256
    private const val TIMEOUT_MS = 5_000

    fun avatarFile(context: Context): File = File(context.filesDir, FILE_NAME)

    suspend fun downloadAndCache(context: Context, photoUrl: String): String? =
        withContext(Dispatchers.IO) {
            val cleanUrl = photoUrl.trim()
            if (!cleanUrl.startsWith("https://")) return@withContext null

            runCatching {
                val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = true
                }
                val bytes = try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    conn.inputStream.use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_BYTES) return@runCatching null
                            out.write(buf, 0, read)
                        }
                    }
                    out.toByteArray()
                } finally {
                    conn.disconnect()
                }

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM_PX)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@runCatching null

                val target = avatarFile(context)
                val tmp = File(context.filesDir, "$FILE_NAME.tmp")
                try {
                    tmp.outputStream().use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                    }
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    target.absolutePath
                } finally {
                    bmp.recycle()
                }
            }.getOrNull()
        }

    fun clearAvatar(context: Context) {
        runCatching {
            val f = avatarFile(context)
            if (f.exists()) f.delete()
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            if (tmp.exists()) tmp.delete()
        }
    }

    internal fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= maxDim && height / (sample * 2) >= maxDim) {
            sample *= 2
        }
        return sample
    }
}
