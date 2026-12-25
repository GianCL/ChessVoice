#!/usr/bin/env python3
"""
Curador local de base SQLite ligera para Puzzle Storm (`AUT-64-PUZZLE-STORM`).
- Fuera del APK: NUNCA incluye el CSV masivo de Lichess en Git ni en el APK.
- Formato CSV esperado (Lichess CC0):
  PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,...
- Filtros de alta calidad:
  Popularity >= 85, NbPlays >= 100, longitud corta (2..6 semijugadas).
- Si no existe CSV en disco, extrae posiciones/títulos reales de `app/src/main/assets/tactics/`
  como fallback local verificable SIN inventar datos de Lichess.
"""

from __future__ import annotations

import argparse
import csv
import glob
import os
import re
import sqlite3
import sys

MIN_POPULARITY = 85
MIN_NB_PLAYS = 100
MIN_MOVES = 2
MAX_MOVES = 6


def init_db(db_path: str) -> sqlite3.Connection:
    os.makedirs(os.path.dirname(os.path.abspath(db_path)), exist_ok=True)
    if os.path.exists(db_path):
        os.remove(db_path)
    conn = sqlite3.connect(db_path)
    conn.execute(
        """
        CREATE TABLE puzzles (
            puzzle_id TEXT PRIMARY KEY,
            fen TEXT NOT NULL,
            moves TEXT NOT NULL,
            rating INTEGER NOT NULL,
            popularity INTEGER NOT NULL,
            nb_plays INTEGER NOT NULL,
            themes TEXT NOT NULL,
            source TEXT NOT NULL
        )
        """
    )
    return conn


def build_from_lichess_csv(conn: sqlite3.Connection, csv_path: str, limit: int = 50000) -> int:
    inserted = 0
    batch: list[tuple] = []
    with open(csv_path, "r", encoding="utf-8", newline="") as fp:
        reader = csv.DictReader(fp)
        for row in reader:
            try:
                pid = (row.get("PuzzleId") or "").strip()
                fen = (row.get("FEN") or "").strip()
                moves_raw = (row.get("Moves") or "").strip()
                rating = int((row.get("Rating") or "0").strip())
                popularity = int((row.get("Popularity") or "0").strip())
                nb_plays = int((row.get("NbPlays") or "0").strip())
                themes = (row.get("Themes") or "").strip()
            except ValueError:
                continue

            if not pid or not fen or not moves_raw:
                continue
            move_count = len(moves_raw.split())
            if popularity < MIN_POPULARITY or nb_plays < MIN_NB_PLAYS:
                continue
            if not (MIN_MOVES <= move_count <= MAX_MOVES):
                continue

            batch.append((pid, fen, moves_raw, rating, popularity, nb_plays, themes, "lichess_cc0"))
            if len(batch) >= 1000:
                conn.executemany(
                    "INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)", batch
                )
                inserted += len(batch)
                batch.clear()
                if inserted >= limit:
                    break
    if batch and inserted < limit:
        remaining = limit - inserted
        conn.executemany(
            "INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)", batch[:remaining]
        )
        inserted += min(len(batch), remaining)
    return inserted


def build_fallback_from_assets_pgn(conn: sqlite3.Connection, tactics_dir: str, limit: int = 200) -> int:
    """Extrae entradas reales FEN/SAN de los PGN locales en `assets/tactics/` sin inventar datos."""
    pgn_files = sorted(glob.glob(os.path.join(tactics_dir, "**", "*.pgn"), recursive=True))
    fen_re = re.compile(r'^\[FEN\s+"([^"]+)"\]', re.M)
    event_re = re.compile(r'^\[Event\s+"([^"]+)"\]', re.M)
    comment_re = re.compile(r"\{[^}]*\}")
    num_re = re.compile(r"\d+\.+")

    inserted = 0
    for path in pgn_files:
        if inserted >= limit:
            break
        with open(path, "r", encoding="utf-8", errors="replace") as fp:
            content = fp.read()
        blocks = re.split(r'\n(?=\[Event\s+")', content)
        for idx, blk in enumerate(blocks):
            if inserted >= limit:
                break
            mf = fen_re.search(blk)
            if not mf:
                continue
            fen = mf.group(1).strip()
            me = event_re.search(blk)
            title = me.group(1).strip() if me else os.path.basename(path)
            body = blk.split("\n\n", 1)[1] if "\n\n" in blk else ""
            body = comment_re.sub(" ", body)
            body = num_re.sub(" ", body)
            tokens = [t for t in body.split() if t not in ("*", "1-0", "0-1", "1/2-1/2")]
            if not tokens:
                continue
            pid = f"local_{os.path.splitext(os.path.basename(path))[0]}_{idx}"
            moves_str = " ".join(tokens[:MAX_MOVES])
            conn.execute(
                "INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                (pid, fen, moves_str, 1100, 100, 0, "local_assets_pgn", title),
            )
            inserted += 1
    return inserted


def main() -> int:
    parser = argparse.ArgumentParser(description="Build compact SQLite DB for Puzzle Storm")
    parser.add_argument("--csv", default="", help="Path to Lichess CC0 puzzles CSV")
    parser.add_argument("--out", default="puzzles_storm_v1.db", help="Output SQLite DB path")
    parser.add_argument(
        "--fallback-tactics-dir",
        default=os.path.join("app", "src", "main", "assets", "tactics"),
        help="Fallback directory of existing local PGN assets",
    )
    parser.add_argument("--limit", type=int, default=50000, help="Max puzzles to export")
    args = parser.parse_args()

    conn = init_db(args.out)
    try:
        if args.csv and os.path.isfile(args.csv):
            count = build_from_lichess_csv(conn, args.csv, limit=args.limit)
            source = f"lichess_csv ({args.csv})"
        else:
            count = build_fallback_from_assets_pgn(conn, args.fallback_tactics_dir, limit=min(args.limit, 200))
            source = f"local_assets_fallback ({args.fallback_tactics_dir})"
        conn.execute("CREATE INDEX IF NOT EXISTS idx_storm_rating ON puzzles(rating)")
        conn.commit()
    finally:
        conn.close()

    size_b = os.path.getsize(args.out) if os.path.exists(args.out) else 0
    print(f"OK: puzzles={count} source={source} db={args.out} size_bytes={size_b}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
