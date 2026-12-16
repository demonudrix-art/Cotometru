CREATE TABLE IF NOT EXISTS betano_tipbot_observations_v5(event_id TEXT NOT NULL,kickoff_utc TEXT NOT NULL,bucket INTEGER NOT NULL,received_utc TEXT NOT NULL,source_utc TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,PRIMARY KEY(event_id,kickoff_utc,bucket));

DROP TRIGGER IF EXISTS betano_tipbot_observe_insert_v5;

DROP TRIGGER IF EXISTS betano_tipbot_observe_update_v5;

CREATE TRIGGER IF NOT EXISTS betano_tipbot_observe_insert_v5 AFTER INSERT ON betano_tipbot_shadow_state_v2 WHEN NEW.p1>1 AND NEW.px>1 AND NEW.p2>1 AND julianday(NEW.last_seen_utc)<julianday(NEW.kickoff_utc) BEGIN INSERT INTO betano_tipbot_observations_v5 VALUES(NEW.event_id,NEW.kickoff_utc,CAST(strftime('%s',NEW.last_seen_utc) AS INTEGER)/60,NEW.last_seen_utc,NEW.source_utc,NEW.p1,NEW.px,NEW.p2) ON CONFLICT(event_id,kickoff_utc,bucket) DO NOTHING; END;

CREATE TRIGGER IF NOT EXISTS betano_tipbot_observe_update_v5 AFTER UPDATE OF last_seen_utc ON betano_tipbot_shadow_state_v2 WHEN NEW.observations>OLD.observations AND NEW.last_seen_utc>OLD.last_seen_utc AND NEW.source_utc>=OLD.source_utc AND NEW.home=OLD.home AND NEW.away=OLD.away AND NEW.league=OLD.league AND NEW.p1>1 AND NEW.px>1 AND NEW.p2>1 AND julianday(NEW.last_seen_utc)<julianday(NEW.kickoff_utc) BEGIN INSERT INTO betano_tipbot_observations_v5 VALUES(NEW.event_id,NEW.kickoff_utc,CAST(strftime('%s',NEW.last_seen_utc) AS INTEGER)/60,NEW.last_seen_utc,NEW.source_utc,NEW.p1,NEW.px,NEW.p2) ON CONFLICT(event_id,kickoff_utc,bucket) DO NOTHING; END;
