# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-13C (Comparador de 5 voces neuronales en español: 4 Piper + Kokoro-82M INT8 vía `sherpa-onnx v1.13.8`, coste \$0)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-14C | `E:\Proyectos\ChessVoice-AUT14C` (`f2934c3`) | VERIFICADO (intacto) |
| Worktree AUT-14D | `E:\Proyectos\ChessVoice-AUT14D` (`ef881b0`) | VERIFICADO (intacto) |
| **Worktree AUT-13C** | **`E:\Proyectos\ChessVoice-AUT13C`** (`release/reyes-del-ajedrez-1.3-comparador-voces`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 4 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Comparador TTS Reina | **5 voces neuronales \$0 descargables** (`claude-high`, `daniela-high`, `davefx-medium`, `ald-medium`, `kokoro-int8-multi-lang-v1_0-es` `ef_dora`) + respaldo `Android TTS` | VERIFICADO |
| Rivales UI | **Exclusivamente los 30 dinosaurios (`Nivel 1 · 100` → `Nivel 30 · 3000`)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk` | AUT-14B | 139.58 | `75ac5dcdf02a0d5b…` | Etiquetas `100 → 3000`, calibración Bot-vs-Bot, guardia humana `1–12` |
| `ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk` | AUT-14C | 140.17 | `7c8a9d60bbcb42d5…` | 30 avatares reales de dinosaurios WebP (todos mirando a la derecha) |
| `ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk` | AUT-14D | 139.98 | `7dabc565d7d57d90…` | UI 100 % exclusiva de los 30 dinosaurios (`-19` retratos humanos) |
| **`ReyesDelAjedrez-1.3-COMPARADOR-VOCES-CANDIDATO.apk`** | **AUT-13C** | **139.98** | **`6dc1993c33206d91…`** | **Comparador de 5 voces (4 Piper + Kokoro-82M INT8 `ef_dora`), carpetas y caché aisladas por `voiceId`, frase común de prueba, TXT `(AUT-13C)`** |

---

## 3. Cambios verificados en AUT-13C

1. **Catálogo ampliado (`ReinaNeuralTtsContract.kt`):** 5 voces gratuitas (\$0) con URLs, tamaños y SHA-256 reales verificados (`es_MX-claude-high`, `es_AR-daniela-high`, `es_ES-davefx-medium`, `es_MX-ald-medium` y **`kokoro-int8-multi-lang-v1_0-es`** `sid=28`, `lang="es"`).
2. **Backend dual Piper/Kokoro (`SherpaOnnxNeuralSynthesizerBackend.kt`):** soporta `OfflineTtsVitsModelConfig` y `OfflineTtsKokoroModelConfig`, recarga limpia al cambiar de voz, `AudioTrack` con drenado real antes del earcon `120 ms`.
3. **Aislamiento total por voz:** carpetas `filesDir/neural_tts/<voiceId>/`, borrado independiente y `ShortChessPhraseCache` aislado por `voiceId` (`phrase_${voiceId}_${hash}.wav`).
4. **UI comparativa (`SettingsScreen.kt`):** lista con estilo/acento, peso en MB, licencia, estado en vivo y botones **Descargar / Cancelar / Usar / Probar voz / Eliminar** usando la misma frase (`"Caballo efe tres. Jaque al rey. Tu turno."`). Respaldo automático a Android TTS.
5. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores / `0` avisos en archivos AUT-13C** (`54` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`3.883 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `14D → 13C` PASS** (`0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-COMPARADOR-VOCES-CANDIDATO.apk` en el teléfono físico; en **Ajustes → Voz de Reina**, descargar y comparar con **«Probar voz»** las 5 voces neuronales, elegir la ganadora y luego retirar las demás en una fase de limpieza.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
