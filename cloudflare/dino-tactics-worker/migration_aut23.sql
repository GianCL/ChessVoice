-- Migración segura AUT-CHESSVOICE-23 sobre tabla existente `leaderboard_scores` en D1
ALTER TABLE leaderboard_scores ADD COLUMN display_name TEXT NOT NULL DEFAULT '';
ALTER TABLE leaderboard_scores ADD COLUMN email TEXT NOT NULL DEFAULT '';
ALTER TABLE leaderboard_scores ADD COLUMN full_name TEXT NOT NULL DEFAULT '';
ALTER TABLE leaderboard_scores ADD COLUMN age INTEGER NOT NULL DEFAULT 0;
ALTER TABLE leaderboard_scores ADD COLUMN category TEXT NOT NULL DEFAULT 'Libre';
ALTER TABLE leaderboard_scores ADD COLUMN academy TEXT NOT NULL DEFAULT 'Independiente';
ALTER TABLE leaderboard_scores ADD COLUMN academy_norm TEXT NOT NULL DEFAULT 'independiente';

UPDATE leaderboard_scores SET display_name = nickname WHERE display_name = '';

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
