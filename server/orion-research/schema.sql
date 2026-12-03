-- Apply only to the isolated ORION D1 database. No production table is touched.
CREATE TABLE IF NOT EXISTS orion_predictions_v1 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  source TEXT NOT NULL DEFAULT 'ORION_AI' CHECK (source = 'ORION_AI'),
  event_id INTEGER NOT NULL CHECK (event_id > 0),
  model_version TEXT NOT NULL CHECK (length(model_version) BETWEEN 1 AND 100),
  fixture TEXT NOT NULL CHECK (length(fixture) BETWEEN 1 AND 240),
  kickoff_utc TEXT NOT NULL CHECK (strftime('%Y-%m-%dT%H:%M:%fZ',kickoff_utc) IS kickoff_utc),
  cutoff_utc TEXT NOT NULL CHECK (strftime('%Y-%m-%dT%H:%M:%fZ',cutoff_utc) IS cutoff_utc),
  registered_utc TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
    CHECK (strftime('%Y-%m-%dT%H:%M:%fZ',registered_utc) IS registered_utc),
  phase TEXT NOT NULL DEFAULT 'PREMATCH' CHECK (phase IN ('PREMATCH','LIVE')),
  choice TEXT NOT NULL CHECK (choice IN ('1','X','2')),
  odds_bp INTEGER NOT NULL CHECK (odds_bp BETWEEN 10001 AND 100000000),
  evidence_json TEXT NOT NULL CHECK (json_valid(evidence_json) AND json_type(evidence_json) = 'object'),
  rationale TEXT NOT NULL CHECK (length(rationale) BETWEEN 1 AND 1000),
  UNIQUE(event_id,model_version),
  CHECK (cutoff_utc <= registered_utc AND ((phase='PREMATCH' AND registered_utc < kickoff_utc)
    OR (phase='LIVE' AND kickoff_utc <= cutoff_utc AND julianday(registered_utc)-julianday(cutoff_utc) <= 90.01/86400)))
) STRICT;

CREATE TABLE IF NOT EXISTS orion_settlements_v1 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  prediction_id INTEGER NOT NULL REFERENCES orion_predictions_v1(id),
  outcome TEXT NOT NULL CHECK (outcome IN ('1','X','2','VOID')),
  settled_utc TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
    CHECK (strftime('%Y-%m-%dT%H:%M:%fZ',settled_utc) IS settled_utc),
  evidence_ref TEXT NOT NULL CHECK (length(evidence_ref) BETWEEN 1 AND 500)
) STRICT;
CREATE INDEX IF NOT EXISTS orion_settlement_lookup_v1
  ON orion_settlements_v1(prediction_id,id DESC);

-- Read model. Rebuild from the append-only tables if needed, not from Android.
CREATE TABLE IF NOT EXISTS orion_projection_v1 (
  prediction_id INTEGER PRIMARY KEY REFERENCES orion_predictions_v1(id),
  status TEXT NOT NULL CHECK (status IN ('PENDING','WIN','LOSS','VOID')),
  settled_utc TEXT
) STRICT;
CREATE INDEX IF NOT EXISTS orion_projection_pending_v1
  ON orion_projection_v1(prediction_id DESC) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS orion_projection_history_v1
  ON orion_projection_v1(prediction_id DESC) WHERE status <> 'PENDING';

CREATE TABLE IF NOT EXISTS orion_summary_v1 (
  singleton INTEGER PRIMARY KEY CHECK (singleton=1),
  win INTEGER NOT NULL DEFAULT 0 CHECK (win>=0),
  loss INTEGER NOT NULL DEFAULT 0 CHECK (loss>=0),
  void INTEGER NOT NULL DEFAULT 0 CHECK (void>=0),
  pending INTEGER NOT NULL DEFAULT 0 CHECK (pending>=0),
  profit_bp INTEGER NOT NULL DEFAULT 0,
  updated_at TEXT NOT NULL
) STRICT;
INSERT OR IGNORE INTO orion_summary_v1(singleton,updated_at)
  VALUES(1,strftime('%Y-%m-%dT%H:%M:%fZ','now'));

CREATE TRIGGER IF NOT EXISTS orion_prediction_clock_v1 BEFORE INSERT ON orion_predictions_v1
  WHEN NEW.registered_utc <> strftime('%Y-%m-%dT%H:%M:%fZ','now')
  BEGIN SELECT RAISE(ABORT,'registration timestamp is assigned by database'); END;
CREATE TRIGGER IF NOT EXISTS orion_prediction_lock_v1 BEFORE UPDATE ON orion_predictions_v1
  BEGIN SELECT RAISE(ABORT,'predictions are immutable'); END;
CREATE TRIGGER IF NOT EXISTS orion_prediction_delete_v1 BEFORE DELETE ON orion_predictions_v1
  BEGIN SELECT RAISE(ABORT,'predictions are immutable'); END;
CREATE TRIGGER IF NOT EXISTS orion_prediction_project_v1 AFTER INSERT ON orion_predictions_v1
  BEGIN
    INSERT INTO orion_projection_v1 VALUES(NEW.id,'PENDING',NULL);
    UPDATE orion_summary_v1 SET pending=pending+1,updated_at=NEW.registered_utc WHERE singleton=1;
  END;

CREATE TRIGGER IF NOT EXISTS orion_settlement_clock_v1 BEFORE INSERT ON orion_settlements_v1
  WHEN NEW.settled_utc <> strftime('%Y-%m-%dT%H:%M:%fZ','now')
    OR NOT EXISTS (SELECT 1 FROM orion_predictions_v1 WHERE id=NEW.prediction_id AND kickoff_utc<=NEW.settled_utc)
  BEGIN SELECT RAISE(ABORT,'settlement requires a registered prediction and cannot precede kickoff'); END;
CREATE TRIGGER IF NOT EXISTS orion_settlement_lock_v1 BEFORE UPDATE ON orion_settlements_v1
  BEGIN SELECT RAISE(ABORT,'settlements are immutable'); END;
CREATE TRIGGER IF NOT EXISTS orion_settlement_delete_v1 BEFORE DELETE ON orion_settlements_v1
  BEGIN SELECT RAISE(ABORT,'settlements are immutable'); END;
CREATE TRIGGER IF NOT EXISTS orion_settlement_project_v1 AFTER INSERT ON orion_settlements_v1
  BEGIN
    UPDATE orion_summary_v1 SET
      pending=pending-(SELECT status='PENDING' FROM orion_projection_v1 WHERE prediction_id=NEW.prediction_id),
      win=win-(SELECT status='WIN' FROM orion_projection_v1 WHERE prediction_id=NEW.prediction_id)
        +(SELECT NEW.outcome=choice FROM orion_predictions_v1 WHERE id=NEW.prediction_id),
      loss=loss-(SELECT status='LOSS' FROM orion_projection_v1 WHERE prediction_id=NEW.prediction_id)
        +(SELECT NEW.outcome<>choice AND NEW.outcome<>'VOID' FROM orion_predictions_v1 WHERE id=NEW.prediction_id),
      void=void-(SELECT status='VOID' FROM orion_projection_v1 WHERE prediction_id=NEW.prediction_id)+(NEW.outcome='VOID'),
      profit_bp=profit_bp
        -(SELECT CASE x.status WHEN 'WIN' THEN p.odds_bp-10000 WHEN 'LOSS' THEN -10000 ELSE 0 END
            FROM orion_predictions_v1 p JOIN orion_projection_v1 x ON p.id=x.prediction_id WHERE p.id=NEW.prediction_id)
        +(SELECT CASE WHEN NEW.outcome='VOID' THEN 0 WHEN NEW.outcome=choice THEN odds_bp-10000 ELSE -10000 END
            FROM orion_predictions_v1 WHERE id=NEW.prediction_id),
      updated_at=NEW.settled_utc
    WHERE singleton=1;
    UPDATE orion_projection_v1 SET
      status=CASE WHEN NEW.outcome='VOID' THEN 'VOID'
        WHEN NEW.outcome=(SELECT choice FROM orion_predictions_v1 WHERE id=NEW.prediction_id) THEN 'WIN' ELSE 'LOSS' END,
      settled_utc=NEW.settled_utc
    WHERE prediction_id=NEW.prediction_id;
  END;

-- Do not allow INSERT OR REPLACE to rewrite an existing prediction or settlement.
CREATE TRIGGER IF NOT EXISTS orion_prediction_no_replace_v1 BEFORE INSERT ON orion_predictions_v1
  WHEN EXISTS (SELECT 1 FROM orion_predictions_v1 WHERE id=NEW.id
               OR (event_id=NEW.event_id AND model_version=NEW.model_version))
  BEGIN SELECT RAISE(ABORT,'prediction already registered'); END;
CREATE TRIGGER IF NOT EXISTS orion_settlement_no_replace_v1 BEFORE INSERT ON orion_settlements_v1
  WHEN EXISTS (SELECT 1 FROM orion_settlements_v1 WHERE id=NEW.id)
  BEGIN SELECT RAISE(ABORT,'settlement already registered'); END;
