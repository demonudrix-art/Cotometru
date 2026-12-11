-- Retrospective archive only; never drives push or paper receipts.
CREATE TABLE IF NOT EXISTS external_retro_days (
 day TEXT PRIMARY KEY, priority INTEGER NOT NULL DEFAULT 0, page INTEGER NOT NULL DEFAULT 1,
 pages INTEGER, source_total INTEGER, status TEXT NOT NULL DEFAULT 'PENDING',
 checked_at INTEGER, error TEXT, next_due INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS external_retro_fixtures (
 match_id TEXT PRIMARY KEY, home_id TEXT NOT NULL, away_id TEXT NOT NULL, home TEXT NOT NULL, away TEXT NOT NULL,
 league TEXT, kickoff INTEGER NOT NULL, status TEXT NOT NULL,
 priority INTEGER NOT NULL DEFAULT 0, scan_status TEXT NOT NULL DEFAULT 'PENDING',
 attempts INTEGER NOT NULL DEFAULT 0, next_due INTEGER NOT NULL DEFAULT 0, checked_at INTEGER, error TEXT
);
CREATE TABLE IF NOT EXISTS external_retro_series (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, operator TEXT NOT NULL,
 opening_ts INTEGER NOT NULL, p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL,
 priority INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT 'PENDING',
 attempts INTEGER NOT NULL DEFAULT 0, next_due INTEGER NOT NULL DEFAULT 0, checked_at INTEGER,
 captures INTEGER, error TEXT, PRIMARY KEY(match_id,operator_id)
);
CREATE TABLE IF NOT EXISTS external_retro_cases (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, discovered_at INTEGER NOT NULL,
 first_hit INTEGER NOT NULL, source_url TEXT NOT NULL, evidence_sha256 TEXT NOT NULL,
 captures INTEGER NOT NULL, last_capture INTEGER NOT NULL, close_complete INTEGER NOT NULL,
 origin TEXT NOT NULL DEFAULT 'RETROSPECTIVE', PRIMARY KEY(match_id,operator_id)
);
CREATE TABLE IF NOT EXISTS external_retro_runs (
 run_id TEXT PRIMARY KEY, started_at INTEGER NOT NULL, finished_at INTEGER NOT NULL,
 status TEXT NOT NULL, detail TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS external_retro_meta (key TEXT PRIMARY KEY,value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS external_retro_sb_reference (
 sb_event_id INTEGER PRIMARY KEY, fixture TEXT NOT NULL, kickoff INTEGER NOT NULL,
 side TEXT NOT NULL, detected_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS external_retro_series_due ON external_retro_series(status,next_due,priority);
CREATE INDEX IF NOT EXISTS external_retro_fixtures_due ON external_retro_fixtures(scan_status,next_due,priority);
