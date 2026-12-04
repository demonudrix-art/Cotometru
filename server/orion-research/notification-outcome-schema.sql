-- Apply only to the production ORION notification ledger. Additive; old claims remain unchanged.
CREATE TABLE IF NOT EXISTS orion_notification_outcomes_v1(
 device_id TEXT NOT NULL, ticket_id TEXT NOT NULL, observed_at TEXT NOT NULL,
 code TEXT NOT NULL CHECK(code IN ('ACCEPTED','POLICY_CHANGED','STALE_OR_QUIET','TRANSPORT_UNCLASSIFIED','FCM_LOCAL_GUARD',
  'FCM_TIMEOUT','FCM_NETWORK','FCM_HTTP','FCM_UNREGISTERED','FCM_SENDER_ID_MISMATCH','FCM_INVALID_ARGUMENT',
  'FCM_THIRD_PARTY_AUTH_ERROR','FCM_UNAVAILABLE','FCM_QUOTA_EXCEEDED','FCM_INTERNAL','FCM_PAYLOAD_REJECTED','FCM_TOKEN_REJECTED','OAUTH_CONFIG','OAUTH_HTTP','OAUTH_FAILED')),
 http_status INTEGER CHECK(http_status IS NULL OR http_status BETWEEN 100 AND 599),
 PRIMARY KEY(device_id,ticket_id)
) STRICT;
CREATE INDEX IF NOT EXISTS orion_notification_outcome_recent_v1 ON orion_notification_outcomes_v1(observed_at DESC);
