"""
Genera y valida la base de datos SQLite de repertorios de Chess Voice
(`app/src/main/assets/openings/repertoires_v1.db`) a partir del esquema
`docs/aut08/repertorios.sql`.

Características verificadas con python-chess:
- Repertorios separados por color ('w' y 'b') para los 16 perfiles iniciales.
- Claves de posición `cv-repetition-v1` idénticas byte a byte a `ChessBoard.computeRepetitionKey()`.
- Soporte nativo de transposiciones, pesos enteros, códigos ECO y preferencias por personalidad.
- Teoría clásica abierta y propia; cero contenido propietario de Chessmaster.
"""
import pathlib
import sqlite3
import chess

ROOT = pathlib.Path(__file__).resolve().parents[1]
SCHEMA = ROOT / "docs" / "aut08" / "repertorios.sql"
OUT_DB = ROOT / "app" / "src" / "main" / "assets" / "openings" / "repertoires_v1.db"


def cv_repetition_key(board: chess.Board) -> str:
    piece_part = board.board_fen()
    side = "w" if board.turn == chess.WHITE else "b"
    rights = 0
    if board.has_kingside_castling_rights(chess.WHITE):
        rights |= 1
    if board.has_queenside_castling_rights(chess.WHITE):
        rights |= 2
    if board.has_kingside_castling_rights(chess.BLACK):
        rights |= 4
    if board.has_queenside_castling_rights(chess.BLACK):
        rights |= 8
    ep = board.ep_square if (board.ep_square is not None and board.has_legal_en_passant()) else -1
    return f"{piece_part} {side} {rights} {ep}"


# (book, side, prefix_uci, [(move_uci, weight, eco), ...])
LINES = [
    # ==================== BOOK_BALANCED ====================
    ("book_balanced", "w", "", [("e2e4", 60, "B00"), ("d2d4", 40, "A40")]),
    ("book_balanced", "w", "e2e4 e7e5", [("g1f3", 75, "C40"), ("b1c3", 25, "C25")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6", [("f1c4", 55, "C50"), ("f1b5", 45, "C60")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5", [("c2c3", 60, "C54"), ("d2d3", 40, "C50")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6", [("d2d3", 60, "C55"), ("f3g5", 40, "C57")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6", [("b5a4", 80, "C70"), ("b5c6", 20, "C68")]),
    ("book_balanced", "w", "e2e4 c7c5", [("g1f3", 70, "B27"), ("b1c3", 30, "B23")]),
    ("book_balanced", "w", "e2e4 e7e6", [("d2d4", 85, "C00"), ("d2d3", 15, "C00")]),
    ("book_balanced", "w", "e2e4 c7c6", [("d2d4", 85, "B12"), ("b1c3", 15, "B10")]),
    ("book_balanced", "w", "d2d4 d7d5", [("c2c4", 65, "D06"), ("g1f3", 35, "D02")]),
    ("book_balanced", "w", "d2d4 g8f6", [("c2c4", 60, "A50"), ("g1f3", 40, "A46")]),

    ("book_balanced", "b", "e2e4", [("e7e5", 65, "C20"), ("c7c5", 20, "B20"), ("d7d5", 15, "B01")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3", [("b8c6", 75, "C44"), ("g8f6", 25, "C42")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3 b8c6 f1c4", [("f8c5", 55, "C50"), ("g8f6", 45, "C55")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3 b8c6 f1b5", [("a7a6", 65, "C70"), ("g8f6", 35, "C65")]),
    ("book_balanced", "b", "d2d4", [("d7d5", 65, "D00"), ("g8f6", 35, "A45")]),
    ("book_balanced", "b", "d2d4 d7d5 c2c4", [("e7e6", 60, "D30"), ("c7c6", 40, "D10")]),
    ("book_balanced", "b", "c2c4", [("e7e5", 55, "A20"), ("g8f6", 45, "A15")]),
    ("book_balanced", "b", "g1f3", [("d7d5", 60, "A06"), ("g8f6", 40, "A05")]),

    # ==================== BOOK_ATTACKING ====================
    ("book_attacking", "w", "", [("e2e4", 85, "B00"), ("d2d4", 15, "A40")]),
    ("book_attacking", "w", "e2e4 e7e5", [("f2f4", 45, "C30"), ("g1f3", 55, "C40")]),
    ("book_attacking", "w", "e2e4 e7e5 g1f3 b8c6", [("d2d4", 60, "C44"), ("f1c4", 40, "C50")]),
    ("book_attacking", "w", "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4", [("f3d4", 55, "C45"), ("f1c4", 45, "C44")]),
    ("book_attacking", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5", [("b2b4", 50, "C51"), ("c2c3", 50, "C54")]),
    ("book_attacking", "w", "e2e4 c7c5", [("g1f3", 75, "B27"), ("b1c3", 25, "B23")]),
    ("book_attacking", "w", "e2e4 c7c5 g1f3 d7d6", [("d2d4", 85, "B54"), ("f1b5", 15, "B51")]),
    ("book_attacking", "w", "e2e4 c7c5 g1f3 b8c6", [("d2d4", 80, "B32"), ("f1b5", 20, "B30")]),
    ("book_attacking", "w", "e2e4 e7e6", [("d2d4", 90, "C00"), ("g1f3", 10, "C00")]),
    ("book_attacking", "w", "e2e4 e7e6 d2d4 d7d5", [("b1c3", 65, "C11"), ("e4e5", 35, "C02")]),
    ("book_attacking", "w", "e2e4 c7c6", [("d2d4", 85, "B12"), ("b1c3", 15, "B10")]),
    ("book_attacking", "w", "e2e4 c7c6 d2d4 d7d5", [("e4e5", 55, "B12"), ("b1c3", 45, "B15")]),

    ("book_attacking", "b", "e2e4", [("c7c5", 65, "B20"), ("e7e5", 35, "C20")]),
    ("book_attacking", "b", "e2e4 c7c5 g1f3", [("d7d6", 55, "B50"), ("b8c6", 45, "B30")]),
    ("book_attacking", "b", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3", [("a7a6", 65, "B90"), ("g7g6", 35, "B70")]),
    ("book_attacking", "b", "d2d4", [("f7f5", 45, "A80"), ("g8f6", 55, "A45")]),
    ("book_attacking", "b", "d2d4 g8f6 c2c4", [("c7c5", 50, "A56"), ("g7g6", 50, "E60")]),
    ("book_attacking", "b", "d2d4 g8f6 c2c4 c7c5 d4d5", [("b7b5", 70, "A57"), ("e7e6", 30, "A60")]),
    ("book_attacking", "b", "c2c4", [("e7e5", 65, "A20"), ("g8f6", 35, "A15")]),
    ("book_attacking", "b", "g1f3", [("c7c5", 55, "A04"), ("f7f5", 45, "A04")]),

    # ==================== BOOK_DEFENSIVE ====================
    ("book_defensive", "w", "", [("d2d4", 65, "A40"), ("g1f3", 35, "A04")]),
    ("book_defensive", "w", "d2d4 d7d5", [("c1f4", 65, "D02"), ("g1f3", 35, "D02")]),
    ("book_defensive", "w", "d2d4 g8f6", [("c1f4", 60, "A45"), ("g1f3", 40, "A46")]),
    ("book_defensive", "w", "d2d4 d7d5 c1f4 g8f6", [("e2e3", 80, "D02"), ("g1f3", 20, "D02")]),
    ("book_defensive", "w", "g1f3 d7d5", [("d2d4", 55, "D02"), ("g2g3", 45, "A07")]),
    ("book_defensive", "w", "g1f3 g8f6", [("g2g3", 60, "A05"), ("d2d4", 40, "A46")]),
    ("book_defensive", "w", "e2e4 e7e5", [("g1f3", 85, "C40"), ("f1c4", 15, "C23")]),

    ("book_defensive", "b", "e2e4", [("c7c6", 55, "B10"), ("e7e6", 30, "C00"), ("e7e5", 15, "C20")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4", [("d7d5", 100, "B12")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4 d7d5 b1c3", [("d5e4", 100, "B15")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4 d7d5 e4e5", [("c8f5", 80, "B12"), ("c6c5", 20, "B12")]),
    ("book_defensive", "b", "e2e4 e7e6 d2d4", [("d7d5", 100, "C00")]),
    ("book_defensive", "b", "e2e4 e7e5 g1f3", [("g8f6", 65, "C42"), ("b8c6", 35, "C44")]),
    ("book_defensive", "b", "d2d4", [("d7d5", 70, "D00"), ("c7c6", 30, "A40")]),
    ("book_defensive", "b", "d2d4 d7d5 c2c4", [("c7c6", 55, "D10"), ("e7e6", 45, "D30")]),
    ("book_defensive", "b", "c2c4", [("c7c6", 55, "A11"), ("e7e6", 45, "A13")]),
    ("book_defensive", "b", "g1f3", [("d7d5", 65, "A06"), ("g8f6", 35, "A05")]),

    # ==================== BOOK_TACTICAL ====================
    ("book_tactical", "w", "", [("e2e4", 80, "B00"), ("d2d4", 20, "A40")]),
    ("book_tactical", "w", "e2e4 e7e5", [("g1f3", 75, "C40"), ("d2d4", 25, "C21")]),
    ("book_tactical", "w", "e2e4 e7e5 g1f3 b8c6", [("d2d4", 65, "C44"), ("f1c4", 35, "C50")]),
    ("book_tactical", "w", "e2e4 c7c5", [("g1f3", 80, "B27"), ("c2c3", 20, "B22")]),
    ("book_tactical", "w", "e2e4 c7c5 g1f3 d7d6", [("d2d4", 90, "B54"), ("c2c3", 10, "B50")]),
    ("book_tactical", "w", "e2e4 c7c5 g1f3 b8c6", [("d2d4", 85, "B32"), ("b1c3", 15, "B30")]),
    ("book_tactical", "w", "d2d4 g8f6", [("c2c4", 75, "A50"), ("b1c3", 25, "A45")]),
    ("book_tactical", "w", "d2d4 d7d5", [("c2c4", 80, "D06"), ("b1c3", 20, "D00")]),

    ("book_tactical", "b", "e2e4", [("c7c5", 70, "B20"), ("e7e5", 30, "C20")]),
    ("book_tactical", "b", "e2e4 c7c5 g1f3", [("d7d6", 55, "B50"), ("b8c6", 45, "B30")]),
    ("book_tactical", "b", "d2d4", [("g8f6", 85, "A45"), ("d7d5", 15, "D00")]),
    ("book_tactical", "b", "d2d4 g8f6 c2c4", [("g7g6", 80, "E60"), ("c7c5", 20, "A56")]),
    ("book_tactical", "b", "d2d4 g8f6 c2c4 g7g6 b1c3", [("d7d5", 55, "D80"), ("f8g7", 45, "E60")]),
    ("book_tactical", "b", "c2c4", [("g8f6", 60, "A15"), ("e7e5", 40, "A20")]),
    ("book_tactical", "b", "g1f3", [("g8f6", 60, "A05"), ("c7c5", 40, "A04")]),

    # ==================== BOOK_POSITIONAL ====================
    ("book_positional", "w", "", [("d2d4", 45, "A40"), ("c2c4", 35, "A10"), ("g1f3", 20, "A04")]),
    ("book_positional", "w", "d2d4 d7d5", [("c2c4", 80, "D06"), ("g1f3", 20, "D02")]),
    ("book_positional", "w", "d2d4 g8f6", [("c2c4", 75, "A50"), ("g1f3", 25, "A46")]),
    ("book_positional", "w", "d2d4 g8f6 c2c4 e7e6", [("g2g3", 55, "E00"), ("g1f3", 30, "E10"), ("b1c3", 15, "E20")]),
    ("book_positional", "w", "d2d4 g8f6 c2c4 e7e6 g2g3 d7d5", [("f1g2", 90, "E01"), ("g1f3", 10, "E01")]),
    ("book_positional", "w", "c2c4 e7e5", [("b1c3", 60, "A25"), ("g2g3", 40, "A20")]),
    ("book_positional", "w", "c2c4 g8f6", [("b1c3", 55, "A16"), ("g1f3", 45, "A15")]),
    ("book_positional", "w", "c2c4 c7c5", [("g1f3", 55, "A30"), ("b1c3", 45, "A34")]),
    ("book_positional", "w", "g1f3 d7d5", [("g2g3", 55, "A07"), ("c2c4", 45, "A09")]),
    ("book_positional", "w", "e2e4 e7e5 g1f3 b8c6", [("f1b5", 85, "C60"), ("f1c4", 15, "C50")]),

    ("book_positional", "b", "e2e4", [("e7e6", 40, "C00"), ("c7c5", 35, "B20"), ("e7e5", 25, "C20")]),
    ("book_positional", "b", "e2e4 e7e5 g1f3", [("b8c6", 55, "C44"), ("g8f6", 45, "C42")]),
    ("book_positional", "b", "e2e4 e7e5 g1f3 b8c6 f1b5", [("g8f6", 65, "C65"), ("a7a6", 35, "C70")]),
    ("book_positional", "b", "d2d4", [("g8f6", 60, "A45"), ("d7d5", 40, "D00")]),
    ("book_positional", "b", "d2d4 d7d5 c2c4", [("e7e6", 55, "D30"), ("c7c6", 45, "D10")]),
    ("book_positional", "b", "d2d4 g8f6 c2c4", [("e7e6", 65, "E00"), ("g7g6", 35, "E60")]),
    ("book_positional", "b", "d2d4 g8f6 c2c4 e7e6 b1c3", [("f8b4", 80, "E20"), ("d7d5", 20, "D35")]),
    ("book_positional", "b", "d2d4 g8f6 c2c4 e7e6 g1f3", [("b7b6", 55, "E12"), ("d7d5", 45, "D37")]),
    ("book_positional", "b", "c2c4", [("e7e6", 55, "A13"), ("g8f6", 45, "A15")]),
    ("book_positional", "b", "g1f3", [("d7d5", 55, "A06"), ("g8f6", 45, "A05")]),
]

# Asignación por perfil y color (id, book_white, book_black)
ASSIGNMENTS = [
    ("principiante", "book_balanced",   "book_balanced"),
    ("lab08_nora",   "book_tactical",   "book_balanced"),
    ("lab08_tomas",  "book_balanced",   "book_attacking"),
    ("lab08_elisa",  "book_defensive",  "book_defensive"),
    ("equilibrado",  "book_balanced",   "book_balanced"),
    ("atacante",     "book_attacking",  "book_attacking"),
    ("lab08_leo",    "book_positional", "book_defensive"),
    ("defensivo",    "book_defensive",  "book_defensive"),
    ("lab08_ines",   "book_positional", "book_tactical"),
    ("tactico",      "book_tactical",   "book_tactical"),
    ("posicional",   "book_positional", "book_positional"),
    ("avanzado",     "book_balanced",   "book_positional"),
    ("lab08_saul",   "book_attacking",  "book_attacking"),
    ("lab08_ada",    "book_positional", "book_defensive"),
    ("lab08_bruno",  "book_positional", "book_positional"),
    ("maestro",      "book_positional", "book_positional"),
]

# Preferencias individuales (profile, side, book, prefix_uci, move_uci, weight)
PREFERENCES = [
    ("principiante", "w", "book_balanced",   "",           "e2e4", 90),
    ("principiante", "b", "book_balanced",   "e2e4",       "e7e5", 90),
    ("lab08_nora",   "b", "book_balanced",   "e2e4",       "d7d5", 80),
    ("lab08_tomas",  "w", "book_balanced",   "e2e4 e7e5",  "g1f3", 90),
    ("lab08_tomas",  "b", "book_attacking",  "d2d4",       "f7f5", 85),
    ("lab08_elisa",  "w", "book_defensive",  "d2d4 d7d5",  "c1f4", 95),
    ("lab08_elisa",  "b", "book_defensive",  "e2e4",       "c7c6", 90),
    ("atacante",     "w", "book_attacking",  "e2e4 e7e5",  "f2f4", 75),
    ("lab08_leo",    "w", "book_positional", "",           "d2d4", 90),
    ("lab08_leo",    "b", "book_defensive",  "e2e4 e7e5 g1f3", "g8f6", 90),
    ("defensivo",    "w", "book_defensive",  "",           "d2d4", 85),
    ("lab08_ines",   "w", "book_positional", "",           "g1f3", 80),
    ("lab08_ines",   "b", "book_tactical",   "d2d4 g8f6 c2c4", "g7g6", 90),
    ("tactico",      "b", "book_tactical",   "d2d4 g8f6 c2c4 g7g6 b1c3", "d7d5", 85),
    ("posicional",   "w", "book_positional", "d2d4 g8f6 c2c4 e7e6", "g2g3", 90),
    ("avanzado",     "w", "book_balanced",   "e2e4 e7e5 g1f3 b8c6", "f1b5", 90),
    ("lab08_saul",   "w", "book_attacking",  "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4", "f1c4", 90),
    ("lab08_saul",   "b", "book_attacking",  "d2d4 g8f6 c2c4 c7c5 d4d5", "b7b5", 95),
    ("lab08_ada",    "w", "book_positional", "d2d4 g8f6 c2c4 e7e6", "g2g3", 95),
    ("lab08_ada",    "b", "book_defensive",  "d2d4 d7d5 c2c4", "c7c6", 90),
    ("lab08_bruno",  "w", "book_positional", "",           "c2c4", 90),
    ("lab08_bruno",  "b", "book_positional", "e2e4",       "e7e6", 85),
    ("maestro",      "w", "book_positional", "",           "c2c4", 60),
    ("maestro",      "b", "book_positional", "e2e4",       "c7c5", 65),
]


def build_db() -> None:
    OUT_DB.parent.mkdir(parents=True, exist_ok=True)
    if OUT_DB.exists():
        OUT_DB.unlink()

    con = sqlite3.connect(str(OUT_DB))
    try:
        con.executescript(SCHEMA.read_text(encoding="utf-8"))
        con.execute(
            "INSERT INTO pack(singleton, id, revision, key_scheme, source_url, license) VALUES(1,?,?,?,?,?)",
            (
                "chessvoice-openings-v1",
                1,
                "cv-repetition-v1",
                "https://github.com/GianCL/ChessVoice",
                "Original Chess Voice / Open Classical Theory (CC0/GPLv3 compatible)",
            ),
        )
        books = sorted({b for b, _, _, _ in LINES})
        for book in books:
            for side in ("w", "b"):
                con.execute("INSERT INTO repertoire(book, side) VALUES(?,?)", (book, side))

        for prof, bw, bb in ASSIGNMENTS:
            con.execute("INSERT INTO assignment(profile, side, book) VALUES(?,?,?)", (prof, "w", bw))
            con.execute("INSERT INTO assignment(profile, side, book) VALUES(?,?,?)", (prof, "b", bb))

        inserted_lines = 0
        for book, side, prefix, moves in LINES:
            board = chess.Board()
            if prefix.strip():
                for u in prefix.split():
                    mv = chess.Move.from_uci(u)
                    assert mv in board.legal_moves, f"Illegal prefix move {u} in {prefix}"
                    board.push(mv)
            expected_turn = chess.WHITE if side == "w" else chess.BLACK
            assert board.turn == expected_turn, f"Turn mismatch for {book}/{side} after '{prefix}'"
            pos = cv_repetition_key(board)
            for move_uci, weight, eco in moves:
                mv = chess.Move.from_uci(move_uci)
                assert mv in board.legal_moves, f"Illegal candidate {move_uci} after '{prefix}'"
                con.execute(
                    "INSERT OR REPLACE INTO line(book, side, pos, move, weight, eco) VALUES(?,?,?,?,?,?)",
                    (book, side, pos, move_uci, weight, eco),
                )
                inserted_lines += 1

        inserted_prefs = 0
        for prof, side, book, prefix, move_uci, weight in PREFERENCES:
            board = chess.Board()
            if prefix.strip():
                for u in prefix.split():
                    board.push_uci(u)
            pos = cv_repetition_key(board)
            con.execute(
                "INSERT INTO preference(profile, side, book, pos, move, weight) VALUES(?,?,?,?,?,?)",
                (prof, side, book, pos, move_uci, weight),
            )
            inserted_prefs += 1

        con.commit()
        con.execute("VACUUM")
        # Integrity & foreign key check
        assert con.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
        assert con.execute("PRAGMA foreign_key_check").fetchall() == []
        cand_count = con.execute("SELECT COUNT(*) FROM candidates").fetchone()[0]
        print(
            f"Built {OUT_DB} ({OUT_DB.stat().st_size:,d} bytes) | "
            f"books={len(books)} profiles={len(ASSIGNMENTS)} lines={inserted_lines} prefs={inserted_prefs} view_candidates={cand_count}"
        )
    finally:
        con.close()


if __name__ == "__main__":
    build_db()
