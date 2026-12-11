CREATE TABLE IF NOT EXISTS external_current (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, captured_at INTEGER NOT NULL,
 p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, ingested_at INTEGER NOT NULL,
 PRIMARY KEY(match_id,operator_id)
);
CREATE INDEX IF NOT EXISTS external_current_match ON external_current(match_id);
