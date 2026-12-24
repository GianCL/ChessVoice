"""
Calibración rápida Bot-vs-Bot en PC para la curva de 30 niveles (AUT-CHESSVOICE-14B).
Coste $0: utiliza únicamente `python-chess` y los binarios locales `stockfish19.exe` / `rodent.exe`.

Evalúa niveles representativos (1, 4, 8, 11, 14, 18, 22, 26, 29, 30) con colores alternados
y aperturas variadas frente a las anclas UCI_Elo = 1320, 1600, 2000, 2400, 2800.
"""
import json
import math
import pathlib
import random
import chess
import chess.engine

SF_PATH = r"E:\Proyectos\ChessVoice-AUT11\build\pc-engines\stockfish19.exe"
OUT_JSON = pathlib.Path(__file__).resolve().parents[1] / "research" / "aut14b" / "calibration_bot_vs_bot.json"

OPENINGS = [
    ["e2e4", "e7e5", "g1f3", "b8c6"],
    ["d2d4", "d7d5", "c2c4", "e7e6"],
    ["e2e4", "c7c5", "g1f3", "d7d6"],
    ["d2d4", "g8f6", "c1f4", "d7d5"],
]

# (level, display_elo, approx_elo, uci_elo, skill, depth, movetime_ms, multipv, temp_cp, max_drop_cp)
LEVEL_SPECS = [
    (1,   100,  400, None,  0, 1,  80, 12, 420.0, 650.0),
    (4,   400,  640, None,  0, 1,  80, 10, 295.0, 500.0),
    (8,   800, 1010, None,  1, 2,  80,  7, 195.0, 380.0),
    (11, 1100, 1320, 1320,  5, None, 100, 1, 0.0, 0.0),
    (14, 1400, 1580, 1580,  8, None, 100, 1, 0.0, 0.0),
    (18, 1800, 1940, 1940, 12, None, 100, 1, 0.0, 0.0),
    (22, 2200, 2300, 2300, 16, None, 100, 1, 0.0, 0.0),
    (26, 2600, 2660, 2660, 18, None, 120, 1, 0.0, 0.0),
    (29, 2900, 2950, 2950, 20, None, 120, 1, 0.0, 0.0),
    (30, 3000, 3190, None, 20, None, 120, 1, 0.0, 0.0),
]

MATCHES = [
    (1, 1320, 4),
    (4, 1320, 4),
    (8, 1320, 4),
    (11, 1320, 4),
    (14, 1600, 4),
    (18, 2000, 4),
    (22, 2400, 4),
    (26, 2800, 4),
    (29, 2800, 4),
    (30, 2800, 4),
]


def choose_human_move(engine, board, spec, rng):
    _, _, _, uci_elo, skill, depth, movetime_ms, multipv, temp_cp, max_drop_cp = spec
    if uci_elo is not None:
        engine.configure({"UCI_LimitStrength": True, "UCI_Elo": uci_elo})
        res = engine.play(board, chess.engine.Limit(time=movetime_ms / 1000.0))
        return res.move
    engine.configure({"UCI_LimitStrength": False, "Skill Level": skill})
    if temp_cp <= 0.0 or multipv <= 1:
        limit = chess.engine.Limit(depth=depth) if depth else chess.engine.Limit(time=movetime_ms / 1000.0)
        res = engine.play(board, limit)
        return res.move
    limit = chess.engine.Limit(depth=depth) if depth else chess.engine.Limit(time=movetime_ms / 1000.0)
    infos = engine.analyse(board, limit, multipv=multipv)
    if not isinstance(infos, list):
        infos = [infos]
    candidates = []
    for info in infos:
        pv = info.get("pv")
        sc = info.get("score")
        if not pv or not sc:
            continue
        cp = sc.pov(board.turn).score(mate_score=3000)
        if cp is not None:
            candidates.append((pv[0], float(cp)))
    if not candidates:
        return engine.play(board, limit).move
    best_cp = max(c[1] for c in candidates)
    # Human blunder guard matching AUT-14B selector
    filtered = [c for c in candidates if (best_cp - c[1]) <= max_drop_cp] or [max(candidates, key=lambda c: c[1])]
    weights = [math.exp(min(0.0, c[1] - best_cp) / temp_cp) for c in filtered]
    total = sum(weights)
    r = rng.random() * total
    for (mv, _), w in zip(filtered, weights):
        r -= w
        if r <= 0:
            return mv
    return filtered[0][0]


def choose_anchor_move(engine, board, anchor_elo):
    engine.configure({"UCI_LimitStrength": True, "UCI_Elo": anchor_elo})
    return engine.play(board, chess.engine.Limit(time=0.08)).move


def elo_delta_from_score(score):
    s = max(0.04, min(0.96, score))
    return round(-400.0 * math.log10(1.0 / s - 1.0))


def main():
    rng = random.Random(1402)
    spec_map = {s[0]: s for s in LEVEL_SPECS}
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    e_bot = chess.engine.SimpleEngine.popen_uci(SF_PATH)
    e_anc = chess.engine.SimpleEngine.popen_uci(SF_PATH)
    e_bot.configure({"Threads": 1, "Hash": 16})
    e_anc.configure({"Threads": 1, "Hash": 16})
    results = []
    try:
        for lvl, anchor_elo, n_games in MATCHES:
            spec = spec_map[lvl]
            wins = draws = losses = 0
            total_plies = 0
            for gi in range(n_games):
                board = chess.Board()
                for u in OPENINGS[gi % len(OPENINGS)]:
                    board.push_uci(u)
                bot_white = (gi % 2 == 0)
                while not board.is_game_over(claim_draw=True) and board.ply() < 120:
                    if board.turn == (chess.WHITE if bot_white else chess.BLACK):
                        mv = choose_human_move(e_bot, board, spec, rng)
                    else:
                        mv = choose_anchor_move(e_anc, board, anchor_elo)
                    board.push(mv)
                total_plies += board.ply()
                outcome = board.outcome(claim_draw=True)
                if outcome is None or outcome.winner is None:
                    draws += 1
                elif outcome.winner == (chess.WHITE if bot_white else chess.BLACK):
                    wins += 1
                else:
                    losses += 1
            score = (wins + 0.5 * draws) / n_games
            est_elo = anchor_elo + elo_delta_from_score(score)
            row = {
                "level": lvl,
                "display_elo": spec[1],
                "internal_target_elo": spec[2],
                "anchor_elo": anchor_elo,
                "games": n_games,
                "wins": wins,
                "draws": draws,
                "losses": losses,
                "score_pct": round(score * 100.0, 1),
                "est_rel_elo": est_elo,
                "avg_plies": round(total_plies / n_games, 1),
            }
            results.append(row)
            print(f"L{lvl:02d} (vis={spec[1]:4d} int={spec[2]:4d}) vs Anchor {anchor_elo}: "
                  f"W={wins} D={draws} L={losses} ({row['score_pct']:5.1f}%) -> estElo~{est_elo} (avg_plies={row['avg_plies']})")
    finally:
        e_bot.quit()
        e_anc.quit()
    OUT_JSON.write_text(json.dumps({"engine": SF_PATH, "results": results}, indent=2), encoding="utf-8")
    print("SAVED:", OUT_JSON)


if __name__ == "__main__":
    main()
