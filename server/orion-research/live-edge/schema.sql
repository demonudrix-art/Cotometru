CREATE TABLE IF NOT EXISTS orion_live_edge_state_v1(
 id INTEGER PRIMARY KEY CHECK(id=1), window_id INTEGER NOT NULL, observed_utc TEXT NOT NULL,
 status TEXT NOT NULL, received INTEGER NOT NULL, evaluated INTEGER NOT NULL, registered INTEGER NOT NULL,
 max_capture_age_ms INTEGER NOT NULL
) STRICT;