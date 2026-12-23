# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12P (Reportes por partida FIFO 100 + Calibración guiada rápida de 30 s)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12N | `E:\Proyectos\ChessVoice-AUT12N` (`bfa2c46`) | VERIFICADO (intacto) |
| Worktree AUT-12O | `E:\Proyectos\ChessVoice-AUT12O` (`0f16b60`) | VERIFICADO (intacto) |
| **Worktree AUT-12P** | **`E:\Proyectos\ChessVoice-AUT12P`** (`release/reyes-del-ajedrez-1.2-voice-partidas-calibracion`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B`, `compile = 4 ms`, `reset = 0 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12P) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` | AUT-12L | 123.17 | `1afbb1ac33580235…` | Notaciones universales (`dxc6`, coronaciones, `cero cero`), `5,892 B / 3 ms` |
| `ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk` | AUT-12M | 123.18 | `9f78b5ed851202f7…` | `VoiceFailureReportLog` (máx. 200), VAD `240/360 ms`, columna `g` |
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `180 ms`, `VoiceCuePlayer`, guardia `250 ms` |
| `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` | AUT-12O | 123.19 | `51b307ae3b981c12…` | Filtrado legal N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), `6/6` eventos reales M2101K6G |
| **`ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk`** | **AUT-12P** | **123.20** | **`d2a3b426a139642b…`** | **Reportes por partida (`Partida N [AUT-12P]`) con rotación FIFO a 100, exportación de última partida vs historial, calibración guiada de 30 s (6 piezas + 8 columnas × 2 = 28 tomas) con `VoiceCalibrationProfile` local y seguro** |

---

## 3. Cambios verificados en AUT-12P

1. **Reportes por partida con rotación automática FIFO a 100 (`VoiceFailureReportLog.kt`):**
   - Campos `gameSessionId` y `buildTag = "AUT-12P"` (retrocompatible con líneas previas de 12 columnas).
   - Contador persistente (`voice_failures_v1.tsv.seq`) para que `Partida N` no se reinicie tras cerrar la app.
   - Rotación FIFO estricta a **100 partidas** (elimina la partida más antigua al superar 100; tope en disco `< 200 KB`).
   - Exportación selectiva: **«Exportar última partida (.txt)»** y **«Exportar historial (.txt)»** agrupado en `--- PARTIDA N [AUT-12P] (K fallos) ---`, más **«Limpiar fallos»** opcional.
2. **Calibración guiada rápida de 30 s (`VoiceCalibrationProfile.kt` + `VoiceCalibrationMode.PIECES_AND_LETTERS`):**
   - 14 ítems (6 piezas + 8 columnas) × 2 repeticiones = **28 tomas** con Vosk + earcon corto de confirmación al completar cada una (0 audio, 0 PII, $0).
   - Aprende alias confusables consistentes y el RMS real promedio; persistido en `filesDir/voice_calibration_profile_v1.tsv` con botón **«Restablecer calibración»**.
   - Integrado en `SpanishChessVoice.kt` únicamente dentro de grupos confusables con una única jugada legal compatible, sin bajar nunca `0.55f / gap 0.15f` entre dos jugadas legales competidoras.
3. **Verificación:** **`170` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease` `0` errores / `0` advertencias**, **`5/5` tests instrumentados Android 17** (`3.868 s`, `SoundPool status=0`, sesiones FIFO `(AUT-12P)`, `FileVoiceCalibrationProfileStore`, `AUT12M_GRAMMAR: 6432 B / 4 ms / 0 ms`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; ejecutar **«Calibrar mi voz (30 s)»**, jugar 2+ partidas seguidas sin limpiar fallos y comprobar exportación de **última partida** vs **historial completo** `(AUT-12P)`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
