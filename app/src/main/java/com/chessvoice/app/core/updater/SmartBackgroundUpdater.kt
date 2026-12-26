package com.chessvoice.app.core.updater

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.chessvoice.app.BuildConfig
import com.chessvoice.app.core.tactics.DinoLeaderboardClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

@Serializable
data class AppVersionPolicy(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Int = 0,
    val forceUpdate: Boolean = false,
    val updateUrl: String = "",
    val message: String = ""
)

enum class SmartUpdatePhase {
    IDLE,
    CHECKING,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR
}

enum class VersionPolicyDecision {
    UP_TO_DATE,
    OPTIONAL_UPDATE,
    FORCE_UPDATE,
    OFFLINE_ALLOWED
}

data class SmartUpdateState(
    val phase: SmartUpdatePhase = SmartUpdatePhase.IDLE,
    val policy: AppVersionPolicy? = null,
    val decision: VersionPolicyDecision = VersionPolicyDecision.OFFLINE_ALLOWED,
    val releaseInfo: ReleaseUpdateInfo? = null,
    val readyApkFile: File? = null,
    val progress: Float = 0f,
    val needsUnknownSourcesPermission: Boolean = false,
    val errorMessage: String = ""
) {
    val isForceUpdateRequired: Boolean
        get() = decision == VersionPolicyDecision.FORCE_UPDATE

    val isReadyToInstall: Boolean
        get() = phase == SmartUpdatePhase.READY_TO_INSTALL &&
            (readyApkFile != null || needsUnknownSourcesPermission) &&
            releaseInfo != null
}

/**
 * Lógica pura del actualizador inteligente (`AUT-79`):
 * - Política de versión mínima / actualización obligatoria con degradación segura offline.
 * - Validación de transiciones de estado (`IDLE` → `CHECKING` → `DOWNLOADING` → `READY_TO_INSTALL` / `ERROR`).
 */
object SmartUpdatePolicy {

    const val FALLBACK_RELEASES_URL = "https://github.com/GianCL/ChessVoice/releases/latest"

    fun evaluatePolicy(
        currentVersionCode: Int,
        policy: AppVersionPolicy?
    ): VersionPolicyDecision {
        if (policy == null) return VersionPolicyDecision.OFFLINE_ALLOWED
        if (policy.forceUpdate && currentVersionCode < policy.minSupportedVersionCode) {
            return VersionPolicyDecision.FORCE_UPDATE
        }
        if (currentVersionCode < policy.latestVersionCode) {
            return VersionPolicyDecision.OPTIONAL_UPDATE
        }
        return VersionPolicyDecision.UP_TO_DATE
    }

    fun canTransition(from: SmartUpdatePhase, to: SmartUpdatePhase): Boolean = when (from) {
        SmartUpdatePhase.IDLE -> to == SmartUpdatePhase.CHECKING || to == SmartUpdatePhase.IDLE
        SmartUpdatePhase.CHECKING -> to == SmartUpdatePhase.DOWNLOADING ||
            to == SmartUpdatePhase.READY_TO_INSTALL ||
            to == SmartUpdatePhase.IDLE ||
            to == SmartUpdatePhase.ERROR
        SmartUpdatePhase.DOWNLOADING -> to == SmartUpdatePhase.READY_TO_INSTALL ||
            to == SmartUpdatePhase.ERROR ||
            to == SmartUpdatePhase.IDLE
        SmartUpdatePhase.READY_TO_INSTALL -> to == SmartUpdatePhase.IDLE ||
            to == SmartUpdatePhase.CHECKING ||
            to == SmartUpdatePhase.READY_TO_INSTALL
        SmartUpdatePhase.ERROR -> to == SmartUpdatePhase.CHECKING ||
            to == SmartUpdatePhase.IDLE
    }

    fun formatReadyBannerText(versionName: String): String {
        val clean = versionName.trim().removePrefix("v").ifBlank { "nueva" }
        return "Actualización lista (v$clean) — Toca para instalar"
    }

    fun sanitizePolicyUrl(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        return if (UpdateSecurityValidator.isAllowedGitHubHttpsUrl(clean)) {
            clean
        } else {
            FALLBACK_RELEASES_URL
        }
    }
}

/**
 * Descargador silencioso en segundo plano (`AUT-79`):
 * - Reutiliza `GitHubReleaseUpdater` y `UpdateSecurityValidator` (HTTPS dominios GitHub,
 *   SHA-256 completo, firma oficial `CN=Chess Voice` y anti-downgrade).
 * - Descarga en `cacheDir/updates/` sin interrumpir partidas.
 * - Degrada limpiamente offline (nunca bloquea ni cierra la app).
 */
class SmartBackgroundUpdater(
    context: Context,
    private val workerBaseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL
) {
    private val appContext = context.applicationContext
    private val releaseUpdater = GitHubReleaseUpdater(appContext)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(SmartUpdateState())
    val state: StateFlow<SmartUpdateState> = _state.asStateFlow()

    @Volatile
    private var inFlight: Boolean = false

    suspend fun checkAndDownloadSilently() {
        if (inFlight) return
        if (_state.value.phase == SmartUpdatePhase.READY_TO_INSTALL) return
        inFlight = true
        try {
            _state.value = _state.value.copy(
                phase = SmartUpdatePhase.CHECKING,
                errorMessage = ""
            )

            // 1. Consultar política de versión mínima al Worker (offline-safe)
            val policy = fetchVersionPolicy()
            val decision = SmartUpdatePolicy.evaluatePolicy(BuildConfig.VERSION_CODE, policy)
            _state.value = _state.value.copy(policy = policy, decision = decision)

            // 2. Comprobar release en GitHub y descargar + verificar en segundo plano si hay actualización
            when (val check = releaseUpdater.checkForUpdates(includePrereleases = false, forceRefresh = false)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val info = check.info
                    _state.value = _state.value.copy(
                        phase = SmartUpdatePhase.DOWNLOADING,
                        releaseInfo = info,
                        progress = 0f,
                        decision = if (decision == VersionPolicyDecision.FORCE_UPDATE) {
                            VersionPolicyDecision.FORCE_UPDATE
                        } else {
                            VersionPolicyDecision.OPTIONAL_UPDATE
                        }
                    )
                    when (val dl = releaseUpdater.downloadAndVerifyApk(info) { p ->
                        _state.value = _state.value.copy(progress = p)
                    }) {
                        is UpdateInstallResult.ReadyToInstall -> {
                            _state.value = _state.value.copy(
                                phase = SmartUpdatePhase.READY_TO_INSTALL,
                                readyApkFile = dl.apkFile,
                                progress = 1f,
                                needsUnknownSourcesPermission = false,
                                errorMessage = ""
                            )
                        }
                        UpdateInstallResult.NeedsUnknownSourcesPermission -> {
                            _state.value = _state.value.copy(
                                phase = SmartUpdatePhase.READY_TO_INSTALL,
                                readyApkFile = null,
                                progress = 1f,
                                needsUnknownSourcesPermission = true,
                                errorMessage = ""
                            )
                        }
                        is UpdateInstallResult.Failed -> {
                            _state.value = _state.value.copy(
                                phase = SmartUpdatePhase.ERROR,
                                errorMessage = dl.message
                            )
                        }
                    }
                }
                is UpdateCheckResult.UpToDate,
                UpdateCheckResult.NotConfigured -> {
                    _state.value = _state.value.copy(phase = SmartUpdatePhase.IDLE)
                }
                is UpdateCheckResult.Error -> {
                    _state.value = _state.value.copy(
                        phase = SmartUpdatePhase.ERROR,
                        errorMessage = check.message
                    )
                }
            }
        } catch (_: Throwable) {
            _state.value = _state.value.copy(
                phase = SmartUpdatePhase.IDLE,
                decision = if (_state.value.decision == VersionPolicyDecision.FORCE_UPDATE) {
                    VersionPolicyDecision.FORCE_UPDATE
                } else {
                    VersionPolicyDecision.OFFLINE_ALLOWED
                }
            )
        } finally {
            inFlight = false
        }
    }

    private suspend fun fetchVersionPolicy(): AppVersionPolicy? = withContext(Dispatchers.IO) {
        if (workerBaseUrl.isBlank()) return@withContext null
        runCatching {
            val endpoint = "${workerBaseUrl.trimEnd('/')}/api/app/version-policy"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                json.decodeFromString<AppVersionPolicy>(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun installReadyUpdate(): Boolean {
        val current = _state.value
        val apkFile = current.readyApkFile
        if (apkFile != null && apkFile.exists()) {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                return runCatching {
                    appContext.startActivity(releaseUpdater.buildUnknownSourcesSettingsIntent())
                    true
                }.getOrDefault(false)
            }
            return releaseUpdater.launchApkInstaller(apkFile)
        }
        if (current.needsUnknownSourcesPermission) {
            return runCatching {
                appContext.startActivity(releaseUpdater.buildUnknownSourcesSettingsIntent())
                true
            }.getOrDefault(false)
        }
        return openFallbackUpdateUrl(current.policy?.updateUrl)
    }

    fun openFallbackUpdateUrl(rawUrl: String?): Boolean = runCatching {
        val safeUrl = SmartUpdatePolicy.sanitizePolicyUrl(rawUrl)
        val intent = Intent(Intent.ACTION_VIEW, safeUrl.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    }.getOrDefault(false)
}
