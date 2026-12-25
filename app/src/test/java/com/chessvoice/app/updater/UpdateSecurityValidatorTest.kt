package com.chessvoice.app.core.updater

import com.chessvoice.core.chess.Color
import com.chessvoice.core.data.ActiveSessionSnapshot
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BoardThemeId
import com.chessvoice.core.data.CompletedMatchRecord
import com.chessvoice.core.data.FileActiveSessionStore
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.data.FileSavedGamesStore
import com.chessvoice.core.data.FileTacticsProgressStore
import com.chessvoice.core.data.FileUserTrainingStatsStore
import com.chessvoice.core.data.MatchOutcome
import com.chessvoice.core.data.PieceSetId
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.TacticsProgress
import com.chessvoice.core.data.UserTrainingStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UpdateSecurityValidatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `resolves official github channel automatically even from empty legacy prefs`() {
        assertEquals("GianCL" to "ChessVoice", OfficialUpdateChannel.resolveRepo("", ""))
        assertEquals("GianCL" to "ChessVoice", OfficialUpdateChannel.resolveRepo(null, null))
        assertEquals("GianCL" to "ChessVoice", OfficialUpdateChannel.resolveRepo("   ", " "))
        assertEquals("GianCL", AppPreferences().updateRepoOwner)
        assertEquals("ChessVoice", AppPreferences().updateRepoName)
    }

    @Test
    fun `enforces https github hosts minSdk sha256 and downgrade protection`() {
        val validSha = "a".repeat(64)
        val okRelease = ReleaseUpdateInfo(
            versionName = "1.1",
            versionCode = 2,
            downloadUrl = "https://github.com/GianCL/ChessVoice/releases/download/v1.1/ChessVoice-1.1.apk",
            expectedSha256 = validSha,
            releaseNotes = "Mejoras",
            minSdkVersion = 26,
            expectedSignerCertSha256 = OfficialUpdateChannel.RELEASE_CERT_SHA256
        )
        // Compatible con Android 8 (API 26) y Android 9 (API 28)
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", okRelease, deviceSdkInt = 26) is UpdateValidationResult.Valid
        )
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", okRelease, deviceSdkInt = 28) is UpdateValidationResult.Valid
        )

        // Rechazar HTTP
        val httpRelease = okRelease.copy(downloadUrl = "http://github.com/GianCL/ChessVoice/app.apk")
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", httpRelease) is UpdateValidationResult.Rejected
        )

        // Rechazar dominio ajeno a GitHub aunque sea HTTPS
        val foreignHost = okRelease.copy(downloadUrl = "https://malicious.example.com/ChessVoice-1.1.apk")
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", foreignHost) is UpdateValidationResult.Rejected
        )
        assertTrue(
            UpdateSecurityValidator.isAllowedGitHubHttpsUrl("https://objects.githubusercontent.com/github-production-release-asset/123")
        )
        assertFalse(
            UpdateSecurityValidator.isAllowedGitHubHttpsUrl("https://github.com.evil.org/release.apk")
        )

        // Rechazar minSdk incompatible con Android 8 / Android 9
        val futureSdkRelease = okRelease.copy(minSdkVersion = 30)
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", futureSdkRelease, deviceSdkInt = 26) is UpdateValidationResult.Rejected
        )
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", futureSdkRelease, deviceSdkInt = 28) is UpdateValidationResult.Rejected
        )

        // Rechazar downgrade o mismo versionCode
        val sameCode = okRelease.copy(versionCode = 1)
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(1, "1.0", sameCode) is UpdateValidationResult.Rejected
        )
        val lowerCode = okRelease.copy(versionCode = 1, versionName = "1.0")
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(2, "1.1", lowerCode) is UpdateValidationResult.Rejected
        )

        // Permitir pre-release o mismo versionName cuando versionCode es estrictamente superior (v1.4-rc39 code 6 > 1.4 code 5)
        val rcSameNameHigherCode = okRelease.copy(versionName = "1.4-rc39", versionCode = 6, isPrerelease = true)
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(5, "1.4", rcSameNameHigherCode) is UpdateValidationResult.Valid
        )
        // Rechazar downgrade semántico incluso si alguien publicase un versionCode mayor por error
        val lowerName = okRelease.copy(versionName = "1.3", versionCode = 9)
        assertTrue(
            UpdateSecurityValidator.validateReleaseCandidate(5, "1.4", lowerName) is UpdateValidationResult.Rejected
        )

        // Extracción robusta de SHA-256 (asset.digest, archivo .sha256, cuerpo "SHA-256:") y versionCode ("=" o ":")
        val shaHex = "401cb2ef2661d5a3772d8c1cdc558ce225632aceb3f94a57fde327f8f2ddaf7f"
        assertEquals(shaHex, UpdateSecurityValidator.extractSha256("sha256:$shaHex", ""))
        assertEquals(shaHex, UpdateSecurityValidator.extractSha256(null, "", "$shaHex  ReyesDelAjedrez-1.4-AUT26-CANDIDATO-39.apk"))
        assertEquals(shaHex, UpdateSecurityValidator.extractSha256(null, "Candidato v1.4-rc39. SHA-256: $shaHex"))
        assertEquals(6, UpdateSecurityValidator.extractVersionCode("versionCode=6", ""))
        assertEquals(6, UpdateSecurityValidator.extractVersionCode("sin codigo", "Reyes del Ajedrez v1.4-rc39 (versionCode 6)"))

        // Caché diaria vs refresco manual forzado
        val now = 100_000_000L
        assertFalse(UpdateSecurityValidator.shouldRunUpdateCheck(now, now - 60_000L, forceRefresh = false))
        assertTrue(UpdateSecurityValidator.shouldRunUpdateCheck(now, now - 60_000L, forceRefresh = true))
        assertTrue(UpdateSecurityValidator.shouldRunUpdateCheck(now, now - UpdateSecurityValidator.AUTO_CHECK_INTERVAL_MS, forceRefresh = false))

        // Progresión semántica 1.0 -> 1.1 -> ... -> 1.9 -> 2.0 -> 2.1 y limpieza de sufijo -rcXX
        assertTrue(UpdateSecurityValidator.compareVersionNames("1.1", "1.0") > 0)
        assertTrue(UpdateSecurityValidator.compareVersionNames("2.0", "1.9") > 0)
        assertTrue(UpdateSecurityValidator.compareVersionNames("2.1", "2.0") > 0)
        assertEquals(0, UpdateSecurityValidator.compareVersionNames("v1.0", "1.0"))
        assertEquals(0, UpdateSecurityValidator.compareVersionNames("v1.4-rc39", "1.4"))
    }

    @Test
    fun `verifies file sha256 packageName versionCode manifest consistency and signature match`() {
        val file = tempFolder.newFile("sample.apk")
        file.writeText("chessvoice-test-payload", Charsets.UTF_8)
        val sha = UpdateSecurityValidator.computeSha256Hex(file)
        assertTrue(UpdateSecurityValidator.verifySha256(sha, sha.uppercase()))
        assertFalse(UpdateSecurityValidator.verifySha256(sha, "0".repeat(64)))

        val cert = setOf(OfficialUpdateChannel.RELEASE_CERT_SHA256)
        assertTrue(
            UpdateSecurityValidator.validateDownloadedApkMetadata(
                expectedPackageName = "com.chessvoice.app",
                currentVersionCode = 1,
                installedCertSha256 = cert,
                apkPackageName = "com.chessvoice.app",
                apkVersionCode = 2L,
                apkCertSha256 = cert,
                expectedManifestVersionCode = 2,
                expectedManifestCertSha256 = OfficialUpdateChannel.RELEASE_CERT_SHA256
            ) is UpdateValidationResult.Valid
        )

        // Rechazar certificado diferente
        assertTrue(
            UpdateSecurityValidator.validateDownloadedApkMetadata(
                expectedPackageName = "com.chessvoice.app",
                currentVersionCode = 1,
                installedCertSha256 = cert,
                apkPackageName = "com.chessvoice.app",
                apkVersionCode = 2L,
                apkCertSha256 = setOf("2".repeat(64))
            ) is UpdateValidationResult.Rejected
        )

        // Rechazar discrepancia entre manifiesto y versionCode del APK
        assertTrue(
            UpdateSecurityValidator.validateDownloadedApkMetadata(
                expectedPackageName = "com.chessvoice.app",
                currentVersionCode = 1,
                installedCertSha256 = cert,
                apkPackageName = "com.chessvoice.app",
                apkVersionCode = 3L,
                apkCertSha256 = cert,
                expectedManifestVersionCode = 2
            ) is UpdateValidationResult.Rejected
        )

        // Rechazar paquete diferente
        assertTrue(
            UpdateSecurityValidator.validateDownloadedApkMetadata(
                expectedPackageName = "com.chessvoice.app",
                currentVersionCode = 1,
                installedCertSha256 = cert,
                apkPackageName = "com.other.app",
                apkVersionCode = 2L,
                apkCertSha256 = cert
            ) is UpdateValidationResult.Rejected
        )
    }

    @Test
    fun `cryptographically verifies real signed release apk and rejects payload or signature tampering`() {
        val fake = tempFolder.newFile("tampered-garbage.apk")
        fake.writeText("not-a-valid-apk-file-at-all-0123456789012345678901234567890123456789")
        assertTrue(ApkSignatureInspector.verifyApkSignature(fake) is ApkSignatureVerificationResult.Invalid)
        assertTrue(ApkSignatureInspector.extractSignerCertSha256(fake).isEmpty())

        val releaseApk = File("build/outputs/apk/release/app-release.apk")
        if (!releaseApk.exists()) return

        // 1. El APK real firmado debe superar la verificación criptográfica completa (Android 8 API 26 y Android 9 API 28)
        for (sdk in listOf(26, 28, 34)) {
            val verified = ApkSignatureInspector.verifyApkSignature(releaseApk, runtimeSdkInt = sdk)
            assertTrue("Falló verificación criptográfica en API $sdk: $verified", verified is ApkSignatureVerificationResult.Verified)
            val ok = verified as ApkSignatureVerificationResult.Verified
            assertEquals("APK Signature Scheme v2", ok.scheme)
            assertEquals(setOf(OfficialUpdateChannel.RELEASE_CERT_SHA256), ok.signerCertSha256)
        }

        // 2. Ataque de manipulación de payload ZIP (1 bit alterado dejando intacto el APK Signing Block y el certificado real):
        //    Una simple extracción de certificado dejaría pasar esto; la verificación criptográfica DEBE rechazarlo.
        val payloadTampered = tempFolder.newFile("payload-tampered.apk")
        releaseApk.copyTo(payloadTampered, overwrite = true)
        RandomAccessFile(payloadTampered, "rw").use { raf ->
            raf.seek(128L) // dentro de los datos ZIP iniciales, lejos del bloque de firma
            val orig = raf.readByte()
            raf.seek(128L)
            raf.writeByte(orig.toInt() xor 0x01)
        }
        val payloadResult = ApkSignatureInspector.verifyApkSignature(payloadTampered, runtimeSdkInt = 28)
        assertTrue(
            "Un APK con payload manipulado DEBE fallar la verificación criptográfica: $payloadResult",
            payloadResult is ApkSignatureVerificationResult.Invalid
        )
        assertTrue(ApkSignatureInspector.extractSignerCertSha256(payloadTampered).isEmpty())

        // 3. Ataque de manipulación directa sobre el bloque APK Signature Scheme v2 (0x7109871a)
        //    (evitando el bloque de relleno VERITY_PADDING_BLOCK_ID 0x42726577 al final del APK Signing Block):
        val sigTampered = tempFolder.newFile("sig-tampered.apk")
        releaseApk.copyTo(sigTampered, overwrite = true)
        var cdOffsetFound = -1L
        RandomAccessFile(sigTampered, "rw").use { raf ->
            val len = raf.length()
            val tail = ByteArray(minOf(len, 65_557L).toInt())
            raf.seek(len - tail.size)
            raf.readFully(tail)
            var eocdPos = -1
            for (p in tail.size - 22 downTo 0) {
                val sig = ByteBuffer.wrap(tail, p, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (sig == 0x06054b50) {
                    val cLen = ByteBuffer.wrap(tail, p + 20, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                    if (p + 22 + cLen == tail.size) {
                        eocdPos = p
                        break
                    }
                }
            }
            assertTrue(eocdPos >= 0)
            val cdOffset = ByteBuffer.wrap(tail, eocdPos + 16, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            cdOffsetFound = cdOffset
            // Leer el APK Signing Block y localizar el par ID = 0x7109871a (v2)
            val footer = ByteArray(24)
            raf.seek(cdOffset - 24L)
            raf.readFully(footer)
            val blockSize = ByteBuffer.wrap(footer, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
            val blockStart = cdOffset - (blockSize + 8L)
            val blockBytes = ByteArray((blockSize + 8L).toInt())
            raf.seek(blockStart)
            raf.readFully(blockBytes)
            val bb = ByteBuffer.wrap(blockBytes).order(ByteOrder.LITTLE_ENDIAN)
            bb.getLong() // header size
            var v2ValueOffsetInFile = -1L
            var v2ValueLen = 0
            while (bb.position() + 12 <= blockBytes.size - 24) {
                val pairLen = bb.getLong()
                val id = bb.getInt()
                if (id == 0x7109871a) {
                    v2ValueOffsetInFile = blockStart + bb.position()
                    v2ValueLen = (pairLen - 4L).toInt()
                    break
                }
                bb.position(bb.position() + (pairLen - 4L).toInt())
            }
            assertTrue("Debe encontrarse el bloque v2 (0x7109871a)", v2ValueOffsetInFile > 0L && v2ValueLen > 64)
            // Voltear 1 bit en el último cuarto del bloque v2 (zona de firma RSA / clave pública)
            val targetPos = v2ValueOffsetInFile + (v2ValueLen - 40L)
            raf.seek(targetPos)
            val orig = raf.readByte()
            raf.seek(targetPos)
            raf.writeByte(orig.toInt() xor 0xFF)
        }
        val sigResult = ApkSignatureInspector.verifyApkSignature(sigTampered, runtimeSdkInt = 28)
        assertTrue(
            "Un APK con firma RSA v2 manipulada DEBE fallar: $sigResult",
            sigResult is ApkSignatureVerificationResult.Invalid
        )

        // 4. Ataque de manipulación del Central Directory del ZIP:
        val cdTampered = tempFolder.newFile("cd-tampered.apk")
        releaseApk.copyTo(cdTampered, overwrite = true)
        RandomAccessFile(cdTampered, "rw").use { raf ->
            raf.seek(cdOffsetFound + 12L)
            val orig = raf.readByte()
            raf.seek(cdOffsetFound + 12L)
            raf.writeByte(orig.toInt() xor 0x01)
        }
        val cdResult = ApkSignatureInspector.verifyApkSignature(cdTampered, runtimeSdkInt = 26)
        assertTrue(
            "Un APK con Central Directory manipulado DEBE fallar en Android 8 (API 26): $cdResult",
            cdResult is ApkSignatureVerificationResult.Invalid
        )
    }

    @Test
    fun `preserves preferences saved games active session tactics and stats across 1_0 to 1_1 upgrade`() {
        val dataDir = tempFolder.newFolder("app_files")
        val prefsFile = File(dataDir, "preferences.json")
        val savedGamesFile = File(dataDir, "saved_games.json")
        val activeSessionFile = File(dataDir, "active_session.json")
        val tacticsFile = File(dataDir, "tactics_progress.json")
        val statsFile = File(dataDir, "training_stats.json")

        // Simular datos creados en v1.0 (incluyendo prefs con campos de repo vacíos de un candidato previo)
        val prefsStoreV10 = FileAppPreferencesStore(prefsFile)
        prefsStoreV10.save(
            AppPreferences(
                themeMode = AppThemeMode.LIGHT,
                boardTheme = BoardThemeId.CLASSIC_WOOD,
                pieceSet = PieceSetId.MERIDA,
                ttsSpeechRate = 1.15f,
                updateRepoOwner = "",
                updateRepoName = ""
            )
        )
        val snapshot = ActiveSessionSnapshot(
            initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            uciMoves = listOf("e2e4", "e7e5"),
            userColor = Color.WHITE,
            personalityId = "atacante"
        )
        FileActiveSessionStore(activeSessionFile).save(snapshot)
        FileSavedGamesStore(savedGamesFile).saveOrUpdate(
            SavedGameRecord(
                id = "g1",
                title = "Partida de prueba v1.0",
                personalityName = "Mateo Vega",
                snapshot = snapshot,
                pgn = "1. e4 e5 *",
                moveCount = 2,
                resultLabel = "En curso",
                updatedAtEpochMs = 1_700_000_000_000L
            )
        )
        FileTacticsProgressStore(tacticsFile).save(
            TacticsProgress(
                solvedPuzzleIds = setOf("p1", "p2"),
                currentStreak = 2,
                bestStreak = 2,
                tacticalRating = 930
            )
        )
        FileUserTrainingStatsStore(statsFile).save(
            UserTrainingStats(
                matches = listOf(
                    CompletedMatchRecord(
                        id = "m1",
                        personalityId = "principiante",
                        personalityName = "Lucas Soto",
                        opponentEstimatedElo = 650,
                        outcome = MatchOutcome.WIN,
                        movesCount = 28,
                        physicalBoardMode = true,
                        durationMs = 180_000L,
                        estimatedPlayerEloAfter = 1012,
                        finishedAtEpochMs = 1_700_000_100_000L
                    )
                ),
                voiceUtterancesTotal = 10,
                voiceUtterancesRecognized = 9,
                physicalBoardTrainingMs = 180_000L
            )
        )

        // Simular lectura posterior tras instalar v1.1 sobre el mismo almacenamiento interno
        val loadedPrefs = FileAppPreferencesStore(prefsFile).load()
        assertEquals(AppThemeMode.LIGHT, loadedPrefs.themeMode)
        assertEquals(BoardThemeId.CLASSIC_WOOD, loadedPrefs.boardTheme)
        assertEquals(PieceSetId.MERIDA, loadedPrefs.pieceSet)
        assertEquals(1.15f, loadedPrefs.ttsSpeechRate, 0.001f)
        // Aunque el archivo v1.0 tuviera repo vacío, el canal oficial se resuelve automáticamente
        assertEquals("GianCL" to "ChessVoice", OfficialUpdateChannel.resolveRepo(loadedPrefs.updateRepoOwner, loadedPrefs.updateRepoName))

        val loadedSession = FileActiveSessionStore(activeSessionFile).load()
        assertEquals(listOf("e2e4", "e7e5"), loadedSession?.uciMoves)

        val loadedGames = FileSavedGamesStore(savedGamesFile).listAll()
        assertEquals(1, loadedGames.size)
        assertEquals("Partida de prueba v1.0", loadedGames.first().title)

        val loadedTactics = FileTacticsProgressStore(tacticsFile).load()
        assertEquals(setOf("p1", "p2"), loadedTactics.solvedPuzzleIds)
        assertEquals(930, loadedTactics.tacticalRating)

        val loadedStats = FileUserTrainingStatsStore(statsFile).load()
        assertEquals(1, loadedStats.totalGames)
        assertEquals(1012, loadedStats.currentEstimatedElo)
        assertEquals(90, loadedStats.voiceAccuracyPercent)
        assertEquals(180_000L, loadedStats.physicalBoardTrainingMs)
    }
}
