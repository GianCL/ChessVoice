package com.chessvoice.app.ui.learn

import org.junit.Assert.assertTrue
import org.junit.Test

class LearningModuleRegistryTest {

    @Test
    fun `exposes only operational modules while preserving future architecture contracts`() {
        val operational = LearningModuleRegistry.operationalModules()
        val all = LearningModuleRegistry.registeredArchitectureContracts()

        assertTrue(operational.isNotEmpty())
        assertTrue(operational.all { it.operational })
        assertTrue(operational.any { it.id == LearningTrackId.COORDINATES_TRAINER })
        assertTrue(operational.any { it.id == LearningTrackId.PHYSICAL_BOARD_VOICE })
        assertTrue(operational.any { it.id == LearningTrackId.OPENING_REPERTOIRES })

        // Verificar que existen los contratos arquitectónicos futuros sin exponerlos como operativos
        val futureIds = setOf(
            LearningTrackId.CHESS_FROM_SCRATCH,
            LearningTrackId.CALCULATION_DRILLS,
            LearningTrackId.ENDGAME_TECHNIQUE,
            LearningTrackId.AI_VOICE_COACH,
            LearningTrackId.CAMERA_BOARD_SCANNER
        )
        for (id in futureIds) {
            val contract = all.firstOrNull { it.id == id }
            assertTrue("Falta contrato futuro $id", contract != null)
            assertTrue("El contrato futuro $id no debe exponerse como operativo aún", contract?.operational == false)
        }
    }
}
