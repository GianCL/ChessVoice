# Dino Tácticas — Ranking 4 ámbitos (Cloudflare Workers + D1, coste $0)

Backend gratuito con **Top 100 estricto y poda automática del #101+** (sin cron) para **Mundial, País y Ciudad**.

## Despliegue rápido (plan gratuito)

```bash
cd cloudflare/dino-tactics-worker
npx wrangler login
npx wrangler d1 create dino_tactics_db
# Copia el database_id devuelto en wrangler.toml
npx wrangler d1 execute dino_tactics_db --remote --file=schema.sql
npx wrangler deploy
```

Luego coloca la URL devuelta (`https://dino-tactics-leaderboard.<tu-subdominio>.workers.dev`) en `DinoLeaderboardClient.LEADERBOARD_BASE_URL` y recompila el APK.

## Endpoints

- `GET /api/tactics/leaderboard?taskId=<id>&scope=global|country|city&country=PE&city=Lima&limit=100`
- `POST /api/tactics/score` → `{ ok, updated, rankGlobal, rankCountry, rankCity, inAnyTop100 }`

## Criterio oficial de ordenamiento y desempate estable

1. `completed_count DESC`
2. `lives_left DESC`
3. `elapsed_ms ASC`
4. `updated_at ASC` (quien logró primero la marca exacta queda por delante)
