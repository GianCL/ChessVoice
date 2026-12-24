package com.chessvoice.core.data

/**
 * Fotograma estabilizado (p. ej. tras salir de `PAUSED_OCCLUSION` con ventana de `500 ms`)
 * entregado al coordinador de auto-anotación (`AUT-20-AUTO-COMMIT-LAB`).
 */
data class OtbStabilizedFrame(
    val boardQuad: BoardQuad,
    val calibrationState: OtbBoardCalibrationState,
    val previousSignature: String,
    val currentSignature: String,
    val wasRecentlyOccluded: Boolean,
    val timestampMs: Long
)

/**
 * Propuesta de jugada proveniente del futuro clasificador visual de 13 estados o de un proveedor de prueba.
 */
data class OtbMoveCandidateProposal(
    val uci: String,
    val confidence: Float,
    val ambiguous: Boolean = false
)

/**
 * Contrato desacoplado para obtener una jugada candidata a partir de un fotograma estabilizado.
 */
fun interface OtbBoardStateProvider {
    fun proposeMoveCandidate(frame: OtbStabilizedFrame): OtbMoveCandidateProposal?
}

enum class OtbAutoCommitOutcomeKind {
    SKIPPED_DISABLED,
    SKIPPED_NOT_CALIBRATED,
    SKIPPED_DUPLICATE,
    SKIPPED_NO_CANDIDATE,
    SKIPPED_INVALID,
    PENDING_MANUAL,
    COMMITTED
}

data class OtbAutoMoveResult(
    val kind: OtbAutoCommitOutcomeKind,
    val candidate: OtbValidatedMove? = null,
    val recordedSan: String? = null,
    val spokenText: String? = null,
    val shouldSpeak: Boolean = false,
    val pgn: String? = null,
    val detail: String
)

/**
 * Orquestador de auto-anotación OTB (`AUT-20-AUTO-COMMIT-LAB`):
 * - Solo actúa con `BoardQuad` en `AUTO_LOCKED` o `MANUAL_OVERRIDE`.
 * - Alta confianza (`>= autoCommitConfidenceThreshold`) + `OtbMoveValidator` OK ->
 *   1) Tablero / partida en memoria -> 2) PGN -> 3) Voz Reina (cooldown 1200 ms) -> 4) Lichess (`DRY_RUN` por defecto).
 * - Baja confianza o ambigüedad -> no auto-confirma; deja la jugada como candidata pendiente manual.
 * - Protección anti-duplicados por firma/ply y enfriamiento temporal.
 */
class OtbAutoMoveCoordinator(
    private val pgnRecorder: OtbPgnRecorder,
    private val broadcaster: OtbLichessBroadcaster,
    private val voiceCooldownGate: OtbVoiceCooldownGate,
    private val candidateSource: OtbBoardStateProvider,
    val autoCommitConfidenceThreshold: Float = 0.85f,
    private val duplicateCooldownMs: Long = 1000L,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    var autoCommitEnabled: Boolean = true

    @Volatile
    var autoMovesCommitted: Long = 0L
        private set

    @Volatile
    var autoMovesPendingManual: Long = 0L
        private set

    @Volatile
    var autoMoveLowConfidenceSkips: Long = 0L
        private set

    @Volatile
    var lastRejectionReason: OtbRejectionReason = OtbRejectionReason.NONE
        private set

    private var lastCommittedSignature: String? = null
    private var lastCommittedPly: Int = -1
    private var lastCommitAtMs: Long = Long.MIN_VALUE

    fun onStabilizedFrame(
        frame: OtbStabilizedFrame,
        voiceEnabled: Boolean,
        recordPgnEnabled: Boolean,
        broadcastEnabled: Boolean,
        autoEnqueueBroadcast: Boolean = true
    ): OtbAutoMoveResult {
        if (!autoCommitEnabled) {
            return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_DISABLED,
                detail = "Auto-anotación desactivada."
            )
        }

        val calibrated = frame.calibrationState == OtbBoardCalibrationState.AUTO_LOCKED ||
            frame.calibrationState == OtbBoardCalibrationState.MANUAL_OVERRIDE
        if (!calibrated) {
            return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_NOT_CALIBRATED,
                detail = "Tablero sin calibrar (${frame.calibrationState.displayLabel})."
            )
        }

        val now = if (frame.timestampMs > 0L) frame.timestampMs else timeProviderMs()
        val sameStateAndPly = frame.currentSignature.isNotBlank() &&
            frame.currentSignature == lastCommittedSignature &&
            pgnRecorder.moveCount() == lastCommittedPly
        val withinCooldown = lastCommitAtMs != Long.MIN_VALUE &&
            frame.currentSignature == lastCommittedSignature &&
            (now - lastCommitAtMs) < duplicateCooldownMs
        if (sameStateAndPly || withinCooldown) {
            lastRejectionReason = OtbRejectionReason.COOLDOWN
            return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_DUPLICATE,
                detail = "Estado duplicado ignorado."
            )
        }

        val proposal = candidateSource.proposeMoveCandidate(frame)
            ?: return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_NO_CANDIDATE,
                detail = "Sin jugada candidata estable."
            )

        val validator = pgnRecorder.createMoveValidator()
        val validated = validator.validateCandidateTransition(
            previousSignature = frame.previousSignature,
            newSignature = proposal.uci,
            confidence = proposal.confidence
        ) ?: run {
            lastRejectionReason = OtbRejectionReason.ILLEGAL
            return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_INVALID,
                detail = "Propuesta rechazada por OtbMoveValidator."
            )
        }

        if (proposal.ambiguous || proposal.confidence < autoCommitConfidenceThreshold) {
            autoMovesPendingManual++
            if (proposal.confidence < autoCommitConfidenceThreshold) {
                autoMoveLowConfidenceSkips++
            }
            lastRejectionReason = if (proposal.ambiguous) OtbRejectionReason.AMBIGUOUS else OtbRejectionReason.LOW_CONF
            val reason = if (proposal.ambiguous) {
                "ambigua"
            } else {
                "confianza ${(proposal.confidence * 100).toInt()}% < ${(autoCommitConfidenceThreshold * 100).toInt()}%"
            }
            return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.PENDING_MANUAL,
                candidate = validated,
                detail = "Candidata pendiente (${validated.san}): $reason."
            )
        }

        // 1) Aplicar jugada al tablero en memoria antes de PGN/voz
        val recorded = pgnRecorder.recordValidatedMove(validated)
            ?: return OtbAutoMoveResult(
                kind = OtbAutoCommitOutcomeKind.SKIPPED_INVALID,
                detail = "No se pudo aplicar ${validated.san}."
            )

        lastCommittedSignature = frame.currentSignature
        lastCommittedPly = pgnRecorder.moveCount()
        lastCommitAtMs = now
        autoMovesCommitted++

        // 2) Exportar PGN en memoria si grabar o transmitir están activos
        val pgn = if (recordPgnEnabled || broadcastEnabled) pgnRecorder.exportPgn() else null

        // 3) Voz de Reina respetando cooldown de 1200 ms
        val shouldSpeak = voiceEnabled && voiceCooldownGate.tryAcquire()
        lastRejectionReason = if (voiceEnabled && !shouldSpeak) OtbRejectionReason.COOLDOWN else OtbRejectionReason.NONE

        // 4) Encolar push Lichess si se solicitó directamente (DRY_RUN por defecto)
        if (broadcastEnabled && autoEnqueueBroadcast && pgn != null) {
            broadcaster.enqueueAndPush(pgn = pgn, moveCount = pgnRecorder.moveCount())
        }

        return OtbAutoMoveResult(
            kind = OtbAutoCommitOutcomeKind.COMMITTED,
            candidate = validated,
            recordedSan = recorded.san,
            spokenText = validated.spokenSpanish,
            shouldSpeak = shouldSpeak,
            pgn = pgn,
            detail = "Auto-anotada: ${recorded.san} (${validated.spokenSpanish})"
        )
    }

    /**
     * Libera la guarda anti-duplicados (p. ej. tras Deshacer última o Reiniciar partida).
     */
    fun resetDuplicateGuard() {
        lastCommittedSignature = null
        lastCommittedPly = -1
        lastCommitAtMs = Long.MIN_VALUE
    }

    fun resetAll() {
        resetDuplicateGuard()
        autoMovesCommitted = 0L
        autoMovesPendingManual = 0L
        autoMoveLowConfidenceSkips = 0L
        lastRejectionReason = OtbRejectionReason.NONE
    }
}
