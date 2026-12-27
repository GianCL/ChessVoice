# ==============================================================================
# ProGuard / R8 rules for Reyes del Ajedrez (AUT-CHESSVOICE-12C)
# Keeps JNA, Vosk native bindings, and kotlinx.serialization DTOs intact while
# letting R8 optimize Jetpack Compose and strip unused material-icons-extended.
# ==============================================================================

# 1. JNA (required by vosk-android -> libvosk.so)
-dontwarn java.awt.**
-dontwarn javax.naming.**
-dontwarn com.sun.jna.**
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
    public <init>(...);
}

# 2. Vosk offline ASR (JNI / JNA bridge to libvosk.so)
-keep class org.vosk.** { *; }

# 2b. Sherpa-ONNX offline neural TTS (JNI bridge to libsherpa-onnx-jni.so)
-keep class com.k2fsa.sherpa.onnx.** { *; }

# 3. Kotlinx Serialization (JSON persistence & GitHub Releases updater manifest)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.chessvoice.**$$serializer { *; }
-keepclassmembers class com.chessvoice.** {
    *** Companion;
}
-keepclasseswithmembers class com.chessvoice.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers enum com.chessvoice.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep core data/updater/resource model classes for safe JSON round-trips
-keep class com.chessvoice.core.data.** { *; }
-keep class com.chessvoice.app.core.updater.** { *; }

# 4. AndroidX Credential Manager + Google Sign-In (AUT-CHESSVOICE-25B)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.gms.**

# 5. Google AI Edge LiteRT (AUT-20-LITERT-INT8-CANDIDATE)
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# 6. Prevent R8 from re-inlining large Compose dialogs into TwoPlayerMatchScreen
# (keeps method register count strictly < 256 to avoid ART VerifyError in HOTFIX-AUT32-REGRESSION).
-keep class com.chessvoice.app.ui.screens.TwoPlayerMatchDialogsKt { *; }
-keep class com.chessvoice.app.ui.screens.TwoPlayerMatchScreenKt { *; }
-keep class com.chessvoice.app.ui.screens.TwoPlayerMatchSectionsKt { *; }
-keep class com.chessvoice.app.ui.screens.TwoPlayerUiFlagsHolder { *; }
-keep class com.chessvoice.app.ui.screens.TwoPlayerOfflineCenteredLayoutKt { *; }
-keep class com.chessvoice.app.ui.screens.OfflineCenteredUiController { *; }
-keep class com.chessvoice.app.ui.screens.OfflineCenteredSheetState { *; }
-keep class com.chessvoice.app.ui.screens.OfflineUiAction { *; }
-keep class com.chessvoice.app.ui.screens.OfflineUiAction$* { *; }
-keep class com.chessvoice.app.ui.components.MotionComponentsKt { *; }
-keep class com.chessvoice.app.ui.components.ClassicTimeControlPickerKt { *; }
-keep class com.chessvoice.app.core.auth.** { *; }
-keep class com.chessvoice.app.ui.components.BoardCoordinateComponentsKt { *; }
-keep class com.chessvoice.app.ui.components.BoardThemeHarmonyKt { *; }
-keep class com.chessvoice.app.ui.components.BoardBorderStyleComponentsKt { *; }
-keep class com.chessvoice.app.ui.components.AppBackgroundCanvasKt { *; }
-keep class com.chessvoice.app.ui.components.ImmersiveSystemBarsHelperKt { *; }
-keep class com.chessvoice.app.ui.components.ImmersiveBarsPolicy { *; }
-keep class com.chessvoice.app.ui.components.ImmersiveSystemBarsHelper { *; }
-keep class com.chessvoice.app.ui.screens.DinoTacticsCardsKt { *; }
-keep class com.chessvoice.app.ui.screens.DinoTacticsSolverComponentsKt { *; }
-keep class com.chessvoice.app.ui.screens.DinoLeaderboardComponentsKt { *; }
-keep class com.chessvoice.app.ui.screens.PuzzleStormScreenKt { *; }
-keep class com.chessvoice.core.engine.PuzzleStormEngine { *; }
-keep class com.chessvoice.core.engine.StormPuzzle { *; }
-keep class com.chessvoice.core.engine.StormRatingTier { *; }
-keep class com.chessvoice.core.engine.StormPhase { *; }
-keep class com.chessvoice.core.engine.StormMode { *; }
-keep class com.chessvoice.core.engine.StormStats { *; }
-keep class com.chessvoice.core.engine.PuzzleStormState { *; }
-keep class com.chessvoice.core.engine.StormMoveOutcome { *; }
-keep class com.chessvoice.core.engine.StormMoveOutcome$* { *; }
-keep class com.chessvoice.core.engine.FilePuzzleStormStatsStore { *; }
-keep class com.chessvoice.core.engine.PuzzlePackManager { *; }
-keep class com.chessvoice.core.engine.PuzzlePackCatalog { *; }
-keep class com.chessvoice.core.engine.PuzzlePackManifest { *; }
-keep class com.chessvoice.core.engine.PuzzlePackManifestEntry { *; }
-keep class com.chessvoice.core.engine.PuzzlePackState { *; }
-keep class com.chessvoice.core.engine.PuzzlePackState$* { *; }
-keep class com.chessvoice.app.ui.components.PuzzlePackCardsKt { *; }
-keep class com.chessvoice.app.core.tactics.LocalPuzzlePackReader { *; }
-keep class com.chessvoice.core.engine.NnuePackManager { *; }
-keep class com.chessvoice.core.engine.NnuePackState { *; }
-keep class com.chessvoice.core.engine.NnuePackState$* { *; }
-keep class com.chessvoice.app.ui.components.NnuePackCardKt { *; }
-keep class com.chessvoice.core.data.BlindfoldTapPolicy { *; }
-keep class com.chessvoice.core.data.BlindfoldTapResolution { *; }
-keep class com.chessvoice.core.data.BlindfoldTapResolution$* { *; }
-keep class com.chessvoice.app.ui.components.BoardMoveAnimationsKt { *; }
-keep class com.chessvoice.app.ui.components.BoardAnimationPolicy { *; }
-keep class com.chessvoice.app.ui.components.BoardAnimationFlags { *; }
-keep class com.chessvoice.app.ui.components.CaptureFadeEffect { *; }
-keep class com.chessvoice.app.ui.components.MenuBubbleSoundPlayerKt { *; }
-keep class com.chessvoice.app.ui.components.MenuBubbleSoundPlayer { *; }
-keep class com.chessvoice.app.ui.components.MenuBubbleSoundPolicy { *; }
-keep class com.chessvoice.app.ui.components.BlindfoldTwoPlayerLastMoveBridge { *; }
-keep class com.chessvoice.core.data.BlindfoldLastMovePolicy { *; }
-keep class com.chessvoice.core.data.BlindfoldRenderMask { *; }
-keep class com.chessvoice.core.data.LivePresencePolicy { *; }
-keep class com.chessvoice.core.data.PresenceUser { *; }
-keep class com.chessvoice.core.data.UserPresenceStatus { *; }
-keep class com.chessvoice.core.data.PresenceListFilter { *; }
-keep class com.chessvoice.core.data.CombinedPresenceEntry { *; }
-keep class com.chessvoice.core.data.PresenceSummary { *; }
-keep class com.chessvoice.app.ui.components.LivePresenceSheetKt { *; }
-keep class com.chessvoice.app.core.audio.CustomMusicFolderManager { *; }
-keep class com.chessvoice.app.core.audio.CustomMusicFolderPolicy { *; }
-keep class com.chessvoice.app.core.audio.CustomMusicTrack { *; }
-keep class com.chessvoice.app.core.audio.CustomMusicFolderScan { *; }
-keep class com.chessvoice.app.ui.components.MusicPickerDialogKt { *; }
-keep class com.chessvoice.app.core.tactics.LivePresenceClient { *; }
-keep class com.chessvoice.app.core.tactics.LocalPresenceIdentity { *; }
-keep class com.chessvoice.core.data.LiveActivityType { *; }
-keep class com.chessvoice.core.data.ChallengeGameMode { *; }
-keep class com.chessvoice.core.data.ChallengeSideOption { *; }
-keep class com.chessvoice.core.data.LiveChallengeStatus { *; }
-keep class com.chessvoice.core.data.LiveChallengePayload { *; }
-keep class com.chessvoice.core.data.LiveMatchSnapshot { *; }
-keep class com.chessvoice.core.data.LiveSpectatorPolicy { *; }
-keep class com.chessvoice.app.core.tactics.LiveMatchBroadcastClient { *; }
-keep class com.chessvoice.app.ui.components.LiveSpectatorDialogKt { *; }
-keep class com.chessvoice.app.ui.components.BoardFramePolicy { *; }
-keep class com.chessvoice.app.ui.components.BoardFeedbackBus { *; }
-keep class com.chessvoice.app.core.audio.MoveErrorSoundPolicy { *; }
-keep class com.chessvoice.app.core.audio.DinoTacticsFlashPolicy { *; }
-keep class com.chessvoice.app.core.audio.MoveFeedbackSoundPlayer { *; }
-keep class com.chessvoice.app.core.audio.MoveFeedbackSoundPlayerKt { *; }
-keep class com.chessvoice.app.core.updater.AppVersionPolicy { *; }
-keep class com.chessvoice.app.core.updater.SmartUpdatePhase { *; }
-keep class com.chessvoice.app.core.updater.VersionPolicyDecision { *; }
-keep class com.chessvoice.app.core.updater.SmartUpdateState { *; }
-keep class com.chessvoice.app.core.updater.SmartUpdatePolicy { *; }
-keep class com.chessvoice.app.core.updater.SmartBackgroundUpdater { *; }
-keep class com.chessvoice.app.ui.components.SmartUpdateComponentsKt { *; }
-keep class com.chessvoice.core.data.BlindfoldIllegalLossPolicy { *; }
-keep class com.chessvoice.core.data.BlindfoldIllegalResolution { *; }
-keep class com.chessvoice.app.ui.components.AcceptedChallengeLaunchState { *; }
-keep class com.chessvoice.core.data.OnlineChallengePvpPolicy { *; }
-keep class com.chessvoice.core.data.OnlineChallengeSides { *; }
-keep class com.chessvoice.core.data.OnlineChallengeWireEvent { *; }
-keep class com.chessvoice.core.data.RemoteSyncResult { *; }
-keep class com.chessvoice.app.ui.screens.OnlineChallengeMatchScreenKt { *; }
-keep class com.chessvoice.core.data.LichessOpeningCatalog { *; }
-keep class com.chessvoice.core.data.LichessOpeningDatabase { *; }
-keep class com.chessvoice.core.data.LichessOpeningEntry { *; }
-keep class com.chessvoice.core.data.LichessOpeningMatch { *; }
-keep class com.chessvoice.app.core.personalities.LichessOpeningStore { *; }
-keep class com.chessvoice.app.core.engine.LichessAnalysisAssistClient { *; }
-keep class com.chessvoice.app.core.engine.CloudEvalResult { *; }
-keep class com.chessvoice.app.core.engine.TablebaseResult { *; }
-keep class com.chessvoice.app.ui.components.MoveReviewBadgeKt { *; }
-keep class com.chessvoice.app.ui.components.MoveReviewCommentFormatter { *; }
-keep class com.chessvoice.core.data.TacticsThemeCatalog { *; }
-keep class com.chessvoice.core.data.TacticsThemeEntry { *; }
-keep class com.chessvoice.core.data.TacticsThemeGroup { *; }
-keep class com.chessvoice.core.data.SupplementaryTacticPuzzle { *; }
-keep class com.chessvoice.core.data.PlayerMistakeRecord { *; }
-keep class com.chessvoice.core.data.PlayerMistakeArchive { *; }
-keep class com.chessvoice.core.data.PlayerMistakeTacticsStore { *; }
-keep class com.chessvoice.app.core.tactics.PlayerMistakeExtractor { *; }
-keep class com.chessvoice.core.data.BeginnerLearnLessons { *; }
-keep class com.chessvoice.core.data.BeginnerLearnProgressState { *; }
-keep class com.chessvoice.core.data.BeginnerLearnProgressStore { *; }
-keep class com.chessvoice.core.data.BeginnerLesson { *; }
-keep class com.chessvoice.core.data.BeginnerModuleId { *; }
-keep class com.chessvoice.core.data.BeginnerLessonGoalType { *; }
-keep class com.chessvoice.app.core.engine.LichessExplorerClient { *; }
-keep class com.chessvoice.app.core.engine.ExplorerMastersResult { *; }
-keep class com.chessvoice.app.core.engine.ExplorerMoveRow { *; }
-keep class com.chessvoice.core.data.ProgressionUnlockPolicy { *; }
-keep class com.chessvoice.core.data.DinosaurMatchOutcome { *; }
-keep class com.chessvoice.app.ui.components.ProgressionUnlockComponentsKt { *; }
-keep class com.chessvoice.app.ui.components.LedSevenSegmentDisplayKt { *; }
-keep class com.chessvoice.app.ui.components.LedClockPalette { *; }
-keep class com.chessvoice.app.ui.screens.ProLedClockPrefsStore { *; }
-keep class com.chessvoice.app.ui.screens.SimpleChessClockSettingsDialogKt { *; }
-keep class com.chessvoice.app.ui.screens.ClockDialogTab { *; }
-keep class com.chessvoice.app.ui.components.CompactLedClockDisplayKt { *; }
-keep class com.chessvoice.app.ui.components.ClockPaceChartDialogKt { *; }
-keep class com.chessvoice.app.ui.components.ProClockAdvancedConfigSectionKt { *; }
-dontwarn org.tensorflow.lite.**
