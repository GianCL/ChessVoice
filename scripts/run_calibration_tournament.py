"""
Torneo reproducible de calibración en PC para AUT-CHESSVOICE-09.
Ejecuta partidas completas reales con Rodent IV 0.33 (binario nativo Windows del laboratorio),
repertorios SQLite `repertoires_v1.db` y la configuración exacta de los 15 perfiles Rodent +
anclas fijas de referencia (y compara la progresión <800 -> 950 -> Club -> Avanzado -> Maestro).

Genera evidencia reproducible en `docs/aut09/`:
- `calibracion_partidas.pgn`
- `calibracion_resultados.csv`
- `calibracion_estilos.csv`
- `calibracion_config.json`

NOTA METODOLÓGICA:
Las estimaciones Elo son fuerza relativa interna con intervalos de confianza bootstrap (95%).
No se equiparan con Elo FIDE.
"""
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
RODENT_EXE = pathlib.Path(r"E:\Proyectos\ChessVoice-AUT08\build\aut08-lab\rodent\rodent.exe")
BOOK_DB = ROOT / "app" / "src" / "main" / "assets" / "openings" / "repertoires_v1.db"
OUT_DIR = ROOT / "docs" / "aut09"
sys.path.insert(0, str(ROOT / "docs" / "aut08"))
import pareos

SEED_BASE = 20260901
MOVETIME_SEC = 0.035  # 35 ms por jugada en PC (~2.5s por partida completa)
MAX_PLIES = 160

PROFILES = {
    "principiante": dict(name="Lucas Soto", target=650, uci_elo=800, depth=2, multipv=8, noise=220, max_book=4,
                         opts=dict(OwnAttack=85, OppAttack=75, OwnMobility=95, SearchSkill=0, Contempt=0)),
    "lab08_nora":   dict(name="Nora Alba", target=650, uci_elo=800, depth=2, multipv=7, noise=195, max_book=5,
                         opts=dict(OwnAttack=80, OppAttack=125, KeepPawn=45, KeepKnight=25, KeepBishop=25, KeepRook=35, KeepQueen=60, SearchSkill=0, Contempt=-5)),
    "lab08_tomas":  dict(name="Tomás Lago", target=950, uci_elo=950, depth=4, multipv=1, noise=0, max_book=6,
                         opts=dict(OwnAttack=170, OppAttack=75, OwnMobility=130, PawnStorm=145, KeepQueen=70, SearchSkill=3, Contempt=22)),
    "lab08_elisa":  dict(name="Elisa Robles", target=950, uci_elo=950, depth=4, multipv=1, noise=0, max_book=6,
                         opts=dict(OwnAttack=70, OppAttack=165, PawnShield=165, PawnStructure=135, KeepQueen=15, SearchSkill=3, Contempt=-12)),
    "equilibrado":  dict(name="Sofía Ríos", target=1450, uci_elo=1450, depth=None, multipv=1, noise=0, max_book=8,
                         opts=dict(OwnAttack=105, OppAttack=105, OwnMobility=108, PawnStructure=110, SearchSkill=7, Contempt=5)),
    "atacante":     dict(name="Mateo Vega", target=1550, uci_elo=1550, depth=None, multipv=1, noise=0, max_book=10,
                         opts=dict(OwnAttack=220, OppAttack=75, OwnMobility=135, KeepQueen=100, KingTropism=55, PawnStorm=160, SearchSkill=8, Contempt=35)),
    "lab08_leo":    dict(name="Leo Rivas", target=1550, uci_elo=1550, depth=None, multipv=1, noise=0, max_book=9,
                         opts=dict(OwnAttack=75, OppAttack=150, KeepQueen=0, KeepRook=10, PassedPawns=145, PawnStructure=135, SearchSkill=8, Contempt=-15)),
    "defensivo":    dict(name="Elena Cruz", target=1600, uci_elo=1600, depth=None, multipv=1, noise=0, max_book=10,
                         opts=dict(OwnAttack=65, OppAttack=210, PawnShield=175, PawnStructure=150, KeepQueen=15, SearchSkill=8, Contempt=-20)),
    "lab08_ines":   dict(name="Inés Montes", target=1600, uci_elo=1600, depth=None, multipv=1, noise=0, max_book=10,
                         opts=dict(OwnAttack=135, OppAttack=165, OwnMobility=140, Outposts=140, Selectivity=185, SearchSkill=8, Contempt=15)),
    "tactico":      dict(name="Diego Lara", target=1800, uci_elo=1800, depth=None, multipv=1, noise=0, max_book=10,
                         opts=dict(OwnAttack=185, OppAttack=110, OwnMobility=150, OppMobility=135, KeepQueen=90, Selectivity=200, SearchSkill=9, Contempt=25)),
    "posicional":   dict(name="Clara Solís", target=1850, uci_elo=1850, depth=None, multipv=1, noise=0, max_book=12,
                         opts=dict(OwnAttack=90, OwnMobility=135, Outposts=155, Lines=140, PawnStructure=150, BishopPairMg=75, BishopPairEg=95, SearchSkill=9, Contempt=10)),
    "avanzado":     dict(name="Andrés Mora", target=2100, uci_elo=2100, depth=None, multipv=1, noise=0, max_book=12,
                         opts=dict(OwnAttack=120, OppAttack=115, OwnMobility=125, Outposts=135, PassedPawns=145, PawnStructure=130, BishopPairEg=85, SearchSkill=10, Contempt=15)),
    "lab08_saul":   dict(name="Saúl Vidal", target=2100, uci_elo=2100, depth=None, multipv=1, noise=0, max_book=12,
                         opts=dict(OwnAttack=235, OppAttack=70, OwnMobility=150, KingTropism=65, PawnStorm=165, KeepPawn=0, KeepQueen=100, SearchSkill=10, Contempt=45)),
    "lab08_ada":    dict(name="Ada Bernal", target=2300, uci_elo=2300, depth=None, multipv=1, noise=0, max_book=14,
                         opts=dict(OwnAttack=85, OppAttack=135, KeepQueen=10, PassedPawns=175, PawnStructure=155, BishopPairEg=100, Outposts=135, SearchSkill=10, Contempt=8)),
    "lab08_bruno":  dict(name="Bruno Pazos", target=2500, uci_elo=2500, depth=None, multipv=1, noise=0, max_book=14,
                         opts=dict(KnightLikesClosed=10, PawnStructure=165, Outposts=155, OppAttack=145, KeepKnight=40, KeepPawn=30, SearchSkill=10, Contempt=12)),
    # Ancla fija neutral de referencia para calibración relativa (sin libro)
    "anchor_1500":  dict(name="Ancla Rodent 1500", target=1500, uci_elo=1500, depth=None, multipv=1, noise=0, max_book=0, opts=dict()),
}

DEFAULTS = dict(
    OwnAttack=100, OppAttack=100, OwnMobility=100, OppMobility=100,
    KeepPawn=0, KeepKnight=0, KeepBishop=0, KeepRook=0, KeepQueen=0,
    BishopPairMg=51, BishopPairEg=51, KnightLikesClosed=6, KingTropism=20,
    PassedPawns=100, PawnStructure=100, PawnShield=119, PawnStorm=99,
    Outposts=100, Lines=100, Contempt=0, Selectivity=175, SearchSkill=10, SlowMover=100
)


def cv_rep_key(board: chess.Board) -> str:
    rights = (1 if board.has_kingside_castling_rights(chess.WHITE) else 0) | \
             (2 if board.has_queenside_castling_rights(chess.WHITE) else 0) | \
             (4 if board.has_kingside_castling_rights(chess.BLACK) else 0) | \
             (8 if board.has_queenside_castling_rights(chess.BLACK) else 0)
    ep = board.ep_square if (board.ep_square is not None and board.has_legal_en_passant()) else -1
    return f"{board.board_fen()} {'w' if board.turn else 'b'} {rights} {ep}"


def load_book_lookup():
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


def pick_engine_move(eng, board, prof_cfg, rng):
    cfg = {"UseBook": False, "Threads": 1, "Hash": 16, "UCI_LimitStrength": True, "UCI_Elo": prof_cfg["uci_elo"]}
    for k, v in DEFAULTS.items():
        cfg[k] = prof_cfg["opts"].get(k, v)
    eng.configure(cfg)
    lim = chess.engine.Limit(time=MOVETIME_SEC, depth=prof_cfg["depth"]) if prof_cfg["depth"] else chess.engine.Limit(time=MOVETIME_SEC)
    if prof_cfg["noise"] > 0 and prof_cfg["multipv"] > 1:
        infos = eng.analyse(board, lim, multipv=prof_cfg["multipv"])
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
                cp = 25000 - m * 50 if (m and m > 0) else -25000 - (m or 0) * 50
            else:
                cp = pov.score() or 0
            cands.append((mv, cp))
        if not cands:
            return eng.play(board, lim).move
        best_cp = max(c for _, c in cands)
        # Filter forced self-mates if any safe move exists
        safe = [(m, c) for m, c in cands if c > -10000] or cands
        # Drop cap for sub-800 beginner noise
        eligible = [(m, c) for m, c in safe if best_cp - c <= 260] or [max(safe, key=lambda x: x[1])]
        temp = float(prof_cfg["noise"])
        weights = [math.exp(min(0.0, (c - best_cp) / temp)) for _, c in eligible]
        tot = sum(weights)
        r = rng.random() * tot
        for (m, _), w in zip(eligible, weights):
            r -= w
            if r <= 0:
                return m
        return eligible[0][0]
    res = eng.play(board, lim)
    return res.move


def play_one_game(job):
    game_idx, block, white_id, black_id, opening_moves, seed = job
    book_lut = load_book_lookup()
    rng = random.Random(seed)
    board = chess.Board()
    for u in opening_moves.split():
        board.push_uci(u)

    eng_w = chess.engine.SimpleEngine.popen_uci(str(RODENT_EXE), cwd=str(RODENT_EXE.parent), timeout=15)
    eng_b = chess.engine.SimpleEngine.popen_uci(str(RODENT_EXE), cwd=str(RODENT_EXE.parent), timeout=15)
    stats = {
        "w": dict(moves=0, book=0, checks=0, captures=0, castled=0, queen_trade=0, sac_like=0, ecos=set()),
        "b": dict(moves=0, book=0, checks=0, captures=0, castled=0, queen_trade=0, sac_like=0, ecos=set()),
    }
    try:
        while not board.is_game_over(claim_draw=True) and len(board.move_stack) < MAX_PLIES:
            is_w = board.turn == chess.WHITE
            side_key = "w" if is_w else "b"
            pid = white_id if is_w else black_id
            pcfg = PROFILES[pid]
            mv = None
            # Book check only if ply < max_book
            if len(board.move_stack) < pcfg["max_book"]:
                cands = book_lut.get((pid, side_key, cv_rep_key(board)), [])
                legal_cands = [(u, w, eco) for u, w, eco in cands if chess.Move.from_uci(u) in board.legal_moves and w > 0]
                if legal_cands:
                    tot = sum(w for _, w, _ in legal_cands)
                    roll = rng.randrange(tot)
                    for u, w, eco in legal_cands:
                        roll -= w
                        if roll < 0:
                            mv = chess.Move.from_uci(u)
                            stats[side_key]["book"] += 1
                            if eco:
                                stats[side_key]["ecos"].add(eco)
                            break
            if mv is None:
                mv = pick_engine_move(eng_w if is_w else eng_b, board, pcfg, rng)

            assert mv in board.legal_moves
            is_cap = board.is_capture(mv)
            is_castle = board.is_castling(mv)
            mover_p = board.piece_at(mv.from_square)
            victim_p = board.piece_at(mv.to_square)
            is_q_trade = (mover_p and mover_p.piece_type == chess.QUEEN and victim_p and victim_p.piece_type == chess.QUEEN)
            board.push(mv)
            s = stats[side_key]
            s["moves"] += 1
            if is_cap:
                s["captures"] += 1
            if is_castle:
                s["castled"] = 1
            if is_q_trade:
                s["queen_trade"] = 1
            if board.is_check():
                s["checks"] += 1
            # Material investment heuristic: moved non-pawn onto enemy-attacked square with higher piece value
            if mover_p and mover_p.piece_type != chess.PAWN and board.is_attacked_by(board.turn, mv.to_square):
                if not is_cap or (victim_p and victim_p.piece_type < mover_p.piece_type):
                    s["sac_like"] += 1
    finally:
        eng_w.quit()
        eng_b.quit()

    outcome = board.outcome(claim_draw=True)
    if outcome is not None:
        result = outcome.result()
        term = outcome.termination.name
    else:
        # Adjudicate clearly decisive material after MAX_PLIES, else draw
        vals = {chess.PAWN: 1, chess.KNIGHT: 3, chess.BISHOP: 3, chess.ROOK: 5, chess.QUEEN: 9}
        mat = sum((vals.get(p.piece_type, 0) if p.color == chess.WHITE else -vals.get(p.piece_type, 0))
                  for p in board.piece_map().values())
        if mat >= 5:
            result, term = "1-0", "ADJUDICATED_MATERIAL"
        elif mat <= -5:
            result, term = "0-1", "ADJUDICATED_MATERIAL"
        else:
            result, term = "1/2-1/2", "MAX_PLIES_DRAW"

    pgn_game = chess.pgn.Game.from_board(board)
    pgn_game.headers["Event"] = f"ChessVoice AUT09 Calibration ({block})"
    pgn_game.headers["Site"] = "PC Local Reproducible Lab"
    pgn_game.headers["Date"] = datetime.date.today().strftime("%Y.%m.%d")
    pgn_game.headers["Round"] = str(game_idx)
    pgn_game.headers["White"] = white_id
    pgn_game.headers["Black"] = black_id
    pgn_game.headers["Result"] = result
    pgn_game.headers["Seed"] = str(seed)
    pgn_game.headers["Termination"] = term
    exporter = chess.pgn.StringExporter(headers=True, variations=False, comments=False)
    pgn_text = pgn_game.accept(exporter)

    return dict(
        game_idx=game_idx, block=block, white=white_id, black=black_id,
        opening=opening_moves, seed=seed, result=result, term=term,
        plies=len(board.move_stack),
        w_moves=stats["w"]["moves"], w_book=stats["w"]["book"], w_checks=stats["w"]["checks"],
        w_caps=stats["w"]["captures"], w_castled=stats["w"]["castled"], w_qtrade=stats["w"]["queen_trade"],
        w_sac=stats["w"]["sac_like"], w_ecos="|".join(sorted(stats["w"]["ecos"])),
        b_moves=stats["b"]["moves"], b_book=stats["b"]["book"], b_checks=stats["b"]["checks"],
        b_caps=stats["b"]["captures"], b_castled=stats["b"]["castled"], b_qtrade=stats["b"]["queen_trade"],
        b_sac=stats["b"]["sac_like"], b_ecos="|".join(sorted(stats["b"]["ecos"])),
        pgn=pgn_text,
    )


def fit_bradley_terry_elo(players, games, anchor="anchor_1500", anchor_elo=1500.0):
    # Minorize-maximize / logistic gradient ascent with small L2 regularization for stability
    ratings = {p: float(PROFILES[p]["target"]) for p in players}
    for _ in range(400):
        grad = {p: 0.0 for p in players}
        for g in games:
            w, b, res = g["white"], g["black"], g["result"]
            sw = 1.0 if res == "1-0" else (0.0 if res == "0-1" else 0.5)
            ew = 1.0 / (1.0 + 10.0 ** ((ratings[b] - ratings[w]) / 400.0))
            diff = sw - ew
            grad[w] += diff
            grad[b] -= diff
        for p in players:
            if p == anchor:
                continue
            # Light prior regularization (0.0005) prevents +/-inf on 100%/0% scores
            ratings[p] += 28.0 * (grad[p] - 0.0005 * (ratings[p] - anchor_elo))
        shift = anchor_elo - ratings[anchor]
        for p in players:
            ratings[p] += shift
    return ratings


def bootstrap_ci(players, games, n_boot=200, seed=42):
    rng = random.Random(seed)
    samples = {p: [] for p in players}
    n = len(games)
    for _ in range(n_boot):
        sub = [games[rng.randrange(n)] for _ in range(n)]
        r = fit_bradley_terry_elo(players, sub)
        for p in players:
            samples[p].append(r[p])
    ci = {}
    for p in players:
        arr = sorted(samples[p])
        lo = arr[int(0.025 * len(arr))]
        hi = arr[int(0.975 * len(arr))]
        ci[p] = (round(lo, 1), round(hi, 1))
    return ci


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    # Collect 50 unique openings from pareos.py
    openings = []
    seen_op = set()
    for _, _, _, _, _, moves, _ in pareos.schedule():
        if moves not in seen_op:
            seen_op.add(moves)
            openings.append(moves)
    assert len(openings) == 50

    jobs = []
    gidx = 1
    # Block A: All 15 Rodent personalities vs anchor_1500 (3 pairs = 6 games each -> 90 games)
    rodent_ids = [p for p in PROFILES if p != "anchor_1500"]
    for idx_p, pid in enumerate(rodent_ids):
        for pair_i in range(3):
            op = openings[(idx_p * 3 + pair_i) % len(openings)]
            jobs.append((gidx, "ladder_vs_anchor", pid, "anchor_1500", op, SEED_BASE + gidx)); gidx += 1
            jobs.append((gidx, "ladder_vs_anchor", "anchor_1500", pid, op, SEED_BASE + gidx)); gidx += 1

    # Block B: Same-band / adjacent style derbies (5 pairs = 10 games per derby -> 70 games)
    derbies = [
        ("principiante", "lab08_nora"),
        ("lab08_tomas",  "lab08_elisa"),
        ("atacante",     "lab08_leo"),
        ("defensivo",    "lab08_ines"),
        ("tactico",      "posicional"),
        ("avanzado",     "lab08_saul"),
        ("lab08_ada",    "lab08_bruno"),
    ]
    for d_i, (p1, p2) in enumerate(derbies):
        for pair_i in range(5):
            op = openings[(d_i * 7 + pair_i) % len(openings)]
            jobs.append((gidx, "style_derby", p1, p2, op, SEED_BASE + gidx)); gidx += 1
            jobs.append((gidx, "style_derby", p2, p1, op, SEED_BASE + gidx)); gidx += 1

    print(f"Launching {len(jobs)} real full games across 4 workers...", flush=True)
    t0 = time.perf_counter()
    results = []
    with concurrent.futures.ProcessPoolExecutor(max_workers=4) as ex:
        for res in ex.map(play_one_game, jobs):
            results.append(res)
            if len(results) % 20 == 0 or len(results) == len(jobs):
                print(f"  Completed {len(results)}/{len(jobs)} games ({time.perf_counter() - t0:.1f}s)", flush=True)

    # Save PGN
    pgn_path = OUT_DIR / "calibracion_partidas.pgn"
    with pgn_path.open("w", encoding="utf-8", newline="\n") as f:
        for r in results:
            f.write(r["pgn"] + "\n\n")

    # Save per-game CSV
    res_csv = OUT_DIR / "calibracion_resultados.csv"
    cols = ["game_idx", "block", "white", "black", "opening", "seed", "result", "term", "plies",
            "w_moves", "w_book", "w_checks", "w_caps", "w_castled", "w_qtrade", "w_sac", "w_ecos",
            "b_moves", "b_book", "b_checks", "b_caps", "b_castled", "b_qtrade", "b_sac", "b_ecos"]
    with res_csv.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
        w.writeheader()
        for r in results:
            w.writerow({k: r[k] for k in cols})

    # Compute relative Elo + bootstrap 95% CI + style metrics
    players = list(PROFILES.keys())
    elos = fit_bradley_terry_elo(players, results)
    cis = bootstrap_ci(players, results, n_boot=200, seed=SEED_BASE)

    agg = {p: dict(games=0, pts=0.0, draws=0, plies=[], moves=0, book=0, checks=0, caps=0, castled=0, qtrade=0, sac=0, ecos=set())
           for p in players}
    for r in results:
        sw = 1.0 if r["result"] == "1-0" else (0.0 if r["result"] == "0-1" else 0.5)
        for side, pid, score in [("w", r["white"], sw), ("b", r["black"], 1.0 - sw)]:
            a = agg[pid]
            a["games"] += 1
            a["pts"] += score
            if r["result"] == "1/2-1/2":
                a["draws"] += 1
            a["plies"].append(r["plies"])
            a["moves"] += r[f"{side}_moves"]
            a["book"] += r[f"{side}_book"]
            a["checks"] += r[f"{side}_checks"]
            a["caps"] += r[f"{side}_caps"]
            a["castled"] += r[f"{side}_castled"]
            a["qtrade"] += r[f"{side}_qtrade"]
            a["sac"] += r[f"{side}_sac"]
            if r[f"{side}_ecos"]:
                a["ecos"].update(r[f"{side}_ecos"].split("|"))

    style_csv = OUT_DIR / "calibracion_estilos.csv"
    with style_csv.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["profile", "persona", "target_elo_provisional", "rel_elo_anchor1500", "ci95_low", "ci95_high",
                    "games", "score_pct", "draw_pct", "avg_plies", "book_moves_avg", "check_pct", "capture_pct",
                    "castle_pct", "queen_trade_pct", "risky_move_pct", "unique_ecos"])
        print("\n=== RESUMEN DE CALIBRACIÓN RELATIVA (ANCLA = anchor_1500 -> 1500.0) ===")
        for p in sorted(players, key=lambda x: elos[x]):
            a = agg[p]
            m = max(1, a["moves"])
            g = max(1, a["games"])
            row = [
                p, PROFILES[p]["name"], PROFILES[p]["target"],
                round(elos[p], 1), cis[p][0], cis[p][1],
                a["games"], round(100 * a["pts"] / g, 1), round(100 * a["draws"] / g, 1),
                round(statistics.mean(a["plies"]), 1), round(a["book"] / g, 2),
                round(100 * a["checks"] / m, 1), round(100 * a["caps"] / m, 1),
                round(100 * a["castled"] / g, 1), round(100 * a["qtrade"] / g, 1),
                round(100 * a["sac"] / m, 1), len(a["ecos"])
            ]
            w.writerow(row)
            print(f"  {p:14s} (obj={PROFILES[p]['target']:4d}) -> relElo={elos[p]:6.1f} [{cis[p][0]:6.1f}, {cis[p][1]:6.1f}] | "
                  f"G={a['games']:2d} S={100*a['pts']/g:5.1f}% D={100*a['draws']/g:4.1f}% | "
                  f"chk={100*a['checks']/m:4.1f}% qtr={100*a['qtrade']/g:4.1f}% cas={100*a['castled']/g:5.1f}% plies={statistics.mean(a['plies']):5.1f}")

    cfg_path = OUT_DIR / "calibracion_config.json"
    cfg_path.write_text(json.dumps({
        "seed_base": SEED_BASE,
        "movetime_sec": MOVETIME_SEC,
        "max_plies": MAX_PLIES,
        "total_games_executed": len(results),
        "elapsed_sec": round(time.perf_counter() - t0, 2),
        "rodent_exe": str(RODENT_EXE),
        "book_db": str(BOOK_DB),
        "anchor": "anchor_1500",
        "note": "Elo relativo interno con IC 95% bootstrap; no equiparable a Elo FIDE."
    }, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"\nSaved PGN ({pgn_path}), CSVs, and config in {OUT_DIR} ({time.perf_counter() - t0:.1f}s)")


if __name__ == "__main__":
    main()
