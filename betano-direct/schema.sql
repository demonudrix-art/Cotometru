CREATE TABLE betano_crosswalk(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,source TEXT NOT NULL,other_event_id TEXT NOT NULL,other_kickoff_ms INTEGER NOT NULL,match_method TEXT NOT NULL,quality TEXT NOT NULL,PRIMARY KEY(event_id,kickoff_ms,source,other_event_id));

CREATE TABLE betano_current(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,changed_ms INTEGER NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,source_date_ms INTEGER,cache_age_sec INTEGER,PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_detections(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,detected_ms INTEGER NOT NULL,side TEXT NOT NULL CHECK(side IN('HOME','AWAY')),market_id TEXT NOT NULL,opening_ms INTEGER NOT NULL,opening_1 REAL NOT NULL,opening_x REAL NOT NULL,opening_2 REAL NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,quality TEXT NOT NULL DEFAULT 'SHADOW_FIRST_OBSERVED',detector_version TEXT NOT NULL DEFAULT 'EXTREME_50_100_INVERSION_V1',PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_fixture(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,home_id TEXT NOT NULL,away_id TEXT NOT NULL,home TEXT NOT NULL,away TEXT NOT NULL,league_id TEXT NOT NULL,league TEXT,region TEXT,br_id TEXT,market_id TEXT NOT NULL,sel_home TEXT NOT NULL,sel_draw TEXT NOT NULL,sel_away TEXT NOT NULL,first_seen_ms INTEGER NOT NULL,last_seen_ms INTEGER NOT NULL,quality TEXT NOT NULL DEFAULT 'FIRST_OBSERVED' CHECK(quality IN('FIRST_OBSERVED','IDENTITY_REVIEW')),PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_identity_rejections(id INTEGER PRIMARY KEY AUTOINCREMENT,event_id TEXT,kickoff_ms INTEGER,observed_ms INTEGER NOT NULL,reason TEXT NOT NULL,details TEXT);

CREATE TABLE betano_market_state(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,state TEXT NOT NULL CHECK(state IN('AVAILABLE','SUSPENDED','NO_1X2','IDENTITY_REVIEW','NOT_OBSERVED')),market_id TEXT,reason TEXT,PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL);

CREATE TABLE betano_openings(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,quality TEXT NOT NULL DEFAULT 'FIRST_OBSERVED',PRIMARY KEY(event_id,kickoff_ms));

CREATE TABLE betano_outbox(event_key TEXT PRIMARY KEY,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,kind TEXT NOT NULL,payload TEXT NOT NULL,created_ms INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'HELD_SHADOW');

CREATE TABLE betano_quotes(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,observed_ms INTEGER NOT NULL,run_id TEXT NOT NULL,market_id TEXT NOT NULL,p1 REAL NOT NULL CHECK(p1>1),px REAL NOT NULL CHECK(px>1),p2 REAL NOT NULL CHECK(p2>1),source_date_ms INTEGER,cache_age_sec INTEGER,PRIMARY KEY(event_id,kickoff_ms,observed_ms),FOREIGN KEY(event_id,kickoff_ms) REFERENCES betano_fixture(event_id,kickoff_ms));

CREATE TABLE betano_results(event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,home90 INTEGER,away90 INTEGER,status TEXT NOT NULL,source TEXT NOT NULL,verified_ms INTEGER,result_version TEXT NOT NULL,PRIMARY KEY(event_id,kickoff_ms,result_version));

CREATE TABLE betano_runs(run_id TEXT PRIMARY KEY,started_ms INTEGER NOT NULL,completed_ms INTEGER,status TEXT NOT NULL CHECK(status IN('RUNNING','OK','PARTIAL','BLOCKED','ERROR')),pages_ok INTEGER DEFAULT 0,events_seen INTEGER DEFAULT 0,quotes_valid INTEGER DEFAULT 0,quotes_changed INTEGER DEFAULT 0,cache_age_sec INTEGER,error TEXT);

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

CREATE VIEW betano_financial_summary AS SELECT
  COUNT(*) total_simulations,COALESCE(SUM(status='SHADOW_PENDING'),0) pending,COALESCE(SUM(status='WIN'),0) wins,COALESCE(SUM(status='LOSS'),0) losses,COALESCE(SUM(status='VOID'),0) voids,COALESCE(SUM(status='REVIEW'),0) review,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN stake_bani ELSE 0 END),0) settled_stake_bani,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN payout_bani ELSE 0 END),0) settled_payout_bani,
  COALESCE(SUM(CASE WHEN status IN('WIN','LOSS','VOID') THEN payout_bani-stake_bani ELSE 0 END),0) net_virtual_bani
FROM betano_virtual_tickets;

INSERT OR IGNORE INTO betano_meta(key,value) VALUES ('source','BETANO_RO_DIRECT'),('mode','SHADOW'),('alerts_enabled','0'),('settlement_enabled','0'),('collection_enabled','0'),('schema_version','1'),('lease_until','0'),('lease_owner',''),('cooldown_until','0');
