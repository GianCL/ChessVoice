# Auditoría de Fuerza Real, Repertorios de Apertura y Arquitectura de 30 Niveles (100–3000)

**Fase:** AUT-CHESSVOICE-12E (`release/reyes-del-ajedrez-1.2-voice-direct`, derivado de `44cd0e5`)  
**Política de licencias:** 100 % código abierto / dominio público / recursos propios. Cero motores, personajes o libros propietarios de Chessmaster ni Chess.com.

---

## 1. Diagnóstico Real de la Fuerza Percibida (Sección 2)

El análisis extremo a extremo desde la interfaz (`ChessVoiceController.triggerEngineMove` → `EngineBackedPersonalitySelector` → `HybridAndroidEngineGateway` → `RodentAndroidEngineGateway` / `StockfishAndroidEngineGateway` → `ThermalAndBatteryPolicy`) y las mediciones directas sobre los binarios reales (`stockfish19.exe` + `nn-1a298aa575a0.nnue` y `rodent.exe`) demostraron **4 causas raíz concretas**:

1. **Colapso de NPS en Rodent IV 0.33 por `UCI_LimitStrength = true` + `movetime` (BUG CRÍTICO):**
   - Rodent IV implementa `UCI_Elo` mediante llamadas `Sleep()` para estrangular nodos por segundo (`~35 NPS` en 1050, `~200 NPS` en 1440, `~680 NPS` en 1740).
   - Al combinarlo con `movetime` (`650 ms` en ≤1650 y `1500 ms` en 1800–2300) y `MultiPV = 3`, Rodent agotaba el tiempo **antes de alcanzar su presupuesto de nodos**:
     - `Equilibrado (1450)`: **profundidad media `1,0`**, **`14` nodos** (`656 ms`).
     - `Atacante (1550)` (rival por defecto de la app): **profundidad media `1,0`**, **`129` nodos** (`656 ms`, solo ~43 nodos por línea PV).
     - `Táctico (1800)`: **profundidad media `2,4`**, **`791` nodos** (`1.500 ms`).
     - `Avanzado (2100)`: **profundidad media `4,1`**, **`3.537` nodos** (`1.498 ms`).
     - `Ada Bernal (2300)`: **profundidad media `6,1`**, **`13.527` nodos** (`1.498 ms`).
2. **Sobre-restricción y jitter de Stockfish 19 en `Bruno Pazos (2500)` y `Valeria Paz / Maestro (2700)`:**
   - La NNUE `nn-1a298aa575a0.nnue` (`109 MiB` en memoria, arquitectura `(86896, 1024, 32, 32, 1)`) **sí carga correctamente** y no existía respaldo inesperado a Kotlin.
   - Sin embargo, activar `UCI_LimitStrength = true` (`UCI_Elo = 2540 / 2720`) + `MultiPV = 3` + `110k–150k` nodos dividía el árbol en 4 líneas internas de `Skill::pick_best` e inyectaba ruido aleatorio, provocando errores graves (`ACPL = 40,2` y 2 errores `>= 200 cp` en Bruno 2500, incluyendo subcoronación `e7e8r`; `ACPL = 22,4` y jugadas pasivas como `Kh1` en Valeria 2700).
3. **Anulación silenciosa de `MultiPV = 1` en `PersonalityContract.kt`:**
   - `val minMultiPv = if (engineId == HUMANIZED_BEGINNER_ID) 1 else 2` forzaba silenciosamente `MultiPV = 2` incluso en perfiles configurados con `multiPvBreadth = 1`, dividiendo a la mitad la eficiencia de búsqueda.
4. **Ruido elevado en Capa 2 (`950 Elo`, Kotlin):**
   - `Tomás Lago` y `Elisa Robles` usaban `depth = 2`, `QuiesceMaxPly = 1` y `humanNoiseCp = 148–152`, lo que producía pérdidas de pieza demasiado bruscas frente a un jugador aficionado.

### Correcciones aplicadas (verificadas con pruebas antes/después)
- **Rodent IV (`1450–2300`):** desactivado `UCI_LimitStrength` (`uciEloLimit = null`), eliminando el estrangulamiento `Sleep()`, y controlado determinísticamente por presupuesto de nodos (`8k → 280k`), `SearchSkill (4 → 10)`, `MultiPV (1–2)` y los pesos nativos de personalidad (`OwnAttack`, `OppAttack`, `OwnMobility`, `PawnStructure`, `KeepQueen`, `PassedPawns`, `Outposts`, `Contempt`).
- **Stockfish 19 (`2500–2700`):** `UCI_LimitStrength = false`, `Skill Level = 20`, `Bruno (2500)` con `MultiPV = 2` + `140k` nodos (`maxStyleEvalDropCp = 16`, 0 errores) y `Valeria / Maestro (2700)` con `MultiPV = 1` + `450k` nodos (`maxStyleEvalDropCp = 0`, `ACPL = 1,1`, 5/5 tácticas M2).
- **`PersonalityContract.kt`:** `multiPv` respeta `1..8` sin forzar mínimo `2`.
- **`ThermalAndBatteryPolicy.kt`:** eliminado el tope artificial `isRodentLowNps (650 ms)` y elevada la red de seguridad térmica a `2.400 ms` cuando `nodesLimit >= 250.000` (en condiciones térmicas normales).

---

## 2. Auditoría de `repertoires_v1.db` y Fuentes Abiertas (Sección 3)

| Métrica | Resultado verificado en `repertoires_v1.db` |
|---|---|
| **Líneas ponderadas totales** | **`184 / 184`** (**100 % legales**, 0 errores de bando ni jugadas ilegales) |
| **Códigos ECO** | **`184 / 184`** líneas etiquetadas (`73` códigos ECO distintos) |
| **Libros base y cobertura** | 5 libros (`book_attacking`, `book_balanced`, `book_defensive`, `book_positional`, `book_tactical`), `7–12` posiciones únicas por libro y color |
| **Repertorios separados W / B** | 6 perfiles tienen libros distintos para blancas y negras (`avanzado`, `lab08_ada`, `lab08_ines`, `lab08_leo`, `lab08_nora`, `lab08_tomas`); los demás comparten libro con filas independientes `side = 'w'` y `side = 'b'` |
| **Preferencias individuales (`preference`)** | `24` sobreescrituras de peso por perfil (`atacante f2f4=75`, `lab08_elisa c1f4=95`, `lab08_bruno c2c4=90`, `avanzado f1b5=90`, etc.) |
| **Transposiciones (`cv-repetition-v1`)** | **Funcionales**: `1.d4 Cf6 2.c4 e6` y `1.c4 e6 2.d4 Cf6` generan la misma clave `rnbqkb1r/pppp1ppp/4pn2/8/2PP4/8/PP2PPPP/RNBQKBNR w 15 -1` y devuelven las 3 continuaciones (`g2g3` E00, `g1f3` E10, `b1c3` E20) |
| **Perfiles infantiles (`child_300/400/500`)** | No tienen fila en `assignment` de SQLite; usan limpiamente el respaldo integrado `book_child_basic` (2–4 medias jugadas) |
| **Salida de teoría** | Cuando el rival sale del libro o supera `maxOpeningBookPlies`, `trySelectOpeningBookMove` devuelve `null` y pasa el historial UCI completo (`position startpos moves ...`) al motor de la personalidad. Antes, al salir en jugada 3–4 contra Rodent IV, el colapso de profundidad 1 hacía parecer débil la salida de apertura; tras el arreglo, el motor continúa calculando con profundidad `5–18+` de inmediato. |

### Fuentes abiertas recomendadas para futura ampliación de repertorios (sin Chessmaster)
1. **`lichess-org/chess-openings` (Licencia CC0 1.0 Dominio Público):** ~3.600 líneas ECO verificadas en formato TSV (`a.tsv`–`e.tsv`) con nombre en español/inglés, ECO y secuencia PGN/UCI. Ideal para ampliar `repertoires_v2.db` hasta 8–12 jugadas sin aumentar el APK más de `~1–2 MB`.
2. **Base abierta Lichess Elite / Master Games (`database.lichess.org`, CC0):** permite ponderar variantes reales por estilo y banda Elo (aperturas abiertas para 800–1500, líneas principales teóricas para 1800–3000) usando nuestro importador `OpeningPackPayload`.
3. **Libros Polyglot `.bin` de licencia abierta verificada** (p. ej. compilados desde partidas CC0 con `polyglot make-book`) convertibles a la tabla `line` SQLite de Reyes del Ajedrez.

---

## 3. Propuesta Definitiva: Arquitectura para 30 Niveles (100 a 3000, de 100 en 100) (Sección 5)

> Diseño listo para futura implementación (sin integrar todavía modelos pesados ni reemplazar las 19 personalidades actuales). Objetivo: progresión humana suave, estilos diferenciables en cada banda y compatibilidad **low-end first** (Samsung Galaxy A12 3 GB RAM + Redmi Note 10 Pro, APK `< 250 MB` base y paquetes opcionales descargables).

| Banda Elo (orientativa) | Niveles (30 total) | Motor principal recomendado | Control de fuerza determinista | Libro de aperturas | Naturalidad y hardware |
|---|---|---|---|---|---|
| **100 – 400** | 4 niveles (`100, 200, 300, 400`) | **Kotlin `HumanizedBeginnerEngine`** (sin quiescence) | `TempCp` (`340 → 165`), `CaptureOversightPct` (`65 % → 32 %`), `RecaptureCheckPct` (`5 % → 36 %`), detección gradual de mate en 1 | `0–3` medias jugadas (centro básico) | `< 5 ms`, `0 MB` RAM extra, errores humanos naturales (sin jugadas aleatorias puras) |
| **500 – 800** | 4 niveles (`500, 600, 700, 800`) | **Kotlin `HumanizedBeginnerEngine` (500–600)** → **Kotlin `LocalAlphaBetaEngine` (700–800)** | 500–600: `TempCp 125 → 75`, `CaptureOversight 22 % → 10 %`; 700–800: `depth 2`, `QuiesceMaxPly 1`, `humanNoiseCp 120 → 95` | `3–5` medias jugadas | `< 20 ms`, ideal para niños y principiantes; evita que el jugador principiante se enfrente a un muro táctico |
| **900 – 1300** | 5 niveles (`900, 1000, 1100, 1200, 1300`) | **Kotlin `LocalAlphaBetaEngine` (900–1100)** + **Rodent IV ligero (1200–1300)** *(y candidato ideal para paquete opcional **Maia-2 / Maia-3 cuantizado INT8** en 1100–1900 cuando se valide su historial ONNX)* | 900–1100: `depth 3`, `QuiesceMaxPly 2`, `humanNoiseCp 85 → 45`; 1200–1300: Rodent `UCI_LimitStrength=false`, `SearchSkill 2–3`, `nodes 2.500–5.000`, `humanNoiseCp 35 → 22` | `6–8` medias jugadas (aperturas clásicas) | `10–30 ms`, sin `Sleep()` stalls, estilos visibles desde 900 |
| **1400 – 2000** | 7 niveles (`1400, 1500, 1600, 1700, 1800, 1900, 2000`) | **Rodent IV 0.33 (GPLv3, `Threads=1`)** *(con opción futura de híbrido **Maia-2** para errores posicionales humanos en 1400–1800)* | **`UCI_LimitStrength=false`**; escalado progresivo de `nodes` (`7k → 110k`) + `SearchSkill` (`4 → 10`) + `MultiPV 1–2` + pesos nativos de estilo (`OwnAttack`, `OppAttack`, `PawnStructure`, `KeepQueen`, `PassedPawns`) | `8–12` medias jugadas (repertorios W/B por estilo) | `15–100 ms`, `~16 MB` RAM, máxima diferenciación de personalidades y 0 bloqueos térmicos |
| **2100 – 2400** | 4 niveles (`2100, 2200, 2300, 2400`) | **Rodent IV 0.33 (2100–2300)** → **Stockfish 19 NNUE (2400)** | 2100–2300: Rodent `SearchSkill=10`, `nodes 130k → 300k`; 2400: Stockfish 19 `Skill=20`, `MultiPV=2`, `nodes 80k`, `maxStyleEvalDropCp=22` | `12–14` medias jugadas (líneas teóricas ECO) | `90–250 ms`, transición limpia sin caídas tácticas |
| **2500 – 3000** | 6 niveles (`2500, 2600, 2700, 2800, 2900, 3000`) | **Stockfish 19 NNUE (`Threads=1`, `UCI_LimitStrength=false`, `Skill Level=20`)** | Escalado determinista por nodos con `MultiPV=1` (o `2` en 2500): `140k` (2500) → `260k` (2600) → `450k` (2700) → `750k` (2800) → `1.2M` (2900) → `2.0M / movetime 2500 ms` (3000) | `14–18` medias jugadas (teoría de élite CC0) | `250–2.400 ms` respetando `ThermalAndBatteryPolicy`; `0` subcoronaciones absurdas ni blunders artificiales |

### Regla de calibración futura para los 30 niveles
- Cada nivel nuevo se validará mediante torneos reproducibles en PC (≥ 100 partidas contra niveles adyacentes `N-100` y `N+100` + anclas de referencia con aperturas balanceadas y colores alternados), exigiendo separación estadística clara (`winrate` entre `58 %` y `72 %` frente al nivel inmediatamente inferior) y **sin etiquetar nunca estimaciones internas como Elo FIDE oficial**.
