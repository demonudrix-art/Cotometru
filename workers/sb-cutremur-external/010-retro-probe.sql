CREATE TABLE IF NOT EXISTS external_retro_probe_evidence (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, operator TEXT NOT NULL,
 checked_at INTEGER NOT NULL, status TEXT NOT NULL, captures INTEGER NOT NULL,
 opening_ts INTEGER NOT NULL, opening_1 REAL NOT NULL, opening_x REAL NOT NULL, opening_2 REAL NOT NULL,
 first_hit INTEGER, hit_1 REAL, hit_x REAL, hit_2 REAL,
 last_capture INTEGER, last_1 REAL, last_x REAL, last_2 REAL,
 evidence_sha256 TEXT, source_url TEXT NOT NULL, reported_score TEXT,
 PRIMARY KEY(match_id,operator_id)
);