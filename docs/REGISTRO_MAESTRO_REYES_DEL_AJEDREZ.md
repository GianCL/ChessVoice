# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-13B (Backend nativo `sherpa-onnx` v1.13.8 · 16 KiB ELF · síntesis real de `es_MX-claude-high`)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12R | `E:\Proyectos\ChessVoice-AUT12R` (`654c94b`) | VERIFICADO (intacto) |
| Worktree AUT-13 | `E:\Proyectos\ChessVoice-AUT13` (`18646f9`) | VERIFICADO (intacto) |
| **Worktree AUT-13B** | **`E:\Proyectos\ChessVoice-AUT13B`** (`release/reyes-del-ajedrez-1.3-reina-neuronal-activa`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 10 ms` partida · `184 B / 3 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (predeterminado/respaldo) + `SherpaOnnxNeuralSynthesizerBackend` (`sherpa-onnx` v1.13.8, Apache-2.0, `16 KiB` ELF, `es_MX-claude-high` descargable + caché `8 MB`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-13B) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `180 ms`, `VoiceCuePlayer`, guardia `250 ms` |
| `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` | AUT-12O | 123.19 | `51b307ae3b981c12…` | Filtrado legal N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), `6/6` eventos reales |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk` | AUT-12P | 123.20 | `d2a3b426a139642b…` | Reportes por partida (FIFO 100) + `VoiceCalibrationProfile` |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk` | AUT-12Q | 123.20 | `0622abdca3dd250e…` | Calibración pura `6` piezas + `8` letras × 2 = `28` pasos (`184 B / 1 ms`), **`27/28 (96.4 %)`** real |
| `ReyesDelAjedrez-1.2-VOZ-COMPLETA-CANDIDATO.apk` | AUT-12R | 123.20 | `6a8c127b8e7bc3b7…` | Earcon «listo para hablar» (`120 ms`, `3,884 B`), fix estricto de «por» (`isRealCapture` + `sanHint`), aislamiento `clear()` vs calibración |
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-CANDIDATO.apk` | AUT-13 | 123.20 | `71356de0c0ebaa45…` | Arquitectura `ReinaSpeechEngine` + `NeuralVoicePackManager` (descarga `Range`/SHA-256/`filesDir/neural_tts/`), caché `8 MB`, respaldo instantáneo a Android TTS |
| **`ReyesDelAjedrez-1.3-REINA-NEURONAL-ACTIVA-CANDIDATO.apk`** | **AUT-13B** | **139.56** | **`8287f74d61a05dd7…`** | **Backend nativo `sherpa-onnx` v1.13.8 (static-link ONNX Runtime, Apache-2.0, `6/6` `.so` `arm64-v8a` en `0x4000`), `AudioTrack` PCM 16-bit 22,050 Hz, `es_MX-claude-high` (`tokens.txt` + `espeak-ng-data.zip`), caché `8 MB`, UI «Motor nativo activo (sherpa-onnx)», TXT `(AUT-13B)`** |

---

## 3. Cambios verificados en AUT-13B

1. **AAR oficial `sherpa-onnx-static-link-onnxruntime-1.13.8.aar` (Apache-2.0, \$0):** SHA-256 `b22c3fc1b6a45666d28892bb2f7694beeb77a8362d7ebd77c1a5431ec9435471`. Enlazado estáticamente (sin `libonnxruntime.so` separado en Release). `arm64-v8a` (+8.57 MiB) y `armeabi-v7a` (+7.72 MiB) ambos alineados a **`0x4000` (16 KiB)**. Regla ProGuard `-keep class com.k2fsa.sherpa.onnx.** { *; }`.
2. **Backend nativo `SherpaOnnxNeuralSynthesizerBackend.kt`:** inicialización perezosa de `OfflineTts` (`numThreads = 2`, `provider = "cpu"`), conversión Float32 → PCM 16-bit LE (`22,050 Hz`), caché WAV atómica en `ShortChessPhraseCache` (`8 MB` máx.), reproducción con `AudioTrack` (`USAGE_MEDIA` / `CONTENT_TYPE_SPEECH`) con drenado de hardware antes de invocar `onUtteranceFinished()` → `onEchoGuardTimerElapsed()` → earcon `voice_listen_ready_cue.wav` (`120 ms`).
3. **Paquete compatible con `sherpa-onnx` (`ReinaNeuralTtsContract.kt`):** migrado a `csukuangfj/vits-piper-es_MX-claude-high` (`63,122,441 B`, SHA-256 `f5eceb904655a60141037d957f21e6257efa93b8c8b7b818c0c57396217bcb1c`) + `tokens.txt` (`940 B`) + `espeak-ng-data.zip` (`9,037,020 B`, SHA-256 `bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39`, extracción segura con protección zip-slip). Sin modelos `.onnx` embebidos en el APK base.
4. **Auto-activación, UI y diagnósticos:** `AndroidVoiceBridge` enlaza `sherpaBackend` y activa automáticamente `neuralOfflineTtsEngine` al completarse la descarga cuando el modo neuronal está seleccionado. `SettingsScreen` muestra **`Motor nativo activo (sherpa-onnx)`** cuando está listo y seleccionado. Cabeceras TXT y `BUILD_TAG` actualizadas a **`AUT-13B`**.
5. **Verificación:** **`179` tests JVM** (`0` fallos, `0` errores, `3` omitidos, incl. `Aut13NeuralTtsTest` 3/3, `Aut12rReadyCueAndAnnounceFixTest` 3/3 y `VoiceBenchmarkCorpusTest` 6/6), **`lintRelease`: `0` errores y `0` avisos en archivos AUT-13B** (`73` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`7.95 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**), **upgrade in-place `13 → 13B` PASS** (`versionCode=3`, `versionName=1.2`, `0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` librerías prohibidas / `.onnx`.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-REINA-NEURONAL-ACTIVA-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; entrar a **Ajustes → Voz de Reina**, elegir **Reina neuronal (Offline, descargable)**, pulsar **Descargar**, confirmar **`Motor nativo activo (sherpa-onnx)`**, pulsar **Probar voz** para oír `es_MX-claude-high` real, comprobar el earcon `120 ms` **después** de terminar de hablar y verificar la cabecera `(AUT-13B)` al exportar `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
