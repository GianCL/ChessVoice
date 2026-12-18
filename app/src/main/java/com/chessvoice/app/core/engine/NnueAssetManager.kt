package com.chessvoice.app.core.engine

import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * Gestor de extracción, verificación criptográfica SHA-256 y recuperación automática
 * ante archivos dañados para la red neuronal NNUE compartida de Stockfish 19.
 *
 * Garantías:
 * 1. Verifica siempre tamaño exacto y SHA-256 real del archivo extraído en almacenamiento interno.
 * 2. Si el archivo existente tiene tamaño distinto o SHA-256 corrupto (incluso con el mismo tamaño),
 *    lo elimina y re-extrae automáticamente una copia íntegra desde los assets del APK.
 * 3. La extracción escribe primero en un archivo temporal (`.tmp`), valida tamaño + SHA-256 en un
 *    solo pase de streaming y solo entonces realiza el reemplazo atómico sobre el destino final.
 * 4. Nunca deja un archivo corrupto en el destino final si el origen falla la verificación.
 */
class NnueAssetManager(
    private val nnueDir: File,
    private val fileName: String,
    private val expectedSizeBytes: Long,
    private val expectedSha256Hex: String,
    private val assetStreamProvider: () -> InputStream
) {
    private val normalizedExpectedSha256 = expectedSha256Hex.lowercase()

    data class VerificationResult(
        val file: File,
        val reextracted: Boolean,
        val sha256Hex: String
    )

    fun targetFile(): File = File(nnueDir, fileName)

    fun ensureVerifiedFile(forceReextract: Boolean = false): VerificationResult {
        if (!nnueDir.exists()) {
            nnueDir.mkdirs()
        }
        cleanupStaleNetworks()

        val target = targetFile()
        if (!forceReextract && target.isFile && target.length() == expectedSizeBytes) {
            val existingSha = runCatching { computeSha256Hex(target) }.getOrNull()
            if (existingSha == normalizedExpectedSha256) {
                return VerificationResult(
                    file = target,
                    reextracted = false,
                    sha256Hex = existingSha
                )
            }
            // Archivo dañado (incluso conservando el mismo tamaño): eliminar para re-extraer
            runCatching { target.delete() }
        } else if (target.exists()) {
            runCatching { target.delete() }
        }

        val tmp = File(nnueDir, "$fileName.tmp")
        if (tmp.exists()) {
            runCatching { tmp.delete() }
        }

        val extractedSha: String
        var totalWritten = 0L
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            assetStreamProvider().use { rawIn ->
                DigestInputStream(rawIn, digest).use { digestIn ->
                    tmp.outputStream().buffered(IO_BUFFER_BYTES).use { output ->
                        val buffer = ByteArray(IO_BUFFER_BYTES)
                        while (true) {
                            val read = digestIn.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalWritten += read
                        }
                        output.flush()
                    }
                }
            }
            extractedSha = digest.digest().toLowerHex()
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }

        if (totalWritten != expectedSizeBytes || tmp.length() != expectedSizeBytes) {
            runCatching { tmp.delete() }
            throw IllegalStateException(
                "Tamaño inválido al extraer red NNUE: $totalWritten bytes (esperado $expectedSizeBytes)"
            )
        }
        if (extractedSha != normalizedExpectedSha256) {
            runCatching { tmp.delete() }
            throw IllegalStateException(
                "SHA-256 inválido al extraer red NNUE: $extractedSha (esperado $normalizedExpectedSha256)"
            )
        }

        if (target.exists()) {
            runCatching { target.delete() }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            runCatching { tmp.delete() }
            val copiedSha = computeSha256Hex(target)
            if (target.length() != expectedSizeBytes || copiedSha != normalizedExpectedSha256) {
                runCatching { target.delete() }
                throw IllegalStateException(
                    "Falló la verificación SHA-256 tras copiar la red NNUE al destino final ($copiedSha)"
                )
            }
        }

        return VerificationResult(
            file = target,
            reextracted = true,
            sha256Hex = extractedSha
        )
    }

    fun invalidateExtractedFile() {
        runCatching { targetFile().delete() }
        runCatching { File(nnueDir, "$fileName.tmp").delete() }
    }

    private fun cleanupStaleNetworks() {
        nnueDir.listFiles()?.forEach { existing ->
            val isExpected = existing.name == fileName
            val isStaleNnue = existing.name.endsWith(".nnue") || existing.name.endsWith(".nnue.tmp")
            if (!isExpected && isStaleNnue) {
                runCatching { existing.delete() }
            }
        }
    }

    companion object {
        private const val IO_BUFFER_BYTES = 256 * 1024

        fun computeSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered(IO_BUFFER_BYTES).use { input ->
                val buffer = ByteArray(IO_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toLowerHex()
        }

        private fun ByteArray.toLowerHex(): String = buildString(size * 2) {
            for (b in this@toLowerHex) {
                val v = b.toInt() and 0xFF
                append(HEX_CHARS[v ushr 4])
                append(HEX_CHARS[v and 0x0F])
            }
        }

        private const val HEX_CHARS = "0123456789abcdef"
    }
}
