function norm(s){return String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/\b(fc|afc|cf|sc|ssc|ac|as|fk|club)\b/g,'').replace(/[^a-z0-9]/g,'');}
function identityMatch(p,catalog,now,aliases=[]){
 const kickoff=p.source==='NESINE'?p.kickoffMs:typeof p.kickoffRaw==='string'&&/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?$/.test(p.kickoffRaw)?Date.parse(p.kickoffRaw+'Z'):p.kickoffMs;
 if(!Number.isSafeInteger(kickoff)||kickoff<=now||kickoff>now+172800000)return null;
 const h=norm(p.home),a=norm(p.away);if(!h||!a||h===a)return null;
 const match=catalog.filter(x=>{if(Date.parse(x.kickoff_utc)!==kickoff)return false;const t=String(x.fixture).split(/\s*·\s*|\s+[—–-]\s+/);return t.length===2&&norm(t[0])===h&&norm(t[1])===a&&(p.source==='ELITBET'||(p.externalMatchId&&String(p.externalMatchId)===String(x.betradar_id)))});
 if(match.length===1)return {id:match[0].event_id,kickoff,method:p.source==='NESINE'?'BETRADAR_ID_ORDERED_TEAMS_UTC':'UNIQUE_ORDERED_TEAMS_UTC'};
 if(match.length!==0||p.source!=='NESINE'||!p.externalMatchId)return null;
 const alias=aliases.filter(a=>a.source==='NESINE'&&a.event_id===p.eventId&&a.kickoff_ms===kickoff&&a.betradar_id===String(p.externalMatchId)&&a.home===p.home&&a.away===p.away);
 if(alias.length!==1)return null;
 const exact=catalog.filter(x=>Date.parse(x.kickoff_utc)===kickoff&&String(x.betradar_id)===String(p.externalMatchId));
 return exact.length===1&&exact[0].event_id===alias[0].sb_event_id&&exact[0].fixture===alias[0].sb_fixture?{id:exact[0].event_id,kickoff,method:'BETRADAR_ID_EXACT_FIXTURE_ALIAS_UTC'}:null;
}
function seriesCheck(history,row,link,now){
 if(!history.length||history.length>2000)return null;
 let first=null,last=null,hit=null;
 for(const entry of history){
  let p;try{p=JSON.parse(entry.payload_json)}catch{return null;}
  if(p.source!==row.source||p.eventId!==row.event_id||p.marketId!==row.market_id||p.home!==row.home||p.away!==row.away||p.status!=='CANDIDATE'||String(p.kickoffMs??p.kickoffRaw??'')!==row.kickoff_raw||entry.received_ms!==p.receivedMs||entry.received_ms>=link.kickoff||entry.received_ms>now+5000||last&&entry.received_ms<=last.received_ms)return null;
  if(row.source==='NESINE'&&(p.marketTypeId!==1||!p.externalMatchId||String(p.externalMatchId)!==String(link.provider_id)))return null;
  if(row.source==='ELITBET'&&p.marketKind!=='FT_1X2')return null;
  const q=directTriplet(p);if(!q)return null;
  if(!first)first={received_ms:entry.received_ms,odds:q};
  const i=first.odds[0]>first.odds[2]?0:first.odds[2]>first.odds[0]?2:-1;
  let drop=0,rise=0,progress=0,inverted=false;
  if(i>=0){const j=2-i;drop=100*(1-q[i]/first.odds[i]);rise=100*(q[j]/first.odds[j]-1);inverted=q[i]<q[j];progress=Math.max(0,Math.min(100,drop*2,rise));}
  last={received_ms:entry.received_ms,odds:q,drop,rise,progress,inverted,side:i===0?'HOME':i===2?'AWAY':null};
  if(!hit&&i>=0&&q[i]<=first.odds[i]*0.5&&q[2-i]>=first.odds[2-i]*2&&inverted)hit={...last,first_odds:first.odds,first_seen_ms:first.received_ms,stake_lei:50,odds_at_detection:q[i]};
 }
 if(last.received_ms!==row.received_ms)return null;
 return {first,last,hit};
}
function directTriplet(x){if(!x)return null;let a;if(x.source==='NESINE'){const p=new Map((x.rawOutcomes||[]).map(o=>[o.code,o.price]));a=[p.get(1),p.get(2),p.get(3)];}else if(x.source==='ELITBET')a=[x.p1,x.px,x.p2];else return null;return a.every(n=>typeof n==='number'&&Number.isFinite(n)&&n>1&&n<=1000)?a:null;}

const REST_SOURCE_STATES={NESINE:'REST_1X2_DELTA_PRICE_VERIFIED',ELITBET:'SSE_SUBSCRIPTIONS_REST_1X2_VERIFIED'};
const REST_SEEN_SQL="SELECT c.* FROM direct_collection_current_v1 c JOIN direct_collection_observation_v1 o USING(source) JOIN json_each(o.observed_keys_json) k ON c.event_id=json_extract(k.value,'$[0]') AND c.market_id=json_extract(k.value,'$[1]') AND c.kickoff_raw=json_extract(k.value,'$[2]') WHERE c.source=? AND o.received_ms=? LIMIT 300";
const REST_HISTORY_SQL="SELECT h.event_id,h.market_id,h.kickoff_raw,h.received_ms,h.payload_json FROM direct_collection_changes_v1 h JOIN direct_collection_observation_v1 o USING(source) JOIN json_each(o.observed_keys_json) k ON h.event_id=json_extract(k.value,'$[0]') AND h.market_id=json_extract(k.value,'$[1]') AND h.kickoff_raw=json_extract(k.value,'$[2]') WHERE h.source=? AND o.received_ms=? ORDER BY h.event_id,h.market_id,h.kickoff_raw,h.received_ms LIMIT 15001";
const restKey=r=>JSON.stringify([r.event_id,r.market_id,r.kickoff_raw]);

async function runHealth(db,source,status,observed,detail={}){
 const now=Date.now();
 await db.prepare("INSERT INTO direct_rest_run_health_v2(source,checked_ms,status,observed_ms,detail_json) VALUES(?,?,?,?,?) ON CONFLICT(source) DO UPDATE SET checked_ms=excluded.checked_ms,status=excluded.status,observed_ms=excluded.observed_ms,detail_json=excluded.detail_json WHERE excluded.checked_ms>=direct_rest_run_health_v2.checked_ms").bind(source,now,status,Number.isSafeInteger(observed)?observed:null,JSON.stringify(detail)).run();
}
function identityReason(p,catalog,now){
 const k=p.source==='NESINE'?p.kickoffMs:typeof p.kickoffRaw==='string'&&/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?$/.test(p.kickoffRaw)?Date.parse(p.kickoffRaw+'Z'):p.kickoffMs;
 if(!Number.isSafeInteger(k))return 'KICKOFF_UNVERIFIED';
 if(k<=now||k>now+172800000)return 'OUTSIDE_48H';
 if(!norm(p.home)||!norm(p.away)||norm(p.home)===norm(p.away))return 'INVALID_TEAMS';
 const at=catalog.filter(x=>Date.parse(x.kickoff_utc)===k);
 if(!at.length)return 'NO_SB_AT_KICKOFF';
 if(p.source==='NESINE'&&!at.some(x=>p.externalMatchId&&String(p.externalMatchId)===String(x.betradar_id)))return 'NO_BETRADAR_ID_AT_KICKOFF';
 return 'ORDERED_TEAMS_MISMATCH_OR_AMBIGUOUS';
}
async function settlementReview(db,h,status,detail){
 await db.prepare("INSERT INTO direct_rest_settlement_review_v1(source,event_id,kickoff_ms,checked_ms,status,detail) VALUES(?,?,?,?,?,?) ON CONFLICT(source,event_id,kickoff_ms) DO UPDATE SET checked_ms=excluded.checked_ms,status=excluded.status,detail=excluded.detail").bind(h.source,h.event_id,h.kickoff_ms,Date.now(),status,String(detail).slice(0,200)).run();
}
async function futureProof(env,hits,now){
 const ids=[...new Set(hits.filter(h=>h.settlement==='PENDING'&&h.kickoff_ms>now).map(h=>h.sb_event_id))];if(!ids.length)return new Set();
 const rows=(await env.DB.prepare("SELECT e.event_id,e.kickoff_utc FROM event_catalog e WHERE e.event_id IN (SELECT value FROM json_each(?)) AND e.sport_id=5 AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 k WHERE k.event_id=e.event_id AND k.status='QUARANTINED') AND NOT EXISTS(SELECT 1 FROM match_results m WHERE m.event_id=e.event_id AND m.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED','STARTED','LIVE'))").bind(JSON.stringify(ids)).all()).results||[];
 return new Set(rows.map(r=>r.event_id+'|'+Date.parse(r.kickoff_utc)));
}
function rcSupportsWake(v){const m=String(v||'').match(/^3\.0\.0-rc(\d+)(?:-|$)/);return !!m&&Number(m[1])>=109;}
async function syncDirectDelivery(env,now){
 const d=env.DIRECT_DB,db=env.DB;
 const cfg=await db.prepare("SELECT enabled,notifications_enabled,activated_utc,mode FROM sb_cutremur_config_v1 WHERE id=1").first();
 const guard=await db.prepare("SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1").first();
 const enabled=cfg?.enabled===1&&cfg.notifications_enabled===1&&cfg.mode==='EXTREME_RESEARCH_V2'&&guard&&(guard.paused===0||guard.reason==='FCM_COREA_ONLY');
 await db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='EXPIRED',updated_ms=? WHERE expires_ms<=? AND status NOT IN ('POSTED','EXPIRED','CANCELLED')").bind(now,now).run();
 const receipts=(await d.prepare("SELECT source,event_id,kickoff_ms,device_id,stage,posted_ms FROM direct_rest_receipts_v1 WHERE received_ms>=? LIMIT 2000").bind(now-604800000).all()).results||[];
 for(let i=0;i<receipts.length;i+=40){await db.batch(receipts.slice(i,i+40).map(r=>db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='POSTED',updated_ms=?,last_error=NULL WHERE source=? AND event_id=? AND kickoff_ms=? AND stage=? AND device_id=? AND status<>'POSTED'").bind(r.posted_ms,r.source,r.event_id,r.kickoff_ms,r.stage,r.device_id)));}
 if(!enabled)return;
 const activeFrom=Math.max(Date.parse(cfg.activated_utc)||now,Date.parse('2026-12-16T10:12:41Z'));
 const hits=(await d.prepare("SELECT * FROM direct_rest_hits_v1 WHERE detected_ms>=? AND ((settlement='PENDING' AND kickoff_ms>?) OR (settlement IN ('WIN','LOSS','VOID') AND settled_ms>=?)) ORDER BY detected_ms LIMIT 200").bind(activeFrom,now,now-86400000).all()).results||[];
 const proof=await futureProof(env,hits,now);
 const mobile=(await d.prepare("SELECT source,device_id,app_version,notifications_allowed FROM direct_mobile_heartbeat_v1").all()).results||[];
 const owners=(await db.prepare("SELECT r.device_id FROM sb_radar_fcm_registry r JOIN ghost_equal_mobile_devices m USING(device_id) JOIN sb_owner_authorized_devices ow USING(device_id) WHERE m.blocked=0 AND LENGTH(r.fcm_token)>20").all()).results||[];
 const ownerSet=new Set(owners.map(r=>r.device_id)),acked=new Set(receipts.map(r=>JSON.stringify([r.source,r.event_id,r.kickoff_ms,r.stage,r.device_id])));
 const writes=[];
 for(const h of hits){
  let p;try{p=JSON.parse(h.payload_json)}catch{continue}
  if(p.transport!=='REST_SNAPSHOT'||p.inverted!==true||p.drop<50||p.rise<100||!Number.isFinite(p.drop)||!Number.isFinite(p.rise)||h.detected_ms>=h.kickoff_ms)continue;
  const stage=h.settlement==='PENDING'?'HIT':'SETTLEMENT';
  if(stage==='HIT'&&!proof.has(h.sb_event_id+'|'+h.kickoff_ms))continue;
  const expires=stage==='HIT'?h.kickoff_ms:h.settled_ms+86400000;
  for(const m of mobile){
   if(m.source!==h.source||!ownerSet.has(m.device_id)||m.notifications_allowed!==1||!rcSupportsWake(m.app_version)||acked.has(JSON.stringify([h.source,h.event_id,h.kickoff_ms,stage,m.device_id])))continue;
   writes.push(db.prepare("INSERT INTO sb_direct_rest_alert_outbox_v1(source,event_id,kickoff_ms,stage,device_id,created_ms,expires_ms,status,attempts,next_attempt_ms,updated_ms,sb_event_id) VALUES(?,?,?,?,?,?,?,'PENDING',0,?,?,?) ON CONFLICT(source,event_id,kickoff_ms,stage,device_id) DO NOTHING").bind(h.source,h.event_id,h.kickoff_ms,stage,m.device_id,now,expires,now,now,h.sb_event_id));
  }
 }
 for(let i=0;i<writes.length;i+=40)await db.batch(writes.slice(i,i+40));
}

async function syncDirectRest(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const catalog=(await env.DB.prepare("SELECT e.event_id,e.fixture,e.kickoff_utc,e.betradar_id FROM event_catalog e WHERE e.sport_id=5 AND julianday(e.kickoff_utc)>julianday('now') AND julianday(e.kickoff_utc)<=julianday('now','+2 days') AND NOT EXISTS(SELECT 1 FROM match_results m WHERE m.event_id=e.event_id AND m.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED','STARTED','LIVE')) AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 k WHERE k.event_id=e.event_id AND k.status='QUARANTINED') LIMIT 3000").all()).results||[];
 for(const source of ['NESINE','ELITBET']){
 let observed=null;try{
  const control=await db.prepare("SELECT s.permission_state,s.validation_state,c.collector_enabled,o.received_ms,d.status diagnostic_status FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) JOIN direct_collection_observation_v1 o USING(source) JOIN direct_diagnostic_runs_v1 d USING(source) WHERE s.source=?").bind(source).first();
  observed=control?.received_ms??null;
  if(control?.permission_state!=='APPROVED'||control.validation_state!==REST_SOURCE_STATES[source]||control.collector_enabled!==1||control.diagnostic_status!=='REST_STAGING'||!Number.isSafeInteger(control.received_ms)||control.received_ms>now+5000||now-control.received_ms>360000){await runHealth(db,source,'BLOCKED_OR_STALE',observed,{diagnostic:control?.diagnostic_status||null,age_ms:observed===null?null:now-observed});continue;}
  const old=await db.prepare("SELECT observed_ms FROM direct_rest_pipeline_state_v1 WHERE source=?").bind(source).first();
  if(old&&old.observed_ms>=control.received_ms){await runHealth(db,source,'NO_NEW_OBSERVATION',observed);continue;}
  const rows=(await db.prepare(REST_SEEN_SQL).bind(source,observed).all()).results||[];
  const history=(await db.prepare(REST_HISTORY_SQL).bind(source,observed).all()).results||[];
  if(history.length>=15001)throw Error('REST_HISTORY_LIMIT');
  const grouped=new Map();for(const h of history){const k=restKey(h);if(!grouped.has(k))grouped.set(k,[]);grouped.get(k).push(h);}
  const aliases=source==='NESINE'?(await db.prepare("SELECT * FROM direct_rest_fixture_alias_v1 WHERE source='NESINE' AND kickoff_ms>? AND kickoff_ms<=?").bind(now,now+172800000).all()).results||[]:[];
  const checked=[],reasons={};const reject=k=>reasons[k]=(reasons[k]||0)+1;
  for(const row of rows){
   let p;try{p=JSON.parse(row.payload_json)}catch{reject('INVALID_JSON');continue}
   const link=identityMatch(p,catalog,now,aliases);if(!link){reject(identityReason(p,catalog,now));continue;}
   link.provider_id=p.externalMatchId;
   const series=seriesCheck(grouped.get(restKey(row))||[],row,link,now);if(!series){reject('HISTORY_INTEGRITY');continue;}
   if(series.last.received_ms>control.received_ms||series.first.received_ms>series.last.received_ms){reject('TIME_CONFLICT');continue;}
   checked.push({row,link,series,p});
  }
  const unique=checked.filter(a=>checked.filter(b=>b.link.id===a.link.id||b.row.event_id===a.row.event_id).length===1);
  if(checked.length!==unique.length)reasons.DUPLICATE_IDENTITY=checked.length-unique.length;
  const latest=await db.prepare('SELECT received_ms FROM direct_collection_observation_v1 WHERE source=?').bind(source).first();if(latest?.received_ms!==observed){await runHealth(db,source,'OBSERVATION_ADVANCED',observed);continue;}
  let writes=0,hitCount=0;
  for(let i=0;i<unique.length;i+=20){
   const statements=[];
   for(const {row,link,series,p} of unique.slice(i,i+20)){
    const payload={transport:'REST_SNAPSHOT',identity_method:link.method,kickoff_raw:row.kickoff_raw,league:p.league||null,country:p.country||p.countryCode||null,first_odds:series.first.odds,first_seen_ms:series.first.received_ms,odds:series.last.odds,drop:series.last.drop,rise:series.last.rise,progress:series.last.progress,inverted:series.last.inverted,side:series.last.side,observed_ms:control.received_ms};
    statements.push(db.prepare("INSERT INTO direct_rest_current_v1 VALUES(?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,kickoff_ms) DO UPDATE SET observed_ms=excluded.observed_ms,changed_ms=excluded.changed_ms,payload_json=excluded.payload_json WHERE excluded.observed_ms>direct_rest_current_v1.observed_ms AND excluded.changed_ms>=direct_rest_current_v1.changed_ms AND excluded.market_id=direct_rest_current_v1.market_id AND excluded.sb_event_id=direct_rest_current_v1.sb_event_id AND excluded.home=direct_rest_current_v1.home AND excluded.away=direct_rest_current_v1.away AND excluded.baseline_ms=direct_rest_current_v1.baseline_ms").bind(source,row.event_id,row.market_id,link.kickoff,link.id,row.home,row.away,series.first.received_ms,control.received_ms,series.last.received_ms,JSON.stringify(payload)));
    if(series.hit){
     const hit={...series.hit,transport:'REST_SNAPSHOT',identity_method:link.method,kickoff_raw:row.kickoff_raw,league:p.league||null};
     statements.push(db.prepare("INSERT OR IGNORE INTO direct_rest_hits_v1(source,event_id,market_id,kickoff_ms,sb_event_id,detected_ms,home,away,payload_json) SELECT ?,?,?,?,?,?,?,?,? WHERE EXISTS(SELECT 1 FROM direct_rest_current_v1 WHERE source=? AND event_id=? AND kickoff_ms=? AND market_id=? AND sb_event_id=? AND observed_ms=? AND baseline_ms=?)").bind(source,row.event_id,row.market_id,link.kickoff,link.id,series.hit.received_ms,row.home,row.away,JSON.stringify(hit),source,row.event_id,link.kickoff,row.market_id,link.id,control.received_ms,series.first.received_ms));
    }
   }
   if(statements.length){const res=await db.batch(statements);writes+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}
  }
  await db.prepare("INSERT INTO direct_rest_pipeline_state_v1 VALUES(?,?,?,?,?) ON CONFLICT(source) DO UPDATE SET observed_ms=excluded.observed_ms,processed_ms=excluded.processed_ms,status=excluded.status,detail_json=excluded.detail_json WHERE excluded.observed_ms>direct_rest_pipeline_state_v1.observed_ms").bind(source,control.received_ms,now,'REST_VERIFIED_SUBSET',JSON.stringify({input:rows.length,matched:unique.length,rejected:rows.length-unique.length,rejection_reasons:reasons,alias_matched:unique.filter(x=>x.link.method==='BETRADAR_ID_EXACT_FIXTURE_ALIAS_UTC').length,writes,coverage:'IDENTITY_VERIFIED_SUBSET',push_verified:false})).run();
 await runHealth(db,source,'PROCESSED',observed,{input:rows.length,matched:unique.length,rejection_reasons:reasons,writes});
 }catch(e){try{await runHealth(db,source,'ERROR',observed,{error:String(e).slice(0,180)})}catch{}console.error('direct_source_failed',source,String(e).slice(0,180));}
 }
 // Settle only final regulation time, matching event and kickoff, with coherent score and confirmed 1X2 market.
 const pending=(await db.prepare("SELECT h.* FROM direct_rest_hits_v1 h LEFT JOIN direct_rest_settlement_review_v1 r USING(source,event_id,kickoff_ms) WHERE h.settlement='PENDING' AND h.kickoff_ms<? ORDER BY COALESCE(r.checked_ms,0),h.kickoff_ms LIMIT 100").bind(now).all()).results||[];
 for(const h of pending){try{
  const r=await env.DB.prepare("SELECT event_status,period_status,home_score,away_score,winner_1x2,result_source,verified,kickoff_utc,checked_utc FROM match_results WHERE event_id=?").bind(h.sb_event_id).first();
  if(!r){await settlementReview(db,h,'WAITING_RESULT','No matched result');continue;}if(Date.parse(r.kickoff_utc)!==h.kickoff_ms){await settlementReview(db,h,'IDENTITY_CONFLICT','Kickoff changed');continue;}if(r.verified!==1||r.event_status!=='FINISHED'||r.period_status!=='FIN'||r.result_source!=='Superbet 547 settlement'||!Number.isInteger(r.home_score)||!Number.isInteger(r.away_score)||r.home_score<0||r.away_score<0){await settlementReview(db,h,'REVIEW_REQUIRED',String(r.event_status)+' / '+String(r.period_status)+' / verified='+r.verified);continue;}
  const expected=r.home_score>r.away_score?'1':r.home_score<r.away_score?'2':'X';if(r.winner_1x2!==expected){await settlementReview(db,h,'SCORE_CONFLICT','1X2 result inconsistent');continue;}
  const hit=JSON.parse(h.payload_json),win=(hit.side==='HOME'?'1':'2')===expected;
  await db.prepare("UPDATE direct_rest_hits_v1 SET settlement=?,settled_ms=?,result_json=? WHERE source=? AND event_id=? AND kickoff_ms=? AND settlement='PENDING'").bind(win?'WIN':'LOSS',now,JSON.stringify({score:[r.home_score,r.away_score],winner_1x2:expected,source:r.result_source,checked_utc:r.checked_utc}),h.source,h.event_id,h.kickoff_ms).run();
 await settlementReview(db,h,'SETTLED',win?'WIN':'LOSS');
 }catch(e){try{await settlementReview(db,h,'ERROR',String(e))}catch{}console.error('direct_settlement_failed',h.source,String(e).slice(0,150));}
 }
 try{await syncDirectDelivery(env,now)}catch(e){console.error('direct_outbox_sync',String(e).slice(0,180));}
}
async function restPipelineOverview(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const state=(await db.prepare("SELECT source,observed_ms,processed_ms,status,detail_json FROM direct_rest_pipeline_state_v1 ORDER BY source").all()).results||[];
 const raw=(await db.prepare("SELECT r.* FROM direct_rest_current_v1 r JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_collection_observation_v1 o USING(source) JOIN direct_diagnostic_runs_v1 d USING(source) WHERE r.kickoff_ms>? AND r.kickoff_ms<=? AND r.observed_ms>=? AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND d.status='REST_STAGING' AND (r.source='ELITBET' OR r.observed_ms=o.received_ms) ORDER BY r.observed_ms DESC LIMIT 300").bind(now,now+172800000,now-360000).all()).results||[];
 const hits=(await db.prepare("SELECT * FROM direct_rest_hits_v1 ORDER BY CASE WHEN settlement='PENDING' THEN 0 ELSE 1 END,detected_ms DESC LIMIT 500").all()).results||[];

 const eligibleProof=await futureProof(env,hits,now);
 const alertCfg=await env.DB.prepare('SELECT enabled,notifications_enabled,mode FROM sb_cutremur_config_v1 WHERE id=1').first();const alertGuard=await env.DB.prepare('SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1').first();
 const notificationsAllowed=alertCfg?.enabled===1&&alertCfg.notifications_enabled===1&&alertCfg.mode==='EXTREME_RESEARCH_V2'&&alertGuard&&(alertGuard.paused===0||alertGuard.reason==='FCM_COREA_ONLY');
 const pendingLive=hits.filter(r=>r.settlement==='PENDING'&&r.kickoff_ms<=now&&r.kickoff_ms>=now-14400000);
 let liveRows=[];
 if(pendingLive.length){
  const ids=JSON.stringify([...new Set(pendingLive.map(r=>r.sb_event_id))]);
  try{liveRows=(await env.DB.prepare("SELECT event_id,kickoff_utc,captured_utc,period,minute,home_score,away_score FROM live_snapshots WHERE event_id IN (SELECT value FROM json_each(?)) AND julianday(captured_utc)>=julianday('now','-3 minutes') ORDER BY captured_utc DESC LIMIT 1000").bind(ids).all()).results||[];}catch(e){console.error('direct_live_score_read',String(e).slice(0,200));}
 }
 const liveFor=r=>{
  const l=liveRows.find(x=>x.event_id===r.sb_event_id&&Date.parse(x.kickoff_utc)===r.kickoff_ms&&Date.parse(x.captured_utc)>=r.kickoff_ms&&now-Date.parse(x.captured_utc)>=-5000&&now-Date.parse(x.captured_utc)<=120000&&['R1','R2','HT','1H','2H'].includes(x.period)&&Number.isInteger(x.home_score)&&x.home_score>=0&&Number.isInteger(x.away_score)&&x.away_score>=0);
  return l?{score:[l.home_score,l.away_score],minute:l.minute,period:l.period,observed_ms:Date.parse(l.captured_utc),source:'Superbet matched live'}:null;
 };


 const sbFeed=await env.DB.prepare("SELECT checked_utc,status FROM quote_feed_coverage_v1 WHERE id=1").first();
 const age=t=>now-Number(t);
 const fresh=(t,limit)=>Number.isFinite(Number(t))&&Number(t)>0&&age(t)>=-5000&&age(t)<=limit;
 const sbFeedOK=sbFeed?.status==='OK'&&fresh(Date.parse(sbFeed.checked_utc),180000);
 const sbRank=sbFeedOK?(await env.DB.prepare("SELECT event_id,fixture,kickoff_utc,current1,currentx,current2,current_utc,confirmed_utc,current_progress progress FROM sb_market_universe_current_v1 ORDER BY current_progress DESC,event_id LIMIT 3000").all()).results||[]:[];
 const fixtureKey=(id,ko)=>String(id)+'|'+String(ko);
 const sbTop=new Map(sbRank.slice(0,3).map((r,i)=>[fixtureKey(r.event_id,Date.parse(r.kickoff_utc)),i+1]));
 const sources=['NESINE','ELITBET'].map(source=>{
  const rows=raw.filter(r=>r.source===source).map(r=>{const p=JSON.parse(r.payload_json);return {...p,progress:Math.max(0,Math.min(100,p.drop*2,p.rise)),kickoff_raw:p.kickoff_raw||(source==='NESINE'?String(r.kickoff_ms):new Date(r.kickoff_ms).toISOString().replace(/\.000Z$/,'').replace(/Z$/,'')),source,event_id:r.event_id,market_id:r.market_id,sb_event_id:r.sb_event_id,home:r.home,away:r.away,kickoff_ms:r.kickoff_ms,last_change_ms:r.changed_ms};}).sort((a,b)=>b.progress-a.progress||Number(a.event_id)-Number(b.event_id));
  const top3=rows.slice(0,3).map((r,i)=>({...r,rank:i+1}));
  const det=hits.filter(r=>r.source===source).map(r=>({...JSON.parse(r.payload_json),source,event_id:r.event_id,market_id:r.market_id,sb_event_id:r.sb_event_id,kickoff_ms:r.kickoff_ms,detected_ms:r.detected_ms,home:r.home,away:r.away,settlement:r.settlement,settled_ms:r.settled_ms,result:r.result_json?JSON.parse(r.result_json):null,live:r.settlement==='PENDING'?liveFor(r):null,currently_extreme:rows.some(x=>x.event_id===r.event_id&&x.market_id===r.market_id&&x.kickoff_ms===r.kickoff_ms&&x.inverted&&x.drop>=50&&x.rise>=100),alert_eligible:!!notificationsAllowed&&r.settlement==='PENDING'&&r.kickoff_ms>now&&now-r.detected_ms>=0&&now-r.detected_ms<=172800000&&eligibleProof.has(r.sb_event_id+'|'+r.kickoff_ms)}));
  const h=state.find(x=>x.source===source);
  return {source,transport:'REST_SNAPSHOT',status:h?.status||'NOT_PROCESSED',last_processed_ms:h?.processed_ms||null,coverage:h?JSON.parse(h.detail_json):null,ranked_count:rows.length,top3,rows,detections:det};
 });

 const pairs=[],ids=new Map();
 const validOdds=q=>Array.isArray(q)&&q.length===3&&q.every(n=>typeof n==='number'&&Number.isFinite(n)&&n>1&&n<=1000);
 for(const a of sources)for(const r of a.rows){
  const k=fixtureKey(r.sb_event_id,r.kickoff_ms);
  if(a.top3.some(t=>t.event_id===r.event_id&&t.kickoff_ms===r.kickoff_ms)||sbTop.has(k))ids.set(k,r);
 }
 const candidateIDs=[...new Set([...ids.values()].map(r=>r.sb_event_id))];
 const catalog=candidateIDs.length?(await env.DB.prepare("SELECT e.event_id,e.fixture,e.kickoff_utc FROM event_catalog e WHERE e.event_id IN (SELECT value FROM json_each(?)) AND e.sport_id=5 AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 q WHERE q.event_id=e.event_id AND q.status='QUARANTINED') AND NOT EXISTS(SELECT 1 FROM match_results r WHERE r.event_id=e.event_id AND r.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED','STARTED','LIVE'))").bind(JSON.stringify(candidateIDs)).all()).results||[]:[];
 for(const [k,r] of ids){
  const fixture=catalog.filter(c=>fixtureKey(c.event_id,Date.parse(c.kickoff_utc))===k);
  if(fixture.length!==1||r.kickoff_ms<=now)continue;
  const providers=[];
  for(const a of sources){
   const qs=a.rows.filter(x=>fixtureKey(x.sb_event_id,x.kickoff_ms)===k);
   if(qs.length!==1)continue;
   const q=qs[0];if(!fresh(q.observed_ms,360000)||!validOdds(q.odds))continue;
   const rank=a.top3.find(x=>x.event_id===q.event_id&&x.kickoff_ms===q.kickoff_ms)?.rank??null;
   providers.push({source:a.source,event_id:q.event_id,rank,odds:q.odds,observed_ms:q.observed_ms,last_change_ms:q.last_change_ms,progress:q.progress,inverted:q.inverted});
  }
  const ss=sbRank.filter(x=>fixtureKey(x.event_id,Date.parse(x.kickoff_utc))===k);
  if(ss.length===1){const x=ss[0],odds=[x.current1,x.currentx,x.current2],t=Date.parse(x.confirmed_utc);
   if(fresh(t,180000)&&validOdds(odds))providers.unshift({source:'SUPERBET',event_id:String(x.event_id),rank:sbTop.get(k)??null,odds,observed_ms:t,last_change_ms:Date.parse(x.current_utc),progress:x.progress});
  }
  const topCount=providers.filter(p=>p.rank!==null).length;
  if(providers.length<2||!topCount)continue;
  const teams=String(fixture[0].fixture).split(/\s*·\s*|\s+[—–-]\s+/);
  if(teams.length!==2)continue;
  pairs.push({sb_event_id:r.sb_event_id,kickoff_ms:r.kickoff_ms,home:teams[0],away:teams[1],providers,common_top3:topCount>=2,top3_count:topCount,all_three:providers.length===3,observation_skew_ms:Math.max(...providers.map(p=>p.observed_ms))-Math.min(...providers.map(p=>p.observed_ms)),identity:'SB_EVENT_KICKOFF_ORDERED'});
 }
 pairs.sort((a,b)=>b.top3_count-a.top3_count||b.providers.length-a.providers.length||a.kickoff_ms-b.kickoff_ms||a.sb_event_id-b.sb_event_id);
 return {ok:true,now_ms:now,push_verified:false,notifications_allowed:!!notificationsAllowed,sneak_identity_v2:true,sb_ranking_available:sbFeedOK,sources,pairs};

}

export {syncDirectRest,restPipelineOverview,identityMatch,seriesCheck};
