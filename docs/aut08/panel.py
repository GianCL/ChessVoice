"""Panel AUT08. Solo usa artefactos locales. Desde la raíz, python -B docs/aut08/panel.py."""
import csv
import hashlib
import json
import statistics
import sys
import time
from pathlib import Path

import chess
import chess.engine

ROOT = Path(__file__).resolve().parents[2]
LAB = ROOT / "build/aut08-lab"
sys.path.insert(0, str(LAB / "deps"))
import numpy as np
import onnxruntime as ort

SHA = {
    "maia3-5m.fp32.onnx": "02944645ab2454f628aa814887e5d4bdcd1b4f58b1aed6cfdbd1bbfbc55b7e4a",
    "maia2-rapid-fp16.onnx": "10df30ee92b39e3fc890eaef9ab315b76ec63e7572e9cebb444b4392dc3f196c",
    "maia2-moves.json": "f0dd3915826cb6c3dffb3d2b5ba0bb6ab448e11ed4d2a881bea5005f006eda0c",
}


def verified(name):
    path = LAB / name
    if hashlib.sha256(path.read_bytes()).hexdigest() != SHA[name]:
        raise ValueError(name)
    return path


def cases():
    boards = {}
    with (ROOT / "app/src/androidTest/assets/positions08.csv").open() as stream:
        for key, moves in csv.reader(stream):
            board = chess.Board()
            for uci in moves.split():
                board.push_uci(uci)
            assert key not in boards and board.is_valid() and not board.is_game_over()
            boards[key] = board
    assert len(boards) == 20
    return boards


def android(boards):
    panel = {}
    for line in (LAB / "android.log").read_text().splitlines():
        if line.startswith("panel "):
            _, key, ms, move, *others = line.split()
            if key == "00":
                panel.clear()
            panel[key] = (float(ms), move, dict(s.split("=") for s in others))
    assert panel.keys() == boards.keys()
    with Path(__file__).with_name("piloto.csv").open(encoding="utf8") as stream:
        ids = [row["id"] for row in csv.DictReader(stream)]
    for key, (ms, move, others) in panel.items():
        assert set(ids) == others.keys()
        yield key, "SF16", move, ms
        for profile in ids:
            yield key, profile, others[profile], ""


def rodent(boards):
    exe = LAB / "rodent/rodent.exe"
    print("Rodent SHA256", hashlib.sha256(exe.read_bytes()).hexdigest())
    for name, delta in [("base", {}), ("ataque", {"OwnAttack": 220}),
                        ("defensa", {"OppAttack": 220}), ("movilidad", {"OwnMobility": 120}),
                        ("damas", {"KeepQueen": 100})]:
        engine = chess.engine.SimpleEngine.popen_uci(str(exe), cwd=str(exe.parent), timeout=15)
        try:
            assert "Rodent IV" in engine.id["name"]
            engine.configure({"UseBook": False, "Threads": 1, "Hash": 16,
                              "UCI_LimitStrength": False, **delta})
            engine.ping()
            for key, board in boards.items():
                start = time.perf_counter()
                result = engine.play(board, chess.engine.Limit(depth=7), game=key)
                yield key, "R_" + name, result.move.uci(), elapsed(start)
        finally:
            engine.quit()


def elapsed(start):
    return round(1000 * (time.perf_counter() - start), 3)


def features(board, third, elo):
    squares = np.zeros((64, 12), dtype=np.float32)
    for square, piece in board.piece_map().items():
        squares[square, piece.piece_type - 1 + (0 if piece.color else 6)] = 1
    if third:
        level = np.array([elo], dtype=np.float32)
        data = {"tokens": squares[None]}
    else:
        planes = np.zeros((1, 18, 8, 8), dtype=np.float32)
        planes[0, :12] = squares.T.reshape(12, 8, 8)
        planes[0, 12] = 1
        for i, color in enumerate([chess.WHITE, chess.BLACK]):
            planes[0, 13 + 2*i] = board.has_kingside_castling_rights(color)
            planes[0, 14 + 2*i] = board.has_queenside_castling_rights(color)
        if board.ep_square is not None:
            planes[0, 17].flat[board.ep_square] = 1
        data = {"boards": planes}
        level = np.array([max(0, min(10, elo // 100 - 10))], dtype=np.int64)
    return dict(data, elo_self=level, elo_oppo=level)


def index3(m):
    if not m.promotion:
        return 64 * m.from_square + m.to_square
    return 4096 + (m.from_square % 8 * 8 + m.to_square % 8) * 4 + "qrbn".index(m.uci()[4])


def maia(boards):
    vocab = {m: i for i, m in enumerate(json.loads(verified("maia2-moves.json").read_bytes()))}
    assert len(vocab) == 1880
    options = ort.SessionOptions()
    options.intra_op_num_threads = options.inter_op_num_threads = 1
    for name, third in [("maia3-5m.fp32.onnx", True), ("maia2-rapid-fp16.onnx", False)]:
        session = ort.InferenceSession(str(verified(name)), options, providers=["CPUExecutionProvider"])
        session.run(None, features(chess.Board(), third, 1600))
        for elo in [1000, 1600, 2000]:
            for key, original in boards.items():
                start = time.perf_counter()
                board = original if original.turn else original.mirror()
                logits = session.run(None, features(board, third, elo))[0][0]
                assert len(logits) == (4352 if third else 1880) and np.isfinite(logits).all()
                move = max(board.legal_moves, key=lambda m: logits[index3(m) if third else vocab[m.uci()]])
                if not original.turn:
                    move = chess.Move(chess.square_mirror(move.from_square),
                                      chess.square_mirror(move.to_square), move.promotion)
                yield key, ("M3_" if third else "M2_") + str(elo), move.uci(), elapsed(start)
        del session


def report(boards, rows):
    table = {}
    times = {}
    for key, name, uci, ms in rows:
        assert chess.Move.from_uci(uci) in boards[key].legal_moves
        assert key not in table.setdefault(name, {})
        table[name][key] = uci
        if ms != "":
            times.setdefault(name, []).append(float(ms))
    assert len(table) == 28 and all(t.keys() == boards.keys() for t in table.values())
    for name, moves in table.items():
        ref = "R_base" if name.startswith("R_") else "SF16"
        diff = sum(moves[k] != table[ref][k] for k in boards)
        mates = 0
        for k in ["16", "17"]:
            b = boards[k].copy()
            b.push_uci(moves[k])
            mates += b.is_checkmate()
        print(name, "vs", ref, diff, "mates", mates,
              "p50 ms", round(statistics.median(times[name]), 2) if name in times else "-")
    profiles = list(table)[1:17]
    print("Distinct vectors", len({tuple(table[p].values()) for p in profiles}))
    print("Split positions", sum(len({table[p][k] for p in profiles}) > 1 for k in boards))


if __name__ == "__main__":
    boards = cases()
    if "--verify" in sys.argv:
        with Path(__file__).with_name("resultados.csv").open() as stream:
            rows = list(csv.reader(stream))[1:]
    else:
        rows = [*android(boards), *rodent(boards), *maia(boards)]
    report(boards, rows)
    if "--verify" not in sys.argv:
        with (LAB / "resultados.csv").open("w", newline="") as stream:
            out = csv.writer(stream, lineterminator="\n")
            out.writerow(["case", "profile", "move", "ms"])
            out.writerows(rows)
