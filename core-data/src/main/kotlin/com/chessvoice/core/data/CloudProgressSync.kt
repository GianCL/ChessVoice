package com.chessvoice.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Snapshot mínimo y no sensible del perfil de jugador para sincronización en la nube (AUT-CHESSVOICE-27).
 * No incluye correo electrónico, nombre completo ni `idToken`.
 */
@Serializable
data class CloudProfileSnapshot(
    val playerId: String = "",
    val displayName: String = "Jugador",
    val category: String = "Libre",
    val academy: String = PlayerProfileState.DEFAULT_ACADEMY,
    val countryCode: String = "PE",
    val city: String = "Lima",
    val selectedBoardThemeId: String = "",
    val themeMode: String = AppThemeMode.DARK.name,
    val selectedAppThemeId: String = "",
    val pieceSet: String = PieceSetId.CBURNETT.name
) {
    /**
     * AUT-CHESSVOICE-29: indica si el perfil recuperado de D1 ya contiene los datos mínimos
     * para omitir el formulario de onboarding y entrar directo al Inicio.
     */
    fun isProfileComplete(): Boolean {
        val cleanName = displayName.trim()
        return cleanName.isNotEmpty() &&
            !cleanName.equals("Jugador", ignoreCase = true) &&
            category.isNotBlank() &&
            countryCode.trim().length == 2 &&
            city.trim().length >= 2
    }
}

enum class GoogleSignInSyncOutcome {
    SKIP_FORM_TO_HOME,
    SHOW_FORM_NEW_USER
}

@Serializable
data class CloudDinoRecordsSnapshot(
    val bestByTask: Map<String, DinoTaskRecord> = emptyMap(),
    val lastSubmitResultByTask: Map<String, DinoScoreSubmitResult> = emptyMap()
)

@Serializable
data class CloudProgressSnapshot(
    val playerId: String,
    val profile: CloudProfileSnapshot = CloudProfileSnapshot(),
    val academy: AcademyProgressState = AcademyProgressState(),
    val coach: CoachProgressState = CoachProgressState(),
    val dinoRecords: CloudDinoRecordsSnapshot = CloudDinoRecordsSnapshot(),
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class CloudSyncStatus(
    val isSignedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncSucceeded: Boolean = false,
    val lastSyncMessage: String = "Inicia sesión con Google para sincronizar tu progreso."
)

sealed interface CloudPullResult {
    data class Found(val snapshot: CloudProgressSnapshot) : CloudPullResult
    data object Empty : CloudPullResult
    data object Unauthorized : CloudPullResult
    data class OfflineOrError(val reason: String) : CloudPullResult
}

sealed interface CloudPushResult {
    data class Updated(val updatedAtEpochMs: Long, val canonicalPlayerId: String) : CloudPushResult
    data class CloudNewer(val serverUpdatedAtEpochMs: Long, val canonicalPlayerId: String) : CloudPushResult
    data object Unauthorized : CloudPushResult
    data class OfflineOrError(val reason: String) : CloudPushResult
}

interface CloudSyncTransport {
    suspend fun pull(idToken: String): CloudPullResult
    suspend fun push(idToken: String, snapshot: CloudProgressSnapshot): CloudPushResult
}

data class LocalProgressBundle(
    val profile: PlayerProfileState,
    val preferences: AppPreferences,
    val academy: AcademyProgressState,
    val coach: CoachProgressState,
    val dino: DinoTacticsProgressState,
    val updatedAtEpochMs: Long
)

data class MergedProgressResult(
    val bundle: LocalProgressBundle,
    val changedLocally: Boolean,
    val needsPushBack: Boolean
)

/**
 * Funciones puras de fusión conservadora **offline-first** (AUT-CHESSVOICE-27):
 * jamás borran lecciones, evaluaciones, récords ni premios ganados en otro dispositivo.
 */
object CloudProgressMerger {

    fun buildSnapshot(local: LocalProgressBundle): CloudProgressSnapshot {
        val canonicalPlayerId = local.profile.playerId.ifBlank { local.dino.playerId }
        val profileSnap = CloudProfileSnapshot(
            playerId = canonicalPlayerId,
            displayName = local.profile.displayName,
            category = local.profile.category,
            academy = local.profile.academy,
            countryCode = DinoRankingComparator.normalizeCountryCode(local.profile.countryCode),
            city = DinoRankingComparator.cleanCityDisplay(local.profile.city),
            selectedBoardThemeId = local.preferences.resolvedBoardTheme().id,
            themeMode = local.preferences.themeMode.name,
            selectedAppThemeId = local.preferences.selectedAppThemeId,
            pieceSet = local.preferences.pieceSet.name
        )
        return CloudProgressSnapshot(
            playerId = canonicalPlayerId,
            profile = profileSnap,
            academy = local.academy,
            coach = local.coach,
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = local.dino.bestByTask,
                lastSubmitResultByTask = local.dino.lastSubmitResultByTask
            ),
            updatedAtEpochMs = local.updatedAtEpochMs
        )
    }

    fun mergeAcademy(
        local: AcademyProgressState,
        remote: AcademyProgressState
    ): AcademyProgressState {
        val lessons = local.completedLessonIds + remote.completedLessonIds
        val quizzes = local.passedQuizModuleIds + remote.passedQuizModuleIds
        val badges = local.unlockedBadges + remote.unlockedBadges
        val latestDay = maxOf(local.lastLessonEpochDay, remote.lastLessonEpochDay)
        val mergedStreak = when {
            local.lastLessonEpochDay == remote.lastLessonEpochDay -> maxOf(local.streakDays, remote.streakDays)
            local.lastLessonEpochDay > remote.lastLessonEpochDay -> local.streakDays
            else -> remote.streakDays
        }
        return AcademyProgressState(
            schemaVersion = maxOf(local.schemaVersion, remote.schemaVersion),
            completedLessonIds = lessons,
            passedQuizModuleIds = quizzes,
            streakDays = mergedStreak,
            lastLessonEpochDay = latestDay,
            unlockedBadges = badges
        )
    }

    fun mergeCoach(
        local: CoachProgressState,
        remote: CoachProgressState
    ): CoachProgressState {
        val base = when {
            remote.totalReviewedGames > local.totalReviewedGames -> remote
            local.totalReviewedGames > remote.totalReviewedGames -> local
            remote.lastReviewedAtEpochMs > local.lastReviewedAtEpochMs -> remote
            else -> local
        }
        val mergedIds = (local.reviewedGameIds + remote.reviewedGameIds).distinct().takeLast(200)
        return base.copy(reviewedGameIds = mergedIds)
    }

    fun mergeDinoBest(
        local: Map<String, DinoTaskRecord>,
        remote: Map<String, DinoTaskRecord>
    ): Map<String, DinoTaskRecord> {
        val keys = local.keys + remote.keys
        val merged = LinkedHashMap<String, DinoTaskRecord>(keys.size)
        for (taskId in keys) {
            val l = local[taskId]
            val r = remote[taskId]
            merged[taskId] = when {
                l == null -> r!!
                r == null -> l
                DinoRankingComparator.isBetter(r, l) -> r
                else -> l
            }
        }
        return merged
    }

    fun mergeDinoSubmitResults(
        local: Map<String, DinoScoreSubmitResult>,
        remote: Map<String, DinoScoreSubmitResult>
    ): Map<String, DinoScoreSubmitResult> {
        val keys = local.keys + remote.keys
        val merged = LinkedHashMap<String, DinoScoreSubmitResult>(keys.size)
        for (taskId in keys) {
            val l = local[taskId]
            val r = remote[taskId]
            merged[taskId] = when {
                l == null -> r!!
                r == null -> l
                else -> DinoScoreSubmitResult(
                    ok = l.ok || r.ok,
                    updated = l.updated || r.updated,
                    rankGlobal = minPositive(l.rankGlobal, r.rankGlobal),
                    rankCountry = minPositive(l.rankCountry, r.rankCountry),
                    rankCity = minPositive(l.rankCity, r.rankCity),
                    inAnyTop100 = l.inAnyTop100 || r.inAnyTop100
                )
            }
        }
        return merged
    }

    private fun minPositive(a: Int?, b: Int?): Int? =
        listOfNotNull(a, b).filter { it > 0 }.minOrNull()

    fun mergeAll(local: LocalProgressBundle, remote: CloudProgressSnapshot): MergedProgressResult {
        val canonicalPlayerId = remote.playerId.takeIf { it.length >= 8 }
            ?: local.profile.playerId.takeIf { it.length >= 8 }
            ?: local.dino.playerId

        val mergedAcademy = mergeAcademy(local.academy, remote.academy)
        val mergedCoach = mergeCoach(local.coach, remote.coach)
        val mergedBest = mergeDinoBest(local.dino.bestByTask, remote.dinoRecords.bestByTask)
        val mergedSubmits = mergeDinoSubmitResults(
            local.dino.lastSubmitResultByTask,
            remote.dinoRecords.lastSubmitResultByTask
        )

        val remoteIsNewer = remote.updatedAtEpochMs > local.updatedAtEpochMs
        val mergedProfile = local.profile.copy(
            playerId = canonicalPlayerId,
            fullName = if (local.profile.fullName.isBlank() && remote.profile.isProfileComplete()) {
                remote.profile.displayName
            } else {
                local.profile.fullName
            },
            academy = if (remote.profile.academy.isNotBlank() && (local.profile.academy.isBlank() || (remoteIsNewer && local.profile.academy == PlayerProfileState.DEFAULT_ACADEMY))) {
                remote.profile.academy
            } else {
                local.profile.academy
            },
            city = if (remote.profile.city.isNotBlank() && (local.profile.city.isBlank() || remoteIsNewer)) {
                remote.profile.city
            } else {
                local.profile.city
            },
            countryCode = if (remote.profile.countryCode.length == 2 && (local.profile.countryCode.isBlank() || remoteIsNewer)) {
                remote.profile.countryCode
            } else {
                local.profile.countryCode
            }
        )

        val mergedPrefs = if (remoteIsNewer && (remote.profile.selectedBoardThemeId.isNotBlank() || remote.profile.selectedAppThemeId.isNotBlank())) {
            val withBoard = if (remote.profile.selectedBoardThemeId.isNotBlank()) {
                local.preferences.withSelectedBoardTheme(remote.profile.selectedBoardThemeId)
            } else {
                local.preferences
            }
            val mode = runCatching { AppThemeMode.valueOf(remote.profile.themeMode) }.getOrDefault(withBoard.themeMode)
            val withApp = if (remote.profile.selectedAppThemeId.isNotBlank()) {
                withBoard.withSelectedAppTheme(remote.profile.selectedAppThemeId)
            } else {
                withBoard.copy(themeMode = mode)
            }
            val piece = runCatching { PieceSetId.valueOf(remote.profile.pieceSet) }.getOrDefault(withApp.pieceSet)
            withApp.copy(pieceSet = piece)
        } else {
            local.preferences
        }

        val mergedDino = local.dino.copy(
            playerId = canonicalPlayerId,
            bestByTask = mergedBest,
            lastSubmitResultByTask = mergedSubmits
        )

        val mergedBundle = LocalProgressBundle(
            profile = mergedProfile,
            preferences = mergedPrefs,
            academy = mergedAcademy,
            coach = mergedCoach,
            dino = mergedDino,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs)
        )

        val changedLocally = mergedAcademy != local.academy ||
            mergedCoach != local.coach ||
            mergedDino.playerId != local.dino.playerId ||
            mergedDino.bestByTask != local.dino.bestByTask ||
            mergedDino.lastSubmitResultByTask != local.dino.lastSubmitResultByTask ||
            mergedProfile != local.profile ||
            mergedPrefs != local.preferences

        val localHadExtraProgress =
            mergedAcademy.completedLessonIds.size > remote.academy.completedLessonIds.size ||
            mergedAcademy.passedQuizModuleIds.size > remote.academy.passedQuizModuleIds.size ||
            mergedCoach.totalReviewedGames > remote.coach.totalReviewedGames ||
            mergedBest != remote.dinoRecords.bestByTask ||
            mergedSubmits != remote.dinoRecords.lastSubmitResultByTask ||
            local.updatedAtEpochMs > remote.updatedAtEpochMs

        return MergedProgressResult(
            bundle = mergedBundle,
            changedLocally = changedLocally,
            needsPushBack = localHadExtraProgress
        )
    }

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeProfile(p: CloudProfileSnapshot): String = json.encodeToString(p)
    fun encodeAcademy(a: AcademyProgressState): String = json.encodeToString(a)
    fun encodeCoach(c: CoachProgressState): String = json.encodeToString(c)
    fun encodeDinoRecords(d: CloudDinoRecordsSnapshot): String = json.encodeToString(d)
}

/**
 * Orquestador offline-first de sincronización en la nube (AUT-CHESSVOICE-27).
 * Nunca lanza excepciones hacia la UI ni bloquea el uso offline.
 */
class CloudProgressSyncManager(
    private val transport: CloudSyncTransport,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    initialLastSyncEpochMs: Long = 0L
) {
    private val _status = MutableStateFlow(
        CloudSyncStatus(
            lastSyncEpochMs = initialLastSyncEpochMs,
            lastSyncMessage = if (initialLastSyncEpochMs > 0L) {
                "Sincronización disponible."
            } else {
                "Inicia sesión con Google para sincronizar tu progreso."
            }
        )
    )
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()

    fun setSignedIn(signedIn: Boolean) {
        val current = _status.value
        _status.value = current.copy(
            isSignedIn = signedIn,
            lastSyncMessage = if (!signedIn) {
                "Inicia sesión con Google para sincronizar tu progreso."
            } else if (current.lastSyncEpochMs > 0L) {
                current.lastSyncMessage
            } else {
                "Listo para sincronizar con tu cuenta Google."
            }
        )
    }

    /**
     * Flujo completo de sincronización (usado al iniciar sesión o al pulsar «Sincronizar ahora»):
     * 1. `pull` desde D1.
     * 2. Fusiona conservadoramente con el estado local y aplica cambios mediante `onMerged`.
     * 3. Si la nube estaba vacía o el dispositivo local tenía más avance, hace `push`.
     */
    suspend fun syncNow(
        idToken: String?,
        readLocal: () -> LocalProgressBundle,
        onMerged: suspend (LocalProgressBundle) -> Unit
    ): Boolean {
        val token = idToken?.trim().orEmpty()
        if (token.isEmpty()) {
            _status.value = _status.value.copy(
                isSignedIn = false,
                isSyncing = false,
                lastSyncSucceeded = false,
                lastSyncMessage = "Inicia sesión con Google para sincronizar."
            )
            return false
        }

        _status.value = _status.value.copy(
            isSignedIn = true,
            isSyncing = true,
            lastSyncMessage = "Sincronizando…"
        )

        val local = readLocal()
        return when (val pull = transport.pull(token)) {
            is CloudPullResult.Empty -> {
                val snap = CloudProgressMerger.buildSnapshot(
                    local.copy(updatedAtEpochMs = maxOf(local.updatedAtEpochMs, clockMs()))
                )
                handlePushResult(transport.push(token, snap))
            }
            is CloudPullResult.Found -> {
                val merged = CloudProgressMerger.mergeAll(local, pull.snapshot)
                if (merged.changedLocally) {
                    onMerged(merged.bundle)
                }
                if (merged.needsPushBack) {
                    val pushSnap = CloudProgressMerger.buildSnapshot(
                        merged.bundle.copy(updatedAtEpochMs = maxOf(merged.bundle.updatedAtEpochMs, clockMs()))
                    )
                    handlePushResult(transport.push(token, pushSnap))
                } else {
                    val now = clockMs()
                    _status.value = _status.value.copy(
                        isSyncing = false,
                        lastSyncSucceeded = true,
                        lastSyncEpochMs = now,
                        lastSyncMessage = "Progreso al día."
                    )
                    true
                }
            }
            CloudPullResult.Unauthorized -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Sesión de Google expirada. Vuelve a iniciar sesión para sincronizar."
                )
                false
            }
            is CloudPullResult.OfflineOrError -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Modo offline: progreso guardado localmente."
                )
                false
            }
        }
    }

    /**
     * AUT-CHESSVOICE-29: al iniciar sesión con Google, ejecuta `pull` ANTES de decidir si
     * mostrar el formulario. Si D1 ya contiene un perfil completo, fusiona el progreso y
     * devuelve [GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME]; en caso contrario devuelve
     * [GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER].
     */
    suspend fun pullAndDecideOnboarding(
        idToken: String?,
        readLocal: () -> LocalProgressBundle,
        onMerged: suspend (LocalProgressBundle) -> Unit
    ): GoogleSignInSyncOutcome {
        val token = idToken?.trim().orEmpty()
        if (token.isEmpty()) return GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER

        _status.value = _status.value.copy(
            isSignedIn = true,
            isSyncing = true,
            lastSyncMessage = "Comprobando perfil en la nube…"
        )

        val local = readLocal()
        return when (val pull = transport.pull(token)) {
            is CloudPullResult.Found -> {
                val hasProfile = pull.snapshot.profile.isProfileComplete()
                val merged = CloudProgressMerger.mergeAll(local, pull.snapshot)
                val readyBundle = if (hasProfile) {
                    merged.bundle.copy(
                        profile = merged.bundle.profile.copy(
                            onboardingCompleted = true,
                            offlineOnly = false
                        )
                    )
                } else {
                    merged.bundle
                }
                if (merged.changedLocally || hasProfile) {
                    onMerged(readyBundle)
                }
                if (merged.needsPushBack) {
                    val pushSnap = CloudProgressMerger.buildSnapshot(
                        readyBundle.copy(updatedAtEpochMs = maxOf(readyBundle.updatedAtEpochMs, clockMs()))
                    )
                    handlePushResult(transport.push(token, pushSnap))
                } else {
                    val now = clockMs()
                    _status.value = _status.value.copy(
                        isSyncing = false,
                        lastSyncSucceeded = true,
                        lastSyncEpochMs = now,
                        lastSyncMessage = "Progreso sincronizado."
                    )
                }
                if (hasProfile) {
                    GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME
                } else {
                    GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER
                }
            }
            CloudPullResult.Empty -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = true,
                    lastSyncMessage = "Completa tu perfil para comenzar."
                )
                GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER
            }
            CloudPullResult.Unauthorized -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Sesión expirada. Completa tus datos manualmente."
                )
                GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER
            }
            is CloudPullResult.OfflineOrError -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Sin conexión. Completa tus datos para continuar offline."
                )
                GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER
            }
        }
    }

    /**
     * Subida silenciosa *best-effort* en segundo plano tras completar lección, evaluación,
     * récord de Dino Tácticas o cambio de perfil/tema.
     */
    suspend fun pushBestEffort(
        idToken: String?,
        local: LocalProgressBundle,
        onMerged: (suspend (LocalProgressBundle) -> Unit)? = null
    ): Boolean {
        val token = idToken?.trim().orEmpty()
        if (token.isEmpty()) return false

        val snap = CloudProgressMerger.buildSnapshot(
            local.copy(updatedAtEpochMs = maxOf(local.updatedAtEpochMs, clockMs()))
        )
        return when (val res = transport.push(token, snap)) {
            is CloudPushResult.Updated -> {
                val now = clockMs()
                _status.value = _status.value.copy(
                    isSignedIn = true,
                    isSyncing = false,
                    lastSyncSucceeded = true,
                    lastSyncEpochMs = now,
                    lastSyncMessage = "Progreso sincronizado."
                )
                true
            }
            is CloudPushResult.CloudNewer -> {
                if (onMerged != null) {
                    syncNow(token, { local }, onMerged)
                } else {
                    false
                }
            }
            CloudPushResult.Unauthorized -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Sesión de Google expirada. Modo offline activo."
                )
                false
            }
            is CloudPushResult.OfflineOrError -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    lastSyncMessage = "Modo offline: se sincronizará al recuperar conexión."
                )
                false
            }
        }
    }

    private fun handlePushResult(res: CloudPushResult): Boolean = when (res) {
        is CloudPushResult.Updated -> {
            val now = clockMs()
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncSucceeded = true,
                lastSyncEpochMs = now,
                lastSyncMessage = "Progreso sincronizado."
            )
            true
        }
        is CloudPushResult.CloudNewer -> {
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncSucceeded = false,
                lastSyncMessage = "Hay datos más recientes en la nube. Pulsa Sincronizar ahora."
            )
            false
        }
        CloudPushResult.Unauthorized -> {
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncSucceeded = false,
                lastSyncMessage = "Sesión de Google expirada. Vuelve a iniciar sesión."
            )
            false
        }
        is CloudPushResult.OfflineOrError -> {
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncSucceeded = false,
                lastSyncMessage = "Modo offline: progreso guardado localmente."
            )
            false
        }
    }
}
