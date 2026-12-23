# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12Q (Calibración pura de 6 piezas y 8 letras separadas con gramática aislada Vosk)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12O | `E:\Proyectos\ChessVoice-AUT12O` (`0f16b60`) | VERIFICADO (intacto) |
| Worktree AUT-12P | `E:\Proyectos\ChessVoice-AUT12P` (`4c08f38`) | VERIFICADO (intacto) |
| **Worktree AUT-12Q** | **`E:\Proyectos\ChessVoice-AUT12Q`** (`release/reyes-del-ajedrez-1.2-voice-calibracion-separada`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 3 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12Q) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk` | AUT-12M | 123.18 | `9f78b5ed851202f7…` | `VoiceFailureReportLog`, VAD `240/360 ms`, columna `g` |
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `180 ms`, `VoiceCuePlayer`, guardia `250 ms` |
| `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` | AUT-12O | 123.19 | `51b307ae3b981c12…` | Filtrado legal N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), `6/6` eventos reales |
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk` | AUT-12P | 123.20 | `d2a3b426a139642b…` | Reportes por partida (FIFO 100) + `VoiceCalibrationProfile` |
| **`ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk`** | **AUT-12Q** | **123.20** | **`0622abdca3dd250e…`** | **Calibración por defecto de 6 piezas (incl. `TORRE`) y 8 letras (`G  (di "ge")`) × 2 = 28 pasos sin jugadas, gramática aislada Vosk (`184 B / 1 ms`), acepta `"ce"/"je"/"ge"` al calibrar `ge`, TXT `(AUT-12Q)`** |

---

## 3. Cambios verificados en AUT-12Q

1. **Entrada unificada a calibración pura:** `openVoiceCalibration()` y `VoiceCalibrationUiState` ahora abren **siempre por defecto** `VoiceCalibrationMode.PIECES_AND_LETTERS` (`6` piezas × 2 + `8` letras × 2 = **28 pasos puros**, 0 jugadas compuestas).
2. **UI clara en `VoiceCalibrationScreen.kt`:** bloque (`PIEZA` / `LETRA`), progreso (`1 / 28`), prompt grande (**`TORRE`**, **`G  (di "ge")`**), **`Escuchado: "ce"`** y botón **`Omitir / Siguiente`**.
3. **Gramática aislada dedicada en Vosk (`buildIsolatedCalibrationGrammarJson()`):** **`184 B`**, compila en **`1 ms`** en Android 17 mediante `cachedCalibrationRecognizer` (ya no reutiliza frases de 2 palabras). Captura `peón`, `caballo`, `alfil`, `torre`, `dama`, `rey`, `a..hache` y variantes (`ge`, `je`, `ce`, `se`, `de`, `che`, `ache`).
4. **Aceptación no bloqueante en calibración:** al calibrar **`ge`**, cualquier hipótesis real de Vosk (`"ce"`, `"se"`, `"je"`, `"de"`, `"che"`, `"ge"`) se registra como alias personal, reproduce el earcon de `180 ms` y avanza automáticamente.
5. **Verificación:** **`173` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease` `0` errores / `0` advertencias**, **`5/5` tests instrumentados Android 17** (`3.654 s`, `AUT12Q_CAL_GRAMMAR: 184 B / 1 ms`, `AUT12M_GRAMMAR: 6432 B / 3 ms / 0 ms`, `SoundPool status=0`, `(AUT-12Q)`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; abrir **«Calibrar mi voz (30 s)»**, completar las 28 tomas (verificando **`TORRE`** y **`G (di "ge")`**), comprobar que **`Escuchado: ...`** se muestra y avanza automáticamente, y revisar la cabecera `(AUT-12Q)` en el reporte `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
