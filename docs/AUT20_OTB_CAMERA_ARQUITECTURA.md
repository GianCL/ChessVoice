# AUT-20-OTB — Arquitectura de escáner de tablero físico por cámara

**Fecha:** 2026-12-24 · **Estado:** Fundación arquitectónica (sin dependencias `.so`/`.onnx` pesadas en esta fase)

Tras retirar el escáner de pantalla (`MediaProjection`, `AUT-12J`), el esfuerzo de visión por computadora se concentra exclusivamente en el **tablero físico real (OTB)** usando la cámara del teléfono o tablet, con **narración por voz de Reina** y **validación obligatoria por el motor de reglas (`:core-chess`)**.

---

## 1. Comparativa de referencias y enfoques

| Referencia / enfoque | Qué aporta | Limitaciones / motivos | Uso en Reyes del Ajedrez |
|---|---|---|---|
| **Chessify / Chessvision.ai** | Excelente UX de escaneo rápido de diagramas/tableros y corrección manual antes de analizar | En gran parte propietario / basado en la nube; no está pensado para seguimiento continuo offline de manos y jugadas OTB | Referencia de UX (guía visual de esquinas y confirmación rápida) |
| **ChessGaze** | Enfoque académico orientado a seguimiento OTB mediante homografía y detección de estados de casillas | Sensible a cambios bruscos de iluminación y geometría de piezas no estándar | Referencia para separación *calibración de esquinas → muestreo por casilla* |
| **ChessZCam** | Seguimiento con cámara elevada/angulada sobre tablero real | Exige buen soporte físico/trípode y pausas claras ante oclusión de mano | Referencia para **pausa automática por oclusión** y estabilidad temporal |
| **YOLO + Homografía local** *(pipeline objetivo offline)* | Detección robusta de 4 esquinas/piezas bajo ángulos moderados, integrable con modelos INT8 ligeros (LiteRT / ONNX) | Requiere dataset propio etiquetado y verificación estricta `16 KiB` (`arm64-v8a`) en cualquier runtime nativo | **Arquitectura objetivo** para la fase de visión neuronal |

---

## 2. Pipeline en memoria (sin guardar fotos por defecto)

```text
[CameraX ImageAnalysis (YUV_420_888, KEEP_ONLY_LATEST, memoria)]
        ↓
[1. Guía / detección de 4 esquinas → BoardQuad + homografía/proyección 8×8]
        ↓
[2. Detector de estabilidad y oclusión]
   - Si hay mano sobre el tablero → PAUSED_OCCLUSION
   - Si confianza < umbral → PAUSED_LOW_CONFIDENCE
   - Si el cambio no se sostiene ≥ stabilizationMs → seguir esperando
        ↓
[3. Interfaz OtbMoveValidator (:core-chess)]
   - Comprueba si la transición coincide con una jugada legal inequívoca
   - Si es ambigua o ilegal → NO narrar, solicitar confirmación/revisión
        ↓
[4. Narración de Reina (Supertonic 3 / TTS) + registro de la partida]
```

- **Privacidad estricta:** `persistFramesToDisk = false` por defecto. Cada fotograma de `CameraX` se procesa en memoria y se libera con `imageProxy.close()`. No se suben fotos ni se almacenan imágenes en galería.

---

## 2B. Optimización térmica, ciclo de vida y telemetría (`AUT-20-OPT`)

- **Resolución reducida de trabajo:** `OtbSamplingConfig.computeWorkingSize()` escala a un máximo de `320×240` en memoria antes de muestrear luminancia o proyectar casillas.
- **Muestreo adaptativo:** `750 ms` en reposo, `220 ms` cuando hay un cambio en estabilización y `1500 ms` ante temperatura `ELEVATED` o batería baja.
- **Puerta rápida de luminancia y reutilización de `BoardQuad`:** omite la reevaluación completa si `|Δluma| < 6.0` y reutiliza el último `BoardQuad` válido cuando el desplazamiento máximo de esquinas es `<= 8 px`.
- **Freno térmico y de ciclo de vida:** pausa inmediatamente en `PAUSED_LIFECYCLE` (pantalla apagada / salida de vista), `PAUSED_THERMAL` (`CRITICAL`), `PAUSED_OCCLUSION` (mano) o `PAUSED_LOW_CONFIDENCE`.
- **Liberación garantizada y cola corta de voz:** `withTransientFrameBuffer` cierra cada buffer en `finally`, `onCloseCameraSession()` limpia cachés al salir y `narrationCooldownMs = 1200 ms` evita bucles de narración en Reina.
- **Telemetría en memoria (`OtbTelemetrySnapshot`):** expone `framesEvaluated`, `framesSkippedIdle`, `framesSkippedMotionGate`, `framesSkippedThermal`, `framesSkippedLifecycle`, `quadReuses`, `lastPauseReason`, `boardQuadCached` y `activeSamplingIntervalMs` sin escribir imágenes a disco.

---

## 3. Límites físicos reales (honestidad técnica)

1. **Ángulo de cámara:** por debajo de ~30° de elevación, las piezas altas (Rey, Dama, Alfil) tapan las casillas traseras y disparan errores de identidad. Se recomienda soporte lateral/cenital moderado (**45°–85°**).
2. **Oclusión por la mano:** mientras una mano cruza o ajusta una pieza, la visión debe **pausarse (`PAUSED_OCCLUSION`)** y esperar a que el tablero quede despejado y estable.
3. **Reflejos y sombras:** tableros plastificados o luz directa fuerte provocan falsos positivos en casillas vacías; la validación por `:core-chess` evita anunciar jugadas imposibles.
4. **Diversidad de juegos físicos:** piezas de torneo (Staunton) con buen contraste ofrecen mayor precisión que juegos decorativos o monocromáticos.
5. **Validación previa a narrar:** Reina **nunca** debe anunciar una jugada detectada visualmente sin pasar primero por `OtbMoveValidator`.

---

## 4. Bitácora estructurada de QA de campo (`AUT-20-QA-CAMPO` / cierre `QA-06` con APK #29)

**Datos reales de prueba física (`M2101K6G`, Android 13 / MIUI V140, `2026-12-24`):**
- Dispositivo / ROM / ángulo: **Redmi Note 10 Pro (`M2101K6G`) · Android 13 / MIUI V140 · ~70°–85° sobre tablero verde/crema en mantel rojo**
- Reporte real copiado del HUD (APK #29, `8969541`):
  `status=OBSERVING | calib=AUTO_LOCKED | locks=2 | resets=1 | clf=HEURISTIC | sqConf=0.70 | hiConfSq=0 | reject=- | eval=122 | quadReuses=119 | motionSkip=0 | thermalSkip=0 | idleSkip=2 | lifeSkip=0 | intervalMs=220 | voice=SILENCIO | voiceThrottled=0 | lastMove=— | autoCommit=0 | autoPend=0 | autoLowConf=0 | pgnMoves=0 | broadcast=OFF | pushes=0 | disk=false | lastPause=-`
- Conclusiones clave: **`locks=2 / resets=1`** (sin el antiguo ciclado `L:47 / R:46`), **`quadReuses=119/122` (`97.5%`)**, **`clf=HEURISTIC` (`sqConf=0.70`, `hiConfSq=0`)** conservador sin falsos positivos, **`disk=false`**, **`thermalSkip=0`**, y **`AndroidRuntime:E = 0`**.

| ID | Severidad | Hallazgo / reproducción | Causa probable | Estado |
|---|---|---|---|---|
| QA-01 | **Alta** | Arrastrar las 4 esquinas movía la guía visual pero el analizador seguía leyendo las esquinas iniciales | `setAnalyzer` capturaba `normCorners` por valor en lugar de referencia actualizada | **Resuelto** (`AtomicReference<List<Point2D>>`) |
| QA-02 | **Alta** | Volver de `PAUSED_LIFECYCLE` (pantalla bloqueada / app minimizada) dejaba la vista previa congelada | `ON_PAUSE`/`ON_STOP` ejecutaban `unbindAll()`, pero `ON_RESUME` no re-vinculaba `CameraX` | **Resuelto** (`bindCameraSession()` al reanudar desde `PAUSED_LIFECYCLE`) |
| QA-03 | **Media** | `latestResult` se mutaba desde `analysisExecutor` (hilo secundario) | Escritura directa a `mutableStateOf` fuera del hilo principal | **Resuelto** (`mainExecutor.execute { ... }`) |
| QA-04 | **Media** | Cuarto oscuro marcaba falso `PAUSED_OCCLUSION` en vez de `PAUSED_LOW_CONFIDENCE` | `abs(meanLuma) < 18f` no distinguía oscuridad estable de caída brusca por mano | **Resuelto** (`OtbLightingHeuristics`) |
| QA-05 | **Baja** | Radio táctil fijo `72f px` difícil de arrastrar en pantallas de alta densidad | Falta conversión `dp → px` | **Resuelto** (`36.dp.toPx()`) |
| QA-06 | **Info** | Validación física real en `M2101K6G` (APK #29, `8969541`): `AUTO_LOCKED`, `locks=2 / resets=1`, `quadReuses=119/122`, `sqConf=0.70`, `AndroidRuntime:E=0` | Cierre de QA de campo + smoke test ADB Wi-Fi | **Cerrado (APK #29)** |

**Backlog no bloqueante (próximo ciclo):**
1. Serializar `CameraDeviceImpl.close()` y re-bind de `CameraX` para eliminar contención transitoria (`224–310 ms`) observada en `logcat` al re-entrar rápido con `am start`.
2. Revisión visual directa de **Preferencias / Ajustes** en dispositivo físico (el toque automatizado de smoke test permaneció en **Más**).
3. Entrenar/integrar el modelo real de 13 estados (`.tflite`/`.onnx` 16 KiB) en `OtbPieceModelRunner` siguiendo §9.

---

## 5. Flujo **Tablero físico (Beta)** y Lichess Broadcast (`AUT-20-BROADCAST-LAB`)

- **Acceso:** **Más → Tablero físico (Beta)** (aislado tras `BuildConfig.ENABLE_OTB_CAMERA_LAB`, compila limpio con `-PenableOtbCameraLab=false`).
- **3 interruptores (apagados por defecto hasta calibrar esquinas):**
  1. **Voz (Reina):** narra jugadas confirmadas respetando `narrationCooldownMs = 1200 ms` (`OtbVoiceCooldownGate`).
  2. **Grabar PGN:** `OtbPgnRecorder` en memoria respaldado por `:core-chess` (`persistFramesToDisk = false`, cero fotos en disco).
  3. **Transmitir a Lichess:** `OtbLichessBroadcaster` con modo **`DRY_RUN`** por defecto (no requiere token ni realiza llamadas de red), cola corta (`maxQueueSize = 4`), throttle (`minPushIntervalMs = 2000 ms`) y reintentos acotados (`maxRetries = 2`).
- **Seguridad de credenciales:** en modo opcional `LIVE`, el `ID de ronda` y el `Token API` viven únicamente en memoria, enmascarados con `PasswordVisualTransformation`, se limpian con `clearSecrets()` al salir (`onDispose`) y nunca se guardan en disco ni aparecen en logs o telemetría.
- **Controles rápidos:** **Confirmar**, **Deshacer**, **Copiar PGN**, **Reiniciar** y **Simular jugada (Lab)** (exclusivo tras `ENABLE_OTB_CAMERA_LAB`) para validar de extremo a extremo `OtbMoveValidator → Voz Reina → PGN → Lichess DRY_RUN → Deshacer`.

---

## 6. Detección automática de tablero y sincronización tablero↔voz (`AUT-20-AUTO-BOARD-LAB`)

- **`OtbAutoBoardDetector` (en memoria, plano Y reducido `64×48`):**
  - Exige `requiredStableFrames = 4` consistentes para pasar de `SEARCHING` a **`AUTO_LOCKED`** (suavizado para evitar vibración).
  - Si la deriva supera `lockedDriftResetThresholdNorm` (`0.065`) en 2 frames seguidos o hay oclusión prolongada (`4` frames), vuelve a `SEARCHING` (`autoBoardResets++`) **sin borrar el PGN en curso**.
  - Arrastrar cualquier esquina cambia inmediatamente a **`MANUAL_OVERRIDE`** (respaldo manual). El botón **Esquinas** restablece y re-arma la auto-búsqueda cuando **Auto-tablero** está activo.
- **Movimiento en tablero visible + locución sincronizada:**
  - `OtbCameraScreen` incrusta `ChessBoardView` compacto (`compactPreview = true`, tema y piezas del usuario) actualizado **antes** de exportar el PGN y narrar con Reina.
  - **Confirmar** revalida vía `OtbMoveValidator`, aplica la jugada en memoria, dispara Reina respetando `1200 ms` y encola Lichess Broadcast.
  - **Deshacer** revierte tablero y PGN y ejecuta `broadcaster.cancelPendingPush()` para cancelar cualquier push aún en cola.
  - El HUD muestra `calib`, `locks`, `resets`, **último movimiento aplicado** y **estado de voz (`LISTA` / `COOLDOWN` / `SILENCIO`)** junto con el resto de contadores (`disk=false`).

---

## 7. Orquestador de auto-anotación (`AUT-20-AUTO-COMMIT-LAB`)

- **`OtbAutoMoveCoordinator` + `OtbBoardStateProvider`:**
  - Recibe fotogramas estabilizados tras `PAUSED_OCCLUSION` (`500 ms`) con `BoardQuad` en `AUTO_LOCKED` o `MANUAL_OVERRIDE`.
  - Si la propuesta es inequívoca, pasa `OtbMoveValidator` y tiene confianza `>= 0.85f`: aplica en tablero (`ChessBoardView`) → actualiza `OtbPgnRecorder` → narra con Reina (`1200 ms`) → encola `OtbLichessBroadcaster` (`DRY_RUN` por defecto).
  - Si la confianza es inferior o hay ambigüedad, **no auto-confirma**: deja la jugada pendiente para **Confirmar** o **Deshacer** manualmente.
  - Incluye guarda anti-duplicados por firma/ply y enfriamiento temporal (`resetDuplicateGuard()` en **Deshacer**).
  - El botón **Simular jugada (Lab)** queda aislado dentro de la sección colapsable **Pruebas internas (Lab)** (cerrada por defecto y tras `BuildConfig.ENABLE_OTB_CAMERA_LAB`).
  - Contadores en `OtbTelemetrySnapshot`: `autoMovesCommitted`, `autoMovesPendingManual`, `autoMoveLowConfidenceSkips`.

---

## 8. Clasificador de 13 estados desacoplado (`AUT-20-PIECE-CLASSIFIER-LAB`)

- **`OtbSquareCropper`:** recorta las 64 casillas (`8×8` luma normalizado en memoria, `persistFramesToDisk = false`) respetando el `BoardQuad` estabilizado y la orientación (`flipped`).
- **`OtbPieceClassifier` (13 clases: vacía + 6 blancas + 6 negras):**
  - `StubOtbPieceClassifier` (`STUB`), `HeuristicOtbPieceClassifier` (`HEURISTIC`, sin `.onnx`/`.tflite`) y `OptionalModelOtbPieceClassifier` (`MODEL` condicional si se aporta runner de modelo, con respaldo automático a `HEURISTIC`).
- **`OtbClassifierMoveProvider : OtbBoardStateProvider`:** compara la matriz previa vs. actual, valida todas las transiciones contra `:core-chess` (`legalMoves()`: simple, captura, *en passant* y enroque), descarta cambios ilegales y entrega `OtbMoveCandidateProposal` con confianza/ambigüedad a `OtbAutoMoveCoordinator` (umbral `>= 0.85f`).
- **HUD:** muestra `clf=STUB|HEURISTIC|MODEL` y `sqConf=<0.00>`. `Simular jugada (Lab)` permanece oculto dentro de **Pruebas internas (Lab) ▸**.

---

## 9. Pipeline de dataset local y runner de modelo (`AUT-20-MODEL-RUNNER-PREP`)

- **Runner desacoplado:** `OtbPieceModelRunner` (`loadIfAvailable()`, `predictBatch(crops)`, `close()`) conectado a `OptionalModelOtbPieceClassifier`. Sin archivo de modelo válido (`LocalFileOtbModelRunner`), cae automáticamente a `HEURISTIC` sin romper `-PenableOtbCameraLab=false`.
- **Telemetría de rechazo:** `OtbTelemetrySnapshot` y `toCompactQaReport()` exponen `clf`, `sqConf`, `hiConfSq` (casillas `>= 0.85f`) y `reject` (`LOW_CONF` / `ILLEGAL` / `AMBIGUOUS` / `COOLDOWN`). Si cualquier casilla clave de la jugada baja de `0.85f`, se frena la auto-anotación.

### Estructura recomendada del dataset local *(no subir fotos al repo)*

```text
E:\Datasets\ChessOTB_13States\
├── train\
│   ├── empty\   (casillas vacías: claras/oscuras, sombras y reflejos)
│   ├── wP\  wN\  wB\  wR\  wQ\  wK\
│   └── bP\  bN\  bB\  bR\  bQ\  bK\
├── val\     (mismas 13 carpetas; juegos/iluminación distintos a train)
└── test\    (mismas 13 carpetas; ángulo real 45°–85° en teléfono)
```

### Criterios de exportación (`.tflite` / `.onnx`, 16 KiB)
- **Entrada:** lote de recortes `64×64` (RGB o luminancia normalizada `[0, 1]`).
- **Salida:** vector softmax de `13` clases en el orden exacto de `OtbSquareClass` (`EMPTY, WHITE_PAWN..WHITE_KING, BLACK_PAWN..BLACK_KING`).
- **Cuantización y tamaño:** preferir **INT8** o **FP16** (`<= 3–5 MiB`) para dispositivos de 3 GB de RAM (Galaxy A12) y baja temperatura.
- **Compatibilidad Google Play / Android 15+:** cualquier runtime nativo (`.so` de LiteRT / ONNX Runtime) debe verificarse con `p_align >= 0x4000` (16 KiB `arm64-v8a`) y `zipalign -c -P 16 4`.

---

## 10. Pipeline híbrido (real vs. externo/sintético) y calibración local en memoria (`AUT-20-MULTI-USER-PIPELINE`)

- **Scripts locales fuera de Git (`E:\Datasets\ChessVoice-OTB-13\`):**
  - `import_external_dataset.py`: importa datasets externos o renders 3D a `00_empty..12_bK`, prefijando `session_id` según origen (`real_`, `ext_`, `syn_`). **Bloquea por defecto** el uso de `--source-kind synthetic|external` en el split `test` (reservado exclusivamente a fotos reales no vistas).
  - `generate_manifest.py`: genera `manifest.csv` (`split,session_id,label,path`) compatible con `OtbDatasetManifestValidator.validateCsv` y aborta si detecta fuga de sesiones.
  - `train_13class_pipeline.py`: *transfer learning* (`MobileNetV3-Small`), *domain randomization* suave (brillo, contraste, saturación, rotación `±8°`, recorte `0.85–1.0`, desenfoque leve — **sin** invertir colores ni espejar piezas), balanceo en dos niveles (`empty` vs. piezas ocupadas y clases escasas) y exportación `.onnx` opset 17 / `.tflite` INT8 (`16 KiB`).
- **Garantías en `OtbPieceModelRunner` / `LocalFileOtbModelRunner`:**
  1. **Respaldo automático:** sin archivo de modelo válido o ante error de carga/inferencia, mantiene `HEURISTIC` sin bloquear ni degradar la app.
  2. **Umbral conservador `0.85f`:** `effectiveConf = min(meanInvolvedConf * purity, minKeyConf)` — si cualquier casilla clave baja de `0.85f`, la jugada queda en `PENDING_MANUAL` (`LOW_CONF`).
  3. **Perfil de calibración local en memoria:** referencia de luminancia/contraste, `BoardQuad` estabilizado (`AUTO_LOCKED` / `MANUAL_OVERRIDE`) y conteo `hiConfSq` residen únicamente en RAM (`persistFramesToDisk = false`, cero fotos guardadas en disco).

---

## 11. Auditoría de runtime Android para `chess_13_states.onnx` (`AUT-20-ANDROID-RUNTIME-CANDIDATE`)

- **Bloqueo exacto detectado antes de añadir dependencias pesadas:**
  - `libs/sherpa-onnx-static-link-onnxruntime-1.13.8.aar` enlaza ONNX Runtime **estáticamente y solo para TTS (`sherpa-onnx`)**; no expone `ai.onnxruntime.OrtEnvironment` ni `OrtSession` para inferencia de visión.
  - `app/build.gradle.kts` no incluye actualmente `onnxruntime-android` ni `litert`.
- **Opciones oficiales compatibles con `16 KiB` (`arm64-v8a`, `p_align >= 0x4000`):**
  1. **`com.microsoft.onnxruntime:onnxruntime-android:1.22.0`** (`>= 1.21.0` trae alineación de `16 KiB`): carga directa de `chess_13_states.onnx` (`opset 17`, `96×96`, `5.85 MiB`), impacto estimado de `+15–22 MiB` en el APK.
  2. **Alternativa ultraligera:** convertir v2 a **LiteRT / TFLite INT8** (`~1.5–2.0 MiB`) para dispositivos de 3 GB de RAM (Galaxy A12).
- **Estado actual seguro:** `OtbModelDescriptor` y `LocalFileOtbModelRunner.verifyModelFileIntegrity()` quedaron alineados al contrato exacto del modelo v2 (`chess_13_states_v2`, `onnx`, `96×96`, SHA-256 `be9d0af58861b0d618b658173b46b4a28c524ab70d21e64e8bf3fdec686d22ee`) conservando **fallback `HEURISTIC`**, umbral `0.85f` (`minKeyConf`) y `8/8 .so` en `0x4000`.

## 12. Conversión e integración LiteRT (`AUT-20-LITERT-INT8-CANDIDATE`, APK #32)

- **Conversión reproducible fuera de Git** (`E:\Datasets\ChessVoice-OTB-13\convert_and_eval_litert_int8.py`, entorno aislado `.venv_tf` con `TF 2.19.1` / `tf-keras 2.19.0` / `onnx2tf` / `ai-edge-litert`):
  - Calibración representativa balanceada **solo desde `train`** (`520` recortes `96×96` RGB ImageNet, **sin tocar `test`**).
  - Nota de integridad: `onnx2tf` modificó `chess_13_states.onnx` en sitio durante la simplificación; fue re-exportado inmediatamente desde `chess_13_states_v2_best.pt` y verificado con su tamaño/SHA-256 originales (`6,134,344 B`, `be9d0af58861b0d618b658173b46b4a28c524ab70d21e64e8bf3fdec686d22ee`).
- **Comparativa exacta en las `7,200` casillas de `val` (sin `test`):**

| Modelo | Tamaño (B) | `global_acc` | `empty_acc` | `occupied_acc` | `reject@0.85` | `accepted` | `accepted_prec@0.85` |
|---|---:|---:|---:|---:|---:|---:|---:|
| `ONNX_V2_FP32` | `6,134,344` | `0.7803` | `0.9913` | `0.7195` | `0.3528` | `4,660/7,200` | `0.9277` |
| `TFLITE_FP32` (`936ed954…`) | `6,140,720` | `0.7803` | `0.9913` | `0.7195` | `0.3528` | `4,660/7,200` | `0.9277` |
| **`TFLITE_DR_INT8` (`e56ffcbe…`)** | **`1,721,736`** (**`3.56×` menor**) | **`0.7746`** | **`0.9901`** | **`0.7125`** | **`0.3594`** | **`4,612/7,200`** | **`0.9258`** |
| `TFLITE_FULL_INT8` (`03a68aa1…`) | `1,854,776` | `0.3215` | `0.9907` | `0.1288` | `0.6044` | `2,848/7,200` | `0.5530` |

- **Decisión técnica:** la cuantización *full-integer* PTQ naive colapsa las activaciones *HardSwish/SE* de MobileNetV3-Small (`0.7803 → 0.3215`). En cambio **`chess_13_states_dr_int8.tflite`** (pesos INT8 + activaciones FP32, operadores builtin estándar XNNPACK) reduce el modelo **`3.56×`** (`1.72 MB`) conservando **`0.7746`** global (`-0.57 %`) y **`0.9258`** precisión en aceptadas (`-0.19 %`).
- **Integración Android (`16 KiB`):**
  - Dependencia `com.google.ai.edge.litert:litert:1.4.0` (`libtensorflowlite_jni.so` `arm64-v8a` `4,320,480 B`, **`PT_LOAD = ['0x4000', '0x4000', '0x4000']`**; solo `litert-api:1.4.0` como transitiva, `minSdkVersion=21`).
  - `LiteRtOtbModelRunner.kt` (`app/src/main/java/com/chessvoice/app/otb/LiteRtOtbModelRunner.kt`) implementa `OtbPieceModelRunner` con validación SHA-256, verificación de formas `[1, 96, 96, 3] → [1, 13]`, normalización ImageNet, `softmax` estable y respaldo seguro a `HEURISTIC` si no existe modelo local en `filesDir/otb_models/` o `getExternalFilesDir(null)/otb_models/`.
  - `OtbSquareCrop` añade `rgb: ByteArray? = null` retrocompatible; `OtbCameraScreen.kt` extrae recortes `96×96` RGB desde `YUV_420_888` **solo cuando `clf=MODEL`** (cero coste extra en `HEURISTIC`, cero escritura a disco).
  - Ningún peso `.onnx` ni `.tflite` se empaqueta en el APK (`ONNX_COUNT=0`, `TFLITE_COUNT=0`) ni se sube a Git.
- **Verificación APK #32 (`ReyesDelAjedrez-1.4-OTB-LITERT-INT8-CANDIDATO.apk`):**
  - Tamaño: `161,022,212 B` (`153.56 MiB`, **`+3.12 MiB`** vs APK #31) · SHA-256 `db7b1d7ef58027cedfea4f61ddc8c1858a6836451680ee461cb13072b8961b68`.
  - Firma `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` (`RC=0`), **`9/9 .so arm64-v8a` en `0x4000`**, `HAS_MEDIA_PROJECTION=False`, `HAS_CAMERA_PERMISSION=True`, `PGN_COUNT=167`, `OGG_COUNT=10`, `ONNX_COUNT=0`, `TFLITE_COUNT=0`, `WEB_CLIENT_ID_IN_DEX=True`.
  - `-PenableOtbCameraLab=false`: OK · Tests JVM: **`282` (`0` fail, `0` err, `3` skip)** · `lintRelease`: **`0` errores** (`143` avisos).
  - APK #30 (`d1301ebb…`) y APK #31 (`24a0385b…`) verificados intactos.

## 13. Verificación física `M2101K6G` + telemetría `predictMs` (`AUT-20-TEST-TELEMETRY-V1_4`, APK #33)

- **Resultado real en `M2101K6G` (`APK #32`, `Android 13` / `V14.0.8.0.TKFMIXM`, `arm64-v8a`):**
  - Modelo desplegado en `/sdcard/Android/data/com.chessvoice.app/files/otb_models/chess_13_states_dr_int8.tflite` (`1,721,736 B`, `sha256sum = e56ffcbefd39513f5aec7470d6742e7ee2fa74fce9741692dc2b045b16c363fc`).
  - `TfLiteXNNPackDelegate`: `100/117` nodos delegados (`35` particiones), carga inicial `61 ms`, `MODEL_FATAL_HITS=0`.
  - `SEARCHING` (`eval=720`, `quadReuses=718`): `clf=MODEL · sqConf=0.85 · hiConfSq=52 · reject=- · disk=false`.
  - `MANUAL_OVERRIDE` (`eval=827`, `quadReuses=822`): `clf=MODEL · sqConf=0.75 · hiConfSq=31 · reject=- · disk=false`.
  - Temperatura batería: `35.5 °C (43 %) → 36.4 °C (42 %, +0.9 °C)`, `thermalSkip=0`.
  - Fallback automático probado renombrando `.tflite → .tflite.bak`: `clf=HEURISTIC · sqConf=0.68 · hiConfSq=0 · reject=- · disk=false`, `FALLBACK_TFLITE_OR_FATAL_HITS=0`; archivo restaurado con `sha256sum` exacto.
- **Telemetría `predictMs` por lote (`APK #33`, `bf97e8e` + cambios):**
  - `OtbPieceModelRunner.lastPredictDurationMs`, `OptionalModelOtbPieceClassifier.lastPredictDurationMs`, `OtbClassifierMoveProvider.lastPredictDurationMs`, `OtbTelemetrySnapshot.lastPredictMs` (`| predictMs=...` en `toCompactQaReport`) y HUD `predictMs=${tel.lastPredictMs}ms`.
  - `LiteRtOtbModelRunner` mide con `System.nanoTime()` y registra en `Log.d("OtbLiteRT", "batch=... squares=64 predictMs=... avgMs=... maxMs=...")` cada `10` lotes (y en el lote `1`), solo en memoria/logcat, cero frames en disco.
- **Auditoría `versionCode` / `versionName` para cierre de `v1.4`:**
  - `app/build.gradle.kts` conserva por defecto `versionCode = 4`, `versionName = "1.3"` (con soporte de override `-PchessvoiceVersionCode` / `-PchessvoiceVersionName`).
  - No existen literales `"v1.3"` hardcodeados en Kotlin: `MoreScreen.kt`, `SettingsScreen.kt` y `GitHubReleaseUpdater.kt` leen directamente `BuildConfig.VERSION_NAME` / `BuildConfig.VERSION_CODE`.
  - **Acción recomendada antes de cerrar `v1.4`:** incrementar defaults a **`versionCode = 5`** y **`versionName = "1.4"`** (imprescindible para actualización *in-place* en Play Store y en `GitHubReleaseUpdater`).
- **Verificación APK #33 (`ReyesDelAjedrez-1.4-OTB-TELEMETRY-V1_4-CANDIDATO.apk`):**
  - Tamaño: `161,023,040 B` (`+828 B` vs APK #32) · SHA-256 `388e14d0e3a72e6329bc19dc25166d6d75282a2debcd80da3d9446c80196f08c`.
  - Tests JVM: **`284` (`0` fail, `0` err, `3` skip)** · `lintRelease`: **`0` errores** (`143` avisos) · `-PenableOtbCameraLab=false`: OK.
  - Firma `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` (`RC=0`), **`9/9 .so arm64-v8a` en `0x4000`**, `HAS_MEDIA_PROJECTION=False`, `ONNX_COUNT=0`, `TFLITE_COUNT=0`, `PGN_COUNT=167`, `OGG_COUNT=10`, `WEB_CLIENT_ID_IN_DEX=True`.
  - Instalado (`-r`) en `M2101K6G` con `sha256sum` DR-INT8 verificado (`e56ffcbe…`). Captura de `predictMs` en vivo **pendiente de desbloquear pantalla** (`mWakefulness=Dozing`, `isKeyguardLocked=true`).

## 14. Cierre `v1.4` limpio (`AUT-20-FULL-CLOSE-V1_4`, APK #34)

- **Versión actualizada:** `app/build.gradle.kts` actualizado por defecto a **`versionCode = 5` / `versionName = "1.4"`** (conservando overrides `-PchessvoiceVersionCode` / `-PchessvoiceVersionName`).
- **Compilación limpia (`-PenableOtbCameraLab=false`):** `ReyesDelAjedrez-1.4-RELEASE-CANDIDATO-34.apk` (`161,022,776 B`, `153.56 MiB`, SHA-256 `1cf3d544ba419b7c17b5d86950caf445aebbe470b4f207f5a60f0b5f30baf933`).
- **Checks obligatorios:** `JVM_TESTS`: **`284` (`0` fail, `0` err, `3` skip)** · `lintRelease`: **`0` errores** (`143` avisos) · `APKSIGNER_RC=0` (`CN=Chess Voice`) · `ZIPALIGN_16K_RC=0` · **`9/9 .so arm64-v8a` en `0x4000`** · `HAS_MEDIA_PROJECTION=False` · `persistFramesToDisk=false` · `ONNX_COUNT=0` · `TFLITE_COUNT=0` · `PGN_COUNT=167` · `OGG_COUNT=10` · `WEB_CLIENT_ID_IN_DEX=True`.
- **Nota de prueba física `predictMs`:** el `M2101K6G` permaneció bloqueado (`mWakefulness=Dozing`, `showing=true`, `mInputRestricted=true`, `41 %`, `35.0 °C`), sin forzar desbloqueo por ADB. Para medir `OtbLiteRT` `predictMs` / `avgMs` / `maxMs` en mesa con cámara activa, reinstalar APK #33 (`ENABLE_OTB_CAMERA_LAB=true`) o compilar con `-PenableOtbCameraLab=true`.
- **APKs previos intactos:** `#30` (`d1301ebb…`), `#31` (`24a0385b…`), `#32` (`db7b1d7e…`), `#33` (`388e14d0…`).
