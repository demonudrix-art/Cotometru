CREATE TABLE IF NOT EXISTS direct_access_guard_v1(source TEXT PRIMARY KEY,status TEXT NOT NULL CHECK(status IN('OPEN','ACCESS_BLOCKED','BACKOFF')),blocked_utc TEXT,reason TEXT,next_attempt_ms INTEGER,FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

CREATE TABLE IF NOT EXISTS direct_collection_observation_v1(source TEXT PRIMARY KEY,received_ms INTEGER NOT NULL,scope TEXT NOT NULL,observed_count INTEGER NOT NULL,observed_keys_json TEXT NOT NULL CHECK(json_valid(observed_keys_json)),FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

CREATE TABLE IF NOT EXISTS direct_collection_run_log_v1(source TEXT NOT NULL,bucket INTEGER NOT NULL,checked_utc TEXT NOT NULL,status TEXT NOT NULL,detail_json TEXT NOT NULL CHECK(json_valid(detail_json)),PRIMARY KEY(source,bucket),FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

INSERT OR IGNORE INTO direct_access_guard_v1(source,status) SELECT source,'OPEN' FROM direct_sources_v1;

UPDATE direct_access_guard_v1 SET status='ACCESS_BLOCKED',blocked_utc=strftime('%Y-%m-%dT%H:%M:%fZ','now'),reason='HTTP_403; provider server-side access required',next_attempt_ms=NULL WHERE source='BWIN' AND EXISTS(SELECT 1 FROM direct_diagnostic_runs_v1 WHERE source='BWIN' AND json_extract(detail_json,'$.error')='HTTP_403');