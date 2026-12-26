package com.chessvoice.app.core.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Elemento de audio descubierto dentro de una carpeta elegida por el usuario vía
 * **Storage Access Framework (`OpenDocumentTree`)**, sin requerir `READ_MEDIA_AUDIO`
 * ni `READ_EXTERNAL_STORAGE`.
 */
data class CustomMusicTrack(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long = 0L
)

data class CustomMusicFolderScan(
    val treeUriString: String,
    val folderDisplayName: String,
    val tracks: List<CustomMusicTrack>,
    val accessible: Boolean
)

/**
 * Política pura para escaneo SAF de carpeta propia de música (`AUT-74`).
 */
object CustomMusicFolderPolicy {
    val SUPPORTED_EXTENSIONS: Set<String> = setOf("mp3", "ogg", "wav", "m4a")
    const val MAX_TRACKS = 200
    const val MAX_FILE_BYTES = 80L * 1024L * 1024L // 80 MB por archivo para evitar pistas gigantes

    fun isSupportedAudioFile(displayName: String, mimeType: String? = null): Boolean {
        val clean = displayName.trim()
        if (clean.isEmpty() || clean.startsWith(".")) return false
        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext in SUPPORTED_EXTENSIONS) return true
        val mime = mimeType?.lowercase().orEmpty()
        return mime in setOf("audio/mpeg", "audio/mp3", "audio/ogg", "application/ogg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/x-m4a")
    }

    fun isIgnoredSubfolder(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.isEmpty() ||
            lower.startsWith(".") ||
            lower in setOf("android", "dcim", "thumbnails", "cache", "whatsapp", "telegram", "node_modules")
    }

    fun cleanFolderLabel(rawName: String?, treeUriString: String): String {
        val clean = rawName?.trim().orEmpty()
        if (clean.isNotEmpty()) return clean.take(40)
        val decoded = runCatching { Uri.decode(treeUriString) }.getOrDefault(treeUriString)
        return decoded.substringAfterLast(':').substringAfterLast('/').trim().ifBlank { "Carpeta personal" }.take(40)
    }

    fun filterTrackNames(names: List<String>): List<String> =
        names.filter { isSupportedAudioFile(it) }.take(MAX_TRACKS)
}

/**
 * Gestor ligero de carpeta propia con SAF (`OpenDocumentTree`), sin dependencias adicionales
 * (`DocumentsContract` + `ContentResolver`) y con escaneo siempre en `Dispatchers.IO`.
 */
object CustomMusicFolderManager {

    fun persistReadPermission(context: Context, treeUri: Uri): Boolean = runCatching {
        val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
        true
    }.getOrDefault(false)

    fun revokeReadPermissionSafely(context: Context, treeUriString: String?) {
        if (treeUriString.isNullOrBlank()) return
        runCatching {
            val uri = treeUriString.toUri()
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun scanFolder(context: Context, treeUriString: String?): CustomMusicFolderScan =
        withContext(Dispatchers.IO) {
            if (treeUriString.isNullOrBlank()) {
                return@withContext CustomMusicFolderScan("", "", emptyList(), accessible = false)
            }
            runCatching {
                val treeUri = treeUriString.toUri()
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val folderLabel = querySingleDisplayName(context, treeUri, rootDocId)
                    .let { CustomMusicFolderPolicy.cleanFolderLabel(it, treeUriString) }

                val found = mutableListOf<CustomMusicTrack>()
                val queue = ArrayDeque<String>()
                queue.add(rootDocId)
                val visited = mutableSetOf<String>()
                var depth = 0
                val cr = context.contentResolver
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                )

                while (queue.isNotEmpty() && found.size < CustomMusicFolderPolicy.MAX_TRACKS && visited.size < 25) {
                    val parentId = queue.removeFirst()
                    if (!visited.add(parentId)) continue
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                    cr.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                        while (cursor.moveToNext() && found.size < CustomMusicFolderPolicy.MAX_TRACKS) {
                            val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                            val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                if (depth < 2 && !CustomMusicFolderPolicy.isIgnoredSubfolder(name)) {
                                    queue.add(docId)
                                }
                            } else if (
                                size <= CustomMusicFolderPolicy.MAX_FILE_BYTES &&
                                CustomMusicFolderPolicy.isSupportedAudioFile(name, mime)
                            ) {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                found += CustomMusicTrack(
                                    uriString = docUri.toString(),
                                    displayName = name.substringBeforeLast('.').ifBlank { name },
                                    sizeBytes = size
                                )
                            }
                        }
                    }
                    depth++
                }

                CustomMusicFolderScan(
                    treeUriString = treeUriString,
                    folderDisplayName = folderLabel,
                    tracks = found.sortedBy { it.displayName.lowercase() },
                    accessible = true
                )
            }.getOrElse {
                CustomMusicFolderScan(
                    treeUriString = treeUriString,
                    folderDisplayName = CustomMusicFolderPolicy.cleanFolderLabel(null, treeUriString),
                    tracks = emptyList(),
                    accessible = false
                )
            }
        }

    private fun querySingleDisplayName(context: Context, treeUri: Uri, docId: String): String? =
        runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
}
