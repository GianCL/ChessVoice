-- Prototipo de laboratorio. Una base de datos inmutable por versión de paquete.
PRAGMA foreign_keys = ON;
PRAGMA user_version = 1;
CREATE TABLE pack (
    singleton INTEGER PRIMARY KEY CHECK(singleton = 1),
    id TEXT NOT NULL, revision INTEGER NOT NULL CHECK(revision > 0),
    key_scheme TEXT NOT NULL CHECK(key_scheme = 'cv-repetition-v1'),
    source_url TEXT NOT NULL, license TEXT NOT NULL
);
CREATE TABLE repertoire (
    book TEXT NOT NULL, side TEXT NOT NULL CHECK(side IN ('w','b')),
    PRIMARY KEY(book,side)
) WITHOUT ROWID;
CREATE TABLE assignment (
    profile TEXT NOT NULL, side TEXT NOT NULL, book TEXT NOT NULL,
    PRIMARY KEY(profile,side),
    UNIQUE(profile,side,book),
    FOREIGN KEY(book,side) REFERENCES repertoire
) WITHOUT ROWID;
CREATE TABLE line (
    book TEXT NOT NULL, side TEXT NOT NULL, pos TEXT NOT NULL,
    move TEXT NOT NULL CHECK(
        substr(move,1,4) GLOB '[a-h][1-8][a-h][1-8]' AND
        (length(move)=4 OR (length(move)=5 AND substr(move,5,1) IN ('q','r','b','n')))
    ),
    weight INTEGER NOT NULL CHECK(typeof(weight)='integer' AND weight BETWEEN 0 AND 1000000),
    eco TEXT,
    PRIMARY KEY(book,side,pos,move),
    FOREIGN KEY(book,side) REFERENCES repertoire
) WITHOUT ROWID;
CREATE TABLE preference (
    profile TEXT NOT NULL, side TEXT NOT NULL, book TEXT NOT NULL, pos TEXT NOT NULL, move TEXT NOT NULL,
    weight INTEGER NOT NULL CHECK(typeof(weight)='integer' AND weight BETWEEN 0 AND 1000000),
    PRIMARY KEY(profile,side,book,pos,move),
    FOREIGN KEY(profile,side,book) REFERENCES assignment(profile,side,book),
    FOREIGN KEY(book,side,pos,move) REFERENCES line
) WITHOUT ROWID;
CREATE VIEW candidates AS
SELECT a.profile,l.side,l.pos,l.move,coalesce(p.weight,l.weight) AS weight
FROM assignment AS a JOIN line AS l USING(book,side)
LEFT JOIN preference AS p USING(profile,side,book,pos,move)
WHERE coalesce(p.weight,l.weight)>0;

-- Guía offline de aperturas esenciales en español (AUT-CHESSVOICE-14)
CREATE TABLE opening_guide (
    eco TEXT NOT NULL,
    name_es TEXT NOT NULL,
    side TEXT NOT NULL CHECK(side IN ('w','b')),
    moves_uci TEXT NOT NULL,
    moves_san TEXT NOT NULL,
    pos TEXT NOT NULL,
    summary_es TEXT NOT NULL,
    plan_es TEXT NOT NULL,
    PRIMARY KEY(name_es, side, moves_uci)
);
