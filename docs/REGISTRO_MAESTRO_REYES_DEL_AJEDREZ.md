# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-16 (Calibración fuerza real Nivel 30 + libros Polyglot `rodent.bin` y `gm2001.bin`)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-15 | `E:\Proyectos\ChessVoice-AUT15` (`351c56a`) | VERIFICADO (intacto) |
| **Worktree AUT-16** | **`E:\Proyectos\ChessVoice-AUT16`** (`release/reyes-del-ajedrez-1.3-calibracion-libros`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,536 B / 4 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Voz neuronal Reina | **Única: `supertonic-3-int8-es-f1` (44.1 kHz, MIT, `THREAD_PRIORITY_AUDIO`, buffer `3x`)** + serialización `half-duplex` | VERIFICADO |
| Libros de aperturas | **`gm2001.bin` (`20–30`) + `rodent.bin` (`7–19`) + `repertoires_v1.db rev=2` (`1–6` y Aprender)** | VERIFICADO |
| Rivales y fuerza | **30 dinosaurios (`1..30`, Nivel 30 Indominus Rex: `2T / 64 MB / 1200 ms / Skill 20 / UCI_LimitStrength=false`)** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-FIX-NIVEL-30-CANDIDATO.apk` | AUT-14E | 139.99 | `5cdac69c1e0fc494…` | Corrige colapso a nivel 26 (T-Rex): niveles `1..30` exactos |
| `ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk` | AUT-13E | 139.99 | `60d92b2f61621ac9…` | Solo `supertonic-3-int8-es-f1`, serialización voz↔motor |
| `ReyesDelAjedrez-1.3-PULIDO-PARTIDA-CANDIDATO.apk` | AUT-15 | 139.99 | `df4a33df97ef8328…` | Desambiguación hablada (`Tfe1`), `FLAG_KEEP_SCREEN_ON`, voz «peón al paso» |
| **`ReyesDelAjedrez-1.3-CALIBRACION-LIBROS-CANDIDATO.apk`** | **AUT-16** | **141.92** | **`4dc430b59061255c…`** | **Fuerza real Nivel 30 (`2T/64MB/1200ms`, +156 % nodos), `rodent.bin` + `gm2001.bin`, TXT `(AUT-16)`** |

---

## 3. Cambios verificados en AUT-16

1. **Calibración de fuerza real (`26..30`):** corregidos `preferredThreads = 1` en `MAESTRO`, techo `24 MB / 900 ms` de `MID_RANGE` y resincronización de `Skill Level value 20` tras desactivar `UCI_LimitStrength`. Benchmark `stockfish19.exe`: Nivel 30 subió de `depth=22 / 701k nodos` a **`depth=23 / 1.80M nodos (+156 %)`**.
2. **Libros Polyglot `.bin` gratuitos (\$0):** `PolyglotZobristKeys.kt` + `PolyglotBookReader.kt` con `rodent.bin` (`175,355` entradas, niveles `7–19`) y `gm2001.bin` (`30,416` entradas, niveles `20–30`), solo `+1.93 MiB` comprimidos en el APK.
3. **Verificación:** **`186` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos preexistentes), **`5/5` tests instrumentados Android 17** (`4.840 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `15 → 16` PASS** (`0` crashes, `2,067 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos `.onnx` embebidos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-CALIBRACION-LIBROS-CANDIDATO.apk` en el Redmi Note 10 Pro y comprobar fuerza real y aperturas GM contra **Indominus Rex (Nivel 30)**.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
