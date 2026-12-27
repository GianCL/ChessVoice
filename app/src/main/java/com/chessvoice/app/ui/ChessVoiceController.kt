package com.chessvoice.app.ui

import android.content.Context
import android.content.Intent
import com.chessvoice.app.core.audio.BoardSoundEffect
import com.chessvoice.app.core.audio.BoardSoundManager
import com.chessvoice.app.core.audio.VoiceCuePlayer
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.core.engine.HybridAndroidEngineGateway
import com.chessvoice.app.core.personalities.AndroidSqliteOpeningRepository
import com.chessvoice.app.core.resources.AndroidDeviceHealthMonitor
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ResourceManagerSnapshot
import com.chessvoice.app.core.updater.GitHubReleaseUpdater
import com.chessvoice.app.core.updater.OfficialUpdateChannel
import com.chessvoice.app.core.updater.ReleaseUpdateInfo
import com.chessvoice.app.core.updater.UpdateCheckResult
import com.chessvoice.app.core.updater.UpdateInstallResult
import com.chessvoice.app.core.voice.AndroidVoiceBridge
import com.chessvoice.app.core.voice.BatteryOptimizationHelper
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.core.voice.VoiceLabBenchmarkRunner
import com.chessvoice.app.core.voice.VoiceMatchForegroundService
import com.chessvoice.app.core.voice.VoicePermissionAssistant
import com.chessvoice.app.core.voice.VoicePermissionStatus
import com.chessvoice.core.voice.AsrDecodeResult
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrModelInstallState
import com.chessvoice.core.voice.AsrPipelineOutcomeKind
import com.chessvoice.core.voice.AsrPipelineTraceEntry
import com.chessvoice.core.voice.GoldenAudioSuite
import com.chessvoice.core.voice.GoldenEngineBenchmarkSummary
import android.os.Build
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.OneTapMoveResolver
import com.chessvoice.core.chess.OneTapMoveResult
import com.chessvoice.core.chess.PgnHeaders
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AcademyCatalog
import com.chessvoice.core.data.AcademyLesson
import com.chessvoice.core.data.AcademyModule
import com.chessvoice.core.data.AcademyProgressState
import com.chessvoice.core.data.ActiveSessionSnapshot
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.CloudProgressSyncManager
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.GoogleSignInSyncOutcome
import com.chessvoice.core.data.LocalProgressBundle
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.data.CoachProgressState
import com.chessvoice.core.data.CompletedMatchRecord
import com.chessvoice.core.data.DinoExercise
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingComparator
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsParser
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTacticsSessionState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.FileAcademyProgressStore
import com.chessvoice.core.data.FileActiveSessionStore
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.data.FileCoachProgressStore
import com.chessvoice.core.data.FileDinoTacticsStore
import com.chessvoice.core.data.FilePlayerProfileStore
import com.chessvoice.core.data.FileSavedGamesStore
import com.chessvoice.core.data.FileTacticsProgressStore
import com.chessvoice.core.data.FileUserTrainingStatsStore
import com.chessvoice.core.data.MatchOutcome
import com.chessvoice.core.data.PersistedClockConfig
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.TacticsDifficulty
import com.chessvoice.core.data.TacticsProgress
import com.chessvoice.core.data.TacticsPuzzle
import com.chessvoice.core.data.TrainingModality
import com.chessvoice.core.data.UserTrainingStats
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.EngineBackedPersonalitySelector
import com.chessvoice.core.personalities.PersonalityProfile
import com.chessvoice.core.personalities.resolveDifficultyTier
import com.chessvoice.core.personalities.toPersonalityProfile
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.engine.DifficultyTier30
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.AudioPipelineDiagnostics
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.ConfirmationResponse
import com.chessvoice.core.voice.LearnedPronunciationEntry
import com.chessvoice.core.voice.LocalPronunciationLearner
import com.chessvoice.core.voice.RecurringConfusionSummary
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceCalibrationItem
import com.chessvoice.core.voice.VoiceCalibrationPrompts
import com.chessvoice.core.voice.VoiceCommand
import com.chessvoice.core.voice.CalibrationSampleObservation
import com.chessvoice.core.voice.FileVoiceCalibrationProfileStore
import com.chessvoice.core.voice.VoiceCalibrationProfile
import com.chessvoice.core.voice.NeuralVoicePackState
import com.chessvoice.core.voice.VoiceErrorCategory
import com.chessvoice.core.voice.VoiceFailureEntry
import com.chessvoice.core.voice.VoiceFailureKind
import com.chessvoice.core.voice.VoiceFailureSessionSummary
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import android.os.SystemClock
import com.chessvoice.core.engine.ChessCoachEngine
import com.chessvoice.core.engine.CoachErrorExplanation
import com.chessvoice.core.engine.CoachRecommendation
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.GamePhase
import com.chessvoice.core.engine.GameReviewAnalyzer
import com.chessvoice.core.engine.GameReviewSummary
import com.chessvoice.core.engine.HintLevel
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import com.chessvoice.core.engine.STOCKFISH_ID
import com.chessvoice.core.personalities.sourceDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.random.Random

enum class AppScreen {
    PLAYER_ONBOARDING,
    MENU,
    TACTICS_HUB,
    DINO_TACTICS,
    PUZZLE_STORM,
    LEARN,
    BEGINNER_LEARN,
    ACADEMY_LESSON,
    COORDINATES,
    OPPONENTS,
    MATCH_SETUP,
    GAME,
    PHYSICAL_BOARD,
    BLINDFOLD,
    TACTICS,
    MORE,
    HISTORY,
    STATS,
    SETTINGS,
    VOICE_CALIBRATION,
    VOICE_LAB,
    OTB_CAMERA_LAB,
    SIMPLE_CLOCK,
    TWO_PLAYER_MATCH,
    ONLINE_CHALLENGE_MATCH
}

data class VoiceLabUiState(
    val selectedEngineId: AsrEngineId = AsrEngineId.VOSK_SMALL_ES,
    val testingMic: Boolean = false,
    val benchmarkRunning: Boolean = false,
    val benchmarkProgressText: String = "",
    val benchmarks: List<GoldenEngineBenchmarkSummary> = emptyList(),
    val lastTestRaw: String = "",
    val lastTestMeta: String = "",
    val lastTestInterpretation: String = "",
    val lastTestError: String = "",
    val statusBanner: String = "Vosk Small ES 0.42 activo · 100 % offline con gramática cerrada y N-best."
)

enum class VoiceCalibrationMode(val label: String, val subtitle: String) {
    PIECES_AND_LETTERS("Piezas y letras (30 s)", "6 piezas y 8 columnas · 2 repeticiones cada una"),
    QUICK("Rápida (10)", "Casillas críticas, confirmación y retroceso"),
    ADVANCED("Avanzada (24)", "Columnas a–h, piezas, capturas, enroques y comandos"),
    PRACTICE_ERRORS("Practicar errores", "Repasa únicamente las frases que fallaron"),
    VERIFICATION_HELD_OUT("Verificación (10)", "Frases separadas sin modificar tu perfil")
}

data class VoiceCalibrationSampleResult(
    val item: VoiceCalibrationItem,
    val heardText: String,
    val alternatives: List<String>,
    val matchedFirstTry: Boolean,
    val neededConfirmation: Boolean = false,
    val latencyMs: Long,
    val savedToLearner: Boolean = false
)

data class VoiceCalibrationUiState(
    val mode: VoiceCalibrationMode = VoiceCalibrationMode.PIECES_AND_LETTERS,
    val activeItems: List<VoiceCalibrationItem> = VoiceCalibrationProfile.buildGuidedCalibrationItems(),
    val currentIndex: Int = 0,
    val listening: Boolean = false,
    val results: List<VoiceCalibrationSampleResult> = emptyList(),
    val failedItemsHistory: List<VoiceCalibrationItem> = emptyList(),
    val lastFeedback: String = "Pulsa «Grabar muestra» y pronuncia la pieza o letra mostrada."
) {
    val items: List<VoiceCalibrationItem> get() = activeItems
    val currentItem: VoiceCalibrationItem? get() = activeItems.getOrNull(currentIndex)
    val isCompleted: Boolean get() = currentIndex >= activeItems.size
    /** Solo aciertos exactos al 1.er intento (NUNCA cuenta confirmaciones). */
    val firstTryHits: Int get() = results.count { it.matchedFirstTry }
    val confirmedOrAmbiguousHits: Int get() = results.count { !it.matchedFirstTry && it.neededConfirmation }
    val failedAttempts: Int get() = results.count { !it.matchedFirstTry && !it.neededConfirmation }
    val avgLatencyMs: Long
        get() = if (results.isEmpty()) 0L else results.map { it.latencyMs }.average().toLong()
    val isVerificationMode: Boolean get() = mode == VoiceCalibrationMode.VERIFICATION_HELD_OUT
}

sealed interface PendingVoiceConfirmation {
    data class MoveConfirmation(
        val spokenRaw: String,
        val candidates: List<Move>,
        val prompt: String,
        val boardFen: String,
        val gameId: String,
        val previousMisheardRaw: String? = null,
        val correctionLoopCount: Int = 0
    ) : PendingVoiceConfirmation

    data object UndoAfterErrorConfirmation : PendingVoiceConfirmation
    data object ResignConfirmation : PendingVoiceConfirmation
    data object NewGameConfirmation : PendingVoiceConfirmation
}

data class CoordinatesUiState(
    val targetSquare: Square = Square.of(4, 3), // e4 inicial
    val flipped: Boolean = false,
    val attempts: Int = 0,
    val hits: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastFeedbackSquare: Square? = null,
    val lastFeedbackCorrect: Boolean? = null,
    val statusMessage: String = "Toca la casilla indicada o dila en voz alta."
) {
    val accuracyPercent: Int?
        get() = if (attempts > 0) ((hits * 100) / attempts) else null
}

enum class ColorChoice(val displayName: String) {
    WHITE("Blancas"),
    BLACK("Negras"),
    RANDOM("Aleatorio")
}

data class NewGameConfig(
    val personalityId: String = BuiltInPersonalities.ATACANTE.id,
    val selectedLevel: Int? = null,
    val colorChoice: ColorChoice = ColorChoice.WHITE,
    val thinkingTimeMs: Long = 600L,
    val timeControlEnabled: Boolean = false,
    val initialMinutes: Int = 10,
    val incrementSeconds: Int = 5,
    val continuousVoiceEnabled: Boolean = false,
    val physicalBoardMode: Boolean = false,
    val blindfoldMode: Boolean = false
) {
    val resolvedTier: DifficultyTier30
        get() = resolveDifficultyTier(selectedLevel, personalityId)

    val selectedModality: TrainingModality
        get() = when {
            blindfoldMode -> TrainingModality.BLINDFOLD_VOICE
            physicalBoardMode -> TrainingModality.PHYSICAL_BOARD_VOICE
            else -> TrainingModality.DIGITAL_BOARD
        }
}

data class ClockUiState(
    val whiteRemainingMs: Long = 600_000L,
    val blackRemainingMs: Long = 600_000L
) {
    fun charge(mover: Color, elapsedMs: Long): ClockUiState {
        val elapsed = elapsedMs.coerceAtLeast(0L)
        return if (mover == Color.WHITE) copy(whiteRemainingMs = (whiteRemainingMs - elapsed).coerceAtLeast(0L))
            else copy(blackRemainingMs = (blackRemainingMs - elapsed).coerceAtLeast(0L))
    }
}

data class GameUiState(
    val gameId: String = "active",
    val title: String = "Partida contra dinosaurio",
    val board: ChessBoard = ChessBoard.initial(),
    val fen: String = ChessBoard.INITIAL_FEN,
    val status: GameStatus = GameStatus.Ongoing(false),
    val moveHistorySan: List<String> = emptyList(),
    val lastMove: Move? = null,
    val lastSpokenAnnouncement: String = "",
    val lastMachineMoveAnnouncement: String = "",
    val lastMachineMoveSan: String = "",
    val userColor: Color = Color.WHITE,
    val flipped: Boolean = false,
    val personality: PersonalityProfile = BuiltInPersonalities.ATACANTE,
    val difficultyTier: DifficultyTier30 = DifficultyLevels30.closestForElo(personality.targetElo),
    val thinkingTimeMs: Long = 600L,
    val engineThinking: Boolean = false,
    val engineDisplayName: String = "Stockfish NNUE (verificando…)",
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val pendingPromotionMoves: List<Move> = emptyList(),
    val ambiguousCandidates: List<Move> = emptyList(),
    val feedbackBanner: String = "",
    val isFeedbackError: Boolean = false,
    val timeControlEnabled: Boolean = false,
    val clockConfig: PersistedClockConfig = PersistedClockConfig(),
    val whiteRemainingMs: Long = 600_000L,
    val blackRemainingMs: Long = 600_000L,
    val timeoutWinner: Color? = null,
    val modality: TrainingModality = TrainingModality.DIGITAL_BOARD,
    val hasActiveGame: Boolean = false,
    val hintFromSquare: Square? = null,
    val hintToSquare: Square? = null,
    val hintLevel: Int = 0,
    val hintMessage: String = "",
    val isGamePaused: Boolean = false,
    val pendingConfirmationPrompt: String? = null,
    val sessionChessErrors: Int = 0,
    val sessionRecognitionErrors: Int = 0,
    val learnedCorrectionsCount: Int = 0,
    val canRedo: Boolean = false,
    val showPositionOverlay: Boolean = false,
    val backgroundContinuityActive: Boolean = false
) {
    val isGameOver: Boolean
        get() = status.isGameOver || timeoutWinner != null

    val hasMovesInProgress: Boolean
        get() = hasActiveGame && !isGameOver && moveHistorySan.isNotEmpty()

    val isUserTurn: Boolean
        get() = !isGameOver && !isGamePaused && !engineThinking && board.sideToMove == userColor
}

data class TacticsUiState(
    val selectedDifficulty: TacticsDifficulty? = null,
    val currentPuzzle: TacticsPuzzle = BuiltInTacticsPack.puzzles.first(),
    val puzzleIndex: Int = 0,
    val totalInFilter: Int = BuiltInTacticsPack.puzzles.size,
    val board: ChessBoard = ChessBoard.fromFen(BuiltInTacticsPack.puzzles.first().fen).getOrThrow(),
    val flipped: Boolean = false,
    val stepIndex: Int = 0,
    val solvedCurrent: Boolean = false,
    val failedAttemptCount: Int = 0,
    val hintLevel: Int = 0,
    val hintFromSquare: Square? = null,
    val hintToSquare: Square? = null,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val pendingPromotionMoves: List<Move> = emptyList(),
    val lastMove: Move? = null,
    val feedbackMessage: String = "Encuentra la mejor jugada táctica.",
    val isErrorFeedback: Boolean = false,
    val progress: TacticsProgress = TacticsProgress()
)

data class DinoTacticsUiState(
    val tasks: List<DinoTaskIndexEntry> = emptyList(),
    val totalExercises: Int = 0,
    val selectedMode: DinoTacticsMode = DinoTacticsMode.COMPETITIVE,
    val activeTask: DinoTaskIndexEntry? = null,
    val exercises: List<DinoExercise> = emptyList(),
    val session: DinoTacticsSessionState? = null,
    val board: ChessBoard = ChessBoard.initial(),
    val flipped: Boolean = false,
    val moveStepIndex: Int = 0,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val pendingPromotionMoves: List<Move> = emptyList(),
    val lastMove: Move? = null,
    val hintFromSquare: Square? = null,
    val hintToSquare: Square? = null,
    val leaderboardTask: DinoTaskIndexEntry? = null,
    val leaderboardScope: DinoRankingScope = DinoRankingScope.GLOBAL,
    val leaderboardStatusText: String = ""
) {
    val currentExercise: DinoExercise?
        get() = session?.let { exercises.getOrNull(it.currentIndex) }
}

data class AcademyUiState(
    val module: AcademyModule = AcademyCatalog.modules.first(),
    val lesson: AcademyLesson = AcademyCatalog.modules.first().lessons.first(),
    val board: ChessBoard = ChessBoard.fromFen(AcademyCatalog.modules.first().lessons.first().fen).getOrThrow(),
    val flipped: Boolean = false,
    val stepIndex: Int = 0,
    val solved: Boolean = false,
    val showQuiz: Boolean = false,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val pendingPromotionMoves: List<Move> = emptyList(),
    val lastMove: Move? = null,
    val hintFromSquare: Square? = null,
    val hintToSquare: Square? = null,
    val feedbackMessage: String = "Realiza la jugada indicada sobre el tablero.",
    val isError: Boolean = false
)

data class AnalysisUiState(
    val record: SavedGameRecord? = null,
    val sanMoves: List<String> = emptyList(),
    val currentPly: Int = 0,
    val board: ChessBoard = ChessBoard.initial(),
    val lastMove: Move? = null,
    val evaluating: Boolean = false,
    val evalCentipawnsWhite: Int? = null,
    val evalMateWhite: Int? = null,
    val evalBestMoveSan: String? = null,
    val reviewSummary: GameReviewSummary? = null,
    val reviewing: Boolean = false,
    val reviewProgressCurrent: Int = 0,
    val reviewProgressTotal: Int = 0,
    val coachExplanation: CoachErrorExplanation? = null,
    val coachExplanationPly: Int? = null
)

data class UpdaterUiState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String = "Listo para comprobar actualizaciones en GitHub Releases.",
    val availableRelease: ReleaseUpdateInfo? = null,
    val needsUnknownSourcesPermission: Boolean = false
)

class ChessVoiceController(
    context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val persistDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val prefsStore = FileAppPreferencesStore(File(appContext.filesDir, "preferences.json"))
    private val activeSessionStore = FileActiveSessionStore(File(appContext.filesDir, "active_session.json"))
    private val savedGamesStore = FileSavedGamesStore(File(appContext.filesDir, "saved_games.json"))
    private val tacticsProgressStore = FileTacticsProgressStore(File(appContext.filesDir, "tactics_progress.json"))
    private val statsStore = FileUserTrainingStatsStore(File(appContext.filesDir, "training_stats.json"))
    private val coachProgressStore = FileCoachProgressStore(File(appContext.filesDir, "coach_progress_v1.json"))
    private val academyProgressStore = FileAcademyProgressStore(File(appContext.filesDir, "academy_progress_v1.json"))
    private val dinoTacticsStore = FileDinoTacticsStore(File(appContext.filesDir, "dino_tactics_progress_v1.json"))
    private val playerProfileStore = FilePlayerProfileStore(File(appContext.filesDir, "player_profile_v1.json"))
    private val dinoLeaderboardClient = com.chessvoice.app.core.tactics.DinoLeaderboardClient()
    private val secureTokenStore = com.chessvoice.app.core.auth.SecureGoogleTokenStore(appContext)
    private val cloudSyncManager = CloudProgressSyncManager(
        transport = com.chessvoice.app.core.sync.CloudSyncHttpTransport(),
        initialLastSyncEpochMs = secureTokenStore.loadLastSyncEpochMs(),
        sessionDeviceId = secureTokenStore.getOrCreateSessionDeviceId()
    )
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = cloudSyncManager.status
    private var cloudPushJob: Job? = null
    private var lastAutoPullEpochMs: Long = 0L

    private val initialLoadedPrefs = prefsStore.load()
    val backgroundMusicManager = com.chessvoice.app.core.audio.BackgroundMusicManager(
        context = appContext,
        onTrackAutoAdvanced = { nextTrackId ->
            updatePreferences { it.copy(backgroundMusicTrackId = nextTrackId) }
        }
    )
    private var appInForegroundForMusic: Boolean = true
    val healthMonitor = AndroidDeviceHealthMonitor(appContext)
    val resourceManager = AppResourceManager(
        healthMonitor = healthMonitor,
        initialMode = initialLoadedPrefs.performanceMode,
        initialCustomLimits = initialLoadedPrefs.customPerformanceLimits
    )
    val resourceSnapshot: StateFlow<ResourceManagerSnapshot> = resourceManager.snapshot

    val engineGateway = HybridAndroidEngineGateway(
        context = appContext,
        resourceManager = resourceManager
    )
    private val openingRepository = AndroidSqliteOpeningRepository(
        context = appContext,
        resourceManager = resourceManager
    )
    private val personalitySelector = EngineBackedPersonalitySelector(
        engineGateway = engineGateway,
        openingRepository = openingRepository
    )
    val pronunciationLearner = LocalPronunciationLearner(File(appContext.filesDir, "voice_pronunciation_profile.json"))
    val calibrationProfileStore = FileVoiceCalibrationProfileStore(File(appContext.filesDir, "voice_calibration_profile_v1.tsv"))
    private val _calibrationProfile = MutableStateFlow(calibrationProfileStore.load())
    val calibrationProfile: StateFlow<VoiceCalibrationProfile> = _calibrationProfile.asStateFlow()
    private val guidedCalibrationObservations = ArrayList<CalibrationSampleObservation>(28)
    val updater = GitHubReleaseUpdater(appContext)
    val voiceBridge = AndroidVoiceBridge(
        context = appContext,
        resourceManager = resourceManager
    ) { hypotheses ->
        handleSpokenHypotheses(hypotheses)
    }
    val soundManager = BoardSoundManager(appContext) { guardMs ->
        voiceBridge.notifyBoardSoundPlayed(guardMs)
    }
    val voiceCuePlayer = VoiceCuePlayer(appContext) { cueMs ->
        voiceBridge.notifyBoardSoundPlayed(cueMs)
    }

    init {
        voiceBridge.onListenReadyCueRequested = {
            if (_preferences.value.playListenReadyCue) {
                voiceCuePlayer.playListenReadyCue()
            }
        }
    }

    private var engineByPly: Map<Int, String> = emptyMap()
    private val clockSnapshotsByPly = HashMap<Int, ClockUiState>()
    private val redoStack = ArrayDeque<Move>()
    private var pendingConfirmation: PendingVoiceConfirmation? = null
    private var lastHeardBeforeUndoOrCorrection: String? = null
    private var lastRetryContext: Triple<String, String, Long>? = null // (heardRaw, gameId, timestampMs)
    private var lastUserMoveSpokenByVoice: Boolean = false
    private fun lastSourceName(): String =
        engineByPly.maxByOrNull { it.key }?.value?.let(::sourceDisplayName) ?: engineGateway.engineDisplayName

    private var activeGame: ChessGame = ChessGame.newGame().getOrThrow()
    private var tacticsGame: ChessGame = ChessGame.newGame(BuiltInTacticsPack.puzzles.first().fen).getOrThrow()
    private var analysisFullGame: ChessGame? = null
    private var matchStartedAtMs: Long = 0L
    private var recordedOutcomeForGameId: String? = null

    private var engineJob: Job? = null
    private var hintJob: Job? = null
    private var analysisJob: Job? = null
    private var reviewJob: Job? = null
    private var tacticsReplyJob: Job? = null
    private var dinoTimerJob: Job? = null
    private var dinoReplyJob: Job? = null
    private var dinoTimerPausedByDialog: Boolean = false
    private var dinoAppPaused: Boolean = false
    private var prefsSaveJob: Job? = null
    private var clockJob: Job? = null
    private var physicalModeEnteredAtMs: Long? = null

    private val _screen = MutableStateFlow(AppScreen.MENU)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _preferences = MutableStateFlow(initialLoadedPrefs)
    val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    private val _setupConfig = MutableStateFlow(
        NewGameConfig(
            thinkingTimeMs = _preferences.value.defaultThinkingTimeMs,
            continuousVoiceEnabled = _preferences.value.defaultVoiceInputMode == VoiceInputMode.AUTO_ON_USER_TURN
        )
    )
    val setupConfig: StateFlow<NewGameConfig> = _setupConfig.asStateFlow()

    private val _savedGames = MutableStateFlow<List<SavedGameRecord>>(emptyList())
    val savedGames: StateFlow<List<SavedGameRecord>> = _savedGames.asStateFlow()

    private val _stats = MutableStateFlow(UserTrainingStats())
    val stats: StateFlow<UserTrainingStats> = _stats.asStateFlow()

    private val _coachProgress = MutableStateFlow(CoachProgressState())
    val coachProgress: StateFlow<CoachProgressState> = _coachProgress.asStateFlow()

    private val _academyProgress = MutableStateFlow(AcademyProgressState())
    val academyProgress: StateFlow<AcademyProgressState> = _academyProgress.asStateFlow()

    private val _academyState = MutableStateFlow(AcademyUiState())
    val academyState: StateFlow<AcademyUiState> = _academyState.asStateFlow()

    private val _dinoTacticsProgress = MutableStateFlow(DinoTacticsProgressState())
    val dinoTacticsProgress: StateFlow<DinoTacticsProgressState> = _dinoTacticsProgress.asStateFlow()

    private val _playerProfile = MutableStateFlow(PlayerProfileState())
    val playerProfile: StateFlow<PlayerProfileState> = _playerProfile.asStateFlow()

    private val _editingExistingProfile = MutableStateFlow(false)
    val editingExistingProfile: StateFlow<Boolean> = _editingExistingProfile.asStateFlow()

    private val _dinoTacticsState = MutableStateFlow(DinoTacticsUiState())
    val dinoTacticsState: StateFlow<DinoTacticsUiState> = _dinoTacticsState.asStateFlow()

    private val _gameState = MutableStateFlow(GameUiState(engineDisplayName = engineGateway.currentDiagnostics().engineIdName))
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _clockState = MutableStateFlow(ClockUiState())
    val clockState: StateFlow<ClockUiState> = _clockState.asStateFlow()

    private val _engineDiagnostics = MutableStateFlow(engineGateway.currentDiagnostics())
    val engineDiagnostics: StateFlow<EngineRuntimeDiagnostics> = _engineDiagnostics.asStateFlow()

    private val _tacticsState = MutableStateFlow(TacticsUiState())
    val tacticsState: StateFlow<TacticsUiState> = _tacticsState.asStateFlow()

    private val _coordinatesState = MutableStateFlow(CoordinatesUiState(targetSquare = Square(Random.nextInt(64))))
    val coordinatesState: StateFlow<CoordinatesUiState> = _coordinatesState.asStateFlow()

    private val _analysisState = MutableStateFlow(AnalysisUiState())
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _updaterState = MutableStateFlow(UpdaterUiState())
    val updaterState: StateFlow<UpdaterUiState> = _updaterState.asStateFlow()

    private val _calibrationState = MutableStateFlow(VoiceCalibrationUiState())
    val calibrationState: StateFlow<VoiceCalibrationUiState> = _calibrationState.asStateFlow()

    private val _voiceLabState = MutableStateFlow(VoiceLabUiState())
    val voiceLabState: StateFlow<VoiceLabUiState> = _voiceLabState.asStateFlow()

    val pipelineTraces: StateFlow<List<AsrPipelineTraceEntry>> = voiceBridge.pipelineTraces
    val voiceFailureCount: StateFlow<Int> = voiceBridge.voiceFailureCount
    val voiceFailureSessionSummary: StateFlow<VoiceFailureSessionSummary> = voiceBridge.voiceFailureSessionSummary
    val neuralPackState: StateFlow<NeuralVoicePackState> = voiceBridge.neuralPackState
    val neuralPackStates: StateFlow<Map<String, NeuralVoicePackState>> = voiceBridge.neuralPackStates
    val activeNeuralVoiceId: StateFlow<String> = voiceBridge.activeNeuralVoiceId
    private var voiceLabBenchmarkJob: Job? = null

    private val _learnedEntries = MutableStateFlow(pronunciationLearner.allEntries())
    val learnedEntries: StateFlow<List<LearnedPronunciationEntry>> = _learnedEntries.asStateFlow()

    private val _recurringConfusions = MutableStateFlow(pronunciationLearner.topRecurringConfusions())
    val recurringConfusions: StateFlow<List<RecurringConfusionSummary>> = _recurringConfusions.asStateFlow()

    val voiceState: StateFlow<VoiceBridgeState> = voiceBridge.state
    val audioDiagnostics: StateFlow<AudioPipelineDiagnostics> = voiceBridge.audioDiagnostics
    val voiceRuntimeDiagnostics: StateFlow<com.chessvoice.core.voice.VoiceRuntimeDiagnostics> = voiceBridge.runtimeDiagnostics

    private val _permissionStatus = MutableStateFlow(VoicePermissionAssistant.checkStatus(appContext))
    val permissionStatus: StateFlow<VoicePermissionStatus> = _permissionStatus.asStateFlow()

    fun refreshVoicePermissionStatus() {
        _permissionStatus.value = VoicePermissionAssistant.checkStatus(appContext)
    }

    fun buildAppNotificationSettingsIntent(): Intent =
        VoicePermissionAssistant.buildAppNotificationSettingsIntent(appContext)

    fun buildAppDetailsSettingsIntent(): Intent =
        VoicePermissionAssistant.buildAppDetailsSettingsIntent(appContext)

    private fun refreshLearnedProfileFlows() {
        val entries = pronunciationLearner.allEntries()
        _learnedEntries.value = entries
        _recurringConfusions.value = pronunciationLearner.topRecurringConfusions()
        _gameState.value = _gameState.value.copy(learnedCorrectionsCount = entries.size)
    }

    /**
     * Regla oficial AUT-CHESSVOICE-12B Sección 4:
     * - Tablero digital: anuncio hablado DESACTIVADO por defecto (opcional desde Ajustes).
     * - Tablero físico y Partida a ciegas: anuncio hablado ACTIVO por defecto.
     */
    private fun shouldSpeakMovesInModality(modality: TrainingModality): Boolean {
        val prefs = _preferences.value
        if (!prefs.ttsEnabled) return false
        return when (modality) {
            TrainingModality.DIGITAL_BOARD -> prefs.digitalBoardVoiceAnnouncements
            TrainingModality.PHYSICAL_BOARD_VOICE,
            TrainingModality.BLINDFOLD_VOICE,
            TrainingModality.PERSONALITIES_PRACTICE -> true
        }
    }

    init {
        applyPreferencesToVoice(_preferences.value)
        val initSourceMode = com.chessvoice.core.data.MusicSourceMode.fromKey(_preferences.value.musicSourceMode)
        val initFolderUri = _preferences.value.customMusicFolderUri
        if (!initFolderUri.isNullOrBlank()) {
            scope.launch {
                val scan = com.chessvoice.app.core.audio.CustomMusicFolderManager.scanFolder(appContext, initFolderUri)
                backgroundMusicManager.setCustomFolderTracks(scan.tracks)
            }
        }
        backgroundMusicManager.updateState(
            enabled = _preferences.value.backgroundMusicEnabled,
            appInForeground = true,
            voicePipelineState = voiceBridge.state.value.pipelineState,
            trackId = _preferences.value.backgroundMusicTrackId,
            order = com.chessvoice.core.data.MusicPlaybackOrder.fromKey(_preferences.value.backgroundMusicOrder),
            sourceMode = initSourceMode
        )
        scope.launch {
            voiceBridge.state.collect { st ->
                backgroundMusicManager.updateState(
                    enabled = _preferences.value.backgroundMusicEnabled,
                    appInForeground = appInForegroundForMusic,
                    voicePipelineState = st.pipelineState,
                    trackId = _preferences.value.backgroundMusicTrackId,
                    order = com.chessvoice.core.data.MusicPlaybackOrder.fromKey(_preferences.value.backgroundMusicOrder),
                    sourceMode = com.chessvoice.core.data.MusicSourceMode.fromKey(_preferences.value.musicSourceMode)
                )
            }
        }
        // AUT-CHESSVOICE-12C (low-end first): arranque frío instantáneo en hilo principal (< 16 ms).
        // NO arrancar Stockfish 19, Rodent IV, SHA-256 NNUE ni Vosk al abrir Inicio.
        // Cargar discos locales y sensores térmicos/batería de forma asíncrona en Dispatchers.IO.
        // AUT-CHESSVOICE-12J: si la preferencia anterior apuntaba a Moonshine, normalizar a Vosk.
        if (_preferences.value.selectedAsrEngineKey != AsrEngineId.VOSK_SMALL_ES.storageKey) {
            updatePreferences { it.copy(selectedAsrEngineKey = AsrEngineId.VOSK_SMALL_ES.storageKey) }
        }
        hydrateLocalStateAsync()
        scheduleDeferredAutoUpdateCheck()
    }

    private fun hydrateLocalStateAsync() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val games = runCatching { savedGamesStore.listAll() }.getOrDefault(emptyList())
                val stats = runCatching { statsStore.load() }.getOrDefault(UserTrainingStats())
                val activeSnap = runCatching { activeSessionStore.load() }.getOrNull()
                val tacticsProg = runCatching { tacticsProgressStore.load() }.getOrDefault(TacticsProgress())
                val coachProg = runCatching { coachProgressStore.load() }.getOrDefault(CoachProgressState())
                val academyProg = runCatching { academyProgressStore.load() }.getOrDefault(AcademyProgressState())
                val dinoProg = runCatching { dinoTacticsStore.load() }.getOrDefault(DinoTacticsProgressState())
                val playerProf = runCatching { playerProfileStore.load().ensurePlayerId(dinoProg.playerId) }.getOrDefault(PlayerProfileState().ensurePlayerId(dinoProg.playerId))
                runCatching { healthMonitor.refresh() }
                QuadLoaded(games, stats, activeSnap, tacticsProg, coachProg, academyProg, dinoProg, playerProf)
            }
            _savedGames.value = loaded.games
            _stats.value = loaded.stats
            _coachProgress.value = loaded.coachProg
            _academyProgress.value = loaded.academyProg
            _dinoTacticsProgress.value = loaded.dinoProg
            _dinoTacticsState.value = _dinoTacticsState.value.copy(
                leaderboardScope = loaded.dinoProg.resolvedLeaderboardScope()
            )
            _playerProfile.value = loaded.playerProf
            val loadedHasToken = withContext(Dispatchers.IO) { secureTokenStore.hasToken() }
            cloudSyncManager.setSignedIn(loadedHasToken)
            // AUT-CHESSVOICE-28: usuarios con Google entran directo al menú; invitados ven la bienvenida amable.
            if (loaded.playerProf.shouldShowWelcomePromptOnLaunch(loadedHasToken) && _screen.value == AppScreen.MENU) {
                _editingExistingProfile.value = false
                _screen.value = AppScreen.PLAYER_ONBOARDING
            }
            loaded.activeSnap?.let { restoreActiveSessionFromSnapshot(it) }
            initTacticsStateFromProgress(loaded.tacticsProg)
        }
    }

    private data class QuadLoaded(
        val games: List<SavedGameRecord>,
        val stats: UserTrainingStats,
        val activeSnap: ActiveSessionSnapshot?,
        val tacticsProg: TacticsProgress,
        val coachProg: CoachProgressState,
        val academyProg: AcademyProgressState,
        val dinoProg: DinoTacticsProgressState,
        val playerProf: PlayerProfileState
    )

    private fun scheduleDeferredAutoUpdateCheck() {
        scope.launch {
            delay(4_500L)
            maybeAutoCheckUpdates()
        }
    }

    fun navigateTo(target: AppScreen) {
        flushPhysicalBoardDurationIfLeaving(target)
        val isPlayScreen = target == AppScreen.GAME || target == AppScreen.PHYSICAL_BOARD || target == AppScreen.BLINDFOLD
        val leavingEngineScreen = !isPlayScreen && target != AppScreen.HISTORY
        if (target != AppScreen.HISTORY) {
            analysisJob?.cancel()
            analysisJob = null
            reviewJob?.cancel()
            reviewJob = null
        }
        if (!isPlayScreen) {
            hintJob?.cancel()
            hintJob = null
            invalidatePendingConfirmation()
            stopBackgroundVoiceContinuity()
            if (_gameState.value.engineThinking) {
                engineJob?.cancel()
                engineJob = null
                engineGateway.stopSearch()
                _gameState.value = _gameState.value.copy(engineThinking = false)
            }
        } else if (target == AppScreen.GAME) {
            // Tablero digital conserva su comportamiento original y nunca mantiene el servicio de micrófono en segundo plano
            stopBackgroundVoiceContinuity()
        }
        if (target != AppScreen.TACTICS) {
            tacticsReplyJob?.cancel()
            tacticsReplyJob = null
        }
        if (target != AppScreen.DINO_TACTICS) {
            dinoTimerJob?.cancel()
            dinoTimerJob = null
            dinoReplyJob?.cancel()
            dinoReplyJob = null
        }

        _screen.value = target
        if (target in setOf(
                AppScreen.MATCH_SETUP,
                AppScreen.PHYSICAL_BOARD,
                AppScreen.TWO_PLAYER_MATCH,
                AppScreen.ONLINE_CHALLENGE_MATCH,
                AppScreen.BLINDFOLD,
                AppScreen.DINO_TACTICS,
                AppScreen.TACTICS,
                AppScreen.COORDINATES,
                AppScreen.ACADEMY_LESSON,
                AppScreen.HISTORY
            )
        ) {
            val nextPrefs = _preferences.value.recordSectionUsage(target.name)
            _preferences.value = nextPrefs
            prefsSaveJob?.cancel()
            prefsSaveJob = scope.launch(persistDispatcher) {
                delay(1_500L)
                runCatching { prefsStore.save(nextPrefs) }
            }
        }
        val voiceScreenActive = target == AppScreen.GAME ||
            target == AppScreen.PHYSICAL_BOARD ||
            target == AppScreen.BLINDFOLD ||
            target == AppScreen.TACTICS ||
            target == AppScreen.COORDINATES ||
            target == AppScreen.VOICE_CALIBRATION
        resourceManager.onScreenChanged(
            engineScreenActive = !leavingEngineScreen,
            physicalBoardActive = target == AppScreen.PHYSICAL_BOARD || target == AppScreen.BLINDFOLD,
            voiceScreenActive = voiceScreenActive
        )

        when (target) {
            AppScreen.GAME, AppScreen.PHYSICAL_BOARD, AppScreen.BLINDFOLD -> {
                soundManager.ensurePreloadedAsync()
                val needsVoiceNow = target == AppScreen.PHYSICAL_BOARD ||
                    target == AppScreen.BLINDFOLD ||
                    voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
                if (needsVoiceNow) {
                    voiceBridge.ensureVoskReadyIfNeeded()
                }
                if (shouldSpeakMovesInModality(_gameState.value.modality)) {
                    voiceBridge.ensureTtsReadyIfNeeded()
                }
                if (target == AppScreen.PHYSICAL_BOARD || target == AppScreen.BLINDFOLD) {
                    physicalModeEnteredAtMs = System.currentTimeMillis()
                }
                syncVoiceContextForCurrentScreen()
                if (!_gameState.value.isGameOver &&
                    !_gameState.value.isGamePaused &&
                    _gameState.value.board.sideToMove != _gameState.value.userColor &&
                    !_gameState.value.engineThinking
                ) {
                    triggerEngineMove()
                }
                if (!_gameState.value.isGamePaused) {
                    startClockIfNeeded()
                }
            }
            AppScreen.TACTICS -> {
                stopClock()
                soundManager.ensurePreloadedAsync()
                if (_preferences.value.ttsEnabled) voiceBridge.ensureTtsReadyIfNeeded()
                if (voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
                    voiceBridge.ensureVoskReadyIfNeeded()
                }
                syncVoiceContextForCurrentScreen()
            }
            AppScreen.COORDINATES -> {
                stopClock()
                if (_preferences.value.ttsEnabled) voiceBridge.ensureTtsReadyIfNeeded()
                if (voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
                    voiceBridge.ensureVoskReadyIfNeeded()
                }
                syncVoiceContextForCurrentScreen()
            }
            AppScreen.SETTINGS -> {
                stopClock()
                voiceBridge.stopListening()
                voiceBridge.ensureTtsReadyIfNeeded()
                soundManager.ensurePreloadedAsync()
                refreshLearnedProfileFlows()
            }
            AppScreen.HISTORY -> {
                stopClock()
                voiceBridge.stopListening()
                if (_analysisState.value.record == null && _savedGames.value.isNotEmpty()) {
                    openGameForAnalysis(_savedGames.value.first())
                }
            }
            else -> {
                stopClock()
                voiceBridge.stopListening()
            }
        }
    }

    fun openMatchSetup(
        personalityId: String? = null,
        physicalBoardMode: Boolean? = null,
        blindfoldMode: Boolean? = null
    ) {
        val current = _setupConfig.value
        val nextBlindfold = blindfoldMode ?: if (physicalBoardMode == true) false else current.blindfoldMode
        val nextPhysical = physicalBoardMode ?: if (blindfoldMode == true) false else current.physicalBoardMode
        _setupConfig.value = current.copy(
            personalityId = personalityId ?: current.personalityId,
            physicalBoardMode = nextPhysical,
            blindfoldMode = nextBlindfold,
            continuousVoiceEnabled = if (nextPhysical || nextBlindfold) true else current.continuousVoiceEnabled,
            thinkingTimeMs = _preferences.value.defaultThinkingTimeMs
        )
        navigateTo(AppScreen.MATCH_SETUP)
    }

    fun updateSetupConfig(transform: (NewGameConfig) -> NewGameConfig) {
        _setupConfig.value = transform(_setupConfig.value)
    }

    fun selectOpponentAndOpenSetup(profile: PersonalityProfile) {
        val tier = DifficultyLevels30.closestForElo(profile.targetElo)
        _setupConfig.value = _setupConfig.value.copy(
            personalityId = profile.id,
            selectedLevel = tier.level
        )
        navigateTo(AppScreen.MATCH_SETUP)
    }

    fun selectOpponentTierAndOpenSetup(tier: DifficultyTier30) {
        _setupConfig.value = _setupConfig.value.copy(
            selectedLevel = tier.level,
            personalityId = tier.recommendedPersonalityId,
            thinkingTimeMs = tier.moveTimeMs
        )
        navigateTo(AppScreen.MATCH_SETUP)
    }

    fun toggleThemeMode() {
        updatePreferences { prefs ->
            val current = prefs.resolvedAppTheme()
            prefs.withSelectedAppTheme(if (current.isDark) AppThemeCatalog.DEFAULT_LIGHT_THEME_ID else AppThemeCatalog.DEFAULT_DARK_THEME_ID)
        }
    }

    fun toggleBackgroundMusic() {
        updatePreferences { prefs ->
            val next = !prefs.backgroundMusicEnabled
            backgroundMusicManager.updateState(
                enabled = next,
                appInForeground = appInForegroundForMusic,
                voicePipelineState = voiceBridge.state.value.pipelineState
            )
            prefs.copy(backgroundMusicEnabled = next)
        }
    }

    fun startNewGame(config: NewGameConfig) {
        engineJob?.cancel()
        hintJob?.cancel()
        analysisJob?.cancel()
        engineGateway.stopSearch()
        stopClock()

        val chosenTier = config.resolvedTier
        val personality = chosenTier.toPersonalityProfile(BuiltInPersonalities.findById(config.personalityId))
        val resolvedColor = when (config.colorChoice) {
            ColorChoice.WHITE -> Color.WHITE
            ColorChoice.BLACK -> Color.BLACK
            ColorChoice.RANDOM -> if (Random.nextBoolean()) Color.WHITE else Color.BLACK
        }
        val initialMs = config.initialMinutes.coerceIn(1, 120) * 60_000L
        val voiceMode = if (config.continuousVoiceEnabled) {
            VoiceInputMode.AUTO_ON_USER_TURN
        } else {
            VoiceInputMode.MANUAL_PUSH_TO_TALK
        }

        activeGame = ChessGame.newGame().getOrThrow()
        engineByPly = emptyMap()
        clockSnapshotsByPly.clear()
        redoStack.clear()
        pendingConfirmation = null
        lastHeardBeforeUndoOrCorrection = null
        lastUserMoveSpokenByVoice = false
        voiceBridge.clearDuplicateGuard()
        voiceBridge.failureReportLog.startNewSession()
        voiceBridge.setInputMode(voiceMode)
        soundManager.ensurePreloadedAsync()
        voiceCuePlayer.ensurePreloadedAsync()
        matchStartedAtMs = System.currentTimeMillis()
        recordedOutcomeForGameId = null

        val newId = "game_${UUID.randomUUID().toString().take(8)}"
        val modality = config.selectedModality
        if (modality == TrainingModality.DIGITAL_BOARD) {
            stopBackgroundVoiceContinuity()
        }
        val keepBgContinuity = _gameState.value.backgroundContinuityActive &&
            (modality == TrainingModality.PHYSICAL_BOARD_VOICE || modality == TrainingModality.BLINDFOLD_VOICE)

        val activeProCfg = com.chessvoice.core.data.ActiveSessionProClockHolder.pendingSetupProConfig
        val resolvedInitialMs = if (config.timeControlEnabled) {
            com.chessvoice.core.data.SessionProClockBridge.resolveInitialBaseMs(initialMs, activeProCfg)
        } else {
            initialMs
        }
        com.chessvoice.core.data.ActiveSessionProClockHolder.resetActiveGame(activeProCfg, SystemClock.elapsedRealtime())
        _setupConfig.value = config.copy(selectedLevel = chosenTier.level)
        val startClock = ClockUiState(resolvedInitialMs, resolvedInitialMs)
        clockSnapshotsByPly[0] = startClock
        _clockState.value = startClock
        _gameState.value = GameUiState(
            gameId = newId,
            title = "Contra ${chosenTier.avatarName}",
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = activeGame.status(),
            moveHistorySan = emptyList(),
            lastMove = null,
            lastSpokenAnnouncement = "",
            lastMachineMoveAnnouncement = "",
            lastMachineMoveSan = "",
            userColor = resolvedColor,
            flipped = resolvedColor == Color.BLACK,
            personality = personality,
            difficultyTier = chosenTier,
            thinkingTimeMs = config.thinkingTimeMs.coerceIn(150L, 4000L),
            engineThinking = false,
            engineDisplayName = engineGateway.engineDisplayName,
            timeControlEnabled = config.timeControlEnabled,
            clockConfig = PersistedClockConfig(config.initialMinutes, config.incrementSeconds),
            whiteRemainingMs = resolvedInitialMs,
            blackRemainingMs = resolvedInitialMs,
            timeoutWinner = null,
            modality = modality,
            hasActiveGame = true,
            isGamePaused = false,
            pendingConfirmationPrompt = null,
            sessionChessErrors = 0,
            sessionRecognitionErrors = 0,
            learnedCorrectionsCount = pronunciationLearner.allEntries().size,
            showPositionOverlay = false,
            backgroundContinuityActive = keepBgContinuity,
            feedbackBanner = when {
                modality == TrainingModality.BLINDFOLD_VOICE && resolvedColor == Color.WHITE ->
                    "Modo a ciegas activo. Juegas con blancas. Dicta tu primera jugada."
                resolvedColor == Color.WHITE ->
                    "Tu turno con blancas. Toca el tablero o pulsa el micrófono."
                else ->
                    "Juegas con negras. ${chosenTier.avatarName} realiza la primera jugada…"
            }
        )
        if (keepBgContinuity) {
            VoiceMatchForegroundService.update(appContext)
        }

        persistActiveSession()
        val destScreen = when (modality) {
            TrainingModality.BLINDFOLD_VOICE -> AppScreen.BLINDFOLD
            TrainingModality.PHYSICAL_BOARD_VOICE -> AppScreen.PHYSICAL_BOARD
            else -> AppScreen.GAME
        }
        if (destScreen == AppScreen.PHYSICAL_BOARD || destScreen == AppScreen.BLINDFOLD) {
            physicalModeEnteredAtMs = System.currentTimeMillis()
        }
        _screen.value = destScreen
        val willSpeakIntro = resolvedColor == Color.WHITE && shouldSpeakMovesInModality(modality)
        if (destScreen == AppScreen.PHYSICAL_BOARD || destScreen == AppScreen.BLINDFOLD ||
            voiceMode == VoiceInputMode.AUTO_ON_USER_TURN
        ) {
            voiceBridge.ensureVoskReadyIfNeeded()
        }
        if (shouldSpeakMovesInModality(modality)) {
            voiceBridge.ensureTtsReadyIfNeeded()
        }
        resourceManager.onScreenChanged(
            engineScreenActive = true,
            physicalBoardActive = destScreen == AppScreen.PHYSICAL_BOARD || destScreen == AppScreen.BLINDFOLD,
            voiceScreenActive = true
        )
        syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeakIntro)
        startClockIfNeeded()

        if (resolvedColor == Color.BLACK) {
            triggerEngineMove()
        } else if (shouldSpeakMovesInModality(modality)) {
            voiceBridge.speak("Listo.")
        }
    }

    fun resumeActiveGame(forcePhysicalBoard: Boolean = false) {
        if (!_gameState.value.hasActiveGame) {
            openMatchSetup(physicalBoardMode = forcePhysicalBoard)
            return
        }
        val target = when {
            forcePhysicalBoard -> AppScreen.PHYSICAL_BOARD
            _gameState.value.modality == TrainingModality.BLINDFOLD_VOICE -> AppScreen.BLINDFOLD
            _gameState.value.modality == TrainingModality.PHYSICAL_BOARD_VOICE -> AppScreen.PHYSICAL_BOARD
            else -> AppScreen.GAME
        }
        navigateTo(target)
    }

    fun loadSavedGame(record: SavedGameRecord) {
        engineJob?.cancel()
        hintJob?.cancel()
        analysisJob?.cancel()
        engineGateway.stopSearch()
        stopClock()

        val restored = record.snapshot.restoreGame().getOrNull() ?: return
        activeGame = restored
        engineByPly = record.snapshot.engineByPly
        redoStack.clear()
        pendingConfirmation = null
        lastHeardBeforeUndoOrCorrection = null
        voiceBridge.clearDuplicateGuard()
        val personality = BuiltInPersonalities.findById(record.snapshot.personalityId)
        voiceBridge.setInputMode(record.snapshot.voiceInputMode)
        matchStartedAtMs = System.currentTimeMillis()
        recordedOutcomeForGameId = if (activeGame.status().isGameOver) record.id else null

        _clockState.value = ClockUiState(record.snapshot.whiteRemainingMs, record.snapshot.blackRemainingMs)
        val (reconstructedText, reconstructedSan) = reconstructLastMachineMove(activeGame, record.snapshot.userColor)
        _gameState.value = GameUiState(
            gameId = record.id,
            title = record.title,
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = activeGame.status(),
            moveHistorySan = activeGame.history.map { it.san },
            lastMove = activeGame.history.lastOrNull()?.move,
            lastSpokenAnnouncement = reconstructedText,
            lastMachineMoveAnnouncement = reconstructedText,
            lastMachineMoveSan = reconstructedSan,
            userColor = record.snapshot.userColor,
            flipped = record.snapshot.boardFlipped,
            personality = personality,
            thinkingTimeMs = record.snapshot.thinkingTimeMs,
            engineThinking = false,
            engineDisplayName = lastSourceName(),
            timeControlEnabled = record.snapshot.timeControlEnabled,
            clockConfig = record.snapshot.clockConfig,
            whiteRemainingMs = record.snapshot.whiteRemainingMs,
            blackRemainingMs = record.snapshot.blackRemainingMs,
            modality = record.snapshot.modality,
            hasActiveGame = true,
            feedbackBanner = "Partida «${record.title}» cargada."
        )
        persistActiveSession()
        val target = when (record.snapshot.modality) {
            TrainingModality.BLINDFOLD_VOICE -> AppScreen.BLINDFOLD
            TrainingModality.PHYSICAL_BOARD_VOICE -> AppScreen.PHYSICAL_BOARD
            else -> AppScreen.GAME
        }
        navigateTo(target)
    }

    fun saveCurrentGameToLibrary(customTitle: String? = null) {
        val st = _gameState.value
        val snap = buildActiveSnapshot()
        val finalTitle = customTitle?.takeIf { it.isNotBlank() } ?: st.title
        val pgn = activeGame.toPgn(
            PgnHeaders(
                white = if (st.userColor == Color.WHITE) "Usuario" else st.difficultyTier.avatarName,
                black = if (st.userColor == Color.BLACK) "Usuario" else st.difficultyTier.avatarName
            )
        )
        val resultLabel = when {
            st.timeoutWinner != null -> if (st.timeoutWinner == st.userColor) "Victoria · Tiempo" else "Derrota · Tiempo"
            st.status is GameStatus.Checkmate -> if (st.status.winner == st.userColor) "Victoria · 1-0" else "Derrota · 0-1"
            st.status.isGameOver -> "Tablas · 1/2-1/2"
            else -> "En curso"
        }
        val record = SavedGameRecord(
            id = st.gameId,
            title = finalTitle,
            personalityName = st.difficultyTier.let { "${it.avatarName} · ${it.displayLabel}" },
            snapshot = snap.copy(title = finalTitle),
            pgn = pgn,
            moveCount = activeGame.history.size,
            resultLabel = resultLabel,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        savedGamesStore.saveOrUpdate(record)
        _savedGames.value = savedGamesStore.listAll()
        _gameState.value = st.copy(
            title = finalTitle,
            feedbackBanner = "Partida guardada correctamente.",
            isFeedbackError = false
        )
        persistActiveSession()
    }

    fun saveCustomRecordToLibrary(record: SavedGameRecord) {
        savedGamesStore.saveOrUpdate(record)
        _savedGames.value = savedGamesStore.listAll()
    }

    fun openCustomRecordForAnalysis(record: SavedGameRecord) {
        saveCustomRecordToLibrary(record)
        openGameForAnalysis(record)
        navigateTo(AppScreen.HISTORY)
    }

    fun deleteSavedGame(id: String) {
        savedGamesStore.delete(id)
        _savedGames.value = savedGamesStore.listAll()
        if (_analysisState.value.record?.id == id) {
            val next = _savedGames.value.firstOrNull()
            if (next != null) openGameForAnalysis(next) else _analysisState.value = AnalysisUiState()
        }
    }

    // === ANÁLISIS REAL DE PARTIDAS GUARDADAS ===

    fun openGameForAnalysis(record: SavedGameRecord) {
        analysisJob?.cancel()
        reviewJob?.cancel()
        val restored = record.snapshot.restoreGame().getOrNull() ?: return
        analysisFullGame = restored
        val sanList = restored.history.map { it.san }
        val finalPly = sanList.size
        _analysisState.value = AnalysisUiState(
            record = record,
            sanMoves = sanList,
            currentPly = finalPly,
            board = restored.currentBoard.copy(),
            lastMove = restored.history.lastOrNull()?.move
        )
        evaluateCurrentAnalysisPosition()
    }

    /**
     * Guarda la partida finalizada (si aún no lo está), navega a Análisis y arranca la revisión completa.
     */
    fun analyzeActiveFinishedGame() {
        val st = _gameState.value
        saveCurrentGameToLibrary()
        val rec = _savedGames.value.firstOrNull { it.id == st.gameId } ?: _savedGames.value.firstOrNull()
        if (rec != null) {
            openGameForAnalysis(rec)
            navigateTo(AppScreen.HISTORY)
            startFullGameReview()
        } else {
            navigateTo(AppScreen.HISTORY)
        }
    }

    fun cancelGameReview() {
        reviewJob?.cancel()
        reviewJob = null
        _analysisState.value = _analysisState.value.copy(reviewing = false)
    }

    /**
     * Análisis completo jugada a jugada estilo Chess.com con progreso real, detección de libro
     * (`gm2001.bin` / `rodent.bin` / `repertoires_v1.db`), MultiPV=2 para `GREAT` y precisión %.
     */
    fun startFullGameReview() {
        val full = analysisFullGame ?: return
        val rec = _analysisState.value.record ?: return
        if (full.history.isEmpty()) return
        analysisJob?.cancel()
        reviewJob?.cancel()

        val total = full.history.size
        _analysisState.value = _analysisState.value.copy(
            reviewing = true,
            reviewProgressCurrent = 0,
            reviewProgressTotal = total,
            reviewSummary = null
        )

        reviewJob = scope.launch {
            val entries = mutableListOf<MoveReviewEntry>()
            val replay = ChessGame.newGame(full.initialFen).getOrNull() ?: return@launch
            val profile = BuiltInPersonalities.findById(rec.snapshot.personalityId)
            val evalCache = HashMap<Int, List<com.chessvoice.core.engine.EvaluatedLine>>()

            suspend fun evalAt(ply: Int, board: ChessBoard, uciHist: List<String>): List<com.chessvoice.core.engine.EvaluatedLine> {
                evalCache[ply]?.let { return it }
                if (board.legalMoves().isEmpty()) return emptyList()
                val lines = withContext(Dispatchers.Default) {
                    runCatching {
                        engineGateway.evaluateAnalysisPosition(
                            fen = board.toFen(),
                            config = EngineSearchConfig(
                                moveTimeMs = 180L,
                                multiPv = 2,
                                initialFen = full.initialFen,
                                historyUci = uciHist,
                                enginePreference = STOCKFISH_ID
                            )
                        )
                    }.getOrDefault(emptyList())
                }
                evalCache[ply] = lines
                return lines
            }

            for (i in 0 until total) {
                ensureActive()
                _analysisState.value = _analysisState.value.copy(
                    reviewProgressCurrent = i + 1,
                    reviewProgressTotal = total
                )
                val boardBefore = replay.currentBoard.copy()
                val move = full.history[i].move
                val uciHistBefore = full.history.take(i).map { it.move.toUci() }

                val bookMoves = if (i < 16 && full.initialFen == ChessBoard.INITIAL_FEN) {
                    runCatching { openingRepository.findCandidates(profile, boardBefore, uciHistBefore) }.getOrDefault(emptyList())
                } else emptyList()
                val isBook = bookMoves.any { it.uci.equals(move.toUci(), ignoreCase = true) }

                val beforeLines = if (isBook) emptyList() else evalAt(i, boardBefore, uciHistBefore)
                val played = replay.playMove(move) ?: break
                val boardAfter = replay.currentBoard.copy()
                val uciHistAfter = full.history.take(i + 1).map { it.move.toUci() }
                val afterStatus = replay.status()
                val (afterCpWhite, afterMateWhite) = when {
                    afterStatus is GameStatus.Checkmate -> {
                        val whiteWon = afterStatus.winner == Color.WHITE
                        null to (if (whiteWon) 1 else -1)
                    }
                    afterStatus.isGameOver -> 0 to null
                    isBook -> null to null
                    else -> {
                        val afterLines = evalAt(i + 1, boardAfter, uciHistAfter)
                        val topAfter = afterLines.firstOrNull()
                        val signAfter = if (boardAfter.sideToMove == Color.WHITE) 1 else -1
                        (topAfter?.centipawns?.let { it * signAfter }) to (topAfter?.mateIn?.let { it * signAfter })
                    }
                }

                entries.add(
                    GameReviewAnalyzer.classifyMove(
                        boardBefore = boardBefore,
                        playedMove = played.move,
                        isBookMove = isBook,
                        bestLineBefore = beforeLines.firstOrNull(),
                        secondLineBefore = beforeLines.getOrNull(1),
                        evalAfterCpWhite = afterCpWhite,
                        evalAfterMateWhite = afterMateWhite
                    )
                )
            }

            ensureActive()
            val detectedOpening = runCatching {
                com.chessvoice.app.core.personalities.LichessOpeningStore
                    .get(appContext)
                    .detectBySan(_analysisState.value.sanMoves)
            }.getOrNull()
            val summary = GameReviewAnalyzer.summarizeReview(
                rawEntries = entries,
                openingEco = detectedOpening?.eco.orEmpty(),
                openingName = detectedOpening?.name.orEmpty()
            )
            _analysisState.value = _analysisState.value.copy(
                reviewing = false,
                reviewProgressCurrent = total,
                reviewSummary = summary,
                coachExplanation = null,
                coachExplanationPly = null
            )

            // AUT-91: guardar errores (??, ?, ×) como ejercicios locales en «Partidas de jugadores»
            runCatching {
                val uciSeq = summary.entries.map { it.uci }
                val mistakes = com.chessvoice.app.core.tactics.PlayerMistakeExtractor.extractFromReview(
                    startingFen = full.initialFen,
                    movesUci = uciSeq,
                    entries = summary.entries,
                    gameTitle = rec.title
                )
                if (mistakes.isNotEmpty()) {
                    val added = com.chessvoice.core.data.PlayerMistakeTacticsStore(
                        java.io.File(appContext.filesDir, "player_mistakes_tactics_v1.json")
                    ).addMistakes(mistakes)
                    if (added > 0) scheduleCloudPushBestEffort()
                }
            }

            // AUT-CHESSVOICE-18: actualizar memoria persistente del Profesor de forma idempotente
            val userIsWhite = rec.snapshot.userColor == Color.WHITE
            val phaseReplay = ChessGame.newGame(full.initialFen).getOrNull()
            val phaseByPly = HashMap<Int, GamePhase>()
            val motifByPly = HashMap<Int, String>()
            if (phaseReplay != null) {
                for (i in 0 until summary.entries.size) {
                    val boardBefore = phaseReplay.currentBoard.copy()
                    val playedMove = full.history.getOrNull(i)?.move ?: break
                    val entry = summary.entries[i]
                    val phase = ChessCoachEngine.detectGamePhase(boardBefore, entry.moveNumber)
                    phaseByPly[entry.ply] = phase
                    if (entry.isWhite == userIsWhite && entry.classification in setOf(
                            MoveClassification.INACCURACY,
                            MoveClassification.MISTAKE,
                            MoveClassification.BLUNDER,
                            MoveClassification.MISS
                        )
                    ) {
                        val expl = ChessCoachEngine.explainMoveError(boardBefore, playedMove, entry)
                        motifByPly[entry.ply] = expl.motif.name
                    }
                    phaseReplay.playMove(playedMove)
                }
            }
            val userEntries = summary.entries.filter { it.isWhite == userIsWhite }
            val updatedCoach = _coachProgress.value.recordReviewedGame(
                gameId = rec.id,
                userEntries = userEntries,
                phaseByPly = phaseByPly,
                motifByPly = motifByPly
            )
            if (updatedCoach != _coachProgress.value) {
                _coachProgress.value = updatedCoach
                scope.launch(persistDispatcher) {
                    runCatching { coachProgressStore.save(updatedCoach) }
                }
                scheduleCloudPushBestEffort()
            }
        }
    }

    fun explainCurrentAnalysisMoveWithCoach() {
        val full = analysisFullGame ?: return
        val st = _analysisState.value
        val summary = st.reviewSummary ?: return
        val ply = st.currentPly
        val entry = summary.entryForPly(ply) ?: return
        val idx = ply - 1
        if (idx !in full.history.indices) return
        val replay = ChessGame.newGame(full.initialFen).getOrNull() ?: return
        for (i in 0 until idx) {
            replay.playMove(full.history[i].move) ?: return
        }
        val boardBefore = replay.currentBoard.copy()
        val playedMove = full.history[idx].move
        val explanation = ChessCoachEngine.explainMoveError(boardBefore, playedMove, entry)
        _analysisState.value = st.copy(
            coachExplanation = explanation,
            coachExplanationPly = ply
        )
    }

    fun speakCurrentCoachExplanation() {
        val st = _analysisState.value
        if (st.coachExplanation == null || st.coachExplanationPly != st.currentPly) {
            explainCurrentAnalysisMoveWithCoach()
        }
        val explanation = _analysisState.value.coachExplanation ?: return
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(explanation.voiceScriptEs, forceEvenIfDisabled = true)
    }

    fun buildCoachRecommendation(): CoachRecommendation {
        val prog = _coachProgress.value
        return ChessCoachEngine.buildRecommendation(
            overallAccuracy = prog.overallAccuracy,
            openingAccuracy = prog.openingAccuracy,
            middlegameAccuracy = prog.middlegameAccuracy,
            endgameAccuracy = prog.endgameAccuracy,
            topWeaknessMotifName = prog.topWeaknessMotifName,
            currentEstimatedElo = _stats.value.currentEstimatedElo
        )
    }

    fun speakCoachSummary() {
        val rec = buildCoachRecommendation()
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(rec.voiceSummaryEs, forceEvenIfDisabled = true)
    }

    // === ACADEMIA DE AJEDREZ (7 MÓDULOS · 100 % OFFLINE, AUT-CHESSVOICE-19) ===

    fun openAcademyModule(moduleId: String) {
        val module = AcademyCatalog.moduleById(moduleId) ?: return
        val progress = _academyProgress.value
        val firstPending = module.lessons.firstOrNull { it.id !in progress.completedLessonIds }
            ?: module.lessons.first()
        loadAcademyLesson(module, firstPending)
        navigateTo(AppScreen.ACADEMY_LESSON)
    }

    private fun loadAcademyLesson(module: AcademyModule, lesson: AcademyLesson) {
        val board = ChessBoard.fromFen(lesson.fen).getOrNull() ?: ChessBoard.initial()
        val flipped = board.sideToMove == Color.BLACK
        _academyState.value = AcademyUiState(
            module = module,
            lesson = lesson,
            board = board,
            flipped = flipped,
            stepIndex = 0,
            solved = false,
            showQuiz = false,
            feedbackMessage = "Objetivo: ${lesson.summary} Realiza la jugada en el tablero.",
            isError = false
        )
    }

    fun onAcademySquareClicked(square: Square) {
        val st = _academyState.value
        if (st.solved || st.showQuiz) return
        val sel = st.selectedSquare
        if (sel != null && square in st.legalTargets) {
            attemptAcademyMove(sel, square)
            return
        }
        val piece = st.board.pieceAt(square)
        if (piece != null && piece.color == st.board.sideToMove) {
            val targets = st.board.legalMovesFrom(square).map { it.to }.toSet()
            _academyState.value = st.copy(
                selectedSquare = square,
                legalTargets = targets,
                pendingPromotionMoves = emptyList()
            )
            return
        }
        if (sel == null && _preferences.value.oneTapSmartMove) {
            when (val res = OneTapMoveResolver.resolve(st.board, square, selectedSquare = sel)) {
                is OneTapMoveResult.SingleMove -> {
                    applyAcademyMove(res.move)
                    return
                }
                is OneTapMoveResult.Promotion -> {
                    _academyState.value = st.copy(pendingPromotionMoves = res.moves, selectedSquare = null, legalTargets = emptySet())
                    return
                }
                is OneTapMoveResult.Ambiguous -> {
                    _academyState.value = st.copy(
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        feedbackMessage = "${res.candidateOrigins.size} piezas pueden ir a ${square.algebraic}: toca primero la pieza.",
                        isError = false
                    )
                    return
                }
                OneTapMoveResult.None -> {}
            }
        }
        _academyState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
    }

    fun onAcademyMoveDragged(from: Square, to: Square) {
        val st = _academyState.value
        if (st.solved || st.showQuiz) return
        attemptAcademyMove(from, to)
    }

    fun onAcademyPromotionSelected(pieceType: PieceType) {
        val st = _academyState.value
        val match = st.pendingPromotionMoves.firstOrNull { it.promotion == pieceType } ?: return
        applyAcademyMove(match)
    }

    fun dismissAcademyPromotion() {
        _academyState.value = _academyState.value.copy(pendingPromotionMoves = emptyList())
    }

    private fun attemptAcademyMove(from: Square, to: Square) {
        val st = _academyState.value
        val matching = st.board.legalMoves().filter { it.from == from && it.to == to }
        if (matching.isEmpty()) return
        if (matching.size > 1) {
            _academyState.value = st.copy(pendingPromotionMoves = matching)
            return
        }
        applyAcademyMove(matching.first())
    }

    private fun applyAcademyMove(move: Move) {
        val st = _academyState.value
        val expectedUci = st.lesson.expectedMovesUci.getOrNull(st.stepIndex) ?: return
        if (!move.toUci().equals(expectedUci, ignoreCase = true)) {
            soundManager.play(BoardSoundEffect.ILLEGAL)
            _academyState.value = st.copy(
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotionMoves = emptyList(),
                feedbackMessage = "Esa no es la jugada objetivo. Pista: ${st.lesson.hint}",
                isError = true
            )
            return
        }
        val nextBoard = st.board.copy()
        if (!nextBoard.makeMove(move)) return
        val nextStep = st.stepIndex + 1
        val finished = nextStep >= st.lesson.expectedMovesUci.size
        soundManager.play(if (finished) BoardSoundEffect.VICTORY else BoardSoundEffect.MOVE)
        _academyState.value = st.copy(
            board = nextBoard,
            stepIndex = nextStep,
            solved = finished,
            selectedSquare = null,
            legalTargets = emptySet(),
            pendingPromotionMoves = emptyList(),
            lastMove = move,
            hintFromSquare = null,
            hintToSquare = null,
            feedbackMessage = if (finished) "¡Excelente! ${st.lesson.explanation}" else "¡Bien! Continúa con la siguiente jugada.",
            isError = false
        )
        if (finished) {
            val updated = _academyProgress.value.recordLessonCompleted(st.lesson.id)
            _academyProgress.value = updated
            scope.launch(persistDispatcher) {
                runCatching { academyProgressStore.save(updated) }
            }
            scheduleCloudPushBestEffort()
            voiceBridge.ensureTtsReadyIfNeeded()
            voiceBridge.speak("Correcto. ${st.lesson.explanation}", forceEvenIfDisabled = true)
        }
    }

    fun requestAcademyHint() {
        val st = _academyState.value
        if (st.solved || st.showQuiz) return
        val expectedUci = st.lesson.expectedMovesUci.getOrNull(st.stepIndex)
        val legal = expectedUci?.let { uci ->
            st.board.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) }
        }
        _academyState.value = st.copy(
            hintFromSquare = legal?.from,
            hintToSquare = legal?.to,
            feedbackMessage = "Pista: ${st.lesson.hint}",
            isError = false
        )
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(st.lesson.hint, forceEvenIfDisabled = true)
    }

    fun resetCurrentAcademyLesson() {
        val st = _academyState.value
        loadAcademyLesson(st.module, st.lesson)
    }

    fun speakCurrentAcademyLesson() {
        val st = _academyState.value
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(st.lesson.voiceScript, forceEvenIfDisabled = true)
    }

    fun nextAcademyLesson() {
        val st = _academyState.value
        val curIdx = st.module.lessons.indexOfFirst { it.id == st.lesson.id }
        val next = st.module.lessons.getOrNull(curIdx + 1)
        if (next != null) {
            loadAcademyLesson(st.module, next)
        } else {
            _academyState.value = st.copy(showQuiz = true)
        }
    }

    fun recordAcademyQuizPassed() {
        val moduleId = _academyState.value.module.id
        val updated = _academyProgress.value.recordQuizPassed(moduleId)
        _academyProgress.value = updated
        scope.launch(persistDispatcher) {
            runCatching { academyProgressStore.save(updated) }
        }
        scheduleCloudPushBestEffort()
    }

    // === SINCRONIZACIÓN EN LA NUBE (AUT-CHESSVOICE-27 · OFFLINE-FIRST) ===

    private fun buildLocalProgressBundle(): LocalProgressBundle = LocalProgressBundle(
        profile = _playerProfile.value.ensurePlayerId(_dinoTacticsProgress.value.playerId),
        preferences = _preferences.value,
        academy = _academyProgress.value,
        coach = _coachProgress.value,
        dino = _dinoTacticsProgress.value.ensurePlayerId(),
        updatedAtEpochMs = maxOf(
            _playerProfile.value.updatedAtEpochMs,
            _coachProgress.value.lastReviewedAtEpochMs,
            _dinoTacticsProgress.value.bestByTask.values.maxOfOrNull { it.recordedAtEpochMs } ?: 0L,
            System.currentTimeMillis()
        ),
        beginnerStars = runCatching {
            com.chessvoice.core.data.BeginnerLearnProgressStore(
                java.io.File(appContext.filesDir, "beginner_learn_v1.json")
            ).load().starsByLessonId
        }.getOrDefault(emptyMap()),
        playerMistakes = runCatching {
            com.chessvoice.core.data.PlayerMistakeTacticsStore(
                java.io.File(appContext.filesDir, "player_mistakes_tactics_v1.json")
            ).load()
        }.getOrDefault(emptyList())
    )

    private suspend fun applyMergedProgressBundle(merged: LocalProgressBundle) {
        _playerProfile.value = merged.profile
        _preferences.value = merged.preferences
        _academyProgress.value = merged.academy
        _coachProgress.value = merged.coach
        _dinoTacticsProgress.value = merged.dino
        withContext(persistDispatcher) {
            runCatching { playerProfileStore.save(merged.profile) }
            runCatching { prefsStore.save(merged.preferences) }
            runCatching { academyProgressStore.save(merged.academy) }
            runCatching { coachProgressStore.save(merged.coach) }
            runCatching { dinoTacticsStore.save(merged.dino) }
            if (merged.beginnerStars.isNotEmpty()) {
                runCatching {
                    val bStore = com.chessvoice.core.data.BeginnerLearnProgressStore(
                        java.io.File(appContext.filesDir, "beginner_learn_v1.json")
                    )
                    merged.beginnerStars.forEach { (id, st) -> bStore.recordLessonStars(id, st) }
                }
            }
            if (merged.playerMistakes.isNotEmpty()) {
                runCatching {
                    com.chessvoice.core.data.PlayerMistakeTacticsStore(
                        java.io.File(appContext.filesDir, "player_mistakes_tactics_v1.json")
                    ).addMistakes(merged.playerMistakes)
                }
            }
        }
    }

    fun onBeginnerLessonProgressSaved() {
        scheduleCloudPushBestEffort()
    }

    private fun autoPullCloudProgressIfDue() {
        val now = System.currentTimeMillis()
        if (now - lastAutoPullEpochMs < com.chessvoice.core.data.ProgressionUnlockPolicy.AUTO_PULL_COOLDOWN_MS) {
            return
        }
        val token = secureTokenStore.loadToken() ?: return
        if (token.isBlank()) return
        lastAutoPullEpochMs = now
        scope.launch(Dispatchers.IO) {
            val ok = cloudSyncManager.syncNow(
                idToken = token,
                readLocal = { buildLocalProgressBundle() },
                onMerged = { merged -> applyMergedProgressBundle(merged) }
            )
            if (ok) {
                secureTokenStore.saveLastSyncEpochMs(cloudSyncManager.status.value.lastSyncEpochMs)
            }
        }
    }

    private fun backfillDinosaurOutcomesFromHistory() {
        val existingMatches = _stats.value.matches
        if (existingMatches.isEmpty()) return
        var prefs = _preferences.value
        for (m in existingMatches) {
            val level = com.chessvoice.core.engine.DifficultyLevels30.closestForElo(m.opponentEstimatedElo).level
            val dinoOut = when (m.outcome) {
                MatchOutcome.WIN -> com.chessvoice.core.data.DinosaurMatchOutcome.WON
                MatchOutcome.DRAW -> com.chessvoice.core.data.DinosaurMatchOutcome.DRAWN
                MatchOutcome.LOSS -> com.chessvoice.core.data.DinosaurMatchOutcome.NONE
            }
            if (dinoOut != com.chessvoice.core.data.DinosaurMatchOutcome.NONE) {
                prefs = prefs.withDinosaurOutcome(level, dinoOut)
            }
        }
        if (prefs != _preferences.value) {
            _preferences.value = prefs
            scope.launch(persistDispatcher) { runCatching { prefsStore.save(prefs) } }
        }
    }

    fun onGoogleIdTokenReceived(
        idToken: String,
        email: String = "",
        fullName: String = "",
        photoUrl: String = ""
    ) {
        val clean = idToken.trim()
        if (clean.isEmpty() && photoUrl.isBlank()) return
        val previousEmail = _playerProfile.value.email
        val isSwitchingAccount = com.chessvoice.core.data.CloudAccountSwitchPolicy.isDifferentAccount(previousEmail, email)

        if (!isSwitchingAccount && (email.isNotBlank() || fullName.isNotBlank())) {
            val updated = _playerProfile.value.ensurePlayerId(_dinoTacticsProgress.value.playerId).copy(
                email = email.trim().ifBlank { _playerProfile.value.email },
                fullName = fullName.trim().ifBlank { _playerProfile.value.fullName },
                offlineOnly = false,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            _playerProfile.value = updated
            scope.launch(persistDispatcher) { runCatching { playerProfileStore.save(updated) } }
        }
        if (clean.isEmpty()) {
            if (photoUrl.isNotBlank()) {
                scope.launch(Dispatchers.IO) {
                    val cachedPath = com.chessvoice.app.core.auth.ProfileAvatarCache.downloadAndCache(appContext, photoUrl)
                    if (!cachedPath.isNullOrBlank()) {
                        val withAvatar = _playerProfile.value.copy(localAvatarPath = cachedPath)
                        _playerProfile.value = withAvatar
                        withContext(persistDispatcher) { runCatching { playerProfileStore.save(withAvatar) } }
                    }
                }
            }
            return
        }

        cloudPushJob?.cancel()
        scope.launch(Dispatchers.IO) {
            val outcome = if (isSwitchingAccount) {
                // AUT-76: cambio limpio A → B sin mezclar playerId, displayName ni progreso
                val prevToken = secureTokenStore.loadToken()
                cloudSyncManager.switchAccountCleanly(
                    previousIdToken = prevToken,
                    newIdToken = clean,
                    readPreviousLocal = { buildLocalProgressBundle() },
                    onClearPreviousSession = {
                        secureTokenStore.clearToken()
                        secureTokenStore.clearLastSyncEpochMs()
                        com.chessvoice.app.core.auth.ProfileAvatarCache.clearAvatar(appContext)
                        _dinoTacticsState.value = _dinoTacticsState.value.copy(
                            session = null,
                            activeTask = null,
                            leaderboardTask = null,
                            leaderboardStatusText = ""
                        )
                    },
                    resetToNewAccountLocal = {
                        val fresh = com.chessvoice.core.data.CloudAccountSwitchPolicy.createFreshAccountLocalBundle(
                            newEmail = email,
                            newFullName = fullName,
                            devicePreferences = _preferences.value
                        )
                        applyMergedProgressBundle(fresh)
                        secureTokenStore.saveToken(clean)
                        fresh
                    },
                    onMerged = { merged -> applyMergedProgressBundle(merged) }
                )
            } else {
                secureTokenStore.saveToken(clean)
                cloudSyncManager.setSignedIn(true)
                cloudSyncManager.pullAndDecideOnboarding(
                    idToken = clean,
                    readLocal = { buildLocalProgressBundle() },
                    onMerged = { merged -> applyMergedProgressBundle(merged) }
                )
            }
            if (photoUrl.isNotBlank()) {
                val cachedPath = com.chessvoice.app.core.auth.ProfileAvatarCache.downloadAndCache(appContext, photoUrl)
                if (!cachedPath.isNullOrBlank()) {
                    val withAvatar = _playerProfile.value.copy(localAvatarPath = cachedPath)
                    _playerProfile.value = withAvatar
                    withContext(persistDispatcher) { runCatching { playerProfileStore.save(withAvatar) } }
                }
            }
            if (cloudSyncManager.status.value.lastSyncEpochMs > 0L) {
                secureTokenStore.saveLastSyncEpochMs(cloudSyncManager.status.value.lastSyncEpochMs)
            }
            if (outcome == GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME && !_editingExistingProfile.value) {
                withContext(Dispatchers.Main) {
                    _editingExistingProfile.value = false
                    navigateTo(AppScreen.MENU)
                }
            }
        }
    }

    fun syncCloudProgressNow() {
        scope.launch(Dispatchers.IO) {
            val token = secureTokenStore.loadToken()
            val ok = cloudSyncManager.syncNow(
                idToken = token,
                readLocal = { buildLocalProgressBundle() },
                onMerged = { merged -> applyMergedProgressBundle(merged) }
            )
            if (ok) {
                secureTokenStore.saveLastSyncEpochMs(cloudSyncManager.status.value.lastSyncEpochMs)
            }
        }
    }

    /**
     * AUT-CHESSVOICE-28: cierra la sesión de Google en este dispositivo:
     * 1. Intenta un último `push` best-effort si hay internet y token válido.
     * 2. Limpia el token cifrado local y marca al usuario como invitado.
     * 3. No borra el progreso guardado en Cloudflare D1 ni bloquea el uso offline.
     */
    fun signOutGoogleAccount() {
        cloudPushJob?.cancel()
        scope.launch(Dispatchers.IO) {
            val token = secureTokenStore.loadToken()
            if (!token.isNullOrBlank()) {
                runCatching {
                    cloudSyncManager.pushBestEffort(
                        idToken = token,
                        local = buildLocalProgressBundle()
                    )
                }
            }
            secureTokenStore.clearToken()
            com.chessvoice.app.core.auth.ProfileAvatarCache.clearAvatar(appContext)
            cloudSyncManager.setSignedIn(false)
            val guestProf = _playerProfile.value.signOutToGuest()
            _playerProfile.value = guestProf
            withContext(persistDispatcher) {
                runCatching { playerProfileStore.save(guestProf) }
            }
        }
    }

    private fun scheduleCloudPushBestEffort() {
        cloudPushJob?.cancel()
        cloudPushJob = scope.launch(Dispatchers.IO) {
            delay(1_200L)
            val token = secureTokenStore.loadToken() ?: return@launch
            val ok = cloudSyncManager.pushBestEffort(
                idToken = token,
                local = buildLocalProgressBundle(),
                onMerged = { merged -> applyMergedProgressBundle(merged) }
            )
            if (ok) {
                secureTokenStore.saveLastSyncEpochMs(cloudSyncManager.status.value.lastSyncEpochMs)
            }
        }
    }

    // === DINO TÁCTICAS (167 TAREAS PGN · 8,434 EJERCICIOS · AUT-CHESSVOICE-20) ===

    fun openDinoTacticsHub() {
        ensureDinoTasksIndexLoaded()
        navigateTo(AppScreen.DINO_TACTICS)
    }

    private fun ensureDinoTasksIndexLoaded() {
        if (_dinoTacticsState.value.tasks.isNotEmpty()) return
        scope.launch {
            val idx = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = appContext.assets.open("tactics/tactics_index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    DinoTacticsParser.parseIndexJson(raw)
                }.getOrNull()
            }
            if (idx != null) {
                _dinoTacticsState.value = _dinoTacticsState.value.copy(
                    tasks = idx.tasks,
                    totalExercises = idx.totalExercises
                )
            }
        }
    }

    fun selectDinoTacticsMode(mode: DinoTacticsMode) {
        _dinoTacticsState.value = _dinoTacticsState.value.copy(selectedMode = mode)
    }

    fun openPlayerProfileEditor() {
        _editingExistingProfile.value = true
        navigateTo(AppScreen.PLAYER_ONBOARDING)
    }

    fun savePlayerProfile(
        email: String,
        fullName: String,
        age: Int,
        academy: String,
        countryCode: String,
        city: String,
        paternalSurname: String = "",
        maternalSurname: String = "",
        fideId: String = "",
        fideTitle: String = "",
        fideRating: Int = 0,
        birthYear: Int = 0,
        fideRapidRating: Int = 0,
        fideBlitzRating: Int = 0,
        ratingMonth: String = "",
        lichessUsername: String = "",
        chessComUsername: String = ""
    ) {
        val syncedId = _playerProfile.value.playerId.ifBlank { _dinoTacticsProgress.value.playerId }
        val cleanFull = fullName.trim().replace(Regex("""\s+"""), " ")
        val splitFallback = PlayerProfileState.splitFullName(cleanFull)
        val cleanFirst = splitFallback.first
        val finalPaternal = paternalSurname.trim().ifBlank { splitFallback.second }
        val finalMaternal = maternalSurname.trim().ifBlank { splitFallback.third }
        val cleanFideId = fideId.filter(Char::isDigit).take(10)
        val cleanFideTitle = PlayerProfileState.sanitizeFideTitle(fideTitle, cleanFideId)
        val cleanFideRating = if (cleanFideId.isBlank()) 0 else fideRating.coerceIn(0, 3500)
        val cleanRapid = if (cleanFideId.isBlank()) 0 else fideRapidRating.coerceIn(0, 3500)
        val cleanBlitz = if (cleanFideId.isBlank()) 0 else fideBlitzRating.coerceIn(0, 3500)
        val cleanMonth = if (cleanFideId.isBlank()) "" else ratingMonth.trim().ifBlank { PlayerProfileState.currentRatingMonth() }
        val cleanLichess = com.chessvoice.core.data.ExternalChessStatsParser.sanitizeUsername(lichessUsername)
        val cleanChessCom = com.chessvoice.core.data.ExternalChessStatsParser.sanitizeUsername(chessComUsername)
        val safeBirthYear = if (PlayerProfileState.isValidBirthYear(birthYear)) {
            birthYear
        } else if (age in PlayerProfileState.MIN_AGE..PlayerProfileState.MAX_AGE) {
            PlayerProfileState.currentYear() - age
        } else {
            0
        }
        val computedAge = PlayerProfileState.effectiveAgeFor(safeBirthYear, age)
        val updatedProf = _playerProfile.value.ensurePlayerId(syncedId).copy(
            onboardingCompleted = true,
            offlineOnly = false,
            email = email.trim(),
            fullName = cleanFull,
            givenNames = cleanFirst,
            paternalSurname = finalPaternal,
            maternalSurname = finalMaternal,
            fideId = cleanFideId,
            fideTitle = cleanFideTitle,
            fideRating = cleanFideRating,
            fideRapidRating = cleanRapid,
            fideBlitzRating = cleanBlitz,
            ratingMonth = cleanMonth,
            lichessUsername = cleanLichess,
            chessComUsername = cleanChessCom,
            birthYear = safeBirthYear,
            age = computedAge.coerceIn(PlayerProfileState.MIN_AGE, PlayerProfileState.MAX_AGE),
            academy = PlayerProfileState.cleanAcademy(academy),
            countryCode = DinoRankingComparator.normalizeCountryCode(countryCode),
            city = DinoRankingComparator.cleanCityDisplay(city),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        _playerProfile.value = updatedProf
        val updatedDino = _dinoTacticsProgress.value.ensurePlayerId().copy(
            playerId = updatedProf.playerId,
            nickname = updatedProf.fullIdentityDisplayName.ifBlank { updatedProf.displayName },
            countryCode = updatedProf.countryCode,
            city = updatedProf.city
        )
        _dinoTacticsProgress.value = updatedDino
        scope.launch(persistDispatcher) {
            runCatching { playerProfileStore.save(updatedProf) }
            runCatching { dinoTacticsStore.save(updatedDino) }
            runCatching { dinoLeaderboardClient.syncProfile(updatedProf) }
        }
        scheduleCloudPushBestEffort()
        val wasEditing = _editingExistingProfile.value
        _editingExistingProfile.value = false
        navigateTo(if (wasEditing) AppScreen.SETTINGS else AppScreen.MENU)
    }

    fun continueWithoutAccountOffline() {
        val updatedProf = _playerProfile.value.ensurePlayerId(_dinoTacticsProgress.value.playerId).copy(
            onboardingCompleted = true,
            offlineOnly = true,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        _playerProfile.value = updatedProf
        scope.launch(persistDispatcher) {
            runCatching { playerProfileStore.save(updatedProf) }
        }
        _editingExistingProfile.value = false
        navigateTo(AppScreen.MENU)
    }

    fun updateDinoProfile(rawNickname: String, rawCountryCode: String, rawCity: String) {
        val updated = _dinoTacticsProgress.value.ensurePlayerId().copy(
            nickname = DinoTacticsSessionState.sanitizeNickname(rawNickname),
            countryCode = DinoRankingComparator.normalizeCountryCode(rawCountryCode),
            city = DinoRankingComparator.cleanCityDisplay(rawCity)
        )
        _dinoTacticsProgress.value = updated
        scope.launch(persistDispatcher) {
            runCatching { dinoTacticsStore.save(updated) }
        }
    }

    fun startDinoTask(task: DinoTaskIndexEntry, avoidFirstIndex: Int? = null) {
        dinoTimerJob?.cancel()
        dinoReplyJob?.cancel()
        dinoTimerPausedByDialog = false
        val updatedProgress = _dinoTacticsProgress.value.recordTaskOpened(task.id)
        _dinoTacticsProgress.value = updatedProgress
        scope.launch(persistDispatcher) {
            runCatching { dinoTacticsStore.save(updatedProgress) }
        }
        val mode = _dinoTacticsState.value.selectedMode
        scope.launch {
            val exercises = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = appContext.assets.open(task.assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
                    DinoTacticsSessionState.buildUniqueDeckQueue(
                        exercises = DinoTacticsParser.parsePgnExercises(raw),
                        previousFirstIndex = avoidFirstIndex
                    )
                }.getOrDefault(emptyList())
            }
            if (exercises.isEmpty()) return@launch
            val firstEx = exercises.first()
            val board = ChessBoard.fromFen(firstEx.fen).getOrNull() ?: ChessBoard.initial()
            val session = DinoTacticsSessionState(
                taskId = task.id,
                mode = mode,
                totalCount = exercises.size,
                exerciseRemainingMs = DinoTacticsSessionState.COMPETITIVE_EXERCISE_TIME_LIMIT_MS,
                lastFeedbackEs = if (mode == DinoTacticsMode.COMPETITIVE) {
                    "Modo Competitivo: 3 vidas · 60 s por ejercicio · Sin pistas · El cronómetro total nunca se reinicia."
                } else {
                    "Entrenamiento libre: usa pistas o escucha con Reina cuando lo necesites."
                }
            )
            _dinoTacticsState.value = _dinoTacticsState.value.copy(
                activeTask = task,
                exercises = exercises,
                session = session,
                board = board,
                flipped = board.sideToMove == Color.BLACK,
                moveStepIndex = 0,
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotionMoves = emptyList(),
                lastMove = null,
                hintFromSquare = null,
                hintToSquare = null,
                leaderboardTask = null
            )
            startDinoTimerLoop()
        }
    }

    fun restartActiveDinoTask() {
        val st = _dinoTacticsState.value
        val task = st.activeTask ?: return
        val prevFirstId = st.exercises.firstOrNull()?.index
        startDinoTask(task, avoidFirstIndex = prevFirstId)
    }

    fun setDinoTimerPaused(paused: Boolean) {
        dinoTimerPausedByDialog = paused
        if (paused) {
            dinoTimerJob?.cancel()
            dinoTimerJob = null
        } else if (!dinoAppPaused && _dinoTacticsState.value.session?.finished == false && _dinoTacticsState.value.leaderboardTask == null) {
            startDinoTimerLoop()
        }
    }

    fun exitDinoTaskToList() {
        dinoTimerJob?.cancel()
        dinoTimerJob = null
        dinoReplyJob?.cancel()
        dinoReplyJob = null
        _dinoTacticsState.value = _dinoTacticsState.value.copy(
            activeTask = null,
            exercises = emptyList(),
            session = null,
            leaderboardTask = null
        )
    }

    private fun startDinoTimerLoop() {
        dinoTimerJob?.cancel()
        if (dinoAppPaused || dinoTimerPausedByDialog) return
        dinoTimerJob = scope.launch {
            while (true) {
                delay(1_000L)
                if (dinoAppPaused || dinoTimerPausedByDialog) break
                val st = _dinoTacticsState.value
                val sess = st.session ?: break
                if (sess.finished || st.leaderboardTask != null) break
                val ticked = sess.addElapsed(1_000L)
                if (ticked.mode == DinoTacticsMode.COMPETITIVE && ticked.exerciseRemainingMs <= 0L) {
                    soundManager.play(BoardSoundEffect.ILLEGAL)
                    val afterTimeout = ticked.onExerciseTimeout()
                    if (afterTimeout.finished) {
                        _dinoTacticsState.value = st.copy(session = afterTimeout)
                        finalizeCompetitiveDinoRun(afterTimeout)
                        break
                    } else {
                        // AUT-21-UX-POLISH-EXERCISES: mantener mazo único y reintentar el MISMO ejercicio
                        val retryEx = st.exercises.getOrNull(afterTimeout.currentIndex)
                        val retryBoard = if (retryEx != null) {
                            ChessBoard.fromFen(retryEx.fen).getOrNull() ?: st.board
                        } else st.board
                        _dinoTacticsState.value = st.copy(
                            session = afterTimeout,
                            board = retryBoard,
                            flipped = retryBoard.sideToMove == Color.BLACK,
                            moveStepIndex = 0,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            pendingPromotionMoves = emptyList(),
                            lastMove = null,
                            hintFromSquare = null,
                            hintToSquare = null
                        )
                    }
                } else {
                    _dinoTacticsState.value = st.copy(session = ticked)
                }
            }
        }
    }

    fun onDinoSquareClicked(square: Square) {
        val st = _dinoTacticsState.value
        val sess = st.session ?: return
        if (sess.finished) return
        val sel = st.selectedSquare
        if (sel != null && square in st.legalTargets) {
            attemptDinoMove(sel, square)
            return
        }
        val p = st.board.pieceAt(square)
        if (p != null && p.color == st.board.sideToMove) {
            val targets = st.board.legalMovesFrom(square).map { it.to }.toSet()
            _dinoTacticsState.value = st.copy(selectedSquare = square, legalTargets = targets, pendingPromotionMoves = emptyList())
            return
        }
        if (sel == null && _preferences.value.oneTapSmartMove) {
            when (val res = OneTapMoveResolver.resolve(st.board, square, selectedSquare = sel)) {
                is OneTapMoveResult.SingleMove -> {
                    applyDinoMove(res.move)
                    return
                }
                is OneTapMoveResult.Promotion -> {
                    _dinoTacticsState.value = st.copy(pendingPromotionMoves = res.moves, selectedSquare = null, legalTargets = emptySet())
                    return
                }
                is OneTapMoveResult.Ambiguous -> {
                    _dinoTacticsState.value = st.copy(
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        session = sess.copy(
                            lastFeedbackEs = "${res.candidateOrigins.size} piezas pueden ir a ${square.algebraic}: toca primero la pieza."
                        )
                    )
                    return
                }
                OneTapMoveResult.None -> {}
            }
        }
        _dinoTacticsState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
    }

    fun onDinoMoveDragged(from: Square, to: Square) {
        attemptDinoMove(from, to)
    }

    fun onDinoPromotionSelected(pieceType: PieceType) {
        val st = _dinoTacticsState.value
        val match = st.pendingPromotionMoves.firstOrNull { it.promotion == pieceType } ?: return
        applyDinoMove(match)
    }

    fun dismissDinoPromotion() {
        _dinoTacticsState.value = _dinoTacticsState.value.copy(pendingPromotionMoves = emptyList())
    }

    private fun attemptDinoMove(from: Square, to: Square) {
        val st = _dinoTacticsState.value
        val sess = st.session ?: return
        if (sess.finished) return
        val matching = st.board.legalMoves().filter { it.from == from && it.to == to }
        if (matching.isEmpty()) return
        if (matching.size > 1) {
            _dinoTacticsState.value = st.copy(pendingPromotionMoves = matching)
            return
        }
        applyDinoMove(matching.first())
    }

    private fun applyDinoMove(move: Move) {
        val st = _dinoTacticsState.value
        val sess = st.session ?: return
        val ex = st.currentExercise ?: return
        val expected = ex.solutionUci.getOrNull(st.moveStepIndex) ?: return

        if (!move.toUci().equals(expected, ignoreCase = true)) {
            soundManager.play(BoardSoundEffect.ILLEGAL)
            val nextSess = sess.onWrongMove()
            // AUT-21-UX-POLISH-EXERCISES: mantener cola PGN sin repetición y reintentar el MISMO ejercicio
            val targetBoard = ChessBoard.fromFen(ex.fen).getOrNull() ?: st.board
            _dinoTacticsState.value = st.copy(
                session = nextSess,
                board = targetBoard,
                flipped = targetBoard.sideToMove == Color.BLACK,
                moveStepIndex = 0,
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotionMoves = emptyList(),
                lastMove = null,
                hintFromSquare = null,
                hintToSquare = null
            )
            if (nextSess.finished && nextSess.mode == DinoTacticsMode.COMPETITIVE) {
                finalizeCompetitiveDinoRun(nextSess)
            }
            return
        }

        val nextBoard = st.board.copy()
        if (!nextBoard.makeMove(move)) return
        val nextStep = st.moveStepIndex + 1

        if (nextStep >= ex.solutionUci.size) {
            val nextSess = sess.onExerciseSolved()
            soundManager.play(if (nextSess.finished) BoardSoundEffect.VICTORY else BoardSoundEffect.MOVE)
            val nextEx = st.exercises.getOrNull(nextSess.currentIndex)
            val nextExBoard = if (nextSess.finished || nextEx == null) nextBoard else {
                ChessBoard.fromFen(nextEx.fen).getOrNull() ?: nextBoard
            }
            _dinoTacticsState.value = st.copy(
                session = nextSess,
                board = nextExBoard,
                flipped = if (nextSess.finished) st.flipped else nextExBoard.sideToMove == Color.BLACK,
                moveStepIndex = 0,
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotionMoves = emptyList(),
                lastMove = if (nextSess.finished) move else null,
                hintFromSquare = null,
                hintToSquare = null
            )
            if (nextSess.finished && nextSess.mode == DinoTacticsMode.COMPETITIVE) {
                finalizeCompetitiveDinoRun(nextSess)
            }
            return
        }

        // Jugada intermedia correcta: ejecutar respuesta automática del rival
        soundManager.play(BoardSoundEffect.MOVE)
        _dinoTacticsState.value = st.copy(
            board = nextBoard,
            moveStepIndex = nextStep,
            selectedSquare = null,
            legalTargets = emptySet(),
            pendingPromotionMoves = emptyList(),
            lastMove = move,
            hintFromSquare = null,
            hintToSquare = null
        )
        dinoReplyJob?.cancel()
        val expectedExIdx = sess.currentIndex
        dinoReplyJob = scope.launch {
            delay(380L)
            val cur = _dinoTacticsState.value
            val curSess = cur.session ?: return@launch
            if (curSess.finished || curSess.currentIndex != expectedExIdx) return@launch
            val curEx = cur.currentExercise ?: return@launch
            val replyUci = curEx.solutionUci.getOrNull(nextStep) ?: return@launch
            val replyBoard = cur.board.copy()
            val replyMove = replyBoard.legalMoves().firstOrNull { it.toUci().equals(replyUci, ignoreCase = true) } ?: return@launch
            if (!replyBoard.makeMove(replyMove)) return@launch
            val afterReplyStep = nextStep + 1
            if (afterReplyStep >= curEx.solutionUci.size) {
                val solvedSess = curSess.onExerciseSolved()
                val nextEx = cur.exercises.getOrNull(solvedSess.currentIndex)
                val nextExBoard = if (solvedSess.finished || nextEx == null) replyBoard else {
                    ChessBoard.fromFen(nextEx.fen).getOrNull() ?: replyBoard
                }
                _dinoTacticsState.value = cur.copy(
                    session = solvedSess,
                    board = nextExBoard,
                    flipped = if (solvedSess.finished) cur.flipped else nextExBoard.sideToMove == Color.BLACK,
                    moveStepIndex = 0,
                    lastMove = if (solvedSess.finished) replyMove else null
                )
                if (solvedSess.finished && solvedSess.mode == DinoTacticsMode.COMPETITIVE) {
                    finalizeCompetitiveDinoRun(solvedSess)
                }
            } else {
                _dinoTacticsState.value = cur.copy(
                    board = replyBoard,
                    moveStepIndex = afterReplyStep,
                    lastMove = replyMove
                )
            }
        }
    }

    private fun finalizeCompetitiveDinoRun(session: DinoTacticsSessionState) {
        dinoTimerJob?.cancel()
        dinoTimerJob = null
        val prof = _playerProfile.value
        // AUT-49: invitados o perfiles sin nombre real no persisten progreso ni entran al ranking
        if (!DinoLeaderboardGuards.canPersistAndRank(prof.fullName, prof.offlineOnly)) {
            val st = _dinoTacticsState.value
            val curSess = st.session ?: session
            _dinoTacticsState.value = st.copy(
                session = curSess.copy(
                    lastFeedbackEs = "Configura el nombre de tu cuenta para guardar tu progreso y entrar al ranking."
                )
            )
            return
        }
        val curProg = _dinoTacticsProgress.value.ensurePlayerId()
        val record = session.toTaskRecord(
            nickname = prof.fullIdentityDisplayName.ifBlank { prof.displayName },
            playerId = prof.playerId.ifBlank { curProg.playerId },
            countryCode = prof.countryCode.ifBlank { curProg.countryCode },
            city = prof.city.ifBlank { curProg.city },
            email = prof.email,
            fullName = prof.fullName,
            age = prof.age,
            academy = prof.academy,
            givenNames = prof.givenNames.ifBlank { PlayerProfileState.splitFullName(prof.fullName).first },
            paternalSurname = prof.paternalSurname,
            maternalSurname = prof.maternalSurname,
            fideId = prof.fideId,
            fideTitle = prof.validFideTitle
        )
        val updated = curProg.recordCompetitiveAttempt(record)
        _dinoTacticsProgress.value = updated
        scope.launch(persistDispatcher) {
            runCatching { dinoTacticsStore.save(updated) }
            if (dinoLeaderboardClient.isConfigured) {
                val res = dinoLeaderboardClient.submitScore(record)
                if (res != null && res.ok) {
                    val synced = _dinoTacticsProgress.value.markUploaded(record.taskId, record.recordedAtEpochMs, res)
                    _dinoTacticsProgress.value = synced
                    runCatching { dinoTacticsStore.save(synced) }
                }
            }
            scheduleCloudPushBestEffort()
        }
    }

    fun requestDinoHint() {
        val st = _dinoTacticsState.value
        val sess = st.session ?: return
        // BLOQUEO ESTRICTO: jamás dar pistas en modo Competitivo
        if (!sess.canRequestHint()) return
        val ex = st.currentExercise ?: return
        val expected = ex.solutionUci.getOrNull(st.moveStepIndex) ?: return
        val legal = st.board.legalMoves().firstOrNull { it.toUci().equals(expected, ignoreCase = true) } ?: return
        _dinoTacticsState.value = st.copy(
            hintFromSquare = legal.from,
            hintToSquare = legal.to,
            session = sess.copy(lastFeedbackEs = "Pista: mueve de ${legal.from.algebraic} a ${legal.to.algebraic}.")
        )
    }

    fun speakDinoExercise() {
        val st = _dinoTacticsState.value
        val sess = st.session ?: return
        if (!sess.hintsAllowed) return
        val ex = st.currentExercise ?: return
        val side = if (st.board.sideToMove == Color.WHITE) "Juegan blancas." else "Juegan negras."
        val comment = ex.commentEs.take(180)
        val text = if (comment.isNotBlank()) "${ex.title}. $side $comment" else "${ex.title}. $side"
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(text, forceEvenIfDisabled = true)
    }

    fun openDinoLeaderboard(task: DinoTaskIndexEntry) {
        dinoTimerJob?.cancel()
        dinoTimerJob = null
        val scopeSel = _dinoTacticsProgress.value.resolvedLeaderboardScope()
        _dinoTacticsState.value = _dinoTacticsState.value.copy(
            leaderboardTask = task,
            leaderboardScope = scopeSel,
            leaderboardStatusText = if (scopeSel == DinoRankingScope.LOCAL) "" else if (dinoLeaderboardClient.isConfigured) {
                "Cargando Top 100 (${scopeSel.labelEs})…"
            } else {
                "Ranking en línea no disponible por el momento (tu mejor marca se conserva en este dispositivo)."
            }
        )
        refreshDinoLeaderboard()
    }

    fun selectDinoLeaderboardScope(scopeSel: DinoRankingScope) {
        val updatedProg = _dinoTacticsProgress.value.withLeaderboardScope(scopeSel)
        _dinoTacticsProgress.value = updatedProg
        val prof = _playerProfile.value
        if (DinoLeaderboardGuards.canPersistAndRank(prof.fullName, prof.offlineOnly)) {
            scope.launch {
                withContext(persistDispatcher) { runCatching { dinoTacticsStore.save(updatedProg) } }
            }
        }
        _dinoTacticsState.value = _dinoTacticsState.value.copy(
            leaderboardScope = scopeSel,
            leaderboardStatusText = if (scopeSel == DinoRankingScope.LOCAL) "" else if (dinoLeaderboardClient.isConfigured) {
                "Cargando Top 100 (${scopeSel.labelEs})…"
            } else {
                "Ranking en línea no disponible por el momento (tu mejor marca se conserva en este dispositivo)."
            }
        )
        if (scopeSel != DinoRankingScope.LOCAL) refreshDinoLeaderboard()
    }

    fun closeDinoLeaderboard() {
        _dinoTacticsState.value = _dinoTacticsState.value.copy(leaderboardTask = null)
        if (_dinoTacticsState.value.session?.finished == false) {
            startDinoTimerLoop()
        }
    }

    fun refreshDinoLeaderboard() {
        val task = _dinoTacticsState.value.leaderboardTask ?: return
        val scopeSel = _dinoTacticsState.value.leaderboardScope
        if (scopeSel == DinoRankingScope.LOCAL || !dinoLeaderboardClient.isConfigured) return
        scope.launch {
            val curProg = _dinoTacticsProgress.value.ensurePlayerId()
            // Reintentar solo envíos con nombre real válido (AUT-49: excluye invitados/genéricos)
            for (rec in curProg.pendingUploads) {
                if (!DinoLeaderboardGuards.isValidRankedName(rec.fullName.ifBlank { rec.publicName })) continue
                val res = dinoLeaderboardClient.submitScore(rec)
                if (res != null && res.ok) {
                    val synced = _dinoTacticsProgress.value.markUploaded(rec.taskId, rec.recordedAtEpochMs, res)
                    _dinoTacticsProgress.value = synced
                    withContext(persistDispatcher) { runCatching { dinoTacticsStore.save(synced) } }
                }
            }
            val latestProg = _dinoTacticsProgress.value.ensurePlayerId()
            val entries = dinoLeaderboardClient.fetchLeaderboard(
                taskId = task.id,
                scope = scopeSel,
                countryCode = latestProg.countryCode,
                city = latestProg.city,
                limit = DinoRankingComparator.MAX_TOP_RANK
            )
            if (entries != null) {
                val cached = _dinoTacticsProgress.value.updateLeaderboardCache(task.id, scopeSel, entries)
                _dinoTacticsProgress.value = cached
                withContext(persistDispatcher) { runCatching { dinoTacticsStore.save(cached) } }
                _dinoTacticsState.value = _dinoTacticsState.value.copy(leaderboardStatusText = "")
            } else {
                _dinoTacticsState.value = _dinoTacticsState.value.copy(
                    leaderboardStatusText = "Sin conexión. Mostrando último Top 100 guardado en caché."
                )
            }
        }
    }

    fun speakGameReviewSummary() {
        val summary = _analysisState.value.reviewSummary ?: return
        val text = GameReviewAnalyzer.buildVoiceSummaryEs(summary)
        voiceBridge.ensureTtsReadyIfNeeded()
        voiceBridge.speak(text, forceEvenIfDisabled = true)
    }

    fun buildAnnotatedReviewPgn(): Pair<String, String>? {
        val rec = _analysisState.value.record ?: return null
        val summary = _analysisState.value.reviewSummary ?: return null
        val resultTag = when {
            rec.resultLabel.contains("1-0") -> "1-0"
            rec.resultLabel.contains("0-1") -> "0-1"
            rec.resultLabel.contains("1/2") -> "1/2-1/2"
            else -> "*"
        }
        val pgn = GameReviewAnalyzer.exportAnnotatedPgn(
            title = rec.title,
            whiteName = if (rec.snapshot.userColor == Color.WHITE) "Usuario" else rec.personalityName,
            blackName = if (rec.snapshot.userColor == Color.BLACK) "Usuario" else rec.personalityName,
            resultTag = resultTag,
            summary = summary
        )
        return pgn to "${rec.title} (anotado)"
    }

    fun stepAnalysisToPly(ply: Int) {
        val full = analysisFullGame ?: return
        val clamped = ply.coerceIn(0, full.history.size)
        val replay = ChessGame.newGame(full.initialFen).getOrNull() ?: return
        var lastM: Move? = null
        for (i in 0 until clamped) {
            val rec = replay.playMove(full.history[i].move)
            if (rec != null) lastM = rec.move
        }
        _analysisState.value = _analysisState.value.copy(
            currentPly = clamped,
            board = replay.currentBoard.copy(),
            lastMove = lastM,
            evalCentipawnsWhite = null,
            evalMateWhite = null,
            evalBestMoveSan = null,
            coachExplanation = if (_analysisState.value.coachExplanationPly == clamped) _analysisState.value.coachExplanation else null,
            coachExplanationPly = if (_analysisState.value.coachExplanationPly == clamped) clamped else null
        )
        evaluateCurrentAnalysisPosition()
    }

    private fun evaluateCurrentAnalysisPosition() {
        analysisJob?.cancel()
        val board = _analysisState.value.board.copy()
        if (board.legalMoves().isEmpty()) {
            _analysisState.value = _analysisState.value.copy(evaluating = false)
            return
        }
        val budget = resourceManager.currentBudget()
        if (!budget.allowIntensiveAnalysis) {
            _analysisState.value = _analysisState.value.copy(
                evaluating = false,
                evalCentipawnsWhite = null,
                evalMateWhite = null,
                evalBestMoveSan = null
            )
            return
        }
        _analysisState.value = _analysisState.value.copy(evaluating = true)
        analysisJob = scope.launch {
            val fen = board.toFen()
            val lines = runCatching {
                engineGateway.evaluateAnalysisPosition(
                    fen = fen,
                    config = EngineSearchConfig(
                        moveTimeMs = budget.maxAnalysisTimeMs.coerceIn(180L, 650L),
                        initialFen = analysisFullGame?.initialFen,
                        historyUci = analysisFullGame?.history.orEmpty()
                            .take(_analysisState.value.currentPly).map { it.move.toUci() },
                        enginePreference = STOCKFISH_ID
                    )
                )
            }.getOrDefault(emptyList())
            ensureActive()
            val top = lines.firstOrNull()
            val sign = if (board.sideToMove == Color.WHITE) 1 else -1
            val cpWhite = top?.centipawns?.let { it * sign }
            val mateWhite = top?.mateIn?.let { it * sign }
            val bestSan = top?.move?.let { com.chessvoice.core.chess.SanCodec.toSan(board, it) }
            _analysisState.value = _analysisState.value.copy(
                evaluating = false,
                evalCentipawnsWhite = cpWhite,
                evalMateWhite = mateWhite,
                evalBestMoveSan = bestSan
            )
        }
    }

    // === INTERACCIÓN EN PARTIDA ===

    fun onGameSquareClicked(square: Square) {
        val st = _gameState.value
        if (!st.isUserTurn) return

        val selected = st.selectedSquare
        if (selected != null) {
            val matchingMoves = activeGame.legalMovesFrom(selected).filter { it.to == square }
            if (matchingMoves.isNotEmpty()) {
                invalidatePendingConfirmation()
                if (matchingMoves.size == 1) {
                    applyUserMoveInGame(matchingMoves.first(), spokenByVoice = false)
                } else {
                    _gameState.value = st.copy(
                        pendingPromotionMoves = matchingMoves,
                        pendingConfirmationPrompt = null,
                        ambiguousCandidates = emptyList(),
                        selectedSquare = null,
                        legalTargets = emptySet()
                    )
                }
                return
            }
        }

        val piece = activeGame.currentBoard.pieceAt(square)
        if (piece != null && piece.color == st.userColor) {
            val moves = activeGame.legalMovesFrom(square)
            _gameState.value = st.copy(
                selectedSquare = square,
                legalTargets = moves.map { it.to }.toSet(),
                ambiguousCandidates = emptyList()
            )
            return
        }
        if (selected == null && _preferences.value.oneTapSmartMove) {
            when (val res = OneTapMoveResolver.resolve(activeGame.currentBoard, square, selectedSquare = selected)) {
                is OneTapMoveResult.SingleMove -> {
                    invalidatePendingConfirmation()
                    applyUserMoveInGame(res.move, spokenByVoice = false)
                    return
                }
                is OneTapMoveResult.Promotion -> {
                    invalidatePendingConfirmation()
                    _gameState.value = st.copy(
                        pendingPromotionMoves = res.moves,
                        pendingConfirmationPrompt = null,
                        ambiguousCandidates = emptyList(),
                        selectedSquare = null,
                        legalTargets = emptySet()
                    )
                    return
                }
                is OneTapMoveResult.Ambiguous -> {
                    val ambMoves = activeGame.currentBoard.legalMoves().filter { it.to == square }
                    _gameState.value = st.copy(
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        ambiguousCandidates = ambMoves,
                        feedbackBanner = "${res.candidateOrigins.size} piezas pueden ir a ${square.algebraic}: elige cuál mover.",
                        isFeedbackError = false
                    )
                    return
                }
                OneTapMoveResult.None -> {}
            }
        }
        _gameState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
    }

    fun onGameMoveDragged(from: Square, to: Square) {
        val st = _gameState.value
        if (!st.isUserTurn || from == to) return
        val matchingMoves = activeGame.legalMovesFrom(from).filter { it.to == to }
        when {
            matchingMoves.size == 1 -> {
                invalidatePendingConfirmation()
                applyUserMoveInGame(matchingMoves.first(), spokenByVoice = false)
            }
            matchingMoves.size > 1 -> {
                invalidatePendingConfirmation()
                _gameState.value = st.copy(
                    pendingPromotionMoves = matchingMoves,
                    pendingConfirmationPrompt = null,
                    ambiguousCandidates = emptyList(),
                    selectedSquare = null,
                    legalTargets = emptySet()
                )
            }
            else -> _gameState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
        }
    }

    fun onGamePromotionSelected(pieceType: PieceType) {
        val move = _gameState.value.pendingPromotionMoves.firstOrNull { it.promotion == pieceType }
        _gameState.value = _gameState.value.copy(pendingPromotionMoves = emptyList())
        if (move != null) applyUserMoveInGame(move, spokenByVoice = false)
    }

    fun dismissGamePromotion() {
        _gameState.value = _gameState.value.copy(pendingPromotionMoves = emptyList())
    }

    private fun invalidatePendingConfirmation() {
        if (pendingConfirmation != null || _gameState.value.pendingConfirmationPrompt != null) {
            pendingConfirmation = null
            _gameState.value = _gameState.value.copy(
                pendingConfirmationPrompt = null,
                ambiguousCandidates = emptyList()
            )
        }
    }

    fun resolveAmbiguousMove(move: Move) {
        val pending = pendingConfirmation as? PendingVoiceConfirmation.MoveConfirmation
        val st = _gameState.value
        if (pending != null && (pending.gameId != st.gameId || pending.boardFen != activeGame.toFen())) {
            invalidatePendingConfirmation()
            return
        }
        val canonical = ChessMoveSpeechFormatter.formatNaturalMovePhrase(activeGame.currentBoard, move)
        if (pending != null) {
            // Aprender localmente SOLO cuando hubo una corrección explícita previa o una confusión fonética real
            val misheardToLearn = pending.previousMisheardRaw
                ?: pending.spokenRaw.takeIf {
                    pending.candidates.size > 1 ||
                        SpanishChessVoiceParser.normalizeText(it) != SpanishChessVoiceParser.normalizeText(canonical)
                }
            if (misheardToLearn != null &&
                SpanishChessVoiceParser.normalizeText(misheardToLearn) != SpanishChessVoiceParser.normalizeText(canonical)
            ) {
                pronunciationLearner.recordConfirmedCorrection(misheardToLearn, canonical)
                refreshLearnedProfileFlows()
            }
        }
        pendingConfirmation = null
        lastHeardBeforeUndoOrCorrection = null
        _gameState.value = _gameState.value.copy(
            ambiguousCandidates = emptyList(),
            pendingConfirmationPrompt = null,
            learnedCorrectionsCount = pronunciationLearner.allEntries().size
        )
        applyUserMoveInGame(
            move = move,
            spokenByVoice = pending != null,
            confirmedByVoiceDialog = pending != null
        )
    }

    fun requestVoiceCorrectionFromButton() {
        val pending = pendingConfirmation as? PendingVoiceConfirmation.MoveConfirmation
        if (pending != null) {
            lastHeardBeforeUndoOrCorrection = pending.spokenRaw
        }
        pendingConfirmation = null
        _gameState.value = _gameState.value.copy(
            pendingConfirmationPrompt = null,
            ambiguousCandidates = emptyList(),
            feedbackBanner = "Jugada descartada. Dicta la jugada correcta o tócala en el tablero.",
            isFeedbackError = false
        )
        voiceBridge.clearDuplicateGuard()
        val willSpeak = _preferences.value.ttsEnabled
        syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeak)
        if (willSpeak) {
            voiceBridge.speak("Repite.", forceEvenIfDisabled = true)
        }
    }

    fun confirmPendingVoiceAction() {
        when (val pending = pendingConfirmation) {
            is PendingVoiceConfirmation.MoveConfirmation -> {
                val st = _gameState.value
                if (pending.gameId != st.gameId || pending.boardFen != activeGame.toFen()) {
                    invalidatePendingConfirmation()
                    return
                }
                val chosen = pending.candidates.firstOrNull()
                if (chosen != null) {
                    resolveAmbiguousMove(chosen)
                } else {
                    cancelPendingVoiceAction()
                }
            }
            PendingVoiceConfirmation.UndoAfterErrorConfirmation -> {
                pendingConfirmation = null
                undoLastMoveInGame(fromVoiceCorrect = false)
            }
            PendingVoiceConfirmation.ResignConfirmation -> {
                pendingConfirmation = null
                stopClock()
                engineJob?.cancel()
                engineGateway.stopSearch()
                stopBackgroundVoiceContinuity()
                resourceManager.onGameEnded()
                soundManager.playGameOver(MatchOutcome.LOSS)
                recordCompletedMatchIfNeeded(MatchOutcome.LOSS)
                val st = _gameState.value
                _gameState.value = st.copy(
                    timeoutWinner = st.userColor.opposite,
                    engineThinking = false,
                    pendingConfirmationPrompt = null,
                    ambiguousCandidates = emptyList(),
                    feedbackBanner = "Partida abandonada por confirmación del jugador.",
                    isFeedbackError = false
                )
                persistActiveSession()
                syncVoiceContextForCurrentScreen(willSpeakImmediately = true)
                voiceBridge.speak("Partida abandonada.")
            }
            PendingVoiceConfirmation.NewGameConfirmation -> {
                pendingConfirmation = null
                _gameState.value = _gameState.value.copy(pendingConfirmationPrompt = null)
                restartCurrentGameWithSameConfig()
            }
            null -> Unit
        }
    }

    fun cancelPendingVoiceAction() {
        if (pendingConfirmation == null) return
        val pendingMove = pendingConfirmation as? PendingVoiceConfirmation.MoveConfirmation
        if (pendingMove != null) {
            lastHeardBeforeUndoOrCorrection = pendingMove.spokenRaw
        }
        pendingConfirmation = null
        _gameState.value = _gameState.value.copy(
            pendingConfirmationPrompt = null,
            ambiguousCandidates = emptyList(),
            feedbackBanner = "Jugada pendiente cancelada. El tablero no cambió.",
            isFeedbackError = false
        )
        voiceBridge.clearDuplicateGuard()
        val willSpeak = _preferences.value.ttsEnabled
        syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeak)
        if (willSpeak) {
            voiceBridge.speak("Listo.", forceEvenIfDisabled = true)
        }
    }

    fun undoLastMoveInGame(fromVoiceCorrect: Boolean = false) {
        engineJob?.cancel()
        engineJob = null
        hintJob?.cancel()
        hintJob = null
        engineGateway.stopSearch()
        pendingConfirmation = null
        lastUserMoveSpokenByVoice = false
        voiceBridge.clearDuplicateGuard()
        val st = _gameState.value

        // Si el usuario juega negras y solo existe la primera jugada de las blancas, no retroceder el turno del rival
        val canUndoUserMove = activeGame.canUndo() && !(st.userColor == Color.BLACK && activeGame.history.size == 1)
        if (!canUndoUserMove) {
            val msg = "No hay jugadas para retroceder."
            _gameState.value = st.copy(engineThinking = false, feedbackBanner = msg, isFeedbackError = false)
            if (fromVoiceCorrect || shouldSpeakMovesInModality(st.modality)) {
                syncVoiceContextForCurrentScreen(willSpeakImmediately = true)
                voiceBridge.speak("Sin jugadas.")
            } else {
                syncVoiceContextForCurrentScreen()
            }
            return
        }

        // Si el rival ya respondió (es turno del usuario), deshacer respuesta rival + jugada del usuario;
        // si el rival aún estaba pensando (turno rival), deshacer solo la última jugada del usuario.
        val undonePlies = mutableListOf<Int>()
        undonePlies.add(activeGame.history.size)
        activeGame.undo()?.let { redoStack.addFirst(it.move) }
        if (activeGame.sideToMove != st.userColor && activeGame.canUndo()) {
            undonePlies.add(activeGame.history.size)
            activeGame.undo()?.let { redoStack.addFirst(it.move) }
        }
        // AUT-12H: Invalidar cualquier asociación PROVISIONAL asociada a las jugadas deshechas
        // (sin tratar un retroceso táctico voluntario como fallo de reconocimiento!).
        val discardedProv = pronunciationLearner.discardProvisionalForUndonePlies(st.gameId, undonePlies)
        if (discardedProv > 0) {
            refreshLearnedProfileFlows()
        }
        lastRetryContext = null

        val retainedPly = activeGame.history.size
        engineByPly = engineByPly.filterKeys { it <= retainedPly }
        clockSnapshotsByPly.keys.removeAll { it > retainedPly }
        val restoredClock = clockSnapshotsByPly[retainedPly] ?: _clockState.value
        _clockState.value = restoredClock
        clockTickMs = if (st.timeControlEnabled && !st.isGamePaused) SystemClock.elapsedRealtime() else null

        val (lastMachText, lastMachSan) = reconstructLastMachineMove(activeGame, st.userColor)
        val moveNum = (retainedPly / 2) + 1
        val banner = if (fromVoiceCorrect) {
            "Jugada corregida (jugada $moveNum). Dicta tu jugada."
        } else {
            "Jugada retrocedida (jugada $moveNum)."
        }
        val refreshed = st.copy(
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = activeGame.status(),
            moveHistorySan = activeGame.history.map { it.san },
            lastMove = activeGame.history.lastOrNull()?.move,
            lastMachineMoveAnnouncement = lastMachText,
            lastMachineMoveSan = lastMachSan,
            engineDisplayName = lastSourceName(),
            engineThinking = false,
            selectedSquare = null,
            legalTargets = emptySet(),
            ambiguousCandidates = emptyList(),
            pendingConfirmationPrompt = null,
            whiteRemainingMs = restoredClock.whiteRemainingMs,
            blackRemainingMs = restoredClock.blackRemainingMs,
            timeoutWinner = null,
            hintFromSquare = null,
            hintToSquare = null,
            hintLevel = 0,
            hintMessage = "",
            canRedo = redoStack.isNotEmpty(),
            feedbackBanner = banner,
            isFeedbackError = false
        )
        _gameState.value = refreshed
        persistActiveSession()
        notifyBackgroundServiceIfRunning()
        val willSpeak = shouldSpeakMovesInModality(st.modality) || fromVoiceCorrect
        syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeak)
        if (!refreshed.isGamePaused) startClockIfNeeded()
        if (willSpeak) voiceBridge.speak("Listo.")
    }

    fun redoLastUndoneMoveInGame() {
        engineJob?.cancel()
        hintJob?.cancel()
        engineGateway.stopSearch()
        pendingConfirmation = null
        val st = _gameState.value
        if (redoStack.isEmpty()) {
            val msg = "No hay jugadas para adelantar."
            _gameState.value = st.copy(feedbackBanner = msg, isFeedbackError = false)
            if (shouldSpeakMovesInModality(st.modality)) voiceBridge.speak(msg)
            return
        }

        var replayed = 0
        while (redoStack.isNotEmpty()) {
            val nextMove = redoStack.removeFirst()
            if (activeGame.playMove(nextMove) == null) {
                redoStack.clear()
                break
            }
            replayed++
            if (activeGame.sideToMove == st.userColor) break
        }
        if (replayed == 0) return

        val (lastMachText, lastMachSan) = reconstructLastMachineMove(activeGame, st.userColor)
        val moveNum = (activeGame.history.size / 2) + 1
        val refreshed = st.copy(
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = activeGame.status(),
            moveHistorySan = activeGame.history.map { it.san },
            lastMove = activeGame.history.lastOrNull()?.move,
            lastMachineMoveAnnouncement = lastMachText,
            lastMachineMoveSan = lastMachSan,
            engineThinking = false,
            selectedSquare = null,
            legalTargets = emptySet(),
            ambiguousCandidates = emptyList(),
            pendingConfirmationPrompt = null,
            hintFromSquare = null,
            hintToSquare = null,
            hintLevel = 0,
            hintMessage = "",
            canRedo = redoStack.isNotEmpty(),
            feedbackBanner = "Jugada adelantada (jugada $moveNum).",
            isFeedbackError = false
        )
        _gameState.value = refreshed
        persistActiveSession()
        val willSpeak = shouldSpeakMovesInModality(st.modality)
        syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeak)
        if (willSpeak) voiceBridge.speak("Listo.")
    }

    fun pauseGameByVoice() {
        settleClock()
        stopClock()
        voiceBridge.stopListening()
        _gameState.value = _gameState.value.copy(
            isGamePaused = true,
            feedbackBanner = "Partida en pausa. Di «Continúa» para seguir.",
            isFeedbackError = false
        )
        notifyBackgroundServiceIfRunning()
        voiceBridge.speak("Pausa.")
    }

    fun resumeGameByVoice() {
        val st = _gameState.value
        if (!st.isGamePaused) {
            voiceBridge.speak("Listo.")
            return
        }
        _gameState.value = st.copy(
            isGamePaused = false,
            feedbackBanner = "Partida reanudada.",
            isFeedbackError = false
        )
        syncVoiceContextForCurrentScreen(willSpeakImmediately = true)
        startClockIfNeeded()
        notifyBackgroundServiceIfRunning()
        voiceBridge.speak("Listo.")
    }

    // === NUEVA PARTIDA Y VER / OCULTAR POSICIÓN (AUT-CHESSVOICE-12F) ===

    fun buildConfigFromCurrentGame(): NewGameConfig {
        val st = _gameState.value
        val prevSetup = _setupConfig.value
        val resolvedColorChoice = if (prevSetup.colorChoice == ColorChoice.RANDOM) {
            ColorChoice.RANDOM
        } else if (st.userColor == Color.WHITE) {
            ColorChoice.WHITE
        } else {
            ColorChoice.BLACK
        }
        return NewGameConfig(
            personalityId = st.personality.id,
            selectedLevel = st.difficultyTier.level,
            colorChoice = resolvedColorChoice,
            thinkingTimeMs = st.thinkingTimeMs,
            timeControlEnabled = st.timeControlEnabled,
            initialMinutes = st.clockConfig.initialMinutes,
            incrementSeconds = st.clockConfig.incrementSeconds,
            continuousVoiceEnabled = voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN,
            physicalBoardMode = st.modality == TrainingModality.PHYSICAL_BOARD_VOICE,
            blindfoldMode = st.modality == TrainingModality.BLINDFOLD_VOICE
        )
    }

    fun restartCurrentGameWithSameConfig() {
        startNewGame(buildConfigFromCurrentGame())
    }

    /**
     * Revancha en modos IA/motor, tablero físico y a ciegas (`AUT-31`), con opción de invertir bando.
     */
    fun startRematch(swapColors: Boolean = true) {
        val base = buildConfigFromCurrentGame()
        val nextColor = if (swapColors) {
            when (base.colorChoice) {
                ColorChoice.WHITE -> ColorChoice.BLACK
                ColorChoice.BLACK -> ColorChoice.WHITE
                ColorChoice.RANDOM -> ColorChoice.RANDOM
            }
        } else base.colorChoice
        startNewGame(base.copy(colorChoice = nextColor))
        if (swapColors && nextColor != ColorChoice.RANDOM) {
            val sideEs = if (nextColor == ColorChoice.WHITE) "Blancas" else "Negras"
            _gameState.value = _gameState.value.copy(
                feedbackBanner = "Revancha iniciada ($sideEs).",
                isFeedbackError = false
            )
        }
    }

    fun openEditNewGameSetup() {
        _setupConfig.value = buildConfigFromCurrentGame()
        navigateTo(AppScreen.MATCH_SETUP)
    }

    /**
     * Muestra u oculta el tablero de referencia en Tablero físico y Partida a ciegas
     * SIN reiniciar el motor, alterar relojes, perder la partida ni interrumpir la voz.
     */
    fun toggleShowPositionOverlay() {
        val st = _gameState.value
        _gameState.value = st.copy(showPositionOverlay = !st.showPositionOverlay)
    }

    fun setShowPositionOverlay(visible: Boolean) {
        val st = _gameState.value
        if (st.showPositionOverlay != visible) {
            _gameState.value = st.copy(showPositionOverlay = visible)
        }
    }

    // === CONTINUIDAD CON PANTALLA APAGADA / SEGUNDO PLANO (SOLO TABLERO FÍSICO Y A CIEGAS) ===

    fun isBackgroundEligibleMatch(): Boolean {
        val st = _gameState.value
        val eligibleModality = st.modality == TrainingModality.PHYSICAL_BOARD_VOICE ||
            st.modality == TrainingModality.BLINDFOLD_VOICE
        val eligibleScreen = _screen.value == AppScreen.PHYSICAL_BOARD ||
            _screen.value == AppScreen.BLINDFOLD
        return eligibleModality && eligibleScreen && st.hasActiveGame && !st.isGameOver
    }

    fun canStartBackgroundVoiceContinuity(): Boolean =
        isBackgroundEligibleMatch() && voiceBridge.hasRecordAudioPermission()

    fun isBackgroundContinuityRunning(): Boolean =
        _gameState.value.backgroundContinuityActive && isBackgroundEligibleMatch()

    fun setBackgroundVoiceContinuity(enabled: Boolean) {
        if (!enabled) {
            stopBackgroundVoiceContinuity()
            _gameState.value = _gameState.value.copy(
                feedbackBanner = "Continuidad con pantalla apagada desactivada.",
                isFeedbackError = false
            )
            return
        }
        if (!isBackgroundEligibleMatch()) {
            _gameState.value = _gameState.value.copy(
                feedbackBanner = "Disponible únicamente durante una partida activa en Tablero físico o A ciegas.",
                isFeedbackError = true
            )
            return
        }
        if (!voiceBridge.hasRecordAudioPermission()) {
            _gameState.value = _gameState.value.copy(
                feedbackBanner = "Concede permiso de micrófono para activar continuidad con pantalla apagada.",
                isFeedbackError = true
            )
            return
        }
        // AUT-12G: Si el usuario estaba en modo manual, activar escucha continua automáticamente
        // porque con la pantalla apagada no se puede pulsar el botón de micrófono.
        val switchedToContinuous = voiceBridge.state.value.inputMode != VoiceInputMode.AUTO_ON_USER_TURN
        if (switchedToContinuous) {
            voiceBridge.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        }
        resourceManager.setBackgroundVoiceContinuityActive(true)
        voiceBridge.setBackgroundContinuityActive(true)
        _gameState.value = _gameState.value.copy(
            backgroundContinuityActive = true,
            feedbackBanner = if (switchedToContinuous) {
                "Continuidad activa con escucha continua. Ya puedes apagar la pantalla."
            } else {
                "Continuidad en segundo plano activa. Ya puedes apagar la pantalla."
            },
            isFeedbackError = false
        )
        // Iniciar primero el ForegroundService (type=microphone) ANTES de abrir/recuperar AudioRecord
        val started = VoiceMatchForegroundService.start(appContext)
        if (!started) {
            onBackgroundServiceRejected()
            return
        }
        voiceBridge.ensureVoskReadyIfNeeded()
        voiceBridge.ensureTtsReadyIfNeeded()
        soundManager.ensurePreloadedAsync()
        syncVoiceContextForCurrentScreen()
    }

    fun verifyBackgroundVoiceHealth(reason: String) {
        if (!isBackgroundContinuityRunning()) return
        if (_gameState.value.isGamePaused || !_gameState.value.isUserTurn) return
        voiceBridge.verifyAndRecoverMicrophoneIfNeeded(reason)
    }

    fun stopBackgroundVoiceContinuity() {
        resourceManager.setBackgroundVoiceContinuityActive(false)
        voiceBridge.setBackgroundContinuityActive(false)
        if (_gameState.value.backgroundContinuityActive) {
            _gameState.value = _gameState.value.copy(backgroundContinuityActive = false)
        }
        VoiceMatchForegroundService.stop(appContext)
    }

    fun onBackgroundServiceRejected() {
        resourceManager.setBackgroundVoiceContinuityActive(false)
        voiceBridge.setBackgroundContinuityActive(false)
        _gameState.value = _gameState.value.copy(
            backgroundContinuityActive = false,
            feedbackBanner = "Android no permitió iniciar el servicio de voz en segundo plano.",
            isFeedbackError = true
        )
    }

    fun togglePauseFromBackgroundNotification() {
        if (_gameState.value.isGamePaused) {
            resumeGameByVoice()
        } else {
            pauseGameByVoice()
        }
    }

    fun endMatchFromBackgroundNotification() {
        settleClock()
        stopClock()
        engineJob?.cancel()
        engineJob = null
        hintJob?.cancel()
        hintJob = null
        engineGateway.stopSearch()
        voiceBridge.stopListening()
        if (_gameState.value.hasActiveGame) {
            if (activeGame.history.isNotEmpty()) {
                saveCurrentGameToLibrary()
            } else {
                persistActiveSession()
            }
        }
        _gameState.value = _gameState.value.copy(
            isGamePaused = true,
            engineThinking = false,
            backgroundContinuityActive = false,
            feedbackBanner = "Partida guardada y servicio de voz finalizado.",
            isFeedbackError = false
        )
        resourceManager.setBackgroundVoiceContinuityActive(false)
        voiceBridge.setBackgroundContinuityActive(false)
        resourceManager.releaseAllHeavySubsystems(isBackground = true)
        VoiceMatchForegroundService.stop(appContext)
        flushPendingPersistenceSync()
    }

    fun onAudioFocusInterrupted(interrupted: Boolean) {
        val st = _gameState.value
        if (st.isGameOver) return
        if (interrupted) {
            settleClock()
            stopClock()
            voiceBridge.stopListening()
            _gameState.value = st.copy(
                isGamePaused = true,
                feedbackBanner = "Pausado por llamada o interrupción de audio.",
                isFeedbackError = false
            )
        } else if (st.isGamePaused && isBackgroundContinuityRunning()) {
            _gameState.value = st.copy(
                isGamePaused = false,
                feedbackBanner = "Audio recuperado. Continuamos.",
                isFeedbackError = false
            )
            syncVoiceContextForCurrentScreen()
            startClockIfNeeded()
        }
    }

    fun onAppTaskRemovedFromRecents() {
        flushPhysicalBoardDurationIfLeaving(null)
        stopClock()
        engineJob?.cancel()
        engineJob = null
        hintJob?.cancel()
        hintJob = null
        analysisJob?.cancel()
        analysisJob = null
        tacticsReplyJob?.cancel()
        tacticsReplyJob = null
        engineGateway.stopSearch()
        voiceBridge.stopListening()
        _gameState.value = _gameState.value.copy(
            engineThinking = false,
            backgroundContinuityActive = false
        )
        resourceManager.setBackgroundVoiceContinuityActive(false)
        voiceBridge.setBackgroundContinuityActive(false)
        resourceManager.onAppBackgrounded()
        flushPendingPersistenceSync()
    }

    fun isIgnoringBatteryOptimizations(): Boolean =
        BatteryOptimizationHelper.isIgnoringBatteryOptimizations(appContext)

    fun buildBatterySettingsIntent(): Intent =
        BatteryOptimizationHelper.buildBatterySettingsIntent(appContext)

    fun batteryOemGuidance(): String = BatteryOptimizationHelper.buildOemGuidance()

    private fun notifyBackgroundServiceIfRunning() {
        if (isBackgroundContinuityRunning()) {
            VoiceMatchForegroundService.update(appContext)
        }
    }

    fun toggleBoardFlip() {
        val st = _gameState.value
        _gameState.value = st.copy(flipped = !st.flipped)
        persistActiveSession()
    }

    fun repeatLastSpokenMove() {
        val st = _gameState.value
        val toSpeak = when {
            st.lastMachineMoveAnnouncement.isNotBlank() -> st.lastMachineMoveAnnouncement
            else -> {
                val (reconstructed, _) = reconstructLastMachineMove(activeGame, st.userColor)
                if (reconstructed.isNotBlank()) {
                    reconstructed
                } else if (st.lastSpokenAnnouncement.isNotBlank()) {
                    st.lastSpokenAnnouncement
                } else {
                    "Sin jugadas."
                }
            }
        }
        _gameState.value = st.copy(feedbackBanner = toSpeak, isFeedbackError = false)
        voiceBridge.speak(toSpeak, forceEvenIfDisabled = true)
    }

    fun requestGameHint() {
        val st = _gameState.value
        if (!st.isUserTurn) return
        val nextLevel = when (st.hintLevel) {
            0 -> HintLevel.LEVEL_1_CONCEPTUAL
            1 -> HintLevel.LEVEL_2_PIECE_OR_SECTOR
            else -> HintLevel.LEVEL_3_EXACT_MOVE
        }
        hintJob?.cancel()
        hintJob = scope.launch {
            _gameState.value = st.copy(feedbackBanner = "Profesor analizando pista ${nextLevel.step}/3…", isFeedbackError = false)
            val boardBefore = activeGame.currentBoard.copy()
            val budget = resourceManager.currentBudget()
            val hintTimeMs = if (budget.maxAnalysisTimeMs > 0L) minOf(350L, budget.maxAnalysisTimeMs) else 200L
            val lines = engineGateway.evaluateAnalysisPosition(
                fen = activeGame.toFen(),
                config = EngineSearchConfig(
                    moveTimeMs = hintTimeMs,
                    initialFen = activeGame.initialFen,
                    historyUci = activeGame.history.map { it.move.toUci() },
                    enginePreference = STOCKFISH_ID
                )
            )
            ensureActive()
            if (activeGame.toFen() != boardBefore.toFen() || _gameState.value.gameId != st.gameId ||
                !_gameState.value.isUserTurn) return@launch
            val best = lines.firstOrNull()?.move ?: return@launch
            val hint = ChessCoachEngine.generateProgressiveHint(boardBefore, best, nextLevel)
            _gameState.value = _gameState.value.copy(
                hintFromSquare = hint.fromSquare,
                hintToSquare = hint.toSquare,
                hintLevel = nextLevel.step,
                hintMessage = hint.messageEs,
                feedbackBanner = "${hint.titleEs}: ${hint.messageEs}",
                isFeedbackError = false
            )
            voiceBridge.ensureTtsReadyIfNeeded()
            voiceBridge.speak(hint.voiceScriptEs)
        }
    }

    fun toggleContinuousVoiceMode() {
        val current = voiceBridge.state.value.inputMode
        val next = if (current == VoiceInputMode.AUTO_ON_USER_TURN) {
            VoiceInputMode.MANUAL_PUSH_TO_TALK
        } else {
            VoiceInputMode.AUTO_ON_USER_TURN
        }
        voiceBridge.setInputMode(next)
        persistActiveSession()
        val msg = if (next == VoiceInputMode.AUTO_ON_USER_TURN) {
            "Escucha continua activada en tu turno."
        } else {
            "Modo pulsar para hablar activado."
        }
        if (_screen.value == AppScreen.GAME || _screen.value == AppScreen.PHYSICAL_BOARD || _screen.value == AppScreen.BLINDFOLD) {
            _gameState.value = _gameState.value.copy(feedbackBanner = msg, isFeedbackError = false)
        }
    }

    fun pauseVoiceExplicitly() {
        pauseGameByVoice()
    }

    fun onMicButtonPressed() {
        voiceBridge.toggleManualListen()
    }

    fun onMicPermissionResult() {
        voiceBridge.refreshPermissionState()
        syncVoiceContextForCurrentScreen()
    }

    fun getCurrentGamePgn(): String {
        val st = _gameState.value
        return activeGame.toPgn(
            PgnHeaders(
                white = if (st.userColor == Color.WHITE) "Usuario" else com.chessvoice.core.engine.DifficultyLevels30.closestForElo(st.personality.targetElo).avatarName,
                black = if (st.userColor == Color.BLACK) "Usuario" else com.chessvoice.core.engine.DifficultyLevels30.closestForElo(st.personality.targetElo).avatarName
            )
        )
    }

    fun buildSharePgnIntent(pgn: String, title: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Reyes del Ajedrez · $title")
            putExtra(Intent.EXTRA_TEXT, pgn)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    // === TÁCTICAS ===

    fun selectTacticsDifficulty(difficulty: TacticsDifficulty?) {
        val filtered = BuiltInTacticsPack.byDifficulty(difficulty)
        val firstUnsolvedIdx = filtered.indexOfFirst { it.id !in _tacticsState.value.progress.solvedPuzzleIds }
            .takeIf { it >= 0 } ?: 0
        loadTacticsPuzzle(difficulty, firstUnsolvedIdx)
    }

    fun nextTacticsPuzzle() {
        val diff = _tacticsState.value.selectedDifficulty
        val list = BuiltInTacticsPack.byDifficulty(diff)
        val nextIdx = (_tacticsState.value.puzzleIndex + 1) % list.size
        loadTacticsPuzzle(diff, nextIdx)
    }

    fun resetCurrentTacticsPuzzle() {
        loadTacticsPuzzle(_tacticsState.value.selectedDifficulty, _tacticsState.value.puzzleIndex)
    }

    fun requestTacticsHint() {
        val st = _tacticsState.value
        if (st.solvedCurrent) return
        val expectedUci = st.currentPuzzle.solutionUci.getOrNull(st.stepIndex) ?: return
        val expectedMove = tacticsGame.legalMoves().firstOrNull { it.toUci() == expectedUci } ?: return

        val nextLevel = (st.hintLevel + 1).coerceAtMost(3)
        when (nextLevel) {
            1 -> {
                val msg = "Pista: ${st.currentPuzzle.hintText}"
                _tacticsState.value = st.copy(hintLevel = 1, feedbackMessage = msg, isErrorFeedback = false)
                voiceBridge.speak(msg)
            }
            2 -> {
                val msg = "Pista: mueve la pieza situada en ${expectedMove.from.algebraic}."
                _tacticsState.value = st.copy(
                    hintLevel = 2,
                    hintFromSquare = expectedMove.from,
                    feedbackMessage = msg,
                    isErrorFeedback = false
                )
                voiceBridge.speak(msg)
            }
            else -> {
                val boardBefore = tacticsGame.currentBoard.copy()
                val after = boardBefore.copy().apply { makeMove(expectedMove) }
                val spoken = ChessMoveSpeechFormatter.formatSpokenMove(boardBefore, expectedMove, after.gameStatus())
                val msg = "Solución: $spoken (${expectedMove.toUci()})."
                _tacticsState.value = st.copy(
                    hintLevel = 3,
                    hintFromSquare = expectedMove.from,
                    hintToSquare = expectedMove.to,
                    feedbackMessage = msg,
                    isErrorFeedback = false
                )
                voiceBridge.speak(msg)
            }
        }
    }

    fun repeatTacticsInstruction() {
        val st = _tacticsState.value
        val sideText = if (tacticsGame.sideToMove == Color.WHITE) "blancas" else "negras"
        val msg = "${st.currentPuzzle.title}. Juegan $sideText. ${st.feedbackMessage}"
        voiceBridge.speak(msg, forceEvenIfDisabled = true)
    }

    fun onTacticsSquareClicked(square: Square) {
        val st = _tacticsState.value
        if (st.solvedCurrent) return

        val selected = st.selectedSquare
        if (selected != null) {
            val matching = tacticsGame.legalMovesFrom(selected).filter { it.to == square }
            if (matching.isNotEmpty()) {
                if (matching.size == 1) {
                    applyTacticsUserMove(matching.first())
                } else {
                    _tacticsState.value = st.copy(
                        pendingPromotionMoves = matching,
                        selectedSquare = null,
                        legalTargets = emptySet()
                    )
                }
                return
            }
        }

        val piece = tacticsGame.currentBoard.pieceAt(square)
        if (piece != null && piece.color == tacticsGame.sideToMove) {
            val moves = tacticsGame.legalMovesFrom(square)
            _tacticsState.value = st.copy(
                selectedSquare = square,
                legalTargets = moves.map { it.to }.toSet()
            )
            return
        }
        if (selected == null && _preferences.value.oneTapSmartMove) {
            when (val res = OneTapMoveResolver.resolve(tacticsGame.currentBoard, square, selectedSquare = selected)) {
                is OneTapMoveResult.SingleMove -> {
                    applyTacticsUserMove(res.move)
                    return
                }
                is OneTapMoveResult.Promotion -> {
                    _tacticsState.value = st.copy(
                        pendingPromotionMoves = res.moves,
                        selectedSquare = null,
                        legalTargets = emptySet()
                    )
                    return
                }
                is OneTapMoveResult.Ambiguous -> {
                    _tacticsState.value = st.copy(
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        feedbackMessage = "${res.candidateOrigins.size} piezas pueden ir a ${square.algebraic}: toca primero la pieza.",
                        isErrorFeedback = false
                    )
                    return
                }
                OneTapMoveResult.None -> {}
            }
        }
        _tacticsState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
    }

    fun openTacticsPuzzleById(puzzleId: String) {
        val idx = BuiltInTacticsPack.puzzles.indexOfFirst { it.id == puzzleId }.takeIf { it >= 0 } ?: 0
        loadTacticsPuzzle(null, idx)
        navigateTo(AppScreen.TACTICS)
    }

    fun onTacticsMoveDragged(from: Square, to: Square) {
        val st = _tacticsState.value
        if (st.solvedCurrent || from == to) return
        val matching = tacticsGame.legalMovesFrom(from).filter { it.to == to }
        when {
            matching.size == 1 -> applyTacticsUserMove(matching.first())
            matching.size > 1 -> _tacticsState.value = st.copy(
                pendingPromotionMoves = matching,
                selectedSquare = null,
                legalTargets = emptySet()
            )
            else -> _tacticsState.value = st.copy(selectedSquare = null, legalTargets = emptySet())
        }
    }

    // === ENTRENAMIENTO DE COORDENADAS (TÁCTIL + VOZ) ===

    fun toggleCoordinatesSide() {
        _coordinatesState.value = _coordinatesState.value.copy(
            flipped = !_coordinatesState.value.flipped,
            lastFeedbackSquare = null,
            lastFeedbackCorrect = null
        )
    }

    fun resetCoordinatesSession() {
        val nextSq = pickNextCoordinateSquare(_coordinatesState.value.targetSquare)
        _coordinatesState.value = CoordinatesUiState(
            targetSquare = nextSq,
            flipped = _coordinatesState.value.flipped,
            statusMessage = "Sesión reiniciada. Encuentra ${nextSq.algebraic}."
        )
    }

    fun speakCurrentCoordinateTarget() {
        val sq = _coordinatesState.value.targetSquare
        voiceBridge.speak("Encuentra la casilla ${formatSquareSpoken(sq)}", forceEvenIfDisabled = true)
    }

    fun onCoordinatesSquareClicked(square: Square) {
        val cur = _coordinatesState.value
        val isCorrect = square == cur.targetSquare
        val nextAttempts = cur.attempts + 1
        val nextHits = cur.hits + if (isCorrect) 1 else 0
        val nextStreak = if (isCorrect) cur.currentStreak + 1 else 0
        val nextBest = maxOf(cur.bestStreak, nextStreak)
        val nextTarget = if (isCorrect) pickNextCoordinateSquare(cur.targetSquare) else cur.targetSquare

        _coordinatesState.value = cur.copy(
            targetSquare = nextTarget,
            attempts = nextAttempts,
            hits = nextHits,
            currentStreak = nextStreak,
            bestStreak = nextBest,
            lastFeedbackSquare = square,
            lastFeedbackCorrect = isCorrect,
            statusMessage = if (isCorrect) {
                "¡Correcto (${square.algebraic})! Siguiente: ${nextTarget.algebraic}"
            } else {
                "Tocaste ${square.algebraic}. Busca ${cur.targetSquare.algebraic}."
            }
        )
        if (isCorrect) {
            voiceBridge.speak("Correcto. Siguiente: ${formatSquareSpoken(nextTarget)}")
        } else {
            voiceBridge.speak("Esa es ${formatSquareSpoken(square)}. Busca ${formatSquareSpoken(cur.targetSquare)}")
        }
    }

    private fun pickNextCoordinateSquare(current: Square): Square {
        var candidate = Square(Random.nextInt(64))
        while (candidate == current) {
            candidate = Square(Random.nextInt(64))
        }
        return candidate
    }

    private fun formatSquareSpoken(sq: Square): String {
        val fileWord = when (sq.fileChar) {
            'a' -> "a"
            'b' -> "be"
            'c' -> "ce"
            'd' -> "de"
            'e' -> "e"
            'f' -> "efe"
            'g' -> "ge"
            else -> "hache"
        }
        val rankWord = when (sq.rankChar) {
            '1' -> "uno"
            '2' -> "dos"
            '3' -> "tres"
            '4' -> "cuatro"
            '5' -> "cinco"
            '6' -> "seis"
            '7' -> "siete"
            else -> "ocho"
        }
        return "$fileWord $rankWord"
    }

    private fun handleCoordinatesVoiceInput(rawText: String) {
        val norm = rawText.lowercase()
            .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
            .replace("uno", "1").replace("dos", "2").replace("tres", "3").replace("cuatro", "4")
            .replace("cinco", "5").replace("seis", "6").replace("siete", "7").replace("ocho", "8")
            .replace("efe", "f").replace("hache", "h").replace("ache", "h").replace("a che", "h")
            .replace("be", "b").replace("ve", "b").replace("ce", "c").replace("se", "c")
            .replace("de", "d").replace("ge", "g").replace("je", "g")
        val match = Regex("\\b([a-h])\\s*([1-8])\\b").find(norm)
        if (match != null) {
            val fileIdx = match.groupValues[1][0] - 'a'
            val rankIdx = match.groupValues[2][0] - '1'
            val sq = Square.of(fileIdx, rankIdx)
            recordVoiceStat(true)
            onCoordinatesSquareClicked(sq)
            return
        }
        recordVoiceStat(false)
        _coordinatesState.value = _coordinatesState.value.copy(
            statusMessage = "No entendí «$rawText». Di por ejemplo «e cuatro» o «efe seis»."
        )
    }

    fun onTacticsPromotionSelected(pieceType: PieceType) {
        val move = _tacticsState.value.pendingPromotionMoves.firstOrNull { it.promotion == pieceType }
        _tacticsState.value = _tacticsState.value.copy(pendingPromotionMoves = emptyList())
        if (move != null) applyTacticsUserMove(move)
    }

    fun dismissTacticsPromotion() {
        _tacticsState.value = _tacticsState.value.copy(pendingPromotionMoves = emptyList())
    }

    // === AJUSTES Y ACTUALIZACIONES ===

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val prev = _preferences.value
        val updated = transform(prev)
        _preferences.value = updated
        applyPreferencesToVoice(updated)
        if (prev.backgroundMusicEnabled != updated.backgroundMusicEnabled ||
            prev.backgroundMusicTrackId != updated.backgroundMusicTrackId ||
            prev.backgroundMusicOrder != updated.backgroundMusicOrder ||
            prev.musicSourceMode != updated.musicSourceMode ||
            prev.customMusicFolderUri != updated.customMusicFolderUri
        ) {
            val requestedMode = com.chessvoice.core.data.MusicSourceMode.fromKey(updated.musicSourceMode)
            if (prev.customMusicFolderUri != updated.customMusicFolderUri) {
                if (updated.customMusicFolderUri.isNullOrBlank()) {
                    backgroundMusicManager.setCustomFolderTracks(emptyList())
                } else {
                    scope.launch {
                        val scan = com.chessvoice.app.core.audio.CustomMusicFolderManager.scanFolder(
                            appContext,
                            updated.customMusicFolderUri
                        )
                        backgroundMusicManager.setCustomFolderTracks(scan.tracks)
                    }
                }
            }
            backgroundMusicManager.updateState(
                enabled = updated.backgroundMusicEnabled,
                appInForeground = appInForegroundForMusic,
                voicePipelineState = voiceBridge.state.value.pipelineState,
                trackId = updated.backgroundMusicTrackId,
                order = com.chessvoice.core.data.MusicPlaybackOrder.fromKey(updated.backgroundMusicOrder),
                sourceMode = requestedMode
            )
        }
        resourceManager.updatePerformanceSettings(
            mode = updated.performanceMode,
            custom = updated.customPerformanceLimits
        )
        _gameState.value = _gameState.value.copy(thinkingTimeMs = updated.defaultThinkingTimeMs)
        // Persistir fuera del hilo principal con debounce suave para evitar escrituras excesivas al arrastrar sliders
        prefsSaveJob?.cancel()
        prefsSaveJob = scope.launch {
            delay(220L)
            withContext(persistDispatcher) {
                prefsStore.save(updated)
            }
            if (prev.selectedBoardThemeId != updated.selectedBoardThemeId ||
                prev.selectedAppThemeId != updated.selectedAppThemeId ||
                prev.themeMode != updated.themeMode ||
                prev.pieceSet != updated.pieceSet
            ) {
                scheduleCloudPushBestEffort()
            }
        }
    }

    fun testVoiceSynthesis() {
        voiceBridge.speak(
            "Caballo efe tres. Listo.",
            forceEvenIfDisabled = true
        )
    }

    fun testBoardSound() {
        soundManager.ensurePreloadedAsync()
        soundManager.play(BoardSoundEffect.MOVE)
    }

    fun checkUpdatesManually() {
        val prefs = _preferences.value
        val (owner, repo) = OfficialUpdateChannel.resolveRepo(prefs.updateRepoOwner, prefs.updateRepoName)
        scope.launch {
            _updaterState.value = _updaterState.value.copy(
                checking = true,
                statusMessage = "Comprobando $owner/$repo por HTTPS…",
                availableRelease = null
            )
            when (val res = updater.checkForUpdates(
                repoOwner = owner,
                repoName = repo,
                includePrereleases = prefs.includePrereleaseUpdates,
                forceRefresh = true
            )) {
                UpdateCheckResult.NotConfigured -> {
                    _updaterState.value = UpdaterUiState(
                        statusMessage = "Canal oficial de actualizaciones pendiente de publicación."
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    updatePreferences { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
                    val channelNote = if (prefs.includePrereleaseUpdates) "incluyendo pre-releases" else "canal estable"
                    _updaterState.value = UpdaterUiState(
                        statusMessage = "Ya tienes la versión más reciente (${res.currentVersion}, código ${com.chessvoice.app.BuildConfig.VERSION_CODE} · $channelNote)."
                    )
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    updatePreferences { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
                    val preTag = if (res.info.isPrerelease) " ⚑ Pre-release" else ""
                    _updaterState.value = UpdaterUiState(
                        statusMessage = "Nueva versión ${res.info.versionName} (código ${res.info.versionCode})$preTag disponible (SHA-256 y firma verificables).",
                        availableRelease = res.info
                    )
                }
                is UpdateCheckResult.Error -> {
                    _updaterState.value = UpdaterUiState(statusMessage = res.message)
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _updaterState.value.availableRelease ?: return
        scope.launch {
            _updaterState.value = _updaterState.value.copy(
                downloading = true,
                downloadProgress = 0f,
                statusMessage = "Descargando y verificando SHA-256 y firma criptográfica…"
            )
            val result = updater.downloadAndVerifyApk(info) { progress ->
                _updaterState.value = _updaterState.value.copy(downloadProgress = progress)
            }
            when (result) {
                is UpdateInstallResult.ReadyToInstall -> {
                    val launched = updater.launchApkInstaller(result.apkFile)
                    val schemeSuffix = result.verifiedScheme.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    _updaterState.value = _updaterState.value.copy(
                        downloading = false,
                        needsUnknownSourcesPermission = false,
                        statusMessage = if (launched) {
                            "APK verificado$schemeSuffix + SHA-256. Instalador abierto."
                        } else {
                            "APK verificado$schemeSuffix, pero no se pudo abrir el instalador del sistema."
                        }
                    )
                }
                UpdateInstallResult.NeedsUnknownSourcesPermission -> {
                    _updaterState.value = _updaterState.value.copy(
                        downloading = false,
                        needsUnknownSourcesPermission = true,
                        statusMessage = "Autoriza «Instalar aplicaciones desconocidas» para completar la actualización."
                    )
                }
                is UpdateInstallResult.Failed -> {
                    _updaterState.value = _updaterState.value.copy(
                        downloading = false,
                        statusMessage = result.message
                    )
                }
            }
        }
    }

    fun buildUnknownSourcesIntent(): Intent = updater.buildUnknownSourcesSettingsIntent()

    fun onResumeApp() {
        appInForegroundForMusic = true
        backgroundMusicManager.updateState(
            enabled = _preferences.value.backgroundMusicEnabled,
            appInForeground = true,
            voicePipelineState = voiceBridge.state.value.pipelineState
        )
        dinoAppPaused = false
        if (_screen.value == AppScreen.DINO_TACTICS &&
            !dinoTimerPausedByDialog &&
            _dinoTacticsState.value.leaderboardTask == null &&
            _dinoTacticsState.value.session?.finished == false
        ) {
            startDinoTimerLoop()
        }
        refreshVoicePermissionStatus()
        backfillDinosaurOutcomesFromHistory()
        autoPullCloudProgressIfDue()
        resourceManager.onAppForegrounded()
        val curScreen = _screen.value
        if (curScreen == AppScreen.GAME || curScreen == AppScreen.PHYSICAL_BOARD || curScreen == AppScreen.BLINDFOLD) {
            val needsVoice = curScreen == AppScreen.PHYSICAL_BOARD ||
                curScreen == AppScreen.BLINDFOLD ||
                voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
            if (needsVoice) {
                voiceBridge.ensureVoskReadyIfNeeded()
            }
            syncVoiceContextForCurrentScreen()
            if (!_gameState.value.isGamePaused) {
                startClockIfNeeded()
                if (!_gameState.value.isGameOver &&
                    _gameState.value.board.sideToMove != _gameState.value.userColor &&
                    !_gameState.value.engineThinking
                ) {
                    triggerEngineMove()
                }
            }
        } else if (curScreen == AppScreen.TACTICS || curScreen == AppScreen.COORDINATES) {
            if (voiceBridge.state.value.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
                voiceBridge.ensureVoskReadyIfNeeded()
            }
            syncVoiceContextForCurrentScreen()
        }
    }

    fun toggleGamePause() {
        if (_gameState.value.isGamePaused) resumeGameByVoice() else pauseGameByVoice()
    }

    fun clearLearnedPronunciations() {
        pronunciationLearner.resetProfile()
        refreshLearnedProfileFlows()
    }

    fun deleteLearnedPronunciation(heardNormalized: String) {
        if (pronunciationLearner.deleteEntry(heardNormalized)) {
            refreshLearnedProfileFlows()
        }
    }

    fun learnedPronunciationsCount(): Int = pronunciationLearner.allEntries().size

    // === CALIBRACIÓN INTELIGENTE Y VERIFICACIÓN SEPARADA (AUT-CHESSVOICE-12D Sección 8) ===

    fun openVoiceCalibration(initialMode: VoiceCalibrationMode = VoiceCalibrationMode.PIECES_AND_LETTERS) {
        voiceBridge.stopListening()
        voiceBridge.ensureVoskReadyIfNeeded()
        refreshLearnedProfileFlows()
        _calibrationState.value = buildInitialCalibrationState(initialMode, emptyList())
        _screen.value = AppScreen.VOICE_CALIBRATION
    }

    fun selectCalibrationMode(mode: VoiceCalibrationMode) {
        voiceBridge.stopCalibrationListen()
        val prevFailed = _calibrationState.value.failedItemsHistory
        _calibrationState.value = buildInitialCalibrationState(mode, prevFailed)
    }

    fun practiceCalibrationErrors() {
        selectCalibrationMode(VoiceCalibrationMode.PRACTICE_ERRORS)
    }

    private fun buildInitialCalibrationState(
        mode: VoiceCalibrationMode,
        previousFailed: List<VoiceCalibrationItem>
    ): VoiceCalibrationUiState {
        val items = when (mode) {
            VoiceCalibrationMode.PIECES_AND_LETTERS -> {
                guidedCalibrationObservations.clear()
                VoiceCalibrationProfile.buildGuidedCalibrationItems()
            }
            VoiceCalibrationMode.QUICK -> VoiceCalibrationPrompts.quickItems
            VoiceCalibrationMode.ADVANCED -> VoiceCalibrationPrompts.advancedItems
            VoiceCalibrationMode.PRACTICE_ERRORS -> previousFailed.ifEmpty {
                VoiceCalibrationPrompts.quickItems.take(6)
            }
            VoiceCalibrationMode.VERIFICATION_HELD_OUT -> VoiceCalibrationPrompts.heldOutVerificationItems
        }
        val intro = when (mode) {
            VoiceCalibrationMode.PIECES_AND_LETTERS ->
                "Calibración guiada (28 tomas, ~30 s): pronuncia cada pieza o columna 2 veces con tu voz natural."
            VoiceCalibrationMode.VERIFICATION_HELD_OUT ->
                "Verificación separada: estas 10 frases miden tu precisión real sin modificar tu perfil aprendido."
            VoiceCalibrationMode.PRACTICE_ERRORS ->
                if (previousFailed.isEmpty()) "Practicando las 6 casillas más confusables (H, C, F, D, E, B)."
                else "Repasando las ${previousFailed.size} frases que fallaron anteriormente."
            else -> "Pulsa «Grabar muestra» y pronuncia la frase con tu voz natural."
        }
        return VoiceCalibrationUiState(
            mode = mode,
            activeItems = items,
            currentIndex = 0,
            listening = false,
            results = emptyList(),
            failedItemsHistory = previousFailed,
            lastFeedback = intro
        )
    }

    fun closeVoiceCalibration() {
        voiceBridge.stopCalibrationListen()
        _calibrationState.value = _calibrationState.value.copy(listening = false)
        navigateTo(AppScreen.SETTINGS)
    }

    // === LABORATORIO DE VOZ Y DIAGNÓSTICO N-BEST (AUT-CHESSVOICE-12J: VOSK ÚNICO) ===

    fun openVoiceLab() {
        voiceBridge.stopListening()
        refreshVoicePermissionStatus()
        backfillDinosaurOutcomesFromHistory()
        autoPullCloudProgressIfDue()
        _voiceLabState.value = _voiceLabState.value.copy(
            selectedEngineId = AsrEngineId.VOSK_SMALL_ES,
            testingMic = false
        )
        _screen.value = AppScreen.VOICE_LAB
    }

    fun closeVoiceLab() {
        voiceBridge.stopCalibrationListen()
        _voiceLabState.value = _voiceLabState.value.copy(testingMic = false)
        navigateTo(AppScreen.SETTINGS)
    }

    fun testLabCommandWithMic() {
        val activeEngine = AsrEngineId.VOSK_SMALL_ES
        val started = voiceBridge.startCalibrationSampleListen { hypotheses, latencyMs ->
            val top = hypotheses.firstOrNull()?.text.orEmpty()
            val evalResult = evaluateLabTextResult(activeEngine, top, hypotheses, hasNativeConfidence = true, latencyMs = latencyMs)
            _voiceLabState.value = _voiceLabState.value.copy(
                testingMic = false,
                lastTestRaw = top,
                lastTestMeta = evalResult.meta,
                lastTestInterpretation = evalResult.summary,
                lastTestError = evalResult.error,
                statusBanner = "Prueba de comando completada (${latencyMs} ms). Ninguna partida fue modificada."
            )
        }
        _voiceLabState.value = _voiceLabState.value.copy(
            testingMic = started,
            statusBanner = if (started) "Habla ahora (ej. «E cuatro» o «Repite jugada»)…"
            else "Concede permiso de micrófono para probar."
        )
    }

    fun stopLabMicTest() {
        voiceBridge.stopCalibrationListen()
        _voiceLabState.value = _voiceLabState.value.copy(testingMic = false)
    }

    fun testLabPhraseText(phrase: String) {
        val trimmed = phrase.trim()
        if (trimmed.isBlank()) return
        val eval = evaluateLabTextResult(
            engineId = AsrEngineId.VOSK_SMALL_ES,
            rawText = trimmed,
            hypotheses = listOf(AsrHypothesis(trimmed, 1.0f)),
            hasNativeConfidence = true,
            latencyMs = 0L
        )
        _voiceLabState.value = _voiceLabState.value.copy(
            lastTestRaw = trimmed,
            lastTestMeta = "Prueba solo de parser (sin audio)",
            lastTestInterpretation = eval.summary,
            lastTestError = eval.error
        )
    }

    private data class LabEvalDisplay(val meta: String, val summary: String, val error: String)

    private fun evaluateLabTextResult(
        engineId: AsrEngineId,
        rawText: String,
        hypotheses: List<AsrHypothesis>,
        hasNativeConfidence: Boolean,
        latencyMs: Long
    ): LabEvalDisplay {
        val board = ChessBoard.initial()
        val norm = SpanishChessVoiceParser.normalizeText(rawText)
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(board, hypotheses, moveNumber = 1, learner = pronunciationLearner)
        val scoreStr = if (hasNativeConfidence) {
            hypotheses.joinToString(", ") { "\"${it.text}\"=${"%.2f".format(it.confidence)}" }
        } else "No provista (${engineId.shortName})"
        val (kind, summary, rej) = when (outcome) {
            is VoiceUtteranceOutcome.MoveAttempt -> when (val r = outcome.resolution) {
                is MoveResolution.Resolved -> Triple(AsrPipelineOutcomeKind.LAB_PREVIEW, "Jugada legal: ${r.move.toUci()}", "")
                is MoveResolution.Ambiguous -> Triple(AsrPipelineOutcomeKind.AMBIGUOUS, "Ambigua (${r.candidates.size}): ${r.candidates.joinToString { it.toUci() }}", "Requiere desambiguación")
                MoveResolution.Invalid -> Triple(AsrPipelineOutcomeKind.ILLEGAL, "Ilegal en posición inicial", outcome.illegalExplanation.orEmpty())
            }
            is VoiceUtteranceOutcome.Command -> Triple(AsrPipelineOutcomeKind.LAB_PREVIEW, "Comando: ${outcome.command.name}", "")
            is VoiceUtteranceOutcome.NeedsConfirmation -> Triple(AsrPipelineOutcomeKind.AMBIGUOUS, outcome.confirmationPrompt, "Requiere confirmación")
            VoiceUtteranceOutcome.Unrecognized -> Triple(AsrPipelineOutcomeKind.UNRECOGNIZED, "No reconocida", "Sin coincidencia en parser/gramática")
        }
        voiceBridge.traceLog.record(
            AsrPipelineTraceEntry(
                engineId = engineId,
                rawText = rawText,
                alternativesSummary = hypotheses.take(3).joinToString(" | ") { it.text },
                hasNativeConfidence = hasNativeConfidence,
                scoreSummary = scoreStr,
                normalizedText = norm,
                chessCandidates = summary,
                outcomeKind = kind,
                rejectionReason = rej,
                captureState = "Laboratorio",
                screenState = "Encendida",
                decodeLatencyMs = latencyMs,
                totalLatencyMs = latencyMs
            )
        )
        if (kind == AsrPipelineOutcomeKind.AMBIGUOUS || kind == AsrPipelineOutcomeKind.UNRECOGNIZED) {
            val vadMs = voiceBridge.lastVadLatencyMs
            voiceBridge.failureReportLog.recordInCurrentSession(
                kind = if (kind == AsrPipelineOutcomeKind.AMBIGUOUS) VoiceFailureKind.AMBIGUOUS else VoiceFailureKind.UNRECOGNIZED,
                modality = "Laboratorio",
                screenState = "Encendida",
                fen = board.toFen(),
                rawText = rawText,
                normalizedText = norm,
                nBestSummary = if (hasNativeConfidence) {
                    hypotheses.take(5).joinToString(" | ") { "\"${it.text}\"=${"%.2f".format(it.confidence)}" }
                } else rawText,
                rejectionReason = rej.ifBlank { "Sin coincidencia en parser/gramática" },
                vadMs = vadMs,
                decMs = latencyMs,
                totMs = vadMs + latencyMs
            )
        }
        return LabEvalDisplay(
            meta = "${engineId.shortName} · ${latencyMs} ms · $scoreStr",
            summary = "$summary (norm: \"$norm\")",
            error = rej
        )
    }

    fun runGoldenAudioBenchmark(includeAll64: Boolean = false) {
        if (voiceLabBenchmarkJob?.isActive == true) return
        val cases = if (includeAll64) GoldenAudioSuite.fullSuite else GoldenAudioSuite.coreEvaluationCases
        _voiceLabState.value = _voiceLabState.value.copy(
            benchmarkRunning = true,
            benchmarkProgressText = "Iniciando batería Golden Vosk (${cases.size} frases)…",
            statusBanner = "Ejecutando verificación reproducible con WAV sintéticos TTS ES…"
        )
        voiceLabBenchmarkJob = scope.launch {
            voiceBridge.stopListening()
            val results = VoiceLabBenchmarkRunner.runBenchmark(
                context = appContext,
                cases = cases,
                parseVoskHypotheses = { raw -> voiceBridge.parseVoskHypotheses(raw) },
                voskModelDirProvider = { voiceBridge.ensureVoskModelExtractedForLab() },
                onProgress = { msg ->
                    _voiceLabState.value = _voiceLabState.value.copy(benchmarkProgressText = msg)
                }
            )
            _voiceLabState.value = _voiceLabState.value.copy(
                benchmarkRunning = false,
                benchmarkProgressText = if (results.isEmpty()) "No se pudo sintetizar WAV TTS español en este dispositivo." else "Batería Vosk finalizada.",
                benchmarks = results,
                statusBanner = "Resultados listos (WAV sintéticos TTS — NO sustituye voz humana física)."
            )
        }
    }

    fun clearVoiceTraces() {
        voiceBridge.traceLog.clear()
    }

    fun testRepeatCue() {
        voiceCuePlayer.ensurePreloadedAsync()
        if (!voiceCuePlayer.playRepeatCue()) {
            // Si SoundPool aún está decodificando el primer milisegundo, reintentar tras un breve margen
            scope.launch {
                delay(180L)
                voiceCuePlayer.playRepeatCue()
            }
        }
    }

    fun testListenReadyCue() {
        voiceCuePlayer.ensurePreloadedAsync()
        if (!voiceCuePlayer.playListenReadyCue()) {
            scope.launch {
                delay(180L)
                voiceCuePlayer.playListenReadyCue()
            }
        }
    }

    /**
     * Notifica «Repite» con baja latencia (AUT-CHESSVOICE-12N):
     * - Si `useSoundCueForRepeat = true` (predeterminado): dispara `R.raw.voice_repeat_cue` (180 ms, 5.8 KB)
     *   vía `VoiceCuePlayer` (`SoundPool`, `USAGE_ASSISTANCE_SONIFICATION`) y guardia half-duplex
     *   de 250 ms (180 + 70 ms), sin demora ni eco del TTS.
     * - Si `useSoundCueForRepeat = false`: usa el respaldo hablado TTS «Repite.».
     */
    private fun playRepeatCueOrSpeak() {
        val prefs = _preferences.value
        if (prefs.useSoundCueForRepeat) {
            val played = voiceCuePlayer.playRepeatCue()
            if (!played && prefs.ttsEnabled) {
                voiceBridge.speak("Repite.", forceEvenIfDisabled = true)
            }
        } else if (prefs.ttsEnabled) {
            voiceBridge.speak("Repite.", forceEvenIfDisabled = true)
        }
    }

    fun resetGuidedCalibrationProfile() {
        guidedCalibrationObservations.clear()
        _calibrationProfile.value = calibrationProfileStore.reset()
        _calibrationState.value = _calibrationState.value.copy(
            lastFeedback = "Calibración restablecida al perfil estándar."
        )
    }

    fun clearVoiceFailureReport() {
        voiceBridge.failureReportLog.clear()
    }

    fun buildShareVoiceFailureReportIntent(onlyLastSession: Boolean = false): Intent {
        val perm = _permissionStatus.value
        val rt = voiceBridge.runtimeDiagnostics.value
        val txt = voiceBridge.failureReportLog.exportTxtReport(
            deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})",
            permissionSummary = "mic=${perm.micPermissionGranted} notif=${perm.notificationsGranted} batSinRestr=${perm.batteryUnrestricted}",
            runtimeSummary = "salud=${rt.signalHealthLabel} pcm=${rt.pcmFramesReceived} rms=${rt.lastRmsDb.toInt()}dB err=${rt.audioReadErrors} rec=${rt.recoveryAttempts}",
            onlyLastSession = onlyLastSession
        )
        val scopeName = if (onlyLastSession) "Última partida" else "Historial completo"
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Reyes del Ajedrez — Reporte de fallos ($scopeName) AUT-25")
            putExtra(Intent.EXTRA_TEXT, txt)
        }
    }

    fun buildShareVoiceDiagnosticsIntent(): Intent {
        val perm = _permissionStatus.value
        val rt = voiceBridge.runtimeDiagnostics.value
        val txt = voiceBridge.traceLog.exportTxtReport(
            selectedEngine = voiceBridge.getSelectedAsrEngine(),
            deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})",
            permissionSummary = "mic=${perm.micPermissionGranted} notif=${perm.notificationsGranted} batSinRestr=${perm.batteryUnrestricted}",
            runtimeSummary = "salud=${rt.signalHealthLabel} pcm=${rt.pcmFramesReceived} rms=${rt.lastRmsDb.toInt()}dB err=${rt.audioReadErrors} rec=${rt.recoveryAttempts}",
            benchmarks = _voiceLabState.value.benchmarks
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Reyes del Ajedrez — Diagnóstico de voz AUT-25")
            putExtra(Intent.EXTRA_TEXT, txt)
        }
    }

    fun startCalibrationSampleCapture() {
        val st = _calibrationState.value
        val item = st.currentItem ?: return
        val useIsolated = _calibrationState.value.mode == VoiceCalibrationMode.PIECES_AND_LETTERS
        val started = voiceBridge.startCalibrationSampleListen(useIsolatedGrammar = useIsolated) { hypotheses, latencyMs ->
            evaluateCalibrationSample(item, hypotheses, latencyMs)
        }
        _calibrationState.value = st.copy(
            listening = started,
            lastFeedback = if (started) {
                "Escuchando… pronuncia con claridad: «${item.promptPhrase}»"
            } else {
                "Concede permiso de micrófono y espera a que Vosk termine de cargar."
            }
        )
    }

    fun stopCalibrationSampleCapture() {
        voiceBridge.stopCalibrationListen()
        _calibrationState.value = _calibrationState.value.copy(
            listening = false,
            lastFeedback = "Captura detenida. Pulsa «Grabar muestra» para reintentar."
        )
    }

    fun skipCalibrationSample() {
        voiceBridge.stopCalibrationListen()
        val st = _calibrationState.value
        val next = (st.currentIndex + 1).coerceAtMost(st.items.size)
        _calibrationState.value = st.copy(
            currentIndex = next,
            listening = false,
            lastFeedback = if (next >= st.items.size) "Sesión finalizada." else "Muestra omitida. Continúa con la siguiente."
        )
    }

    fun saveCalibrationCorrectionAndAdvance() {
        val st = _calibrationState.value
        if (st.isVerificationMode) {
            // Protección estricta: el modo Verificación separada NUNCA escribe en el perfil aprendido
            skipCalibrationSample()
            return
        }
        val last = st.results.lastOrNull() ?: return
        if (last.heardText.isNotBlank() && !last.matchedFirstTry) {
            pronunciationLearner.recordConfirmedCorrection(last.heardText, last.item.canonicalTarget)
            refreshLearnedProfileFlows()
            val updatedLast = last.copy(savedToLearner = true)
            val updatedList = st.results.dropLast(1) + updatedLast
            val nextIdx = (st.currentIndex + 1).coerceAtMost(st.items.size)
            _calibrationState.value = st.copy(
                currentIndex = nextIdx,
                listening = false,
                results = updatedList,
                lastFeedback = "Preferencia guardada localmente: «${last.heardText}» → «${last.item.canonicalTarget}»."
            )
        }
    }

    fun resetVoiceCalibration() {
        voiceBridge.stopCalibrationListen()
        val st = _calibrationState.value
        _calibrationState.value = buildInitialCalibrationState(st.mode, st.failedItemsHistory)
    }

    private fun evaluateCalibrationSample(
        item: VoiceCalibrationItem,
        hypotheses: List<AsrHypothesis>,
        latencyMs: Long
    ) {
        val topText = hypotheses.firstOrNull()?.text.orEmpty()
        val st = _calibrationState.value
        // AUT-CHESSVOICE-12P / 12Q: Flujo guiado puro de 6 piezas + 8 letras (2 repeticiones = 28 tomas)
        if (st.mode == VoiceCalibrationMode.PIECES_AND_LETTERS) {
            voiceCuePlayer.ensurePreloadedAsync()
            voiceCuePlayer.playRepeatCue()
            val expectedTok = item.expectedUciOrCommand.lowercase(java.util.Locale.ROOT)
            val obs = CalibrationSampleObservation(
                expectedToken = expectedTok,
                hypotheses = hypotheses,
                avgRmsDb = voiceBridge.runtimeDiagnostics.value.lastRmsDb
            )
            guidedCalibrationObservations.add(obs)
            val heardNorm = SpanishChessVoiceParser.normalizeText(topText)
            val exact = heardNorm == expectedTok ||
                (expectedTok == "a" && heardNorm in setOf("a", "ah", "ha")) ||
                (expectedTok == "be" && heardNorm in setOf("be", "ve")) ||
                (expectedTok == "ce" && heardNorm in setOf("ce", "se")) ||
                (expectedTok == "e" && heardNorm in setOf("e", "eh", "he")) ||
                (expectedTok == "ge" && heardNorm in setOf("ge", "je")) ||
                (expectedTok == "hache" && heardNorm in setOf("hache", "ache", "che", "a che"))
            val sampleResult = VoiceCalibrationSampleResult(
                item = item,
                heardText = topText,
                alternatives = hypotheses.drop(1).map { it.text },
                matchedFirstTry = exact,
                neededConfirmation = false,
                latencyMs = latencyMs
            )
            val nextIdx = (st.currentIndex + 1).coerceAtMost(st.items.size)
            val nextResults = st.results.filterNot { it.item.id == item.id } + sampleResult
            val feedback = if (nextIdx >= st.items.size) {
                val built = VoiceCalibrationProfile.buildFromObservations(guidedCalibrationObservations)
                calibrationProfileStore.save(built)
                _calibrationProfile.value = built
                "Escuchado: «$topText» · Calibración guardada (${built.aliasMap.size} alias · RMS ${built.avgRmsDb.toInt()} dB)."
            } else {
                "Escuchado: «$topText» (${latencyMs} ms) · Guardada ${nextIdx} / ${st.items.size}."
            }
            _calibrationState.value = st.copy(
                currentIndex = nextIdx,
                listening = false,
                results = nextResults,
                lastFeedback = feedback
            )
            return
        }

        val board = ChessBoard.fromFen(item.testFen).getOrElse { ChessBoard.initial() }
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(
            board = board,
            hypotheses = hypotheses,
            moveNumber = 1,
            learner = pronunciationLearner,
            calibrationProfile = _calibrationProfile.value
        )
        // Separar estrictamente acierto exacto al 1.er intento vs necesidad de confirmación (Sección 8 y 17)
        val matchedExactFirstTry = when (outcome) {
            is VoiceUtteranceOutcome.MoveAttempt ->
                (outcome.resolution as? MoveResolution.Resolved)?.move?.toUci() == item.expectedUciOrCommand
            is VoiceUtteranceOutcome.Command -> outcome.command.name == item.expectedUciOrCommand
            else -> false
        }
        val matchedViaConfirmation = !matchedExactFirstTry &&
            outcome is VoiceUtteranceOutcome.NeedsConfirmation &&
            outcome.candidates.any { it.toUci() == item.expectedUciOrCommand }

        val sampleResult = VoiceCalibrationSampleResult(
            item = item,
            heardText = topText,
            alternatives = hypotheses.drop(1).map { it.text },
            matchedFirstTry = matchedExactFirstTry,
            neededConfirmation = matchedViaConfirmation,
            latencyMs = latencyMs
        )
        val nextResults = st.results.filterNot { it.item.id == item.id } + sampleResult
        val nextFailedHistory = if (!matchedExactFirstTry) {
            (st.failedItemsHistory.filterNot { it.id == item.id } + item)
        } else {
            st.failedItemsHistory.filterNot { it.id == item.id }
        }
        val shouldAutoAdvance = matchedExactFirstTry || st.isVerificationMode
        val nextIdx = if (shouldAutoAdvance) (st.currentIndex + 1).coerceAtMost(st.items.size) else st.currentIndex
        val feedback = when {
            matchedExactFirstTry ->
                "Exacto al 1.er intento: «$topText» (${latencyMs} ms)."
            matchedViaConfirmation ->
                if (st.isVerificationMode) "Requirió confirmación: escuché «$topText» (${latencyMs} ms)."
                else "Requirió confirmación: escuché «$topText» para «${item.promptPhrase}». Puedes guardar esta preferencia local o reintentar."
            else ->
                if (st.isVerificationMode) "Falló verificación: escuché «$topText» en lugar de «${item.promptPhrase}» (${latencyMs} ms)."
                else "Escuché «$topText» en lugar de «${item.promptPhrase}». Puedes guardar esta preferencia local o reintentar."
        }
        _calibrationState.value = st.copy(
            currentIndex = nextIdx,
            listening = false,
            results = nextResults,
            failedItemsHistory = nextFailedHistory,
            lastFeedback = feedback
        )
    }

    fun onPauseApp() {
        appInForegroundForMusic = false
        backgroundMusicManager.updateState(appInForeground = false)
        dinoAppPaused = true
        dinoTimerJob?.cancel()
        dinoTimerJob = null
        if (isBackgroundContinuityRunning()) {
            // Continuidad autorizada (Tablero físico / A ciegas): mantener voz, reloj y turno rival activos
            resourceManager.onAppPaused()
            flushPendingPersistenceSync()
            notifyBackgroundServiceIfRunning()
            return
        }
        flushPhysicalBoardDurationIfLeaving(null)
        stopClock()
        engineJob?.cancel()
        hintJob?.cancel()
        analysisJob?.cancel()
        if (_gameState.value.engineThinking) {
            _gameState.value = _gameState.value.copy(engineThinking = false)
        }
        resourceManager.onAppPaused()
        voiceBridge.stopListening()
        flushPendingPersistenceSync()
    }

    fun onStopApp() {
        appInForegroundForMusic = false
        backgroundMusicManager.updateState(appInForeground = false)
        if (isBackgroundContinuityRunning()) {
            // Continuidad autorizada: liberar motores ociosos pero mantener Vosk/TTS/reloj/turno rival
            resourceManager.onAppBackgrounded()
            flushPendingPersistenceSync()
            notifyBackgroundServiceIfRunning()
            return
        }
        flushPhysicalBoardDurationIfLeaving(null)
        stopClock()
        engineJob?.cancel()
        hintJob?.cancel()
        analysisJob?.cancel()
        tacticsReplyJob?.cancel()
        if (_gameState.value.engineThinking) {
            _gameState.value = _gameState.value.copy(engineThinking = false)
        }
        resourceManager.onAppBackgrounded()
        voiceBridge.stopListening()
        flushPendingPersistenceSync()
    }

    fun onTrimMemory(level: Int) {
        resourceManager.onTrimMemory(level)
    }

    fun destroy() {
        stopBackgroundVoiceContinuity()
        flushPhysicalBoardDurationIfLeaving(null)
        engineJob?.cancel()
        hintJob?.cancel()
        analysisJob?.cancel()
        tacticsReplyJob?.cancel()
        stopClock()
        flushPendingPersistenceSync()
        soundManager.release()
        voiceCuePlayer.release()
        voiceBridge.destroy()
        engineGateway.close()
        openingRepository.close()
        resourceManager.close()
        scope.cancel()
    }

    private fun flushPendingPersistenceSync() {
        prefsSaveJob?.cancel()
        prefsSaveJob = null
        runCatching { prefsStore.save(_preferences.value) }
        if (_gameState.value.hasActiveGame) {
            runCatching { activeSessionStore.save(buildActiveSnapshot()) }
        }
    }

    // === LÓGICA INTERNA ===

    private fun recordVoiceStat(recognized: Boolean, errorCategory: VoiceErrorCategory? = null) {
        val cur = _stats.value
        val updated = cur.copy(
            voiceUtterancesTotal = cur.voiceUtterancesTotal + 1,
            voiceUtterancesRecognized = cur.voiceUtterancesRecognized + if (recognized) 1 else 0,
            voiceChessErrors = cur.voiceChessErrors + if (errorCategory == VoiceErrorCategory.CHESS_ERROR) 1 else 0,
            voiceRecognitionErrors = cur.voiceRecognitionErrors + if (errorCategory == VoiceErrorCategory.RECOGNITION_ERROR) 1 else 0
        )
        _stats.value = updated
        statsStore.save(updated)
    }

    private fun recordCompletedMatchIfNeeded(outcome: MatchOutcome) {
        val st = _gameState.value
        if (recordedOutcomeForGameId == st.gameId) return
        recordedOutcomeForGameId = st.gameId
        val cur = _stats.value
        val prevElo = cur.currentEstimatedElo ?: 1000
        val nextElo = UserTrainingStats.ratingAfterGame(prevElo, st.personality.targetElo, outcome, engineByPly.values)
        val duration = if (matchStartedAtMs > 0L) (System.currentTimeMillis() - matchStartedAtMs).coerceAtLeast(1000L) else 0L
        val record = CompletedMatchRecord(
            id = st.gameId,
            personalityId = st.personality.id,
            personalityName = st.difficultyTier.avatarName,
            opponentEstimatedElo = st.personality.targetElo,
            outcome = outcome,
            movesCount = activeGame.history.size,
            physicalBoardMode = st.modality == TrainingModality.PHYSICAL_BOARD_VOICE,
            durationMs = duration,
            estimatedPlayerEloAfter = nextElo,
            usedFallback = KOTLIN_ENGINE_ID in engineByPly.values,
            finishedAtEpochMs = System.currentTimeMillis()
        )
        val updated = cur.copy(matches = cur.matches + record)
        _stats.value = updated
        statsStore.save(updated)
        val dinoLevel = st.difficultyTier.level
        val dinoOut = when (outcome) {
            MatchOutcome.WIN -> com.chessvoice.core.data.DinosaurMatchOutcome.WON
            MatchOutcome.DRAW -> com.chessvoice.core.data.DinosaurMatchOutcome.DRAWN
            MatchOutcome.LOSS -> com.chessvoice.core.data.DinosaurMatchOutcome.NONE
        }
        if (dinoOut != com.chessvoice.core.data.DinosaurMatchOutcome.NONE) {
            val prevNextUnlocked = com.chessvoice.core.data.ProgressionUnlockPolicy
                .isDinosaurLevelUnlocked(dinoLevel + 1, _preferences.value.dinosaurResults)
            val nextPrefs = _preferences.value.withDinosaurOutcome(dinoLevel, dinoOut)
            if (nextPrefs != _preferences.value) {
                _preferences.value = nextPrefs
                scope.launch(persistDispatcher) { runCatching { prefsStore.save(nextPrefs) } }
                val nowNextUnlocked = dinoLevel < 30 && com.chessvoice.core.data.ProgressionUnlockPolicy
                    .isDinosaurLevelUnlocked(dinoLevel + 1, nextPrefs.dinosaurResults)
                if (!prevNextUnlocked && nowNextUnlocked) {
                    val nextName = com.chessvoice.core.engine.DifficultyLevels30.byLevel(dinoLevel + 1).avatarName
                    _gameState.value = _gameState.value.copy(
                        feedbackBanner = "¡Victoria! Desbloqueaste a $nextName (Nivel ${dinoLevel + 1})."
                    )
                }
            }
            scheduleCloudPushBestEffort()
        }
        saveCurrentGameToLibrary()
    }

    private fun flushPhysicalBoardDurationIfLeaving(nextScreen: AppScreen?) {
        val start = physicalModeEnteredAtMs ?: return
        if (nextScreen == AppScreen.PHYSICAL_BOARD || nextScreen == AppScreen.BLINDFOLD) return
        val delta = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        physicalModeEnteredAtMs = null
        if (delta >= 2000L) {
            val isBlindfold = _gameState.value.modality == TrainingModality.BLINDFOLD_VOICE
            val updated = if (isBlindfold) {
                _stats.value.copy(blindfoldTrainingMs = _stats.value.blindfoldTrainingMs + delta)
            } else {
                _stats.value.copy(physicalBoardTrainingMs = _stats.value.physicalBoardTrainingMs + delta)
            }
            _stats.value = updated
            statsStore.save(updated)
        }
    }

    private fun handleSpokenHypotheses(hypotheses: List<AsrHypothesis>) {
        val rawTop = hypotheses.firstOrNull()?.text.orEmpty()
        when (_screen.value) {
            AppScreen.GAME, AppScreen.PHYSICAL_BOARD, AppScreen.BLINDFOLD -> handleGameVoiceInput(hypotheses)
            AppScreen.TACTICS -> handleTacticsVoiceInput(rawTop)
            AppScreen.COORDINATES -> handleCoordinatesVoiceInput(rawTop)
            else -> Unit
        }
    }

    private fun handleGameVoiceInput(hypotheses: List<AsrHypothesis>) {
        val rawText = hypotheses.firstOrNull()?.text.orEmpty()
        val st = _gameState.value
        val moveNumber = (activeGame.history.size / 2) + 1

        // 0) Parser universal de control de partida (`AUT-31`): Abandonar (con confirmación) y Revancha
        val pendingResign = pendingConfirmation is PendingVoiceConfirmation.ResignConfirmation
        when (com.chessvoice.core.voice.VoiceGameControlParser.parse(rawText, pendingResignConfirmation = pendingResign)) {
            com.chessvoice.core.voice.VoiceGameCommand.CONFIRM_RESIGN -> {
                recordVoiceStat(true)
                confirmPendingVoiceAction()
                return
            }
            com.chessvoice.core.voice.VoiceGameCommand.CANCEL_RESIGN -> {
                recordVoiceStat(true)
                cancelPendingVoiceAction()
                return
            }
            com.chessvoice.core.voice.VoiceGameCommand.REMATCH -> {
                if (st.isGameOver) {
                    recordVoiceStat(true)
                    startRematch(swapColors = true)
                    voiceBridge.speak("Revancha iniciada con colores invertidos.", forceEvenIfDisabled = true)
                    return
                }
            }
            com.chessvoice.core.voice.VoiceGameCommand.RESIGN -> {
                if (!st.isGameOver && !pendingResign) {
                    recordVoiceStat(true)
                    pendingConfirmation = PendingVoiceConfirmation.ResignConfirmation
                    val prompt = "¿Seguro que deseas abandonar la partida? Di sí para confirmar o no para continuar."
                    _gameState.value = st.copy(
                        pendingConfirmationPrompt = prompt,
                        feedbackBanner = prompt,
                        isFeedbackError = false
                    )
                    voiceBridge.updateConfirmationOnlyContext(active = true, willSpeakImmediately = true, allowMoveCorrection = false)
                    voiceBridge.speak(prompt, forceEvenIfDisabled = true)
                    return
                }
            }
            com.chessvoice.core.voice.VoiceGameCommand.OFFER_DRAW,
            com.chessvoice.core.voice.VoiceGameCommand.ACCEPT_DRAW,
            com.chessvoice.core.voice.VoiceGameCommand.DECLINE_DRAW,
            com.chessvoice.core.voice.VoiceGameCommand.NONE -> Unit
        }

        // 1) Estado de confirmación hablada de Reina (AUT-CHESSVOICE-12D Secciones 4, 5 y 6)
        val activePending = pendingConfirmation
        if (activePending != null) {
            if (activePending is PendingVoiceConfirmation.MoveConfirmation) {
                // Invalidar automáticamente confirmaciones obsoletas si cambió la partida o la posición
                if (activePending.gameId != st.gameId || activePending.boardFen != activeGame.toFen()) {
                    invalidatePendingConfirmation()
                } else {
                    val response = SpanishChessVoiceParser.parseConfirmationResponse(
                        board = activeGame.currentBoard,
                        hypotheses = hypotheses,
                        moveNumber = moveNumber,
                        learner = pronunciationLearner
                    )
                    when (response) {
                        ConfirmationResponse.Accept -> {
                            recordVoiceStat(true)
                            confirmPendingVoiceAction()
                            return
                        }
                        is ConfirmationResponse.SelectCandidateIndex -> {
                            val picked = activePending.candidates.getOrNull(response.index)
                            if (picked != null) {
                                recordVoiceStat(true)
                                resolveAmbiguousMove(picked)
                            } else {
                                voiceBridge.speak("Esa opción no está disponible. ${activePending.prompt}", forceEvenIfDisabled = true)
                            }
                            return
                        }
                        ConfirmationResponse.RepeatQuestion -> {
                            recordVoiceStat(true)
                            voiceBridge.speak(activePending.prompt, forceEvenIfDisabled = true)
                            return
                        }
                        ConfirmationResponse.Cancel -> {
                            recordVoiceStat(true)
                            cancelPendingVoiceAction()
                            return
                        }
                        ConfirmationResponse.RejectOnly -> {
                            recordVoiceStat(true)
                            requestVoiceCorrectionFromButton()
                            return
                        }
                        is ConfirmationResponse.DirectCorrection -> {
                            handleDirectCorrectionDuringConfirmation(activePending, response, moveNumber)
                            return
                        }
                        ConfirmationResponse.Unrecognized -> {
                            recordVoiceStat(false, VoiceErrorCategory.RECOGNITION_ERROR)
                            val retryMsg = "No entendí. Di sí, no, o corrige la jugada. ${activePending.prompt}"
                            _gameState.value = st.copy(
                                sessionRecognitionErrors = st.sessionRecognitionErrors + 1,
                                feedbackBanner = retryMsg,
                                isFeedbackError = true
                            )
                            voiceBridge.speak(retryMsg, forceEvenIfDisabled = true)
                            return
                        }
                    }
                }
            } else {
                // Confirmación de abandono, nueva partida o deshacer tras error
                val response = SpanishChessVoiceParser.parseConfirmationResponse(
                    board = activeGame.currentBoard,
                    hypotheses = hypotheses,
                    moveNumber = moveNumber,
                    learner = pronunciationLearner
                )
                when (response) {
                    ConfirmationResponse.Accept -> {
                        recordVoiceStat(true)
                        confirmPendingVoiceAction()
                        return
                    }
                    ConfirmationResponse.Cancel, ConfirmationResponse.RejectOnly -> {
                        recordVoiceStat(true)
                        cancelPendingVoiceAction()
                        return
                    }
                    ConfirmationResponse.RepeatQuestion -> {
                        recordVoiceStat(true)
                        val q = st.pendingConfirmationPrompt ?: "¿Confirmas esta acción? Di sí o no."
                        voiceBridge.speak(q, forceEvenIfDisabled = true)
                        return
                    }
                    else -> Unit
                }
            }
        }

        val outcome = SpanishChessVoiceParser.parseWithAlternatives(
            board = activeGame.currentBoard,
            hypotheses = hypotheses,
            moveNumber = moveNumber,
            learner = pronunciationLearner,
            calibrationProfile = _calibrationProfile.value
        )
        val traceEngineId = voiceBridge.lastDecodeEngineId
        val traceHasConf = voiceBridge.lastDecodeHasNativeConfidence
        val traceDecMs = voiceBridge.lastDecodeLatencyMs
        val traceVadMs = voiceBridge.lastVadLatencyMs
        val traceTotMs = traceVadMs + traceDecMs
        val traceRt = voiceBridge.runtimeDiagnostics.value
        val traceNorm = SpanishChessVoiceParser.normalizeText(rawText)
        val traceFen = activeGame.currentBoard.toFen()
        val traceModality = when (st.modality) {
            TrainingModality.PHYSICAL_BOARD_VOICE -> "Tablero físico"
            TrainingModality.BLINDFOLD_VOICE -> "A ciegas"
            else -> "Tablero digital"
        }
        val traceNBest = if (traceHasConf) {
            hypotheses.take(5).joinToString(" | ") { "\"${it.text}\"=${"%.2f".format(it.confidence)}" }
        } else {
            hypotheses.take(5).joinToString(" | ") { "\"${it.text}\"" }
        }
        val traceScore = if (traceHasConf) {
            hypotheses.take(3).joinToString(", ") { "${"%.2f".format(it.confidence)}" }
        } else "No provista"
        fun logFailure(kind: VoiceFailureKind, reason: String) {
            val enrichedReason = if (traceRt.digitalSilenceDetected) "$reason (silencio digital)" else reason
            voiceBridge.failureReportLog.recordInCurrentSession(
                kind = kind,
                modality = traceModality,
                screenState = traceRt.screenStateLabel,
                fen = traceFen,
                rawText = rawText,
                normalizedText = traceNorm,
                nBestSummary = traceNBest,
                rejectionReason = enrichedReason,
                vadMs = traceVadMs,
                decMs = traceDecMs,
                totMs = traceTotMs
            )
        }
        fun logTrace(kind: AsrPipelineOutcomeKind, candidates: String = "", reason: String = "") {
            voiceBridge.traceLog.record(
                AsrPipelineTraceEntry(
                    engineId = traceEngineId,
                    rawText = rawText,
                    alternativesSummary = hypotheses.take(3).joinToString(" | ") { it.text },
                    hasNativeConfidence = traceHasConf,
                    scoreSummary = traceScore,
                    normalizedText = traceNorm,
                    chessCandidates = candidates,
                    outcomeKind = kind,
                    rejectionReason = reason,
                    captureState = traceRt.signalHealthLabel,
                    screenState = traceRt.screenStateLabel,
                    audioInterruptionNote = traceRt.lastRestartReason,
                    decodeLatencyMs = traceDecMs,
                    totalLatencyMs = traceTotMs
                )
            )
        }

        // 1b) Respuesta corta de desambiguación en Modo directo (AUT-12G):
        //     Ej.: "¿Corto o largo?" -> "corto", "¿Dama, torre, alfil o caballo?" -> "dama",
        //     "¿De e o ce?" -> "ce", "¿En de cinco o e cinco?" -> "de cinco".
        if (st.ambiguousCandidates.size >= 2 && activePending == null) {
            val narrowed = narrowAmbiguousCandidatesByShortReply(activeGame.currentBoard, st.ambiguousCandidates, rawText)
            if (narrowed != null) {
                recordVoiceStat(true)
                _gameState.value = st.copy(ambiguousCandidates = emptyList(), pendingConfirmationPrompt = null)
                applyUserMoveInGame(narrowed, spokenByVoice = true, confirmedByVoiceDialog = false)
                return
            }
        }

        // Si la partida está en pausa, solo aceptar comandos de reanudación o consulta
        if (st.isGamePaused && outcome !is VoiceUtteranceOutcome.Command) {
            voiceBridge.speak("La partida está en pausa. Di continúa para seguir.")
            return
        }

        when (outcome) {
            is VoiceUtteranceOutcome.Command -> {
                recordVoiceStat(true)
                logTrace(AsrPipelineOutcomeKind.EXECUTED, candidates = "Cmd ${outcome.command.name}")
                when (outcome.command) {
                    VoiceCommand.REPEAT_LAST_MOVE -> repeatLastSpokenMove()
                    VoiceCommand.UNDO_MOVE -> undoLastMoveInGame(fromVoiceCorrect = false)
                    VoiceCommand.REDO_MOVE -> redoLastUndoneMoveInGame()
                    VoiceCommand.CORRECT_MOVE -> {
                        if (pendingConfirmation != null) {
                            requestVoiceCorrectionFromButton()
                        } else {
                            undoLastMoveInGame(fromVoiceCorrect = true)
                        }
                    }
                    VoiceCommand.HINT -> requestGameHint()
                    VoiceCommand.PAUSE_GAME -> pauseGameByVoice()
                    VoiceCommand.RESUME_GAME -> resumeGameByVoice()
                    VoiceCommand.QUERY_TURN -> {
                        val msg = when {
                            st.isGameOver -> "Fin de partida."
                            st.isGamePaused -> "Pausa."
                            st.isUserTurn -> "Tu turno."
                            else -> "Turno rival."
                        }
                        _gameState.value = st.copy(feedbackBanner = msg, isFeedbackError = false)
                        voiceBridge.speak(msg)
                    }
                    VoiceCommand.QUERY_MOVE_NUMBER -> {
                        val msg = "Jugada $moveNumber."
                        _gameState.value = st.copy(feedbackBanner = msg, isFeedbackError = false)
                        voiceBridge.speak(msg)
                    }
                    VoiceCommand.QUERY_REMAINING_TIME -> {
                        val msg = if (!st.timeControlEnabled) {
                            "Sin reloj."
                        } else {
                            val clk = _clockState.value
                            val myMs = if (st.userColor == Color.WHITE) clk.whiteRemainingMs else clk.blackRemainingMs
                            val totalSec = (myMs / 1000L).coerceAtLeast(0L)
                            val mins = totalSec / 60L
                            val secs = totalSec % 60L
                            when {
                                mins > 0 && secs > 0 -> "$mins minutos y $secs segundos."
                                mins > 0 -> "$mins minutos."
                                else -> "$secs segundos."
                            }
                        }
                        _gameState.value = st.copy(feedbackBanner = msg, isFeedbackError = false)
                        voiceBridge.speak(msg)
                    }
                    VoiceCommand.SHOW_POSITION -> {
                        if (_screen.value == AppScreen.PHYSICAL_BOARD || _screen.value == AppScreen.BLINDFOLD) {
                            setShowPositionOverlay(true)
                            _gameState.value = _gameState.value.copy(
                                feedbackBanner = "Posición visible.",
                                isFeedbackError = false
                            )
                            if (shouldSpeakMovesInModality(st.modality)) voiceBridge.speak("Listo.")
                        }
                    }
                    VoiceCommand.HIDE_POSITION -> {
                        if (_screen.value == AppScreen.PHYSICAL_BOARD || _screen.value == AppScreen.BLINDFOLD) {
                            setShowPositionOverlay(false)
                            _gameState.value = _gameState.value.copy(
                                feedbackBanner = "Posición oculta.",
                                isFeedbackError = false
                            )
                            if (shouldSpeakMovesInModality(st.modality)) voiceBridge.speak("Listo.")
                        }
                    }
                    VoiceCommand.SHOW_BOARD_STATUS -> {
                        val turn = if (activeGame.sideToMove == Color.WHITE) "blancas" else "negras"
                        val msg = "Jugada $moveNumber, $turn."
                        _gameState.value = st.copy(feedbackBanner = msg, isFeedbackError = false)
                        voiceBridge.speak(msg)
                    }
                    VoiceCommand.NEW_GAME -> {
                        // AUT-12H Sección 7: Por voz, "Nueva partida" claro inicia directamente con la
                        // configuración vigente sin diálogo de confirmación verbal. Los botones manuales
                        // conservan NewGameProtectionDialog.
                        val topConf = hypotheses.firstOrNull()?.confidence ?: 1.0f
                        if (topConf >= 0.62f || activeGame.history.isEmpty() || st.isGameOver) {
                            restartCurrentGameWithSameConfig()
                        } else {
                            playRepeatCueOrSpeak()
                        }
                    }
                    VoiceCommand.RESIGN_REQUEST -> {
                        if (st.isGameOver) {
                            voiceBridge.speak("La partida ya finalizó.")
                        } else {
                            pendingConfirmation = PendingVoiceConfirmation.ResignConfirmation
                            val prompt = "¿Seguro que deseas abandonar la partida? Di sí para confirmar o no para continuar."
                            _gameState.value = st.copy(
                                pendingConfirmationPrompt = prompt,
                                feedbackBanner = prompt,
                                isFeedbackError = false
                            )
                            voiceBridge.updateConfirmationOnlyContext(active = true, willSpeakImmediately = true, allowMoveCorrection = false)
                            voiceBridge.speak(prompt, forceEvenIfDisabled = true)
                        }
                    }
                    VoiceCommand.CONFIRM_YES, VoiceCommand.CONFIRM_NO -> Unit
                }
            }
            is VoiceUtteranceOutcome.NeedsConfirmation -> {
                if (!st.isUserTurn) return
                recordVoiceStat(true)
                logTrace(
                    AsrPipelineOutcomeKind.AMBIGUOUS,
                    candidates = outcome.candidates.joinToString { it.toUci() },
                    reason = "Requiere confirmación / desambiguación"
                )
                logFailure(
                    VoiceFailureKind.AMBIGUOUS,
                    "ambigua / requiere confirmación (${outcome.confusionTag})"
                )
                if (_preferences.value.voiceConfirmationMode == com.chessvoice.core.voice.VoiceConfirmationMode.DIRECT_MODE) {
                    // Modo directo (AUT-12F / AUT-12M): sin Sí/No; pedir únicamente «Repite» sin modificar el tablero
                    lastHeardBeforeUndoOrCorrection = outcome.spokenInput
                    _gameState.value = st.copy(
                        pendingConfirmationPrompt = null,
                        ambiguousCandidates = emptyList(),
                        feedbackBanner = "Repite.",
                        isFeedbackError = true
                    )
                    playRepeatCueOrSpeak()
                } else {
                    requestMoveConfirmationFromReina(
                        spokenRaw = outcome.spokenInput,
                        candidates = outcome.candidates,
                        prompt = outcome.confirmationPrompt,
                        previousMisheardRaw = lastHeardBeforeUndoOrCorrection,
                        loopCount = 0
                    )
                }
            }
            is VoiceUtteranceOutcome.MoveAttempt -> {
                if (!st.isUserTurn) return
                when (val res = outcome.resolution) {
                    is MoveResolution.Resolved -> {
                        recordVoiceStat(true)
                        val mode = _preferences.value.voiceConfirmationMode
                        val needsGuard = if (traceHasConf) {
                            SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(
                                mode = mode,
                                outcome = outcome,
                                hypotheses = hypotheses,
                                board = activeGame.currentBoard
                            )
                        } else {
                            // AUT-12I: motor sin confianza nativa (p. ej. Moonshine).
                            // NO inventar scores; aplicar guardia anti-ruido solo en palabras aisladas cortas.
                            traceNorm in setOf("corto", "largo")
                        }
                        if (needsGuard && mode == com.chessvoice.core.voice.VoiceConfirmationMode.DIRECT_MODE) {
                            val guardReason = if (traceHasConf) "baja confianza / brecha insuficiente en modo directo" else "palabra aislada de riesgo ambiental"
                            logTrace(
                                AsrPipelineOutcomeKind.REPEAT,
                                candidates = res.move.toUci(),
                                reason = guardReason
                            )
                            logFailure(VoiceFailureKind.REPEAT, guardReason)
                            // En modo directo, si existe incertidumbre real, pedir únicamente «Repite» sin mover
                            lastHeardBeforeUndoOrCorrection = rawText
                            lastRetryContext = Triple(rawText, st.gameId, System.currentTimeMillis())
                            _gameState.value = st.copy(
                                pendingConfirmationPrompt = null,
                                ambiguousCandidates = emptyList(),
                                feedbackBanner = "Repite.",
                                isFeedbackError = true
                            )
                            playRepeatCueOrSpeak()
                        } else if (needsGuard) {
                            val question = ChessMoveSpeechFormatter.formatConfirmationQuestion(activeGame.currentBoard, res.move)
                            requestMoveConfirmationFromReina(
                                spokenRaw = rawText,
                                candidates = listOf(res.move),
                                prompt = question,
                                previousMisheardRaw = lastHeardBeforeUndoOrCorrection,
                                loopCount = 0
                            )
                        } else {
                            // AUT-12H Sección 6: Aprendizaje PROVISIONAL local tras un "Repite" resuelto.
                            // Solo se consolida como confirmado con evidencia independiente (>= 2 veces),
                            // y se invalida automáticamente si el usuario ejecuta "Retrocede".
                            val retryCtx = lastRetryContext
                            val withinRetryWindow = retryCtx != null &&
                                retryCtx.second == st.gameId &&
                                (System.currentTimeMillis() - retryCtx.third) <= 20_000L
                            if (withinRetryWindow && retryCtx != null) {
                                val canonical = ChessMoveSpeechFormatter.formatNaturalMovePhrase(activeGame.currentBoard, res.move)
                                val plyAfterMove = activeGame.history.size + 1
                                pronunciationLearner.recordProvisionalAssociation(
                                    heardRaw = retryCtx.first,
                                    canonicalChessPhrase = canonical,
                                    gameId = st.gameId,
                                    ply = plyAfterMove
                                )
                                refreshLearnedProfileFlows()
                                lastRetryContext = null
                            } else if (lastHeardBeforeUndoOrCorrection != null) {
                                val canonical = ChessMoveSpeechFormatter.formatNaturalMovePhrase(activeGame.currentBoard, res.move)
                                val plyAfterMove = activeGame.history.size + 1
                                pronunciationLearner.recordProvisionalAssociation(
                                    heardRaw = lastHeardBeforeUndoOrCorrection!!,
                                    canonicalChessPhrase = canonical,
                                    gameId = st.gameId,
                                    ply = plyAfterMove
                                )
                                refreshLearnedProfileFlows()
                            }
                            lastHeardBeforeUndoOrCorrection = null
                            pendingConfirmation = null
                            logTrace(AsrPipelineOutcomeKind.EXECUTED, candidates = res.move.toUci())
                            applyUserMoveInGame(res.move, spokenByVoice = true, confirmedByVoiceDialog = false)
                        }
                    }
                    is MoveResolution.Ambiguous -> {
                        recordVoiceStat(true)
                        logTrace(
                            AsrPipelineOutcomeKind.AMBIGUOUS,
                            candidates = res.candidates.joinToString { it.toUci() },
                            reason = "Múltiples jugadas legales compatibles"
                        )
                        logFailure(
                            VoiceFailureKind.AMBIGUOUS,
                            "ambigua (${res.candidates.size} jugadas legales compatibles)"
                        )
                        val question = ChessMoveSpeechFormatter.formatAmbiguityQuestion(
                            activeGame.currentBoard,
                            res.candidates
                        )
                        if (_preferences.value.voiceConfirmationMode == com.chessvoice.core.voice.VoiceConfirmationMode.DIRECT_MODE) {
                            // En modo directo (AUT-12G): preguntar ÚNICAMENTE el dato mínimo diferenciador
                            // (p. ej. "¿Corto o largo?", "¿En de cinco o e cinco?", "¿De ce o e?")
                            _gameState.value = st.copy(
                                pendingConfirmationPrompt = null,
                                ambiguousCandidates = res.candidates,
                                feedbackBanner = question,
                                isFeedbackError = false
                            )
                            if (_preferences.value.ttsEnabled) {
                                voiceBridge.speak(question, forceEvenIfDisabled = true)
                            }
                        } else {
                            requestMoveConfirmationFromReina(
                                spokenRaw = rawText,
                                candidates = res.candidates,
                                prompt = question,
                                previousMisheardRaw = lastHeardBeforeUndoOrCorrection,
                                loopCount = 0
                            )
                        }
                    }
                    MoveResolution.Invalid -> {
                        logTrace(
                            AsrPipelineOutcomeKind.ILLEGAL,
                            reason = outcome.illegalExplanation.orEmpty()
                        )
                        handleIllegalVoiceMoveAttempt(rawText, outcome.illegalExplanation, moveNumber)
                    }
                }
            }
            VoiceUtteranceOutcome.Unrecognized -> {
                // Error de reconocimiento — registrado por separado de los errores de ajedrez
                recordVoiceStat(recognized = false, errorCategory = VoiceErrorCategory.RECOGNITION_ERROR)
                logTrace(
                    AsrPipelineOutcomeKind.UNRECOGNIZED,
                    reason = "Sin coincidencia en gramática/parser"
                )
                logFailure(
                    VoiceFailureKind.UNRECOGNIZED,
                    if (traceNorm.isBlank()) "OOV / vacío" else "sin coincidencia en gramática/parser"
                )
                lastHeardBeforeUndoOrCorrection = rawText
                lastRetryContext = Triple(rawText, st.gameId, System.currentTimeMillis())
                _gameState.value = st.copy(
                    sessionRecognitionErrors = st.sessionRecognitionErrors + 1,
                    feedbackBanner = if (_preferences.value.voiceConfirmationMode == com.chessvoice.core.voice.VoiceConfirmationMode.DIRECT_MODE) {
                        "Repite."
                    } else {
                        "No reconocido: «$rawText». Repite."
                    },
                    isFeedbackError = true
                )
                if (st.modality == TrainingModality.BLINDFOLD_VOICE ||
                    st.modality == TrainingModality.PHYSICAL_BOARD_VOICE ||
                    _preferences.value.voiceConfirmationMode == com.chessvoice.core.voice.VoiceConfirmationMode.DIRECT_MODE
                ) {
                    playRepeatCueOrSpeak()
                }
            }
        }
    }

    private fun narrowAmbiguousCandidatesByShortReply(
        board: ChessBoard,
        candidates: List<Move>,
        rawReply: String
    ): Move? {
        val norm = SpanishChessVoiceParser.normalizeText(rawReply)
        if (norm.isBlank()) return null
        // 1) Enroque corto / largo
        val castleHits = when (norm) {
            "corto", "el corto", "enroque corto" -> candidates.filter { it.isCastleKingSide }
            "largo", "el largo", "enroque largo" -> candidates.filter { it.isCastleQueenSide }
            else -> emptyList()
        }
        if (castleHits.size == 1) return castleHits.first()

        // 2) Pieza de coronación
        val promoType = when (norm) {
            "dama", "reina", "la dama", "la reina" -> PieceType.QUEEN
            "torre", "la torre" -> PieceType.ROOK
            "alfil", "el alfil" -> PieceType.BISHOP
            "caballo", "el caballo" -> PieceType.KNIGHT
            else -> null
        }
        if (promoType != null) {
            val promoHits = candidates.filter { it.promotion == promoType }
            if (promoHits.size == 1) return promoHits.first()
        }

        // 2b) Pieza atacante ("con el alfil", "con la dama", "con el caballo", "con la torre")
        val conPieceMatch = Regex("^(?:con\\s+)?(?:el|la|mi)?\\s*(peon|caballo|alfil|torre|dama|reina|rey)$").matchEntire(norm)
        if (conPieceMatch != null && norm.startsWith("con ")) {
            val attacker = when (conPieceMatch.groupValues[1]) {
                "peon" -> PieceType.PAWN
                "caballo" -> PieceType.KNIGHT
                "alfil" -> PieceType.BISHOP
                "torre" -> PieceType.ROOK
                "dama", "reina" -> PieceType.QUEEN
                "rey" -> PieceType.KING
                else -> null
            }
            if (attacker != null) {
                val byAttacker = candidates.filter { board.pieceAt(it.from)?.type == attacker }
                if (byAttacker.size == 1) return byAttacker.first()
            }
        }

        // 3) Columna de origen ("e", "ce", "la e", "de la e", "el caballo de ge", "caballo de ge")
        val pieceOriginMatch = Regex("^(?:el|la)?\\s*(?:peon|caballo|alfil|torre|dama|reina|rey)?\\s*(?:de\\s+(?:la\\s+)?)?(a|ah|ha|b|be|ve|c|ce|se|d|de|e|eh|he|f|efe|g|ge|je|h|hache|ache)$").matchEntire(norm)
        val fileToken = pieceOriginMatch?.groupValues?.get(1)
            ?: norm.removePrefix("de la ").removePrefix("la ").removePrefix("de ").trim()
        val fileIdx = when (fileToken) {
            "a", "ah", "ha" -> 0
            "b", "be", "ve" -> 1
            "c", "ce", "se" -> 2
            "d", "de" -> 3
            "e", "eh", "he" -> 4
            "f", "efe" -> 5
            "g", "ge", "je" -> 6
            "h", "hache", "ache" -> 7
            else -> null
        }
        if (fileIdx != null) {
            val byFrom = candidates.filter { it.from.file == fileIdx }
            if (byFrom.size == 1) return byFrom.first()
        }

        // 4) Casilla de destino ("de cinco", "e cinco", "en de cinco", "por de cinco")
        val byDest = candidates.filter { cand ->
            val destSpoken = SpanishChessVoiceParser.normalizeText(
                com.chessvoice.core.voice.SpanishChessGrammar.squarePhrase(cand.to)
            )
            val normClean = norm.removePrefix("por ").removePrefix("en ").removePrefix("a ").trim()
            normClean == destSpoken || normClean == cand.to.algebraic
        }
        if (byDest.size == 1) return byDest.first()
        return null
    }

    private fun requestMoveConfirmationFromReina(
        spokenRaw: String,
        candidates: List<Move>,
        prompt: String,
        previousMisheardRaw: String?,
        loopCount: Int
    ) {
        val st = _gameState.value
        pendingConfirmation = PendingVoiceConfirmation.MoveConfirmation(
            spokenRaw = spokenRaw,
            candidates = candidates,
            prompt = prompt,
            boardFen = activeGame.toFen(),
            gameId = st.gameId,
            previousMisheardRaw = previousMisheardRaw,
            correctionLoopCount = loopCount
        )
        _gameState.value = st.copy(
            ambiguousCandidates = candidates,
            pendingConfirmationPrompt = prompt,
            feedbackBanner = "Reina: $prompt",
            isFeedbackError = false
        )
        voiceBridge.clearDuplicateGuard()
        voiceBridge.updateConfirmationOnlyContext(
            active = true,
            willSpeakImmediately = true,
            allowMoveCorrection = true
        )
        voiceBridge.speak(prompt, forceEvenIfDisabled = true)
    }

    private fun handleDirectCorrectionDuringConfirmation(
        previousPending: PendingVoiceConfirmation.MoveConfirmation,
        correction: ConfirmationResponse.DirectCorrection,
        moveNumber: Int
    ) {
        val st = _gameState.value
        val rejectedMisheard = previousPending.previousMisheardRaw ?: previousPending.spokenRaw
        val nextLoop = previousPending.correctionLoopCount + 1

        when (val out = correction.outcome) {
            is VoiceUtteranceOutcome.Command -> {
                pendingConfirmation = null
                _gameState.value = st.copy(pendingConfirmationPrompt = null, ambiguousCandidates = emptyList())
                handleGameVoiceInput(listOf(AsrHypothesis(correction.correctedText, 1.0f)))
            }
            is VoiceUtteranceOutcome.MoveAttempt -> when (val res = out.resolution) {
                is MoveResolution.Resolved -> {
                    recordVoiceStat(true)
                    if (nextLoop >= 3) {
                        val question = ChessMoveSpeechFormatter.formatConfirmationQuestion(activeGame.currentBoard, res.move)
                        requestMoveConfirmationFromReina(
                            spokenRaw = correction.correctedText,
                            candidates = listOf(res.move),
                            prompt = "$question Di sí para confirmar, cancela, o toca el tablero.",
                            previousMisheardRaw = rejectedMisheard,
                            loopCount = nextLoop
                        )
                    } else {
                        val question = ChessMoveSpeechFormatter.formatConfirmationQuestion(activeGame.currentBoard, res.move)
                        requestMoveConfirmationFromReina(
                            spokenRaw = correction.correctedText,
                            candidates = listOf(res.move),
                            prompt = question,
                            previousMisheardRaw = rejectedMisheard,
                            loopCount = nextLoop
                        )
                    }
                }
                is MoveResolution.Ambiguous -> {
                    recordVoiceStat(true)
                    val question = ChessMoveSpeechFormatter.formatAmbiguityQuestion(activeGame.currentBoard, res.candidates)
                    requestMoveConfirmationFromReina(
                        spokenRaw = correction.correctedText,
                        candidates = res.candidates,
                        prompt = question,
                        previousMisheardRaw = rejectedMisheard,
                        loopCount = nextLoop
                    )
                }
                MoveResolution.Invalid -> {
                    pendingConfirmation = null
                    lastHeardBeforeUndoOrCorrection = rejectedMisheard
                    handleIllegalVoiceMoveAttempt(correction.correctedText, out.illegalExplanation, moveNumber)
                }
            }
            is VoiceUtteranceOutcome.NeedsConfirmation -> {
                recordVoiceStat(true)
                requestMoveConfirmationFromReina(
                    spokenRaw = correction.correctedText,
                    candidates = out.candidates,
                    prompt = out.confirmationPrompt,
                    previousMisheardRaw = rejectedMisheard,
                    loopCount = nextLoop
                )
            }
            VoiceUtteranceOutcome.Unrecognized -> {
                requestVoiceCorrectionFromButton()
            }
        }
    }

    private fun handleIllegalVoiceMoveAttempt(
        rawText: String,
        illegalExplanation: String?,
        moveNumber: Int
    ) {
        val st = _gameState.value
        recordVoiceStat(recognized = false, errorCategory = VoiceErrorCategory.CHESS_ERROR)
        soundManager.playIllegalMove()
        val bannerMsg = illegalExplanation
            ?: "Jugada $moveNumber: «$rawText» es ilegal."
        val spokenShort = if (st.modality == TrainingModality.BLINDFOLD_VOICE) {
            "Jugada ilegal, jugada $moveNumber."
        } else {
            "Jugada ilegal."
        }
        _gameState.value = st.copy(
            sessionChessErrors = st.sessionChessErrors + 1,
            pendingConfirmationPrompt = null,
            ambiguousCandidates = emptyList(),
            feedbackBanner = bannerMsg,
            isFeedbackError = true
        )
        if (shouldSpeakMovesInModality(st.modality)) {
            voiceBridge.speak(spokenShort)
        }
    }

    private fun handleTacticsVoiceInput(rawText: String) {
        val st = _tacticsState.value
        val outcome = SpanishChessVoiceParser.parse(tacticsGame.currentBoard, rawText)
        when (outcome) {
            is VoiceUtteranceOutcome.Command -> {
                recordVoiceStat(true)
                when (outcome.command) {
                    VoiceCommand.REPEAT_LAST_MOVE -> repeatTacticsInstruction()
                    VoiceCommand.HINT -> requestTacticsHint()
                    VoiceCommand.UNDO_MOVE -> resetCurrentTacticsPuzzle()
                    else -> Unit
                }
            }
            is VoiceUtteranceOutcome.NeedsConfirmation -> {
                if (st.solvedCurrent) return
                recordVoiceStat(true)
                _tacticsState.value = st.copy(
                    feedbackMessage = outcome.confirmationPrompt,
                    isErrorFeedback = false
                )
                voiceBridge.speak(outcome.confirmationPrompt)
            }
            is VoiceUtteranceOutcome.MoveAttempt -> {
                if (st.solvedCurrent) return
                when (val res = outcome.resolution) {
                    is MoveResolution.Resolved -> {
                        recordVoiceStat(true)
                        applyTacticsUserMove(res.move)
                    }
                    is MoveResolution.Ambiguous -> {
                        recordVoiceStat(true)
                        val q = ChessMoveSpeechFormatter.formatAmbiguityQuestion(tacticsGame.currentBoard, res.candidates)
                        _tacticsState.value = st.copy(feedbackMessage = q, isErrorFeedback = false)
                        voiceBridge.speak(q)
                    }
                    MoveResolution.Invalid -> {
                        recordVoiceStat(false)
                        val msg = "Jugada ilegal en esta posición: «$rawText»."
                        _tacticsState.value = st.copy(feedbackMessage = msg, isErrorFeedback = true)
                        voiceBridge.speak("Jugada ilegal.")
                    }
                }
            }
            VoiceUtteranceOutcome.Unrecognized -> {
                recordVoiceStat(false)
                _tacticsState.value = st.copy(
                    feedbackMessage = "No entendí «$rawText». Di tu jugada o toca el tablero.",
                    isErrorFeedback = true
                )
            }
        }
    }

    private fun applyUserMoveInGame(
        move: Move,
        spokenByVoice: Boolean = false,
        confirmedByVoiceDialog: Boolean = false
    ) {
        if (!_gameState.value.isUserTurn || !settleClock()) return
        val st = _gameState.value
        val plyBefore = activeGame.history.size
        // Guardar instantánea exacta del reloj antes de aplicar la jugada (para restaurar al retroceder)
        clockSnapshotsByPly[plyBefore] = _clockState.value
        val boardBefore = activeGame.currentBoard.copy()
        val played = activeGame.playMove(move) ?: return
        redoStack.clear()
        voiceBridge.clearDuplicateGuard()
        val statusAfter = activeGame.status()

        val incMs = if (st.timeControlEnabled) st.clockConfig.incrementSeconds * 1000L else 0L
        val curClock = _clockState.value
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val holder = com.chessvoice.core.data.ActiveSessionProClockHolder
        val turnSpentMs = if (holder.activeGameLastTurnAtMs > 0L) (nowElapsedMs - holder.activeGameLastTurnAtMs).coerceAtLeast(0L) else 0L
        val userMoveNum = (activeGame.history.size + 1) / 2
        val tr = com.chessvoice.core.data.SessionProClockBridge.applyMoveTransition(
            proConfig = holder.activeGameProConfig,
            defaultIncrementMs = incMs,
            mover = st.userColor,
            moveNumberCompleted = userMoveNum,
            turnElapsedMs = turnSpentMs,
            whiteRemainingMs = curClock.whiteRemainingMs,
            blackRemainingMs = curClock.blackRemainingMs,
            whiteStageIndex = holder.activeGameWhiteStageIndex,
            blackStageIndex = holder.activeGameBlackStageIndex,
            whiteDurationsMs = holder.activeGameWhiteDurationsMs,
            blackDurationsMs = holder.activeGameBlackDurationsMs
        )
        holder.activeGameWhiteStageIndex = tr.nextWhiteStageIndex
        holder.activeGameBlackStageIndex = tr.nextBlackStageIndex
        holder.activeGameWhiteDurationsMs = tr.whiteDurationsMs
        holder.activeGameBlackDurationsMs = tr.blackDurationsMs
        holder.activeGameLastTurnAtMs = nowElapsedMs
        val nextWhiteMs = if (st.timeControlEnabled) tr.nextWhiteMs else curClock.whiteRemainingMs
        val nextBlackMs = if (st.timeControlEnabled) tr.nextBlackMs else curClock.blackRemainingMs
        val nextClock = ClockUiState(nextWhiteMs, nextBlackMs)
        _clockState.value = nextClock
        clockSnapshotsByPly[activeGame.history.size] = nextClock

        val userConfirmationSpoken = ChessMoveSpeechFormatter.formatUserMoveConfirmation(
            boardBefore = boardBefore,
            move = played.move,
            statusAfter = statusAfter,
            sanHint = played.san
        )
        val speakAllowed = shouldSpeakMovesInModality(st.modality)
        // Si el usuario acaba de confirmar con Reina ("¿Caballo efe tres?" -> "Sí"), no repetimos la misma frase;
        // suena el tablero y luego Reina anuncia la respuesta del rival (Sección 4).
        val shouldAnnounceUserMove = speakAllowed && !confirmedByVoiceDialog && (
            st.modality == TrainingModality.PHYSICAL_BOARD_VOICE ||
                st.modality == TrainingModality.BLINDFOLD_VOICE ||
                spokenByVoice
            )
        lastUserMoveSpokenByVoice = shouldAnnounceUserMove

        val updated = st.copy(
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = statusAfter,
            moveHistorySan = activeGame.history.map { it.san },
            lastMove = played.move,
            lastSpokenAnnouncement = userConfirmationSpoken,
            selectedSquare = null,
            legalTargets = emptySet(),
            pendingPromotionMoves = emptyList(),
            ambiguousCandidates = emptyList(),
            pendingConfirmationPrompt = null,
            hintFromSquare = null,
            hintToSquare = null,
            hintLevel = 0,
            hintMessage = "",
            whiteRemainingMs = nextWhiteMs,
            blackRemainingMs = nextBlackMs,
            learnedCorrectionsCount = pronunciationLearner.allEntries().size,
            canRedo = false,
            feedbackBanner = userConfirmationSpoken,
            isFeedbackError = false
        )
        _gameState.value = updated
        persistActiveSession()
        syncVoiceContextForCurrentScreen()

        if (statusAfter.isGameOver) {
            stopClock()
            stopBackgroundVoiceContinuity()
            resourceManager.onGameEnded()
            val outcome = when (statusAfter) {
                is GameStatus.Checkmate -> if (statusAfter.winner == st.userColor) MatchOutcome.WIN else MatchOutcome.LOSS
                else -> MatchOutcome.DRAW
            }
            soundManager.playGameOver(outcome)
            recordCompletedMatchIfNeeded(outcome)
            if (speakAllowed) {
                voiceBridge.speak(userConfirmationSpoken, initialDelayMs = MOVE_SFX_TO_VOICE_GAP_MS)
            }
        } else {
            soundManager.playForAppliedMove(boardBefore, played.move, statusAfter)
            notifyBackgroundServiceIfRunning()
            if (shouldAnnounceUserMove) {
                voiceBridge.speak(userConfirmationSpoken, queueAdd = false, initialDelayMs = MOVE_SFX_TO_VOICE_GAP_MS)
            }
            triggerEngineMove()
        }
    }

    private fun triggerEngineMove() {
        engineJob?.cancel()
        val st = _gameState.value
        if (st.isGameOver) return

        _gameState.value = st.copy(
            engineThinking = true,
            feedbackBanner = "${st.difficultyTier.avatarName} está pensando…",
            isFeedbackError = false
        )
        syncVoiceContextForCurrentScreen()

        engineJob = scope.launch {
            // AUT-13E: serializar voz y cálculo (half-duplex estricto) para que Stockfish/Rodent
            // NO compitan por CPU mientras Supertonic 3 sintetiza o drena AudioTrack.
            voiceBridge.awaitSpeechIdle(postSilenceMs = ENGINE_AFTER_SPEECH_GAP_MS)
            ensureActive()
            if (_gameState.value.gameId != st.gameId || _gameState.value.isGameOver) return@launch
            val fen = activeGame.toFen()
            val uciHistory = activeGame.history.map { it.move.toUci() }
            val initialFen = activeGame.initialFen
            val clock = _clockState.value
            val remaining = when {
                !st.timeControlEnabled -> null
                activeGame.sideToMove == Color.WHITE -> clock.whiteRemainingMs
                else -> clock.blackRemainingMs
            }
            val decision = try {
                withContext(Dispatchers.Default) {
                    personalitySelector.chooseMoveWithDetails(
                        fen = fen,
                        uciHistory = uciHistory,
                        profile = st.personality,
                        initialFen = initialFen,
                        remainingTimeMs = remaining,
                        baseMoveTimeMs = st.thinkingTimeMs
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            ensureActive()
            if (_gameState.value.gameId != st.gameId || activeGame.toFen() != fen ||
                _gameState.value.isGameOver || !settleClock()) return@launch

            if (decision == null) {
                _gameState.value = _gameState.value.copy(
                    engineThinking = false,
                    engineDisplayName = engineGateway.engineDisplayName,
                    feedbackBanner = "No fue posible calcular una jugada.",
                    isFeedbackError = true
                )
                return@launch
            }

            val boardBefore = activeGame.currentBoard.copy()
            val played = activeGame.playMove(decision.move)
            if (played == null) {
                _gameState.value = _gameState.value.copy(engineThinking = false)
                return@launch
            }

            engineByPly = engineByPly + (activeGame.history.size to decision.sourceId)
            val cur = _gameState.value
            val statusAfter = activeGame.status()
            val incMs = if (cur.timeControlEnabled) cur.clockConfig.incrementSeconds * 1000L else 0L
            val curClock = _clockState.value
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val holder = com.chessvoice.core.data.ActiveSessionProClockHolder
            val turnSpentMs = if (holder.activeGameLastTurnAtMs > 0L) (nowElapsedMs - holder.activeGameLastTurnAtMs).coerceAtLeast(0L) else 0L
            val engMoveNum = (activeGame.history.size + 1) / 2
            val engColor = if (cur.userColor == Color.WHITE) Color.BLACK else Color.WHITE
            val tr = com.chessvoice.core.data.SessionProClockBridge.applyMoveTransition(
                proConfig = holder.activeGameProConfig,
                defaultIncrementMs = incMs,
                mover = engColor,
                moveNumberCompleted = engMoveNum,
                turnElapsedMs = turnSpentMs,
                whiteRemainingMs = curClock.whiteRemainingMs,
                blackRemainingMs = curClock.blackRemainingMs,
                whiteStageIndex = holder.activeGameWhiteStageIndex,
                blackStageIndex = holder.activeGameBlackStageIndex,
                whiteDurationsMs = holder.activeGameWhiteDurationsMs,
                blackDurationsMs = holder.activeGameBlackDurationsMs
            )
            holder.activeGameWhiteStageIndex = tr.nextWhiteStageIndex
            holder.activeGameBlackStageIndex = tr.nextBlackStageIndex
            holder.activeGameWhiteDurationsMs = tr.whiteDurationsMs
            holder.activeGameBlackDurationsMs = tr.blackDurationsMs
            holder.activeGameLastTurnAtMs = nowElapsedMs
            val nextWhiteMs = if (cur.timeControlEnabled) tr.nextWhiteMs else curClock.whiteRemainingMs
            val nextBlackMs = if (cur.timeControlEnabled) tr.nextBlackMs else curClock.blackRemainingMs
            val nextClock = ClockUiState(nextWhiteMs, nextBlackMs)
            _clockState.value = nextClock
            clockSnapshotsByPly[activeGame.history.size] = nextClock
            _engineDiagnostics.value = engineGateway.currentDiagnostics()

            val spokenMove = ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(
                boardBefore = boardBefore,
                move = played.move,
                statusAfter = statusAfter,
                sanHint = played.san
            )
            val queueAfterUser = lastUserMoveSpokenByVoice
            lastUserMoveSpokenByVoice = false

            _gameState.value = cur.copy(
                board = activeGame.currentBoard.copy(),
                fen = activeGame.toFen(),
                status = statusAfter,
                moveHistorySan = activeGame.history.map { it.san },
                lastMove = played.move,
                lastSpokenAnnouncement = spokenMove,
                lastMachineMoveAnnouncement = spokenMove,
                lastMachineMoveSan = played.san,
                engineThinking = false,
                engineDisplayName = sourceDisplayName(decision.sourceId),
                hintFromSquare = null,
                hintToSquare = null,
                hintLevel = 0,
                hintMessage = "",
                whiteRemainingMs = nextWhiteMs,
                blackRemainingMs = nextBlackMs,
                feedbackBanner = "${cur.difficultyTier.avatarName}: $spokenMove (${played.san})",
                isFeedbackError = false
            )

            persistActiveSession()
            val willSpeakReply = shouldSpeakMovesInModality(cur.modality)
            syncVoiceContextForCurrentScreen(willSpeakImmediately = willSpeakReply)

            if (statusAfter.isGameOver) {
                stopClock()
                stopBackgroundVoiceContinuity()
                resourceManager.onGameEnded()
                val outcome = when (statusAfter) {
                    is GameStatus.Checkmate -> if (statusAfter.winner == cur.userColor) MatchOutcome.WIN else MatchOutcome.LOSS
                    else -> MatchOutcome.DRAW
                }
                soundManager.playGameOver(outcome)
                recordCompletedMatchIfNeeded(outcome)
                if (willSpeakReply) {
                    voiceBridge.speak(spokenMove, queueAdd = queueAfterUser, initialDelayMs = MOVE_SFX_TO_VOICE_GAP_MS)
                }
            } else {
                soundManager.playForAppliedMove(boardBefore, played.move, statusAfter)
                resourceManager.onUserTurnStarted()
                notifyBackgroundServiceIfRunning()
                if (willSpeakReply) {
                    voiceBridge.speak(spokenMove, queueAdd = queueAfterUser, initialDelayMs = MOVE_SFX_TO_VOICE_GAP_MS)
                }
            }
        }
    }

    private fun applyTacticsUserMove(move: Move) {
        val st = _tacticsState.value
        val expectedUci = st.currentPuzzle.solutionUci.getOrNull(st.stepIndex) ?: return
        val boardBefore = tacticsGame.currentBoard.copy()

        if (move.toUci() != expectedUci) {
            val nextProg = st.progress.copy(
                currentStreak = 0,
                totalAttempts = st.progress.totalAttempts + 1,
                tacticalRating = (st.progress.tacticalRating - 10).coerceAtLeast(600)
            )
            tacticsProgressStore.save(nextProg)
            soundManager.playIllegalMove()
            val msg = "No es la mejor jugada (${move.toUci()}). Inténtalo de nuevo o pide una pista."
            _tacticsState.value = st.copy(
                selectedSquare = null,
                legalTargets = emptySet(),
                failedAttemptCount = st.failedAttemptCount + 1,
                feedbackMessage = msg,
                isErrorFeedback = true,
                progress = nextProg
            )
            voiceBridge.speak("Esa no es la solución. Intenta de nuevo.")
            return
        }

        val played = tacticsGame.playMove(move) ?: return
        val spokenUser = ChessMoveSpeechFormatter.formatSpokenMove(
            boardBefore = boardBefore,
            move = played.move,
            statusAfter = tacticsGame.status(),
            sanHint = played.san
        )
        val nextStep = st.stepIndex + 1

        if (nextStep >= st.currentPuzzle.solutionUci.size) {
            val alreadySolved = st.currentPuzzle.id in st.progress.solvedPuzzleIds
            val newStreak = st.progress.currentStreak + 1
            val deltaRating = if (!alreadySolved && st.hintLevel == 0 && st.failedAttemptCount == 0) 20 else 8
            val updatedProgress = st.progress.copy(
                solvedPuzzleIds = st.progress.solvedPuzzleIds + st.currentPuzzle.id,
                currentStreak = newStreak,
                bestStreak = maxOf(st.progress.bestStreak, newStreak),
                totalAttempts = st.progress.totalAttempts + 1,
                tacticalRating = (st.progress.tacticalRating + deltaRating).coerceAtMost(2600)
            )
            tacticsProgressStore.save(updatedProgress)
            soundManager.play(BoardSoundEffect.VICTORY)

            val solvedMsg = "¡Correcto! $spokenUser. Problema resuelto."
            _tacticsState.value = st.copy(
                board = tacticsGame.currentBoard.copy(),
                stepIndex = nextStep,
                solvedCurrent = true,
                selectedSquare = null,
                legalTargets = emptySet(),
                hintFromSquare = null,
                hintToSquare = null,
                lastMove = played.move,
                feedbackMessage = solvedMsg,
                isErrorFeedback = false,
                progress = updatedProgress
            )
            syncVoiceContextForCurrentScreen()
            voiceBridge.speak(solvedMsg)
            return
        }

        soundManager.playForAppliedMove(boardBefore, played.move, tacticsGame.status())
        _tacticsState.value = st.copy(
            board = tacticsGame.currentBoard.copy(),
            stepIndex = nextStep,
            selectedSquare = null,
            legalTargets = emptySet(),
            hintFromSquare = null,
            hintToSquare = null,
            lastMove = played.move,
            feedbackMessage = "¡Bien! $spokenUser. El rival responde…",
            isErrorFeedback = false
        )

        tacticsReplyJob?.cancel()
        val puzzleIdAtLaunch = st.currentPuzzle.id
        tacticsReplyJob = scope.launch {
            delay(450L)
            if (_tacticsState.value.currentPuzzle.id != puzzleIdAtLaunch) return@launch
            val replyUci = st.currentPuzzle.solutionUci.getOrNull(nextStep) ?: return@launch
            val beforeReply = tacticsGame.currentBoard.copy()
            val replyRec = tacticsGame.playUci(replyUci) ?: return@launch
            val spokenReply = ChessMoveSpeechFormatter.formatSpokenMove(
                boardBefore = beforeReply,
                move = replyRec.move,
                statusAfter = tacticsGame.status(),
                sanHint = replyRec.san
            )
            val msg = "Rival responde: $spokenReply. Encuentra el remate."
            _tacticsState.value = _tacticsState.value.copy(
                board = tacticsGame.currentBoard.copy(),
                stepIndex = nextStep + 1,
                lastMove = replyRec.move,
                hintLevel = 0,
                feedbackMessage = msg,
                isErrorFeedback = false
            )
            syncVoiceContextForCurrentScreen()
            voiceBridge.speak("Correcto. Rival juega $spokenReply. Tu turno.")
        }
    }

    private fun initTacticsStateFromProgress(progress: TacticsProgress) {
        _tacticsState.value = _tacticsState.value.copy(progress = progress)
        val firstUnsolved = BuiltInTacticsPack.puzzles.indexOfFirst { it.id !in progress.solvedPuzzleIds }
            .takeIf { it >= 0 } ?: 0
        loadTacticsPuzzle(null, firstUnsolved)
    }

    private fun loadTacticsPuzzle(difficulty: TacticsDifficulty?, index: Int) {
        tacticsReplyJob?.cancel()
        tacticsReplyJob = null
        val list = BuiltInTacticsPack.byDifficulty(difficulty).ifEmpty { BuiltInTacticsPack.puzzles }
        val safeIdx = index.coerceIn(0, list.lastIndex)
        val puzzle = list[safeIdx]
        tacticsGame = ChessGame.newGame(puzzle.fen).getOrThrow()
        val flipped = tacticsGame.sideToMove == Color.BLACK
        val sideLabel = if (tacticsGame.sideToMove == Color.WHITE) "Blancas" else "Negras"

        _tacticsState.value = _tacticsState.value.copy(
            selectedDifficulty = difficulty,
            currentPuzzle = puzzle,
            puzzleIndex = safeIdx,
            totalInFilter = list.size,
            board = tacticsGame.currentBoard.copy(),
            flipped = flipped,
            stepIndex = 0,
            solvedCurrent = false,
            failedAttemptCount = 0,
            hintLevel = 0,
            hintFromSquare = null,
            hintToSquare = null,
            selectedSquare = null,
            legalTargets = emptySet(),
            pendingPromotionMoves = emptyList(),
            lastMove = null,
            feedbackMessage = "Juegan $sideLabel · ${puzzle.theme}. Toca el tablero o dilo en voz alta.",
            isErrorFeedback = false
        )
        syncVoiceContextForCurrentScreen()
    }

    private fun restoreActiveSessionFromSnapshot(snap: ActiveSessionSnapshot) {
        val restored = snap.restoreGame().getOrNull() ?: return
        activeGame = restored
        engineByPly = snap.engineByPly
        val restoredTier = resolveDifficultyTier(snap.selectedLevel, snap.personalityId)
        val personality = restoredTier.toPersonalityProfile(BuiltInPersonalities.findById(snap.personalityId))
        voiceBridge.setInputMode(snap.voiceInputMode)
        _clockState.value = ClockUiState(snap.whiteRemainingMs, snap.blackRemainingMs)
        val (reconstructedText, reconstructedSan) = reconstructLastMachineMove(activeGame, snap.userColor)
        _gameState.value = GameUiState(
            gameId = snap.gameId,
            title = snap.title,
            board = activeGame.currentBoard.copy(),
            fen = activeGame.toFen(),
            status = activeGame.status(),
            moveHistorySan = activeGame.history.map { it.san },
            lastMove = activeGame.history.lastOrNull()?.move,
            lastSpokenAnnouncement = reconstructedText,
            lastMachineMoveAnnouncement = reconstructedText,
            lastMachineMoveSan = reconstructedSan,
            userColor = snap.userColor,
            flipped = snap.boardFlipped,
            personality = personality,
            difficultyTier = restoredTier,
            thinkingTimeMs = snap.thinkingTimeMs,
            engineDisplayName = lastSourceName(),
            timeControlEnabled = snap.timeControlEnabled,
            clockConfig = snap.clockConfig,
            whiteRemainingMs = snap.whiteRemainingMs,
            blackRemainingMs = snap.blackRemainingMs,
            modality = snap.modality,
            hasActiveGame = true,
            feedbackBanner = "Partida anterior recuperada."
        )
    }

    private fun buildActiveSnapshot(): ActiveSessionSnapshot {
        val st = _gameState.value
        return ActiveSessionSnapshot(
            gameId = st.gameId,
            title = st.title,
            modality = st.modality,
            userColor = st.userColor,
            personalityId = st.personality.id,
            selectedLevel = st.difficultyTier.level,
            thinkingTimeMs = st.thinkingTimeMs,
            voiceInputMode = voiceBridge.state.value.inputMode,
            announceComputerMoves = _preferences.value.ttsEnabled,
            boardFlipped = st.flipped,
            timeControlEnabled = st.timeControlEnabled,
            clockConfig = st.clockConfig,
            whiteRemainingMs = _clockState.value.whiteRemainingMs,
            blackRemainingMs = _clockState.value.blackRemainingMs,
            initialFen = activeGame.initialFen,
            uciMoves = activeGame.history.map { it.move.toUci() },
            engineByPly = engineByPly,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun persistActiveSession() {
        val snap = buildActiveSnapshot()
        scope.launch(persistDispatcher) {
            runCatching { activeSessionStore.save(snap) }
        }
    }

    fun loadOpeningGuideOffline(): List<com.chessvoice.app.core.personalities.OpeningGuideEntry> =
        openingRepository.loadOpeningGuide()

    fun selectNeuralVoice(voiceId: String) {
        val safeId = com.chessvoice.core.voice.NeuralVoiceCatalog.sanitizeVoiceId(voiceId)
        updatePreferences {
            it.copy(
                activeNeuralVoiceId = safeId,
                reinaSpeechEngineModeKey = com.chessvoice.core.voice.ReinaSpeechEngineMode.REINA_NEURAL_OFFLINE.key
            )
        }
        voiceBridge.selectNeuralVoice(safeId)
    }

    fun startNeuralVoiceDownload(voiceId: String = _preferences.value.activeNeuralVoiceId) {
        voiceBridge.startNeuralVoiceDownload(voiceId)
    }

    fun cancelNeuralVoiceDownload(voiceId: String = _preferences.value.activeNeuralVoiceId) {
        voiceBridge.cancelNeuralVoiceDownload(voiceId)
    }

    fun deleteNeuralVoicePack(voiceId: String = _preferences.value.activeNeuralVoiceId) {
        voiceBridge.deleteNeuralVoicePack(voiceId)
    }

    fun testNeuralVoice(voiceId: String) {
        voiceBridge.testNeuralVoice(voiceId)
    }

    private fun applyPreferencesToVoice(prefs: AppPreferences) {
        val safeVoiceId = com.chessvoice.core.voice.NeuralVoiceCatalog.sanitizeVoiceId(prefs.activeNeuralVoiceId)
        if (safeVoiceId != prefs.activeNeuralVoiceId) {
            updatePreferences { it.copy(activeNeuralVoiceId = safeVoiceId) }
        }
        voiceBridge.selectNeuralVoice(safeVoiceId)
        voiceBridge.setPreferredSpeechEngineMode(prefs.reinaSpeechEngineModeKey)
        voiceBridge.configureTts(
            enabled = prefs.ttsEnabled,
            speechRate = prefs.ttsSpeechRate,
            pitch = prefs.ttsPitch,
            voiceName = prefs.ttsVoiceName
        )
        soundManager.configure(
            soundsEnabled = prefs.boardSoundsEnabled,
            volume = prefs.soundEffectsVolume,
            hapticEnabled = prefs.hapticFeedbackEnabled
        )
        voiceCuePlayer.configure(
            enabled = prefs.useSoundCueForRepeat,
            volume = prefs.soundEffectsVolume,
            readyEnabled = prefs.playListenReadyCue
        )
    }

    private fun syncVoiceContextForCurrentScreen(willSpeakImmediately: Boolean = false) {
        when (_screen.value) {
            AppScreen.GAME, AppScreen.PHYSICAL_BOARD, AppScreen.BLINDFOLD -> {
                voiceBridge.updatePositionContext(
                    board = activeGame.currentBoard,
                    isUserTurn = _gameState.value.isUserTurn,
                    includeConfirmationPhrases = pendingConfirmation != null,
                    willSpeakImmediately = willSpeakImmediately
                )
            }
            AppScreen.TACTICS -> {
                voiceBridge.updatePositionContext(
                    board = tacticsGame.currentBoard,
                    isUserTurn = !_tacticsState.value.solvedCurrent,
                    willSpeakImmediately = willSpeakImmediately
                )
            }
            AppScreen.COORDINATES -> {
                voiceBridge.updatePositionContext(
                    board = ChessBoard.initial(),
                    isUserTurn = true,
                    willSpeakImmediately = willSpeakImmediately
                )
            }
            else -> voiceBridge.stopListening()
        }
    }

    private var clockTickMs: Long? = null

    // Charge the mover before changing turns, even if the ticker hasn't fired yet.
    private fun settleClock(): Boolean {
        val last = clockTickMs ?: return true
        val st = _gameState.value
        if (!st.timeControlEnabled || st.isGameOver) return !st.isGameOver
        val now = SystemClock.elapsedRealtime()
        clockTickMs = now
        val elapsed = (now - last).coerceAtLeast(0L)
        val mover = activeGame.sideToMove
        val next = _clockState.value.charge(mover, elapsed)
        _clockState.value = next
        if (next.whiteRemainingMs > 0 && next.blackRemainingMs > 0) return true
        val winner = mover.opposite
        val message = if (winner == Color.WHITE) "Tiempo agotado para negras. Ganan blancas."
            else "Tiempo agotado para blancas. Ganan negras."
        clockTickMs = null
        engineJob?.cancel()
        _gameState.value = st.copy(
            whiteRemainingMs = next.whiteRemainingMs, blackRemainingMs = next.blackRemainingMs,
            timeoutWinner = winner, engineThinking = false, feedbackBanner = message
        )
        recordCompletedMatchIfNeeded(if (st.userColor == winner) MatchOutcome.WIN else MatchOutcome.LOSS)
        stopBackgroundVoiceContinuity()
        resourceManager.onGameEnded()
        voiceBridge.speak(message)
        persistActiveSession()
        return false
    }

    private fun startClockIfNeeded() {
        stopClock()
        if (!_gameState.value.timeControlEnabled || _gameState.value.isGameOver || _gameState.value.isGamePaused) return
        clockTickMs = SystemClock.elapsedRealtime()
        clockJob = scope.launch {
            while (true) {
                // Intervalo adaptativo: 500 ms en juego normal (reloj MM:SS), 100 ms bajo 20 s de apuro
                val clk = _clockState.value
                val activeMs = if (activeGame.sideToMove == Color.WHITE) clk.whiteRemainingMs else clk.blackRemainingMs
                val tickDelay = if (activeMs <= 20_000L) 100L else 500L
                delay(tickDelay)
                if (_screen.value != AppScreen.GAME &&
                    _screen.value != AppScreen.PHYSICAL_BOARD &&
                    _screen.value != AppScreen.BLINDFOLD
                ) break
                if (_gameState.value.isGamePaused) break
                if (!settleClock()) break
            }
        }
    }

    private fun stopClock() {
        clockJob?.cancel()
        clockJob = null
        clockTickMs = null
    }

    private fun reconstructLastMachineMove(game: ChessGame, userColor: Color): Pair<String, String> {
        val hist = game.history
        if (hist.isEmpty()) return "" to ""
        val replay = ChessBoard.fromFen(game.initialFen).getOrNull() ?: return "" to ""
        val machineColor = userColor.opposite
        var lastSpoken = ""
        var lastSan = ""
        for (rec in hist) {
            val moverColor = replay.sideToMove
            val before = replay.copy()
            replay.makeMove(rec.move)
            if (moverColor == machineColor) {
                lastSpoken = ChessMoveSpeechFormatter.formatSpokenMove(
                    boardBefore = before,
                    move = rec.move,
                    statusAfter = replay.gameStatus(),
                    verboseFullAnnouncement = _preferences.value.verboseMoveAnnouncement,
                    sanHint = rec.san
                )
                lastSan = rec.san
            }
        }
        return lastSpoken to lastSan
    }

    private fun maybeAutoCheckUpdates() {
        val prefs = _preferences.value
        if (!prefs.autoCheckUpdates) return
        val oneDayMs = 24L * 60L * 60L * 1000L
        if (System.currentTimeMillis() - prefs.lastUpdateCheckEpochMs < oneDayMs) return
        checkUpdatesManually()
    }

    private fun buildGameOverAnnouncement(status: GameStatus, userColor: Color): String = when (status) {
        is GameStatus.Checkmate -> if (status.winner == userColor) "Jaque mate. Ganas." else "Jaque mate."
        GameStatus.Stalemate,
        GameStatus.DrawFiftyMoveRule,
        GameStatus.DrawThreefoldRepetition,
        GameStatus.DrawInsufficientMaterial -> "Tablas."
        is GameStatus.Ongoing -> ""
    }

    companion object {
        private const val ENGINE_AFTER_SPEECH_GAP_MS = 100L
        private const val MOVE_SFX_TO_VOICE_GAP_MS = 95L
    }
}
