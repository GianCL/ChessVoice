# AUT-CHESSVOICE-12B — Investigación ASR Offline en Español y Diagnóstico de Audio

**Fecha:** 18/12/2026  
**Rama aislada:** `release/reyes-del-ajedrez-1.2-voice-hp` (`E:\Proyectos\ChessVoice-AUT12B`, base `71ec463`)

---

## 1. Comparativa verificada de motores ASR offline en español para Android

| Motor ASR | Licencia | Tamaño real (ES) | RAM aprox. | Latencia Android ARM64 | Gramática cerrada / Vocabulario ajedrez | Batería / Temperatura | Decisión AUT-12B |
|---|---|---:|---:|---:|---|---|---|
| **Vosk `small-es-0.42` (optimizado)** | **Apache 2.0** | **57.5 MiB** *(ya incluido: +0 MB en APK)* | **~70–110 MB** | **< 120 ms** (streaming real) | **Sí — FST cerrado exacto (`setGrammar`) + N-best (`setMaxAlternatives(5)`) + `[unk]`** | **Muy baja** (con VAD + pre-roll solo decodifica voz activa) | **Motor principal activo** tras corregir 5 fallos de captura, FST y N-best |
| **Moonshine Streaming Tiny ES (`27M`)** | MIT (código) / **Moonshine Community License** (<$1M rev en ciertos checkpoints ES; revisar tarjeta HF exacta) | **~30–70 MB** (ONNX cuantizado) | ~150–350 MB | **~150–300 ms** (ventana deslizante) | **No** soporta gramática FST cerrada (decodificación abierta) | Baja-Media | **Candidato neuronal #1 opcional** si tras pruebas con micrófono físico Vosk optimizado quedara < 98 % |
| **Sherpa-ONNX (Zipformer Streaming ES INT8)** | **Apache 2.0** (runtime; revisar licencia de pesos comunitarios) | **~70–150 MB** (INT8) + AAR (~15 MB) | ~150–300 MB | **~120–250 ms** (streaming) | **Hotwords** Aho-Corasick (`modified_beam_search`), no FST estricto | Baja-Media | **Candidato #2** (demasiado peso para añadir sin autorización; requiere descarga opcional) |
| **Whisper.cpp (`tiny`/`base` Q5_1)** | **MIT** | ~42–60 MiB | **~273–388 MB** | **300–1200 ms** CPU (lote 30 s) | **No** (solo `initial_prompt`, alucinaciones frecuentes en silencio corto) | **Alta** (calentamiento en partidas largas) | **Descartado** para interacción jugada-a-jugada móvil |
| **Android On-Device `SpeechRecognizer`** | Propietario Google/OEM | **0 MB** en APK *(requiere paquete offline manual del usuario)* | Sistema | ~250–600 ms | **No** (falla con `ERROR_NO_MATCH` si difiere `es-419`/`es-MX`/`es-ES` o falta paquete) | Baja | **Solo respaldo secundario** usando `createOnDeviceSpeechRecognizer()` en API 31+ |

---

## 2. Diagnóstico técnico de 5 causas raíz en la tubería de voz de AUT-12

Al auditar `AndroidVoiceBridge.kt`, `SpanishChessVoice.kt` y `vosk-model-small-es/conf/model.conf` se identificaron **5 fallos concretos** que degradan la precisión real con micrófono físico:

1. **Sustitución forzada en el FST de Vosk por gramática exclusivamente legal:**
   - En AUT-12, `SpanishChessGrammar.buildVoskGrammarJson(board)` solo incluía jugadas legales de la posición actual.
   - Si el usuario decía una jugada ilegal (*«peón a e cinco»* en jugada 1) o decía *«hache tres»* cuando solo `c3` era legal, el FST de Vosk **no tenía camino para la frase real** y podía forzar la decodificación hacia la jugada legal más parecida acústicamente (*sustitución silenciosa*).
   - **Corrección AUT-12B:** incluir en el FST **todas las 64 casillas (`a1..h8`)** con sus variantes fonéticas latinoamericanas (`hache/ache/a che`, `ce/se/ese`, `be/ve/be larga/ve corta`, `ge/je/jota`, `efe`, `de`, `e`, `a`) + sondas de confusión (`a ce uno..ocho`) + piezas + capturas/enroques/coronaciones + los 10 comandos + `"[unk]"`. Así Vosk transcribe fielmente jugadas legales e ilegales, y el motor de reglas `ChessBoard` decide la legalidad sin sustituciones forzadas.

2. **Captura de micrófono básica (`org.vosk.android.SpeechService`) sin AEC, NS, AGC ni VAD con pre-roll:**
   - `SpeechService` usa un `AudioRecord` simple sin `AcousticEchoCanceler` (AEC), sin `NoiseSuppressor` (NS), sin `AutomaticGainControl` (AGC), sin buffer amplio contra pérdida de muestras y sin telemetría de RMS/clipping.
   - **Corrección AUT-12B:** reemplazarlo por `HighPrecisionVoskAudioEngine`: `AudioRecord` a 16 kHz PCM16 con buffer 4× (`>= 16 KB`), conexión automática a AEC/NS/AGC por hardware (`audioSessionId`), **buffer circular pre-roll de 250 ms** (evita cortar el inicio suave de *«hache»* o *«efe»*), VAD adaptativo al ruido ambiental con hangover de `550 ms` (ahorra CPU/batería en silencio y reduce falsas activaciones) y medición real de muestras perdidas, clipping y latencia.

3. **Normalización defectuosa de puntuaciones N-best en `parseVoskHypotheses()`:**
   - La normalización min-max anterior estiraba diferencias minúsculas de log-verosimilitud (p. ej. `-12.1` vs `-12.2`) a una brecha artificial de `0.59`, ocultando empates acústicos reales entre `hache tres` y `ce tres` o `efe tres` y `de tres`.
   - **Corrección AUT-12B:** normalización **Softmax** sobre las log-verosimilitudes reales de Vosk (temperatura calibrada), exponiendo empates reales al detector de confirmaciones.

4. **Respaldo Android `SpeechRecognizer` sin `createOnDeviceSpeechRecognizer()`:**
   - En Android 12+ (API 31+), `createSpeechRecognizer()` podía intentar acceso a red.
   - **Corrección AUT-12B:** verificar `SpeechRecognizer.isOnDeviceRecognitionAvailable(context)` y usar `createOnDeviceSpeechRecognizer(context)` para garantizar respaldo genuinamente offline cuando exista paquete de idioma local.

5. **Falta de personalización voluntaria con micrófono real y separación estricta de métricas:**
   - **Corrección AUT-12B:** incorporar una pantalla voluntaria **«Calibración y diagnóstico de voz (10 frases)»** con micrófono físico real, telemetría acústica en vivo (RMS, ruido base, AEC/NS/AGC, muestras perdidas, latencia en ms) y aprendizaje privado automático de correcciones en `LocalPronunciationLearner`.

---

## 3. Política de presupuesto y dependencias pesadas

- Incremento estimado en el APK de AUT-12B: **~0.05 MiB** (APK total **~133.6 MiB**, muy por debajo del límite de 300 MB).
- **No se descargan ni empaquetan modelos neuronales pesados** (Moonshine Streaming ES / Sherpa-ONNX / Supertonic 3) en esta etapa. Si las pruebas reales con micrófono físico del propietario mostraran precisión < 98 % tras estas optimizaciones, se solicitará autorización explícita para evaluar **Moonshine Streaming Tiny ES (~30–70 MB)** como experimento aislado en `E:\`.
