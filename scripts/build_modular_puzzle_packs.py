#!/usr/bin/env python3
"""
Generador de paquetes modulares descargables para Reyes del Ajedrez (`AUT-65-MODULAR-PUZZLE-PACKS`).
- Fuera del APK base y de Git: NUNCA incluir CSV masivos ni `.db.gz` en el repositorio ni en el APK.
- A partir de un CSV local de Lichess (CC0):
  PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,...
  genera 6 archivos SQLite comprimidos (`.db.gz`) con índice `idx_storm_rating`:
    - storm_basic
    - mates_patterns
    - tactical_motifs
    - endgames
    - openings_tactics
    - master_pack
- Genera `puzzle_packs_manifest.json` con:
  `id`, `titleEs`, `descriptionEs`, `puzzleCount`, `compressedBytes`, `sha256`, `downloadUrl`, `version`.
- Incluye fallback local verificable desde `app/src/main/assets/tactics/` cuando no se pasa CSV.
"""

from __future__ import annotations

import argparse
import csv
import glob
import gzip
import hashlib
import json
import os
import re
import sqlite3
import tempfile
from dataclasses import dataclass

MIN_POPULARITY = 85
MIN_NB_PLAYS = 100
DEFAULT_VERSION = "1.0.0"
DEFAULT_BASE_URL = "https://github.com/GianCL/ChessVoice/releases/download/puzzle-packs-v1"


@dataclass(frozen=True)
class PackSpec:
    pack_id: str
    title_es: str
    description_es: str
    min_moves: int
    max_moves: int
    min_rating: int
    max_rating: int
    required_themes: tuple[str, ...]
    max_puzzles: int


PACK_SPECS: tuple[PackSpec, ...] = (
    PackSpec(
        pack_id="storm_basic",
        title_es="Tormenta básica",
        description_es="Ejercicios rápidos de 2 a 4 semijugadas (700–1600 Elo) para Puzzle Storm.",
        min_moves=2,
        max_moves=4,
        min_rating=700,
        max_rating=1600,
        required_themes=(),
        max_puzzles=25000,
    ),
    PackSpec(
        pack_id="mates_patterns",
        title_es="Patrones de mate",
        description_es="Mate en 1, 2 y 3, pasillo, coz, Anastasia, Boden, árabe y redes de mate.",
        min_moves=2,
        max_moves=8,
        min_rating=600,
        max_rating=2600,
        required_themes=(
            "mate",
            "mateIn1",
            "mateIn2",
            "mateIn3",
            "backRankMate",
            "smotheredMate",
            "arabianMate",
            "bodenMate",
            "anastasiaMate",
            "dovetailMate",
            "hookMate",
        ),
        max_puzzles=25000,
    ),
    PackSpec(
        pack_id="tactical_motifs",
        title_es="Motivos tácticos",
        description_es="Horquillas, clavadas, enfiladas, descubiertas, desviación y atracción.",
        min_moves=2,
        max_moves=8,
        min_rating=700,
        max_rating=2500,
        required_themes=(
            "fork",
            "pin",
            "skewer",
            "discoveredAttack",
            "deflection",
            "attraction",
            "doubleCheck",
            "xRayAttack",
            "interference",
            "clearance",
        ),
        max_puzzles=30000,
    ),
    PackSpec(
        pack_id="endgames",
        title_es="Finales",
        description_es="Finales de peones, torres, caballos, alfiles, dama y coronaciones decisivas.",
        min_moves=2,
        max_moves=10,
        min_rating=700,
        max_rating=2800,
        required_themes=(
            "endgame",
            "pawnEndgame",
            "rookEndgame",
            "knightEndgame",
            "bishopEndgame",
            "queenEndgame",
            "promotion",
            "underPromotion",
        ),
        max_puzzles=20000,
    ),
    PackSpec(
        pack_id="openings_tactics",
        title_es="Táctica en aperturas",
        description_es="Trampas de apertura, piezas atrapadas, piezas sueltas y ataques a f2/f7.",
        min_moves=2,
        max_moves=6,
        min_rating=700,
        max_rating=2400,
        required_themes=(
            "opening",
            "trappedPiece",
            "hangingPiece",
            "attackingF2F7",
        ),
        max_puzzles=20000,
    ),
    PackSpec(
        pack_id="master_pack",
        title_es="Nivel maestro (1800+)",
        description_es="Combinaciones exigentes y cálculo profundo para subir Elo por encima de 1800.",
        min_moves=2,
        max_moves=10,
        min_rating=1800,
        max_rating=4000,
        required_themes=(),
        max_puzzles=25000,
    ),
)


def create_pack_db(db_path: str) -> sqlite3.Connection:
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


def finalize_and_compress_db(conn: sqlite3.Connection, db_path: str, gz_path: str) -> tuple[int, int, str]:
    count = conn.execute("SELECT COUNT(*) FROM puzzles").fetchone()[0]
    conn.execute("CREATE INDEX IF NOT EXISTS idx_storm_rating ON puzzles(rating)")
    conn.commit()
    conn.close()

    h = hashlib.sha256()
    with open(db_path, "rb") as src, gzip.open(gz_path, "wb", compresslevel=9) as dst:
        while True:
            chunk = src.read(64 * 1024)
            if not chunk:
                break
            dst.write(chunk)

    with open(gz_path, "rb") as fp:
        while True:
            chunk = fp.read(64 * 1024)
            if not chunk:
                break
            h.update(chunk)

    compressed_bytes = os.path.getsize(gz_path)
    return count, compressed_bytes, h.hexdigest()


def build_from_lichess_csv(csv_path: str, out_dir: str, version: str, base_url: str, max_per_pack: int | None) -> dict:
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        conns: dict[str, sqlite3.Connection] = {}
        db_paths: dict[str, str] = {}
        counts: dict[str, int] = {}
        batches: dict[str, list[tuple]] = {}
        theme_sets: dict[str, set[str]] = {p.pack_id: set(p.required_themes) for p in PACK_SPECS}
        limits: dict[str, int] = {
            p.pack_id: min(p.max_puzzles, max_per_pack) if max_per_pack else p.max_puzzles
            for p in PACK_SPECS
        }

        for p in PACK_SPECS:
            dp = os.path.join(tmp, f"{p.pack_id}.db")
            db_paths[p.pack_id] = dp
            conns[p.pack_id] = create_pack_db(dp)
            counts[p.pack_id] = 0
            batches[p.pack_id] = []

        with open(csv_path, "r", encoding="utf-8", newline="") as fp:
            reader = csv.DictReader(fp)
            for row in reader:
                if all(counts[p.pack_id] >= limits[p.pack_id] for p in PACK_SPECS):
                    break
                try:
                    pid = (row.get("PuzzleId") or "").strip()
                    fen = (row.get("FEN") or "").strip()
                    moves_raw = (row.get("Moves") or "").strip()
                    rating = int((row.get("Rating") or "0").strip())
                    popularity = int((row.get("Popularity") or "0").strip())
                    nb_plays = int((row.get("NbPlays") or "0").strip())
                    themes_raw = (row.get("Themes") or "").strip()
                except ValueError:
                    continue

                if not pid or not fen or not moves_raw:
                    continue
                if popularity < MIN_POPULARITY or nb_plays < MIN_NB_PLAYS:
                    continue
                move_count = len(moves_raw.split())
                row_themes = set(themes_raw.split()) if themes_raw else set()

                for p in PACK_SPECS:
                    if counts[p.pack_id] >= limits[p.pack_id]:
                        continue
                    if not (p.min_moves <= move_count <= p.max_moves):
                        continue
                    if not (p.min_rating <= rating <= p.max_rating):
                        continue
                    req = theme_sets[p.pack_id]
                    if req and row_themes.isdisjoint(req):
                        continue
                    batches[p.pack_id].append(
                        (pid, fen, moves_raw, rating, popularity, nb_plays, themes_raw, "lichess_cc0")
                    )
                    counts[p.pack_id] += 1
                    if len(batches[p.pack_id]) >= 1000:
                        conns[p.pack_id].executemany(
                            "INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            batches[p.pack_id],
                        )
                        batches[p.pack_id].clear()

        entries = []
        clean_base_url = base_url.rstrip("/")
        for p in PACK_SPECS:
            if batches[p.pack_id]:
                conns[p.pack_id].executemany(
                    "INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    batches[p.pack_id],
                )
            gz_path = os.path.join(out_dir, f"{p.pack_id}.db.gz")
            final_count, gz_bytes, sha256 = finalize_and_compress_db(conns[p.pack_id], db_paths[p.pack_id], gz_path)
            entries.append(
                {
                    "id": p.pack_id,
                    "titleEs": p.title_es,
                    "descriptionEs": p.description_es,
                    "puzzleCount": final_count,
                    "compressedBytes": gz_bytes,
                    "sha256": sha256,
                    "downloadUrl": f"{clean_base_url}/{p.pack_id}.db.gz",
                    "version": version,
                }
            )

    return {"version": version, "source": "lichess_cc0", "packs": entries}


def build_fallback_from_assets(tactics_dir: str, out_dir: str, version: str, base_url: str) -> dict:
    """Fallback de smoke-test con PGN locales reales (`assets/tactics/`), sin inventar datos de Lichess."""
    os.makedirs(out_dir, exist_ok=True)
    pgn_files = sorted(glob.glob(os.path.join(tactics_dir, "**", "*.pgn"), recursive=True))
    fen_re = re.compile(r'^\[FEN\s+"([^"]+)"\]', re.M)
    event_re = re.compile(r'^\[Event\s+"([^"]+)"\]', re.M)
    comment_re = re.compile(r"\{[^}]*\}")
    num_re = re.compile(r"\d+\.+")

    rows: list[tuple] = []
    for path in pgn_files:
        if len(rows) >= 600:
            break
        with open(path, "r", encoding="utf-8", errors="replace") as fp:
            content = fp.read()
        blocks = re.split(r'\n(?=\[Event\s+")', content)
        for idx, blk in enumerate(blocks):
            if len(rows) >= 600:
                break
            mf = fen_re.search(blk)
            if not mf:
                continue
            fen = mf.group(1).strip()
            me = event_re.search(blk)
            title = me.group(1).strip() if me else os.path.basename(path)
            body = blk.split("\n\n", 1)[1] if "\n\n" in blk else ""
            body = num_re.sub(" ", comment_re.sub(" ", body))
            tokens = [t for t in body.split() if t not in ("*", "1-0", "0-1", "1/2-1/2")]
            if not tokens:
                continue
            pid = f"local_{os.path.splitext(os.path.basename(path))[0]}_{idx}"
            rows.append((pid, fen, " ".join(tokens[:6]), 1050 + (idx % 10) * 90, 100, 0, "local_assets_pgn", title))

    entries = []
    clean_base_url = base_url.rstrip("/")
    with tempfile.TemporaryDirectory() as tmp:
        for p_idx, p in enumerate(PACK_SPECS):
            dp = os.path.join(tmp, f"{p.pack_id}.db")
            conn = create_pack_db(dp)
            slice_rows = rows[p_idx * 40 : (p_idx + 1) * 40] or rows[:40]
            conn.executemany("INSERT OR IGNORE INTO puzzles VALUES (?, ?, ?, ?, ?, ?, ?, ?)", slice_rows)
            gz_path = os.path.join(out_dir, f"{p.pack_id}.db.gz")
            final_count, gz_bytes, sha256 = finalize_and_compress_db(conn, dp, gz_path)
            entries.append(
                {
                    "id": p.pack_id,
                    "titleEs": p.title_es,
                    "descriptionEs": p.description_es,
                    "puzzleCount": final_count,
                    "compressedBytes": gz_bytes,
                    "sha256": sha256,
                    "downloadUrl": f"{clean_base_url}/{p.pack_id}.db.gz",
                    "version": version,
                }
            )

    return {"version": version, "source": "local_assets_fallback", "packs": entries}


def main() -> int:
    parser = argparse.ArgumentParser(description="Build modular gzipped SQLite puzzle packs and manifest")
    parser.add_argument("--csv", default="", help="Path to local Lichess CC0 puzzles CSV")
    parser.add_argument("--out-dir", default="dist_puzzle_packs", help="Output directory for .db.gz and manifest")
    parser.add_argument(
        "--fallback-tactics-dir",
        default=os.path.join("app", "src", "main", "assets", "tactics"),
        help="Fallback directory of existing local PGN assets",
    )
    parser.add_argument("--version", default=DEFAULT_VERSION, help="Manifest version string")
    parser.add_argument("--base-url", default=DEFAULT_BASE_URL, help="Base HTTPS URL for downloadUrl entries")
    parser.add_argument("--max-per-pack", type=int, default=0, help="Optional cap per pack (0 = spec default)")
    args = parser.parse_args()

    cap = args.max_per_pack if args.max_per_pack > 0 else None
    if args.csv and os.path.isfile(args.csv):
        manifest = build_from_lichess_csv(args.csv, args.out_dir, args.version, args.base_url, cap)
    else:
        manifest = build_fallback_from_assets(args.fallback_tactics_dir, args.out_dir, args.version, args.base_url)

    manifest_path = os.path.join(args.out_dir, "puzzle_packs_manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as fp:
        json.dump(manifest, fp, ensure_ascii=False, indent=2)

    print(f"OK: source={manifest['source']} packs={len(manifest['packs'])} manifest={manifest_path}")
    for p in manifest["packs"]:
        print(
            f"  - {p['id']}: count={p['puzzleCount']} bytes={p['compressedBytes']} sha256={p['sha256'][:12]}..."
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
