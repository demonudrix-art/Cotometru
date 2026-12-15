-- Isolated shadow storage, not applied to production.
CREATE TABLE IF NOT EXISTS betano_ro_fixtures (
 bookmaker_id TEXT NOT NULL, event_id TEXT NOT NULL, home_id TEXT NOT NULL, away_id TEXT NOT NULL,
 home TEXT NOT NULL, away TEXT NOT NULL, kickoff_ms INTEGER NOT NULL,
 PRIMARY KEY(bookmaker_id,event_id), CHECK(home_id<>away_id)
);
CREATE TABLE IF NOT EXISTS betano_ro_snapshots (
 bookmaker_id TEXT NOT NULL, event_id TEXT NOT NULL, source_ms INTEGER NOT NULL, received_ms INTEGER NOT NULL,
 status TEXT NOT NULL CHECK(status IN ('active','suspended')), o1 REAL, ox REAL, o2 REAL,
 PRIMARY KEY(bookmaker_id,event_id,source_ms),
 FOREIGN KEY(bookmaker_id,event_id) REFERENCES betano_ro_fixtures(bookmaker_id,event_id),
 CHECK((status='active' AND o1 IS NOT NULL AND ox IS NOT NULL AND o2 IS NOT NULL AND o1>1 AND ox>1 AND o2>1)
 OR (status='suspended' AND o1 IS NULL AND ox IS NULL AND o2 IS NULL))
);
CREATE INDEX IF NOT EXISTS betano_ro_snapshots_received ON betano_ro_snapshots(received_ms);
CREATE TABLE IF NOT EXISTS betano_ro_shadow_candidates (
 bookmaker_id TEXT NOT NULL,event_id TEXT NOT NULL, detected_ms INTEGER NOT NULL,
 side TEXT NOT NULL CHECK(side IN ('home','away')), drop_ratio REAL NOT NULL, rise_ratio REAL NOT NULL,
 baseline_ms INTEGER NOT NULL, lead_ms INTEGER NOT NULL,
 PRIMARY KEY(bookmaker_id,event_id),
 FOREIGN KEY(bookmaker_id,event_id) REFERENCES betano_ro_fixtures(bookmaker_id,event_id)
);
-- Top 3 production ranking is intentionally not guessed.
