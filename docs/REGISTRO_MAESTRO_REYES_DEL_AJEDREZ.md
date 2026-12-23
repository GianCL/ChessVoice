# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-14D (UI exclusiva de los 30 dinosaurios · 0 personajes/retratos humanos)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-14B | `E:\Proyectos\ChessVoice-AUT14B` (`1a3d5aa`) | VERIFICADO (intacto) |
| Worktree AUT-14C | `E:\Proyectos\ChessVoice-AUT14C` (`f2934c3`) | VERIFICADO (intacto) |
| **Worktree AUT-14D** | **`E:\Proyectos\ChessVoice-AUT14D`** (`release/reyes-del-ajedrez-1.3-solo-dinosaurios`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 3 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (respaldo) + `SherpaOnnxNeuralSynthesizerBackend` (`sherpa-onnx` v1.13.8, `16 KiB` ELF, `es_MX-claude-high` descargable) | VERIFICADO |
| Rivales UI | **Exclusivamente los 30 dinosaurios (`Nivel 1 · 100 — Dino Bebé` → `Nivel 30 · 3000 — Indominus Rex`)** · `0` retratos/nombres humanos | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-NIVELES-REPERTORIOS-CANDIDATO.apk` | AUT-14 | 139.58 | `24c9d6f3bb9f3997…` | Curva de 30 niveles (`400 → 3190 Elo`) + `repertoires_v1.db` `rev=2` (`229` líneas, `16` guías) |
| `ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk` | AUT-14B | 139.58 | `75ac5dcdf02a0d5b…` | Etiquetas `100 → 3000`, calibración Bot-vs-Bot, guardia humana `1–12` |
| `ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk` | AUT-14C | 140.17 | `7c8a9d60bbcb42d5…` | 30 avatares reales de dinosaurios WebP (`605.1 KiB`, todos mirando a la derecha) |
| **`ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk`** | **AUT-14D** | **139.98** | **`7dabc565d7d57d90…`** | **UI 100 % exclusiva de los 30 dinosaurios (`0` humanos en UI/TTS/historial), `-19` retratos `portrait_*.webp` eliminados, `lintRelease` avisos `74 → 54`, TXT `(AUT-14D)`** |

---

## 3. Cambios verificados en AUT-14D

1. **Eliminación total de avatares y nombres humanos en UI (`REMAINING_HUMAN_HITS: 0`):** `OpponentPortrait` en `ChessVoiceSharedComponents.kt` delega directamente a `DinosaurAvatar`; eliminada `personalityPortraitRes` y eliminados los **19 archivos `app/src/main/res/drawable/portrait_*.webp`** (~203 KiB).
2. **`OpponentsScreen.kt` exclusivo de los 30 dinosaurios:** muestra `Nivel 1 · 100 — Dino Bebé` hasta `Nivel 30 · 3000 — Indominus Rex` con buscador y filtros (`Todos / Iniciación / Aficionado / Club / Avanzado / Maestro`).
3. **Todas las pantallas y textos sincronizados:** `MatchSetupScreen`, `GameScreen`, `PhysicalBoardScreen`, `BlindfoldGameScreen`, `MainMenuScreen`, `HistoryAnalysisScreen`, `LearnScreen`, `StatsScreen`, `NewGameProtectionDialog`, `VoiceMatchForegroundService` y `ChessVoiceController` usan únicamente el nombre y avatar del dinosaurio correspondiente. `core-personalities` permanece intacto para las regresiones numéricas de `Stockfish`/`Rodent`.
4. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos; `0` avisos en `DinosaurAvatar.kt`), **`5/5` tests instrumentados Android 17** (`4.654 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `14C → 14D` PASS** (`0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `APK_WEBP_COUNT: 54` (`-19`), `FORBIDDEN_OR_PORTRAIT: []`.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk` en **Xiaomi M2101K6G** y **Samsung Galaxy A12**; recorrer *Oponentes dinosaurio* (30 entradas), *Jugar*, *Partida*, *Tablero físico*, *A ciegas*, *Historial* y *Estadísticas* confirmando **0 humanos**, voz neuronal `es_MX-claude-high` y cabecera `(AUT-14D)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
