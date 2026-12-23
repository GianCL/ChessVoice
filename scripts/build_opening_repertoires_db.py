"""
Genera y valida la base de datos SQLite de repertorios de Reyes del Ajedrez
(`app/src/main/assets/openings/repertoires_v1.db`, revision 2 · AUT-CHESSVOICE-14)
y su espejo TSV para validación JVM en `core-personalities`.

Características verificadas con python-chess:
- Repertorios separados por color ('w' y 'b') para los 19 perfiles (incl. 3 infantiles).
- Claves de posición `cv-repetition-v1` idénticas byte a byte a `ChessBoard.computeRepetitionKey()`.
- Tabla `opening_guide` con 8 aperturas esenciales en español (nombres, explicaciones y planes offline).
- Teoría clásica abierta y propia; cero contenido propietario.
"""
import pathlib
import sqlite3
import chess

ROOT = pathlib.Path(__file__).resolve().parents[1]
SCHEMA = ROOT / "docs" / "aut08" / "repertorios.sql"
OUT_DB = ROOT / "app" / "src" / "main" / "assets" / "openings" / "repertoires_v1.db"
OUT_TSV = ROOT / "core-personalities" / "src" / "main" / "resources" / "openings" / "repertoires_v1_catalog.tsv"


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
    # ==================== BOOK_CHILD_BASIC (AUT-14: perfiles infantiles) ====================
    ("book_child_basic", "w", "", [("e2e4", 70, "B00"), ("d2d4", 30, "A40")]),
    ("book_child_basic", "w", "e2e4 e7e5", [("g1f3", 75, "C40"), ("f1c4", 25, "C23")]),
    ("book_child_basic", "w", "e2e4 e7e5 g1f3 b8c6", [("f1c4", 80, "C50"), ("b1c3", 20, "C46")]),
    ("book_child_basic", "w", "d2d4 d7d5", [("c1f4", 60, "D02"), ("g1f3", 40, "D02")]),
    ("book_child_basic", "b", "e2e4", [("e7e5", 80, "C20"), ("c7c6", 20, "B10")]),
    ("book_child_basic", "b", "e2e4 e7e5 g1f3", [("b8c6", 85, "C44"), ("g8f6", 15, "C42")]),
    ("book_child_basic", "b", "d2d4", [("d7d5", 80, "D00"), ("g8f6", 20, "A45")]),

    # ==================== BOOK_BALANCED ====================
    ("book_balanced", "w", "", [("e2e4", 60, "B00"), ("d2d4", 40, "A40")]),
    ("book_balanced", "w", "e2e4 e7e5", [("g1f3", 75, "C40"), ("b1c3", 25, "C25")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6", [("f1c4", 55, "C50"), ("f1b5", 45, "C60")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5", [("c2c3", 60, "C54"), ("d2d3", 40, "C50")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6", [("d2d4", 55, "C54"), ("d2d3", 45, "C53")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6", [("d2d3", 60, "C55"), ("f3g5", 40, "C57")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6", [("b5a4", 80, "C70"), ("b5c6", 20, "C68")]),
    ("book_balanced", "w", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6", [("e1g1", 85, "C78"), ("d2d3", 15, "C77")]),
    ("book_balanced", "w", "e2e4 c7c5", [("g1f3", 70, "B27"), ("b1c3", 30, "B23")]),
    ("book_balanced", "w", "e2e4 e7e6", [("d2d4", 85, "C00"), ("d2d3", 15, "C00")]),
    ("book_balanced", "w", "e2e4 e7e6 d2d4 d7d5", [("b1c3", 50, "C11"), ("e4e5", 30, "C02"), ("b1d2", 20, "C05")]),
    ("book_balanced", "w", "e2e4 c7c6", [("d2d4", 85, "B12"), ("b1c3", 15, "B10")]),
    ("book_balanced", "w", "e2e4 c7c6 d2d4 d7d5", [("b1c3", 55, "B15"), ("e4e5", 45, "B12")]),
    ("book_balanced", "w", "d2d4 d7d5", [("c2c4", 65, "D06"), ("g1f3", 35, "D02")]),
    ("book_balanced", "w", "d2d4 d7d5 c2c4 e7e6", [("b1c3", 65, "D35"), ("g1f3", 35, "D37")]),
    ("book_balanced", "w", "d2d4 d7d5 c1f4 g8f6", [("e2e3", 75, "D02"), ("g1f3", 25, "D02")]),
    ("book_balanced", "w", "d2d4 g8f6", [("c2c4", 60, "A50"), ("g1f3", 40, "A46")]),
    ("book_balanced", "w", "d2d4 g8f6 c2c4 g7g6", [("b1c3", 80, "E60"), ("g1f3", 20, "E60")]),

    ("book_balanced", "b", "e2e4", [("e7e5", 55, "C20"), ("c7c5", 20, "B20"), ("c7c6", 15, "B10"), ("e7e6", 10, "C00")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3", [("b8c6", 75, "C44"), ("g8f6", 25, "C42")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3 b8c6 f1c4", [("f8c5", 55, "C50"), ("g8f6", 45, "C55")]),
    ("book_balanced", "b", "e2e4 e7e5 g1f3 b8c6 f1b5", [("a7a6", 65, "C70"), ("g8f6", 35, "C65")]),
    ("book_balanced", "b", "e2e4 c7c6 d2d4 d7d5 e4e5", [("c8f5", 80, "B12"), ("c6c5", 20, "B12")]),
    ("book_balanced", "b", "e2e4 e7e6 d2d4 d7d5 e4e5", [("c7c5", 100, "C02")]),
    ("book_balanced", "b", "d2d4", [("d7d5", 65, "D00"), ("g8f6", 35, "A45")]),
    ("book_balanced", "b", "d2d4 d7d5 c2c4", [("e7e6", 60, "D30"), ("c7c6", 40, "D10")]),
    ("book_balanced", "b", "d2d4 d7d5 c1f4", [("g8f6", 60, "D02"), ("c7c5", 40, "D02")]),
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
    ("book_attacking", "w", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6", [("c1e3", 50, "B90"), ("f1e2", 50, "B92")]),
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
    ("book_attacking", "b", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3", [("e8g8", 65, "E62"), ("b8d7", 35, "E62")]),
    ("book_attacking", "b", "d2d4 g8f6 c2c4 c7c5 d4d5", [("b7b5", 70, "A57"), ("e7e6", 30, "A60")]),
    ("book_attacking", "b", "c2c4", [("e7e5", 65, "A20"), ("g8f6", 35, "A15")]),
    ("book_attacking", "b", "g1f3", [("c7c5", 55, "A04"), ("f7f5", 45, "A04")]),

    # ==================== BOOK_DEFENSIVE ====================
    ("book_defensive", "w", "", [("d2d4", 65, "A40"), ("g1f3", 35, "A04")]),
    ("book_defensive", "w", "d2d4 d7d5", [("c1f4", 65, "D02"), ("g1f3", 35, "D02")]),
    ("book_defensive", "w", "d2d4 g8f6", [("c1f4", 60, "A45"), ("g1f3", 40, "A46")]),
    ("book_defensive", "w", "d2d4 d7d5 c1f4 g8f6", [("e2e3", 80, "D02"), ("g1f3", 20, "D02")]),
    ("book_defensive", "w", "d2d4 d7d5 c1f4 g8f6 e2e3 e7e6", [("g1f3", 70, "D02"), ("b1d2", 30, "D02")]),
    ("book_defensive", "w", "g1f3 d7d5", [("d2d4", 55, "D02"), ("g2g3", 45, "A07")]),
    ("book_defensive", "w", "g1f3 g8f6", [("g2g3", 60, "A05"), ("d2d4", 40, "A46")]),
    ("book_defensive", "w", "e2e4 e7e5", [("g1f3", 85, "C40"), ("f1c4", 15, "C23")]),

    ("book_defensive", "b", "e2e4", [("c7c6", 55, "B10"), ("e7e6", 30, "C00"), ("e7e5", 15, "C20")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4", [("d7d5", 100, "B12")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4 d7d5 b1c3", [("d5e4", 100, "B15")]),
    ("book_defensive", "b", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4", [("c8f5", 65, "B18"), ("b8d7", 35, "B17")]),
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
    ("book_positional", "w", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6", [("g1f3", 60, "E62"), ("f2f3", 40, "E80")]),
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

# Asignación por perfil y color (19 perfiles: 3 infantiles + 8 originales + 8 avanzados)
ASSIGNMENTS = [
    ("child_300",    "book_child_basic", "book_child_basic"),
    ("child_400",    "book_child_basic", "book_child_basic"),
    ("child_500",    "book_child_basic", "book_child_basic"),
    ("principiante", "book_balanced",    "book_balanced"),
    ("lab08_nora",   "book_tactical",    "book_balanced"),
    ("lab08_tomas",  "book_balanced",    "book_attacking"),
    ("lab08_elisa",  "book_defensive",   "book_defensive"),
    ("equilibrado",  "book_balanced",    "book_balanced"),
    ("atacante",     "book_attacking",   "book_attacking"),
    ("lab08_leo",    "book_positional",  "book_defensive"),
    ("defensivo",    "book_defensive",   "book_defensive"),
    ("lab08_ines",   "book_positional",  "book_tactical"),
    ("tactico",      "book_tactical",    "book_tactical"),
    ("posicional",   "book_positional",  "book_positional"),
    ("avanzado",     "book_balanced",    "book_positional"),
    ("lab08_saul",   "book_attacking",   "book_attacking"),
    ("lab08_ada",    "book_positional",  "book_defensive"),
    ("lab08_bruno",  "book_positional",  "book_positional"),
    ("maestro",      "book_positional",  "book_positional"),
]

# Preferencias individuales (profile, side, book, prefix_uci, move_uci, weight)
PREFERENCES = [
    ("principiante", "w", "book_balanced",   "",           "e2e4", 90),
    ("principiante", "b", "book_balanced",   "e2e4",       "e7e5", 90),
    ("lab08_nora",   "b", "book_balanced",   "e2e4",       "c7c6", 80),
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

# Guía offline de las 8 aperturas esenciales en español (AUT-CHESSVOICE-14)
# (eco, name_es, side, moves_uci, summary_es, plan_es)
OPENING_GUIDE = [
    ("C50", "Apertura Italiana", "w", "e2e4 e7e5 g1f3 b8c6 f1c4",
     "Desarrollo rápido hacia el centro presionando el punto vulnerable f7.",
     "Enroca corto pronto, prepara c3 + d4 para abrir el centro y activa la torre en e1."),
    ("C54", "Apertura Italiana (Giuoco Piano)", "w", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3",
     "Lucha posicional sólida con piezas armónicas y mínima exposición táctica.",
     "Maniobra Cbd2–f1–g3 y busca rupturas en d4 o f4 tras completar el enroque."),
    ("C60", "Apertura Española (Ruy López)", "w", "e2e4 e7e5 g1f3 b8c6 f1b5",
     "Clásica presión estratégica sobre el caballo que defiende el peón e5.",
     "Ante a6 retira a4, enroca corto y prepara c3 + d4 dominando el centro."),
    ("C78", "Apertura Española (Variante Cerrada)", "w", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1",
     "Posición rica de maniobras donde ambos bandos luchan por espacio central.",
     "Juega Te1, c3 y d4; traslada el caballo b1–d2–f1–g3 hacia el flanco de rey."),
    ("B20", "Defensa Siciliana", "b", "e2e4 c7c5",
     "La respuesta más combativa contra e4: lucha asimétrica por la casilla d4.",
     "Combina desarrollo rápido con presión en la columna semiabierta c y contragolpe en el flanco de dama."),
    ("B90", "Defensa Siciliana (Najdorf)", "b", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6",
     "Variante aguda y flexible muy popular a nivel de club y maestro.",
     "Prepara e5 o e6 según el sistema blanco, con b5 y Ab7 o Ae6 en el flanco de dama."),
    ("C00", "Defensa Francesa", "b", "e2e4 e7e6 d2d4 d7d5",
     "Defensa sólida de cadena de peones que desafía de inmediato al centro blanco.",
     "Ataca la base d4 con c5, desarrolla Cc6 y Db6, y busca contrajuego en el flanco de dama."),
    ("C02", "Defensa Francesa (Avance)", "b", "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5",
     "Estructura cerrada donde las negras golpean enseguida la base de peones d4.",
     "Aumenta la presión sobre d4 con Cc6, Db6 y Ch6–f5; evita dejar encerrado el alfil de c8."),
    ("B10", "Defensa Caro-Kann", "b", "e2e4 c7c6 d2d4 d7d5",
     "Alternativa muy sólida a la Francesa que permite sacar el alfil de c8 antes de e6.",
     "Mantiene una estructura sana con c6–d5 y busca igualdad cómoda y buenos finales."),
    ("B18", "Defensa Caro-Kann (Clásica)", "b", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5",
     "Las negras activan primero el alfil de casillas claras para consolidar e6 y Cd7.",
     "Recoloca el alfil en g6, completa Cgf6 y e6, y enroca seguro."),
    ("D06", "Gambito de Dama", "w", "d2d4 d7d5 c2c4",
     "Ofrece momentáneamente el peón c4 para controlar el centro con d4 y e4.",
     "Desarrolla Cc3 y Cf3, recupera el peón si es capturado y aprovecha la columna c."),
    ("D35", "Gambito de Dama Declinado", "b", "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6",
     "Estructura clásica muy fiable contra 1.d4 con escasas debilidades.",
     "Enroca corto, prepara c5 o e5 para liberar el alfil de c8 y equilibrar el centro."),
    ("E60", "Defensa India de Rey", "b", "d2d4 g8f6 c2c4 g7g6",
     "Defensa hipermoderna: permite el centro blanco para contragolpear con fianchetto y e5/c5.",
     "Coloca el alfil en g7, enroca corto y prepara la ruptura típica e5 o f5."),
    ("E62", "Defensa India de Rey (Variante Clásica)", "b", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3",
     "Batalla estratégica de ataques en flancos opuestos.",
     "Las negras buscan e5 y f5 con ataque al rey; las blancas presionan en c5 y el flanco de dama."),
    ("D02", "Sistema Londres", "w", "d2d4 d7d5 c1f4",
     "Sistema universal, sólido y fácil de aprender contra casi cualquier respuesta negra.",
     "Sostiene d4 con e3 y c3 (pirámide), desarrolla Cf3, Cbd2 y Ad3, y controla la casilla e5."),
    ("A45", "Sistema Londres (contra Cf6)", "w", "d2d4 g8f6 c1f4",
     "Mismo esquema armónico adaptándose a defensas indias con Cf6.",
     "Completa e3, Cf3, c3 y h3 para resguardar el alfil de f4 ante Ch5."),
]


def build_db() -> None:
    OUT_DB.parent.mkdir(parents=True, exist_ok=True)
    OUT_TSV.parent.mkdir(parents=True, exist_ok=True)
    if OUT_DB.exists():
        OUT_DB.unlink()

    tsv_rows = ["KIND\tBOOK_OR_ECO\tSIDE\tPREFIX_OR_NAME\tMOVE_OR_MOVES\tWEIGHT_OR_SUMMARY\tECO_OR_PLAN"]

    con = sqlite3.connect(str(OUT_DB))
    try:
        con.executescript(SCHEMA.read_text(encoding="utf-8"))
        con.execute(
            "INSERT INTO pack(singleton, id, revision, key_scheme, source_url, license) VALUES(1,?,?,?,?,?)",
            (
                "chessvoice-openings-v1",
                2,
                "cv-repetition-v1",
                "https://github.com/GianCL/ChessVoice",
                "Original Reyes del Ajedrez / Open Classical Theory (CC0/GPLv3 compatible)",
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
                tsv_rows.append(f"LINE\t{book}\t{side}\t{prefix}\t{move_uci}\t{weight}\t{eco}")
                inserted_lines += 1

        inserted_prefs = 0
        for prof, side, book, prefix, move_uci, weight in PREFERENCES:
            board = chess.Board()
            if prefix.strip():
                for u in prefix.split():
                    mv = chess.Move.from_uci(u)
                    assert mv in board.legal_moves, f"Illegal pref prefix {u} in {prefix}"
                    board.push(mv)
            mv = chess.Move.from_uci(move_uci)
            assert mv in board.legal_moves, f"Illegal pref move {move_uci} for {prof} after '{prefix}'"
            pos = cv_repetition_key(board)
            con.execute(
                "INSERT INTO preference(profile, side, book, pos, move, weight) VALUES(?,?,?,?,?,?)",
                (prof, side, book, pos, move_uci, weight),
            )
            inserted_prefs += 1

        inserted_guides = 0
        for eco, name_es, side, moves_uci, summary_es, plan_es in OPENING_GUIDE:
            board = chess.Board()
            san_parts = []
            for idx, u in enumerate(moves_uci.split()):
                mv = chess.Move.from_uci(u)
                assert mv in board.legal_moves, f"Illegal guide move {u} in {name_es} ({moves_uci})"
                san = board.san(mv)
                if board.turn == chess.WHITE:
                    san_parts.append(f"{idx // 2 + 1}.{san}")
                else:
                    san_parts.append(san)
                board.push(mv)
            moves_san = " ".join(san_parts)
            pos = cv_repetition_key(board)
            con.execute(
                "INSERT INTO opening_guide(eco, name_es, side, moves_uci, moves_san, pos, summary_es, plan_es) VALUES(?,?,?,?,?,?,?,?)",
                (eco, name_es, side, moves_uci, moves_san, pos, summary_es, plan_es),
            )
            tsv_rows.append(f"GUIDE\t{eco}\t{side}\t{name_es}\t{moves_uci}\t{summary_es}\t{plan_es}")
            inserted_guides += 1

        con.commit()
        con.execute("VACUUM")
        assert con.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
        assert con.execute("PRAGMA foreign_key_check").fetchall() == []
        cand_count = con.execute("SELECT COUNT(*) FROM candidates").fetchone()[0]
        OUT_TSV.write_text("\n".join(tsv_rows) + "\n", encoding="utf-8")
        print(
            f"Built {OUT_DB} ({OUT_DB.stat().st_size:,d} bytes) | "
            f"rev=2 books={len(books)} profiles={len(ASSIGNMENTS)} lines={inserted_lines} "
            f"prefs={inserted_prefs} guides={inserted_guides} view_candidates={cand_count}"
        )
        print(f"Built {OUT_TSV} ({OUT_TSV.stat().st_size:,d} bytes)")
    finally:
        con.close()


if __name__ == "__main__":
    build_db()
