package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.chess.Color
import com.chessvoice.core.engine.DifficultyLevel
import com.chessvoice.core.engine.TimeControlConfig
import com.chessvoice.core.voice.VoiceInputMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PersistedClockConfig(
    val initialMinutes: Int = 10,
    val incrementSeconds: Int = 5
)

@Serializable
data class ActiveSessionSnapshot(
    val schemaVersion: Int = 2,
    val gameId: String = "active",
    val title: String = "Partida en curso",
    val modality: TrainingModality = TrainingModality.DIGITAL_BOARD,
    val userColor: Color = Color.WHITE,
    val difficultyId: String = DifficultyLevel.AFICIONADO_1150.id,
    val personalityId: String = "equilibrado",
    val selectedLevel: Int? = null,
    val thinkingTimeMs: Long = 550L,
    val voiceInputMode: VoiceInputMode = VoiceInputMode.MANUAL_PUSH_TO_TALK,
    val announceComputerMoves: Boolean = true,
    val boardFlipped: Boolean = false,
    val timeControlEnabled: Boolean = false,
    val clockConfig: PersistedClockConfig = PersistedClockConfig(),
    val whiteRemainingMs: Long = 600_000L,
    val blackRemainingMs: Long = 600_000L,
    val initialFen: String = ChessBoard.INITIAL_FEN,
    val uciMoves: List<String> = emptyList(),
    val updatedAtEpochMs: Long = 0L,
    // One-based half-move number. Missing entries from old saves have unknown provenance.
    val engineByPly: Map<Int, String> = emptyMap()
) {
    fun toTimeControl(): TimeControlConfig = if (timeControlEnabled) {
        TimeControlConfig.Clock(clockConfig.initialMinutes, clockConfig.incrementSeconds)
    } else {
        TimeControlConfig.Unlimited
    }

    fun restoreGame(): Result<ChessGame> = runCatching {
        val game = ChessGame.newGame(initialFen).getOrThrow()
        for (uci in uciMoves) {
            val played = game.playUci(uci)
            require(played != null) { "No se pudo restaurar jugada UCI guardada: $uci" }
        }
        game
    }
}

class FileActiveSessionStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun save(snapshot: ActiveSessionSnapshot) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    @Synchronized
    fun load(): ActiveSessionSnapshot? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            json.decodeFromString<ActiveSessionSnapshot>(raw)
        }.getOrNull()
    }

    @Synchronized
    fun clear() {
        file.delete()
    }
}
