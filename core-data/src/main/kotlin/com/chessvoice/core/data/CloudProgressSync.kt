package com.chessvoice.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Snapshot mínimo y no sensible del perfil de jugador para sincronización en la nube (AUT-CHESSVOICE-27 / AUT-76).
 * No incluye correo electrónico, nombre completo, `idToken` ni URIs locales SAF (`customMusicFolderUri`).
 */
@Serializable
data class CloudProfileSnapshot(
    val playerId: String = "",
    val displayName: String = "Jugador",
    val category: String = "Open",
    val academy: String = PlayerProfileState.DEFAULT_ACADEMY,
    val countryCode: String = "PE",
    val city: String = "Lima",
    val selectedBoardThemeId: String = "",
    val themeMode: String = AppThemeMode.DARK.name,
    val selectedAppThemeId: String = "",
    val pieceSet: String = PieceSetId.CBURNETT.name,
    val menuSoundsEnabled: Boolean? = null,
    val usageCounts: Map<String, Int> = emptyMap(),
    val usageLastSeenMs: Map<String, Long> = emptyMap(),
    val sessionDeviceId: String = ""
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

/**
 * Política pura para garantizar una sola cuenta activa por dispositivo (cambio A → B sin mezcla)
 * y detección opcional de sesión abierta en otro dispositivo mediante UUID anónimo (`AUT-76`).
 */
object CloudAccountSwitchPolicy {

    fun normalizeEmail(email: String?): String = email?.trim()?.lowercase().orEmpty()

    fun isDifferentAccount(previousEmail: String?, incomingEmail: String?): Boolean {
        val prev = normalizeEmail(previousEmail)
        val next = normalizeEmail(incomingEmail)
        return prev.isNotEmpty() && next.isNotEmpty() && prev != next
    }

    fun isSessionTakenByAnotherDevice(localDeviceId: String, remoteDeviceId: String): Boolean {
        val local = localDeviceId.trim()
        val remote = remoteDeviceId.trim()
        return local.length >= 8 && remote.length >= 8 && local != remote
    }

    /**
     * Crea un bundle local limpio para una cuenta B distinta sin arrastrar `playerId`,
     * `displayName`, lecciones, reseñas del Profesor IA ni récords de Dino Tácticas de A.
     * Conserva únicamente preferencias de dispositivo/apariencia (incluidas URIs locales SAF).
     */
    fun createFreshAccountLocalBundle(
        newEmail: String,
        newFullName: String,
        devicePreferences: AppPreferences,
        nowMs: Long = 0L,
        freshPlayerId: String = UUID.randomUUID().toString()
    ): LocalProgressBundle = LocalProgressBundle(
        profile = PlayerProfileState(
            playerId = freshPlayerId,
            onboardingCompleted = false,
            offlineOnly = false,
            email = newEmail.trim(),
            fullName = newFullName.trim(),
            updatedAtEpochMs = nowMs
        ),
        preferences = devicePreferences.copy(
            usageCounts = emptyMap(),
            usageLastSeenMs = emptyMap()
        ),
        academy = AcademyProgressState(),
        coach = CoachProgressState(),
        dino = DinoTacticsProgressState(playerId = freshPlayerId),
        updatedAtEpochMs = nowMs
    )
}

@Serializable
data class CloudDinoRecordsSnapshot(
    val bestByTask: Map<String, DinoTaskRecord> = emptyMap(),
    val lastSubmitResultByTask: Map<String, DinoScoreSubmitResult> = emptyMap(),
    val lastTaskId: String = "",
    val lastTaskTimestampMs: Long = 0L,
    val taskUsageCounts: Map<String, Int> = emptyMap(),
    val taskLastPlayedMs: Map<String, Long> = emptyMap(),
    val dinosaurResults: Map<Int, DinosaurMatchOutcome> = emptyMap(),
    val beginnerStars: Map<String, Int> = emptyMap(),
    val playerMistakes: List<PlayerMistakeRecord> = emptyList()
)

@Serializable
data class CloudProgressSnapshot(
    val playerId: String,
    val profile: CloudProfileSnapshot = CloudProfileSnapshot(),
    val academy: AcademyProgressState = AcademyProgressState(),
    val coach: CoachProgressState = CoachProgressState(),
    val dinoRecords: CloudDinoRecordsSnapshot = CloudDinoRecordsSnapshot(),
    val updatedAtEpochMs: Long = 0L,
    val sessionDeviceId: String = ""
)

@Serializable
data class CloudSyncStatus(
    val isSignedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncSucceeded: Boolean = false,
    val lastSyncMessage: String = "Inicia sesión con Google para sincronizar tu progreso.",
    val isAuthExpired: Boolean = false,
    val sessionConflictDetected: Boolean = false,
    val sessionDeviceId: String = ""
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
    val updatedAtEpochMs: Long,
    val beginnerStars: Map<String, Int> = emptyMap(),
    val playerMistakes: List<PlayerMistakeRecord> = emptyList()
)

data class MergedProgressResult(
    val bundle: LocalProgressBundle,
    val changedLocally: Boolean,
    val needsPushBack: Boolean,
    val sessionTakenByAnotherDevice: Boolean = false
)

/**
 * Funciones puras de fusión conservadora **offline-first** (AUT-CHESSVOICE-27 / AUT-76):
 * jamás borran lecciones, evaluaciones, récords ni premios ganados en otro dispositivo.
 * Excluye explícitamente URIs locales SAF (como `customMusicFolderUri`).
 */
object CloudProgressMerger {

    fun buildSnapshot(
        local: LocalProgressBundle,
        sessionDeviceId: String = ""
    ): CloudProgressSnapshot {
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
            pieceSet = local.preferences.pieceSet.name,
            menuSoundsEnabled = local.preferences.menuSoundsEnabled,
            usageCounts = local.preferences.usageCounts,
            usageLastSeenMs = local.preferences.usageLastSeenMs,
            sessionDeviceId = sessionDeviceId
        )
        return CloudProgressSnapshot(
            playerId = canonicalPlayerId,
            profile = profileSnap,
            academy = local.academy,
            coach = local.coach,
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = local.dino.bestByTask,
                lastSubmitResultByTask = local.dino.lastSubmitResultByTask,
                lastTaskId = local.dino.lastTaskId,
                lastTaskTimestampMs = local.dino.lastTaskTimestampMs,
                taskUsageCounts = local.dino.taskUsageCounts,
                taskLastPlayedMs = local.dino.taskLastPlayedMs,
                dinosaurResults = local.preferences.dinosaurResults,
                beginnerStars = local.beginnerStars,
                playerMistakes = local.playerMistakes
            ),
            updatedAtEpochMs = local.updatedAtEpochMs,
            sessionDeviceId = sessionDeviceId
        )
    }

    fun mergeUsageCounts(local: Map<String, Int>, remote: Map<String, Int>): Map<String, Int> {
        val keys = local.keys + remote.keys
        val merged = LinkedHashMap<String, Int>(keys.size)
        for (k in keys) {
            merged[k] = maxOf(local[k] ?: 0, remote[k] ?: 0).coerceAtLeast(0)
        }
        return merged
    }

    fun mergeUsageTimestamps(local: Map<String, Long>, remote: Map<String, Long>): Map<String, Long> {
        val keys = local.keys + remote.keys
        val merged = LinkedHashMap<String, Long>(keys.size)
        for (k in keys) {
            merged[k] = maxOf(local[k] ?: 0L, remote[k] ?: 0L).coerceAtLeast(0L)
        }
        return merged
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

    fun mergeAll(
        local: LocalProgressBundle,
        remote: CloudProgressSnapshot,
        localSessionDeviceId: String = ""
    ): MergedProgressResult {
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
        val mergedTaskUsageCounts = mergeUsageCounts(local.dino.taskUsageCounts, remote.dinoRecords.taskUsageCounts)
        val mergedTaskLastPlayedMs = mergeUsageTimestamps(local.dino.taskLastPlayedMs, remote.dinoRecords.taskLastPlayedMs)
        val mergedDinosaurResults = ProgressionUnlockPolicy.mergeDinosaurResults(
            local.preferences.dinosaurResults,
            remote.dinoRecords.dinosaurResults
        )
        val mergedBeginnerStars = ProgressionUnlockPolicy.mergeBeginnerStars(
            local.beginnerStars,
            remote.dinoRecords.beginnerStars
        )
        val mergedPlayerMistakes = ProgressionUnlockPolicy.mergePlayerMistakes(
            local.playerMistakes,
            remote.dinoRecords.playerMistakes
        )
        val mergedLastTaskId: String
        val mergedLastTaskTimestampMs: Long
        if (remote.dinoRecords.lastTaskTimestampMs > local.dino.lastTaskTimestampMs && remote.dinoRecords.lastTaskId.isNotBlank()) {
            mergedLastTaskId = remote.dinoRecords.lastTaskId
            mergedLastTaskTimestampMs = remote.dinoRecords.lastTaskTimestampMs
        } else if (local.dino.lastTaskId.isNotBlank()) {
            mergedLastTaskId = local.dino.lastTaskId
            mergedLastTaskTimestampMs = maxOf(local.dino.lastTaskTimestampMs, remote.dinoRecords.lastTaskTimestampMs)
        } else {
            mergedLastTaskId = remote.dinoRecords.lastTaskId
            mergedLastTaskTimestampMs = remote.dinoRecords.lastTaskTimestampMs
        }

        val mergedUsageCounts = mergeUsageCounts(local.preferences.usageCounts, remote.profile.usageCounts)
        val mergedUsageLastSeenMs = mergeUsageTimestamps(local.preferences.usageLastSeenMs, remote.profile.usageLastSeenMs)

        val remoteIsNewer = remote.updatedAtEpochMs > local.updatedAtEpochMs
        val remoteDeviceId = remote.sessionDeviceId.ifBlank { remote.profile.sessionDeviceId }
        val sessionConflict = CloudAccountSwitchPolicy.isSessionTakenByAnotherDevice(
            localDeviceId = localSessionDeviceId,
            remoteDeviceId = remoteDeviceId
        )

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

        // Mantiene siempre intactas las URIs locales SAF (customMusicFolderUri, customMusicFolderLabel, musicSourceMode)
        val themePrefs = if (remoteIsNewer && (remote.profile.selectedBoardThemeId.isNotBlank() || remote.profile.selectedAppThemeId.isNotBlank())) {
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
        val mergedMenuSounds = if (remoteIsNewer && remote.profile.menuSoundsEnabled != null) {
            remote.profile.menuSoundsEnabled
        } else {
            themePrefs.menuSoundsEnabled
        }
        val mergedPrefs = themePrefs.copy(
            menuSoundsEnabled = mergedMenuSounds,
            usageCounts = mergedUsageCounts,
            usageLastSeenMs = mergedUsageLastSeenMs,
            dinosaurResults = mergedDinosaurResults
        )

        val mergedDino = local.dino.copy(
            playerId = canonicalPlayerId,
            bestByTask = mergedBest,
            lastSubmitResultByTask = mergedSubmits,
            lastTaskId = mergedLastTaskId,
            lastTaskTimestampMs = mergedLastTaskTimestampMs,
            taskUsageCounts = mergedTaskUsageCounts,
            taskLastPlayedMs = mergedTaskLastPlayedMs
        )

        val mergedBundle = LocalProgressBundle(
            profile = mergedProfile,
            preferences = mergedPrefs,
            academy = mergedAcademy,
            coach = mergedCoach,
            dino = mergedDino,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs),
            beginnerStars = mergedBeginnerStars,
            playerMistakes = mergedPlayerMistakes
        )

        val changedLocally = mergedAcademy != local.academy ||
            mergedCoach != local.coach ||
            mergedDino.playerId != local.dino.playerId ||
            mergedDino.bestByTask != local.dino.bestByTask ||
            mergedDino.lastSubmitResultByTask != local.dino.lastSubmitResultByTask ||
            mergedDino.lastTaskId != local.dino.lastTaskId ||
            mergedDino.lastTaskTimestampMs != local.dino.lastTaskTimestampMs ||
            mergedDino.taskUsageCounts != local.dino.taskUsageCounts ||
            mergedDino.taskLastPlayedMs != local.dino.taskLastPlayedMs ||
            mergedProfile != local.profile ||
            mergedPrefs != local.preferences ||
            mergedBeginnerStars != local.beginnerStars ||
            mergedPlayerMistakes.size != local.playerMistakes.size

        val localHadExtraProgress =
            mergedAcademy.completedLessonIds.size > remote.academy.completedLessonIds.size ||
            mergedAcademy.passedQuizModuleIds.size > remote.academy.passedQuizModuleIds.size ||
            mergedCoach.totalReviewedGames > remote.coach.totalReviewedGames ||
            mergedBest != remote.dinoRecords.bestByTask ||
            mergedSubmits != remote.dinoRecords.lastSubmitResultByTask ||
            mergedTaskUsageCounts != remote.dinoRecords.taskUsageCounts ||
            mergedTaskLastPlayedMs != remote.dinoRecords.taskLastPlayedMs ||
            mergedUsageCounts != remote.profile.usageCounts ||
            mergedDinosaurResults != remote.dinoRecords.dinosaurResults ||
            mergedBeginnerStars != remote.dinoRecords.beginnerStars ||
            mergedPlayerMistakes.size > remote.dinoRecords.playerMistakes.size ||
            mergedLastTaskTimestampMs > remote.dinoRecords.lastTaskTimestampMs ||
            local.updatedAtEpochMs > remote.updatedAtEpochMs

        return MergedProgressResult(
            bundle = mergedBundle,
            changedLocally = changedLocally,
            needsPushBack = localHadExtraProgress,
            sessionTakenByAnotherDevice = sessionConflict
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
 * Orquestador offline-first de sincronización en la nube (AUT-CHESSVOICE-27 / AUT-76).
 * Nunca lanza excepciones hacia la UI ni bloquea el uso offline.
 */
class CloudProgressSyncManager(
    private val transport: CloudSyncTransport,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    initialLastSyncEpochMs: Long = 0L,
    private val sessionDeviceId: String = ""
) {
    private val _status = MutableStateFlow(
        CloudSyncStatus(
            lastSyncEpochMs = initialLastSyncEpochMs,
            sessionDeviceId = sessionDeviceId,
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
            isAuthExpired = if (!signedIn) false else current.isAuthExpired,
            sessionConflictDetected = if (!signedIn) false else current.sessionConflictDetected,
            lastSyncEpochMs = if (!signedIn) 0L else current.lastSyncEpochMs,
            lastSyncSucceeded = if (!signedIn) false else current.lastSyncSucceeded,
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
     * Cambio limpio de cuenta **A → B** en el mismo dispositivo (`AUT-76`):
     * 1. Intenta un `push` final *best-effort* de A si hay token válido.
     * 2. Ejecuta `onClearPreviousSession` (limpia token cifrado, avatar y `lastSyncEpochMs` de A).
     * 3. Resetea el estado local en memoria/disco hacia un bundle limpio de B (`resetToNewAccountLocal`).
     * 4. Ejecuta `pullAndDecideOnboarding` exclusivamente para B (cero mezcla de A → B).
     */
    suspend fun switchAccountCleanly(
        previousIdToken: String?,
        newIdToken: String,
        readPreviousLocal: () -> LocalProgressBundle,
        onClearPreviousSession: suspend () -> Unit,
        resetToNewAccountLocal: suspend () -> LocalProgressBundle,
        onMerged: suspend (LocalProgressBundle) -> Unit
    ): GoogleSignInSyncOutcome {
        val prevTok = previousIdToken?.trim().orEmpty()
        if (prevTok.isNotEmpty()) {
            runCatching {
                pushBestEffort(
                    idToken = prevTok,
                    local = readPreviousLocal()
                )
            }
        }
        onClearPreviousSession()
        setSignedIn(false)
        val freshBLocal = resetToNewAccountLocal()
        return pullAndDecideOnboarding(
            idToken = newIdToken,
            readLocal = { freshBLocal },
            onMerged = onMerged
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
                isAuthExpired = false,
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
                    local = local.copy(updatedAtEpochMs = maxOf(local.updatedAtEpochMs, clockMs())),
                    sessionDeviceId = sessionDeviceId
                )
                handlePushResult(transport.push(token, snap))
            }
            is CloudPullResult.Found -> {
                val merged = CloudProgressMerger.mergeAll(
                    local = local,
                    remote = pull.snapshot,
                    localSessionDeviceId = sessionDeviceId
                )
                if (merged.changedLocally) {
                    onMerged(merged.bundle)
                }
                if (merged.needsPushBack) {
                    val pushSnap = CloudProgressMerger.buildSnapshot(
                        local = merged.bundle.copy(updatedAtEpochMs = maxOf(merged.bundle.updatedAtEpochMs, clockMs())),
                        sessionDeviceId = sessionDeviceId
                    )
                    handlePushResult(transport.push(token, pushSnap), merged.sessionTakenByAnotherDevice)
                } else {
                    val now = clockMs()
                    _status.value = _status.value.copy(
                        isSyncing = false,
                        lastSyncSucceeded = true,
                        isAuthExpired = false,
                        sessionConflictDetected = merged.sessionTakenByAnotherDevice,
                        lastSyncEpochMs = now,
                        lastSyncMessage = if (merged.sessionTakenByAnotherDevice) {
                            "Progreso fusionado desde otro dispositivo."
                        } else {
                            "Progreso al día."
                        }
                    )
                    true
                }
            }
            CloudPullResult.Unauthorized -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    isAuthExpired = true,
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
            isAuthExpired = false,
            lastSyncMessage = "Comprobando perfil en la nube…"
        )

        val local = readLocal()
        return when (val pull = transport.pull(token)) {
            is CloudPullResult.Found -> {
                val hasProfile = pull.snapshot.profile.isProfileComplete()
                val merged = CloudProgressMerger.mergeAll(
                    local = local,
                    remote = pull.snapshot,
                    localSessionDeviceId = sessionDeviceId
                )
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
                        local = readyBundle.copy(updatedAtEpochMs = maxOf(readyBundle.updatedAtEpochMs, clockMs())),
                        sessionDeviceId = sessionDeviceId
                    )
                    handlePushResult(transport.push(token, pushSnap), merged.sessionTakenByAnotherDevice)
                } else {
                    val now = clockMs()
                    _status.value = _status.value.copy(
                        isSyncing = false,
                        lastSyncSucceeded = true,
                        isAuthExpired = false,
                        sessionConflictDetected = merged.sessionTakenByAnotherDevice,
                        lastSyncEpochMs = now,
                        lastSyncMessage = if (merged.sessionTakenByAnotherDevice) {
                            "Progreso fusionado desde otro dispositivo."
                        } else {
                            "Progreso sincronizado."
                        }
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
                    isAuthExpired = false,
                    sessionConflictDetected = false,
                    lastSyncMessage = "Completa tu perfil para comenzar."
                )
                GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER
            }
            CloudPullResult.Unauthorized -> {
                _status.value = _status.value.copy(
                    isSyncing = false,
                    lastSyncSucceeded = false,
                    isAuthExpired = true,
                    lastSyncMessage = "Sesión de Google expirada. Vuelve a iniciar sesión para sincronizar."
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
            local = local.copy(updatedAtEpochMs = maxOf(local.updatedAtEpochMs, clockMs())),
            sessionDeviceId = sessionDeviceId
        )
        return when (val res = transport.push(token, snap)) {
            is CloudPushResult.Updated -> {
                val now = clockMs()
                _status.value = _status.value.copy(
                    isSignedIn = true,
                    isSyncing = false,
                    lastSyncSucceeded = true,
                    isAuthExpired = false,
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
                    isAuthExpired = true,
                    lastSyncMessage = "Sesión de Google expirada. Vuelve a iniciar sesión para sincronizar."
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

    private fun handlePushResult(
        res: CloudPushResult,
        sessionConflict: Boolean = false
    ): Boolean = when (res) {
        is CloudPushResult.Updated -> {
            val now = clockMs()
            _status.value = _status.value.copy(
                isSyncing = false,
                lastSyncSucceeded = true,
                isAuthExpired = false,
                sessionConflictDetected = sessionConflict,
                lastSyncEpochMs = now,
                lastSyncMessage = if (sessionConflict) {
                    "Progreso fusionado desde otro dispositivo."
                } else {
                    "Progreso sincronizado."
                }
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
                isAuthExpired = true,
                lastSyncMessage = "Sesión de Google expirada. Vuelve a iniciar sesión para sincronizar."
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
