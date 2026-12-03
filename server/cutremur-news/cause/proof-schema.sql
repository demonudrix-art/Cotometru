CREATE TABLE IF NOT EXISTS sb_cutremur_cause_proof_v1(
 event_id INTEGER PRIMARY KEY,
 kickoff_utc TEXT NOT NULL, detected_utc TEXT NOT NULL, verified_utc TEXT NOT NULL,
 published_utc TEXT NOT NULL, proof_kind TEXT NOT NULL CHECK(proof_kind='OPERATOR_EXPLICIT'),
 source_url TEXT NOT NULL, summary_ro TEXT NOT NULL CHECK(length(summary_ro) BETWEEN 20 AND 420),
 revoked_utc TEXT,
 CHECK(detected_utc<=published_utc AND published_utc<=verified_utc AND verified_utc<kickoff_utc)
) STRICT;
CREATE INDEX IF NOT EXISTS sb_cutremur_cause_proof_ready_v1 ON sb_cutremur_cause_proof_v1(verified_utc) WHERE revoked_utc IS NULL;
CREATE TABLE IF NOT EXISTS sb_cutremur_cause_delivery_v1(
 event_id INTEGER NOT NULL, device_id TEXT NOT NULL, claimed_utc TEXT NOT NULL,
 status TEXT NOT NULL CHECK(status IN ('CLAIMED','ACCEPTED','NOT_CONFIRMED')),
 completed_utc TEXT,
 PRIMARY KEY(event_id,device_id)
) STRICT;