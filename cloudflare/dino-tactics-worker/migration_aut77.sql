-- AUT-77: Migración aditiva (NO ejecutar en producción sin orden explícita)
-- Actividad en tiempo real en user_presence + transmisión ligera de partidas + desafíos entre alumnos.

ALTER TABLE user_presence ADD COLUMN activity_type TEXT NOT NULL DEFAULT 'IDLE';
ALTER TABLE user_presence ADD COLUMN activity_label TEXT NOT NULL DEFAULT '';
ALTER TABLE user_presence ADD COLUMN active_match_id TEXT;

CREATE TABLE IF NOT EXISTS live_matches (
  match_id TEXT PRIMARY KEY,
  white_name TEXT NOT NULL,
  black_name TEXT NOT NULL,
  mode TEXT NOT NULL DEFAULT 'STANDARD',
  fen TEXT NOT NULL,
  last_move_uci TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'active',
  updated_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_live_matches_updated ON live_matches(updated_at_ms DESC);

CREATE TABLE IF NOT EXISTS live_challenges (
  challenge_id TEXT PRIMARY KEY,
  from_player_id TEXT NOT NULL,
  from_name TEXT NOT NULL,
  to_player_id TEXT NOT NULL,
  game_mode TEXT NOT NULL,
  time_control TEXT NOT NULL DEFAULT '5+0',
  suggested_side TEXT NOT NULL DEFAULT 'RANDOM',
  task_id TEXT,
  status TEXT NOT NULL DEFAULT 'pending',
  active_match_id TEXT,
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_live_challenges_to ON live_challenges(to_player_id, status, created_at_ms DESC);
