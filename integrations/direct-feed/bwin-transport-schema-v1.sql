CREATE TABLE IF NOT EXISTS direct_transport_state_v1(source TEXT NOT NULL,transport TEXT NOT NULL CHECK(transport IN('REST','WEBSOCKET')),status TEXT NOT NULL,checked_utc TEXT NOT NULL,config_tag TEXT,detail_json TEXT NOT NULL CHECK(json_valid(detail_json)),PRIMARY KEY(source,transport),FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

INSERT OR IGNORE INTO direct_transport_state_v1 VALUES('BWIN','REST','PROVIDER_CONFIG_REQUIRED',strftime('%Y-%m-%dT%H:%M:%fZ','now'),NULL,'{"previous_http_status":403,"scope":"REST_ONLY"}');

INSERT OR IGNORE INTO direct_transport_state_v1 VALUES('BWIN','WEBSOCKET','PROVIDER_CONFIG_REQUIRED',strftime('%Y-%m-%dT%H:%M:%fZ','now'),NULL,'{"scope":"WEBSOCKET_ONLY","browser_protocol_observed":true}');