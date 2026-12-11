CREATE TABLE IF NOT EXISTS external_notification_config (
 id INTEGER PRIMARY KEY CHECK(id=1), enabled INTEGER NOT NULL DEFAULT 0, activated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS external_notification_delivery (
 match_id TEXT NOT NULL, device_id TEXT NOT NULL, operator_id INTEGER NOT NULL,
 first_hit INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
 status TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, error TEXT,
 PRIMARY KEY(match_id,device_id)
);
CREATE INDEX IF NOT EXISTS external_notification_status ON external_notification_delivery(status,updated_at);
