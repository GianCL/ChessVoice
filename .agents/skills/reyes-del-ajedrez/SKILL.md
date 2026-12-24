---
name: reyes-del-ajedrez
description: >-
  Permanent project rules, security protections, release checklist, and Cloudflare D1
  conventions for Reyes del Ajedrez (Chess Voice, com.chessvoice.app). Activate whenever
  making changes, running builds/tests, deploying the Worker, or preparing APK candidates
  in any ChessVoice repository or worktree.
---

# Reyes del Ajedrez (Chess Voice) — Reglas permanentes del proyecto

## 1. Repositorio, ramas y protecciones Git

- **Repositorio principal:** `E:\Proyectos\ChessVoice` (`main @ ecb7473`, tag oficial `v1.3`, respaldo `backup/main-pre-v1.3 @ 39c7cc4`).
- **Trabajo en ramas/worktrees aislados:** nunca modificar `main`, el tag `v1.3`, `backup/main-pre-v1.3`, tags anteriores ni GitHub Releases sin autorización explícita del propietario.
- **Nunca ejecutar `git push` ni `merge` a `main`** sin autorización explícita.
- No modificar proyectos externos (`ChessVibe`, `Chess Code`, `E:\ReyesDelAjedrez-Web`, `F:\ChessLegends_QA_2.1.7\_internal\data\Problemas`) ni el emulador externo Android 9 (`emulator-5554`).

## 2. Protecciones de seguridad y privacidad

- **Nunca versionar ni subir:** `local.properties`, keystores (`*.jks`, `*.keystore`, `keystore.properties`), `research/aut12/*` ni `.wrangler/`.
- **Secretos y tokens:** nunca imprimir, loguear ni escribir contraseñas del keystore, `GOOGLE_WEB_CLIENT_ID` privado o **`Google idToken`** en consola, commits o archivos `.txt` de diagnóstico.
- **Datos personales en rankings:** el correo electrónico, el nombre completo y `google_sub` **nunca** deben mostrarse ni devolverse en endpoints públicos (`/api/tactics/leaderboard`). Únicamente se expone el nombre abreviado (`Nombre A.`), categoría, academia, ciudad/país y resultado deportivo.
- Almacenar `Google idToken` en Android únicamente cifrado con `AndroidKeyStore` (`AES/GCM/NoPadding`, `SecureGoogleTokenStore.kt`).

## 3. Entregables obligatorios por cada APK candidato

1. **Pruebas JVM completas (6 módulos, `0` fallos):**
   - `:core-chess:test :core-voice:test :core-data:test :core-engine:test :core-personalities:test :app:testDebugUnitTest`
2. **Lint Release (`0` errores nuevos):**
   - `:app:lintRelease`
3. **Firma oficial (`CN=Chess Voice`):**
   - Verificar con `apksigner verify --print-certs` → `APKSIGNER_RC=0` y SHA-256 del certificado `4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`.
4. **Alineación 16 KiB:**
   - `zipalign -c -P 16 4` → `RC=0`.
   - `6/6` librerías `.so` en `lib/arm64-v8a/` alineadas a `p_align >= 0x4000`.
5. **Contenido verificado:**
   - `167` PGN en `assets/tactics/`, libros `gm2001.bin` + `rodent.bin`, `0` modelos `.onnx` embebidos.
   - `GOOGLE_WEB_CLIENT_ID` presente en el DEX (`web_client_id_in_dex=True`) tras R8.
6. **Conservación de APKs previos:**
   - Guardar cada APK candidato nuevo en `C:\Users\Gian\Desktop\` con nombre único **sin sobrescribir ninguno de los APKs previos**.
7. **Registro maestro:**
   - Actualizar `docs/REGISTRO_MAESTRO_REYES_DEL_AJEDREZ.md` al cerrar cada fase.

## 4. Backend en producción (\$0 — Cloudflare Workers + D1)

- **Worker URL:** `https://dino-tactics-leaderboard.gifer64.workers.dev`
- **Base D1:** `dino_tactics_db` (`44f8d1da-9ab5-4d71-aabb-e9a4eb19fa37`).
- **Tablas:**
  - `leaderboard_scores` (rankings públicos, poda automática Top 100 por Mundial/País/Ciudad).
  - `players_profiles` (perfil interno).
  - `user_progress` (privada por `google_sub` PK; sincronización multi-dispositivo `GET /api/sync/pull` y `POST /api/sync/push` autenticadas con `Authorization: Bearer <Google idToken>` validando `aud`, `iss` y `exp`).
- **Páginas públicas:** `GET /` (presentación) y `GET /privacidad` (Política de Privacidad).
