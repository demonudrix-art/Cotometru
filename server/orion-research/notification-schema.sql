-- Dedicated production ORION ledger only. Do not apply to the SB Radar or staging stores.
CREATE TABLE IF NOT EXISTS orion_notification_config_v1(
 id INTEGER PRIMARY KEY CHECK(id=1), enabled INTEGER NOT NULL CHECK(enabled IN (0,1)),
 activated_at TEXT,
 CHECK((enabled=0 AND activated_at IS NULL) OR (enabled=1 AND activated_at IS NOT NULL))
) STRICT;
INSERT OR IGNORE INTO orion_notification_config_v1 VALUES(1,0,NULL);
CREATE TABLE IF NOT EXISTS orion_notification_prefs_v1(
 device_id TEXT PRIMARY KEY, enabled INTEGER NOT NULL CHECK(enabled IN (0,1)),
 enabled_at TEXT, updated_at TEXT NOT NULL,
 CHECK((enabled=0 AND enabled_at IS NULL) OR (enabled=1 AND enabled_at IS NOT NULL))
) STRICT;
CREATE INDEX IF NOT EXISTS orion_notify_optin_v1 ON orion_notification_prefs_v1(updated_at DESC) WHERE enabled=1;
CREATE TABLE IF NOT EXISTS orion_notification_claims_v1(
 device_id TEXT NOT NULL,ticket_id TEXT NOT NULL,claimed_at TEXT NOT NULL,
 status TEXT NOT NULL CHECK(status IN ('CLAIMED','ACCEPTED','NOT_CONFIRMED')),
 finalized_at TEXT,
 PRIMARY KEY(device_id,ticket_id)
) STRICT;
CREATE INDEX IF NOT EXISTS orion_notify_rate_v1 ON orion_notification_claims_v1(device_id,claimed_at DESC);
