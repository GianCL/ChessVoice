-- Migración idempotente AUT-CHESSVOICE-27 (Cloudflare D1, coste $0)
-- Almacena snapshot privado de progreso por cuenta Google (`google_sub` como PK).
-- NUNCA usar el correo electrónico como PK ni exponer `google_sub` en rankings públicos.

CREATE TABLE IF NOT EXISTS user_progress (
  google_sub TEXT PRIMARY KEY,
  player_id TEXT NOT NULL,
  profile_json TEXT NOT NULL DEFAULT '{}',
  academy_json TEXT NOT NULL DEFAULT '{}',
  coach_json TEXT NOT NULL DEFAULT '{}',
  dino_records_json TEXT NOT NULL DEFAULT '{}',
  updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_progress_player
  ON user_progress (player_id);
