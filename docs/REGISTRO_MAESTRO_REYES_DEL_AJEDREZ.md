# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-22C (Icono oficial 3D «Reyes del Ajedrez» + Ranking en vivo Cloudflare Workers + D1)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-20 | `E:\Proyectos\ChessVoice-AUT20` (`1f70f36`) | VERIFICADO (intacto) |
| Worktree AUT-21 | `E:\Proyectos\ChessVoice-AUT21` (`2b54ff4`) | VERIFICADO (intacto) |
| **Worktree AUT-22** | **`E:\Proyectos\ChessVoice-AUT22`** (`release/reyes-del-ajedrez-1.3-ranking-completo`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,536 B / 4 ms` partida · `184 B / 2 ms` calibración) | VERIFICADO |
| Voz neuronal Reina | **Única: `supertonic-3-int8-es-f1` (44.1 kHz, MIT, `THREAD_PRIORITY_AUDIO`, buffer `3x`)** + serialización `half-duplex` | VERIFICADO |
| Libros de aperturas | **`gm2001.bin` (`20–30`) + `rodent.bin` (`7–19`) + `repertoires_v1.db rev=2` (`1–6` y Aprender)** | VERIFICADO |
| Revisión post-juego | **`GameReviewAnalyzer` (10 categorías `!!`..`×`, Precisión %, gráfica interactiva, badge en tablero, lectura Reina y PGN anotado)** | VERIFICADO |
| Profesor IA offline | **`ChessCoachEngine` (explicación determinista, pistas 3 niveles, recomendaciones) + `CoachProgressStore` (`coach_progress_v1.json`)** | VERIFICADO |
| Academia de ajedrez | **`AcademyCatalog` (7 módulos, 21 lecciones legales, 7 evaluaciones) + `AcademyProgressStore` (`academy_progress_v1.json`)** | VERIFICADO |
| Dino Tácticas | **`167` PGN reales (`8,402` ejercicios legales), orden aleatorio, Competitivo 3 vidas, Ranking 4 ámbitos Top 100 EN VIVO (`dino-tactics-leaderboard.gifer64.workers.dev`)** | VERIFICADO |
| Toque directo | **`OneTapMoveResolver` + `oneTapSmartMove = true` en Ajustes (Partida, Tácticas, Academia y Dino Tácticas)** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-SUPERTONIC-FLUIDEZ-CANDIDATO.apk` | AUT-13E | 139.99 | `60d92b2f61621ac9…` | Solo `supertonic-3-int8-es-f1`, serialización voz↔motor |
| `ReyesDelAjedrez-1.3-PULIDO-PARTIDA-CANDIDATO.apk` | AUT-15 | 139.99 | `df4a33df97ef8328…` | Desambiguación hablada (`Tfe1`), `FLAG_KEEP_SCREEN_ON`, voz «peón al paso» |
| `ReyesDelAjedrez-1.3-CALIBRACION-LIBROS-CANDIDATO.apk` | AUT-16 | 141.92 | `4dc430b59061255c…` | Fuerza real Nivel 30 (`2T/64MB/1200ms`, +156 % nodos), `rodent.bin` + `gm2001.bin` |
| `ReyesDelAjedrez-1.3-ANALISIS-INTELIGENTE-CANDIDATO.apk` | AUT-17 | 141.93 | `1c4d39d8b254f754…` | Análisis estilo Chess.com (`!!`..`×`), Precisión %, gráfica interactiva, PGN anotado, Reina, TXT `(AUT-17)` |
| `ReyesDelAjedrez-1.3-PROFESOR-IA-CANDIDATO.apk` | AUT-18 | 141.95 | `c2fd89bc6550ff90…` | Profesor IA 100 % offline, pistas 3 niveles, explicación de errores + comprensión, `CoachProgressStore`, TXT `(AUT-18)` |
| `ReyesDelAjedrez-1.3-ACADEMIA-CANDIDATO.apk` | AUT-19 | 141.97 | `28dd0cdb8dda9676…` | Academia 100 % offline (7 módulos, 21 lecciones, 7 evaluaciones, logros, recomendación Profesor), TXT `(AUT-19)` |
| `ReyesDelAjedrez-1.3-DINO-TACTICAS-CANDIDATO.apk` | AUT-20 | 142.75 | `c2f45fd4da597309…` | Dino Tácticas (`167` PGN / `8,402` ejercicios), Competitivo 3 vidas, Ranking + Worker D1, TXT `(AUT-20)` |
| `ReyesDelAjedrez-1.3-ALEATORIO-TOQUE-CANDIDATO.apk` | AUT-21 | 142.76 | `3365b9299b5e4bea…` | Orden aleatorio en Dino Tácticas + Toque directo (*One-Tap Move*) + interruptor Ajustes, TXT `(AUT-21)` |
| **`ReyesDelAjedrez-1.3-RANKING-COMPLETO-CANDIDATO.apk`** | **AUT-22** | **142.76** | **`1fabd9855121cf15…`** | **Ranking 4 ámbitos (Local/Ciudad/País/Mundial), Top 100 + poda automática D1, UUID anónimo, TXT `(AUT-22)`** |

---

## 3. Cambios verificados en AUT-22

1. **Cloudflare Workers + D1 (`cloudflare/dino-tactics-worker/`):** PK `(task_id, player_id)` con UUID anónimo, columnas `country_code`/`city`/`city_norm`, 3 índices compuestos ordenados por `completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC`, **poda automática Top 100 (sin cron)** y respuesta `{ ok, updated, rankGlobal, rankCountry, rankCity, inAnyTop100 }`.
2. **Persistencia, cliente HTTP y UI:** `DinoTacticsStore` retrocompatible (`playerId`, `countryCode`, `city`, caché por `(taskId, scope)` máx. 100), `DinoLeaderboardClient` multi-ámbito y `DinoTacticsScreen` con 4 pestañas (**Local · Ciudad · País · Mundial**), editor anónimo sin GPS y aviso fuera del Top 100.
3. **Verificación:** **`203` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos preexistentes), **`9/9` tests instrumentados Android 17** (`4.832 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `21 → 22` PASS** (`0` crashes, `2,732 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos `.onnx` embebidos.

---

## 4. Pendientes explícitos

- **EN VIVO (Cloudflare Workers + D1, coste $0):** `https://dino-tactics-leaderboard.gifer64.workers.dev` (D1 `dino_tactics_db` / `44f8d1da-9ab5-4d71-aabb-e9a4eb19fa37`, versión `cc0fd019-025e-4f1e-b267-d949c3067184`). Conectado en `DinoLeaderboardClient.LEADERBOARD_BASE_URL` en `ReyesDelAjedrez-1.3-RANKING-EN-VIVO-ICONO-CANDIDATO.apk`.
- **ICONO OFICIAL (AUT-22C):** generado desde `Ícono 3D Reyes del Ajedrez.png` (`mipmap-mdpi`..`xxxhdpi`, `ic_launcher` + `ic_launcher_round` + adaptativo `mipmap-anydpi-v26` con fondo `#003087`, esquinas negras eliminadas y zona segura circular verificada).
- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-RANKING-EN-VIVO-ICONO-CANDIDATO.apk` en el Redmi Note 10 Pro y verificar el icono en pantalla y el ranking en vivo (`Local · Ciudad · País · Mundial`).
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
