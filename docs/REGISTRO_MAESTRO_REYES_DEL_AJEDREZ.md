# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-24** · Fase activa: **AUT-CHESSVOICE-33 — Google Sign-In resiliente (fallback `GetSignInWithGoogleOption`, detección de emulador, errores claros)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ ecb7473`, tag `v1.3`, respaldo `backup/main-pre-v1.3 @ 39c7cc4`) | **VERIFICADO (publicado v1.3)** |
| **Worktree AUT-27** | **`E:\Proyectos\ChessVoice-AUT27`** (`feat/v1.4-cloud-sync-d1`, desde `ecb7473`) | **VERIFICADO (local, sin push)** |
| Worktree AUT-21 | `E:\Proyectos\ChessVoice-AUT21` (`2b54ff4`) | VERIFICADO (intacto) |
| Worktree AUT-22C | `E:\Proyectos\ChessVoice-AUT22` (`f157c63`) | VERIFICADO (intacto, icono 3D + Worker en vivo) |
| Worktree AUT-23 | `E:\Proyectos\ChessVoice-AUT23` (`d363afb`, `release/reyes-del-ajedrez-1.3-perfil-gmail`) | VERIFICADO (intacto) |
| Worktree AUT-24 | `E:\Proyectos\ChessVoice-AUT24` (`287a0b5`, `release/reyes-del-ajedrez-1.3-reinicio-y-podio`) | VERIFICADO (intacto) |
| **Worktree AUT-25** | **`E:\Proyectos\ChessVoice-AUT25`** (`release/reyes-del-ajedrez-1.3-temas-tablero`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | **`1.3` / `versionCode = 4`** (`minSdk = 26`, `targetSdk = 37`) | **VERIFICADO** |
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
| `ReyesDelAjedrez-1.3-RANKING-COMPLETO-CANDIDATO.apk` | AUT-22 | 142.76 | `1fabd9855121cf15…` | Ranking 4 ámbitos (Local/Ciudad/País/Mundial), Top 100 + poda automática D1, UUID anónimo, TXT `(AUT-22)` |
| `ReyesDelAjedrez-1.3-PERFIL-GMAIL-CANDIDATO.apk` | AUT-23 | 143.42 | `418ddcdbb88076c4…` | Perfil Google/Gmail sin alias, nombre abreviado (`Mateo G.`), categoría auto, `app_logo_3d.png` raster |
| `ReyesDelAjedrez-1.3-REINICIO-PODIO-CANDIDATO.apk` | AUT-24 | 143.42 | `b97d790d4c530a53…` | D1 migrado en vivo, «Volver a empezar» en todos los modos, mini-podio `🏆/🥈/🥉`, vitrina real, TXT `(AUT-24)` |
| `ReyesDelAjedrez-1.3-TEMAS-TABLERO-CANDIDATO.apk` | AUT-25 | 143.43 | `59e46494c33a3db3…` | 8 temas oficiales web (`E:\ReyesDelAjedrez-Web`) + 5 clásicos, miniatura `4×4`, botón 🎨, coordenadas adaptativas WCAG, TXT `(AUT-25)` |
| `ReyesDelAjedrez-1.3-GOOGLE-OAUTH-CANDIDATO.apk` | AUT-25B | 144.10 | `a34dbc2bb60b676a…` | Google Sign-In nativo (Credential Manager `1.6.0` + `googleid:1.1.1` + `fragment:1.6.2`), `GOOGLE_WEB_CLIENT_ID` en `local.properties` |
| `ReyesDelAjedrez-1.3-FINAL.apk` | AUT-26 | 144.10 | `98bfa1637a8db068…` | Lanzamiento oficial v1.3 (`versionCode = 4`) publicado en GitHub Releases (`v1.3`), `web_client_id_in_dex=True` |
| `ReyesDelAjedrez-1.4-CLOUD-SYNC-CANDIDATO.apk` | AUT-27 | 144.12 | `9894769619f4d0bb…` | Sincronización en la nube (`user_progress` D1 + Google ID Token, AES-256-GCM, merge offline-first, «Sincronizar ahora») |
| `ReyesDelAjedrez-1.4-LOGIN-INVITADO-CANDIDATO.apk` | AUT-28 | 144.13 | `7cbf1a76b09fdc3a…` | Login amable al inicio para invitados, botón «Cerrar sesión» con confirmación y push final best-effort |
| `ReyesDelAjedrez-1.4-PERFIL-BONITO-CANDIDATO.apk` | AUT-29 | 144.13 | `944325a31b12d344…` | Avatar/saludo en Inicio (`Hola, Gian F.`), omisión automática de formulario si perfil existe en D1, «30 niveles y dinosaurios» |
| `ReyesDelAjedrez-1.4-TACTICAS-RELOJ-CANDIDATO.apk` | AUT-30 | 144.13 | `d8e06d8264f641cc…` | Reloj regresivo 60 s por ejercicio (verde/ámbar/rojo) + pausa auto + rebarajado distinto al perder vida + indicador de turno |
| `ReyesDelAjedrez-1.4-AVATAR-GOOGLE-CANDIDATO.apk` | AUT-31 | 144.13 | `7d95d8d7e9267cb0…` | Foto real de cuenta Google (`profile_avatar.jpg` offline-first, `inSampleSize` 256 px) en Inicio/Ajustes con fallback a iniciales |
| `ReyesDelAjedrez-1.4-PIEZAS-LICHESS-CANDIDATO.apk` | AUT-32 | 144.39 | `0f3515d990ccd10c…` | 9 sets libres aptos para Google Play (`chessnut`, `fantasy`, `spatial`, `celtic`, `mpchess`, `kiwen-suwi` + `kosal` corregido con Chrome headless) en Ajustes y diálogo 🎨 |
| **`ReyesDelAjedrez-1.4-SIGNIN-FIX-CANDIDATO.apk`** | **AUT-33** | **144.39** | **`b683a211a13e9dc2…`** | **Fallback `GetSignInWithGoogleOption`, `isLikelyEmulator()`, mensajes claros sanitizados + `Log.w` seguro, banners ámbar/coral con guía en `PlayerOnboardingScreen`** |

---

## 3. Cambios verificados en AUT-22

1. **Cloudflare Workers + D1 (`cloudflare/dino-tactics-worker/`):** PK `(task_id, player_id)` con UUID anónimo, columnas `country_code`/`city`/`city_norm`, 3 índices compuestos ordenados por `completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC`, **poda automática Top 100 (sin cron)** y respuesta `{ ok, updated, rankGlobal, rankCountry, rankCity, inAnyTop100 }`.
2. **Persistencia, cliente HTTP y UI:** `DinoTacticsStore` retrocompatible (`playerId`, `countryCode`, `city`, caché por `(taskId, scope)` máx. 100), `DinoLeaderboardClient` multi-ámbito y `DinoTacticsScreen` con 4 pestañas (**Local · Ciudad · País · Mundial**), editor anónimo sin GPS y aviso fuera del Top 100.
3. **Verificación:** **`203` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`54` avisos preexistentes), **`9/9` tests instrumentados Android 17** (`4.832 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `21 → 22` PASS** (`0` crashes, `2,732 ms`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` modelos `.onnx` embebidos.

---

## 4. Pendientes explícitos

- **EN VIVO (Cloudflare Workers + D1, coste $0):** `https://dino-tactics-leaderboard.gifer64.workers.dev` (Version ID `030537f5-03f4-4102-8fb6-de4c959af091`, D1 `dino_tactics_db` / `44f8d1da-9ab5-4d71-aabb-e9a4eb19fa37`). Migración `migration_aut23.sql` aplicada y verificada sin filtración de privacidad (`PRIVACY_LEAKED=False`).
- **AUT-24 (Reinicio universal + Podio + Vitrina real):** **`207` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`57` avisos), **`9/9` tests instrumentados Android 17** (`5.091 s`), upgrade `23 → 24` **`UPGRADE_CRASHES=0`**, arranque en frío `1,819 ms`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `zipalign -c -P 16 4` `RC=0`.
- **AUT-25 (Temas globales de tablero + Auditoría Web):** `BoardThemeCatalog.kt` (`8` temas exactos de `E:\ReyesDelAjedrez-Web` + `5` clásicos Android, contraste adaptativo WCAG 2.1 ≥ `3.0`), `BoardThemePicker.kt` (`4×4` en Ajustes + diálogo rápido 🎨 en Partida y Dino Tácticas), vetas de madera en `ChessBoardView.kt`. **`212` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`57` avisos), **`9/9` tests instrumentados Android 17** (`4.635 s`), upgrade `24 → 25` **`UPGRADE_CRASHES=0`** (`2,965 ms`), **`6/6` `.so` `arm64-v8a` en `0x4000`**, `zipalign -c -P 16 4` `RC=0`.
- **AUT-25B (Google Sign-In nativo / Credential Manager):** `GOOGLE_WEB_CLIENT_ID` guardado únicamente en `local.properties` (ignorado por Git) y expuesto vía `BuildConfig.GOOGLE_WEB_CLIENT_ID` (`web_client_id_in_dex=True`). `GoogleSignInHelper.kt` + `PlayerOnboardingScreen.kt` (sin aviso gris, autocompleta `email`/`fullName`, fallback manual/offline). **`215` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`60` avisos), **`9/9` tests instrumentados Android 17** (`4.358 s`), upgrade `25 → 25B` **`UPGRADE_CRASHES=0`**, pulsación real de «Continuar con Google (Gmail)» **`TAP_CRASHES=0`** (Credential Manager devolvió `NoCredentialException` real en emulador sin cuenta). **`6/6` `.so` `arm64-v8a` en `0x4000`**, `zipalign -c -P 16 4` `RC=0`.
- **AUT-26 (Cierre oficial v1.3 local):** merge `--no-ff` de `release/reyes-del-ajedrez-1.3-temas-tablero` en `main` (`337f916`), respaldo `backup/main-pre-v1.3 @ 39c7cc4`, bump a **`versionName = "1.3"` / `versionCode = 4`**, tag local **`v1.3`**. **`215` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`61` avisos), **`CN=Chess Voice` (`APKSIGNER_RC=0`)**, `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `web_client_id_in_dex=True`.
- **Worker en vivo (\$0):** `https://dino-tactics-leaderboard.gifer64.workers.dev` con `/`, `/privacidad` y `/api/tactics/leaderboard` respondiendo `HTTP 200` (Version ID `ac2cdb94-338d-4ffe-9894-b292f8dff049`).
- **AUT-27 (Sincronización en la nube v1.4, offline-first, \$0):** tabla D1 `user_progress` (`google_sub` PK, `num_tables: 3`), endpoints `GET /api/sync/pull` y `POST /api/sync/push` desplegados (**Version ID `5730bbe5-0633-4dca-a672-a71d69d4e475`**), `SecureGoogleTokenStore.kt` (Android Keystore AES-256-GCM), `CloudProgressSync.kt` (merge conservador + unificación `playerId`), `CloudSyncHttpTransport.kt` y `CloudSyncStatusRow` («Sincronizar ahora»). **`220` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`63` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**.
- **AUT-28 (Login amable + Cerrar sesión):** `PlayerProfileStore.kt` (`isGoogleSessionActive`, `shouldShowWelcomePromptOnLaunch`, `shouldShowSignOutButton`, `signOutToGuest`), «Continuar como invitado», diálogo de confirmación **«Cerrar sesión»** en Ajustes/Perfil (con `push` best-effort previo, limpieza de token cifrado sin borrar D1) y acceso rápido **«Continuar con Google»** en Dino Tácticas y Ajustes. **`223` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`63` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**.
- **AUT-29 (Saludo/avatar en Inicio + Saltar formulario con perfil D1):** chip/avatar circular (`Hola, <nombre abreviado>` + estado de nube, o `Modo invitado` + `Iniciar sesión`) en `MainMenuScreen.kt`, `CloudProfileSnapshot.isProfileComplete()` + `pullAndDecideOnboarding(...)` (salta el formulario si D1 ya tiene perfil completo), texto actualizado a *«30 niveles y dinosaurios · Reloj opcional»*. **`226` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`63` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**.
- **AUT-30 (Reloj regresivo 60 s en Dino Tácticas Competitivo):** `DinoTacticsEngine.kt` (`exerciseRemainingMs = 60_000L`, `onExerciseTimeout()`, `shuffleAvoidingSameFirst()`), barra verde/ámbar/rojo + indicador circular de turno + pausa automática (`ON_PAUSE`, 🎨, 🔄, 🏆) en `DinoTacticsScreen.kt` / `ChessVoiceController.kt`. **`230` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`63` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**.
- **AUT-31 (Foto real de perfil Google offline-first):** `GoogleSignInHelper.kt` (`profilePictureUri`), `ProfileAvatarCache.kt` (`filesDir/profile_avatar.jpg`, máx. 512 KB / 256 px), `ProfileAvatarImage.kt` (`CircleShape`, `ContentScale.Crop`, fallback a iniciales), limpieza en `signOutToGuest()`, cero exposición en `/api/tactics/leaderboard`. **`233` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`64` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**.
- **AUT-32 (9 sets de piezas libres de Lichess aptos para Google Play):** `chessnut` (Apache 2.0), `fantasy`/`spatial`/`celtic` (MIT), `mpchess` (GPLv3+), `kiwen-suwi` (CC BY 4.0) y **`kosal` corregido** (antes sus `<style>` CSS salían en negro con PyMuPDF; ahora renderizado perfecto con Chrome headless). Excluidos explícitamente `maestro`, `fresca`, `staunty`, `cardinal` (`CC BY-NC-SA 4.0`) y `alpha` (no comercial). Vista previa Rey/Dama/Caballo en `SettingsScreen.kt` y diálogo rápido 🎨 (`BoardThemeQuickDialog`). **`235` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`136` avisos; +72 `IconLocation`), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, **`+258.3 KiB` vs AUT-31**.
- **AUT-33 (Google Sign-In resiliente y errores claros):** `GoogleSignInHelper.kt` intenta `GetGoogleIdOption` y ante `NoCredentialException`, `GetCredentialUnsupportedException` o `GetCredentialProviderConfigurationException` ejecuta fallback automático a `GetSignInWithGoogleOption`; incluye `isLikelyEmulator()`, sanitización/truncado de `errorMessage` (redacta JWT, `Bearer`, correos y secretos), mensajes claros en español y `Log.w("GoogleSignIn", "stage=... type=... isEmulator=...")`. `PlayerOnboardingScreen.kt` diferencia banners éxito/aviso/error (icono + borde verde/ámbar/coral) con guía de recuperación (Ajustes → Cuentas / Play Store / Servicios de Google Play). **`238` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease`: `0` errores** (`136` avisos), `CN=Chess Voice` (`APKSIGNER_RC=0`), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `web_client_id_in_dex=True`, **`+5.4 KiB` vs AUT-32**.
- **Pendiente confirmación del propietario:** probar `ReyesDelAjedrez-1.4-SIGNIN-FIX-CANDIDATO.apk` en teléfono físico y/o BlueStacks (sin push ni merge a `main`).
