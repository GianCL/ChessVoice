CREATE TABLE IF NOT EXISTS leaderboard_scores (
  task_id TEXT NOT NULL,
  nickname TEXT NOT NULL,
  completed_count INTEGER NOT NULL CHECK (completed_count >= 0),
  total_count INTEGER NOT NULL CHECK (total_count > 0),
  lives_left INTEGER NOT NULL CHECK (lives_left >= 0 AND lives_left <= 3),
  elapsed_ms INTEGER NOT NULL CHECK (elapsed_ms > 0),
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (task_id, nickname)
);

CREATE INDEX IF NOT EXISTS idx_leaderboard_rank
  ON leaderboard_scores (task_id, completed_count DESC, lives_left DESC, elapsed_ms ASC);
