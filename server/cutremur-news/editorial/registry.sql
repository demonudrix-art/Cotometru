CREATE TABLE IF NOT EXISTS sb_news_investigations_v1(
 event_id INTEGER PRIMARY KEY,
 kickoff_utc TEXT NOT NULL, detected_utc TEXT NOT NULL, checked_utc TEXT NOT NULL,
 next_due_utc TEXT,
 state TEXT NOT NULL CHECK(state IN ('XI_PENDING','XI_PARTIAL','XI_COMPARED','KICKOFF_NO_XI')),
 attempts INTEGER NOT NULL DEFAULT 1 CHECK(attempts>=1),
 summary_json TEXT NOT NULL CHECK(json_valid(summary_json) AND json_type(summary_json)='object' AND length(summary_json)<=6000),
 evidence_keys_json TEXT NOT NULL DEFAULT '[]' CHECK(json_valid(evidence_keys_json) AND json_type(evidence_keys_json)='array' AND length(evidence_keys_json)<=3500),
 CHECK(next_due_utc IS NULL OR next_due_utc<=kickoff_utc)
) STRICT;
CREATE INDEX IF NOT EXISTS sb_news_investigations_due_v1 ON sb_news_investigations_v1(next_due_utc,event_id) WHERE next_due_utc IS NOT NULL;