package com.chessvoice.app.core.engine

import android.content.Context
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.HumanizedBeginnerEngine
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Orquestador multimotor híbrido de Chess Voice:
 * - Rodent IV 0.33 (GPLv3): motor especializado en personalidades diferenciadas.
 * - Stockfish 19 NNUE (GPLv3): análisis, pistas, tácticas y rivales de máxima fuerza.
 * - Motor local Kotlin: respaldo verificado e identificado explícitamente.
 *
 * Garantía de recursos: mantiene como máximo un proceso nativo activo a la vez
 * liberando el motor inactivo antes de activar el otro.
 */
class HybridAndroidEngineGateway(
    context: Context,
    private val fallbackEngine: LocalAlphaBetaEngine = LocalAlphaBetaEngine(),
    private val beginnerEngine: HumanizedBeginnerEngine = HumanizedBeginnerEngine(),
    private val resourceManager: AppResourceManager? = null,
    val stockfish: StockfishAndroidEngineGateway = StockfishAndroidEngineGateway(
        context = context,
        fallbackEngine = fallbackEngine,
        resourceManager = resourceManager
    ),
    val rodent: RodentAndroidEngineGateway = RodentAndroidEngineGateway(
        context = context,
        fallbackEngine = fallbackEngine,
        resourceManager = resourceManager
    )
) : ChessEngineGateway {

    private val routingMutex = Mutex()

    @Volatile
    private var lastActiveEngineId: String = STOCKFISH_ID

    @Volatile
    private var rodentVerifiedByUci: Boolean = false

    @Volatile
    private var stockfishVerifiedByUci: Boolean = false

    @Volatile
    private var lastKnownStockfishName: String? = null

    @Volatile
    private var lastKnownRodentName: String? = null

    override val engineId: String
        get() = when (lastActiveEngineId) {
            HUMANIZED_BEGINNER_ID -> HUMANIZED_BEGINNER_ID
            KOTLIN_ENGINE_ID -> KOTLIN_ENGINE_ID
            RODENT_ID -> rodent.engineId
            STOCKFISH_ID -> stockfish.engineId
            else -> KOTLIN_ENGINE_ID
        }

    override val engineDisplayName: String
        get() = when {
            stockfishVerifiedByUci && rodentVerifiedByUci ->
                "${lastKnownStockfishName ?: "Stockfish 19"} + ${lastKnownRodentName ?: "Rodent IV 0.33"}"
            stockfishVerifiedByUci -> lastKnownStockfishName ?: stockfish.engineDisplayName
            rodentVerifiedByUci -> lastKnownRodentName ?: rodent.engineDisplayName
            else -> stockfish.engineDisplayName
        }

    /**
     * Verifica ambos motores secuencialmente mediante handshake UCI real y deja únicamente
     * un proceso ligero listo (liberando el otro para ahorrar memoria).
     */
    suspend fun warmUpAndVerify(): EngineRuntimeDiagnostics = routingMutex.withLock {
        val sfDiag = stockfish.warmUpAndVerify()
        stockfishVerifiedByUci = sfDiag.isStockfishActive
        if (sfDiag.isStockfishActive) {
            lastKnownStockfishName = sfDiag.engineIdName
        }
        // Liberar Stockfish antes de verificar Rodent IV para no duplicar memoria simultáneamente
        stockfish.releaseIdleProcess()
        resourceManager?.reportState(ManagedSubsystemId.STOCKFISH_19, ResourceLifecycleState.OFF)

        val rodentOk = rodent.warmUpAndVerify()
        rodentVerifiedByUci = rodentOk
        if (rodentOk) {
            lastKnownRodentName = rodent.detectedName() ?: "Rodent IV 0.33"
        }
        rodent.releaseIdleProcess()
        resourceManager?.reportState(ManagedSubsystemId.RODENT_IV, ResourceLifecycleState.OFF)

        currentDiagnostics()
    }

    fun currentDiagnostics(): EngineRuntimeDiagnostics {
        val sf = stockfish.currentDiagnostics()
        val sfAvailable = stockfishVerifiedByUci || sf.isStockfishActive || sf.binaryFound
        val rodentAvailable = rodentVerifiedByUci || rodent.isUsingRodent || rodent.isBinaryAvailable
        val sfName = lastKnownStockfishName ?: if (sf.binaryFound) "Stockfish 19 NNUE" else sf.engineIdName
        val rName = lastKnownRodentName ?: rodent.detectedName() ?: if (rodent.isBinaryAvailable) "Rodent IV 0.33" else null
        val combinedName = when {
            stockfishVerifiedByUci && rodentVerifiedByUci -> "$sfName + ${rName ?: "Rodent IV 0.33"}"
            sfAvailable && rodentAvailable -> "Stockfish 19 + Rodent IV (bajo demanda)"
            stockfishVerifiedByUci -> sfName
            sfAvailable -> "$sfName (bajo demanda)"
            rodentVerifiedByUci -> rName ?: "Rodent IV 0.33"
            rodentAvailable -> "${rName ?: "Rodent IV 0.33"} (bajo demanda)"
            else -> sf.engineIdName
        }
        return sf.copy(
            isStockfishActive = stockfishVerifiedByUci || sf.isStockfishActive,
            verifiedByUciHandshake = stockfishVerifiedByUci || rodentVerifiedByUci || sf.verifiedByUciHandshake,
            engineIdName = combinedName,
            isRodentActive = rodentVerifiedByUci || rodent.isUsingRodent,
            rodentIdName = rName
        )
    }

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        evaluateRouted(fen, config, isAnalysis = false)

    suspend fun evaluateAnalysisPosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        evaluateRouted(fen, config, isAnalysis = true)

    private suspend fun evaluateRouted(
        fen: String,
        config: EngineSearchConfig,
        isAnalysis: Boolean
    ): List<EvaluatedLine> =
        routingMutex.withLock {
            if (!isAnalysis && config.enginePreference == HUMANIZED_BEGINNER_ID) {
                lastActiveEngineId = HUMANIZED_BEGINNER_ID
                return@withLock beginnerEngine.evaluatePosition(fen, config)
            }
            if (!isAnalysis && config.enginePreference == KOTLIN_ENGINE_ID) {
                lastActiveEngineId = KOTLIN_ENGINE_ID
                return@withLock fallbackEngine.evaluatePosition(fen, config)
            }
            val useRodent = rodent.isBinaryAvailable && (
                (!isAnalysis && config.enginePreference == RODENT_ID) ||
                    !stockfish.isNnueInstalled()
                )
            if (useRodent) {
                if (resourceManager != null) {
                    resourceManager.prepareForHeavySubsystem(ManagedSubsystemId.RODENT_IV)
                } else {
                    stockfish.releaseIdleProcess()
                }
                lastActiveEngineId = RODENT_ID
                val lines = rodent.evaluatePosition(fen, config)
                if (lines.firstOrNull()?.engineId == RODENT_ID) {
                    rodentVerifiedByUci = true
                    resourceManager?.onHeavyComputeFinished(ManagedSubsystemId.RODENT_IV)
                }
                lines
            } else {
                if (resourceManager != null) {
                    resourceManager.prepareForHeavySubsystem(ManagedSubsystemId.STOCKFISH_19)
                } else {
                    rodent.releaseIdleProcess()
                }
                lastActiveEngineId = STOCKFISH_ID
                val lines = if (isAnalysis) {
                    stockfish.evaluateAnalysisPosition(fen, config)
                } else {
                    stockfish.evaluatePosition(fen, config)
                }
                if (lines.firstOrNull()?.engineId == STOCKFISH_ID) {
                    stockfishVerifiedByUci = true
                    resourceManager?.onHeavyComputeFinished(ManagedSubsystemId.STOCKFISH_19)
                }
                lines
            }
        }

    override fun stopSearch() {
        stockfish.stopSearch()
        rodent.stopSearch()
        fallbackEngine.stopSearch()
    }

    fun releaseIdleProcess() {
        stockfish.releaseIdleProcess()
        rodent.releaseIdleProcess()
        resourceManager?.reportState(ManagedSubsystemId.STOCKFISH_19, ResourceLifecycleState.OFF)
        resourceManager?.reportState(ManagedSubsystemId.RODENT_IV, ResourceLifecycleState.OFF)
    }

    override fun close() {
        stockfish.close()
        rodent.close()
        fallbackEngine.close()
    }
}
