# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-13 (Reina neuronal descargable — TTS offline en español, coste \$0, respaldo automático a Android TTS)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12P | `E:\Proyectos\ChessVoice-AUT12P` (`4c08f38`) | VERIFICADO (intacto) |
| Worktree AUT-12Q | `E:\Proyectos\ChessVoice-AUT12Q` (`3369dba`) | VERIFICADO (intacto) |
| Worktree AUT-12R | `E:\Proyectos\ChessVoice-AUT12R` (`654c94b`) | VERIFICADO (intacto) |
| **Worktree AUT-13** | **`E:\Proyectos\ChessVoice-AUT13`** (`release/reyes-del-ajedrez-1.3-reina-neuronal`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 5 ms` partida · `184 B / 2 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (predeterminado) + `NeuralOfflineTtsEngine` (descargable bajo demanda, SHA-256 + caché 8 MB + respaldo automático) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-13) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `180 ms`, `VoiceCuePlayer`, guardia `250 ms` |
| `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` | AUT-12O | 123.19 | `51b307ae3b981c12…` | Filtrado legal N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), `6/6` eventos reales |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk` | AUT-12P | 123.20 | `d2a3b426a139642b…` | Reportes por partida (FIFO 100) + `VoiceCalibrationProfile` |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk` | AUT-12Q | 123.20 | `0622abdca3dd250e…` | Calibración pura `6` piezas + `8` letras × 2 = `28` pasos (`184 B / 1 ms`), **`27/28 (96.4 %)`** real |
| `ReyesDelAjedrez-1.2-VOZ-COMPLETA-CANDIDATO.apk` | AUT-12R | 123.20 | `6a8c127b8e7bc3b7…` | Earcon «listo para hablar» (`120 ms`, `3,884 B`), fix estricto de «por» (`isRealCapture` + `sanHint`), aislamiento `clear()` vs calibración |
| **`ReyesDelAjedrez-1.3-REINA-NEURONAL-CANDIDATO.apk`** | **AUT-13** | **123.20** | **`71356de0c0ebaa45…`** | **Arquitectura `ReinaSpeechEngine` + `NeuralVoicePackManager` (descarga `Range`/SHA-256/`filesDir/neural_tts/`), caché `8 MB`, respaldo instantáneo a Android TTS, UI «Voz de Reina», TXT `(AUT-13)`** |

---

## 3. Cambios verificados en AUT-13

1. **Contrato intercambiable (`ReinaNeuralTtsContract.kt`):** `ReinaSpeechEngineMode`, `ReinaSpeechEngine`, `NeuralVoicePackSpec`, `NeuralVoiceCatalog`, `NeuralVoicePackState`, `NeuralAudioSynthesizerBackend`, `ShortChessPhraseCache` (tope `8 MB`), `NeuralVoicePackManager` (SHA-256 en streaming, reanudación `Range`, progreso `%`, cancelación y `deletePack()`) y `NeuralOfflineTtsEngine` (respaldo automático transparente a Android TTS).
2. **Catálogo oficial gratuito (\$0, sin pesos embebidos en el APK):**
   - `es_MX-claude-high` (`63,122,309 B` / `60.20 MiB`, SHA-256 `3ef40a71ea63852cd8ab7e6fa7d2ecdcfa67a0b47c9c48e3f10e02ee02083ea0`, `22,050 Hz`, repo MIT / dataset Apache-2.0).
   - `es_MX-ald-medium` (`63,221,984 B`, SHA-256 `6ca4b9bc22b3fa19792c212822186fa0f34cb73c1bdced6be83e4038aa946e10`, repo MIT / dataset Unlicense-CC0).
3. **Decisión de tamaño y `16 KiB`:** no se embeben `sherpa-onnx` ni `onnxruntime` (~18–25 MiB) ni pesos neuronales en el APK base. El adaptador `NeuralAudioSynthesizerBackend` queda listo para enlazar `sherpa-onnx >= v1.12.10` (`-Wl,-z,max-page-size=16384`, NDK r27+) cuando se active el backend nativo. El APK base permanece en **`129,188,982 B` (`123.20 MiB`)** con **`5/5` `.so` `arm64-v8a` alineados a `0x4000`**.
4. **Integración App & Ajustes:** `AppPreferences.reinaSpeechEngineModeKey` (`"android_tts"`), `AndroidSystemTtsSynthesizer : ReinaSpeechEngine`, `AndroidVoiceBridge`, `ChessVoiceController`, `MainActivity` y tarjeta **«Voz de Reina»** en `SettingsScreen.kt` (**Descargar / Cancelar / Probar voz / Eliminar** + aviso honesto de licencia, tamaño y respaldo). Cabeceras de diagnóstico `.txt` y `BUILD_TAG` actualizadas a **`AUT-13`**.
5. **Verificación:** **`179` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores y `0` avisos en archivos AUT-13** (`73` avisos preexistentes de línea base del proyecto), **`5/5` tests instrumentados Android 17** (`3.941 s`, `AUT12M_GRAMMAR: 6432 B / 5 ms / 0 ms`, `AUT12Q_CAL_GRAMMAR: 184 B / 2 ms`), **upgrade in-place `12R → 13` PASS** (`versionCode=3`, `versionName=1.2`, `0` crashes), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **Backend nativo opcional (siguiente paso):** integrar `sherpa-onnx >= v1.12.10` (con verificación `16 KiB` real) detrás de `NeuralAudioSynthesizerBackend` para reproducir PCM desde los `.onnx` descargados cuando el usuario active *Reina neuronal*.
- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-REINA-NEURONAL-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; verificar selector **«Voz de Reina»**, descarga con progreso/SHA-256, cancelación, eliminación, **respaldo automático a Android TTS** sin caída ni bloqueo, earcons `180 ms` / `120 ms` y cabecera `(AUT-13)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
