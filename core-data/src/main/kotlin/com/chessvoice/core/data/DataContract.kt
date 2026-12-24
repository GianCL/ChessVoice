package com.chessvoice.core.data

import com.chessvoice.core.personalities.PersonalityProfile

/**
 * Contratos preparados para persistencia offline (Room / PGN / modalidades).
 */
enum class TrainingModality {
    DIGITAL_BOARD,
    PHYSICAL_BOARD_VOICE,
    BLINDFOLD_VOICE,
    PERSONALITIES_PRACTICE
}

data class SavedGameSummary(
    val id: String,
    val title: String,
    val modality: TrainingModality,
    val pgn: String,
    val updatedAtEpochMs: Long
)

interface GamePersistenceContract {
    suspend fun saveGame(summary: SavedGameSummary)
    suspend fun listGames(): List<SavedGameSummary>
    suspend fun saveCustomPersonality(profile: PersonalityProfile)
}
