# AUT-76 — Auditoría de sincronización en la nube y sesión única

## 1. Hallazgos y correcciones aplicadas en cliente (sin desplegar Worker ni tocar D1)

1. **Un solo correo activo por dispositivo (cambio limpio A → B):**
   - **Antes:** `ChessVoiceController.onGoogleIdTokenReceived` sobrescribía `email`/`fullName` directamente sobre el progreso en memoria de la cuenta A, reutilizaba su `playerId` y fusionaba sus lecciones/récords dentro de la cuenta B.
   - **Ahora:** `CloudAccountSwitchPolicy` + `CloudProgressSyncManager.switchAccountCleanly(...)`:
     - Si el correo entrante B difiere del correo activo A (`isDifferentAccount`, comparación normalizada en minúsculas sin registrar correos en logs), cancela cualquier `cloudPushJob` pendiente.
     - Ejecuta un `pushBestEffort` final de A (si existe token válido y conectividad).
     - Limpia el token cifrado de A (`SecureGoogleTokenStore.clearToken()`), `lastSyncEpochMs`, caché de avatar y estado activo de Dino Tácticas (`session`, `activeTask`, `leaderboardEntries`).
     - Crea un `LocalProgressBundle` limpio para B con un nuevo `UUID` (`playerId`), Academia vacía, Profesor IA vacío y Dino Tácticas vacío (conservando únicamente preferencias de dispositivo/apariencia y URIs locales SAF).
     - Ejecuta `pullAndDecideOnboarding` exclusivamente para B.

2. **Campos sincronizados (retrocompatibles con `ignoreUnknownKeys = true`):**
   - **Academia:** unión de `completedLessonIds`, `passedQuizModuleIds`, `unlockedBadges` y racha más reciente.
   - **Dino Tácticas:** `bestByTask` por `DinoRankingComparator`, mejor podio en `lastSubmitResultByTask`, `playerId` unificado, **`lastTaskId`**, **`lastTaskTimestampMs`**, **`taskUsageCounts`** (máximo por clave) y **`taskLastPlayedMs`** (máximo por clave).
   - **Profesor IA:** máximo `totalReviewedGames` y unión de `reviewedGameIds` (últimos 200).
   - **Preferencias sincronizables:** tema de tablero/app, conjunto de piezas, **`menuSoundsEnabled`** (cuando remoto es más reciente), **`usageCounts`** (máximo por clave) y **`usageLastSeenMs`** (máximo por clave).
   - **Excluidos explícitamente del cloud snapshot:** `customMusicFolderUri`, `customMusicFolderLabel` y `musicSourceMode` (URIs locales SAF propias de cada celular), además de `email`, `fullName`, `idToken` y `google_sub`.

3. **Sesión única opcional por correo en múltiples dispositivos (`sessionDeviceId`):**
   - `SecureGoogleTokenStore.getOrCreateSessionDeviceId()` genera y persiste un UUID aleatorio de instalación (`session_device_uuid_v1`, sin PII).
   - Se envía en `CloudProgressSnapshot.sessionDeviceId`, `CloudProfileSnapshot.sessionDeviceId` y `SyncPushRequestDto.sessionDeviceId`.
   - El Worker actual ya almacena `profile_json` como JSON íntegro, por lo que `sessionDeviceId` persiste desde hoy sin necesidad de redeploy.
   - Cuando `mergeAll` detecta un `sessionDeviceId` distinto en la nube, fusiona conservadoramente sin borrar progreso y activa `CloudSyncStatus.sessionConflictDetected = true`.

4. **Reinstalación y `idToken` expirado (`HTTP 401/403`):**
   - `syncNow`, `pullAndDecideOnboarding` y `pushBestEffort` marcan `CloudSyncStatus.isAuthExpired = true` ante `401/403`, conservando íntegros los datos locales y remotos.
   - `CloudSyncStatusRow` resalta el aviso en ámbar y muestra el botón **`Revalidar`** cuando `onReauthenticateGoogle` está disponible.

## 2. Cambio aditivo opcional del Worker/D1 (SOLO DOCUMENTADO, NO DESPLEGADO)

Para aplicar **expulsión estricta en servidor** (opcional a futuro, bajo autorización explícita):

```sql
-- Migración aditiva (no ejecutada en producción)
ALTER TABLE user_progress ADD COLUMN active_session_device_id TEXT NOT NULL DEFAULT '';
```

- En `POST /api/sync/push`: guardar `active_session_device_id` cuando el usuario inicia sesión explícitamente con un nuevo dispositivo (`claimSession: true`), y devolver `sessionTakenOver: true` (HTTP `200` o `409`) si otro dispositivo intenta empujar con un `sessionDeviceId` antiguo.
- En `GET /api/sync/pull`: devolver `sessionDeviceId: row.active_session_device_id` en el payload JSON.
