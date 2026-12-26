package com.chessvoice.app.core.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.chessvoice.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

sealed interface UpdateCheckResult {
    data object NotConfigured : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface UpdateInstallResult {
    data class ReadyToInstall(val apkFile: File, val verifiedScheme: String = "") : UpdateInstallResult
    data object NeedsUnknownSourcesPermission : UpdateInstallResult
    data class Failed(val message: String) : UpdateInstallResult
}

@Serializable
private data class GitHubReleaseResponse(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val published_at: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList()
)

@Serializable
private data class GitHubAsset(
    val name: String = "",
    val size: Long = 0L,
    val digest: String? = null,
    val browser_download_url: String = ""
)

@Serializable
private data class UpdateManifestJson(
    val versionName: String,
    val versionCode: Int,
    val packageName: String = OfficialUpdateChannel.PACKAGE_NAME,
    val minSdkVersion: Int = 26,
    val apkSha256: String,
    val apkSizeBytes: Long? = null,
    val signerCertSha256: String? = null,
    val apkAssetName: String? = null,
    val notes: String = ""
)

/**
 * Cliente de actualizaciones online sobre GitHub Releases público (`GianCL/ChessVoice`).
 * - Reconoce automáticamente el repositorio oficial sin configuración manual en cada celular.
 * - Comprobación manual y automática.
 * - Descarga HTTPS estricta con validación de redirecciones exclusivamente en dominios GitHub.
 * - Verificación SHA-256 + verificación criptográfica REAL de firma APK v2/v3 (RSA/ECDSA +
 *   certificado X.509 + resumen por bloques de 1 MiB de todo el archivo) + paquete + anti-downgrade.
 * - Compatible desde Android 8 (API 26) y Android 9 (API 28) en adelante, preservando partidas,
 *   preferencias, tácticas y estadísticas reales.
 */
class GitHubReleaseUpdater(
    context: Context
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdates(
        repoOwner: String = OfficialUpdateChannel.REPO_OWNER,
        repoName: String = OfficialUpdateChannel.REPO_NAME,
        includePrereleases: Boolean = false,
        forceRefresh: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val (owner, repo) = OfficialUpdateChannel.resolveRepo(repoOwner, repoName)
        if (owner.isBlank() || repo.isBlank()) {
            return@withContext UpdateCheckResult.NotConfigured
        }

        val apiUrl = if (includePrereleases) {
            "https://api.github.com/repos/$owner/$repo/releases?per_page=10"
        } else {
            "https://api.github.com/repos/$owner/$repo/releases/latest"
        }
        runCatching {
            val rawJson = fetchHttpsText(apiUrl, bypassCache = forceRefresh)
            val candidates = if (includePrereleases) {
                json.decodeFromString<List<GitHubReleaseResponse>>(rawJson)
                    .filter { !it.draft && it.assets.any { a -> a.name.endsWith(".apk", ignoreCase = true) } }
            } else {
                listOf(json.decodeFromString<GitHubReleaseResponse>(rawJson))
                    .filter { !it.draft && !it.prerelease }
            }
            if (candidates.isEmpty()) {
                return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }

            var bestValid: ReleaseUpdateInfo? = null
            var lastError: String? = null
            for (release in candidates) {
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: continue
                val manifestAsset = release.assets.firstOrNull {
                    it.name.equals("update-manifest.json", ignoreCase = true)
                }
                val parsedInfo = if (
                    manifestAsset != null &&
                    UpdateSecurityValidator.isAllowedGitHubHttpsUrl(manifestAsset.browser_download_url)
                ) {
                    val manifestRaw = fetchHttpsText(manifestAsset.browser_download_url, bypassCache = forceRefresh)
                    val manifest = json.decodeFromString<UpdateManifestJson>(manifestRaw)
                    val matchedApk = manifest.apkAssetName?.let { name ->
                        release.assets.firstOrNull { it.name == name }
                    } ?: apkAsset
                    ReleaseUpdateInfo(
                        versionName = manifest.versionName,
                        versionCode = manifest.versionCode,
                        downloadUrl = matchedApk.browser_download_url,
                        expectedSha256 = manifest.apkSha256,
                        releaseNotes = manifest.notes.ifBlank { release.body },
                        publishedAt = release.published_at,
                        expectedPackageName = manifest.packageName,
                        minSdkVersion = manifest.minSdkVersion,
                        expectedApkSizeBytes = manifest.apkSizeBytes ?: matchedApk.size.takeIf { it > 0L },
                        expectedSignerCertSha256 = manifest.signerCertSha256,
                        isPrerelease = release.prerelease
                    )
                } else {
                    val shaAsset = release.assets.firstOrNull {
                        it.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                            it.name.endsWith(".sha256", ignoreCase = true)
                    }
                    val shaFileText = if (
                        shaAsset != null &&
                        UpdateSecurityValidator.isAllowedGitHubHttpsUrl(shaAsset.browser_download_url)
                    ) {
                        runCatching { fetchHttpsText(shaAsset.browser_download_url, bypassCache = forceRefresh) }.getOrNull()
                    } else null
                    val sha = UpdateSecurityValidator.extractSha256(apkAsset.digest, release.body, shaFileText)
                    val code = UpdateSecurityValidator.extractVersionCode(release.body, release.name)
                    if (sha == null) {
                        lastError = "El release ${release.tag_name} no publica un SHA-256 verificable."
                        continue
                    }
                    if (code == null) {
                        lastError = "El release ${release.tag_name} no publica versionCode verificable."
                        continue
                    }
                    ReleaseUpdateInfo(
                        versionName = release.tag_name.removePrefix("v"),
                        versionCode = code,
                        downloadUrl = apkAsset.browser_download_url,
                        expectedSha256 = sha,
                        releaseNotes = release.body,
                        publishedAt = release.published_at,
                        expectedApkSizeBytes = apkAsset.size.takeIf { it > 0L },
                        isPrerelease = release.prerelease
                    )
                }

                if (parsedInfo.versionCode <= BuildConfig.VERSION_CODE) {
                    continue
                }
                when (val valid = UpdateSecurityValidator.validateReleaseCandidate(
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    candidate = parsedInfo,
                    expectedPackageName = appContext.packageName,
                    deviceSdkInt = Build.VERSION.SDK_INT
                )) {
                    is UpdateValidationResult.Valid -> {
                        if (bestValid == null || parsedInfo.versionCode > bestValid.versionCode) {
                            bestValid = parsedInfo
                        }
                    }
                    is UpdateValidationResult.Rejected -> {
                        lastError = valid.reason
                    }
                }
            }

            if (bestValid != null) {
                UpdateCheckResult.UpdateAvailable(bestValid)
            } else if (!includePrereleases && lastError != null) {
                UpdateCheckResult.Error(lastError)
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        }.getOrElse { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("HTTP 404")) {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            } else {
                UpdateCheckResult.Error("No se pudo comprobar actualizaciones: ${msg.ifBlank { "error de red" }}")
            }
        }
    }

    suspend fun downloadAndVerifyApk(
        info: ReleaseUpdateInfo,
        onProgress: (Float) -> Unit = {}
    ): UpdateInstallResult = withContext(Dispatchers.IO) {
        when (val preCheck = UpdateSecurityValidator.validateReleaseCandidate(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            candidate = info,
            expectedPackageName = appContext.packageName,
            deviceSdkInt = Build.VERSION.SDK_INT
        )) {
            is UpdateValidationResult.Rejected -> return@withContext UpdateInstallResult.Failed(preCheck.reason)
            UpdateValidationResult.Valid -> Unit
        }

        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val targetApk = File(updatesDir, "ChessVoice-${info.versionName}.apk")
        val tempApk = File(updatesDir, "ChessVoice-${info.versionName}.apk.part")

        try {
            // Si el APK ya estaba descargado (p. ej. tras otorgar permiso de orígenes desconocidos),
            // volver a verificarlo criptográficamente en lugar de redescargar ~122 MB innecesariamente.
            if (targetApk.exists() && targetApk.isFile) {
                val cachedCheck = verifyLocalApkIntegrityAndSignature(targetApk, info)
                if (cachedCheck is LocalApkVerifyOutcome.Valid) {
                    onProgress(1f)
                    if (!appContext.packageManager.canRequestPackageInstalls()) {
                        return@withContext UpdateInstallResult.NeedsUnknownSourcesPermission
                    }
                    return@withContext UpdateInstallResult.ReadyToInstall(targetApk, cachedCheck.scheme)
                } else {
                    targetApk.delete()
                }
            }

            // Descarga HTTPS con validación estricta de cada redirección (solo hosts GitHub HTTPS)
            val conn = openVerifiedHttpsConnection(info.downloadUrl, acceptHeader = "application/octet-stream")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext UpdateInstallResult.Failed("Error HTTPS $code al descargar el APK.")
                }

                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: (info.expectedApkSizeBytes ?: -1L)
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tempApk).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            when (val verify = verifyLocalApkIntegrityAndSignature(tempApk, info)) {
                is LocalApkVerifyOutcome.Rejected -> {
                    tempApk.delete()
                    return@withContext UpdateInstallResult.Failed(verify.reason)
                }
                is LocalApkVerifyOutcome.Valid -> {
                    if (targetApk.exists()) targetApk.delete()
                    if (!tempApk.renameTo(targetApk)) {
                        tempApk.copyTo(targetApk, overwrite = true)
                        tempApk.delete()
                    }
                    if (!appContext.packageManager.canRequestPackageInstalls()) {
                        return@withContext UpdateInstallResult.NeedsUnknownSourcesPermission
                    }
                    UpdateInstallResult.ReadyToInstall(targetApk, verify.scheme)
                }
            }
        } catch (t: Throwable) {
            tempApk.delete()
            UpdateInstallResult.Failed("Error al verificar la actualización: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private sealed interface LocalApkVerifyOutcome {
        data class Valid(val scheme: String) : LocalApkVerifyOutcome
        data class Rejected(val reason: String) : LocalApkVerifyOutcome
    }

    /**
     * Ejecuta TODA la cadena de validación de seguridad sobre un APK local antes de invocar
     * el instalador del sistema:
     * 1. Tamaño esperado (si se declara en el manifiesto).
     * 2. Integridad SHA-256 exacta del archivo completo.
     * 3. Verificación criptográfica REAL de la firma APK v2/v3 (RSA/ECDSA + X.509 + resumen 1 MiB).
     * 4. Validación de `packageName`, `versionCode` (anti-downgrade + coherencia con manifiesto) y
     *    coincidencia exacta con el certificado de la app instalada (y con PackageManager cuando
     *    este devuelve certificados no nulos).
     */
    private fun verifyLocalApkIntegrityAndSignature(
        apkFile: File,
        info: ReleaseUpdateInfo
    ): LocalApkVerifyOutcome {
        val expectedSize = info.expectedApkSizeBytes
        if (expectedSize != null && expectedSize > 0L && apkFile.length() != expectedSize) {
            return LocalApkVerifyOutcome.Rejected(
                "Tamaño del archivo inesperado (${apkFile.length()} vs $expectedSize bytes)."
            )
        }

        val actualSha = UpdateSecurityValidator.computeSha256Hex(apkFile)
        if (!UpdateSecurityValidator.verifySha256(actualSha, info.expectedSha256)) {
            return LocalApkVerifyOutcome.Rejected(
                "Verificación SHA-256 fallida. El archivo descargado fue descartado."
            )
        }

        // Verificación criptográfica completa (firma digital + X.509 + resumen de contenido 1 MiB)
        val cryptoVerification = ApkSignatureInspector.verifyApkSignature(apkFile, Build.VERSION.SDK_INT)
        val verifiedCrypto = when (cryptoVerification) {
            is ApkSignatureVerificationResult.Invalid -> {
                return LocalApkVerifyOutcome.Rejected(
                    "Firma criptográfica rechazada: ${cryptoVerification.reason}"
                )
            }
            is ApkSignatureVerificationResult.Verified -> cryptoVerification
        }

        // Leer metadatos de paquete (packageName y versionCode) mediante PackageManager
        val apkInfo = readArchivePackageInfo(apkFile)
            ?: return LocalApkVerifyOutcome.Rejected("El archivo descargado no es un APK Android válido.")

        val installedCerts = readInstalledCertSha256()
        val pmApkCerts = extractCertDigests(apkInfo)
        val cryptoCerts = verifiedCrypto.signerCertSha256

        // Si PackageManager también devolvió certificados (Android 10+), exigir coincidencia exacta
        // con los verificados criptográficamente (en Android 8/9 pmApkCerts puede venir vacío en v2-only).
        if (pmApkCerts.isNotEmpty() &&
            pmApkCerts.map { it.lowercase() }.toSet() != cryptoCerts.map { it.lowercase() }.toSet()
        ) {
            return LocalApkVerifyOutcome.Rejected(
                "Inconsistencia crítica entre los certificados de PackageManager y la firma criptográfica del APK."
            )
        }

        val apkVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            apkInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            apkInfo.versionCode.toLong()
        }

        return when (val metaValidation = UpdateSecurityValidator.validateDownloadedApkMetadata(
            expectedPackageName = appContext.packageName,
            currentVersionCode = BuildConfig.VERSION_CODE,
            installedCertSha256 = installedCerts,
            apkPackageName = apkInfo.packageName,
            apkVersionCode = apkVersionCode,
            apkCertSha256 = cryptoCerts,
            expectedManifestVersionCode = info.versionCode,
            expectedManifestCertSha256 = info.expectedSignerCertSha256
        )) {
            is UpdateValidationResult.Rejected -> LocalApkVerifyOutcome.Rejected(metaValidation.reason)
            UpdateValidationResult.Valid -> LocalApkVerifyOutcome.Valid(verifiedCrypto.scheme)
        }
    }

    fun launchApkInstaller(apkFile: File): Boolean = runCatching {
        val uri: Uri = FileProvider.getUriForFile(
            appContext,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    }.getOrDefault(false)

    fun buildUnknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${appContext.packageName}".toUri()
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun fetchHttpsText(urlString: String, bypassCache: Boolean = false): String {
        val conn = openVerifiedHttpsConnection(urlString, acceptHeader = "application/vnd.github+json", bypassCache = bypassCache)
        return try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openVerifiedHttpsConnection(
        initialUrl: String,
        acceptHeader: String,
        maxRedirects: Int = 5,
        bypassCache: Boolean = false
    ): HttpsURLConnection {
        var currentUrl = initialUrl.trim()
        repeat(maxRedirects + 1) {
            require(UpdateSecurityValidator.isAllowedGitHubHttpsUrl(currentUrl)) {
                "URL no permitida o no HTTPS: $currentUrl"
            }
            val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                ?: throw SecurityException("Solo se permiten conexiones HTTPS.")
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (bypassCache) {
                conn.useCaches = false
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.setRequestProperty("Pragma", "no-cache")
            }
            conn.setRequestProperty("Accept", acceptHeader)
            conn.setRequestProperty("User-Agent", "ChessVoice/${BuildConfig.VERSION_NAME}")

            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirección HTTPS sin cabecera Location.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Demasiadas redirecciones HTTPS al conectar con GitHub.")
    }

    private fun readInstalledCertSha256(): Set<String> {
        val pm = appContext.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong() or PackageManager.GET_SIGNATURES.toLong()
            pm.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(flags))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(
                appContext.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
        }
        val fromPm = extractCertDigests(pkgInfo)
        if (fromPm.isNotEmpty()) return fromPm
        val sourceApk = appContext.applicationInfo.sourceDir?.let { File(it) }
        return if (sourceApk != null) {
            ApkSignatureInspector.extractSignerCertSha256(sourceApk)
        } else {
            emptySet()
        }
    }

    private fun readArchivePackageInfo(apkFile: File): PackageInfo? {
        val pm = appContext.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong() or PackageManager.GET_SIGNATURES.toLong()
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Android 9 (API 28) bug: GET_SIGNING_CERTIFICATES solo puede devolver signingInfo == null;
            // combinar con GET_SIGNATURES y respaldo criptográfico directo del bloque APK v2/v3.
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        }
        // Fallback en Android 8/9 si las banderas de firma hicieran que getPackageArchiveInfo devuelva null:
        // leer únicamente los metadatos de paquete (la firma ya fue verificada criptográficamente arriba).
        return info ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }
    }

    private fun extractCertDigests(info: PackageInfo): Set<String> {
        val collected = ArrayList<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                val sigs = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.apkContentsSigners ?: signingInfo.signingCertificateHistory
                }
                sigs?.forEach { collected.add(it.toByteArray()) }
            }
        }
        if (collected.isEmpty()) {
            @Suppress("DEPRECATION")
            info.signatures?.forEach { collected.add(it.toByteArray()) }
        }
        if (collected.isEmpty()) return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return collected.map { bytes ->
            md.reset()
            md.digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
