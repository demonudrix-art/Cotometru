CREATE TABLE IF NOT EXISTS external_top_movers_snapshots (
 operator_id INTEGER NOT NULL, operator TEXT NOT NULL, source_ts INTEGER NOT NULL,
 ingested_at INTEGER NOT NULL, source_count INTEGER NOT NULL, invalid_count INTEGER NOT NULL,
 rows_json TEXT NOT NULL, PRIMARY KEY(operator_id,source_ts)
);
CREATE INDEX IF NOT EXISTS external_top_movers_time ON external_top_movers_snapshots(source_ts);
