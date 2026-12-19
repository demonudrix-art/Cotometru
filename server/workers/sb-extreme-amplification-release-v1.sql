-- Release gate: apply to the respective D1 databases, default OFF.
-- SUPERBET database:
CREATE TABLE IF NOT EXISTS sb_amplification_control_v1(id INTEGER PRIMARY KEY CHECK(id=1),enabled INTEGER NOT NULL CHECK(enabled IN(0,1)),activated_utc TEXT NOT NULL);
INSERT OR IGNORE INTO sb_amplification_control_v1 VALUES(1,0,strftime('%Y-%m-%dT%H:%M:%fZ','now'));
CREATE VIEW IF NOT EXISTS sb_extreme_kind_v1 AS SELECT o.*,CASE WHEN (side='HOME' AND opening_1<opening_2) OR(side='AWAY' AND opening_2<opening_1) THEN 'AMPLIFICATION' ELSE 'INVERSION' END signal_kind FROM sb_cutremur_extreme_v2 o;
CREATE TRIGGER IF NOT EXISTS sb_amplification_capture_v1 AFTER INSERT ON quote_snapshots
WHEN NEW.reason<>'ORIGIN_SHIELD_OBSERVED' AND NEW.p1>1 AND NEW.px>1 AND NEW.p2>1 AND NEW.p1<>NEW.p2 AND NEW.captured_utc<NEW.kickoff_utc AND (julianday(NEW.kickoff_utc)-julianday(NEW.captured_utc))*24<10
AND julianday(NEW.captured_utc) BETWEEN julianday('now','-15 minutes') AND julianday('now','+5 seconds')
AND EXISTS(SELECT 1 FROM sb_amplification_control_v1 WHERE id=1 AND enabled=1 AND NEW.captured_utc>=activated_utc)
AND EXISTS(SELECT 1 FROM sb_cutremur_config_v1 WHERE id=1 AND enabled=1 AND mode='EXTREME_RESEARCH_V2')
AND EXISTS(SELECT 1 FROM event_catalog WHERE event_id=NEW.event_id AND sport_id=5 AND julianday(kickoff_utc)=julianday(NEW.kickoff_utc))
AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 WHERE event_id=NEW.event_id AND status='QUARANTINED')
AND NOT EXISTS(SELECT 1 FROM sb_seismic_blackout_episodes_v1 WHERE event_id=NEW.event_id AND reopened_utc IS NULL)
AND NOT EXISTS(SELECT 1 FROM sb_cutremur_extreme_v2 WHERE event_id=NEW.event_id)
BEGIN
 INSERT OR IGNORE INTO sb_cutremur_extreme_v2(event_id,fixture,kickoff_utc,baseline_utc,detected_utc,side,opening_1,opening_x,opening_2,p1,px,p2,lead_min)
 SELECT NEW.event_id,NEW.fixture,NEW.kickoff_utc,b.captured_utc,NEW.captured_utc,CASE WHEN b.p1<b.p2 THEN 'HOME' ELSE 'AWAY' END,b.p1,b.px,b.p2,NEW.p1,NEW.px,NEW.p2,(julianday(NEW.kickoff_utc)-julianday(NEW.captured_utc))*1440
 FROM (SELECT p1,px,p2,captured_utc FROM quote_snapshots WHERE event_id=NEW.event_id AND julianday(kickoff_utc)=julianday(NEW.kickoff_utc) AND captured_utc<=NEW.captured_utc AND min(p1,px,p2)>1 ORDER BY captured_utc,id LIMIT 1) b
 WHERE ((b.p1<b.p2 AND NEW.p1<=b.p1*.5 AND NEW.p2>=b.p2*2) OR (b.p2<b.p1 AND NEW.p2<=b.p2*.5 AND NEW.p1>=b.p1*2))
 AND NOT EXISTS(SELECT 1 FROM quote_snapshots z WHERE z.event_id=NEW.event_id AND julianday(z.kickoff_utc)=julianday(NEW.kickoff_utc) AND z.captured_utc>=b.captured_utc AND z.id<>NEW.id AND z.captured_utc<=NEW.captured_utc AND min(z.p1,z.px,z.p2)>1 AND ((b.p1<b.p2 AND (z.p1>z.p2 OR(z.p1<=b.p1*.5 AND z.p2>=b.p2*2))) OR (b.p2<b.p1 AND (z.p2>z.p1 OR(z.p2<=b.p2*.5 AND z.p1>=b.p1*2)))));
END;
-- DIRECT database:
CREATE TABLE IF NOT EXISTS direct_amplification_control_v1(id INTEGER PRIMARY KEY CHECK(id=1),enabled INTEGER NOT NULL CHECK(enabled IN(0,1)),activated_ms INTEGER NOT NULL);
INSERT OR IGNORE INTO direct_amplification_control_v1 VALUES(1,0,unixepoch()*1000);
CREATE VIEW IF NOT EXISTS direct_extreme_kind_v1 AS SELECT h.*,CASE WHEN json_extract(payload_json,'$.signal_kind')='AMPLIFICATION' THEN 'AMPLIFICATION' ELSE 'INVERSION' END signal_kind FROM direct_all_native_official_hits_v8 h;
