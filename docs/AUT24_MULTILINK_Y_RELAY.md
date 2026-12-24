# AUT-24 — Sincronización 2 celulares (Wi-Fi/LAN, Bluetooth, QR) + Relay Lichess Broadcast

Estado: **Base desacoplada y verificada en JVM** (sin tokens/secretos en APK ni en Git).

## 1. Matriz de modos de transporte

| Modo | Orden de intento | Uso ideal | Si falla |
|---|---|---|---|
| `AUTO` | `WIFI_LAN → BLUETOOTH → RELAY_ONLY` | Torneos / clubes / mesa normal | Fallback automático; si ninguno responde, encola en `BroadcastOutbox` sin detener `sharedOtbClock`. |
| `WIFI_LAN` | Solo `WIFI_LAN` | Mismo router / hotspot local | Encola en `BroadcastOutbox` y muestra `Reconectando · Cola N`. |
| `BLUETOOTH` | Solo `BLUETOOTH` | Sin Wi-Fi ni datos móviles | Encola en `BroadcastOutbox` y mantiene el reloj activo. |
| `RELAY_ONLY` | Solo `RELAY_ONLY` | Transmisión remota con datos | Encola en `BroadcastOutbox` con backoff exponencial (`2s → 4s → 8s → 16s → 32s → 60s`). |

## 2. Emparejamiento por QR / código corto

Esquema URI (sin secretos ni tokens):
```text
reyes-match://v1?sid=<sessionId>&code=<6_CHARS>&r=<round>&b=<board>&t=<MODE>&h=<optional_lan_host>
```
También se acepta ingresar el código corto alfanumérico (`4–8` caracteres) directamente.

## 3. Esquema de evento (`MatchSyncEvent`)

```json
{
  "seq": 1,
  "sessionId": "mesa_1_1_ABCDEF",
  "round": 1,
  "board": 1,
  "moveSan": "e4",
  "moveUci": "e2e4",
  "ply": 1,
  "whiteClockMs": 597000,
  "blackClockMs": 600000,
  "clockSwitchMode": "AUTO_ON_VOICE_MOVE",
  "discrepancyFlag": false,
  "discrepancyReason": "",
  "senderRole": "ARBITER_BROADCASTER",
  "createdAtMs": 1798155000000
}
```
- **Orden y deduplicación:** indexado por `(sessionId, seq)`; si llega un duplicado exacto se ignora.
- **Conflictos sin pérdida:** si el mismo `seq` o el mismo `ply` trae una jugada distinta, se **conservan ambas** y se marca **`discrepancyFlag = true`** (`⚑`), reflejándose tanto en la planilla como en comentarios PGN `{⚑ ...}`.

## 4. Contrato del Relay compatible con Lichess Broadcast

- **Rol requerido:** solo `ARBITER_BROADCASTER` (`Árbitro / Emisor`) publica al relay externo.
- **Seguridad:** el **token de Lichess Broadcast nunca se guarda en el APK ni en Git**. El endpoint relay (`https://...` o `http://` solo en red LAN privada) custodia el token en servidor y reenvía el PGN consolidado a la ronda de Lichess.
- **Endpoint sugerido:** `POST <relayBaseUrl>/api/broadcast/publish`
- **Idempotencia (Worker D1 `broadcast_events`, PK `(session_id, seq)`):**
  - `200 { ok: true, idempotent: false }` — primera inserción.
  - `200 { ok: true, idempotent: true, duplicate: true }` — reintento idéntico seguro.
  - `409 { ok: false, error: "conflict" }` — mismo `seq` con PGN distinto (no sobrescribe).
  - `403` — `senderRole !== "ARBITER_BROADCASTER"`.
  - `400` — payload o PGN inválido (`> 64 KB` o sin cabeceras/jugadas).
  - `429` (`Retry-After: 4`) / `503` — error temporal reintentable por `BroadcastOutbox` con backoff exponencial (`2s, 4s, 8s, 16s, 32s, 60s`).
- **Cuerpo (`LichessRelayPublishPayload`):**
```json
{
  "sessionId": "mesa_1_1_ABCDEF",
  "round": 1,
  "board": 1,
  "seq": 12,
  "pgn": "[Event \"Torneo\"]\n...",
  "senderRole": "ARBITER_BROADCASTER",
  "discrepancyCount": 0
}
```
- **Reintentos:** `BroadcastOutbox` deduplica por `(sessionId, seq)` y aplica backoff exponencial (`2s, 4s, 8s, 16s, 32s, 60s`).
