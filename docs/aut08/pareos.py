"""Genera un calendario CSV sin ejecutar ningún motor. Requiere python-chess."""
import csv
import itertools
import sys
import chess

# Diez prefijos propios de dos plies y cinco continuaciones plausibles por prefijo.
PREFIXES = (
    ("e2e4 e7e5", "g1f3 b1c3 f1c4 f2f4 d2d4"),
    ("e2e4 c7c5", "g1f3 b1c3 c2c3 d2d4 g2g3"),
    ("e2e4 e7e6", "d2d4 d2d3 b1c3 g1f3 c2c4"),
    ("e2e4 c7c6", "d2d4 d2d3 b1c3 g1f3 c2c4"),
    ("d2d4 d7d5", "c2c4 g1f3 c1f4 b1c3 e2e3"),
    ("d2d4 g8f6", "c2c4 g1f3 c1f4 b1c3 c1g5"),
    ("d2d4 f7f5", "c2c4 g1f3 g2g3 b1c3 c1g5"),
    ("c2c4 e7e5", "b1c3 g1f3 g2g3 e2e3 d2d3"),
    ("c2c4 c7c5", "b1c3 g1f3 g2g3 e2e3 d2d3"),
    ("g1f3 d7d5", "g2g3 c2c4 b2b3 e2e3 d2d3"),
)


def schedule():
    seen = set()
    for prefix, replies in PREFIXES:
        for reply in replies.split():
            moves = prefix + " " + reply
            board = chess.Board()
            for move in moves.split():
                board.push_uci(move)
            key = tuple(board.fen().split()[:4])
            assert key not in seen, moves
            seen.add(key)
            for ms, seed in itertools.product((250, 750), (807, 808)):
                pair = f"{len(seen):02d}-{ms}-{seed}"
                for white, black in (("control", "candidate"), ("candidate", "control")):
                    yield pair, white, black, ms, seed, moves, board.fen()
    assert len(seen) == 50


if __name__ == "__main__":
    rows = list(schedule())
    assert len(rows) == 400
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(("pair", "white", "black", "ms", "seed", "history_uci", "fen"))
    writer.writerows(rows)
