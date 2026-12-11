-- CUTREMUR EXTREM EXTERN: isolated D1; no Superbet references.
CREATE TABLE IF NOT EXISTS external_events (
  match_id TEXT PRIMARY KEY, home_id TEXT NOT NULL, away_id TEXT NOT NULL, home TEXT NOT NULL, away TEXT NOT NULL,
  league TEXT, kickoff INTEGER NOT NULL, first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL,
  status TEXT NOT NULL, quarantine TEXT, result_home INTEGER, result_away INTEGER, result_source TEXT
);
CREATE TABLE IF NOT EXISTS external_operators (
  operator_id INTEGER PRIMARY KEY, name TEXT NOT NULL, first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS external_openings (
  match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, opening_ts INTEGER NOT NULL,
  p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, recorded_at INTEGER NOT NULL,
  PRIMARY KEY(match_id,operator_id), FOREIGN KEY(match_id) REFERENCES external_events(match_id)
);
CREATE TABLE IF NOT EXISTS external_quotes (
  match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, captured_at INTEGER NOT NULL,
  p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, ingested_at INTEGER NOT NULL,
  PRIMARY KEY(match_id,operator_id,captured_at)
);
CREATE TABLE IF NOT EXISTS external_detections (
  match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, first_hit INTEGER NOT NULL,
  discovered_at INTEGER NOT NULL, side TEXT NOT NULL, p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL,
  fingerprint TEXT NOT NULL, peak REAL, latest REAL, latest_at INTEGER, quality TEXT NOT NULL,
  PRIMARY KEY(match_id,operator_id)
);
CREATE TABLE IF NOT EXISTS external_jobs (
  match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, next_due INTEGER NOT NULL,
  last_ok INTEGER, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, PRIMARY KEY(match_id,operator_id)
);
CREATE TABLE IF NOT EXISTS external_runs (
  run_id TEXT PRIMARY KEY, started_at INTEGER NOT NULL, finished_at INTEGER NOT NULL, status TEXT NOT NULL,
  detail TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS external_meta (key TEXT PRIMARY KEY,value TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS external_jobs_due ON external_jobs(next_due);
CREATE INDEX IF NOT EXISTS external_events_kickoff ON external_events(kickoff);
CREATE INDEX IF NOT EXISTS external_hits_time ON external_detections(first_hit);
CREATE VIEW IF NOT EXISTS external_operator_dna AS
WITH ranked AS (
 SELECT d.*, MIN(first_hit) OVER(PARTITION BY d.match_id) AS first_in_match,
 COUNT(*) OVER(PARTITION BY d.match_id) AS confirmations
 FROM external_detections d JOIN external_events e USING(match_id)
 WHERE e.quarantine IS NULL AND d.quality='VERIFIED_HISTORY'
)
SELECT operator_id, COUNT(*) AS detected_matches,
 SUM(CASE WHEN confirmations>=2 AND first_hit=first_in_match THEN 1 ELSE 0 END) AS first_shared,
 SUM(CASE WHEN confirmations>=2 THEN 1 ELSE 0 END) AS shared_matches,
 AVG(CASE WHEN confirmations>=2 THEN first_hit-first_in_match END) AS mean_delay_seconds
FROM ranked GROUP BY operator_id;
