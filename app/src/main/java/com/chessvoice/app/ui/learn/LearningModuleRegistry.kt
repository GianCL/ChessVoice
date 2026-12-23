package com.chessvoice.app.ui.learn

/**
 * Arquitectura extensible para la sección «Aprender» y herramientas avanzadas de Chess Voice.
 *
 * Prepara los contratos estructurales para futuras modalidades (ajedrez desde cero, cálculo,
 * aperturas, finales, profesor IA y reconocimiento de tablero por cámara), garantizando que
 * la interfaz publicada muestre ÚNICAMENTE módulos 100 % operativos (`operational == true`).
 */
enum class LearningTrackId {
    COORDINATES_TRAINER,
    PHYSICAL_BOARD_VOICE,
    STOCKFISH_ANALYSIS_BOARD,
    OPPONENT_STYLES_STUDY,
    // Contratos preparados para futuras versiones (ocultos hasta estar 100 % operativos):
    CHESS_FROM_SCRATCH,
    CALCULATION_DRILLS,
    OPENING_REPERTOIRES,
    ENDGAME_TECHNIQUE,
    AI_VOICE_COACH,
    CAMERA_BOARD_SCANNER
}

enum class LearningCategory(val title: String) {
    PRACTICE("Práctica"),
    TOOLS("Herramientas de estudio"),
    FUTURE_CURRICULUM("Currículo ampliable")
}

data class LearningModuleDescriptor(
    val id: LearningTrackId,
    val title: String,
    val subtitle: String,
    val category: LearningCategory,
    val operational: Boolean
)

object LearningModuleRegistry {

    private val allModules: List<LearningModuleDescriptor> = listOf(
        LearningModuleDescriptor(
            id = LearningTrackId.COORDINATES_TRAINER,
            title = "Entrenar coordenadas",
            subtitle = "Identifica casillas al instante tocando el tablero o diciéndolas por voz",
            category = LearningCategory.PRACTICE,
            operational = true
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.PHYSICAL_BOARD_VOICE,
            title = "Entrenar con tablero físico",
            subtitle = "Juega sin mirar la pantalla con anuncio y escucha en español",
            category = LearningCategory.PRACTICE,
            operational = true
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.STOCKFISH_ANALYSIS_BOARD,
            title = "Tablero de análisis",
            subtitle = "Revisa tus partidas guardadas jugada a jugada con Stockfish 19 NNUE",
            category = LearningCategory.TOOLS,
            operational = true
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.OPPONENT_STYLES_STUDY,
            title = "Estudiar estilos de oponentes",
            subtitle = "16 perfiles con aperturas y parámetros diferenciados (catálogo ampliable)",
            category = LearningCategory.TOOLS,
            operational = true
        ),
        // Contratos arquitectónicos preparados para futuras versiones (operational = false -> no visibles)
        LearningModuleDescriptor(
            id = LearningTrackId.CHESS_FROM_SCRATCH,
            title = "Ajedrez desde cero",
            subtitle = "Reglas, movimiento de piezas y mates básicos paso a paso",
            category = LearningCategory.FUTURE_CURRICULUM,
            operational = false
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.CALCULATION_DRILLS,
            title = "Entrenamiento de cálculo",
            subtitle = "Visualización de variantes sin mover piezas",
            category = LearningCategory.FUTURE_CURRICULUM,
            operational = false
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.OPENING_REPERTOIRES,
            title = "Repertorio de aperturas",
            subtitle = "Italiana, Española, Siciliana, Francesa, Caro-Kann, Gambito de Dama, India de Rey y Londres (offline)",
            category = LearningCategory.TOOLS,
            operational = true
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.ENDGAME_TECHNIQUE,
            title = "Finales esenciales",
            subtitle = "Técnica práctica contra Stockfish en finales fundamentales",
            category = LearningCategory.FUTURE_CURRICULUM,
            operational = false
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.AI_VOICE_COACH,
            title = "Profesor IA por voz",
            subtitle = "Explicaciones habladas de planes y errores tras cada partida",
            category = LearningCategory.FUTURE_CURRICULUM,
            operational = false
        ),
        LearningModuleDescriptor(
            id = LearningTrackId.CAMERA_BOARD_SCANNER,
            title = "Reconocer tablero con cámara",
            subtitle = "Captura de posición FEN desde un tablero físico real",
            category = LearningCategory.FUTURE_CURRICULUM,
            operational = false
        )
    )

    /** Devuelve exclusivamente los módulos 100 % operativos para la UI publicada. */
    fun operationalModules(): List<LearningModuleDescriptor> = allModules.filter { it.operational }

    /** Devuelve todos los contratos registrados (para pruebas de arquitectura extensible). */
    fun registeredArchitectureContracts(): List<LearningModuleDescriptor> = allModules
}
