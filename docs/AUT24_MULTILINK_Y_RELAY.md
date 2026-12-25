# AUT-24 / AUT-28 — Sincronización 2 celulares (LAN/Wi-Fi + Internet / Lichess Broadcast)

Estado: **Bluetooth retirado en `AUT-28`**. Solo **Red local (LAN/Wi-Fi)** e **Internet / Relay (Lichess Broadcast)** (cero tokens/secretos en APK ni en Git).

## 1. Matriz de modos de transporte

| Modo | Orden de intento | Uso ideal | Si falla |
|---|---|---|---|
| `AUTO` | `WIFI_LAN → RELAY_ONLY` | Torneos / clubes / mesa normal | Fallback automático; si ambos fallan, encola en `BroadcastOutbox` sin detener `sharedOtbClock`. |
| `WIFI_LAN` | Solo `WIFI_LAN` | Mismo router / hotspot local | Encola en `BroadcastOutbox` y muestra `Esperando par · Cola N`. |
| `RELAY_ONLY` | Solo `RELAY_ONLY` | Transmisión remota con datos / Lichess | Encola en `BroadcastOutbox` con backoff exponencial (`2s → 4s → 8s → 16s → 32s → 60s`). |

## 2. Estado visible de 2 celulares y `RESET`

- **`2/2 conectados · LAN` / `2/2 conectados · Internet` / `2/2 conectados · Lichess`** + última sincronización (`HH:mm:ss`).
- **`Esperando par · Cola N`** cuando hay eventos pendientes o reconexión.
- **`Desconectado · Local`** antes de vincular un par.
- **Nueva partida (`eventType = "RESET"`):** limpia tablero, reloj, diario y cola local de la sesión y envía `RESET` al par si está conectado.

## 3. Emparejar un 2.º celular por ADB TCP/IP (QA en mesa)

1. En el 2.º celular activar **Opciones de desarrollador → Depuración inalámbrica**.
2. En PC ejecutar:
   ```powershell
   adb pair <IP_CEL2>:<PUERTO_EMPAREJAR> <CODIGO_6_DIGITOS>
   adb connect <IP_CEL2>:<PUERTO_CONEXION>
   adb devices -l
   ```
3. Instalar en ambos equipos (sin tocar `emulator-5554`):
   ```powershell
   adb -s <SERIAL_CEL1> install -r "$env:USERPROFILE\Desktop\ReyesDelAjedrez-1.4-AUT28-CANDIDATO-41.apk"
   adb -s <SERIAL_CEL2> install -r "$env:USERPROFILE\Desktop\ReyesDelAjedrez-1.4-AUT28-CANDIDATO-41.apk"
   ```
4. En ambos abrir **2 jugadores → Enlace / QR**, introducir la IP:puerto LAN del par (ej. `192.168.1.10:48787`) y el mismo código de sesión.

## 4. Contrato del Relay compatible con Lichess Broadcast

- **Endpoint:** `POST <relayBaseUrl>/api/broadcast/publish` (`broadcast_events`, PK `(session_id, seq)`).
- **Rol requerido:** solo `ARBITER_BROADCASTER` (`403` en cualquier otro rol).
- **Idempotencia:** `200 { idempotent: false }` primera inserción, `200 { idempotent: true, duplicate: true }` duplicado idéntico, `409` mismo `seq` con PGN distinto, `400` PGN inválido, `429`/`503` reintentables por `BroadcastOutbox`.
- **Seguridad:** el token de Lichess Broadcast vive **únicamente** en el servidor relay externo, nunca en el APK ni en Git.
