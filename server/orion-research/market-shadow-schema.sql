CREATE TABLE IF NOT EXISTS orion_market_shadow_control_v1 (
 id INTEGER PRIMARY KEY CHECK(id=1), starts_utc TEXT, capture_ends_utc TEXT, end_grace_utc TEXT
) STRICT;
INSERT OR IGNORE INTO orion_market_shadow_control_v1 VALUES(1,NULL,NULL,NULL);
CREATE TABLE IF NOT EXISTS orion_market_shadow_v1 (
 event_id INTEGER PRIMARY KEY, kickoff_utc TEXT NOT NULL, recorded_utc TEXT NOT NULL,
 decision_utc TEXT NOT NULL, earlier_utc TEXT, market_utc TEXT,
 state TEXT NOT NULL CHECK(state IN ('ELIGIBLE','PAIR_MISSING','OFFER_MISMATCH')),
 market_json TEXT, continuation_json TEXT, reversal_json TEXT,
 CHECK(decision_utc<=recorded_utc AND recorded_utc<kickoff_utc),
 CHECK((state='ELIGIBLE' AND earlier_utc IS NOT NULL AND market_utc IS NOT NULL AND market_json IS NOT NULL AND continuation_json IS NOT NULL AND reversal_json IS NOT NULL) OR
       (state<>'ELIGIBLE' AND market_json IS NULL AND continuation_json IS NULL AND reversal_json IS NULL))
) STRICT;
CREATE INDEX IF NOT EXISTS orion_market_shadow_recorded_v1 ON orion_market_shadow_v1 (recorded_utc);
CREATE INDEX IF NOT EXISTS orion_market_shadow_eligible_v1 ON orion_market_shadow_v1 (kickoff_utc) WHERE state='ELIGIBLE';
CREATE TABLE IF NOT EXISTS orion_market_shadow_outcome_v1(
 event_id INTEGER PRIMARY KEY REFERENCES orion_market_shadow_v1(event_id), winner TEXT NOT NULL CHECK(winner IN ('1','X','2')),
 verified_utc TEXT NOT NULL, market_brier REAL NOT NULL, continuation_brier REAL NOT NULL, reversal_brier REAL NOT NULL,
 market_logloss REAL NOT NULL, continuation_logloss REAL NOT NULL, reversal_logloss REAL NOT NULL
) STRICT;
CREATE TABLE IF NOT EXISTS orion_market_shadow_totals_v1(
 id INTEGER PRIMARY KEY CHECK(id=1), observed INTEGER NOT NULL, eligible INTEGER NOT NULL, missing INTEGER NOT NULL,
 offer_mismatch INTEGER NOT NULL, final INTEGER NOT NULL, market REAL NOT NULL, continuation REAL NOT NULL, reversal REAL NOT NULL
) STRICT;
INSERT OR IGNORE INTO orion_market_shadow_totals_v1 VALUES(1,0,0,0,0,0,0,0,0);
CREATE TRIGGER IF NOT EXISTS orion_market_shadow_capture_v1 AFTER INSERT ON orion_market_shadow_v1 BEGIN
 UPDATE orion_market_shadow_totals_v1 SET observed=observed+1, eligible=eligible+(NEW.state='ELIGIBLE'),
 missing=missing+(NEW.state='PAIR_MISSING'),offer_mismatch=offer_mismatch+(NEW.state='OFFER_MISMATCH') WHERE id=1;
END;
CREATE TRIGGER IF NOT EXISTS orion_market_shadow_score_v1 AFTER INSERT ON orion_market_shadow_outcome_v1 BEGIN
 UPDATE orion_market_shadow_totals_v1 SET final=final+1,market=market+NEW.market_brier,
 continuation=continuation+NEW.continuation_brier,reversal=reversal+NEW.reversal_brier WHERE id=1;
END;