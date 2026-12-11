CREATE TABLE IF NOT EXISTS external_candidates (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, category TEXT NOT NULL,
 source_ts INTEGER NOT NULL, discovered_at INTEGER NOT NULL,
 PRIMARY KEY(match_id,operator_id,category)
);
CREATE INDEX IF NOT EXISTS external_candidates_recent ON external_candidates(discovered_at,match_id);
