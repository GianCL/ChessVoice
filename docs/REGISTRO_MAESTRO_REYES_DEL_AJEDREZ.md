# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-14B (Etiquetas `100 → 3000`, calibración Bot-vs-Bot y errores humanos en niveles 1–12 · coste \$0)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-13B | `E:\Proyectos\ChessVoice-AUT13B` (`193f0c7`) | VERIFICADO (intacto) |
| Worktree AUT-14 | `E:\Proyectos\ChessVoice-AUT14` (`21ace92`) | VERIFICADO (intacto) |
| **Worktree AUT-14B** | **`E:\Proyectos\ChessVoice-AUT14B`** (`release/reyes-del-ajedrez-1.3-niveles-calibrados`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 4 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (respaldo) + `SherpaOnnxNeuralSynthesizerBackend` (`sherpa-onnx` v1.13.8, `16 KiB` ELF, `es_MX-claude-high` descargable) | VERIFICADO |
| Niveles y repertorios | **30 niveles (`Nivel 1 · 100` → `Nivel 30 · 3000` sobre `~400 → ~3190 Elo`)** calibrados Bot-vs-Bot + `repertoires_v1.db` **`rev=2`** (`229` líneas, `16` guías) | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-CANDIDATO.apk` | AUT-13 | 123.20 | `71356de0c0ebaa45…` | Arquitectura `ReinaSpeechEngine` + `NeuralVoicePackManager` + respaldo |
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-ACTIVA-CANDIDATO.apk` | AUT-13B | 139.56 | `8287f74d61a05dd7…` | Backend nativo `sherpa-onnx` v1.13.8 (`6/6` `.so` `arm64-v8a` en `0x4000`) |
| `ReyesDelAjedrez-1.3-NIVELES-REPERTORIOS-CANDIDATO.apk` | AUT-14 | 139.58 | `24c9d6f3bb9f3997…` | Curva de 30 niveles (`400 → 3190 Elo`) + `repertoires_v1.db` `rev=2` (`229` líneas, `16` guías) |
| **`ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk`** | **AUT-14B** | **139.58** | **`75ac5dcdf02a0d5b…`** | **Etiquetas visuales `100 → 3000`, calibración real Bot-vs-Bot (`L08` `100% → 41.7%` vs `1320`), `maxBlunderDropCp` humano en `DifficultyMoveSelector`, TXT `(AUT-14B)`** |

---

## 3. Cambios verificados en AUT-14B

1. **Separación visual vs interna (`DifficultyCurve30.kt` + `MatchSetupScreen.kt`):** `displayElo = level * 100` (`100, 200, ..., 3000`), `displayLabel = "Nivel X · Y"` (`Nivel 1 · 100` hasta `Nivel 30 · 3000`) y nota discreta de categoría en español (`Iniciación`, `Escolar`, `Club`, `Avanzado`, `Maestro`), conservando `approximateElo` (`~400 → ~3190`) como curva interna real.
2. **Calibración Bot-vs-Bot en PC (`scripts/calibrate_levels_30.py`, coste \$0):** torneo real con `stockfish19.exe` frente a anclas `UCI_Elo = 1320, 1600, 2000, 2400, 2800`. Detectó que `depth=2..3` en niveles 1–8 hacía que `L08` superara a `1320` (`4–0`, `~1872 Elo`). Se recalibró a **`depth=1`** en niveles `1–7` y **`temp = 420 → 145 cp`** en `1–10`. Retest (`6` partidas c/u vs `1320`): `L08` bajó a **`41.7 % (~1262 Elo)`**, `L04` a **`8.3 % (~903 Elo)`** y `L01` obtuvo **`0` victorias**.
3. **Errores más humanos (`DifficultyAndUci.kt`):** `DifficultyMoveSelector` incorpora `maxBlunderDropCp` (`650 → 120 cp`) y `obviousTacticGuardCp` (`280 cp` en niveles `6–12`) para evitar cuelgues absurdos y mates/recapturas obvias omitidas.
4. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores y `0` avisos en archivos AUT-14B** (`73` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`5.014 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `14 → 14B` PASS** (`0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` librerías prohibidas / `.onnx`.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk` en **Xiaomi M2101K6G** y **Samsung Galaxy A12**; validar el slider **`Nivel 1 · 100` → `Nivel 30 · 3000`**, la sensación real de dificultad en niveles `1–12`, el explorador de aperturas offline, `es_MX-claude-high` y la cabecera `(AUT-14B)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
