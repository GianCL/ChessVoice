-- Migración aditiva AUT-70: presencia en vivo (sin DROP TABLE, sin correos, tokens ni sid)
CREATE TABLE IF NOT EXISTS user_presence (
  player_id TEXT PRIMARY KEY,
  display_name TEXT NOT NULL,
  country_code TEXT NOT NULL DEFAULT 'PE',
  last_seen_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_presence_last_seen
  ON user_presence (last_seen_ms DESC);
