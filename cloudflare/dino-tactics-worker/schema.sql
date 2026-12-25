-- Esquema completo AUT-CHESSVOICE-23 (Cloudflare D1, coste $0)
-- Nota: `email` y `full_name` son PRIVADOS; JAMÁS se devuelven en `GET /api/tactics/leaderboard`.

CREATE TABLE IF NOT EXISTS leaderboard_scores (
  task_id TEXT NOT NULL,
  player_id TEXT NOT NULL,
  nickname TEXT NOT NULL,
  display_name TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  full_name TEXT NOT NULL DEFAULT '',
  age INTEGER NOT NULL DEFAULT 0,
  category TEXT NOT NULL DEFAULT 'Libre',
  academy TEXT NOT NULL DEFAULT 'Independiente',
  academy_norm TEXT NOT NULL DEFAULT 'independiente',
  country_code TEXT NOT NULL,
  city TEXT NOT NULL,
  city_norm TEXT NOT NULL,
  completed_count INTEGER NOT NULL CHECK (completed_count >= 0),
  total_count INTEGER NOT NULL CHECK (total_count > 0),
  lives_left INTEGER NOT NULL CHECK (lives_left >= 0 AND lives_left <= 3),
  elapsed_ms INTEGER NOT NULL CHECK (elapsed_ms > 0),
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (task_id, player_id)
);

CREATE TABLE IF NOT EXISTS players_profiles (
  player_id TEXT PRIMARY KEY,
  email TEXT NOT NULL DEFAULT '',
  full_name TEXT NOT NULL DEFAULT '',
  display_name TEXT NOT NULL DEFAULT '',
  age INTEGER NOT NULL DEFAULT 0,
  category TEXT NOT NULL DEFAULT 'Libre',
  academy TEXT NOT NULL DEFAULT 'Independiente',
  academy_norm TEXT NOT NULL DEFAULT 'independiente',
  country_code TEXT NOT NULL DEFAULT 'PE',
  city TEXT NOT NULL DEFAULT 'Lima',
  city_norm TEXT NOT NULL DEFAULT 'lima',
  updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_lb_global
  ON leaderboard_scores (task_id, completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC);

CREATE INDEX IF NOT EXISTS idx_lb_country
  ON leaderboard_scores (task_id, country_code, completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC);

CREATE INDEX IF NOT EXISTS idx_lb_city
  ON leaderboard_scores (task_id, country_code, city_norm, completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC);

-- Tabla privada AUT-CHESSVOICE-27 (sincronización multi-dispositivo por Google `sub`)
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

-- Tabla idempotente AUT-25 para relay de transmisión Lichess Broadcast (sin tokens en el APK)
CREATE TABLE IF NOT EXISTS broadcast_events (
  session_id TEXT NOT NULL,
  seq INTEGER NOT NULL CHECK (seq > 0),
  round INTEGER NOT NULL CHECK (round > 0),
  board INTEGER NOT NULL CHECK (board > 0),
  pgn TEXT NOT NULL,
  sender_role TEXT NOT NULL,
  discrepancy_count INTEGER NOT NULL DEFAULT 0 CHECK (discrepancy_count >= 0),
  created_at INTEGER NOT NULL,
  PRIMARY KEY (session_id, seq)
);

CREATE INDEX IF NOT EXISTS idx_broadcast_round_board
  ON broadcast_events (session_id, round, board, seq DESC);

-- Tabla espejo en vivo sin token AUT-53/54 (casual TTL 1 h, tournament 24 h, simul 12 h)
CREATE TABLE IF NOT EXISTS live_mirror_rooms (
  room_id TEXT PRIMARY KEY,
  mode TEXT NOT NULL CHECK (mode IN ('casual', 'tournament', 'simul')),
  white_name TEXT NOT NULL,
  black_name TEXT NOT NULL,
  event_name TEXT NOT NULL DEFAULT 'Partida Reyes del Ajedrez',
  round_num INTEGER NOT NULL DEFAULT 1,
  board_num INTEGER NOT NULL DEFAULT 1,
  fen TEXT NOT NULL,
  pgn TEXT NOT NULL,
  result TEXT NOT NULL DEFAULT '*',
  eval_cp INTEGER,
  mate_in INTEGER,
  best_lines_json TEXT NOT NULL DEFAULT '[]',
  tournament_ref TEXT NOT NULL DEFAULT '',
  board_uid TEXT NOT NULL DEFAULT '',
  seq INTEGER NOT NULL CHECK (seq > 0),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_live_mirror_expires
  ON live_mirror_rooms (expires_at);

-- Cola de propuestas de resultado para árbitro AUT-54 (nunca auto-confirmadas, sin `sid`)
CREATE TABLE IF NOT EXISTS tournament_result_proposals (
  id TEXT PRIMARY KEY,
  tournament_ref TEXT NOT NULL,
  board_uid TEXT NOT NULL,
  round_num INTEGER NOT NULL CHECK (round_num > 0),
  white_name TEXT NOT NULL,
  black_name TEXT NOT NULL,
  proposed_result TEXT NOT NULL CHECK (proposed_result IN ('1-0', '0-1', '1/2-1/2')),
  pgn TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'pending_arbiter' CHECK (status IN ('pending_arbiter', 'approved', 'rejected')),
  created_at INTEGER NOT NULL,
  decided_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_proposals_tournament
  ON tournament_result_proposals (tournament_ref, round_num, status);

-- Mapeo aditivo AUT-57: torneo/mesa -> Lichess Broadcast (sin tokens, sin correos, sin `sid`)
CREATE TABLE IF NOT EXISTS lichess_broadcast_mappings (
  tournament_ref TEXT NOT NULL,
  board_uid TEXT NOT NULL,
  lichess_round_id TEXT NOT NULL,
  board_number INTEGER NOT NULL CHECK (board_number > 0 AND board_number <= 999),
  enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
  lichess_relay_status TEXT NOT NULL DEFAULT 'idle',
  lichess_relay_error TEXT NOT NULL DEFAULT '',
  lichess_relay_retry_after_ms INTEGER NOT NULL DEFAULT 0,
  lichess_relay_updated_at INTEGER,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (tournament_ref, board_uid)
);

CREATE INDEX IF NOT EXISTS idx_lichess_mappings_round
  ON lichess_broadcast_mappings (lichess_round_id, enabled, board_number);

-- Tabla aditiva AUT-70: presencia en vivo (sin correos, tokens ni sid; excluye invitados)
CREATE TABLE IF NOT EXISTS user_presence (
  player_id TEXT PRIMARY KEY,
  display_name TEXT NOT NULL,
  country_code TEXT NOT NULL DEFAULT 'PE',
  last_seen_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_presence_last_seen
  ON user_presence (last_seen_ms DESC);
