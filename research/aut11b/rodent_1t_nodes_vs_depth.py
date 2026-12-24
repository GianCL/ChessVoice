"""
AUT-CHESSVOICE-11B — Rodent IV 1-Thread Consistency Benchmark:
Compara `Threads=1 + go nodes` vs `Threads=1 + go depth` bajo distintas configuraciones
de Hash (48 MiB Alto Rendimiento vs 8 MiB Ahorro de Batería), midiendo deriva Elo y
distribución de latencias (p50/p95/max ms) antes de fijar la configuración definitiva.
"""
import concurrent.futures
import json
import math
import pathlib
import statistics
import sys
import time
import chess
import chess.engine

ROOT = pathlib.Path(__file__).resolve().parents[2]
RODENT_EXE = pathlib.Path(r"E:\Proyectos\ChessVoice-AUT08\build\aut08-lab\rodent\rodent.exe")
OUT_DIR = ROOT / "research" / "aut11b"
OUT_DIR.mkdir(parents=True, exist_ok=True)

sys.path.insert(0, str(ROOT / "docs" / "aut08"))
import pareos
OPENINGS_50 = [f"{p} {r}" for p, rs in pareos.PREFIXES for r in rs.split()]


def batch_worker(args):
    name, cfg_a, cfg_b, games = args
    ea = chess.engine.SimpleEngine.popen_uci(str(RODENT_EXE), cwd=str(RODENT_EXE.parent))
    ea.configure({"UseBook": False, "Threads": 1, "Hash": cfg_a["hash"], "UCI_LimitStrength": False,
                  "OwnAttack": 185, "OppAttack": 110, "KeepQueen": 90})
    eb = chess.engine.SimpleEngine.popen_uci(str(RODENT_EXE), cwd=str(RODENT_EXE.parent))
    eb.configure({"UseBook": False, "Threads": 1, "Hash": cfg_b["hash"], "UCI_LimitStrength": False,
                  "OwnAttack": 185, "OppAttack": 110, "KeepQueen": 90})
    out = []
    try:
        for op_idx, a_white in games:
            b = chess.Board()
            for u in OPENINGS_50[op_idx].split():
                b.push_uci(u)
            plies = 0
            lat_a, lat_b = [], []
            while not b.is_game_over(claim_draw=True) and plies < 160:
                is_a = (b.turn == chess.WHITE) == a_white
                e = ea if is_a else eb
                c = cfg_a if is_a else cfg_b
                t0 = time.perf_counter()
                lim = chess.engine.Limit(nodes=c.get("nodes"), depth=c.get("depth"))
                mv = e.play(b, lim).move
                dt = (time.perf_counter() - t0) * 1000.0
                (lat_a if is_a else lat_b).append(dt)
                b.push(mv)
                plies += 1
            res = b.result(claim_draw=True)
            sa = 0.5 if res == "1/2-1/2" else (1.0 if (res == "1-0") == a_white else 0.0)
            out.append((name, sa, plies, lat_a, lat_b))
    finally:
        ea.quit()
        eb.quit()
    return out


def elo_str(pct):
    if pct <= 0.001: return "<-400"
    if pct >= 0.999: return ">+400"
    return f"{-400.0 * math.log10(1.0 / pct - 1.0):+.1f}"


def pctile(arr, p):
    if not arr: return 0.0
    s = sorted(arr)
    idx = min(len(s) - 1, int(round((p / 100.0) * (len(s) - 1))))
    return round(s[idx], 2)


def main():
    comps = [
        ("Rodent_1T_nodes30k: Hash48M vs Hash8M", dict(hash=48, nodes=30000), dict(hash=8, nodes=30000)),
        ("Rodent_1T_depth7:   Hash48M vs Hash8M", dict(hash=48, depth=7),     dict(hash=8, depth=7)),
        ("Rodent_1T_nodes30k vs Rodent_1T_depth7 (Hash16M)", dict(hash=16, nodes=30000), dict(hash=16, depth=7)),
    ]
    batches = []
    for name, ca, cb in comps:
        games = []
        for op in range(50):
            games.append((op, True))
            games.append((op, False))
        for i in range(0, len(games), 25):
            batches.append((name, ca, cb, games[i:i + 25]))

    t0 = time.perf_counter()
    agg = {c[0]: {"w": 0, "d": 0, "l": 0, "la": [], "lb": []} for c in comps}
    with concurrent.futures.ProcessPoolExecutor(max_workers=6) as ex:
        for res_list in ex.map(batch_worker, batches):
            for name, sa, plies, la, lb in res_list:
                if sa == 1.0: agg[name]["w"] += 1
                elif sa == 0.5: agg[name]["d"] += 1
                else: agg[name]["l"] += 1
                agg[name]["la"].extend(la)
                agg[name]["lb"].extend(lb)

    rows = []
    print(f"=== Rodent IV 1-Thread Nodes vs Depth ({sum(len(b[3]) for b in batches)} games, {time.perf_counter()-t0:.1f}s) ===")
    for name, st in agg.items():
        n = st["w"] + st["d"] + st["l"]
        pct = (st["w"] + 0.5 * st["d"]) / n
        row = {
            "comparison": name, "games": n, "W": st["w"], "D": st["d"], "L": st["l"],
            "score_pct": round(pct * 100.0, 1), "elo_drift": elo_str(pct),
            "a_p50_ms": pctile(st["la"], 50), "a_p95_ms": pctile(st["la"], 95), "a_max_ms": pctile(st["la"], 100),
            "b_p50_ms": pctile(st["lb"], 50), "b_p95_ms": pctile(st["lb"], 95), "b_max_ms": pctile(st["lb"], 100),
        }
        rows.append(row)
        print(f"  {name:52s} {st['w']:2d}W-{st['d']:2d}D-{st['l']:2d}L ({row['score_pct']:5.1f}%) Drift={row['elo_drift']:>7s} | A p50/p95/max={row['a_p50_ms']}/{row['a_p95_ms']}/{row['a_max_ms']}ms | B={row['b_p50_ms']}/{row['b_p95_ms']}/{row['b_max_ms']}ms")
    (OUT_DIR / "rodent_1t_nodes_vs_depth.json").write_text(json.dumps(rows, indent=2, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
