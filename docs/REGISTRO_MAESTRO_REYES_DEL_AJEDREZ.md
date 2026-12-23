# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12R (Earcon «listo para hablar», fix de «por», aislamiento calibración/reportes y paridad de modos)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12P | `E:\Proyectos\ChessVoice-AUT12P` (`4c08f38`) | VERIFICADO (intacto) |
| Worktree AUT-12Q | `E:\Proyectos\ChessVoice-AUT12Q` (`3369dba`) | VERIFICADO (intacto) |
| **Worktree AUT-12R** | **`E:\Proyectos\ChessVoice-AUT12R`** (`release/reyes-del-ajedrez-1.2-voice-earcon-hablar-y-anuncios`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 2 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12R) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `180 ms`, `VoiceCuePlayer`, guardia `250 ms` |
| `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` | AUT-12O | 123.19 | `51b307ae3b981c12…` | Filtrado legal N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), `6/6` eventos reales |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk` | AUT-12P | 123.20 | `d2a3b426a139642b…` | Reportes por partida (FIFO 100) + `VoiceCalibrationProfile` |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk` | AUT-12Q | 123.20 | `0622abdca3dd250e…` | Calibración pura `6` piezas + `8` letras × 2 = `28` pasos (`184 B / 1 ms`), **`27/28 (96.4 %)`** real |
| **`ReyesDelAjedrez-1.2-VOZ-COMPLETA-CANDIDATO.apk`** | **AUT-12R** | **123.20** | **`6a8c127b8e7bc3b7…`** | **Earcon «listo para hablar» (`120 ms`, `3,884 B`), fix estricto de «por» (`isRealCapture` + `sanHint`), aislamiento `clear()` vs calibración, paridad verificada de los 3 modos, TXT `(AUT-12R)`** |

---

## 3. Cambios verificados en AUT-12R

1. **Fix estricto de «por» (`SpanishChessVoice.kt` + `ChessVoiceController.kt`):** `isRealCapture(boardBefore, move, sanHint)` exige `sanHint.contains('x')` cuando se provee SAN o `target.color != moving.color` / `isEnPassant`. Pasar `played.san` en todas las llamadas evita cualquier falso «por» en jugadas que no capturan.
2. **Earcon ascendente «listo para hablar» (`voice_listen_ready_cue.wav`):** `16 kHz`, mono, `PCM 16-bit`, `120 ms`, **`3,884 B`** (`520 Hz → 680 Hz` con envolvente sin clics, empaquetado como `res/E2.wav`). Precargado en `VoiceCuePlayer` (`SoundPool`), disparado tras finalizar TTS (`onEchoGuardTimerElapsed`) con guardia half-duplex de `190 ms` y toggle **«Sonido al empezar a escuchar»** (predeterminado `true`) en Ajustes.
3. **Aislamiento verificado:** `VoiceFailureReportLog.clear()` opera solo sobre `voice_failures_v1.tsv` / `.seq` y **nunca** toca `voice_calibration_profile_v1.tsv`.
4. **Paridad de voz verificada:** *Tablero digital*, *Tablero físico* y *A ciegas* comparten `ChessVoiceController.handleGameVoiceInput`, `VoiceCalibrationProfile`, `SpanishChessVoiceParser`, `HalfDuplexVoiceCoordinator` y `HighPrecisionVoskAudioEngine` (`240/360 ms`).
5. **Verificación:** **`176` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease` `0` errores / `0` advertencias**, **`5/5` tests instrumentados Android 17** (`4.054 s`, ambos earcons `SoundPool status=0`, `AUT12M_GRAMMAR: 6432 B / 2 ms / 1 ms`, `AUT12Q_CAL_GRAMMAR: 184 B / 1 ms`, `(AUT-12R)`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-COMPLETA-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; probar el earcon ascendente «listo para hablar» en modo *A ciegas*, confirmar que solo dice «por» en capturas reales, comprobar que **«Limpiar fallos»** conserva la calibración `27/28` y verificar la cabecera `(AUT-12R)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
