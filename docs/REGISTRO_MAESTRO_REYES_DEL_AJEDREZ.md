# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-18 (Profesor de ajedrez con IA 100 % offline + pistas 3 niveles + explicación de errores + CoachProgressStore + Supertonic 3 F1)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-16 | `E:\Proyectos\ChessVoice-AUT16` (`ddc2eb9`) | VERIFICADO (intacto) |
| Worktree AUT-17 | `E:\Proyectos\ChessVoice-AUT17` (`f685d26`) | VERIFICADO (intacto) |
| **Worktree AUT-18** | **`E:\Proyectos\ChessVoice-AUT18`** (`release/reyes-del-ajedrez-1.3-profesor-ia`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,536 B / 4 ms` partida · `184 B / 2 ms` calibración) | VERIFICADO |
| Voz neuronal Reina | **Única: `supertonic-3-int8-es-f1` (44.1 kHz, MIT, `THREAD_PRIORITY_AUDIO`, buffer `3x`)** + serialización `half-duplex` | VERIFICADO |
| Libros de aperturas | **`gm2001.bin` (`20–30`) + `rodent.bin` (`7–19`) + `repertoires_v1.db rev=2` (`1–6` y Aprender)** | VERIFICADO |
| Revisión post-juego | **`GameReviewAnalyzer` (10 categorías `!!`..`×`, Precisión %, gráfica interactiva, badge en tablero, lectura Reina y PGN anotado)** | VERIFICADO |
| Profesor IA offline | **`ChessCoachEngine` (explicación determinista, pistas 3 niveles, recomendaciones) + `CoachProgressStore` (`coach_progress_v1.json`)** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk` | AUT-13E | 139.99 | `60d92b2f61621ac9…` | Solo `supertonic-3-int8-es-f1`, serialización voz↔motor |
| `ReyesDelAjedrez-1.3-PULIDO-PARTIDA-CANDIDATO.apk` | AUT-15 | 139.99 | `df4a33df97ef8328…` | Desambiguación hablada (`Tfe1`), `FLAG_KEEP_SCREEN_ON`, voz «peón al paso» |
| `ReyesDelAjedrez-1.3-CALIBRACION-LIBROS-CANDIDATO.apk` | AUT-16 | 141.92 | `4dc430b59061255c…` | Fuerza real Nivel 30 (`2T/64MB/1200ms`, +156 % nodos), `rodent.bin` + `gm2001.bin` |
| `ReyesDelAjedrez-1.3-ANALISIS-INTELIGENTE-CANDIDATO.apk` | AUT-17 | 141.93 | `1c4d39d8b254f754…` | Análisis estilo Chess.com (`!!`..`×`), Precisión %, gráfica interactiva, PGN anotado, Reina, TXT `(AUT-17)` |
| **`ReyesDelAjedrez-1.3-PROFESOR-IA-CANDIDATO.apk`** | **AUT-18** | **141.95** | **`c2fd89bc6550ff90…`** | **Profesor IA 100 % offline, pistas 3 niveles, explicación de errores + comprensión, `CoachProgressStore`, TXT `(AUT-18)`** |

---

## 3. Cambios verificados en AUT-18

1. **Motor `ChessCoachEngine.kt` (`core-engine`):** detección de fase y motivo real (`MISSED_MATE`, `ALLOWED_MATE`, `HANGING_PIECE`, `MISSED_CAPTURE`, `KING_SAFETY`, `DEVELOPMENT_CENTER`, `ENDGAME_TECHNIQUE`, `POSITIONAL_LOSS`), validación legal estricta de mejores jugadas, pistas progresivas de 3 niveles (`1/3 Idea` → `2/3 Pieza/Zona` → `3/3 Jugada exacta`) y recomendaciones de dinosaurio y repertorio.
2. **Persistencia `CoachProgressStore.kt` (`core-data`):** almacenamiento local atómico e idempotente por `gameId` de precisión por fase, errores, motivos y tendencia reciente.
3. **UI y voz:** botones «Explicar con Profesor» y «Escuchar» (`Supertonic 3 F1`) en `HistoryAnalysisScreen`, tarjeta «Profesor de ajedrez (offline)» en `LearnScreen`, y botón «Pista» progresivo en 3 pasos en `GameScreen`.
4. **Verificación:** **`192` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos preexistentes), **`9/9` tests instrumentados Android 17** (`4.284 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `17 → 18` PASS** (`0` crashes, `2,568 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos `.onnx` embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-PROFESOR-IA-CANDIDATO.apk` en el Redmi Note 10 Pro y probar pistas 1/3 → 2/3 → 3/3 en partida, «Explicar con Profesor» y «Escuchar» en Análisis, y la tarjeta del Profesor en Aprender.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
