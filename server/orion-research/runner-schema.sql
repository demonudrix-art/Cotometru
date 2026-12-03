CREATE INDEX IF NOT EXISTS orion_predictions_registration_v1 ON orion_predictions_v1(registered_utc);
CREATE TABLE IF NOT EXISTS orion_runner_state_v1(id INTEGER PRIMARY KEY CHECK(id=1),checked_utc TEXT NOT NULL,status TEXT NOT NULL,summary_json TEXT NOT NULL CHECK(json_valid(summary_json))) STRICT;
