package com.chessvoice.core.data

import com.chessvoice.core.voice.VoiceConfirmationMode
import com.chessvoice.core.voice.VoiceInputMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class AppThemeMode(val displayName: String) {
    DARK("Tema Oscuro"),
    LIGHT("Tema Claro")
}

@Serializable
enum class PieceSetId(val displayName: String, val licenseTag: String) {
    CBURNETT("Cburnett", "GPLv2+"),
    MERIDA("Mérida", "GPLv2+"),
    KOSAL("Kosal", "CC BY 4.0"),
    CHESSNUT("Chessnut", "Apache 2.0"),
    FANTASY("Fantasy", "MIT"),
    SPATIAL("Spatial", "MIT"),
    CELTIC("Celtic", "MIT"),
    MPCHESS("MP Chess", "GPLv3+"),
    KIWEN_SUWI("Kiwen Suwi", "CC BY 4.0")
}

@Serializable
enum class BoardBorderStyle(val displayNameEs: String, val shortHintEs: String) {
    SOLID("Sólido", "Marco limpio"),
    DOUBLE_BEVEL("Doble bisel", "Relieve clásico"),
    SOFT_TACTILE("Táctil suave", "Bordes 3D")
}

@Serializable
enum class BoardAnimationStyle(val displayNameEs: String, val shortHintEs: String) {
    PLAYFUL("Divertidas", "Rebote, salto y partículas"),
    SUBTLE("Suaves", "Deslizamiento limpio"),
    OFF("Sin animaciones", "Instantáneas")
}

@Serializable
enum class BoardCoordinateStyle(val displayNameEs: String, val shortHintEs: String) {
    EDGES("Bordes", "a–h y 1–8 clásicos"),
    INSIDE("Interior", "En cada casilla"),
    KIDS_BOLD("Infantil", "Grandes y claros"),
    ALL_SIDES("Todos los bordes", "Arriba, abajo y lados")
}

@Serializable
enum class BoardThemeId(val displayName: String) {
    TOURNAMENT_GREEN("Verde y Crema"),
    CLASSIC_WOOD("Madera"),
    SLATE_BLUE("Azul Pizarra"),
    DARK_WALNUT("Nogal"),
    SOFT_OLIVE("Oliva")
}

@Serializable
enum class PerformanceMode(val displayName: String, val summary: String) {
    BATTERY_SAVER("Ahorro de batería", "Menor consumo y temperatura; libera motores rápido."),
    SMART_AUTO("Inteligente", "Equilibrio automático según batería, temperatura y memoria."),
    HIGH_PERFORMANCE("Alto rendimiento", "Mayor velocidad respetando siempre límites térmicos."),
    CUSTOM("Personalizado", "Ajusta hilos, Hash, tiempo y retención con límites seguros.")
}

@Serializable
data class CustomPerformanceLimits(
    val maxThreads: Int = 2,
    val maxHashMb: Int = 32,
    val maxThinkingTimeMs: Long = 1200L,
    val maxDepthCap: Int? = null,
    val idleTimeoutSeconds: Int = 90
)

@Serializable
data class AppPreferences(
    val schemaVersion: Int = 5,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    /**
     * AUT-CHESSVOICE-34: identificador global del tema de apariencia (`AppThemeCatalog`).
     * Si está vacío o no existe, resuelve automáticamente según `themeMode` (`clasico` o `claro`).
     */
    val selectedAppThemeId: String = "",
    /**
     * AUT-CHESSVOICE-38: fondo vectorial ligero para la pantalla de Inicio (`AppBackgroundCatalog`).
     */
    val selectedBackgroundId: String = AppBackgroundCatalog.DEFAULT_BACKGROUND_ID,
    /**
     * AUT-46: cuando está activo, las pantallas con tablero muestran automáticamente
     * la escena ilustrada (`bg_theme_*.webp`) emparejada con el tema de tablero elegido.
     */
    val syncBackgroundWithBoardTheme: Boolean = true,
    val boardTheme: BoardThemeId = BoardThemeId.TOURNAMENT_GREEN,
    /**
     * AUT-CHESSVOICE-25: identificador global del tema de tablero (`BoardThemeCatalog`).
     * Si está vacío o no existe, resuelve automáticamente al preset de `boardTheme`.
     */
    val selectedBoardThemeId: String = "",
    val pieceSet: PieceSetId = PieceSetId.CBURNETT,
    val showCoordinates: Boolean = true,
    /**
     * AUT-78: interruptor global de marco exterior del tablero.
     * Al desactivarlo, TODOS los tableros se dibujan borde a borde sin marco ni padding extra.
     */
    val showBoardFrame: Boolean = true,
    /**
     * AUT-40: estilo global de coordenadas del tablero (`EDGES`, `INSIDE`, `KIDS_BOLD`, `ALL_SIDES`).
     */
    val coordinateStyleName: String = BoardCoordinateStyle.EDGES.name,
    /**
     * AUT-42: estilo global de borde exterior del tablero (`SOLID`, `DOUBLE_BEVEL`, `SOFT_TACTILE`).
     */
    val borderStyleName: String = BoardBorderStyle.SOLID.name,
    /**
     * AUT-69: estilo de animaciones del tablero (`PLAYFUL`, `SUBTLE`, `OFF`).
     */
    val boardAnimationStyleName: String = BoardAnimationStyle.PLAYFUL.name,
    val showLegalMoveHints: Boolean = true,
    /**
     * AUT-CHESSVOICE-21: Toque directo (*One-Tap Move*).
     * Si el usuario toca una casilla destino y solo una pieza legal puede llegar allí, se mueve automáticamente.
     */
    val oneTapSmartMove: Boolean = true,
    val defaultVoiceInputMode: VoiceInputMode = VoiceInputMode.MANUAL_PUSH_TO_TALK,
    /**
     * AUT-CHESSVOICE-12F: Modo directo como opción predeterminada.
     * Ejecuta inmediatamente jugadas legales claras; ante ambigüedad real pide únicamente «Repite».
     */
    val voiceConfirmationMode: VoiceConfirmationMode = VoiceConfirmationMode.DIRECT_MODE,
    val ttsEnabled: Boolean = true,
    /**
     * AUT-CHESSVOICE-12B Sección 4: en modalidad Tablero Digital, el anuncio hablado
     * de jugadas está DESACTIVADO por defecto y es activable opcionalmente desde Ajustes.
     * Tablero físico y Partida a ciegas mantienen anuncios hablados activos por defecto.
     */
    val digitalBoardVoiceAnnouncements: Boolean = false,
    /**
     * AUT-CHESSVOICE-12D Sección 11: configuración independiente de sonidos del tablero,
     * volumen de efectos y vibración háptica.
     */
    val boardSoundsEnabled: Boolean = true,
    val menuSoundsEnabled: Boolean = true,
    val soundEffectsVolume: Float = 0.85f,
    val hapticFeedbackEnabled: Boolean = true,
    /**
     * AUT-CHESSVOICE-36: música clásica de fondo opcional (Mozart K.545, dominio público / Musopen).
     * Se pausa automáticamente en segundo plano y mientras escucha Vosk, y baja volumen (ducking)
     * cuando habla Reina (Supertonic 3).
     */
    val backgroundMusicEnabled: Boolean = false,
    val backgroundMusicTrackId: String = ClassicalMusicCatalog.DEFAULT_TRACK_ID,
    val backgroundMusicOrder: String = MusicPlaybackOrder.PLAYLIST_LOOP.name,
    /**
     * AUT-74: fuente de música (`APP_CATALOG` o `CUSTOM_FOLDER` vía SAF `OpenDocumentTree`).
     * Sin `READ_MEDIA_AUDIO` ni `READ_EXTERNAL_STORAGE`.
     */
    val musicSourceMode: String = MusicSourceMode.APP_CATALOG.name,
    val customMusicFolderUri: String? = null,
    val customMusicFolderLabel: String = "",
    /**
     * AUT-CHESSVOICE-12N: usar sonido corto personalizado (`R.raw.voice_repeat_cue`, 163 ms)
     * en lugar de TTS «Repite.» ante jugada no entendida en modo directo.
     */
    val useSoundCueForRepeat: Boolean = true,
    /**
     * AUT-CHESSVOICE-12R: reproducir earcon ascendente breve (`voice_listen_ready_cue`, 120 ms)
     * al terminar de hablar el TTS y abrir/reanudar el turno de escucha.
     */
    val playListenReadyCue: Boolean = true,
    /**
     * AUT-CHESSVOICE-13: motor TTS preferido para Reina (`android_tts` o `reina_neural`).
     * Si el paquete neuronal no está descargado o falla, siempre respalda con Android TTS.
     */
    val reinaSpeechEngineModeKey: String = "android_tts",
    /**
     * AUT-CHESSVOICE-13E: voz neuronal única oficial (`supertonic-3-int8-es-f1`).
     */
    val activeNeuralVoiceId: String = "supertonic-3-int8-es-f1",
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String? = null,
    val verboseMoveAnnouncement: Boolean = false,
    val echoGuardMs: Long = 280L,
    val defaultThinkingTimeMs: Long = 550L,
    val performanceMode: PerformanceMode = PerformanceMode.SMART_AUTO,
    val customPerformanceLimits: CustomPerformanceLimits = CustomPerformanceLimits(),
    val autoCheckUpdates: Boolean = true,
    val includePrereleaseUpdates: Boolean = false,
    /**
     * AUT-88: aceleración opcional de análisis con Lichess Cloud Eval y Syzygy Tablebase (<= 7 piezas).
     * Solo se activa con consentimiento del usuario (envía únicamente el FEN público; fallback 100 % offline).
     */
    val useOnlineAnalysisAssist: Boolean = false,
    val lastUpdateCheckEpochMs: Long = 0L,
    val updateRepoOwner: String = "GianCL",
    val updateRepoName: String = "ChessVoice",
    /**
     * AUT-CHESSVOICE-12I: motor ASR experimental seleccionado en el Laboratorio de voz.
     * Por defecto se mantiene `vosk_small_es` (referencia estable).
     */
    val selectedAsrEngineKey: String = "vosk_small_es",
    /**
     * AUT-71: contadores ligeros locales de uso por sección/modo para orden inteligente.
     */
    val usageCounts: Map<String, Int> = emptyMap(),
    val usageLastSeenMs: Map<String, Long> = emptyMap(),
    /**
     * AUT-94: resultados contra los 30 Dinosaurios (`WON` > `DRAWN` > `NONE`, SIN estrellas).
     */
    val dinosaurResults: Map<Int, DinosaurMatchOutcome> = emptyMap()
) {
    fun withDinosaurOutcome(level: Int, outcome: DinosaurMatchOutcome): AppPreferences {
        if (level !in 1..30) return this
        val merged = ProgressionUnlockPolicy.mergeDinosaurOutcome(dinosaurResults[level], outcome)
        if (merged == dinosaurResults[level] || merged == DinosaurMatchOutcome.NONE) return this
        return copy(dinosaurResults = dinosaurResults + (level to merged))
    }
    fun recordSectionUsage(sectionKey: String, nowMs: Long = System.currentTimeMillis()): AppPreferences {
        if (sectionKey.isBlank()) return this
        val prevCount = (usageCounts[sectionKey] ?: 0).coerceAtLeast(0)
        return copy(
            usageCounts = usageCounts + (sectionKey to (prevCount + 1)),
            usageLastSeenMs = usageLastSeenMs + (sectionKey to nowMs)
        )
    }

    fun resolvedAppTheme(): AppThemeDefinition =
        AppThemeCatalog.resolve(selectedAppThemeId, themeMode)

    fun withSelectedAppTheme(themeId: String): AppPreferences {
        val resolved = AppThemeCatalog.resolve(themeId, themeMode)
        return copy(
            selectedAppThemeId = resolved.id,
            themeMode = if (resolved.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT,
            selectedBackgroundId = if (syncBackgroundWithBoardTheme) {
                AppBackgroundCatalog.backgroundIdForTheme(resolved.id)
            } else {
                selectedBackgroundId
            }
        )
    }

    /**
     * AUT-47: selecciona tema de apariencia y, cuando `syncBackgroundWithBoardTheme = true`,
     * alinea también el tema de tablero homólogo y la escena ilustrada global.
     * Mantiene `withSelectedAppTheme` independiente para compatibilidad con contratos previos.
     */
    fun withSelectedAppThemeAndSync(themeId: String): AppPreferences {
        val updated = copy(syncBackgroundWithBoardTheme = true).withSelectedAppTheme(themeId)
        val matchingBoardId = updated.resolvedAppTheme().matchingBoardThemeId
        return if (matchingBoardId != null) updated.withSelectedBoardTheme(matchingBoardId) else updated
    }

    /**
     * AUT-48: tema único desde cualquier selector de tablero (`BoardThemePicker`, `SettingsScreen`).
     * Actualiza simultáneamente tablero, tema de apariencia, modo claro/oscuro y escena WebP global.
     */
    fun withUnifiedThemeFromBoard(boardThemeId: String): AppPreferences {
        val resolvedBoard = BoardThemeCatalog.resolve(boardThemeId, boardTheme)
        val pairedAppId = AppBackgroundCatalog.appThemeIdForBoardTheme(resolvedBoard.id)
        val resolvedApp = AppThemeCatalog.resolve(pairedAppId, themeMode)
        return copy(
            selectedBoardThemeId = resolvedBoard.id,
            boardTheme = resolvedBoard.legacyEnum ?: boardTheme,
            selectedAppThemeId = resolvedApp.id,
            themeMode = if (resolvedApp.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT,
            selectedBackgroundId = AppBackgroundCatalog.backgroundIdForBoardTheme(resolvedBoard.id),
            syncBackgroundWithBoardTheme = true
        )
    }

    fun resolvedBoardTheme(): BoardThemeDefinition =
        BoardThemeCatalog.resolve(selectedBoardThemeId, boardTheme)

    fun withSelectedBoardTheme(themeId: String): AppPreferences {
        val resolved = BoardThemeCatalog.resolve(themeId, boardTheme)
        return copy(
            selectedBoardThemeId = resolved.id,
            boardTheme = resolved.legacyEnum ?: boardTheme,
            selectedBackgroundId = if (syncBackgroundWithBoardTheme) {
                AppBackgroundCatalog.backgroundIdForBoardTheme(resolved.id)
            } else {
                selectedBackgroundId
            }
        )
    }

    fun resolvedCoordinateStyle(): BoardCoordinateStyle =
        BoardCoordinateStyle.entries.firstOrNull { it.name.equals(coordinateStyleName, ignoreCase = true) }
            ?: BoardCoordinateStyle.EDGES

    fun withCoordinateStyle(style: BoardCoordinateStyle): AppPreferences =
        copy(coordinateStyleName = style.name)

    fun resolvedBorderStyle(): BoardBorderStyle =
        BoardBorderStyle.entries.firstOrNull { it.name.equals(borderStyleName, ignoreCase = true) }
            ?: BoardBorderStyle.SOLID

    fun withBorderStyle(style: BoardBorderStyle): AppPreferences =
        copy(borderStyleName = style.name)

    fun resolvedAnimationStyle(): BoardAnimationStyle =
        BoardAnimationStyle.entries.firstOrNull { it.name.equals(boardAnimationStyleName, ignoreCase = true) }
            ?: BoardAnimationStyle.PLAYFUL

    fun withAnimationStyle(style: BoardAnimationStyle): AppPreferences =
        copy(boardAnimationStyleName = style.name)

    fun resolvedBackgroundForScreen(isBoardScreen: Boolean): String =
        resolvedGlobalBackgroundId(isUnifiedScreen = true)

    /**
     * AUT-47: unifica la escena ilustrada (`bg_theme_*.webp`) en hubs (`Inicio`, `Ejercicios`,
     * `Aprender`, `Jugar`, `Más`) y pantallas de tablero cuando `syncBackgroundWithBoardTheme = true`.
     * Respeta `claro` cuando el tema activo no tiene tablero homólogo y siempre respeta la
     * elección manual cuando `syncBackgroundWithBoardTheme = false`.
     */
    fun resolvedGlobalBackgroundId(isUnifiedScreen: Boolean = true): String {
        if (!syncBackgroundWithBoardTheme || !isUnifiedScreen) {
            return AppBackgroundCatalog.resolve(selectedBackgroundId).id
        }
        val appTheme = resolvedAppTheme()
        if (appTheme.matchingBoardThemeId == null) {
            return AppBackgroundCatalog.backgroundIdForTheme(appTheme.id)
        }
        return AppBackgroundCatalog.backgroundIdForBoardTheme(resolvedBoardTheme().id)
    }
}

/**
 * Ordenamiento inteligente reutilizable (`AUT-71`):
 * de lo más usado a lo menos usado, desempatando por recencia y orden original.
 */
object SmartUsageOrder {
    fun <T> sortByUsage(
        items: List<T>,
        keySelector: (T) -> String,
        usageCounts: Map<String, Int>,
        lastUsedMs: Map<String, Long>
    ): List<T> = items
        .mapIndexed { index, item -> index to item }
        .sortedWith(
            compareByDescending<Pair<Int, T>> { (_, item) ->
                (usageCounts[keySelector(item)] ?: 0).coerceAtLeast(0)
            }
                .thenByDescending { (_, item) ->
                    (lastUsedMs[keySelector(item)] ?: 0L).coerceAtLeast(0L)
                }
                .thenBy { (index, _) -> index }
        )
        .map { it.second }
}

class FileAppPreferencesStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): AppPreferences {
        if (!file.exists() || !file.isFile) return AppPreferences()
        return runCatching {
            val loaded = json.decodeFromString<AppPreferences>(file.readText(Charsets.UTF_8))
            // Migración única hacia AUT-12F (schemaVersion < 5) -> Modo directo por defecto + eco rápido 280 ms
            val migrated = if (loaded.schemaVersion < 5) {
                loaded.copy(
                    schemaVersion = 5,
                    voiceConfirmationMode = VoiceConfirmationMode.DIRECT_MODE,
                    echoGuardMs = 280L
                )
            } else {
                loaded
            }
            // AUT-CHESSVOICE-12J: si el usuario había seleccionado un motor descartado (Moonshine/Android)
            // en AUT-12I, revertir limpiamente a `vosk_small_es` conservando todas sus demás preferencias.
            if (migrated.selectedAsrEngineKey != "vosk_small_es") {
                migrated.copy(selectedAsrEngineKey = "vosk_small_es")
            } else {
                migrated
            }
        }.getOrElse { AppPreferences() }
    }

    @Synchronized
    fun save(prefs: AppPreferences) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(prefs), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}

@Serializable
data class SavedGameRecord(
    val id: String,
    val title: String,
    val personalityName: String,
    val snapshot: ActiveSessionSnapshot,
    val pgn: String,
    val moveCount: Int,
    val resultLabel: String,
    val updatedAtEpochMs: Long
)

@Serializable
private data class SavedGamesEnvelope(
    val schemaVersion: Int = 1,
    val games: List<SavedGameRecord> = emptyList()
)

class FileSavedGamesStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun listAll(): List<SavedGameRecord> {
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            json.decodeFromString<SavedGamesEnvelope>(file.readText(Charsets.UTF_8))
                .games
                .sortedByDescending { it.updatedAtEpochMs }
        }.getOrElse { emptyList() }
    }

    @Synchronized
    fun saveOrUpdate(record: SavedGameRecord) {
        val current = listAll().filterNot { it.id == record.id }.toMutableList()
        current.add(0, record)
        writeAll(current.take(50))
    }

    @Synchronized
    fun delete(id: String) {
        val updated = listAll().filterNot { it.id == id }
        writeAll(updated)
    }

    private fun writeAll(records: List<SavedGameRecord>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(SavedGamesEnvelope(games = records)), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
