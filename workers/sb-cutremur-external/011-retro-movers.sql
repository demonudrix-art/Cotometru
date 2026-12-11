CREATE TABLE IF NOT EXISTS external_retro_mover_jobs (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, operator TEXT NOT NULL,
 kickoff INTEGER NOT NULL, home TEXT NOT NULL, away TEXT NOT NULL,
 first_source_ts INTEGER NOT NULL, last_source_ts INTEGER NOT NULL, max_deviation REAL NOT NULL,
 status TEXT NOT NULL DEFAULT 'PENDING', next_due INTEGER NOT NULL DEFAULT 0,
 attempts INTEGER NOT NULL DEFAULT 0, checked_at INTEGER, error TEXT,
 PRIMARY KEY(match_id,operator_id)
);
CREATE INDEX IF NOT EXISTS external_retro_mover_due ON external_retro_mover_jobs(status,next_due);
