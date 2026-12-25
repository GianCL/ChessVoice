-- Migración aditiva AUT-57: mapeo torneo/mesa -> Lichess Broadcast (sin DROP TABLE, sin tokens ni correos ni sid)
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
