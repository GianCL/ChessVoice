# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-13D (Voz base `es_MX-claude-high` + 4 nuevas voces neuronales en español vía `sherpa-onnx v1.13.8`, coste \$0)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-14D | `E:\Proyectos\ChessVoice-AUT14D` (`ef881b0`) | VERIFICADO (intacto) |
| Worktree AUT-13C | `E:\Proyectos\ChessVoice-AUT13C` (`e3fb027`) | VERIFICADO (intacto) |
| **Worktree AUT-13D** | **`E:\Proyectos\ChessVoice-AUT13D`** (`release/reyes-del-ajedrez-1.3-nuevas-voces`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 4 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Comparador TTS Reina | **Base `es_MX-claude-high` + 4 nuevas \$0** (`es_ES-sharvard-medium-f`, `es_ES-carlfm-x_low`, `kokoro-int8-multi-lang-v1_0-em_alex`, `supertonic-3-int8-es-f1`) + respaldo `Android TTS` | VERIFICADO |
| Rivales UI | **Exclusivamente los 30 dinosaurios (`Nivel 1 · 100` → `Nivel 30 · 3000`)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk` | AUT-14B | 139.58 | `75ac5dcdf02a0d5b…` | Etiquetas `100 → 3000`, calibración Bot-vs-Bot, guardia humana `1–12` |
| `ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk` | AUT-14C | 140.17 | `7c8a9d60bbcb42d5…` | 30 avatares reales de dinosaurios WebP (todos mirando a la derecha) |
| `ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk` | AUT-14D | 139.98 | `7dabc565d7d57d90…` | UI 100 % exclusiva de los 30 dinosaurios (`-19` retratos humanos) |
| `ReyesDelAjedrez-1.3-COMPARADOR-VOCES-CANDIDATO.apk` | AUT-13C | 139.98 | `6dc1993c33206d91…` | Comparador de 5 voces (4 descartadas posteriormente en AUT-13D) |
| **`ReyesDelAjedrez-1.3-NUEVAS-VOCES-CANDIDATO.apk`** | **AUT-13D** | **139.99** | **`c63b7b4c383bd745…`** | **Conserva `claude-high`, retira las 4 descartadas, agrega `sharvard-medium-f`, `carlfm-x_low`, `kokoro-em_alex` y `supertonic-3-int8-es-f1`, TXT `(AUT-13D)`** |

---

## 3. Cambios verificados en AUT-13D

1. **Retirada limpia y fallback automático:** eliminadas `es_AR-daniela-high`, `es_ES-davefx-medium`, `es_MX-ald-medium` y `kokoro-int8-multi-lang-v1_0-es`; `NeuralVoiceCatalog.sanitizeVoiceId(...)` y `ChessVoiceController.applyPreferencesToVoice(...)` restablecen automáticamente preferencias obsoletas a `es_MX-claude-high`.
2. **4 nuevas voces neuronales \$0 (licencias abiertas permisivas):** `es_ES-sharvard-medium-f` (Piper CC BY 3.0), `es_ES-carlfm-x_low` (Piper Public Domain, gama baja 27 MB), `kokoro-int8-multi-lang-v1_0-em_alex` (Kokoro-82M Apache-2.0, `sid=29`) y `supertonic-3-int8-es-f1` (Supertonic 3 INT8 MIT, 44.1 kHz, `sid=0`, `lang="es"`). Se excluyó `miro-high` por restricción `CC BY-NC-SA 4.0`.
3. **Backend Supertonic 3 en `sherpa-onnx v1.13.8`:** añadido soporte `OfflineTtsSupertonicModelConfig` + `GenerationConfig(numSteps=5, extra=mapOf("lang" to "es"))` y descarga/SHA-256 multiparte en `NeuralVoicePackManager` sin dependencias ni pesos embebidos.
4. **UI actualizada (`SettingsScreen.kt`):** `es_MX-claude-high` destacada como **«Voz base actual»** y las 4 candidatas debajo con la frase común `"Caballo efe tres. Jaque al rey. Tu turno."`.
5. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores / `0` avisos en archivos AUT-13D** (`54` preexistentes), **`5/5` tests instrumentados Android 17** (`5.087 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `13C → 13D` PASS** (`0` crashes, `2,318 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-NUEVAS-VOCES-CANDIDATO.apk` en el teléfono físico; en **Ajustes → Voz de Reina**, probar y comparar las 4 nuevas voces frente a `es_MX-claude-high` (especialmente latencia real de **Supertonic 3 INT8** en ARM64 y nitidez de **Carlfm Ligera**).
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
