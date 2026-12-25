package com.chessvoice.app.core.updater

import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest

object OfficialUpdateChannel {
    const val REPO_OWNER = "GianCL"
    const val REPO_NAME = "ChessVoice"
    const val PACKAGE_NAME = "com.chessvoice.app"
    const val RELEASE_CERT_SHA256 = "4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1"

    val ALLOWED_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "raw.githubusercontent.com"
    )

    fun resolveRepo(configuredOwner: String?, configuredRepo: String?): Pair<String, String> {
        val owner = configuredOwner?.trim().orEmpty().ifBlank { REPO_OWNER }
        val repo = configuredRepo?.trim().orEmpty().ifBlank { REPO_NAME }
        return owner to repo
    }
}

data class ReleaseUpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val expectedSha256: String,
    val releaseNotes: String,
    val publishedAt: String = "",
    val expectedPackageName: String = OfficialUpdateChannel.PACKAGE_NAME,
    val minSdkVersion: Int = 26,
    val expectedApkSizeBytes: Long? = null,
    val expectedSignerCertSha256: String? = null,
    val isPrerelease: Boolean = false
)

sealed interface UpdateValidationResult {
    data object Valid : UpdateValidationResult
    data class Rejected(val reason: String) : UpdateValidationResult
}

/**
 * Validador criptográfico y de versionado para actualizaciones por GitHub Releases.
 * Garantiza HTTPS estricto sobre dominios oficiales de GitHub, compatibilidad minSdk,
 * anti-downgrade, integridad SHA-256, coincidencia de paquete y firma verificada.
 */
object UpdateSecurityValidator {

    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val BODY_SHA256_REGEX = Regex("(?i)sha[-_]?256[:=\\s]+([0-9a-f]{64})")
    private val BODY_VERSION_CODE_REGEX = Regex("(?i)versionCode[:=\\s]+(\\d+)")
    const val AUTO_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    fun shouldRunUpdateCheck(
        nowMs: Long,
        lastCheckMs: Long,
        forceRefresh: Boolean,
        minIntervalMs: Long = AUTO_CHECK_INTERVAL_MS
    ): Boolean = forceRefresh || lastCheckMs <= 0L || (nowMs - lastCheckMs) >= minIntervalMs

    fun extractSha256(assetDigest: String?, body: String, shaFileContent: String? = null): String? {
        val digestHex = assetDigest?.trim()?.removePrefix("sha256:")?.removePrefix("SHA256:")
        if (!digestHex.isNullOrBlank() && SHA256_REGEX.matches(digestHex)) return digestHex.lowercase()
        val fileHex = shaFileContent?.trim()?.split(Regex("\\s+"))?.firstOrNull()
        if (!fileHex.isNullOrBlank() && SHA256_REGEX.matches(fileHex)) return fileHex.lowercase()
        return BODY_SHA256_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase()
    }

    fun extractVersionCode(body: String, title: String = ""): Int? =
        BODY_VERSION_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: BODY_VERSION_CODE_REGEX.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()

    fun isHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 10
    }

    fun isAllowedGitHubHttpsUrl(url: String): Boolean {
        if (!isHttpsUrl(url)) return false
        val host = runCatching { URI(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        return host in OfficialUpdateChannel.ALLOWED_HOSTS ||
            host.endsWith(".githubusercontent.com")
    }

    fun compareVersionNames(a: String, b: String): Int {
        val baseA = a.trim().removePrefix("v").substringBefore('-').substringBefore('+')
        val baseB = b.trim().removePrefix("v").substringBefore('-').substringBefore('+')
        val partsA = baseA.split('.').map { it.toIntOrNull() ?: 0 }
        val partsB = baseB.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun validateReleaseCandidate(
        currentVersionCode: Int,
        currentVersionName: String,
        candidate: ReleaseUpdateInfo,
        expectedPackageName: String = OfficialUpdateChannel.PACKAGE_NAME,
        deviceSdkInt: Int = 26
    ): UpdateValidationResult {
        if (!isHttpsUrl(candidate.downloadUrl)) {
            return UpdateValidationResult.Rejected("La URL de descarga debe utilizar HTTPS.")
        }
        if (!isAllowedGitHubHttpsUrl(candidate.downloadUrl)) {
            return UpdateValidationResult.Rejected(
                "URL de descarga rechazada: solo se permiten dominios oficiales HTTPS de GitHub."
            )
        }
        if (candidate.expectedPackageName != expectedPackageName) {
            return UpdateValidationResult.Rejected(
                "El manifiesto declara un paquete incompatible (${candidate.expectedPackageName})."
            )
        }
        if (candidate.minSdkVersion > deviceSdkInt) {
            return UpdateValidationResult.Rejected(
                "La versión ${candidate.versionName} requiere Android API ${candidate.minSdkVersion} o superior."
            )
        }
        if (!SHA256_REGEX.matches(candidate.expectedSha256.trim())) {
            return UpdateValidationResult.Rejected("El release no incluye un hash SHA-256 válido.")
        }
        val expectedSigner = candidate.expectedSignerCertSha256?.trim()
        if (!expectedSigner.isNullOrEmpty() && !SHA256_REGEX.matches(expectedSigner)) {
            return UpdateValidationResult.Rejected("El manifiesto declara una huella de certificado inválida.")
        }
        if (candidate.versionCode <= currentVersionCode) {
            return UpdateValidationResult.Rejected(
                "Protección anti-downgrade: la versión remota (código ${candidate.versionCode}) no es superior a la instalada ($currentVersionCode)."
            )
        }
        if (compareVersionNames(candidate.versionName, currentVersionName) < 0) {
            return UpdateValidationResult.Rejected(
                "Protección anti-downgrade: la versión remota (${candidate.versionName}) es inferior a la actual ($currentVersionName)."
            )
        }
        return UpdateValidationResult.Valid
    }

    fun computeSha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(actualHex: String, expectedHex: String): Boolean {
        val cleanExpected = expectedHex.trim().lowercase()
        val cleanActual = actualHex.trim().lowercase()
        return SHA256_REGEX.matches(cleanExpected) && cleanActual == cleanExpected
    }

    fun validateDownloadedApkMetadata(
        expectedPackageName: String,
        currentVersionCode: Int,
        installedCertSha256: Set<String>,
        apkPackageName: String?,
        apkVersionCode: Long,
        apkCertSha256: Set<String>,
        expectedManifestVersionCode: Int? = null,
        expectedManifestCertSha256: String? = null
    ): UpdateValidationResult {
        if (apkPackageName != expectedPackageName) {
            return UpdateValidationResult.Rejected(
                "Paquete incompatible: se esperaba $expectedPackageName y se obtuvo $apkPackageName."
            )
        }
        if (apkVersionCode <= currentVersionCode.toLong()) {
            return UpdateValidationResult.Rejected(
                "Instalación bloqueada: versión del APK ($apkVersionCode) inferior o igual a la instalada ($currentVersionCode)."
            )
        }
        if (expectedManifestVersionCode != null && apkVersionCode != expectedManifestVersionCode.toLong()) {
            return UpdateValidationResult.Rejected(
                "Inconsistencia de versión: el manifiesto anunció código $expectedManifestVersionCode, pero el APK tiene $apkVersionCode."
            )
        }
        if (installedCertSha256.isEmpty() || apkCertSha256.isEmpty()) {
            return UpdateValidationResult.Rejected("No fue posible verificar criptográficamente los certificados de firma del APK.")
        }
        val normalizedInstalled = installedCertSha256.map { it.lowercase() }.toSet()
        val normalizedApk = apkCertSha256.map { it.lowercase() }.toSet()
        if (normalizedInstalled != normalizedApk) {
            return UpdateValidationResult.Rejected(
                "Firma digital incompatible: el certificado del APK descargado no coincide con la instalación actual."
            )
        }
        val manifestCert = expectedManifestCertSha256?.trim()?.lowercase()
        if (!manifestCert.isNullOrEmpty() && manifestCert !in normalizedApk) {
            return UpdateValidationResult.Rejected(
                "El certificado criptográfico del APK no coincide con la huella anunciada en el manifiesto."
            )
        }
        return UpdateValidationResult.Valid
    }
}
