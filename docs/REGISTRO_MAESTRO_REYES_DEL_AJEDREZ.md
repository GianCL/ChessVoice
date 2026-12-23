# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-13E (Supertonic 3 Femenina F1 única + serialización voz/motor + suavizado SFX)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-14E | `E:\Proyectos\ChessVoice-AUT14E` (`609ed29`) | VERIFICADO (intacto) |
| **Worktree AUT-13E** | **`E:\Proyectos\ChessVoice-AUT13E`** (`release/reyes-del-ajedrez-1.3-supertonic-fluidez`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 6 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Voz neuronal Reina | **Única: `supertonic-3-int8-es-f1` (44.1 kHz, MIT, `THREAD_PRIORITY_AUDIO`, buffer `3x`)** + respaldo `Android TTS` + serialización `half-duplex` voz→motor (`100 ms`) y SFX→voz (`95 ms`) | VERIFICADO |
| Rivales UI | **Los 30 dinosaurios seleccionables y fieles al motor (`1..30`, incl. `27 Mosasaurus`, `28 Quetzalcoatlus`, `29 Indoraptor`, `30 Indominus Rex`)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-SOLO-DINOSAURIOS-CANDIDATO.apk` | AUT-14D | 139.98 | `7dabc565d7d57d90…` | UI 100 % exclusiva de los 30 dinosaurios (`-19` retratos humanos) |
| `ReyesDelAjedrez-1.3-COMPARADOR-VOCES-CANDIDATO.apk` | AUT-13C | 139.98 | `6dc1993c33206d91…` | Comparador de 5 voces (retirado) |
| `ReyesDelAjedrez-1.3-NUEVAS-VOCES-CANDIDATO.apk` | AUT-13D | 139.99 | `c63b7b4c383bd745…` | Comparador con Supertonic 3 F1 |
| `ReyesDelAjedrez-1.3-FIX-NIVEL-30-CANDIDATO.apk` | AUT-14E | 139.99 | `5cdac69c1e0fc494…` | Corrige colapso a nivel 26 (T-Rex): niveles `1..30` exactos hasta el motor |
| **`ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk`** | **AUT-13E** | **139.99** | **`60d92b2f61621ac9…`** | **Solo `supertonic-3-int8-es-f1`, serialización voz↔motor (`100 ms`), `THREAD_PRIORITY_AUDIO` + buffer `3x`, SFX→voz (`95 ms`), caché `captura`, TXT `(AUT-13E)`** |

---

## 3. Cambios verificados en AUT-13E

1. **Voz neuronal única:** conservada solo `supertonic-3-int8-es-f1` (`MIT`, `44.1 kHz`), retiradas las 4 restantes (`claude-high`, `sharvard-medium-f`, `carlfm-x_low`, `kokoro-em_alex`), `STALE_VOICE_REFS: 0`, redirección automática vía `sanitizeVoiceId(...)`.
2. **Fluidez de audio:** hilo `reina-sherpa-tts` en `THREAD_PRIORITY_AUDIO` + `AudioTrack` `3x minBuf` (`>= 24 KB` a `44.1 kHz`), `awaitSpeechIdle(100 ms)` antes de `search/go` en `triggerEngineMove()`, y separación `95 ms` entre `SoundPool` y voz.
3. **Verificación:** **`182` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores / `0` avisos en archivos AUT-13E** (`54` preexistentes), **`5/5` tests instrumentados Android 17** (`6.626 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `14E → 13E` PASS** (`0` crashes, `2,066 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk` en el Redmi Note 10 Pro y validar voz sin entrecortes, SFX limpios y caché instantánea con **Supertonic 3 Femenina F1**.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
