package com.chessvoice.app.core.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

class NnueAssetManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val samplePayload = ByteArray(128 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
    private val sampleSha256 = sha256Hex(samplePayload)

    @Test
    fun extractsOnceVerifiesSha256AndReusesHealthyFile() {
        val dir = tempFolder.newFolder("nnue")
        var openCount = 0
        val manager = NnueAssetManager(
            nnueDir = dir,
            fileName = "nn-test.nnue",
            expectedSizeBytes = samplePayload.size.toLong(),
            expectedSha256Hex = sampleSha256,
            assetStreamProvider = {
                openCount++
                ByteArrayInputStream(samplePayload)
            }
        )

        val first = manager.ensureVerifiedFile()
        assertTrue(first.reextracted)
        assertEquals(sampleSha256, first.sha256Hex)
        assertEquals(1, openCount)
        assertArrayEquals(samplePayload, first.file.readBytes())

        val second = manager.ensureVerifiedFile()
        assertFalse(second.reextracted)
        assertEquals(sampleSha256, second.sha256Hex)
        assertEquals(1, openCount)
    }

    @Test
    fun recoversAutomaticallyFromSameSizeCorruptedFile() {
        val dir = tempFolder.newFolder("nnue_corrupt_same_size")
        var openCount = 0
        val manager = NnueAssetManager(
            nnueDir = dir,
            fileName = "nn-test.nnue",
            expectedSizeBytes = samplePayload.size.toLong(),
            expectedSha256Hex = sampleSha256,
            assetStreamProvider = {
                openCount++
                ByteArrayInputStream(samplePayload)
            }
        )

        val initial = manager.ensureVerifiedFile()
        assertEquals(1, openCount)

        // Corromper bytes conservando EXACTAMENTE el mismo tamaño de archivo
        RandomAccessFile(initial.file, "rw").use { raf ->
            raf.seek(0L)
            raf.writeByte(samplePayload[0].toInt() xor 0xFF)
            raf.seek((samplePayload.size / 2).toLong())
            raf.writeByte(samplePayload[samplePayload.size / 2].toInt() xor 0xAA)
        }
        assertEquals(samplePayload.size.toLong(), initial.file.length())
        assertFalse(NnueAssetManager.computeSha256Hex(initial.file) == sampleSha256)

        val recovered = manager.ensureVerifiedFile()
        assertTrue(recovered.reextracted)
        assertEquals(2, openCount)
        assertEquals(sampleSha256, recovered.sha256Hex)
        assertEquals(sampleSha256, NnueAssetManager.computeSha256Hex(recovered.file))
        assertArrayEquals(samplePayload, recovered.file.readBytes())
    }

    @Test
    fun recoversFromTruncatedFileAndCleansStaleNetworks() {
        val dir = tempFolder.newFolder("nnue_truncated")
        val staleOld = File(dir, "nn-5af11540bbfe.nnue").apply { writeText("old") }
        val staleTmp = File(dir, "nn-test.nnue.tmp").apply { writeText("partial") }
        val target = File(dir, "nn-test.nnue").apply { writeBytes(ByteArray(32)) }

        val manager = NnueAssetManager(
            nnueDir = dir,
            fileName = "nn-test.nnue",
            expectedSizeBytes = samplePayload.size.toLong(),
            expectedSha256Hex = sampleSha256,
            assetStreamProvider = { ByteArrayInputStream(samplePayload) }
        )

        val result = manager.ensureVerifiedFile()
        assertTrue(result.reextracted)
        assertEquals(sampleSha256, NnueAssetManager.computeSha256Hex(target))
        assertFalse(staleOld.exists())
        assertFalse(staleTmp.exists())
    }

    @Test
    fun rejectsCorruptedSourceStreamWithoutLeavingBadTarget() {
        val dir = tempFolder.newFolder("nnue_bad_source")
        val badPayload = samplePayload.copyOf().also { it[10] = (it[10].toInt() xor 0x55).toByte() }
        val manager = NnueAssetManager(
            nnueDir = dir,
            fileName = "nn-test.nnue",
            expectedSizeBytes = samplePayload.size.toLong(),
            expectedSha256Hex = sampleSha256,
            assetStreamProvider = { ByteArrayInputStream(badPayload) }
        )

        val ex = assertThrows(IllegalStateException::class.java) {
            manager.ensureVerifiedFile()
        }
        assertTrue(ex.message.orEmpty().contains("SHA-256"))
        assertFalse(File(dir, "nn-test.nnue").exists())
        assertFalse(File(dir, "nn-test.nnue.tmp").exists())
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
