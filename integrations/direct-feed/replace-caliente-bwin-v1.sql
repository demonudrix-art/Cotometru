CREATE TABLE direct_bwin_migration_guard_v1(n INTEGER CHECK(n=0));

INSERT INTO direct_bwin_migration_guard_v1 SELECT (SELECT count(*) FROM direct_notification_delivery_v1)+(SELECT count(*) FROM direct_virtual_slips_v1)+(SELECT count(*) FROM direct_extremes_v1)+(SELECT count(*) FROM direct_quotes_v1)+(SELECT count(*) FROM direct_current_v1)+(SELECT count(*) FROM direct_identity_links_v1)+(SELECT count(*) FROM direct_fixtures_v1)+(SELECT count(*) FROM direct_feed_health_v1);

CREATE TABLE direct_bwin_source_backup_v1 AS SELECT * FROM direct_sources_v1;

CREATE TABLE direct_bwin_control_backup_v1 AS SELECT * FROM direct_collection_control_v1;

DROP VIEW direct_rank_v1;

DROP TABLE direct_notification_delivery_v1;

DROP TABLE direct_virtual_slips_v1;

DROP TABLE direct_extremes_v1;

DROP TABLE direct_quotes_v1;

DROP TABLE direct_current_v1;

DROP TABLE direct_identity_links_v1;

DROP TABLE direct_fixtures_v1;

DROP TABLE direct_feed_health_v1;

DROP TABLE direct_collection_control_v1;

DROP TABLE direct_sources_v1;

CREATE TABLE IF NOT EXISTS direct_sources_v1(source TEXT PRIMARY KEY CHECK(source IN ('NESINE','ELITBET','BWIN')),country TEXT NOT NULL,transport TEXT NOT NULL,permission_state TEXT NOT NULL DEFAULT 'UNVERIFIED' CHECK(permission_state IN ('UNVERIFIED','APPROVED','DENIED')),validation_state TEXT NOT NULL,enabled INTEGER NOT NULL DEFAULT 0 CHECK(enabled IN (0,1)),updated_utc TEXT NOT NULL,CHECK(enabled=0 OR (permission_state='APPROVED' AND validation_state='VERIFIED_PREMATCH_PUSH'))) STRICT;

CREATE TABLE IF NOT EXISTS direct_fixtures_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,home TEXT NOT NULL CHECK(length(trim(home))>0),away TEXT NOT NULL CHECK(length(trim(away))>0 AND home<>away),country TEXT NOT NULL,league TEXT NOT NULL,identity_key TEXT NOT NULL CHECK(length(identity_key)>0),market_id TEXT NOT NULL CHECK(length(market_id)>0),status TEXT NOT NULL CHECK(status IN ('SCHEDULED','SUSPENDED','LIVE','FINISHED','CANCELLED','QUARANTINED')),identity_verified INTEGER NOT NULL DEFAULT 0 CHECK(identity_verified IN(0,1)),PRIMARY KEY(source,event_id,kickoff_ms),FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

CREATE TABLE IF NOT EXISTS direct_current_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,market_id TEXT NOT NULL,baseline_ms INTEGER NOT NULL,opening1 REAL NOT NULL,openingx REAL NOT NULL,opening2 REAL NOT NULL,received_ms INTEGER NOT NULL,source_ms INTEGER,provider_seq TEXT,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,PRIMARY KEY(source,event_id,kickoff_ms),FOREIGN KEY(source,event_id,kickoff_ms) REFERENCES direct_fixtures_v1(source,event_id,kickoff_ms)) STRICT;

CREATE TABLE IF NOT EXISTS direct_quotes_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,market_id TEXT NOT NULL,received_ms INTEGER NOT NULL,source_ms INTEGER,provider_seq TEXT,transport TEXT NOT NULL CHECK(transport IN ('SSE','WEBSOCKET','REST_DELTA','REST_SNAPSHOT')),p1 REAL NOT NULL CHECK(p1>1 AND p1<=1000),px REAL NOT NULL CHECK(px>1 AND px<=1000),p2 REAL NOT NULL CHECK(p2>1 AND p2<=1000),PRIMARY KEY(source,event_id,kickoff_ms,received_ms),FOREIGN KEY(source,event_id,kickoff_ms) REFERENCES direct_fixtures_v1(source,event_id,kickoff_ms),CHECK(received_ms<kickoff_ms),CHECK(source_ms IS NULL OR (source_ms<=received_ms+5000 AND source_ms<kickoff_ms))) STRICT;

CREATE TABLE IF NOT EXISTS direct_extremes_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,detected_ms INTEGER NOT NULL,baseline_ms INTEGER NOT NULL,side TEXT NOT NULL CHECK(side IN('HOME','AWAY')),opening1 REAL NOT NULL,openingx REAL NOT NULL,opening2 REAL NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,PRIMARY KEY(source,event_id,kickoff_ms),FOREIGN KEY(source,event_id,kickoff_ms,detected_ms) REFERENCES direct_quotes_v1(source,event_id,kickoff_ms,received_ms)) STRICT;

CREATE TABLE IF NOT EXISTS direct_virtual_slips_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,created_ms INTEGER NOT NULL,side TEXT NOT NULL CHECK(side IN('HOME','AWAY')),stake_lei INTEGER NOT NULL DEFAULT 50 CHECK(stake_lei=50),odds REAL NOT NULL CHECK(odds>1),status TEXT NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','WIN','LOSS','VOID')),result_evidence TEXT,CHECK(status='PENDING' OR length(trim(coalesce(result_evidence,'')))>0),PRIMARY KEY(source,event_id,kickoff_ms),FOREIGN KEY(source,event_id,kickoff_ms) REFERENCES direct_extremes_v1(source,event_id,kickoff_ms)) STRICT;

CREATE TABLE IF NOT EXISTS direct_feed_health_v1(source TEXT PRIMARY KEY,checked_ms INTEGER NOT NULL,connection_status TEXT NOT NULL,last_frame_ms INTEGER,last_valid_quote_ms INTEGER,valid_count INTEGER NOT NULL DEFAULT 0,rejected_count INTEGER NOT NULL DEFAULT 0,detail_json TEXT NOT NULL CHECK(json_valid(detail_json)),FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

CREATE TABLE IF NOT EXISTS direct_identity_links_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,canonical_id TEXT NOT NULL,evidence TEXT NOT NULL CHECK(length(trim(evidence))>0),verified_ms INTEGER NOT NULL,PRIMARY KEY(source,event_id,kickoff_ms),UNIQUE(source,canonical_id),FOREIGN KEY(source,event_id,kickoff_ms) REFERENCES direct_fixtures_v1(source,event_id,kickoff_ms)) STRICT;

CREATE TABLE IF NOT EXISTS direct_notification_delivery_v1(source TEXT NOT NULL,event_id TEXT NOT NULL,kickoff_ms INTEGER NOT NULL,device_id TEXT NOT NULL,status TEXT NOT NULL CHECK(status IN ('PENDING','SENT','FAILED','ACKNOWLEDGED')),updated_ms INTEGER NOT NULL,PRIMARY KEY(source,event_id,kickoff_ms,device_id),FOREIGN KEY(source,event_id,kickoff_ms) REFERENCES direct_extremes_v1(source,event_id,kickoff_ms)) STRICT;

CREATE INDEX IF NOT EXISTS direct_fixtures_upcoming_v1 ON direct_fixtures_v1(source,status,kickoff_ms);

CREATE TRIGGER IF NOT EXISTS direct_fixture_identity_guard_v1 BEFORE UPDATE OF identity_key,market_id,home,away,kickoff_ms ON direct_fixtures_v1 WHEN OLD.identity_key<>NEW.identity_key OR OLD.market_id<>NEW.market_id OR OLD.home<>NEW.home OR OLD.away<>NEW.away OR OLD.kickoff_ms<>NEW.kickoff_ms BEGIN SELECT RAISE(ABORT,'IDENTITY_CHANGE_REVIEW'); END;

CREATE TRIGGER IF NOT EXISTS direct_quote_guard_v1 BEFORE INSERT ON direct_quotes_v1 BEGIN SELECT CASE WHEN NOT EXISTS (SELECT 1 FROM direct_fixtures_v1 f JOIN direct_sources_v1 s USING(source) WHERE f.source=NEW.source AND f.event_id=NEW.event_id AND f.kickoff_ms=NEW.kickoff_ms AND f.market_id=NEW.market_id AND f.status='SCHEDULED' AND f.identity_verified=1 AND s.enabled=1 AND s.permission_state='APPROVED' AND s.validation_state='VERIFIED_PREMATCH_PUSH') THEN RAISE(ABORT,'SOURCE_OR_IDENTITY_NOT_VERIFIED') END; SELECT CASE WHEN EXISTS (SELECT 1 FROM direct_current_v1 c WHERE c.source=NEW.source AND c.event_id=NEW.event_id AND c.kickoff_ms=NEW.kickoff_ms AND c.p1=NEW.p1 AND c.px=NEW.px AND c.p2=NEW.p2 AND NEW.received_ms>=c.received_ms) THEN RAISE(IGNORE) END; SELECT CASE WHEN EXISTS (SELECT 1 FROM direct_current_v1 c WHERE c.source=NEW.source AND c.event_id=NEW.event_id AND c.kickoff_ms=NEW.kickoff_ms AND (NEW.received_ms<=c.received_ms OR (NEW.source_ms IS NOT NULL AND c.source_ms IS NOT NULL AND NEW.source_ms<c.source_ms))) THEN RAISE(ABORT,'OUT_OF_ORDER_QUOTE') END; END;

CREATE TRIGGER IF NOT EXISTS direct_quote_apply_v1 AFTER INSERT ON direct_quotes_v1 BEGIN INSERT INTO direct_current_v1(source,event_id,kickoff_ms,market_id,baseline_ms,opening1,openingx,opening2,received_ms,source_ms,provider_seq,p1,px,p2) VALUES(NEW.source,NEW.event_id,NEW.kickoff_ms,NEW.market_id,NEW.received_ms,NEW.p1,NEW.px,NEW.p2,NEW.received_ms,NEW.source_ms,NEW.provider_seq,NEW.p1,NEW.px,NEW.p2) ON CONFLICT(source,event_id,kickoff_ms) DO UPDATE SET received_ms=excluded.received_ms,source_ms=excluded.source_ms,provider_seq=excluded.provider_seq,p1=excluded.p1,px=excluded.px,p2=excluded.p2; INSERT OR IGNORE INTO direct_extremes_v1(source,event_id,kickoff_ms,detected_ms,baseline_ms,side,opening1,openingx,opening2,p1,px,p2) SELECT source,event_id,kickoff_ms,received_ms,baseline_ms,CASE WHEN opening1>opening2 THEN 'HOME' ELSE 'AWAY' END,opening1,openingx,opening2,p1,px,p2 FROM direct_current_v1 c WHERE c.source=NEW.source AND c.event_id=NEW.event_id AND c.kickoff_ms=NEW.kickoff_ms AND ((opening1>opening2 AND p1<=opening1*0.5 AND p2>=opening2*2 AND p1<p2) OR (opening2>opening1 AND p2<=opening2*0.5 AND p1>=opening1*2 AND p2<p1)); END;

CREATE TRIGGER IF NOT EXISTS direct_virtual_slip_v1 AFTER INSERT ON direct_extremes_v1 BEGIN INSERT INTO direct_virtual_slips_v1(source,event_id,kickoff_ms,created_ms,side,stake_lei,odds) VALUES(NEW.source,NEW.event_id,NEW.kickoff_ms,NEW.detected_ms,NEW.side,50,CASE NEW.side WHEN 'HOME' THEN NEW.p1 ELSE NEW.p2 END); END;

CREATE VIEW IF NOT EXISTS direct_rank_v1 AS WITH eligible AS (SELECT c.*,f.home,f.away,f.country,f.league,CASE WHEN c.opening1>c.opening2 THEN max(0,min(100,200.0*(1-c.p1/c.opening1),100.0*(c.p2/c.opening2-1))) WHEN c.opening2>c.opening1 THEN max(0,min(100,200.0*(1-c.p2/c.opening2),100.0*(c.p1/c.opening1-1))) ELSE 0 END progress FROM direct_current_v1 c JOIN direct_fixtures_v1 f USING(source,event_id,kickoff_ms) JOIN direct_sources_v1 s USING(source) WHERE s.enabled=1 AND f.identity_verified=1 AND f.status='SCHEDULED' AND f.kickoff_ms>unixepoch()*1000 AND f.kickoff_ms<=unixepoch()*1000+172800000) SELECT *,row_number() OVER(PARTITION BY source ORDER BY progress DESC,kickoff_ms,event_id) rank FROM eligible;

CREATE TABLE IF NOT EXISTS direct_collection_control_v1(source TEXT PRIMARY KEY,requested INTEGER NOT NULL CHECK(requested IN(0,1)),collector_enabled INTEGER NOT NULL CHECK(collector_enabled IN(0,1)),mode TEXT NOT NULL,updated_utc TEXT NOT NULL,FOREIGN KEY(source) REFERENCES direct_sources_v1(source)) STRICT;

INSERT INTO direct_sources_v1 SELECT * FROM direct_bwin_source_backup_v1 WHERE source<>'CALIENTE';

INSERT INTO direct_sources_v1 VALUES('BWIN','MX','SIGNALR_WEBSOCKET_REST','APPROVED','REST_1X2_BROWSER_VERIFIED',0,strftime('%Y-%m-%dT%H:%M:%fZ','now'));

INSERT INTO direct_collection_control_v1 SELECT * FROM direct_bwin_control_backup_v1 WHERE source<>'CALIENTE';

INSERT INTO direct_collection_control_v1 VALUES('BWIN',1,1,'REST_WIDGET_STAGING',strftime('%Y-%m-%dT%H:%M:%fZ','now'));

INSERT OR IGNORE INTO direct_permission_audit_v1 VALUES('BWIN',strftime('%Y-%m-%dT%H:%M:%fZ','now'),'Owner attests supplier approval and license; license document not independently inspected');

DROP TABLE direct_bwin_migration_guard_v1;