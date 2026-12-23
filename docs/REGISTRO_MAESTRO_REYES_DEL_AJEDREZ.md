# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12O (Filtrado legal en consenso N-best para grupos confusables y variante «che» → h)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12M | `E:\Proyectos\ChessVoice-AUT12M` (`75f8485`) | VERIFICADO (intacto) |
| Worktree AUT-12N | `E:\Proyectos\ChessVoice-AUT12N` (`bfa2c46`) | VERIFICADO (intacto) |
| **Worktree AUT-12O** | **`E:\Proyectos\ChessVoice-AUT12O`** (`release/reyes-del-ajedrez-1.2-voice-nbest-legal`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B`, `compile = 4 ms`, `reset = 1 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12O) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk` | AUT-12K | 123.17 | `e5d5b96146cb2d5c…` | Fix real `e3 → c2c3`, inferencia determinista `<pieza> <fila/col>` |
| `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` | AUT-12L | 123.17 | `1afbb1ac33580235…` | Notaciones universales (`dxc6`, `de por ce seis`, coronaciones, `cero cero`), `5,892 B / 3 ms` |
| `ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk` | AUT-12M | 123.18 | `9f78b5ed851202f7…` | `VoiceFailureReportLog` (máx. 200, sin audio/PII) exportable a `.txt`, VAD `240/360 ms`, columna `g` |
| `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` | AUT-12N | 123.18 | `11ce14a931f25042…` | Earcon sintetizado `voice_repeat_cue.wav` (`180 ms`, `5,804 B`), `VoiceCuePlayer`, guardia `250 ms` |
| **`ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk`** | **AUT-12O** | **123.19** | **`51b307ae3b981c12…`** | **Filtrado legal determinista en consenso N-best (`d`↔`b`/`v`, `g`/`j`↔`c`/`s`, `h`/`che`↔`c`/`s`), prioridad de peón frente a fallback de pieza en N-best disperso, `"che" → h`, TXT `(AUT-12O)`, `6/6` eventos reales del M2101K6G resueltos** |

---

## 3. Cambios verificados en AUT-12O

1. **Filtrado legal en consenso N-best (`SpanishChessVoice.kt`):**
   - Grupo confusable añadido: `setOf(6, 2)` (`ge`/`je` vs `ce`/`se`).
   - En `aggregateMoveConfidenceMass`: las hipótesis ilegales en grupos confusables solo transfieren masa si en la propia lista N-best existe **exactamente una** jugada legal compatible (misma pieza, captura, fila y columna confusable).
   - En `parseWithAlternatives`: promoción segura desde hipótesis #1 ilegal solo cuando el N-best es disperso (`top.confidence < 0.55f`), conservando `NeedsConfirmation` en errores claros de alta confianza (`conf_nbest_illegal_vs_confusable`).
   - Prioridad de peón frente a fallback de pieza (`anyPieceRes`): si una casilla desnuda como `"ce tres"` solo resolvió a dama (`h8c3`) mientras `"ge tres"` / `"je tres"` es la única jugada legal de peón confusable (`g2g3`) en N-best disperso (`< 0.55f`), resuelve `g2g3` (tanto cuando `"ce tres"` es top-1 como en `findCloseConfusableLegalMove` cuando `"ge tres"` es top-1).
2. **Variante `"che"` para columna `h` (`FILE_MAP`):** añadida `"che" to 7` en `SpanishChessVoice.kt` y `NaturalChessIntentResolver.kt`.
3. **Cabeceras TXT `(AUT-12O)`:** actualizadas en `VoicePipelineDiagnosticsLog.kt`, `VoiceFailureReportLog.kt` y `ChessVoiceController.kt`.
4. **Verificación:** **`168` tests JVM** (`0` fallos, `0` errores, `3` omitidos), incluidos **`6/6` eventos reales exactos del Xiaomi M2101K6G** (`c4d5`, `f7d6`, `f4d6`, `g2g3`, `g2g3`, `h2h4`) + pruebas negativas (`c3` vs `g3`, `Bxb5` vs `Bxd5`, `dama por peón`) + **`VoiceBenchmarkCorpusTest` `125/125`**; **`lintRelease` `0` errores / `0` advertencias**; **`5/5` tests instrumentados Android 17** (`3.611 s`, `SoundPool status=0`, `AUT12M_GRAMMAR: 6432 B / 4 ms compile / 1 ms reset`); `zipalign -c -P 16 4` PASS; `5/5` `.so` `arm64-v8a` a `0x4000`; `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-FINAL-CANDIDATO.apk` en **Xiaomi M2101K6G (Redmi Note 10 Pro)** y **Samsung Galaxy A12 (3 GB)**; confirmar en partida real los 3 patrones (`d` vs `b`/`v`, `g`/`j` vs `c`/`s`, `h`/`che`), el earcon corto de `180 ms` y la cabecera `(AUT-12O)` en el TXT exportado.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
