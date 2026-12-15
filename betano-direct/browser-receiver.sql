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

-- Coalesce identical normalized snapshots, but retain each observed receipt.
CREATE TABLE IF NOT EXISTS betano_browser_snapshots_v2 (
 fingerprint TEXT PRIMARY KEY, canonical_capture_id TEXT NOT NULL REFERENCES betano_browser_receipts_v1(capture_id),
 day_ms INTEGER NOT NULL, created_ms INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS betano_browser_snapshot_links_v2 (
 capture_id TEXT PRIMARY KEY REFERENCES betano_browser_receipts_v1(capture_id),
 fingerprint TEXT NOT NULL REFERENCES betano_browser_snapshots_v2(fingerprint)
);
CREATE INDEX IF NOT EXISTS betano_browser_receipts_day_time_v2 ON betano_browser_receipts_v1(day_ms,received_ms);
CREATE VIEW IF NOT EXISTS betano_browser_audit_v2 AS
SELECT r.*,l.fingerprint,
 COALESCE(s.canonical_capture_id,r.capture_id) canonical_capture_id,
 (SELECT COUNT(*) FROM betano_browser_rows_v1 e WHERE e.capture_id=COALESCE(s.canonical_capture_id,r.capture_id)) staged_count
FROM betano_browser_receipts_v1 r
LEFT JOIN betano_browser_snapshot_links_v2 l USING(capture_id)
LEFT JOIN betano_browser_snapshots_v2 s USING(fingerprint);
