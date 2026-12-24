package com.chessvoice.core.data

import com.chessvoice.core.engine.ErrorMotif

/**
 * Lección interactiva verificada de la **Academia de ajedrez** (100 % offline, coste $0).
 */
data class AcademyLesson(
    val id: String,
    val moduleId: String,
    val orderIndex: Int,
    val title: String,
    val summary: String,
    val fen: String,
    val expectedMovesUci: List<String>,
    val hint: String,
    val explanation: String,
    val voiceScript: String,
    val openingKeyword: String? = null
)

/**
 * Evaluación breve de cierre de módulo (100 % offline).
 */
data class AcademyQuizQuestion(
    val question: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val explanationEs: String
)

/**
 * Módulo curricular estructurado (7 módulos en español).
 */
data class AcademyModule(
    val id: String,
    val number: Int,
    val title: String,
    val subtitle: String,
    val badgeTitle: String,
    val recommendedForMotifs: Set<String>,
    val lessons: List<AcademyLesson>,
    val quiz: AcademyQuizQuestion
)

/**
 * Catálogo curricular completo y verificado (7 módulos · 21 lecciones interactivas · 7 evaluaciones).
 */
object AcademyCatalog {

    val modules: List<AcademyModule> = listOf(
        // 01 · FUNDAMENTOS
        AcademyModule(
            id = "mod_01_fundamentals",
            number = 1,
            title = "01 · Fundamentos",
            subtitle = "Jaque mate, coronación y movimiento seguro",
            badgeTitle = "Diploma de Fundamentos",
            recommendedForMotifs = setOf(ErrorMotif.MISSED_MATE.name),
            lessons = listOf(
                AcademyLesson(
                    id = "f_01",
                    moduleId = "mod_01_fundamentals",
                    orderIndex = 1,
                    title = "Jaque mate del pasillo",
                    summary = "Aprovecha que los propios peones impiden escapar al rey rival.",
                    fen = "6k1/5ppp/8/8/8/8/8/4R1K1 w - - 0 1",
                    expectedMovesUci = listOf("e1e8"),
                    hint = "Lleva tu torre hasta la octava fila para dar jaque sin escape.",
                    explanation = "Re8# es jaque mate inmediato porque los peones negros en f7, g7 y h7 bloquean la retirada del rey.",
                    voiceScript = "Jaque mate del pasillo. Lleva la torre hasta la última fila para rematar al rey encerrado."
                ),
                AcademyLesson(
                    id = "f_02",
                    moduleId = "mod_01_fundamentals",
                    orderIndex = 2,
                    title = "Mate apoyado con Dama y Rey",
                    summary = "Coordina tu rey y tu dama para sellar todas las casillas de escape.",
                    fen = "7k/8/5KQ1/8/8/8/8/8 w - - 0 1",
                    expectedMovesUci = listOf("g6g7"),
                    hint = "Acerque la dama al rey rival donde tu propio rey la defienda.",
                    explanation = "Qg7# es jaque mate porque tu rey en f6 protege la dama y el rey negro no puede capturar ni huir.",
                    voiceScript = "Mate con dama y rey. Acerca la dama donde tu propio rey la proteja."
                ),
                AcademyLesson(
                    id = "f_03",
                    moduleId = "mod_01_fundamentals",
                    orderIndex = 3,
                    title = "Coronación con jaque",
                    summary = "Transforma tu peón en la última fila en la pieza más poderosa.",
                    fen = "6k1/4P3/8/8/8/8/8/6K1 w - - 0 1",
                    expectedMovesUci = listOf("e7e8q"),
                    hint = "Avanza tu peón a e8 y elige coronar dama.",
                    explanation = "e8=Q corona una dama dando jaque inmediato al rey negro.",
                    voiceScript = "Coronación. Avanza el peón a la octava fila y conviértelo en dama."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Qué diferencia al jaque mate del ahogado?",
                options = listOf(
                    "En el jaque mate el rey está en jaque y no puede escapar; en el ahogado no está en jaque pero no tiene jugadas legales.",
                    "El ahogado ocurre solo cuando quedan únicamente los dos reyes.",
                    "En el jaque mate siempre se captura el rey en la siguiente jugada."
                ),
                correctOptionIndex = 0,
                explanationEs = "El ahogado es tablas porque el rey no está en jaque, aunque no existan movimientos legales."
            )
        ),

        // 02 · PRINCIPIANTE
        AcademyModule(
            id = "mod_02_beginner",
            number = 2,
            title = "02 · Principiante",
            subtitle = "Centro, desarrollo y enroque temprano",
            badgeTitle = "Estratega Inicial",
            recommendedForMotifs = setOf(ErrorMotif.KING_SAFETY.name, ErrorMotif.DEVELOPMENT_CENTER.name),
            lessons = listOf(
                AcademyLesson(
                    id = "b_01",
                    moduleId = "mod_02_beginner",
                    orderIndex = 1,
                    title = "Reclama el centro",
                    summary = "Empieza ocupando e4 para abrir líneas al alfil y a la dama.",
                    fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                    expectedMovesUci = listOf("e2e4"),
                    hint = "Avanza dos casillas el peón situado delante de tu rey.",
                    explanation = "e4 controla d5 y f5 y libera rápidamente al alfil de casillas claras.",
                    voiceScript = "Reclama el centro. Empieza avanzando el peón de rey dos casillas."
                ),
                AcademyLesson(
                    id = "b_02",
                    moduleId = "mod_02_beginner",
                    orderIndex = 2,
                    title = "Enroque corto protector",
                    summary = "Pon a salvo tu rey y conecta las torres antes de atacar.",
                    fen = "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4",
                    expectedMovesUci = listOf("e1g1"),
                    hint = "Mueve tu rey dos casillas hacia la torre del flanco de rey.",
                    explanation = "O-O protege al rey detrás de tres peones y activa la torre de h1.",
                    voiceScript = "Enroque corto. Resguarda tu rey y prepara tus torres para el centro."
                ),
                AcademyLesson(
                    id = "b_03",
                    moduleId = "mod_02_beginner",
                    orderIndex = 3,
                    title = "Desarrollo del caballo",
                    summary = "Saca tu caballo a su mejor casilla natural atacando e5.",
                    fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
                    expectedMovesUci = listOf("g1f3"),
                    hint = "Desarrolla el caballo del flanco de rey hacia el centro.",
                    explanation = "Cf3 desarrolla una pieza menor, presiona e5 y prepara el enroque corto.",
                    voiceScript = "Desarrollo del caballo. Llévalo a una casilla activa presionando el peón central."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Qué objetivo es prioritario en las primeras 10 jugadas?",
                options = listOf(
                    "Lanzar la dama lo antes posible por el tablero.",
                    "Desarrollar caballos y alfiles, controlar el centro y enrocar.",
                    "Avanzar todos los peones de los extremos."
                ),
                correctOptionIndex = 1,
                explanationEs = "El desarrollo rápido, el dominio central y la seguridad del rey construyen una posición sana."
            )
        ),

        // 03 · TÁCTICA
        AcademyModule(
            id = "mod_03_tactics",
            number = 3,
            title = "03 · Táctica",
            subtitle = "Clavadas, horquillas y ataques al punto f7",
            badgeTitle = "Ojo Táctico",
            recommendedForMotifs = setOf(ErrorMotif.HANGING_PIECE.name, ErrorMotif.MISSED_CAPTURE.name, ErrorMotif.MISSED_MATE.name),
            lessons = listOf(
                AcademyLesson(
                    id = "t_01",
                    moduleId = "mod_03_tactics",
                    orderIndex = 1,
                    title = "Remate sobre f7",
                    summary = "f7 es la casilla más vulnerable al inicio porque solo la defiende el rey.",
                    fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
                    expectedMovesUci = listOf("h5f7"),
                    hint = "Tu alfil apoya la casilla f7: busca el golpe decisivo con la dama.",
                    explanation = "Dxf7# aprovecha la debilidad de f7 con apoyo del alfil en c4.",
                    voiceScript = "Ataque en efe siete. Tu alfil apoya la casilla para el golpe definitivo de dama."
                ),
                AcademyLesson(
                    id = "t_02",
                    moduleId = "mod_03_tactics",
                    orderIndex = 2,
                    title = "Horquilla real de caballo",
                    summary = "Ataca simultáneamente al rey y a la torre con una sola jugada.",
                    fen = "r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1",
                    expectedMovesUci = listOf("d5c7"),
                    hint = "Salta con el caballo para dar jaque y amenazar a la vez la torre en a8.",
                    explanation = "Cc7+ es un doble ataque clásico que gana la torre de a8.",
                    voiceScript = "Horquilla de caballo. Busca el salto que ataque al rey y a la torre al mismo tiempo."
                ),
                AcademyLesson(
                    id = "t_03",
                    moduleId = "mod_03_tactics",
                    orderIndex = 3,
                    title = "Clavada absoluta con torre",
                    summary = "Inmoviliza la pieza rival alineándola con su propio rey.",
                    fen = "4k3/8/4n3/8/8/8/8/R5K1 w - - 0 1",
                    expectedMovesUci = listOf("a1e1"),
                    hint = "Coloca tu torre en la misma columna que el caballo y el rey negro.",
                    explanation = "Te1 clava absolutamente al caballo en e6 contra el rey en e8.",
                    voiceScript = "Clavada absoluta. Alinea tu torre en la columna del rey para inmovilizar el caballo."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Qué tres recursos debes comprobar en cada turno?",
                options = listOf(
                    "Jaques, capturas y amenazas.",
                    "Solo los movimientos de peón.",
                    "Únicamente la posición de tu propia torre."
                ),
                correctOptionIndex = 0,
                explanationEs = "Revisar jaques, capturas y amenazas reduce drásticamente los errores tácticos."
            )
        ),

        // 04 · APERTURAS
        AcademyModule(
            id = "mod_04_openings",
            number = 4,
            title = "04 · Aperturas",
            subtitle = "Conexión directa con tus 16 repertorios offline",
            badgeTitle = "Maestro de Aperturas",
            recommendedForMotifs = setOf(ErrorMotif.DEVELOPMENT_CENTER.name),
            lessons = listOf(
                AcademyLesson(
                    id = "o_01",
                    moduleId = "mod_04_openings",
                    orderIndex = 1,
                    title = "Apertura Italiana (C50)",
                    summary = "Coloca el alfil en la diagonal activa apuntando a f7.",
                    fen = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3",
                    expectedMovesUci = listOf("f1c4"),
                    hint = "Desarrolla tu alfil de casillas claras apuntando hacia f7.",
                    explanation = "Ac4 define la Apertura Italiana, preparando el enroque rápido y la presión central.",
                    voiceScript = "Apertura Italiana. Saca el alfil a ce cuatro apuntando a efe siete.",
                    openingKeyword = "Italiana"
                ),
                AcademyLesson(
                    id = "o_02",
                    moduleId = "mod_04_openings",
                    orderIndex = 2,
                    title = "Sistema Londres (D02)",
                    summary = "Sólido esquema de desarrollo que saca el alfil antes de jugar e3.",
                    fen = "rnbqkbnr/ppp1pppp/8/3p4/3P4/5N2/PPP1PPPP/RNBQKB1R w KQkq - 0 2",
                    expectedMovesUci = listOf("c1f4"),
                    hint = "Desarrolla tu alfil de casillas oscuras fuera de la cadena de peones.",
                    explanation = "Af4 caracteriza al Sistema Londres, muy fiable contra cualquier respuesta negra.",
                    voiceScript = "Sistema Londres. Desarrolla tu alfil a efe cuatro antes de cerrar la cadena.",
                    openingKeyword = "Londres"
                ),
                AcademyLesson(
                    id = "o_03",
                    moduleId = "mod_04_openings",
                    orderIndex = 3,
                    title = "Defensa Siciliana (B20)",
                    summary = "Responde a e4 luchando por d4 de forma asimétrica.",
                    fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
                    expectedMovesUci = listOf("c7c5"),
                    hint = "Avanza el peón c para combatir la casilla d4.",
                    explanation = "1...c5 inicia la Defensa Siciliana, una de las respuestas más ambiciosas frente a e4.",
                    voiceScript = "Defensa Siciliana. Responde con ce cinco para luchar por el centro.",
                    openingKeyword = "Siciliana"
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Por qué en el Sistema Londres se saca el alfil a f4 antes de jugar e3?",
                options = listOf(
                    "Para evitar que quede encerrado detrás de los propios peones.",
                    "Porque las reglas prohíben mover e3 antes que Af4.",
                    "Para cambiarlo inmediatamente por un peón."
                ),
                correctOptionIndex = 0,
                explanationEs = "Al colocar Af4 fuera de la cadena, luego puedes completar la pirámide e3-c3 manteniendo activo el alfil."
            )
        ),

        // 05 · ESTRATEGIA
        AcademyModule(
            id = "mod_05_strategy",
            number = 5,
            title = "05 · Estrategia",
            subtitle = "Columnas abiertas, séptima fila y coordinación",
            badgeTitle = "Planificador Estratégico",
            recommendedForMotifs = setOf(ErrorMotif.POSITIONAL_LOSS.name),
            lessons = listOf(
                AcademyLesson(
                    id = "s_01",
                    moduleId = "mod_05_strategy",
                    orderIndex = 1,
                    title = "Invadir la séptima fila",
                    summary = "Una torre en séptima ata al rey y ataca la base de peones.",
                    fen = "6k1/5ppp/4p3/8/8/4P3/5PPP/R5K1 w - - 0 1",
                    expectedMovesUci = listOf("a1a7"),
                    hint = "Usa la columna abierta a para llevar tu torre a la séptima fila.",
                    explanation = "Ta7 domina la séptima fila, fija los peones negros y limita al rey.",
                    voiceScript = "Séptima fila. Sube la torre por la columna abierta hasta la séptima fila."
                ),
                AcademyLesson(
                    id = "s_02",
                    moduleId = "mod_05_strategy",
                    orderIndex = 2,
                    title = "Activación del alfil",
                    summary = "Desarrolla tu última pieza menor conectando las torres.",
                    fen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/4P3/2NP1N2/PPP1BPPP/R1BQ1RK1 w - - 0 7",
                    expectedMovesUci = listOf("c1e3"),
                    hint = "Reta al fuerte alfil negro de c5 desarrollando tu alfil de casillas oscuras.",
                    explanation = "Ae3 cuestiona el alfil activo rival y completa el desarrollo.",
                    voiceScript = "Activación del alfil. Desafía al alfil rival en ce cinco y conecta tus torres."
                ),
                AcademyLesson(
                    id = "s_03",
                    moduleId = "mod_05_strategy",
                    orderIndex = 3,
                    title = "Capturar peón central débil",
                    summary = "Aprovecha una debilidad estructural sin defensa suficiente.",
                    fen = "6k1/pp3ppp/4p3/8/3p4/5N2/PP3PPP/6K1 w - - 0 1",
                    expectedMovesUci = listOf("f3d4"),
                    hint = "Tu caballo puede capturar gratis el peón aislado central.",
                    explanation = "Cxd4 elimina el peón débil y sitúa tu caballo en una gran casilla central.",
                    voiceScript = "Debilidad central. Captura el peón aislado y mejora tu caballo."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Por qué es tan valiosa una torre en la séptima fila?",
                options = listOf(
                    "Porque puede capturar sin restricciones en diagonal.",
                    "Porque presiona la cadena de peones rival y restringe al rey enemigo.",
                    "Porque vale automáticamente lo mismo que dos damas."
                ),
                correctOptionIndex = 1,
                explanationEs = "La séptima fila ataca peones aún sin defender y mantiene pasivo al rey rival."
            )
        ),

        // 06 · FINALES
        AcademyModule(
            id = "mod_06_endgames",
            number = 6,
            title = "06 · Finales",
            subtitle = "Oposición, regla del cuadrado y finales de torre",
            badgeTitle = "Técnico de Finales",
            recommendedForMotifs = setOf(ErrorMotif.ENDGAME_TECHNIQUE.name),
            lessons = listOf(
                AcademyLesson(
                    id = "e_01",
                    moduleId = "mod_06_endgames",
                    orderIndex = 1,
                    title = "Tomar la oposición",
                    summary = "Conduce tu rey delante del peón para ganar espacio decisivo.",
                    fen = "4k3/8/8/4K3/4P3/8/8/8 w - - 0 1",
                    expectedMovesUci = listOf("e5e6"),
                    hint = "Avanza tu rey frente al rey negro dejando una casilla entre ambos.",
                    explanation = "Re6 toma la oposición en la sexta fila y asegura el avance ganador del peón.",
                    voiceScript = "Oposición de reyes. Lleva tu rey a la sexta fila frente al rey rival."
                ),
                AcademyLesson(
                    id = "e_02",
                    moduleId = "mod_06_endgames",
                    orderIndex = 2,
                    title = "Regla del cuadrado",
                    summary = "Empuja tu peón pasado cuando el rey rival no logra alcanzarlo.",
                    fen = "8/8/8/4P3/8/8/k7/4K3 w - - 0 1",
                    expectedMovesUci = listOf("e5e6"),
                    hint = "El rey negro está muy lejos: avanza tu peón pasado sin dudar.",
                    explanation = "e6 deja al rey negro fuera del cuadrado del peón y garantiza la coronación.",
                    voiceScript = "Regla del cuadrado. Avanza el peón pasado porque el rey enemigo no llega a detenerlo."
                ),
                AcademyLesson(
                    id = "e_03",
                    moduleId = "mod_06_endgames",
                    orderIndex = 3,
                    title = "Cortar al rey rival",
                    summary = "Impide que el rey enemigo se acerque a tu peón pasado.",
                    fen = "4k3/8/8/8/4P3/8/8/R3K3 w - - 0 1",
                    expectedMovesUci = listOf("a1a7"),
                    hint = "Coloca la torre en la séptima fila para encerrar al rey negro en la octava.",
                    explanation = "Ta7 corta al rey enemigo y permite coronar el peón con tranquilidad.",
                    voiceScript = "Corte del rey. Lleva la torre a la séptima fila para impedir que el rey negro baje."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Qué ventaja ofrece llevar el rey delante de tu peón en finales básicos?",
                options = listOf(
                    "Despeja las casillas clave y abre paso a la coronación.",
                    "Evita que el rival pueda rendirse.",
                    "Permite avanzar el peón de tres en tres casillas."
                ),
                correctOptionIndex = 0,
                explanationEs = "En los finales de rey y peón, la actividad del rey es el factor decisivo."
            )
        ),

        // 07 · COMPETICIÓN
        AcademyModule(
            id = "mod_07_competition",
            number = 7,
            title = "07 · Competición",
            subtitle = "Seguridad, prevención de blunders y remates limpios",
            badgeTitle = "Competidor de Torneo",
            recommendedForMotifs = setOf(ErrorMotif.ALLOWED_MATE.name, ErrorMotif.HANGING_PIECE.name, ErrorMotif.POSITIONAL_LOSS.name),
            lessons = listOf(
                AcademyLesson(
                    id = "c_01",
                    moduleId = "mod_07_competition",
                    orderIndex = 1,
                    title = "Castigar el pasillo rival",
                    summary = "Detecta inmediatamente cuando el rival olvidó abrir aire para su rey.",
                    fen = "3r2k1/5ppp/8/8/4P3/8/5PPP/3R2K1 w - - 0 1",
                    expectedMovesUci = listOf("d1d8"),
                    hint = "Tu torre puede capturar en la última fila aprovechando la debilidad del pasillo.",
                    explanation = "Txd8# remata la partida porque los peones negros impiden escapar al rey.",
                    voiceScript = "Competición. Castiga la debilidad del pasillo capturando la torre en la octava fila."
                ),
                AcademyLesson(
                    id = "c_02",
                    moduleId = "mod_07_competition",
                    orderIndex = 2,
                    title = "Escapar del ataque con jaque",
                    summary = "Cuando ataquen tu dama, busca una retirada activa que gane un tiempo.",
                    fen = "1k6/8/8/3p4/4Q3/8/8/4K3 w - - 0 1",
                    expectedMovesUci = listOf("e4e5"),
                    hint = "El peón de d5 ataca tu dama: retírala dando jaque al rey negro.",
                    explanation = "De5+ salva la dama con ganancia de tiempo atacando al rey enemigo.",
                    voiceScript = "Salva tu dama atacada. Busca una retirada activa dando jaque al rey rival."
                ),
                AcademyLesson(
                    id = "c_03",
                    moduleId = "mod_07_competition",
                    orderIndex = 3,
                    title = "Comprobar piezas indefensas",
                    summary = "Antes de complicar el juego, verifica si puedes ganar material limpio.",
                    fen = "4k3/8/8/3b4/8/8/8/3RK2R w - - 0 1",
                    expectedMovesUci = listOf("d1d5"),
                    hint = "El alfil negro en d5 no tiene defensa: captúralo con tu torre.",
                    explanation = "Txd5 gana una pieza completa sin contrajuego rival.",
                    voiceScript = "Cálculo limpio. El alfil central está sin defensa; captúralo con la torre."
                )
            ),
            quiz = AcademyQuizQuestion(
                question = "¿Qué hábito reduce más los errores graves en partidas con reloj?",
                options = listOf(
                    "Mover siempre en menos de dos segundos.",
                    "Hacer un chequeo rápido de piezas colgadas y amenazas antes de soltar la pieza.",
                    "No mirar nunca el tablero durante el turno rival."
                ),
                correctOptionIndex = 1,
                explanationEs = "Un chequeo breve de seguridad evita la mayoría de los blunders incluso en apuro de tiempo."
            )
        )
    )

    val allLessons: List<AcademyLesson> by lazy { modules.flatMap { it.lessons } }

    fun moduleById(id: String): AcademyModule? = modules.firstOrNull { it.id == id }

    fun lessonById(id: String): AcademyLesson? = allLessons.firstOrNull { it.id == id }

    /**
     * Conecta la Academia con `CoachProgressStore` para recomendar el módulo prioritario.
     */
    fun recommendedModuleIdForMotif(topWeaknessMotifName: String?): String {
        if (topWeaknessMotifName.isNullOrBlank()) return modules.first().id
        return modules.firstOrNull { topWeaknessMotifName in it.recommendedForMotifs }?.id
            ?: modules.first().id
    }
}
