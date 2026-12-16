CREATE TABLE IF NOT EXISTS direct_collection_control_v1(source TEXT PRIMARY KEY,requested INTEGER NOT NULL CHECK(requested IN(0,1)),collector_enabled INTEGER NOT NULL CHECK(collector_enabled IN(0,1)),mode TEXT NOT NULL,updated_utc TEXT NOT NULL,FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

CREATE TABLE IF NOT EXISTS direct_collection_current_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,market_id TEXT NOT NULL,kickoff_raw TEXT NOT NULL,home TEXT NOT NULL,away TEXT NOT NULL,fingerprint TEXT NOT NULL,payload_json TEXT NOT NULL CHECK(json_valid(payload_json)),received_ms INTEGER NOT NULL,PRIMARY KEY(source,event_id,market_id,kickoff_raw)) STRICT;

CREATE TABLE IF NOT EXISTS direct_collection_changes_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,market_id TEXT NOT NULL,kickoff_raw TEXT NOT NULL,received_ms INTEGER NOT NULL,payload_json TEXT NOT NULL CHECK(json_valid(payload_json)),PRIMARY KEY(source,event_id,market_id,kickoff_raw,received_ms)) STRICT;

CREATE TABLE IF NOT EXISTS direct_collection_cursor_v1(source TEXT PRIMARY KEY,offset INTEGER NOT NULL DEFAULT 0) STRICT;

CREATE TRIGGER IF NOT EXISTS direct_collection_first_v1 AFTER INSERT ON direct_collection_current_v1 BEGIN INSERT OR IGNORE INTO direct_collection_changes_v1 VALUES(NEW.source,NEW.event_id,NEW.market_id,NEW.kickoff_raw,NEW.received_ms,NEW.payload_json); END;

CREATE TRIGGER IF NOT EXISTS direct_collection_change_v1 AFTER UPDATE ON direct_collection_current_v1 WHEN OLD.fingerprint<>NEW.fingerprint BEGIN INSERT OR IGNORE INTO direct_collection_changes_v1 VALUES(NEW.source,NEW.event_id,NEW.market_id,NEW.kickoff_raw,NEW.received_ms,NEW.payload_json); END;

INSERT OR IGNORE INTO direct_collection_control_v1 VALUES('NESINE',1,1,'REST_CATALOG_STAGING',strftime('%Y-%m-%dT%H:%M:%fZ','now')),('ELITBET',1,1,'REST_ROTATING_DETAILS_STAGING',strftime('%Y-%m-%dT%H:%M:%fZ','now')),('CALIENTE',1,0,'PREMATCH_TRANSPORT_MAPPING_REQUIRED',strftime('%Y-%m-%dT%H:%M:%fZ','now'));