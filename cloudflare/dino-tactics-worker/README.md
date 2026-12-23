# Dino Tácticas — Ranking Mundial (Cloudflare Workers + D1, coste $0)

Backend gratuito y minimalista para el ranking mundial de **Reyes del Ajedrez — Dino Tácticas**.

## Despliegue rápido (Plan gratuito)

```bash
cd cloudflare/dino-tactics-worker
npx wrangler login
npx wrangler d1 create dino_tactics_db
# Copia el database_id devuelto en wrangler.toml
npx wrangler d1 execute dino_tactics_db --remote --file=schema.sql
npx wrangler deploy
```

Luego configura la URL devuelta (`https://dino-tactics-leaderboard.<tu-subdominio>.workers.dev`) en `DinoLeaderboardClient.LEADERBOARD_BASE_URL`.

## Endpoints

- `GET /api/tactics/leaderboard?taskId=<id>&limit=50`
- `POST /api/tactics/score`
