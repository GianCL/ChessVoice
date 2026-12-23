# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-14E (Fix bloqueo nivel 26 → desbloqueo real 27–30 + voz base `es_MX-claude-high` y 4 nuevas voces)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-13D | `E:\Proyectos\ChessVoice-AUT13D` (`37c34dd`) | VERIFICADO (intacto) |
| **Worktree AUT-14E** | **`E:\Proyectos\ChessVoice-AUT14E`** (`release/reyes-del-ajedrez-1.3-fix-nivel-30`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 5 ms` partida · `184 B / 2 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Comparador TTS Reina | **Base `es_MX-claude-high` + 4 nuevas \$0** (`es_ES-sharvard-medium-f`, `es_ES-carlfm-x_low`, `kokoro-int8-multi-lang-v1_0-em_alex`, `supertonic-3-int8-es-f1`) + respaldo `Android TTS` | VERIFICADO |
| Rivales UI | **Los 30 dinosaurios seleccionables y fieles al motor (`1..30`, incl. `27 Mosasaurus`, `28 Quetzalcoatlus`, `29 Indoraptor`, `30 Indominus Rex`)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk` | AUT-14C | 140.17 | `7c8a9d60bbcb42d5…` | 30 avatares reales de dinosaurios WebP (todos mirando a la derecha) |
| `ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk` | AUT-14D | 139.98 | `7dabc565d7d57d90…` | UI 100 % exclusiva de los 30 dinosaurios (`-19` retratos humanos) |
| `ReyesDelAjedrez-1.3-COMPARADOR-VOCES-CANDIDATO.apk` | AUT-13C | 139.98 | `6dc1993c33206d91…` | Comparador de 5 voces (4 descartadas posteriormente en AUT-13D) |
| `ReyesDelAjedrez-1.3-NUEVAS-VOCES-CANDIDATO.apk` | AUT-13D | 139.99 | `c63b7b4c383bd745…` | Conserva `claude-high`, agrega 4 nuevas voces neuronales |
| **`ReyesDelAjedrez-1.3-FIX-NIVEL-30-CANDIDATO.apk`** | **AUT-14E** | **139.99** | **`5cdac69c1e0fc494…`** | **Corrige colapso a nivel 26 (T-Rex): `selectedLevel` exacto en UI, persistencia y motor (`27–30` desbloqueados), TXT `(AUT-14E)`** |

---

## 3. Cambios verificados en AUT-14E

1. **Causa raíz corregida:** los niveles `26..30` compartían `"maestro"` (`targetElo = 2700`), y `closestForElo(2700)` siempre devolvía **Nivel 26 (`2660`)**.
2. **Propagación exacta `1..30`:** añadido `selectedLevel: Int?` en `NewGameConfig` / `ActiveSessionSnapshot`, `GameUiState.difficultyTier`, `DifficultyTier30.toPersonalityProfile(base)` (niveles `26..30` sobre `STOCKFISH_ID` sin `searchNodesBudget`, nivel `30` a fuerza máxima sin `UCI_Elo`), y `resolveDifficultyTier(...)`.
3. **Verificación:** **`182` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`12.456 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `13D → 14E` PASS** (`0` crashes, `2,209 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-FIX-NIVEL-30-CANDIDATO.apk` en el Redmi Note 10 Pro y verificar selección/partida contra niveles **27–30** (incluyendo **Indominus Rex 30**) + comparar las 4 nuevas voces frente a `es_MX-claude-high`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
