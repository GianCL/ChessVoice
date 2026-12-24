# Hoja de Ruta — Catálogo de 100 Personalidades Originales (Reyes del Ajedrez)

> **Principio de originalidad:** 100% personalidades, retratos, nombres, parámetros UCI y repertorios SQLite originales o de teoría clásica abierta. Cero personajes, libros ni configuraciones propietarias de Chessmaster.

## 1. Arquitectura lista en v1.2

La arquitectura de `:core-personalities` ya soporta paquetes JSON/SQLite validados hasta **500 perfiles** (`PersonalityPackCodec.RECOMMENDED_MAX_ROSTER_SIZE = 500`), con:
- Enrutamiento multimotor por perfil (`rodent-iv-0.33-uci` para estilos diferenciados de 450 a 2550; `stockfish-nnue-uci` para perfiles Élite >= 2600).
- Repertorios SQLite separados por color (`w`/`b`), ponderados, conscientes de transposiciones (`cv-repetition-v1`) y con profundidad individual (`maxOpeningBookPlies`).
- Solución `< 800 Elo` verificada (Rodent `UCI_Elo = 800`, `SearchSkill = 0`, `depthLimit = 1..2` + muestreo Softmax controlado con estilo preservado).

## 2. Distribución objetivo de las 100 personalidades originales

| Categoría | Cantidad | Banda orientativa | Motor base | Enfoque de entrenamiento |
|---|---:|---|---|---|
| **Iniciación y Escuela** | 16 | 450 – 1000 | Rodent IV (+ ruido < 800) | Desarrollo, evitar colgar piezas, mates básicos, capturas simples |
| **Club y Aficionados** | 28 | 1050 – 1650 | Rodent IV 0.33 | Ataque, defensa, simplificación, contragolpe, estructuras típicas |
| **Torneo y Avanzados** | 26 | 1700 – 2150 | Rodent IV 0.33 | Táctica aguda, estrategia posicional, gambitos, finales técnicos |
| **Maestros de Club** | 18 | 2200 – 2550 | Rodent IV 0.33 | Posiciones cerradas, finales puros, profilaxis profunda, cálculo |
| **Dinosaurios de Élite** | 12 | 2400 – 3100 | Rodent IV (2400–2550) y Stockfish 19 NNUE (2600–3100) | Rivales temáticos icónicos originales de máxima exigencia y estilos extremos (p. ej. *Rex Táctico*, *Raptor de Gambitos*, *Anquilosaurio Defensivo*, *Triceratops Posicional*, *Spinosaurus Finalista*, *Alosaurio Contragolpeador*, *Estegosaurio Cerrado*, *Giganotosaurio Élite*, etc., con retratos originales propios) |
| **Total** | **100** | **450 – 3100** | Híbrido offline | Progresión continua y variedad real incluso al mismo Elo |

## 3. Regla de calibración obligatoria antes de publicar cada bloque

1. Ningún perfil pasa a `isEloCalibrated = true` hasta completar el torneo reproducible `scripts/run_extended_calibration_100g.py` con **`>= 100` partidas/perfil**, colores alternados, aperturas variadas y **`200–300 ms/jugada`** en PC.
2. El perfil `maestro` (y futuros *Dinosaurios de Élite* sobre Stockfish 19) se evalúa en un bloque separado contra anclas Stockfish `UCI_Elo` (2000, 2300, 2600, 2850).
3. Todos los Elo mostrados en la aplicación siguen etiquetados como **estimaciones orientativas** (no títulos ni Elo FIDE oficial).
