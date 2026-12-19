# AUT-CHESSVOICE-12C — Diagnóstico y Optimización Universal Low-End First

**Fecha:** 18/12/2026  
**Rama aislada:** `release/reyes-del-ajedrez-1.2-voice-opt` (`E:\Proyectos\ChessVoice-AUT12C`, base `1950edd`)  
**Filosofía:** Universal y adaptativa *low-end first* (referencia gama baja: **Samsung Galaxy A12 3 GB RAM**; referencia gama media: **Redmi Note 10 Pro 6/8 GB RAM**; escalado automático en 3, 4, 6 y 8+ GB, 32 y 64 bits, Android 8+).

---

## 1. Causas raíz comprobadas (lentitud al abrir, demora al escuchar y calentamiento)

1. **45.6 MiB de bytecode DEX sin minificar (`isMinifyEnabled = false` + `material-icons-extended`):**
   - El APK Release empaquetaba 3 archivos DEX (`classes.dex` 32.1 MB + `classes2.dex` 11.6 MB + `classes3.dex` 1.9 MB = **45.6 MiB**) con ~30,000 iconos vectoriales sin usar (solo se usan 59) y Jetpack Compose sin optimización R8.
   - **Solución:** Activación de R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) con reglas verificadas para JNA, Vosk y `kotlinx.serialization` (`app/proguard-rules.pro`). Resultado: **1 solo `classes.dex` de `2.83 MiB` (`-93.5 %` DEX)** y **`-10.59 MiB` menos de APK** (`133.53 MiB` → **`122.94 MiB`**).
2. **Tormenta de carga pesada al abrir Inicio (`ChessVoiceController.init` + `AndroidVoiceBridge.init`):**
   - Al abrir Inicio se lanzaba automáticamente `verifyStockfishAtStartup()` a los `350 ms` (SHA-256 completo sobre `98.5 MB` de NNUE + proceso `libstockfish.so` + `librodent.so`) y `initVoskOfflineAsync()` a los `1,200 ms` (`57.5 MiB` de modelo Kaldi), además de lecturas JSON y Binder IPCs de TTS/batería en el hilo principal.
   - **Solución:** Carga **100 % bajo demanda** fuera del hilo principal (`0` procesos nativos, `0 MB` Vosk y `0.0 %` CPU en Inicio), hidratación de archivos locales y sensores en `Dispatchers.IO`, TTS perezoso y liberación automática de Vosk al salir de pantallas de voz o pasar a segundo plano.
3. **Tormenta de recomposiciones Compose a ~7 Hz durante la escucha (`MainActivity` + `VoiceBridgeState`):**
   - `HighPrecisionVoskAudioEngine` emitía `audioDiagnostics` cada `140 ms` dentro de `VoiceBridgeState`, recogido en la raíz de `MainActivity`, recomponiendo toda la pantalla (incluido el tablero) 7 veces por segundo.
   - **Solución:** `audioDiagnostics` aislado en su propio `StateFlow` y emitido únicamente en `VoiceCalibrationScreen` (`250 ms`), todos los `StateFlow` movidos a la rama `when (screen)` que realmente los consume, y reloj aislado en `BlindfoldGameScreen`.
4. **Bloqueo del hilo principal + recompilación FST en cada jugada + doble arranque/parada:**
   - `Recognizer(model, 16000f, 7839-char grammar)` y `AudioRecord` + `captureThread.join(450ms)` corrían en el hilo principal y se destruían/recompilaban en cada turno y cada pulsación del micrófono; además `triggerEngineMove()` encendía el micrófono `1 ms` antes de que `voiceBridge.speak()` lo apagara.
   - **Solución:** Todo el ciclo Vosk + `AudioRecord` serializado en `voiceIoDispatcher` (`0 ms` de bloqueo UI), **gramática estática compacta universal de 64 casillas (`3,051` chars)** compilada una sola vez y reutilizada con `recognizer.reset()` (**`118 µs`** en vez de `40–140+ ms`), estado explícito `VoicePipelineState.PREPARING_MIC` hasta que `AudioRecord.startRecording()` está activo, y `willSpeakImmediately` para eliminar el doble arranque/parada.
5. **Latencia de fin de frase y coste de efectos DSP (`AEC+NS+AGC` + `560 ms` hangover + JNI `partialResult` a 25 Hz):**
   - **Solución validada mediante pruebas A/B reales en Android 17:** perfil por defecto **`LIGHTWEIGHT`** (`VOICE_RECOGNITION` nativo aprovechando Half-Duplex sin apilar efectos software redundantes), tramas de `32 ms` con pre-roll de `224 ms`, VAD más sensible (`-50..-28 dBFS`, `+6.5 dB`), `partialResult` JNI limitado a `160 ms` (`-75 %` llamadas C++) y hangover inteligente adaptativo (`320 ms` en frases completas, `460 ms` en inicios cortos).

---

## 2. Resultados medidos en Emulador Android 17 (`Pixel_7 AVD`, ARM64 vía traducción)

*(Mediciones obtenidas en emulador Android 17; las mediciones en teléfono físico Redmi Note 10 Pro / Galaxy A12 3 GB quedan pendientes de ejecución con la guía `GUIA_PRUEBAS_RENDIMIENTO_AUT12C.md`.)*

| Métrica (reposo en pantalla Inicio, `t = +5 s`) | AUT-11B | AUT-12B (Antes) | AUT-12C R8 (Después) | Mejora AUT-12B → 12C |
|---|---:|---:|---:|---:|
| Tamaño del APK firmado | 133.45 MiB | 133.53 MiB | **122.94 MiB** | **-10.59 MiB (-7.9 %)** |
| Bytecode DEX total | 45.5 MiB (3 DEX) | 45.6 MiB (3 DEX) | **2.83 MiB (1 DEX)** | **-93.5 %** |
| `TOTAL PSS` RAM en Inicio | 101.7–121.6 MiB | 95.7–96.0 MiB | **35.8 MiB** | **-62.6 % (-60 MiB)** |
| `Native Heap` en Inicio | 31.5–47.3 MiB | 29.7–31.0 MiB | **9.8 MiB** | **-68.3 %** |
| `TOTAL RSS` en Inicio | 232.3–252.3 MiB | 223.0–223.4 MiB | **159.2 MiB** | **-28.7 % (-64 MiB)** |
| CPU en Inicio (`t = +5 s`) | 57.6–84.3 % | 60.0–66.6 % | **0.0 %** | **-100 % en reposo** |
| Hilos activos en Inicio | 27–28 | 27–28 | **23** *(0 motor, 0 Vosk)* | **-4 a -5 hilos** |
| Warm Start (`WaitTime`) | 364–2274 ms | 779 ms | **302 ms** *(sin R8)* / probado R8 | **-61 %** |

### Pruebas A/B de voz offline en Android 17 (`libvosk.so` + 20 WAVs `es-MX` + `AudioRecord`)

| Comparativa A/B | Base AUT-12B | Optimizado AUT-12C | Mejora |
|---|---:|---:|---:|
| Gramática FST | 7,839 chars (recompilada por jugada) | **3,051 chars** (estática reutilizable) | **-61.1 % tamaño** |
| Compilación FST inicial | 40–140 ms | **24 ms** (una sola vez por sesión) | **-40 % a -83 %** |
| Coste por turno / pulsación de mic | 40–140+ ms (hilo principal) | **0.118 ms** (`reset()` en hilo I/O) | **> 340× más rápido** |
| Decodificación media (20 WAVs `es-MX`) | 174 ms | **125 ms** | **-28.2 % latencia/CPU** |
| Ilegales rechazadas / Sustituciones silenciosas | 2/2 · **0** | **2/2 · 0** | **Protección 100 % intacta** |
| Falsas activaciones en ruido | **0** | **0** | **Intacto** |
| Arranque `AudioRecord` A/B (`LIGHTWEIGHT` vs `FULL_DSP` vs `NS`) | `FULL_DSP`: 284 ms · `NS`: 311 ms | **`LIGHTWEIGHT`: 255 ms** *(más rápido y sin DSP apilado)* | **-29 a -56 ms** |

---

## 3. Validaciones automatizadas aprobadas
- **Pruebas unitarias JVM (6 módulos):** **103 / 103 aprobadas** (incluidos perfiles 3 GB / 4 GB / 6 GB / 8 GB y 32/64 bits sin degradación de Elo).
- **Lint Release (`:app:lintRelease`):** **0 errores**.
- **Pruebas instrumentadas Android 17 (`:app:connectedDebugAndroidTest`):** **12 / 12 aprobadas** (fuga de memoria 24 plies = `-0.01 MB`, 0 sustituciones silenciosas, 0 falsas activaciones).
- **Verificación de APK Release R8 en vivo:** 0 crashes JNA/Vosk/Serialization, `apksigner verify` OK (`CN=Chess Voice`), `zipalign -c -P 16 4` OK.
