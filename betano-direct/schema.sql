CREATE TABLE betano_crosswalk(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,source TEXT NOT NULL,other_event_id TEXT NOT NULL,other_kickoff_ms INTEGER NOT NULL,match_method TEXT NOT NULL,quality TEXT NOT NULL,PRIMARY KEY(event_id,kickoff_ms,source,other_event_id));

CREATE TABLE betano_current(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,changed_ms INTEGER NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,source_date_ms INTEGER,cache_age_sec INTEGER,PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_detections(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,detected_ms INTEGER NOT NULL,side TEXT NOT NULL CHECK(side IN('HOME','AWAY')),market_id TEXT NOT NULL,opening_ms INTEGER NOT NULL,opening_1 REAL NOT NULL,opening_x REAL NOT NULL,opening_2 REAL NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,quality TEXT NOT NULL DEFAULT 'SHADOW_FIRST_OBSERVED',detector_version TEXT NOT NULL DEFAULT 'EXTREME_50_100_INVERSION_V1',PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_fixture(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,home_id TEXT NOT NULL,away_id TEXT NOT NULL,home TEXT NOT NULL,away TEXT NOT NULL,league_id TEXT NOT NULL,league TEXT,region TEXT,br_id TEXT,market_id TEXT NOT NULL,sel_home TEXT NOT NULL,sel_draw TEXT NOT NULL,sel_away TEXT NOT NULL,first_seen_ms INTEGER NOT NULL,last_seen_ms INTEGER NOT NULL,quality TEXT NOT NULL DEFAULT 'FIRST_OBSERVED' CHECK(quality IN('FIRST_OBSERVED','IDENTITY_REVIEW')),PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_guardian_v1(slot_ms INTEGER PRIMARY KEY,checked_ms INTEGER NOT NULL,status TEXT NOT NULL,details TEXT);

CREATE TABLE betano_identity_rejections(id INTEGER PRIMARY KEY AUTOINCREMENT,event_id TEXT,kickoff_ms INTEGER,observed_ms INTEGER NOT NULL,reason TEXT NOT NULL,details TEXT);

CREATE TABLE betano_market_state(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,state TEXT NOT NULL CHECK(state IN('AVAILABLE','SUSPENDED','NO_1X2','IDENTITY_REVIEW','NOT_OBSERVED')),market_id TEXT,reason TEXT,PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL);

CREATE TABLE betano_openings(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,quality TEXT NOT NULL DEFAULT 'FIRST_OBSERVED',PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_outbox(event_key TEXT PRIMARY KEY,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,kind TEXT NOT NULL,payload TEXT NOT NULL,created_ms INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'HELD_SHADOW');

CREATE TABLE betano_quotes(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,run_id TEXT NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL CHECK(p1>1),px REAL NOT NULL CHECK(px>1),p2 REAL NOT NULL CHECK(p2>1),source_date_ms INTEGER,cache_age_sec INTEGER,PRIMARY KEY(event_id,kickoff_ms,observed_ms),FOREIGN KEY(event_id,kickoff_ms) REFERENCES betano_fixture(event_id,kickoff_ms));

CREATE TABLE betano_results(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,home90 INTEGER,away90 INTEGER,status TEXT NOT NULL,source TEXT NOT NULL,verified_ms INTEGER,result_version TEXT NOT NULL,PRIMARY KEY(event_id,kickoff_ms,result_version));

CREATE TABLE betano_runs(run_id TEXT PRIMARY KEY,started_ms INTEGER NOT NULL,completed_ms INTEGER,status TEXT NOT NULL CHECK(status IN('RUNNING','OK','PARTIAL','BLOCKED','ERROR')),pages_ok INTEGER DEFAULT 0,events_seen INTEGER DEFAULT 0,quotes_valid INTEGER DEFAULT 0,quotes_changed INTEGER DEFAULT 0,cache_age_sec INTEGER,error TEXT);

CREATE TABLE betano_top3_archive_runs_v1(slot_ms INTEGER PRIMARY KEY,checked_ms INTEGER NOT NULL,status TEXT NOT NULL,archived_count INTEGER NOT NULL);

CREATE TABLE betano_top3_archive_v1(slot_ms INTEGER NOT NULL,rank INTEGER NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,source TEXT NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(slot_ms,rank));

CREATE TABLE betano_virtual_tickets(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,created_ms INTEGER NOT NULL,stake_bani INTEGER NOT NULL DEFAULT 5000 CHECK(stake_bani=5000),side TEXT NOT NULL,odds REAL NOT NULL,status TEXT NOT NULL DEFAULT 'SHADOW_PENDING' CHECK(status IN('SHADOW_PENDING','WIN','LOSS','VOID','REVIEW')),payout_bani INTEGER,settled_ms INTEGER,result_version TEXT,PRIMARY KEY(event_id,kickoff_ms));

CREATE INDEX betano_fixture_br ON betano_fixture(br_id);

CREATE INDEX betano_fixture_kickoff ON betano_fixture(kickoff_ms);

CREATE INDEX betano_quotes_run ON betano_quotes(run_id);

CREATE INDEX betano_quotes_time ON betano_quotes(observed_ms);

CREATE INDEX betano_state_time ON betano_market_state(observed_ms);

CREATE TRIGGER betano_detection_after_insert AFTER INSERT ON betano_detections BEGIN
  INSERT OR IGNORE INTO betano_virtual_tickets(event_id,kickoff_ms,created_ms,side,odds)
    VALUES(NEW.event_id,NEW.kickoff_ms,NEW.detected_ms,NEW.side,CASE WHEN NEW.side='HOME' THEN NEW.p1 ELSE NEW.p2 END);
  INSERT OR IGNORE INTO betano_outbox(event_key,event_id,kickoff_ms,kind,payload,created_ms)
    VALUES('BETANO_RO_DIRECT:'||NEW.event_id||':'||NEW.kickoff_ms||':EXTREME',NEW.event_id,NEW.kickoff_ms,'EXTREME_SHADOW',json_object('source','BETANO_RO_DIRECT','eventId',NEW.event_id,'kickoffMs',NEW.kickoff_ms,'detectedMs',NEW.detected_ms,'side',NEW.side,'virtualStakeBani',5000),NEW.detected_ms);
END;

CREATE TRIGGER betano_quote_after_insert AFTER INSERT ON betano_quotes BEGIN
  INSERT OR IGNORE INTO betano_openings(event_id,kickoff_ms,observed_ms,market_id,p1,px,p2)
    VALUES(NEW.event_id,NEW.kickoff_ms,NEW.observed_ms,NEW.market_id,NEW.p1,NEW.px,NEW.p2);
  INSERT INTO betano_current(event_id,kickoff_ms,observed_ms,changed_ms,market_id,p1,px,p2,source_date_ms,cache_age_sec)
    VALUES(NEW.event_id,NEW.kickoff_ms,NEW.observed_ms,NEW.observed_ms,NEW.market_id,NEW.p1,NEW.px,NEW.p2,NEW.source_date_ms,NEW.cache_age_sec)
    ON CONFLICT(event_id,kickoff_ms) DO UPDATE SET observed_ms=excluded.observed_ms,changed_ms=excluded.changed_ms,market_id=excluded.market_id,p1=excluded.p1,px=excluded.px,p2=excluded.p2,source_date_ms=excluded.source_date_ms,cache_age_sec=excluded.cache_age_sec WHERE excluded.observed_ms>betano_current.observed_ms;
  INSERT OR IGNORE INTO betano_detections(event_id,kickoff_ms,detected_ms,side,market_id,opening_ms,opening_1,opening_x,opening_2,p1,px,p2)
    SELECT NEW.event_id,NEW.kickoff_ms,NEW.observed_ms,CASE WHEN o.p1>o.p2 THEN 'HOME' ELSE 'AWAY' END,NEW.market_id,o.observed_ms,o.p1,o.px,o.p2,NEW.p1,NEW.px,NEW.p2
    FROM betano_openings o JOIN betano_fixture f USING(event_id,kickoff_ms)
    WHERE o.event_id=NEW.event_id AND o.kickoff_ms=NEW.kickoff_ms AND o.market_id=NEW.market_id AND f.quality='FIRST_OBSERVED'
      AND NEW.observed_ms>o.observed_ms AND NEW.observed_ms<NEW.kickoff_ms
      AND ((o.p1>o.p2 AND NEW.p1<=o.p1*0.5 AND NEW.p2>=o.p2*2 AND NEW.p1<NEW.p2)
        OR (o.p2>o.p1 AND NEW.p2<=o.p2*0.5 AND NEW.p1>=o.p1*2 AND NEW.p2<NEW.p1));
END;

CREATE TRIGGER betano_quote_validate BEFORE INSERT ON betano_quotes BEGIN
  SELECT CASE WHEN NEW.observed_ms>=NEW.kickoff_ms THEN RAISE(ABORT,'NOT_PREMATCH') END;
  SELECT CASE WHEN NOT EXISTS(SELECT 1 FROM betano_fixture f WHERE f.event_id=NEW.event_id AND f.kickoff_ms=NEW.kickoff_ms AND f.market_id=NEW.market_id AND f.quality='FIRST_OBSERVED') THEN RAISE(ABORT,'IDENTITY_REVIEW') END;
  SELECT CASE WHEN EXISTS(SELECT 1 FROM betano_current c WHERE c.event_id=NEW.event_id AND c.kickoff_ms=NEW.kickoff_ms AND c.observed_ms>=NEW.observed_ms) THEN RAISE(ABORT,'STALE_ORDER') END;
END;

CREATE TRIGGER betano_verified_settlement AFTER INSERT ON betano_results
WHEN NEW.status='VERIFIED_REGULATION_90' AND NEW.home90>=0 AND NEW.away90>=0 AND NEW.verified_ms IS NOT NULL AND NEW.source<>'' AND (SELECT value FROM betano_meta WHERE key='settlement_enabled')='1'
BEGIN
  UPDATE betano_virtual_tickets SET
    status=CASE WHEN (side='HOME' AND NEW.home90>NEW.away90) OR (side='AWAY' AND NEW.away90>NEW.home90) THEN 'WIN' ELSE 'LOSS' END,
    payout_bani=CASE WHEN (side='HOME' AND NEW.home90>NEW.away90) OR (side='AWAY' AND NEW.away90>NEW.home90) THEN CAST(ROUND(stake_bani*odds) AS INTEGER) ELSE 0 END,
    settled_ms=NEW.verified_ms,result_version=NEW.result_version
    WHERE event_id=NEW.event_id AND kickoff_ms=NEW.kickoff_ms AND status='SHADOW_PENDING';
  INSERT OR IGNORE INTO betano_outbox(event_key,event_id,kickoff_ms,kind,payload,created_ms)
    SELECT 'BETANO_RO_DIRECT:'||t.event_id||':'||t.kickoff_ms||':SETTLEMENT:'||t.result_version,t.event_id,t.kickoff_ms,'SETTLEMENT_SHADOW',
    json_object('source','BETANO_RO_DIRECT','eventId',t.event_id,'kickoffMs',t.kickoff_ms,'status',t.status,'score90',NEW.home90||':'||NEW.away90,'payoutBani',t.payout_bani,'virtual',1),NEW.verified_ms
    FROM betano_virtual_tickets t WHERE t.event_id=NEW.event_id AND t.kickoff_ms=NEW.kickoff_ms AND t.result_version=NEW.result_version AND t.status IN('WIN','LOSS');
  UPDATE betano_virtual_tickets SET status='REVIEW' WHERE event_id=NEW.event_id AND kickoff_ms=NEW.kickoff_ms AND status IN('WIN','LOSS') AND result_version<>NEW.result_version
    AND EXISTS(SELECT 1 FROM betano_results r WHERE r.event_id=NEW.event_id AND r.kickoff_ms=NEW.kickoff_ms AND r.result_version=betano_virtual_tickets.result_version AND (r.home90<>NEW.home90 OR r.away90<>NEW.away90));
END;

CREATE VIEW betano_feed_health_v1 AS
SELECT CASE WHEN (SELECT value FROM betano_meta WHERE key='collection_enabled')<>'1' THEN 'BLOCKED_OR_DISABLED'
WHEN r.status<>'OK' THEN r.status WHEN r.completed_ms<unixepoch('now')*1000-180000 THEN 'STALE' ELSE 'OK' END status,
r.run_id,r.started_ms,r.completed_ms,r.pages_ok,r.events_seen,r.quotes_valid,r.error
FROM betano_runs r ORDER BY started_ms DESC LIMIT 1;

CREATE VIEW betano_financial_summary AS SELECT
  COUNT(*) total_simulations,COALESCE(SUM(status='SHADOW_PENDING'),0) pending,COALESCE(SUM(status='WIN'),0) wins,COALESCE(SUM(status='LOSS'),0) losses,COALESCE(SUM(status='VOID'),0) voids,COALESCE(SUM(status='REVIEW'),0) review,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN stake_bani ELSE 0 END),0) settled_stake_bani,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN payout_bani ELSE 0 END),0) settled_payout_bani,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN payout_bani-stake_bani ELSE 0 END),0) net_virtual_bani
FROM betano_virtual_tickets;

CREATE VIEW betano_rank_interval_v1 AS
WITH intervals(hours) AS (VALUES(1),(3),(6),(12),(24),(48)),
w AS (SELECT hours,unixepoch('now')*1000-hours*3600000 cut FROM intervals),
a AS MATERIALIZED (SELECT f.event_id,f.kickoff_ms,f.home,f.away,f.league,o.observed_ms baseline,o.p1 o1,o.px ox,o.p2 o2,c.p1 current1,c.px currentx,c.p2 current2,c.observed_ms confirmed_ms,c.changed_ms current_changed_ms,CASE WHEN o.p1>o.p2 THEN 'HOME' ELSE 'AWAY' END side
FROM betano_fixture f JOIN betano_openings o USING(event_id,kickoff_ms) JOIN betano_current c USING(event_id,kickoff_ms) JOIN betano_market_state s USING(event_id,kickoff_ms)
WHERE f.quality='FIRST_OBSERVED' AND o.p1<>o.p2 AND f.kickoff_ms>unixepoch('now')*1000 AND c.observed_ms>=unixepoch('now')*1000-180000 AND s.state='AVAILABLE' AND s.observed_ms>=unixepoch('now')*1000-180000 AND (SELECT status FROM betano_feed_health_v1)='OK'),
points AS (
SELECT w.hours,w.cut,a.*,q.observed_ms ts,q.p1,q.px,q.p2 FROM w CROSS JOIN a JOIN betano_quotes q ON q.event_id=a.event_id AND q.kickoff_ms=a.kickoff_ms AND q.observed_ms>=w.cut AND q.observed_ms<a.kickoff_ms
UNION ALL SELECT w.hours,w.cut,a.*,q.observed_ms,q.p1,q.px,q.p2 FROM w CROSS JOIN a JOIN betano_quotes q ON q.event_id=a.event_id AND q.kickoff_ms=a.kickoff_ms AND q.observed_ms=(SELECT MAX(x.observed_ms) FROM betano_quotes x WHERE x.event_id=a.event_id AND x.kickoff_ms=a.kickoff_ms AND x.observed_ms<w.cut)
UNION ALL SELECT w.hours,w.cut,a.*,a.current_changed_ms,a.current1,a.currentx,a.current2 FROM w CROSS JOIN a),
moves AS (SELECT *,CASE WHEN side='HOME' THEN 100*(1-p1/o1) ELSE 100*(1-p2/o2) END drop_pct,CASE WHEN side='HOME' THEN 100*(p2/o2-1) ELSE 100*(p1/o1-1) END rise_pct FROM points WHERE (side='HOME' AND p1<p2) OR (side='AWAY' AND p2<p1)),
scored AS (SELECT *,MIN(drop_pct/50,rise_pct/100)*100 progress,100*ABS((1.0/p1-1.0/p2)/(1.0/p1+1.0/px+1.0/p2)-(1.0/o1-1.0/o2)/(1.0/o1+1.0/ox+1.0/o2)) inversion_amplitude_pp FROM moves),
peaks AS (SELECT *,ROW_NUMBER() OVER(PARTITION BY hours,event_id,kickoff_ms ORDER BY inversion_amplitude_pp DESC,ts DESC) rn FROM scored),
ranked AS (SELECT *,ROW_NUMBER() OVER(PARTITION BY hours ORDER BY inversion_amplitude_pp DESC,ts DESC,event_id,kickoff_ms) rank FROM peaks WHERE rn=1)
SELECT hours,rank,event_id,kickoff_ms,home,away,league,side,baseline,ts captured_ms,confirmed_ms,o1,ox,o2,p1,px,p2,current1,currentx,current2,drop_pct,rise_pct,progress,inversion_amplitude_pp,inversion_amplitude_pp/2.0 inversion_index_pct,'FIRST_OBSERVED' origin_quality,'BETANO_RO_DIRECT' source FROM ranked WHERE rank<=3;

CREATE VIEW betano_rank_live_v1 AS SELECT * FROM betano_rank_interval_v1 WHERE hours=6 ORDER BY rank;

CREATE VIEW betano_release_readiness_v1 AS
WITH latest AS (SELECT * FROM betano_runs ORDER BY started_ms DESC LIMIT 1),
recent AS (SELECT COUNT(*) n FROM betano_runs WHERE status='OK' AND pages_ok=3 AND quotes_valid>0 AND completed_ms>=unixepoch('now')*1000-300000 AND run_id NOT LIKE 'BROWSER_BOOTSTRAP_%'),
fresh AS (SELECT COUNT(*) n FROM betano_current c JOIN betano_fixture f USING(event_id,kickoff_ms) JOIN betano_market_state s USING(event_id,kickoff_ms) WHERE f.quality='FIRST_OBSERVED' AND s.state='AVAILABLE' AND c.observed_ms>=unixepoch('now')*1000-180000 AND f.kickoff_ms>unixepoch('now')*1000)
SELECT 'BETANO_RO_DIRECT' source,
COALESCE((SELECT status FROM latest),'MISSING') last_run_status,
(SELECT error FROM latest) last_run_error,
(SELECT completed_ms FROM latest) last_run_ms,
(SELECT MAX(completed_ms) FROM betano_runs WHERE status='OK' AND run_id NOT LIKE 'BROWSER_BOOTSTRAP_%') last_direct_success_ms,
(SELECT n FROM recent) recent_successful_direct_runs,
(SELECT n FROM fresh) fresh_fixtures,
(SELECT COUNT(*) FROM betano_quotes) stored_quotes,
(SELECT COUNT(*) FROM betano_crosswalk WHERE quality='VERIFIED_ID_TIME_NAMES') verified_superbet_links,
(SELECT COUNT(*) FROM betano_crosswalk WHERE quality<>'VERIFIED_ID_TIME_NAMES') links_for_review,
CASE WHEN (SELECT value FROM betano_meta WHERE key='collection_enabled')<>'1' THEN 'BLOCKED_OR_DISABLED' WHEN COALESCE((SELECT status FROM latest),'MISSING')<>'OK' THEN 'DIRECT_FEED_UNVERIFIED' WHEN (SELECT n FROM recent)<3 OR (SELECT n FROM fresh)=0 THEN 'INSUFFICIENT_FRESH_RUNS' ELSE 'COLLECTOR_BASIC_CHECKS_PASSED' END collector_gate,
'UNVERIFIED' source_latency_gate,
'UNVERIFIED' incremental_stream_gate,
'UNVERIFIED' live_score_gate,
'UNVERIFIED' delivery_gate,
'NOT_RELEASED' apk_gate;

INSERT OR IGNORE INTO betano_meta(key,value) VALUES ('source','BETANO_RO_DIRECT'),('mode','SHADOW'),('alerts_enabled','0'),('settlement_enabled','0'),('collection_enabled','0'),('schema_version','1'),('lease_until','0'),('lease_owner',''),('cooldown_until','0');

CREATE TABLE IF NOT EXISTS betano_http_diagnostics_v1(run_id TEXT NOT NULL,day_ms INTEGER NOT NULL,checked_ms INTEGER NOT NULL,http_status INTEGER NOT NULL,headers_json TEXT NOT NULL,PRIMARY KEY(run_id,day_ms));
