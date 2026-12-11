CREATE TABLE IF NOT EXISTS external_summary_jobs (
 match_id TEXT PRIMARY KEY, next_due INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
 last_ok INTEGER, last_error TEXT
);
CREATE INDEX IF NOT EXISTS external_summary_due ON external_summary_jobs(next_due);
