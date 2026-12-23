# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-14 (Curva de 30 niveles y repertorios offline `repertoires_v1.db` rev 2 · coste \$0)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-13 | `E:\Proyectos\ChessVoice-AUT13` (`18646f9`) | VERIFICADO (intacto) |
| Worktree AUT-13B | `E:\Proyectos\ChessVoice-AUT13B` (`193f0c7`) | VERIFICADO (intacto) |
| **Worktree AUT-14** | **`E:\Proyectos\ChessVoice-AUT14`** (`release/reyes-del-ajedrez-1.3-niveles-repertorios`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 3 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (respaldo) + `SherpaOnnxNeuralSynthesizerBackend` (`sherpa-onnx` v1.13.8, `16 KiB` ELF, `es_MX-claude-high` descargable) | VERIFICADO |
| Niveles y repertorios | **30 niveles calibrados (`400 → 3190 Elo`)** + `repertoires_v1.db` **`rev=2`** (`6` libros, `19` perfiles, **`229` líneas**, **`16` guías**) | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-CALIBRACION-V2-CANDIDATO.apk` | AUT-12Q | 123.20 | `0622abdca3dd250e…` | Calibración pura `28` pasos (`184 B / 1 ms`), **`27/28 (96.4 %)`** real |
| `ReyesDelAjedrez-1.2-VOZ-COMPLETA-CANDIDATO.apk` | AUT-12R | 123.20 | `6a8c127b8e7bc3b7…` | Earcon «listo para hablar» (`120 ms`), fix estricto de «por» |
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-CANDIDATO.apk` | AUT-13 | 123.20 | `71356de0c0ebaa45…` | Arquitectura `ReinaSpeechEngine` + `NeuralVoicePackManager` + respaldo |
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-ACTIVA-CANDIDATO.apk` | AUT-13B | 139.56 | `8287f74d61a05dd7…` | Backend nativo `sherpa-onnx` v1.13.8 (`6/6` `.so` `arm64-v8a` en `0x4000`) |
| **`ReyesDelAjedrez-1.3-NIVELES-REPERTORIOS-CANDIDATO.apk`** | **AUT-14** | **139.58** | **`24c9d6f3bb9f3997…`** | **Curva monótona de 30 niveles (`DifficultyCurve30.kt`, `400 → 3190 Elo`), `repertoires_v1.db` `rev=2` (`229` líneas + `16` guías de las 8 aperturas esenciales), explorador offline en `Aprender`, TXT `(AUT-14)`** |

---

## 3. Cambios verificados en AUT-14

1. **Curva progresiva de 30 niveles (`DifficultyCurve30.kt`):** `approximateElo` estrictamente creciente (`400 → 3190`), `skillLevel` no decreciente (`0 → 20`), `uciLimitStrengthElo` nulo en `1..10`, creciente `1320 → 2950` en `11..29`, y nulo (fuerza máxima) en `30`; `moveTimeMs` creciente (`120 → 1200 ms`); `softmaxTemperatureCp` no creciente (`260.0 → 0.0`); etiquetas en español (`Nivel X · Bloque (~Elo Elo)`). Integrado con slider en `MatchSetupScreen.kt` (preservando `DifficultyLevel` y las 19 personalidades).
2. **`repertoires_v1.db` `rev=2` (`65,536 B`) + espejo TSV:** `12` repertorios (`6` libros incl. `book_child_basic`), `38` asignaciones (`19` perfiles completos), **`229` líneas** (vs `184` previas), `24` preferencias y **`16` guías** (`opening_guide`) cubriendo **Italiana, Española/Ruy López, Siciliana, Francesa, Caro-Kann, Gambito de Dama, India de Rey y Londres**. Validado 100 % con `python-chess` y con **`core-chess`** (`Aut14LevelsAndRepertoiresTest`).
3. **UI de Aprendizaje y diagnóstico:** módulo `OPENING_REPERTOIRES` activado (`operational = true`) en `LearningModuleRegistry`, explorador interactivo con búsqueda y filtros (`Todas` / `Blancas` / `Negras`) en `LearnScreen.kt`, cabeceras `.txt` y `BUILD_TAG` actualizadas a **`AUT-14`**.
4. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos, incl. `Aut14LevelsAndRepertoiresTest` 2/2, `Aut12eStrengthRegressionTest` 2/2, `Aut13NeuralTtsTest` 3/3, `Aut12rReadyCueAndAnnounceFixTest` 3/3 y `VoiceBenchmarkCorpusTest` 6/6), **`lintRelease`: `0` errores** (`73` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`5.188 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `13B → 14` PASS** (`0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` librerías prohibidas / `.onnx`.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-NIVELES-REPERTORIOS-CANDIDATO.apk` en **Xiaomi M2101K6G** y **Samsung Galaxy A12**; probar el slider de **30 niveles** en *Jugar*, el explorador **Repertorios y aperturas (offline)** en *Aprender*, la voz neuronal `es_MX-claude-high` en *Ajustes → Voz de Reina* y la cabecera `(AUT-14)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
