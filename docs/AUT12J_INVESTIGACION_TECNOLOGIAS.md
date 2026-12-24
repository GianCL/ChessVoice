# AUT-CHESSVOICE-12J — Comparativa técnica: Escáner universal de tableros digitales

**Fecha:** 2026-12-24 · **Rama:** `feat/aut12j-screen-scanner` (base `06cb3d3`)
**Alcance:** evaluación arquitectónica honesta para detección y lectura local de tableros digitales mediante `MediaProjection` en Android (independiente de `AUT-20` / cámara física). *No se incluyen benchmarks ficticios; las cifras de peso/latencia pendientes se medirán en dispositivo físico en fases posteriores.*

---

## 1. Comparativa de tecnologías

| Enfoque | Peso extra en APK | Riesgo `16 KiB` (`arm64-v8a`) | Fortalezas | Limitaciones | Veredicto |
|---|---|---|---|---|---|
| **Kotlin/Canvas geométrico + hashing perceptual de casillas** *(implementado en AUT-12J)* | **`0 KB` de `.so`** | **Nulo** | Instantáneo de integrar, 100 % testable en JVM, cero dependencias nativas, suficiente para localizar el tablero 8×8 y detectar cambios estables entre fotogramas | No identifica por sí solo el tipo/color exacto de cada pieza en estilos desconocidos | **Puerta de entrada ideal (AUT-12J)** |
| **OpenCV Android** | Alto (decenas de MB según ABIs empaquetadas si no se filtra) | Requiere recompilar/verificar alineación ELF `0x4000` en cada `.so` | Transformadas Hough/Cany y homografías maduras para perspectiva real | Sobrepeso innecesario para tableros digitales **planos y alineados a ejes** (como apps móviles) | **Descartado por ahora** (solo justificable si hubiera perspectiva de cámara física) |
| **LiteRT / TFLite INT8** | Moderado (runtime + modelo INT8 pequeño descargable o embebido) | Requiere verificar versión reciente compatible con `16 KiB` | Inferencia muy rápida en CPU/NNAPI/GPU móvil para un clasificador CNN ligero de **13 estados** (6 blancas, 6 negras, vacía) | Ecosistema centrado en móvil; para escritorio PC requiere wrapper distinto | **Candidato principal móvil (AUT-12K)** si el APK base permanece ligero (modelo descargable bajo demanda) |
| **ONNX Runtime Mobile** | Moderado–alto (runtime nativo adicional) | Requiere verificar `p_align >= 0x4000` en `arm64-v8a` (ya existe `sherpa-onnx` para voz, pero es runtime estático independiente) | Mismo modelo `.onnx` reutilizable entre **Android y futuro escáner de PC**; cuantización INT8 estándar | Posible duplicación de runtime nativo frente a `libsherpa-onnx-jni.so` ya incluido | **Alternativa fuerte si se prioriza paridad Android ↔ PC** |

### Recomendación arquitectónica por fases
1. **AUT-12J (actual):** captura autorizada `MediaProjection` + `BoardRectDetector` en Kotlin puro + hashing de las 64 casillas + ventana de estabilización `200–400 ms` + UI conectada (`0` `.so` extra, `0` `.onnx`).
2. **AUT-12K (siguiente):** clasificador de **13 estados** por casilla únicamente sobre las casillas que cambiaron según el hash (evaluar **LiteRT INT8** frente a **ONNX Runtime INT8** midiendo RAM, latencia p50/p95 y temperatura reales en Redmi Note 10 Pro y perfil bajo 3 GB).
3. **PC / escritorio (futuro):** compartir el dataset etiquetado y la especificación de 13 clases para exportar el mismo modelo a ONNX/WebGPU.

---

## 2. Privacidad, seguridad y cumplimiento (`FLAG_SECURE`)

- **Consentimiento explícito de un solo uso:** cada sesión solicita el diálogo oficial de Android (`ActivityResultContracts.StartActivityForResult` + `MediaProjectionManager.createScreenCaptureIntent()`). El token jamás se persiste ni se reutiliza.
- **Sin almacenamiento de pantalla:** cada `Image` proveniente de `ImageReader` se convierte en memoria únicamente a luminancia reducida y se libera de inmediato en un bloque `finally { image.close() }`. **Cero** capturas PNG/JPEG escritas a disco, **cero** envíos de imagen por red.
- **Respeto estricto a `FLAG_SECURE`:** si otra app protege su ventana con `FLAG_SECURE` (bancos, DRM, contraseñas), Android entrega fotogramas negros; el detector lo trata limpiamente como `Pausado / Sin tablero` sin intentar eludir ninguna protección del sistema.
- **Cero automatización de toques:** el escáner es estrictamente de **solo lectura visual y narración por voz** (sin `AccessibilityService`, sin inyección de eventos ni asistencia prohibida en juego online).
- **Ciclo de vida obligatorio Android 14+:** `ScreenScannerForegroundService` declara `foregroundServiceType="mediaProjection"`, inicia `startForeground(...)` **antes** de obtener `MediaProjection`, registra `MediaProjection.Callback.onStop()` **antes** de crear `VirtualDisplay` y ofrece acción **Detener** permanente en la notificación.
