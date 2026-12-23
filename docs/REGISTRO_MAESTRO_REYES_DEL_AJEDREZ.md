# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12M (Reporte automático de fallos exportable a TXT, peones a1–h8, columna g, VAD ágil y «Repite.» inmediato)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12J | `E:\Proyectos\ChessVoice-AUT12J` (`f64e069`) | VERIFICADO (intacto) |
| Worktree AUT-12K | `E:\Proyectos\ChessVoice-AUT12K` (`24f75d4`) | VERIFICADO (intacto) |
| Worktree AUT-12L | `E:\Proyectos\ChessVoice-AUT12L` (`3c24b8c`) | VERIFICADO (intacto) |
| **Worktree AUT-12M** | **`E:\Proyectos\ChessVoice-AUT12M`** (`release/reyes-del-ajedrez-1.2-voice-reporte-peones-g`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B`, `compile = 3 ms`, `reset = 0 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12M) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NATURAL-CANDIDATO.apk` | AUT-12F | 123.12 | (en informe 12F) | Voz directa breve, `Nueva partida`, `Ver/Ocultar posición`, FGS mic |
| `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-R2-CANDIDATO.apk` | AUT-12G | 123.13 | (en informe 12G) | 7 correcciones pantalla apagada + capturas naturales |
| `ReyesDelAjedrez-1.2-VOZ-ADAPTATIVA-CANDIDATO.apk` | AUT-12H | 123.14 | (en informe 12H) | VAD vocal corta, inteligencia contextual, permisos adaptativos |
| `ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk` | AUT-12I | 138.87 | `473eb8c931823bf8…` | Benchmark experimental Moonshine vs Vosk + trazas TXT |
| `ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk` | AUT-12J | 123.17 | `f3651a1d9b290e6b…` | Sin Moonshine/ONNX (−15.70 MiB), `«repite jugada»`, UI sin solapamiento |
| `ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk` | AUT-12K | 123.17 | `e5d5b96146cb2d5c…` | Fix real `e3 → c2c3`, inferencia determinista `<pieza> <fila/col>` |
| `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` | AUT-12L | 123.17 | `1afbb1ac33580235…` | Notaciones universales (`dxc6`, `de por ce seis`, coronaciones, `cero cero`), `5,892 B / 3 ms`, TXT `(AUT-12L)` |
| `ReyesDelAjedrez-1.2-VOZ-PEONES-G-CANDIDATO.apk` | AUT-12M (base) | 123.17 | `9c78d9d6afa81390…` | VAD ágil (`240/360 ms`), refuerzo `a–h` / columna `g`, consenso N-best, `«Repite.»` inmediato |
| **`ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk`** | **AUT-12M (final)** | **123.18** | **`9f78b5ed851202f7…`** | **+ Registro persistente automático `VoiceFailureReportLog` (máx. 200, sin audio/PII) exportable a `.txt` y limpiable desde Ajustes y Laboratorio de voz, `vadMs/decMs/totMs`, `164/164` JVM, `5/5` instrumentadas** |

---

## 3. Cambios verificados en AUT-12M

1. **Registro automático persistente de fallos de voz (`VoiceFailureReportLog`):**
   - Persistido asíncronamente en `filesDir/voice_failures_v1.tsv` (buffer circular máx. 200 eventos, ~40 KB, formato TSV escapado sin dependencias externas, 0 audio, 0 PII, 0 envíos a internet).
   - Registra exclusivamente fallos (`Repite`, `No reconocida`, `Ambigua`) en partidas (`Tablero físico`, `A ciegas`, `Tablero digital`) y `Laboratorio`, con timestamp, modalidad, estado de pantalla, FEN, texto crudo y normalizado, N-best con confianzas, motivo exacto (incluido `(silencio digital)` cuando aplica) y latencias `vadMs`, `decMs`, `totMs`. Las jugadas exitosas **no** contaminan el reporte.
   - Integrado en **`SettingsScreen.kt`** (tarjeta «Diagnóstico de voz y permisos») y **`VoiceLabScreen.kt`**: muestra `Fallos registrados: N`, **«Exportar reporte de fallos (.txt)»** (`Intent.ACTION_SEND`) y **«Limpiar fallos»**.
2. **VAD más ágil para peones cortos (`HighPrecisionVoskAudioEngine.kt`):** `fastHangoverMs` `290 → 240 ms`, `normalHangoverMs` `460 → 360 ms`, sondeo JNI `160 → 140 ms` (~7 Hz), `isCompleteShortPawnSquare` y exposición de `lastVadDurationMs`.
3. **Refuerzo `a–h` y columna `g` (`SpanishChessVoice.kt`, `NaturalChessIntentResolver.kt`):** variantes `a/ah/ha`, `b/be/ve`, `c/ce/se`, `d/de`, `e/eh/he`, `f/efe`, `g/ge/je/jota`, `h/hache/ache`, grupo confusable `setOf(6, 5)` (`ge/je` vs `efe`), frases y capturas de columna `g` (`ge/je tres/cuatro/cinco/seis`, `peón ge tres/cuatro`, `ge/je por efe seis`, `ge equis efe seis`, `ge por hache seis`, `caballo ge tres`, `alfil ge cinco`, `dama ge cuatro`, `torre ge uno`) y pares `"je"`.
4. **Consenso N-best y `«Repite.»` inmediato en `DIRECT_MODE`:** rutas `1b)` y fallback resuelven jugadas legales inequívocas con `gap >= 0.15f && ((agreeing >= 2 && best.value >= 0.55f) || best.value >= 0.60f)` sin bajar `0.55f / gap 0.15f`; en `DIRECT_MODE`, `NeedsConfirmation`, `needsGuard` y `Unrecognized` muestran y pronuncian únicamente **`«Repite.»`**.
5. **Cabeceras TXT `(AUT-12M)`:** actualizadas en `VoicePipelineDiagnosticsLog.kt`, `VoiceFailureReportLog.kt` y asuntos de exportación en `ChessVoiceController.kt`.
6. **Pruebas y verificación:** **`164` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease` `0` errores / `0` advertencias**, **`5/5` tests instrumentados Android 17** (`OK (5 tests)`, `3.398 s`), gramática Vosk **`6,432 B` / `3 ms` compile / `0 ms` reset**, APK `129,160,302 B` (`123.18 MiB`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas, upgrade `12L → 12M` limpio sin crashes.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk` en **Redmi Note 10 Pro** y **Samsung Galaxy A12 (3 GB)**; probar peones cortos, columna `g`, respuesta `«Repite.»` en `DIRECT_MODE`, y exportar el reporte `.txt` de fallos desde Ajustes o Laboratorio de voz para analizar cualquier error real.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
