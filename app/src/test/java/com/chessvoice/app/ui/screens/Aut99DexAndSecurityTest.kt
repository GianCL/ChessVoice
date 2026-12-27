package com.chessvoice.app.ui.screens

import com.chessvoice.core.engine.NnuePackManager
import com.chessvoice.core.engine.NnuePackState
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.file.Files

/**
 * Tests JVM de `AUT-99-DEX-HEADROOM-AND-AUDIT-POLISH`:
 * - Validación estricta de redirecciones HTTPS en `NnuePackManager`.
 * - Bloqueo de degradación a `http://`, dominios no autorizados, falta de `Location` y bucles de redirección.
 */
class Aut99DexAndSecurityTest {

    @Test
    fun allowsOfficialGitHubHttpsHostsAndRejectsHttpOrForeignHosts() {
        assertTrue(NnuePackManager.isAllowedDownloadUrl("https://github.com/GianCL/ChessVoice/releases/download/engine-nnue-v1/nn-1a298aa575a0.nnue"))
        assertTrue(NnuePackManager.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset-123/nnue"))
        assertTrue(NnuePackManager.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/asset"))
        assertFalse(NnuePackManager.isAllowedDownloadUrl("http://github.com/GianCL/ChessVoice/releases/download/engine-nnue-v1/nn.nnue"))
        assertFalse(NnuePackManager.isAllowedDownloadUrl("https://evil.example.com/nn.nnue"))
        assertFalse(NnuePackManager.isAllowedDownloadUrl("https://notgithub.com/asset"))
        assertFalse(NnuePackManager.isAllowedDownloadUrl("file:///tmp/nn.nnue"))
        assertFalse(NnuePackManager.isAllowedDownloadUrl(""))
    }

    @Test
    fun redirectValidationAllowsGitHubHttpsAndBlocksDowngradeOrForeignHost() {
        val origin = "https://github.com/GianCL/ChessVoice/releases/download/engine-nnue-v1/nn-1a298aa575a0.nnue"
        val valid = NnuePackManager.resolveValidatedRedirectTarget(
            origin,
            "https://objects.githubusercontent.com/release-blob-123?sig=abc"
        )
        assertTrue(valid.startsWith("https://objects.githubusercontent.com/"))

        // Downgrade a http:// debe rechazarse
        val downgradeRejected = runCatching {
            NnuePackManager.resolveValidatedRedirectTarget(
                origin,
                "http://objects.githubusercontent.com/release-blob-123"
            )
        }.isFailure
        assertTrue(downgradeRejected)

        // Dominio ajeno debe rechazarse
        val foreignRejected = runCatching {
            NnuePackManager.resolveValidatedRedirectTarget(
                origin,
                "https://attacker.example.org/payload.nnue"
            )
        }.isFailure
        assertTrue(foreignRejected)

        // Falta de cabecera Location debe rechazarse
        val missingLocRejected = runCatching {
            NnuePackManager.resolveValidatedRedirectTarget(origin, "   ")
        }.isFailure
        assertTrue(missingLocRejected)
    }

    @Test
    fun downloaderRejectsForeignRedirectAndExceedingMaxRedirects() {
        val tmpDir = Files.createTempDirectory("nnue-sec-test").toFile()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        try {
            server.createContext("/foreign") { ex ->
                ex.responseHeaders.add("Location", "https://evil.example.com/nn.nnue")
                ex.sendResponseHeaders(302, -1)
                ex.close()
            }
            server.createContext("/loop") { ex ->
                ex.responseHeaders.add("Location", "http://127.0.0.1:$port/loop")
                ex.sendResponseHeaders(302, -1)
                ex.close()
            }
            server.start()

            val mgrForeign = NnuePackManager(
                nnueDir = tmpDir,
                downloadUrl = "http://127.0.0.1:$port/foreign",
                allowLoopbackHttpForTests = true
            )
            val resForeign = mgrForeign.downloadAndInstallSync()
            assertTrue(resForeign is NnuePackState.Error)
            assertFalse(mgrForeign.targetFile.exists())

            val mgrLoop = NnuePackManager(
                nnueDir = tmpDir,
                downloadUrl = "http://127.0.0.1:$port/loop",
                allowLoopbackHttpForTests = true
            )
            val resLoop = mgrLoop.downloadAndInstallSync()
            assertTrue(resLoop is NnuePackState.Error)
            val errMsg = (resLoop as NnuePackState.Error).message
            assertEquals(true, errMsg.contains("redirecciones", ignoreCase = true))
        } finally {
            server.stop(0)
            tmpDir.deleteRecursively()
        }
    }
}
