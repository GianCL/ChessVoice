"""
Torneo reproducible de calibración ampliada para Reyes del Ajedrez v1.2 (AUT-CHESSVOICE-10).

Diseño por defecto:
- >= 100 partidas por perfil evaluado (`--games-per-profile 100`), colores alternados (50 pares B/N)
  sobre las 50 aperturas balanceadas de `docs/aut08/pareos.py`.
- Tiempo de pensamiento configurable de 200 a 300 ms por jugada (`--movetime-ms 250` por defecto).
- Anclas fijas escalonadas (`anchor_1200`, `anchor_1600`, `anchor_2000`, `anchor_2400`) para evitar
  compresión de bandas y obtener intervalos de incertidumbre estrechos (IC 95% bootstrap).
- Evaluación separada del perfil `maestro` (Stockfish 16 NNUE) cuando se proporciona `--stockfish-exe`.
- Análisis explícito de discrepancia entre dificultad nominal orientativa y rendimiento observado.

Ejemplo rápido de validación (200 ms, 12 partidas/perfil):
    python -u -B scripts/run_extended_calibration_100g.py --games-per-profile 12 --movetime-ms 200 --out-dir docs/aut10/validacion_200ms

Ejemplo torneo completo nocturno (>=100 partidas/perfil, 250 ms):
    python -u -B scripts/run_extended_calibration_100g.py --games-per-profile 100 --movetime-ms 250 --workers 6 --out-dir docs/aut10/torneo_100g
"""
import argparse
import concurrent.futures
import csv
import datetime
import json
import math
import pathlib
import random
import sqlite3
import statistics
import sys
import time
import chess
import chess.engine
import chess.pgn

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEFAULT_RODENT = pathlib.Path(r"E:\Proyectos\ChessVoice-AUT08\build\aut08-lab\rodent\rodent.exe")
BOOK_DB = ROOT / "app" / "src" / "main" / "assets" / "openings" / "repertoires_v1.db"
sys.path.insert(0, str(ROOT / "docs" / "aut08"))
import pareos

DEFAULTS = dict(
    OwnAttack=100, OppAttack=100, OwnMobility=100, OppMobility=100,
    KeepPawn=0, KeepKnight=0, KeepBishop=0, KeepRook=0, KeepQueen=0,
    BishopPairMg=51, BishopPairEg=51, KnightLikesClosed=6, KingTropism=20,
    PassedPawns=100, PawnStructure=100, PawnShield=119, PawnStorm=99,
    Outposts=100, Lines=100, Contempt=0, Selectivity=175, SearchSkill=10, SlowMover=100,
)

# Perfiles sincronizados con BuiltInPersonalities.kt (incluyendo ajustes progresivos v1.2)
PROFILES = {
    "principiante": dict(name="Lucas Soto",   nominal=650,  uci_elo=800,  depth=2, multipv=8, noise=220, max_book=4,  engine="rodent",
                         opts=dict(OwnAttack=85, OppAttack=75, OwnMobility=95, SearchSkill=0, Contempt=0)),
    "lab08_nora":   dict(name="Nora Alba",    nominal=650,  uci_elo=800,  depth=2, multipv=7, noise=195, max_book=5,  engine="rodent",
                         opts=dict(OwnAttack=80, OppAttack=125, KeepPawn=45, KeepKnight=25, KeepBishop=25, KeepRook=35, KeepQueen=60, SearchSkill=0, Contempt=-5)),
    "lab08_tomas":  dict(name="Tomás Lago",   nominal=950,  uci_elo=950,  depth=4, multipv=1, noise=0,   max_book=6,  engine="rodent",
                         opts=dict(OwnAttack=170, OppAttack=75, OwnMobility=130, PawnStorm=145, KeepQueen=70, SearchSkill=3, Contempt=22)),
    "lab08_elisa":  dict(name="Elisa Robles", nominal=950,  uci_elo=950,  depth=4, multipv=1, noise=0,   max_book=6,  engine="rodent",
                         opts=dict(OwnAttack=70, OppAttack=165, PawnShield=165, PawnStructure=135, KeepQueen=15, SearchSkill=3, Contempt=-12)),
    "equilibrado":  dict(name="Sofía Ríos",   nominal=1450, uci_elo=1480, depth=None, multipv=1, noise=0, max_book=8,  engine="rodent",
                         opts=dict(OwnAttack=105, OppAttack=105, OwnMobility=108, PawnStructure=110, SearchSkill=7, Contempt=5)),
    "atacante":     dict(name="Mateo Vega",   nominal=1550, uci_elo=1550, depth=None, multipv=1, noise=0, max_book=10, engine="rodent",
                         opts=dict(OwnAttack=220, OppAttack=75, OwnMobility=135, KeepQueen=100, KingTropism=55, PawnStorm=160, SearchSkill=8, Contempt=35)),
    "lab08_leo":    dict(name="Leo Rivas",    nominal=1550, uci_elo=1550, depth=None, multipv=1, noise=0, max_book=9,  engine="rodent",
                         opts=dict(OwnAttack=75, OppAttack=150, KeepQueen=0, KeepRook=10, PassedPawns=145, PawnStructure=135, SearchSkill=8, Contempt=-15)),
    "defensivo":    dict(name="Elena Cruz",   nominal=1600, uci_elo=1600, depth=None, multipv=1, noise=0, max_book=10, engine="rodent",
                         opts=dict(OwnAttack=65, OppAttack=210, PawnShield=175, PawnStructure=150, KeepQueen=15, SearchSkill=8, Contempt=-20)),
    "lab08_ines":   dict(name="Inés Montes",  nominal=1600, uci_elo=1600, depth=None, multipv=1, noise=0, max_book=10, engine="rodent",
                         opts=dict(OwnAttack=135, OppAttack=165, OwnMobility=140, Outposts=140, Selectivity=185, SearchSkill=8, Contempt=15)),
    "tactico":      dict(name="Diego Lara",   nominal=1800, uci_elo=1800, depth=None, multipv=1, noise=0, max_book=10, engine="rodent",
                         opts=dict(OwnAttack=185, OppAttack=110, OwnMobility=150, OppMobility=135, KeepQueen=90, Selectivity=200, SearchSkill=9, Contempt=25)),
    "posicional":   dict(name="Clara Solís",  nominal=1850, uci_elo=1850, depth=None, multipv=1, noise=0, max_book=12, engine="rodent",
                         opts=dict(OwnAttack=90, OwnMobility=135, Outposts=155, Lines=140, PawnStructure=150, BishopPairMg=75, BishopPairEg=95, SearchSkill=9, Contempt=10)),
    "avanzado":     dict(name="Andrés Mora",  nominal=2100, uci_elo=2160, depth=None, multipv=1, noise=0, max_book=12, engine="rodent",
                         opts=dict(OwnAttack=120, OppAttack=115, OwnMobility=125, Outposts=135, PassedPawns=145, PawnStructure=130, BishopPairEg=85, SearchSkill=10, Contempt=15)),
    "lab08_saul":   dict(name="Saúl Vidal",   nominal=2100, uci_elo=2220, depth=None, multipv=1, noise=0, max_book=12, engine="rodent",
                         opts=dict(OwnAttack=235, OppAttack=70, OwnMobility=150, KingTropism=65, PawnStorm=165, KeepPawn=0, KeepQueen=100, SearchSkill=10, Contempt=45)),
    "lab08_ada":    dict(name="Ada Bernal",   nominal=2300, uci_elo=2360, depth=None, multipv=1, noise=0, max_book=14, engine="rodent",
                         opts=dict(OwnAttack=85, OppAttack=135, KeepQueen=10, PassedPawns=175, PawnStructure=155, BishopPairEg=100, Outposts=135, SearchSkill=10, Contempt=8)),
    "lab08_bruno":  dict(name="Bruno Pazos",  nominal=2500, uci_elo=2500, depth=None, multipv=1, noise=0, max_book=14, engine="rodent",
                         opts=dict(KnightLikesClosed=10, PawnStructure=165, Outposts=155, OppAttack=145, KeepKnight=40, KeepPawn=30, SearchSkill=10, Contempt=12)),
    "maestro":      dict(name="Valeria Paz",  nominal=2700, uci_elo=None, depth=None, multipv=1, noise=0, max_book=16, engine="stockfish", opts=dict()),
    # Anclas fijas escalonadas sin libro
    "anchor_1200":  dict(name="Ancla Rodent 1200", nominal=1200, uci_elo=1200, depth=None, multipv=1, noise=0, max_book=0, engine="rodent", opts=dict()),
    "anchor_1600":  dict(name="Ancla Rodent 1600", nominal=1600, uci_elo=1600, depth=None, multipv=1, noise=0, max_book=0, engine="rodent", opts=dict()),
    "anchor_2000":  dict(name="Ancla Rodent 2000", nominal=2000, uci_elo=2000, depth=None, multipv=1, noise=0, max_book=0, engine="rodent", opts=dict()),
    "anchor_2400":  dict(name="Ancla Rodent 2400", nominal=2400, uci_elo=2400, depth=None, multipv=1, noise=0, max_book=0, engine="rodent", opts=dict()),
}


def cv_rep_key(board: chess.Board) -> str:
    rights = (1 if board.has_kingside_castling_rights(chess.WHITE) else 0) | \
             (2 if board.has_queenside_castling_rights(chess.WHITE) else 0) | \
             (4 if board.has_kingside_castling_rights(chess.BLACK) else 0) | \
             (8 if board.has_queenside_castling_rights(chess.BLACK) else 0)
    ep = board.ep_square if (board.ep_square is not None and board.has_legal_en_passant()) else -1
    return f"{board.board_fen()} {'w' if board.turn else 'b'} {rights} {ep}"


def load_book():
    con = sqlite3.connect(str(BOOK_DB))
    rows = con.execute("""
        SELECT c.profile, c.side, c.pos, c.move, c.weight, l.eco
        FROM candidates AS c
        JOIN assignment AS a ON a.profile = c.profile AND a.side = c.side
        JOIN line AS l ON l.book = a.book AND l.side = c.side AND l.pos = c.pos AND l.move = c.move
    """).fetchall()
    con.close()
    lut = {}
    for prof, side, pos, mv, w, eco in rows:
        lut.setdefault((prof, side, pos), []).append((mv, w, eco))
    return lut


def pick_move(eng, board, cfg_p, movetime_sec, rng):
    if cfg_p["engine"] == "stockfish":
        eng.configure({"Threads": 1, "Hash": 32, "UCI_LimitStrength": False, "Skill Level": 20})
        return eng.play(board, chess.engine.Limit(time=movetime_sec)).move

    opts = {"UseBook": False, "Threads": 1, "Hash": 16, "UCI_LimitStrength": True, "UCI_Elo": cfg_p["uci_elo"]}
    for k, v in DEFAULTS.items():
        opts[k] = cfg_p["opts"].get(k, v)
    eng.configure(opts)
    lim = chess.engine.Limit(time=movetime_sec, depth=cfg_p["depth"]) if cfg_p["depth"] else chess.engine.Limit(time=movetime_sec)

    if cfg_p["noise"] > 0 and cfg_p["multipv"] > 1:
        infos = eng.analyse(board, lim, multipv=cfg_p["multipv"])
        if not isinstance(infos, list):
            infos = [infos]
        cands = []
        for info in infos:
            pv = info.get("pv")
            sc = info.get("score")
            if not pv or not sc:
                continue
            mv = pv[0]
            if mv not in board.legal_moves:
                continue
            pov = sc.pov(board.turn)
            if pov.is_mate():
                m = pov.mate()
                if m == 0:
                    continue
                cp = 25000 - m * 50 if (m and m > 0) else -25000 - (m or 0) * 50
            else:
                cp = pov.score() or 0
            cands.append((mv, cp))
        if not cands:
            return eng.play(board, lim).move
        safe = [(m, c) for m, c in cands if c > -10000] or cands
        best_cp = max(c for _, c in safe)
        eligible = [(m, c) for m, c in safe if best_cp - c <= 260] or [max(safe, key=lambda x: x[1])]
        temp = float(cfg_p["noise"])
        weights = [math.exp(min(0.0, (c - best_cp) / temp)) for _, c in eligible]
        r = rng.random() * sum(weights)
        for (m, _), w in zip(eligible, weights):
            r -= w
            if r <= 0:
                return m
        return eligible[0][0]
    return eng.play(board, lim).move


def run_game(job):
    gidx, white_id, black_id, opening_moves, seed, movetime_sec, max_plies, rodent_exe, sf_exe = job
    book = load_book()
    rng = random.Random(seed)
    board = chess.Board()
    for u in opening_moves.split():
        board.push_uci(u)

    def spawn(pid):
        exe = sf_exe if PROFILES[pid]["engine"] == "stockfish" else rodent_exe
        return chess.engine.SimpleEngine.popen_uci(str(exe), cwd=str(pathlib.Path(exe).parent), timeout=20)

    ew, eb = spawn(white_id), spawn(black_id)
    stats = {s: dict(moves=0, book=0, checks=0, caps=0, castled=0, qtrade=0, sac=0, ecos=set()) for s in ("w", "b")}
    try:
        while not board.is_game_over(claim_draw=True) and len(board.move_stack) < max_plies:
            is_w = board.turn == chess.WHITE
            sk = "w" if is_w else "b"
            pid = white_id if is_w else black_id
            pcfg = PROFILES[pid]
            mv = None
            if len(board.move_stack) < pcfg["max_book"]:
                cands = [(u, w, eco) for u, w, eco in book.get((pid, sk, cv_rep_key(board)), [])
                         if chess.Move.from_uci(u) in board.legal_moves and w > 0]
                if cands:
                    roll = rng.randrange(sum(w for _, w, _ in cands))
                    for u, w, eco in cands:
                        roll -= w
                        if roll < 0:
                            mv = chess.Move.from_uci(u)
                            stats[sk]["book"] += 1
                            if eco:
                                stats[sk]["ecos"].add(eco)
                            break
            if mv is None:
                mv = pick_move(ew if is_w else eb, board, pcfg, movetime_sec, rng)

            assert mv in board.legal_moves
            is_cap = board.is_capture(mv)
            is_castle = board.is_castling(mv)
            mp = board.piece_at(mv.from_square)
            vp = board.piece_at(mv.to_square)
            is_qt = bool(mp and mp.piece_type == chess.QUEEN and vp and vp.piece_type == chess.QUEEN)
            board.push(mv)
            s = stats[sk]
            s["moves"] += 1
            if is_cap: s["caps"] += 1
            if is_castle: s["castled"] = 1
            if is_qt: s["qtrade"] = 1
            if board.is_check(): s["checks"] += 1
            if mp and mp.piece_type != chess.PAWN and board.is_attacked_by(board.turn, mv.to_square):
                if not is_cap or (vp and vp.piece_type < mp.piece_type):
                    s["sac"] += 1
    finally:
        ew.quit()
        eb.quit()

    out = board.outcome(claim_draw=True)
    if out is not None:
        result, term = out.result(), out.termination.name
    else:
        vals = {chess.PAWN: 1, chess.KNIGHT: 3, chess.BISHOP: 3, chess.ROOK: 5, chess.QUEEN: 9}
        mat = sum((vals.get(p.piece_type, 0) if p.color == chess.WHITE else -vals.get(p.piece_type, 0))
                  for p in board.piece_map().values())
        result, term = ("1-0", "ADJUDICATED_MATERIAL") if mat >= 5 else (("0-1", "ADJUDICATED_MATERIAL") if mat <= -5 else ("1/2-1/2", "MAX_PLIES_DRAW"))

    g = chess.pgn.Game.from_board(board)
    g.headers["Event"] = f"ReyesDelAjedrez v1.2 Extended Calibration ({int(movetime_sec*1000)}ms)"
    g.headers["Site"] = "PC Local Reproducible Lab"
    g.headers["Date"] = datetime.date.today().strftime("%Y.%m.%d")
    g.headers["Round"] = str(gidx)
    g.headers["White"] = white_id
    g.headers["Black"] = black_id
    g.headers["Result"] = result
    g.headers["Seed"] = str(seed)
    g.headers["Termination"] = term
    pgn = g.accept(chess.pgn.StringExporter(headers=True, variations=False, comments=False))

    return dict(
        game_idx=gidx, white=white_id, black=black_id, opening=opening_moves, seed=seed,
        result=result, term=term, plies=len(board.move_stack),
        w_moves=stats["w"]["moves"], w_book=stats["w"]["book"], w_checks=stats["w"]["checks"],
        w_caps=stats["w"]["caps"], w_castled=stats["w"]["castled"], w_qtrade=stats["w"]["qtrade"], w_sac=stats["w"]["sac"],
        b_moves=stats["b"]["moves"], b_book=stats["b"]["book"], b_checks=stats["b"]["checks"],
        b_caps=stats["b"]["caps"], b_castled=stats["b"]["castled"], b_qtrade=stats["b"]["qtrade"], b_sac=stats["b"]["sac"],
        pgn=pgn,
    )


def fit_bt(players, games, anchor="anchor_1600", anchor_elo=1600.0):
    ratings = {p: float(PROFILES[p]["nominal"]) for p in players}
    for _ in range(500):
        grad = {p: 0.0 for p in players}
        for g in games:
            w, b, res = g["white"], g["black"], g["result"]
            sw = 1.0 if res == "1-0" else (0.0 if res == "0-1" else 0.5)
            ew = 1.0 / (1.0 + 10.0 ** ((ratings[b] - ratings[w]) / 400.0))
            d = sw - ew
            grad[w] += d
            grad[b] -= d
        for p in players:
            if p == anchor: continue
            ratings[p] += 24.0 * (grad[p] - 0.0004 * (ratings[p] - anchor_elo))
        shift = anchor_elo - ratings[anchor]
        for p in players:
            ratings[p] += shift
    return ratings


def bootstrap_ci(players, games, anchor="anchor_1600", n_boot=200, seed=101):
    rng = random.Random(seed)
    samples = {p: [] for p in players}
    n = len(games)
    for _ in range(n_boot):
        sub = [games[rng.randrange(n)] for _ in range(n)]
        r = fit_bt(players, sub, anchor=anchor)
        for p in players:
            samples[p].append(r[p])
    return {p: (round(sorted(samples[p])[int(0.025 * n_boot)], 1),
                round(sorted(samples[p])[int(0.975 * n_boot)], 1)) for p in players}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--games-per-profile", type=int, default=100, help="Partidas por perfil evaluado (par, >=2; default 100)")
    ap.add_argument("--movetime-ms", type=int, default=250, help="Tiempo por jugada en ms (recomendado 200..300)")
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--profiles", type=str, default="", help="Lista separada por comas de perfiles a evaluar (vacío = los 15 Rodent)")
    ap.add_argument("--rodent-exe", type=str, default=str(DEFAULT_RODENT))
    ap.add_argument("--stockfish-exe", type=str, default="", help="Ruta opcional a stockfish.exe Windows para evaluar Maestro por separado")
    ap.add_argument("--out-dir", type=str, default=str(ROOT / "docs" / "aut10" / "calibracion_ampliada"))
    ap.add_argument("--seed", type=int, default=20261001)
    args = ap.parse_args()

    out_dir = pathlib.Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    movetime_sec = args.movetime_ms / 1000.0
    anchors = ["anchor_1200", "anchor_1600", "anchor_2000", "anchor_2400"]

    if args.profiles.strip():
        target_profiles = [p.strip() for p in args.profiles.split(",") if p.strip()]
    else:
        target_profiles = [p for p in PROFILES if not p.startswith("anchor_") and p != "maestro"]
    if args.stockfish_exe and "maestro" not in target_profiles and not args.profiles.strip():
        target_profiles.append("maestro")

    openings = []
    seen = set()
    for _, _, _, _, _, moves, _ in pareos.schedule():
        if moves not in seen:
            seen.add(moves)
            openings.append(moves)

    # Conectar la escalera de anclas entre sí para que la escala relativa sea continua
    jobs = []
    gidx = 1
    ladder_pairs = max(2, min(10, args.games_per_profile // 4))
    for i in range(len(anchors) - 1):
        a1, a2 = anchors[i], anchors[i + 1]
        for k in range(ladder_pairs):
            op = openings[(i * 11 + k) % len(openings)]
            jobs.append((gidx, a1, a2, op, args.seed + gidx, movetime_sec, 160, args.rodent_exe, args.stockfish_exe)); gidx += 1
            jobs.append((gidx, a2, a1, op, args.seed + gidx, movetime_sec, 160, args.rodent_exe, args.stockfish_exe)); gidx += 1

    # Cada perfil juega pares alternando color contra las 2 anclas más cercanas a su banda nominal
    pairs_per_profile = max(2, args.games_per_profile // 2)
    for pid in target_profiles:
        nom = PROFILES[pid]["nominal"]
        nearest = sorted(anchors, key=lambda a: abs(PROFILES[a]["nominal"] - nom))[:2]
        for k in range(pairs_per_profile):
            opp = nearest[k % len(nearest)]
            op = openings[k % len(openings)]
            jobs.append((gidx, pid, opp, op, args.seed + gidx, movetime_sec, 160, args.rodent_exe, args.stockfish_exe)); gidx += 1
            jobs.append((gidx, opp, pid, op, args.seed + gidx, movetime_sec, 160, args.rodent_exe, args.stockfish_exe)); gidx += 1

    print(f"Ejecutando {len(jobs)} partidas reales ({args.games_per_profile}/perfil, {args.movetime_ms} ms/jugada, {args.workers} hilos)...", flush=True)
    t0 = time.perf_counter()
    results = []
    with concurrent.futures.ProcessPoolExecutor(max_workers=args.workers) as ex:
        for res in ex.map(run_game, jobs):
            results.append(res)
            if len(results) % 10 == 0 or len(results) == len(jobs):
                print(f"  Completadas {len(results)}/{len(jobs)} ({time.perf_counter() - t0:.1f}s)", flush=True)

    pgn_path = out_dir / "partidas_calibracion.pgn"
    with pgn_path.open("w", encoding="utf-8", newline="\n") as f:
        for r in results:
            f.write(r["pgn"] + "\n\n")

    players = sorted({r["white"] for r in results} | {r["black"] for r in results})
    elos = fit_bt(players, results, anchor="anchor_1600", anchor_elo=1600.0)
    cis = bootstrap_ci(players, results, anchor="anchor_1600", n_boot=200, seed=args.seed)

    agg = {p: dict(games=0, pts=0.0, draws=0, plies=[], moves=0, checks=0, caps=0, castled=0, qtrade=0, sac=0) for p in players}
    for r in results:
        sw = 1.0 if r["result"] == "1-0" else (0.0 if r["result"] == "0-1" else 0.5)
        for sk, pid, sc in [("w", r["white"], sw), ("b", r["black"], 1.0 - sw)]:
            a = agg[pid]
            a["games"] += 1; a["pts"] += sc
            if r["result"] == "1/2-1/2": a["draws"] += 1
            a["plies"].append(r["plies"])
            for k in ("moves", "checks", "caps", "castled", "qtrade", "sac"):
                a[k] += r[f"{sk}_{k}"]

    summary_csv = out_dir / "resumen_calibracion.csv"
    with summary_csv.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["profile", "persona", "nominal_est", "rel_elo_anchor1600", "delta_vs_nominal", "ci95_low", "ci95_high",
                    "games", "score_pct", "draw_pct", "avg_plies", "check_pct", "queen_trade_pct", "castle_pct"])
        print("\n=== RESUMEN CALIBRACIÓN AMPLIADA (ANCLA anchor_1600 = 1600.0, NO FIDE) ===")
        for p in sorted(players, key=lambda x: elos[x]):
            a = agg[p]; g = max(1, a["games"]); m = max(1, a["moves"])
            delta = round(elos[p] - PROFILES[p]["nominal"], 1)
            row = [p, PROFILES[p]["name"], PROFILES[p]["nominal"], round(elos[p], 1), delta, cis[p][0], cis[p][1],
                   a["games"], round(100 * a["pts"] / g, 1), round(100 * a["draws"] / g, 1),
                   round(statistics.mean(a["plies"]), 1), round(100 * a["checks"] / m, 1),
                   round(100 * a["qtrade"] / g, 1), round(100 * a["castled"] / g, 1)]
            w.writerow(row)
            print(f"  {p:14s} nom={PROFILES[p]['nominal']:4d} -> rel={elos[p]:6.1f} (Δ={delta:+6.1f}) [{cis[p][0]:6.1f}, {cis[p][1]:6.1f}] | G={a['games']:3d} S={100*a['pts']/g:5.1f}% D={100*a['draws']/g:4.1f}% qtr={100*a['qtrade']/g:4.1f}% plies={statistics.mean(a['plies']):5.1f}")

    (out_dir / "config.json").write_text(json.dumps({
        "games_per_profile_requested": args.games_per_profile,
        "total_games_executed": len(results),
        "movetime_ms": args.movetime_ms,
        "seed": args.seed,
        "elapsed_sec": round(time.perf_counter() - t0, 2),
        "profiles_evaluated": target_profiles,
        "anchors": anchors,
        "maestro_included": "maestro" in target_profiles,
        "note": "Elo relativo interno con IC 95% bootstrap. No equivale a Elo FIDE."
    }, indent=2, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
