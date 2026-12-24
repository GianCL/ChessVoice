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
