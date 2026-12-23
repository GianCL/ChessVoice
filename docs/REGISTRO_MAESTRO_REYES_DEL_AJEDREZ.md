# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-15 (Desambiguación hablada `Tfe1`, pantalla siempre encendida y captura «peón al paso»)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-13E | `E:\Proyectos\ChessVoice-AUT13E` (`8029160`) | VERIFICADO (intacto) |
| **Worktree AUT-15** | **`E:\Proyectos\ChessVoice-AUT15`** (`release/reyes-del-ajedrez-1.3-pulido-partida`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,536 B / 3 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| Voz neuronal Reina | **Única: `supertonic-3-int8-es-f1` (44.1 kHz, MIT, `THREAD_PRIORITY_AUDIO`, buffer `3x`)** + respaldo `Android TTS` + serialización `half-duplex` voz→motor (`100 ms`) y SFX→voz (`95 ms`) | VERIFICADO |
| Rivales UI | **Los 30 dinosaurios seleccionables y fieles al motor (`1..30`, incl. `27 Mosasaurus`, `28 Quetzalcoatlus`, `29 Indoraptor`, `30 Indominus Rex`)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-NUEVAS-VOCES-CANDIDATO.apk` | AUT-13D | 139.99 | `c63b7b4c383bd745…` | Comparador con Supertonic 3 F1 |
| `ReyesDelAjedrez-1.3-FIX-NIVEL-30-CANDIDATO.apk` | AUT-14E | 139.99 | `5cdac69c1e0fc494…` | Corrige colapso a nivel 26 (T-Rex): niveles `1..30` exactos hasta el motor |
| `ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk` | AUT-13E | 139.99 | `60d92b2f61621ac9…` | Solo `supertonic-3-int8-es-f1`, serialización voz↔motor, `THREAD_PRIORITY_AUDIO` |
| **`ReyesDelAjedrez-1.3-PULIDO-PARTIDA-CANDIDATO.apk`** | **AUT-15** | **139.99** | **`df4a33df97ef8328…`** | **Desambiguación hablada (`Tfe1`/`Cbd2`/`T1e3`), `FLAG_KEEP_SCREEN_ON`, voz «peón al paso», TXT `(AUT-15)`** |

---

## 3. Cambios verificados en AUT-15

1. **Desambiguación hablada (`SpanishChessVoice.kt`):** `resolveDisambiguationPhrase(...)` anuncia columna/fila/casilla de origen en `Tfe1` (*«torre de efe e uno»*), `Cbd2` (*«caballo de be de dos»*), `T1e3` (*«torre de uno e tres»*) y capturas (`Tfxe1`).
2. **Pantalla encendida en partida (`KeepScreenOnEffect.kt`):** `FLAG_KEEP_SCREEN_ON` en `GameScreen`, `PhysicalBoardScreen` y `BlindfoldGameScreen`, liberado en `onDispose`.
3. **Captura al paso por voz:** `"peón al paso"`, `"al paso"`, `"captura al paso"`, `"come al paso"`, `"toma al paso"`, `"e al paso"`, etc. Resuelve directo con 1 legal y pide columna con 2.
4. **Verificación:** **`184` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores / `0` avisos en archivos AUT-15** (`54` preexistentes), **`5/5` tests instrumentados Android 17** (`4.524 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `13E → 15` PASS** (`0` crashes, `1,785 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-PULIDO-PARTIDA-CANDIDATO.apk` en el Redmi Note 10 Pro y validar desambiguación hablada, pantalla encendida y captura al paso por voz.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
