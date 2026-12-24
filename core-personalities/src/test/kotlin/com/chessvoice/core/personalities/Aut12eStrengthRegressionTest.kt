package com.chessvoice.core.personalities

import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de regresión de fuerza real AUT-CHESSVOICE-12E:
 * - Ningún perfil Rodent IV debe activar UCI_LimitStrength (causaba Sleep() throttle a profundidad 1).
 * - Maestro 2700 (Valeria Paz) y Bruno Pazos 2500 usan Stockfish 19 sin jitter UCI_LimitStrength,
 *   con Skill Level = 20 y MultiPV respetado (Maestro MultiPV = 1, 450k nodos).
 * - Progresión monótona de nodos de Rodent IV de 1450 a 2300.
 */
class Aut12eStrengthRegressionTest {

    @Test
    fun `rodent profiles avoid sleep throttle uci_limitstrength and scale nodes monotonically`() {
        val rodentProfiles = BuiltInPersonalities.allPersonalities().filter { it.engineId == RODENT_ID }
        assertTrue(rodentProfiles.size >= 10)
        for (p in rodentProfiles) {
            assertNull("Rodent profile ${p.id} must not enable UCI_LimitStrength Sleep throttle", p.uciEloLimit)
            val cfg = p.toEngineSearchConfig()
            assertNull("Rodent search config for ${p.id} must not send targetElo", cfg.targetElo)
            assertTrue("Rodent profile ${p.id} must have nodes >= 8000", (cfg.nodesLimit ?: 0L) >= 8_000L)
            assertEquals("Rodent profile ${p.id} should use 1 thread for deterministic nodes", 1, cfg.threads)
        }

        // Progresión estricta de presupuesto de nodos entre bandas de fuerza
        val n1450 = BuiltInPersonalities.EQUILIBRADO.searchNodesBudget!!
        val n1550 = BuiltInPersonalities.ATACANTE.searchNodesBudget!!
        val n1600 = BuiltInPersonalities.DEFENSIVO.searchNodesBudget!!
        val n1800 = BuiltInPersonalities.TACTICO.searchNodesBudget!!
        val n2100 = BuiltInPersonalities.AVANZADO.searchNodesBudget!!
        val n2300 = BuiltInPersonalities.ADA_BERNAL.searchNodesBudget!!
        assertTrue(n1450 < n1550 && n1550 < n1600 && n1600 < n1800 && n1800 < n2100 && n2100 < n2300)
    }

    @Test
    fun `maestro 2700 and bruno 2500 run stockfish 19 at skill 20 without random uci_elo jitter`() {
        val maestro = BuiltInPersonalities.MAESTRO
        assertEquals(STOCKFISH_ID, maestro.engineId)
        assertEquals(20, maestro.skillLevel)
        assertNull(maestro.uciEloLimit)
        val mCfg = maestro.toEngineSearchConfig()
        assertEquals("Maestro 2700 must preserve MultiPV=1 for full single-PV strength", 1, mCfg.multiPv)
        assertNull(mCfg.targetElo)
        assertTrue((mCfg.nodesLimit ?: 0L) >= 400_000L)

        val bruno = BuiltInPersonalities.BRUNO_PAZOS
        assertEquals(STOCKFISH_ID, bruno.engineId)
        assertEquals(20, bruno.skillLevel)
        assertNull(bruno.uciEloLimit)
        val bCfg = bruno.toEngineSearchConfig()
        assertEquals(2, bCfg.multiPv)
        assertTrue((bCfg.nodesLimit ?: 0L) in 120_000L..250_000L)
    }
}
