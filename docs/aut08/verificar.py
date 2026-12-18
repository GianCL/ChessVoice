"""Controles de solo lectura. Ejecutar con python -B docs/aut08/verificar.py."""
import csv
import hashlib
import re
import sqlite3
import struct
from pathlib import Path
from zipfile import ZipFile
import argparse

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ABIS = {"arm64-v8a": 183, "armeabi-v7a": 40, "x86_64": 62}


def alignment(blob):
    assert blob[:4] == b"\x7fELF" and blob[5] == 1
    wide = blob[4] == 2
    fmt = "<Q" if wide else "<I"
    offset = struct.unpack_from(fmt, blob, 32 if wide else 28)[0]
    size, count = struct.unpack_from("<HH", blob, 54 if wide else 42)
    loads = [struct.unpack_from(fmt, blob, i + (48 if wide else 28))[0]
             for i in range(offset, offset + size * count, size)
             if struct.unpack_from("<I", blob, i)[0] == 1]
    return struct.unpack_from("<H", blob, 18)[0], min(loads)


def scan(archives, strict):
    issues = []
    for abi, expected in ABIS.items():
        path = ROOT / "app/src/main/jniLibs" / abi / "libstockfish.so"
        if not path.exists():
            issues.append(f"{abi}: falta Stockfish")
            continue
        data = path.read_bytes()
        machine, align = alignment(data)
        assert machine == expected
        print(abi, len(data), "LOAD", align, hashlib.sha256(data).hexdigest())
        if abi != "armeabi-v7a" and align < 16384:
            issues.append(f"{abi}: Stockfish LOAD {align}")
    for file in archives:
        with ZipFile(file) as archive:
            for entry in archive.namelist():
                fields = entry.split("/")
                if len(fields) != 3 or fields[0] not in ("lib", "jni") or not entry.endswith(".so"):
                    continue
                abi = fields[1]
                if abi not in ABIS:
                    continue
                machine, align = alignment(archive.read(entry))
                assert machine == ABIS[abi]
                print(Path(file).name, entry, align)
                if abi != "armeabi-v7a" and align < 16384:
                    issues.append(f"{entry}: LOAD {align}")
    for issue in issues:
        print("PENDIENTE", issue)
    if strict and issues:
        raise SystemExit(1)


def pilot():
    with (HERE / "piloto.csv").open(encoding="utf8") as f:
        rows = list(csv.DictReader(f))
    assert len(rows) == len({r["id"] for r in rows}) == 16
    original = next((ROOT / "core-personalities/src/main").rglob("BuiltInPersonalities.kt"))
    text = original.read_text(encoding="utf8")
    profiles = re.findall(r'PersonalityProfile\(\s*id = "([^"]+)".*?personaName = "([^"]+)"', text, re.S)
    assert len(profiles) == 8
    assert sorted(profiles) == sorted((r["id"], r["nombre"]) for r in rows if r["estado"] == "actual")
    print("OK 16 perfiles, 8 identidades conservadas")


def positions(db):
    # Independent oracle already available in the development environment.
    import chess

    def key(board):
        rights = sum(1 << n for n, code in enumerate("KQkq") if code in board.castling_xfen())
        ep = board.ep_square if board.has_legal_en_passant() else -1
        return f"{board.board_fen()} {'w' if board.turn else 'b'} {rights} {ep}"

    def replay(moves):
        board = chess.Board()
        for move in moves.split():
            board.push_uci(move)
        return board

    first = replay("g1f3 d7d5 d2d4 g8f6")
    second = replay("d2d4 g8f6 g1f3 d7d5")
    assert key(first) == key(second) and first.fen() != second.fen()
    db.execute("INSERT INTO line VALUES(?,?,?,?,?,NULL)", ("base","w",key(first),"c2c4",5))
    query = "SELECT move FROM candidates WHERE profile='a' AND side='w' AND pos=?"
    assert db.execute(query, (key(second),)).fetchall() == [("c2c4",)]
    second.castling_rights = 0
    assert db.execute(query, (key(second),)).fetchone() is None
    ep = replay("e2e4 a7a6 e4e5 d7d5")
    old = key(ep)
    ep.ep_square = None
    assert key(ep) != old
    for fen, pv in [
        ("r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4", "c4f7 e8f7"),
        ("3qk3/8/8/8/8/8/8/3QK3 w - - 0 1", "d1d8 e8d8"),
        ("6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1", "d1d8")
    ]:
        board = chess.Board(fen)
        assert board.is_valid()
        for move in pv.split():
            board.push_uci(move)
    assert board.is_checkmate()
    source = next((ROOT / "core-personalities/src/main").rglob("BuiltInPersonalities.kt"))
    entries = re.findall(r'"([a-h0-9 ]*)" to listOf\(([^)]+)\)', source.read_text(encoding="utf8"))
    assert len(entries) == 47
    count = 0
    for history, candidates in entries:
        board = replay(history)
        for uci in re.findall(r'"([^"]+)"', candidates):
            assert chess.Move.from_uci(uci) in board.legal_moves
            count += 1
    print("OK python-chess", chess.__version__, "transposición, enroque, al paso, variantes y", count, "respuestas")


def books():
    db = sqlite3.connect(":memory:")
    db.executescript((HERE / "repertorios.sql").read_text(encoding="utf8"))
    db.execute("INSERT INTO pack VALUES(1,'lab',1,'cv-repetition-v1','local','original')")
    db.executemany("INSERT INTO repertoire VALUES(?,?)", [("base","w"),("def","b")])
    db.executemany("INSERT INTO assignment VALUES(?,?,?)",
                   [("a","w","base"),("a","b","def"),("b","w","base")])
    db.executemany("INSERT INTO line VALUES(?,?,?,?,?,NULL)",
                   [("base","w","root","e2e4",3),("base","w","root","d2d4",1),
                    ("def","b","after_e4","c7c6",10)])
    db.execute("INSERT INTO preference VALUES('a','w','base','root','e2e4',0)")
    sql = "SELECT move,weight FROM candidates WHERE profile=? AND side=? AND pos=? ORDER BY move"
    def query(*args):
        return db.execute(sql, args).fetchall()
    assert query("a","w","root") == [("d2d4",1)]
    assert query("b","w","root") == [("d2d4",1),("e2e4",3)]
    assert query("a","b","after_e4") == [("c7c6",10)]
    assert not query("b","b","after_e4") and not query("a","b","root")
    for args in [("base","w","root","e2e4",1),("base","w","root","b1c3",-1),
                 ("base","b","root","b1c3",1),("base","w","root","a8a9",1)]:
        try:
            db.execute("INSERT INTO line VALUES(?,?,?,?,?,NULL)",args)
        except sqlite3.IntegrityError:
            continue
        raise AssertionError(args)
    positions(db)
    assert db.execute("PRAGMA integrity_check").fetchone() == ("ok",)
    assert not db.execute("PRAGMA foreign_key_check").fetchall()
    db.close()
    print("OK SQLite", sqlite3.sqlite_version, "pesos, preferencias, colores e integridad")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("archives", nargs="*")
    parser.add_argument("--strict", action="store_true", help="Exigir Stockfish en las tres ABI y LOAD de 16 KiB en 64 bits")
    args = parser.parse_args()
    pilot()
    books()
    scan(args.archives, args.strict)
