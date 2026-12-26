-- AUT-93: Relojes autoritativos en servidor para Online PvP (100% aditivo y retrocompatible)
ALTER TABLE live_matches ADD COLUMN turn_started_at_ms INTEGER NOT NULL DEFAULT 0;
ALTER TABLE live_matches ADD COLUMN white_remaining_ms INTEGER NOT NULL DEFAULT 300000;
ALTER TABLE live_matches ADD COLUMN black_remaining_ms INTEGER NOT NULL DEFAULT 300000;
ALTER TABLE live_matches ADD COLUMN increment_ms INTEGER NOT NULL DEFAULT 0;
