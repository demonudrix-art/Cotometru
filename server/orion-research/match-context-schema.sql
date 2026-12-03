CREATE TABLE IF NOT EXISTS orion_match_context_v1(
 event_id INTEGER PRIMARY KEY,
 kickoff_utc TEXT NOT NULL,
 checked_utc TEXT NOT NULL,
 dossier_json TEXT NOT NULL CHECK(json_valid(dossier_json) AND json_type(dossier_json)='object' AND length(dossier_json)<=6000)
) STRICT;