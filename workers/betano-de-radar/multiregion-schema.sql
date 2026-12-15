CREATE TABLE IF NOT EXISTS betano_observations (
event_id TEXT NOT NULL, operator_key TEXT NOT NULL, operator_label TEXT NOT NULL, region TEXT NOT NULL,
observed_utc TEXT NOT NULL, source_utc TEXT, event_url TEXT NOT NULL, fixture TEXT NOT NULL,
o1 REAL NOT NULL CHECK(o1>1), ox REAL NOT NULL CHECK(ox>1), o2 REAL NOT NULL CHECK(o2>1),
PRIMARY KEY(event_id,operator_key,observed_utc)
);
CREATE INDEX IF NOT EXISTS betano_obs_latest ON betano_observations(operator_key,event_id,observed_utc DESC);
CREATE TABLE IF NOT EXISTS betano_probe_runs (
run_id TEXT PRIMARY KEY, checked_utc TEXT NOT NULL, events_checked INTEGER NOT NULL,
observations INTEGER NOT NULL, status TEXT NOT NULL
);