-- Short-lived, source-timestamped observations, distinct from full-history imports.
CREATE TABLE IF NOT EXISTS external_catalog_observations (
 match_id TEXT NOT NULL, operator_id INTEGER NOT NULL, captured_at INTEGER NOT NULL,
 p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, ingested_at INTEGER NOT NULL,
 PRIMARY KEY(match_id,operator_id,captured_at)
);
CREATE INDEX IF NOT EXISTS external_obs_time ON external_catalog_observations(captured_at);
