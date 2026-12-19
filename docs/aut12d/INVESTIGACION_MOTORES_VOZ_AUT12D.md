# AUT-CHESSVOICE-12D — Investigación Comparativa de Motores ASR Offline y Metodología A/B (Español Peruano)

**Fecha:** 19/12/2026  
**Rama aislada:** `release/reyes-del-ajedrez-1.2-voice-smart` (`E:\Proyectos\ChessVoice-AUT12D`, base `73fcdfb`)

---

## 1. Comparativa verificada de motores ASR offline en español para Android (Android 8+, 3 GB RAM low-end first)

| Motor ASR | Checkpoint / Artefacto oficial | Licencia verificada | Tamaño estimado en APK / descarga | Compatibilidad Android (ARM64 / ARMv7 / 16 KiB) | RAM aprox. | Latencia tras hablar | Gramática cerrada ajedrez / N-best | Aptitud gama baja (Galaxy A12 3 GB) | Decisión AUT-12D |
|---|---|---|---|---|---:|---:|---|---|---|
| **Vosk (`small-es-0.42`) optimizado** | `vosk-model-small-es-0.42` (`alphacep/vosk-android`) | **Apache 2.0** | **57.5 MiB** *(ya incluido: +0 MB en APK)* | **ARM64 (16 KiB OK) + ARMv7 + x86_64** | **~70–105 MB** | **~125–155 ms** *(streaming real + FST compacto)* | **Sí** — FST cerrado exacto (`setGrammar`) + N-best (`5`) + `[unk]` | **Excelente** *(bajo CPU, 1 hilo, carga bajo demanda)* | **Motor activo principal** perfeccionado con gramática natural sin «a», VAD con histéresis, confirmación Reina y reordenamiento N-best |
| **Moonshine Tiny Streaming ES** | `moonshine-ai/moonshine-streaming-tiny-es` (~27M params, tokenizer `es12k`, multi-grafo ONNX: `frontend`, `encoder`, `adapter`, `cross_kv`, `decoder_kv`) | **MIT** *(streaming models & toolkit `moonshine-voice`; los modelos legacy no-streaming `moonshine-es` usan Community License <\$1M)* | **~26–45 MB** (QInt8 ONNX) + **~11–18 MB** runtime (`libmoonshine.so` / `onnxruntime-android`) = **~40–65 MB adicionales** | **ARM64 (requiere ORT >= 1.20 / compilación 16 KiB)**; soporte **ARMv7 limitado/manual** | ~140–240 MB | **~150–300 ms** *(ventana deslizante 50 Hz, chunks de 640 muestras)* | **No** soporta FST cerrado nativo (decodificación abierta; requeriría post-procesado + sesgo léxico externo) | **Media** *(viabilidad real en 3 GB solo con QInt8, carga bajo demanda y nunca simultáneo con Stockfish)* | **Candidato neuronal #1 para prueba A/B aislada** si tras AUT-12D con confirmación + calibración inteligente el micrófono físico en español peruano quedara < 98 %. **No se descarga ni empaqueta sin autorización.** |
| **Moonshine Small Streaming ES** | `moonshine-ai/moonshine-streaming-small-es` (~123M params) | **MIT** | **~110–140 MB** (QInt8) + runtime (~15 MB) | ARM64 (16 KiB con ORT moderno); **no recomendado para ARMv7 32-bit** | ~320–500 MB | **~250–500 ms** en CPU gama media | **No** (decodificación abierta) | **Baja** *(presión de RAM crítica en 3 GB y mayor calentamiento CPU)* | **Descartado para APK base**; solo viable como paquete descargable opcional para gama alta (6–8+ GB) |
| **Sherpa-ONNX (Zipformer Streaming ES INT8)** | `k2-fsa/sherpa-onnx` + checkpoints comunitarios Zipformer/Paraformer ES | **Apache 2.0** (runtime); verificar licencia individual de cada checkpoint ES | **~70–150 MB** (INT8) + AAR (~15 MB) | ARM64 (16 KiB en releases recientes) + ARMv7 | ~150–300 MB | ~120–250 ms | Hotwords Aho-Corasick (`modified_beam_search`), no FST estricto | Media-Baja (peso elevado) | **Candidato #2** (descartado frente a Moonshine Tiny Streaming ES por tamaño/complejidad) |
| **Android On-Device `SpeechRecognizer`** | `createOnDeviceSpeechRecognizer()` (API 31+) | Propietario Google/OEM | **0 MB** en APK *(requiere paquete offline instalado por el usuario)* | Android 12+ para API estricta offline; Android 8–11 depende del OEM | Sistema | ~250–650 ms | **No** (falla en letras aisladas como *«hache tres»*, *«be tres»*, *«e cuatro»*) | Buena si existe paquete local | **Solo respaldo secundario** cuando Vosk no esté disponible |

---

## 2. Evaluación de un reconocedor especializado para vocabulario limitado de ajedrez

El vocabulario efectivo del ajedrez hablado en español tiene menos de **85 palabras raíz** (8 columnas + variantes fonéticas, 8 filas, 6 piezas, acciones de captura/coronación/enroque, `sí`/`no`/corrección y ~15 comandos).

- **Por qué un FST restringido optimizado (Vosk) sigue siendo la base más eficiente antes de añadir redes pesadas:**
  - En vocabulario cerrado pequeño, la precisión depende principalmente de (a) **no perder el inicio ni el final de palabras cortas** (pre-roll `288 ms` + VAD con histéresis + calibración rápida de piso de ruido), (b) **construir un FST natural** que contenga tanto bigramas frecuentes sin «a» (*«caballo efe tres»*, *«alfil be cinco»*, *«dama hache cinco»*, *«torre e uno»*, *«rey efe dos»*, *«no hache tres»*) como las 64 casillas individuales sin sesgar falsamente *«ace»* sobre *«ce»*, y (c) **reordenar N-best con el perfil de confusiones del usuario** + **confirmación natural de Reina**.
- **Cuándo justificar un modelo neuronal opcional (Moonshine Tiny Streaming ES QInt8):**
  - Si tras probar AUT-12D en el teléfono físico con voz humana en español peruano la tasa al primer intento en jugadas cortas de 2 sílabas (*«be tres»*, *«de cuatro»*, *«hache tres»*) siguiera por debajo del **98 %** incluso después de calibración, **Moonshine Tiny Streaming ES (`~27M` QInt8, MIT, ~40–65 MB con ORT)** es el candidato exacto para una evaluación A/B aislada (previa autorización explícita antes de descargar pesos).

---

## 3. Metodología A/B reproducible (español peruano real)

Para comparar **Vosk optimizado (AUT-12D)** frente a **Moonshine Tiny Streaming ES QInt8** en igualdad de condiciones cuando se autorice:

1. **Corpus físico real (grabaciones en habitación tranquila y ruido moderado, 16 kHz mono PCM16, voz peruana real):**
   - **Bloque A — Entrenamiento/personalización (20 frases):** las 8 columnas (`a–h`), las 8 filas (`1–8`), piezas y confusiones críticas (`h3/c3`, `b3/d3`, `f3/e3/d3`, `g3/e3`).
   - **Bloque B — Evaluación *held-out* estrictamente separada (50 frases nunca usadas para calibrar):**
     - 16 jugadas naturales sin «a» (*«e cuatro»*, *«de cuatro»*, *«caballo efe tres»*, *«caballo ce seis»*, *«alfil be cinco»*, *«dama hache cinco»*, *«torre e uno»*, *«rey efe dos»*, *«hache tres»*, *«hache cuatro»*, etc.).
     - 8 capturas, promociones y enroques (*«alfil por ce cuatro»*, *«enroque corto»*, *«enroque largo»*, *«e ocho dama»*).
     - 6 jugadas ilegales explícitas (medir **0 % sustituciones silenciosas**).
     - 10 respuestas de confirmación y corrección (*«sí»*, *«correcto»*, *«confirmo»*, *«no»*, *«no, hache tres»*, *«corrige»*, *«cancela»*, *«repite»*).
     - 6 comandos de control (*«retrocede»*, *«adelanta»*, *«pausa»*, *«continúa»*, *«en qué jugada estamos»*, *«nueva partida»*).
     - 4 frases de ruido fuera de dominio (medir **0 % falsas activaciones**).
2. **Métricas obligatorias por motor (idénticos WAVs, misma CPU Android):**
   - Exactitud al 1.er intento (sin contar confirmaciones), tasa segura con confirmación, errores de casilla por columna (`a–h`), confusiones entre piezas, precisión en `sí`/`no`, latencia p50/p95 tras fin de voz (`ms`), pico de RAM (`PSS` y `Native Heap`), uso medio de CPU (`%`), temperatura/headroom térmico y tamaño total en disco.

---

## 4. Diagnóstico limitado de fuerza de oponentes (Sección 16 — Solo auditoría)

Revisión de `BuiltInPersonalities.kt`, `EngineBackedPersonalitySelector.kt`, `HybridAndroidEngineGateway.kt` y `ThermalAndBatteryPolicy.kt` **sin modificar perfiles ni lanzar torneos**:

1. **Doble/triple limitación apilada en Capa 3 (`Rodent IV`, niveles 1450–1600 Elo):**
   - `EQUILIBRADO` (*Sofía Ríos*, `1450` nominal) combina simultáneamente `uciEloLimit = 1050` + `searchNodesBudget = 3,500` + `SearchSkill = 2`.
   - `LEO_RIVAS` (`1550`), `ATACANTE` (`1550`), `INES_MONTES` (`1600`) y `DEFENSIVO` (`1600`) combinan `uciEloLimit = 1320..1520` + `searchNodesBudget = 6,000..9,000` + `SearchSkill = 5..7` + tope `isRodentLowNps <= 550..650 ms` en `ThermalAndBatteryPolicy`. Como Rodent IV implementa `UCI_LimitStrength` mediante pausas `Sleep(10ms)` para bajar NPS, el tope de tiempo puede cortar la búsqueda incluso antes de agotar el presupuesto de nodos, haciendo que algunos perfiles de club jueguen más débil de su Elo nominal.
2. **Capa 2 (`TOMAS_LAGO` / `ELISA_ROBLES`, `950` Elo):** usan `LocalAlphaBetaEngine` (Kotlin) a `depth = 2`, `QuiesceMaxPly = 1` y ruido `humanNoiseCp = 148..152`, lo cual produce caídas tácticas más frecuentes que un `950` típico en posiciones abiertas.
3. **Respaldo Kotlin inesperado:** si `libstockfish.so` o `librodent.so` sufren un timeout de watchdog en dispositivos lentos (o fallo temporal de lectura), `evaluatePosition` cae a `LocalAlphaBetaEngine` (identificado en `engineByPly`, pero con fuerza mucho menor que el rival nominal).
4. **Acción en AUT-12D:** **ningún perfil fue modificado**; estas causas quedan registradas para la fase independiente de calibración profesional de 30 niveles.
