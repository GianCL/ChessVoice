package com.chessvoice.app.core.engine

import android.content.Context
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Orquestador multimotor híbrido de Chess Voice:
 * - Rodent IV 0.33 (GPLv3): motor especializado en personalidades diferenciadas.
 * - Stockfish 16 NNUE (GPLv3): análisis, pistas, tácticas y rivales de máxima fuerza.
 * - Motor local Kotlin: respaldo verificado e identificado explícitamente.
 *
 * Garantía de recursos: mantiene como máximo un proceso nativo activo a la vez
 * liberando el motor inactivo antes de activar el otro.
 */
class HybridAndroidEngineGateway(
    context: Context,
    private val fallbackEngine: LocalAlphaBetaEngine = LocalAlphaBetaEngine(),
    val stockfish: StockfishAndroidEngineGateway = StockfishAndroidEngineGateway(context, fallbackEngine),
    val rodent: RodentAndroidEngineGateway = RodentAndroidEngineGateway(context, fallbackEngine)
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
            RODENT_ID -> rodent.engineId
            STOCKFISH_ID -> stockfish.engineId
            else -> KOTLIN_ENGINE_ID
        }

    override val engineDisplayName: String
        get() = when {
            stockfishVerifiedByUci && rodentVerifiedByUci ->
                "${lastKnownStockfishName ?: "Stockfish 16"} + ${lastKnownRodentName ?: "Rodent IV 0.33"}"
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

        val rodentOk = rodent.warmUpAndVerify()
        rodentVerifiedByUci = rodentOk
        if (rodentOk) {
            lastKnownRodentName = rodent.detectedName() ?: "Rodent IV 0.33"
        }
        rodent.releaseIdleProcess()

        currentDiagnostics()
    }

    fun currentDiagnostics(): EngineRuntimeDiagnostics {
        val sf = stockfish.currentDiagnostics()
        val sfName = lastKnownStockfishName ?: sf.engineIdName
        val rName = lastKnownRodentName ?: rodent.detectedName()
        val combinedName = when {
            stockfishVerifiedByUci && rodentVerifiedByUci -> "$sfName + ${rName ?: "Rodent IV 0.33"}"
            stockfishVerifiedByUci -> sfName
            rodentVerifiedByUci -> rName ?: "Rodent IV 0.33"
            else -> sf.engineIdName
        }
        return sf.copy(
            isStockfishActive = stockfishVerifiedByUci || sf.isStockfishActive,
            verifiedByUciHandshake = stockfishVerifiedByUci || rodentVerifiedByUci || sf.verifiedByUciHandshake,
            engineIdName = combinedName,
            isRodentActive = rodentVerifiedByUci || rodent.isUsingRodent,
            rodentIdName = rName ?: if (rodent.isBinaryAvailable) "Rodent IV 0.33" else null
        )
    }

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        routingMutex.withLock {
            val useRodent = config.enginePreference == RODENT_ID && rodent.isBinaryAvailable
            if (useRodent) {
                // Evitar mantener Stockfish y Rodent activos a la vez
                stockfish.releaseIdleProcess()
                lastActiveEngineId = RODENT_ID
                val lines = rodent.evaluatePosition(fen, config)
                if (lines.firstOrNull()?.engineId == RODENT_ID) {
                    rodentVerifiedByUci = true
                }
                lines
            } else {
                rodent.releaseIdleProcess()
                lastActiveEngineId = STOCKFISH_ID
                val lines = stockfish.evaluatePosition(fen, config)
                if (lines.firstOrNull()?.engineId == STOCKFISH_ID) {
                    stockfishVerifiedByUci = true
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
    }

    override fun close() {
        stockfish.close()
        rodent.close()
        fallbackEngine.close()
    }
}
