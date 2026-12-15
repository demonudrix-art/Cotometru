CREATE TABLE IF NOT EXISTS betano_browser_receipts_v1 (
 capture_id TEXT PRIMARY KEY, sha256 TEXT NOT NULL, collector_id TEXT NOT NULL,
 day_ms INTEGER NOT NULL, received_ms INTEGER NOT NULL, accepted_ms INTEGER NOT NULL,
 source_date_ms INTEGER NOT NULL, cache_age_sec INTEGER NOT NULL,
 event_count INTEGER NOT NULL, valid_count INTEGER NOT NULL,
 mode TEXT NOT NULL CHECK(mode='SHADOW_BROWSER_CAPTURE')
);
CREATE TABLE IF NOT EXISTS betano_browser_rows_v1 (
 capture_id TEXT NOT NULL REFERENCES betano_browser_receipts_v1(capture_id),
 event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,state TEXT NOT NULL,
 normalized_json TEXT NOT NULL CHECK(json_valid(normalized_json)),
 PRIMARY KEY(capture_id,event_id,kickoff_ms)
);
CREATE INDEX IF NOT EXISTS betano_browser_receipts_time ON betano_browser_receipts_v1(accepted_ms);
CREATE VIEW IF NOT EXISTS betano_browser_audit_v1 AS
SELECT r.capture_id,r.collector_id,r.day_ms,r.received_ms,r.accepted_ms,r.source_date_ms,r.cache_age_sec,r.event_count,r.valid_count,
 (SELECT COUNT(*) FROM betano_browser_rows_v1 e WHERE e.capture_id=r.capture_id) staged_count,
 r.mode
FROM betano_browser_receipts_v1 r;