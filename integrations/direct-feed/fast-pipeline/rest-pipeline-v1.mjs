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
  if(control?.permission_state!=='APPROVED'||control.validation_state!==REST_SOURCE_STATES[source]||control.collector_enabled!==1||control.diagnostic_status!=='REST_STAGING'||!Number.isSafeInteger(con --- TRUNCATED --- 27,105 chars