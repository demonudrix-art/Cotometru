// Independent Betano CZ observational collector. No direct Betano RO verification or real wagers.
const URL="https://tipbot.cz/api/matches";
const HEALTH="betano_tipbot_shadow_health_v1";
const QUOTES="betano_tipbot_shadow_quotes_v1";
const STATE="betano_tipbot_shadow_state_v2";
const POLL="betano_tipbot_shadow_poll_v2";
async function init(db){
 await db.batch([
 db.prepare("CREATE TABLE IF NOT EXISTS "+HEALTH+" (id INTEGER PRIMARY KEY CHECK(id=1),checked_utc TEXT NOT NULL,status TEXT NOT NULL,detail TEXT NOT NULL,backoff_until INTEGER NOT NULL DEFAULT 0,first_utc TEXT NOT NULL)"),
 db.prepare("CREATE TABLE IF NOT EXISTS "+QUOTES+" (event_id TEXT NOT NULL,home TEXT NOT NULL,away TEXT NOT NULL,league TEXT NOT NULL,kickoff_utc TEXT NOT NULL,source_utc TEXT NOT NULL,received_utc TEXT NOT NULL,p1 REAL NOT NULL,px REAL NOT NULL,p2 REAL NOT NULL,age_sec INTEGER NOT NULL,PRIMARY KEY(event_id,kickoff_utc,source_utc,p1,px,p2))")
 ]);
}
const FAST="betano_tipbot_fast_runtime_v4";
const SAMPLES="betano_tipbot_fast_samples_v4";
const INTERVAL=5000;
async function fastInit(db){
 await init(db);
 await db.batch([
 db.prepare("CREATE TABLE IF NOT EXISTS "+FAST+"(id INTEGER PRIMARY KEY CHECK(id=1),owner TEXT NOT NULL DEFAULT '',lease_until INTEGER NOT NULL DEFAULT 0,last_request_ms INTEGER NOT NULL DEFAULT 0,last_global_ms INTEGER NOT NULL DEFAULT 0,last_discovery_ms INTEGER NOT NULL DEFAULT 0)"),
 db.prepare("INSERT OR IGNORE INTO "+FAST+"(id) VALUES(1)"),
 db.prepare("CREATE TABLE IF NOT EXISTS "+SAMPLES+"(slot INTEGER PRIMARY KEY,started_utc TEXT NOT NULL,request_ms INTEGER NOT NULL,interval_ms INTEGER,endpoint TEXT NOT NULL,status TEXT NOT NULL,fetch_ms INTEGER,process_ms INTEGER,elapsed_ms INTEGER,events_count INTEGER,changed_count INTEGER,eligible_count INTEGER,source_age_min INTEGER,source_age_max INTEGER)")
 ]);
}
const wait=ms=>new Promise(r=>setTimeout(r,Math.max(0,ms)));
function backoffMs(res){
 const retry=res.headers.get("Retry-After");
 const t=retry&&/^\d+$/.test(retry)?Number(retry)*1000:retry?Date.parse(retry)-Date.now():0;
 return Math.max(res.status===429||res.status===403?3600000:300000,Number.isFinite(t)?t:0);
}
async function run(env,owner){
 const db=env.DB;
 const previous=await db.prepare("SELECT * FROM "+HEALTH+" WHERE id=1").first();
 const now=Date.now(),stamp=new Date(now).toISOString();
 const first=previous?.first_utc||stamp;
 const control=await db.prepare("SELECT enabled FROM betano_tipbot_control_v3 WHERE id=1").first();
 if(!control?.enabled)return {status:"DISABLED"};
 const operational=!!(await db.prepare("SELECT enabled FROM betano_tipbot_operational_v1 WHERE id=1").first())?.enabled;
 if((previous?.backoff_until||0)>now)return {status:"BACKOFF"};
 const health=async(status,detail,backoff=0)=>{if(status!=="SHADOW_ONLY"&&status!=="OPERATIONAL_CZ"){await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,status,detail) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,status=excluded.status,detail=excluded.detail").bind(stamp,status,JSON.stringify(detail)).run();}await db.prepare("INSERT INTO "+HEALTH+" VALUES(1,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail=excluded.detail,backoff_until=excluded.backoff_until").bind(stamp,status,JSON.stringify(detail),backoff,first).run();return {status,...detail};};
 let requestStart=0,fetchMs=null,intervalMs=null,endpoint="NONE";
 try{
  const runtime=await db.prepare("SELECT * FROM "+FAST+" WHERE id=1 AND owner=?").bind(owner).first();
  if(!runtime)return {status:"LEASE_LOST"};
  let rows=[],globalRows=null,scope=null,scopeRows=0,scopeStatus="NOT_RUN",scopeFull=false,scopeBackoff=0,schedulerMode="GLOBAL",knownScopes=0,priorityScopes=0;
  const catalog=await db.prepare("SELECT * FROM betano_tipbot_catalog_v3 WHERE id=1").first();
  const catalogDue=!catalog||now-Date.parse(catalog.last_success_utc)>3600000;
  const globalDue=now-runtime.last_global_ms>=20000;
  let next=null;
  if(!catalogDue&&!globalDue){
   const scopes=(await db.prepare("SELECT slug,last_attempt_utc,last_success_utc,status FROM betano_tipbot_scope_v3 WHERE enabled=1").all()).results;
   const known=(await db.prepare("SELECT e.slug,count(*) upcoming,min(s.kickoff_utc) next_start,min(s.last_seen_utc) oldest_seen FROM "+STATE+" s JOIN betano_tipbot_event_scope_v3 e ON e.event_id=s.event_id AND e.kickoff_utc=s.kickoff_utc WHERE s.kickoff_utc>? AND s.kickoff_utc<=? GROUP BY e.slug").bind(stamp,new Date(now+172800000).toISOString()).all()).results;
   const stats=new Map(known.map(x=>[x.slug,x]));
   knownScopes=stats.size;
   const attempted=x=>Date.parse(x.last_attempt_utc)||0;
   const priority=scopes.filter(x=>stats.has(x.slug)).sort((a,b)=>{
     const score=x=>Math.max(0,now-attempted(x))+(Date.parse(stats.get(x.slug).next_start)-now<=7200000?15000:0);
     return score(b)-score(a)||a.slug.localeCompare(b.slug);
   });
   priorityScopes=priority.length;
   const discovery=scopes.slice().sort((a,b)=>attempted(a)-attempted(b)||a.slug.localeCompare(b.slug));
   const reserveDiscovery=now-runtime.last_discovery_ms>=60000;
   const activeCandidate=priority.find(x=>now-attempted(x)>=10000);
   next=reserveDiscovery?discovery[0]:(activeCandidate||discovery[0]);
   schedulerMode=reserveDiscovery?"DISCOVERY_RESERVED":activeCandidate?"ACTIVE_FIXTURE_PRIORITY":"DISCOVERY_FALLBACK";
   if(next)scope=next.slug;
  }
  endpoint=catalogDue?"CATALOG":scope?scope:"GLOBAL";
  // Single durable rate gate, shared across cron invocations and worker deployments.
  await wait(runtime.last_request_ms+INTERVAL-Date.now());
  requestStart=Date.now();
  const lock=await db.prepare("UPDATE "+FAST+" SET last_request_ms=?,last_global_ms=CASE WHEN ?='GLOBAL' THEN ? ELSE last_global_ms END,last_discovery_ms=CASE WHEN ? IN ('DISCOVERY_RESERVED','DISCOVERY_FALLBACK') THEN ? ELSE last_discovery_ms END WHERE id=1 AND owner=? AND lease_until>? AND last_request_ms<=?").bind(requestStart,endpoint,requestStart,schedulerMode,requestStart,owner,requestStart,requestStart-INTERVAL).run();
  if(!lock.meta?.changes)return {status:"RATE_GATE"};
  intervalMs=runtime.last_request_ms?requestStart-runtime.last_request_ms:null;
  if(scope)await db.prepare("UPDATE betano_tipbot_scope_v3 SET last_attempt_utc=?,status='RUNNING' WHERE slug=?").bind(stamp,scope).run();
  const address=catalogDue?"https://tipbot.cz/api/competitions":scope?URL+"?competition="+encodeURIComponent(scope):URL;
  const res=await fetch(address,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(8000)});
  const fetchEnd=Date.now();fetchMs=fetchEnd-requestStart;
  if(!res.ok){
   if(scope)await db.prepare("UPDATE betano_tipbot_scope_v3 SET status=? WHERE slug=?").bind("HTTP_"+res.status,scope).run();
   return health("HTTP_"+res.status,{endpoint,request_ms:requestStart,interval_ms:intervalMs,fetch_ms:fetchMs},Date.now()+backoffMs(res));
  }
  const data=await res.json();
  if(!Array.isArray(data)||(!catalogDue&&scope&&data.some(x=>x.competition_slug!==scope))){
   if(scope)await db.prepare("UPDATE betano_tipbot_scope_v3 SET status='BAD_SCHEMA' WHERE slug=?").bind(scope).run();
   return health("BAD_SCHEMA",{endpoint,request_ms:requestStart,interval_ms:intervalMs,fetch_ms:fetchMs},Date.now()+600000);
  }
  if(catalogDue){
   const leagues=data.filter(x=>x.sport_slug==="fotbal"&&x.active===true&&x.in_season===true&&typeof x.slug==="string"&&/^[a-z0-9-]{1,120}$/.test(x.slug));
   const seen=new Set(leagues.map(x=>x.slug));
   if(!seen.size)return health("CATALOG_EMPTY",{endpoint,request_ms:requestStart,interval_ms:intervalMs,fetch_ms:fetchMs},Date.now()+600000);
   const old=(await db.prepare("SELECT slug FROM betano_tipbot_scope_v3 WHERE enabled=1").all()).results;
   const q=[...leagues.map(x=>db.prepare("INSERT INTO betano_tipbot_scope_v3(slug,label,enabled) VALUES(?,?,1) ON CONFLICT(slug) DO UPDATE SET label=excluded.label,enabled=1").bind(x.slug,String(x.name||x.slug))),...old.filter(x=>!seen.has(x.slug)).map(x=>db.prepare("UPDATE betano_tipbot_scope_v3 SET enabled=0 WHERE slug=?").bind(x.slug))];
   for(let i=0;i<q.length;i+=40)await db.batch(q.slice(i,i+40));
   await db.prepare("INSERT INTO betano_tipbot_catalog_v3 VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET last_success_utc=excluded.last_success_utc,competitions_count=excluded.competitions_count").bind(stamp,seen.size).run();
   scopeStatus="CATALOG_REFRESH";schedulerMode="CATALOG_REFRESH";
  }else if(scope){rows=data;scopeRows=data.length;scopeFull=scopeRows<1000;scopeStatus=scopeFull?"OK":"TRUNCATED";}
  else{rows=data;globalRows=data.length;}
  const processingStart=Date.now();
  const items=rows.filter(x=>x.sport_label==="Fotbal"&&x.bookmaker_slug==="betano"&&x.result==null&&x.id&&typeof x.home==="string"&&typeof x.away==="string"&&x.home!==x.away&&!/esoccer|e-soccer|virtual|esport/i.test(x.competition||"")&&Date.parse(x.match_datetime)>now&&Date.parse(x.match_datetime)<=now+172800000&&Date.parse(x.last_updated)<=now+5000&&Date.parse(x.last_updated)<Date.parse(x.match_datetime)&&[x.k1,x.kx,x.k2].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1));
  const receipt=new Date().toISOString();
  const priorRows=(await db.prepare("SELECT * FROM "+STATE+" WHERE kickoff_utc>?").bind(stamp).all()).results;
  const prior=new Map(priorRows.map(x=>[x.event_id+"|"+x.kickoff_utc,x]));
  let saved=0,fresh=0,changed=0,unchanged=0,baseline=0,identityRejected=0,regressed=0;const ages=[];
  const unique=new Map(), conflicts=new Set();
  for(const x of items){const key=String(x.id)+"|"+new Date(x.match_datetime).toISOString();const old=unique.get(key);if(old&&[old.home,old.away,old.k1,old.kx,old.k2,old.last_updated].join("|")!==[x.home,x.away,x.k1,x.kx,x.k2,x.last_updated].join("|"))conflicts.add(key);unique.set(key,x);}
  const writes=[],scopeWrites=[];
  for(const [key,x] of unique){
   if(conflicts.has(key)){identityRejected++;continue;}
   const id=String(x.id),kick=new Date(x.match_datetime).toISOString(),source=new Date(x.last_updated).toISOString(),old=prior.get(key);
   if(old&&(old.home!==x.home||old.away!==x.away||old.league!==String(x.competition||""))){identityRejected++;continue;}
   if(old&&source<old.source_utc){regressed++;continue;}
   const age=Math.max(0,Math.floor((Date.parse(receipt)-Date.parse(source))/1000));ages.push(age);if(age<=300)fresh++;
   const priceChanged=!!old&&(old.p1!==x.k1||old.px!==x.kx||old.p2!==x.k2);
   if(!old)baseline++;else if(priceChanged)changed++;else unchanged++;
   if(typeof x.competition_slug==="string"&&/^[a-z0-9-]{1,120}$/.test(x.competition_slug))scopeWrites.push(db.prepare("INSERT INTO betano_tipbot_event_scope_v3 VALUES(?,?,?) ON CONFLICT(event_id,kickoff_utc) DO UPDATE SET slug=excluded.slug").bind(id,kick,x.competition_slug));
   writes.push(db.prepare("INSERT OR IGNORE INTO "+QUOTES+" VALUES (?,?,?,?,?,?,?,?,?,?,?)").bind(id,x.home,x.away,String(x.competition||""),kick,source,receipt,x.k1,x.kx,x.k2,age));
   writes.push(db.prepare("INSERT INTO "+STATE+" (event_id,kickoff_utc,home,away,league,p1,px,p2,first_seen_utc,last_seen_utc,source_utc,last_change_observed_utc,change_source_utc,observations) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,1) ON CONFLICT(event_id,kickoff_utc) DO UPDATE SET p1=excluded.p1,px=excluded.px,p2=excluded.p2,last_seen_utc=excluded.last_seen_utc,source_utc=excluded.source_utc,last_change_observed_utc=excluded.last_change_observed_utc,change_source_utc=excluded.change_source_utc,observations=observations+1").bind(id,kick,x.home,x.away,String(x.competition||""),x.k1,x.kx,x.k2,old?.first_seen_utc||receipt,receipt,source,priceChanged?receipt:old?.last_change_observed_utc||null,priceChanged?source:old?.change_source_utc||null));
  }
  for(let i=0;i<writes.length;i+=40){const result=await db.batch(writes.slice(i,i+40));saved+=result.reduce((a,b,j)=>a+(j%2===0?(b.meta?.changes||0):0),0);}
  for(let i=0;i<scopeWrites.length;i+=40)await db.batch(scopeWrites.slice(i,i+40));
  if(scope&&(scopeStatus==="OK"||scopeStatus==="TRUNCATED"))await db.prepare("UPDATE betano_tipbot_scope_v3 SET last_success_utc=?,status=?,events_count=?,rows_count=? WHERE slug=?").bind(receipt,scopeStatus,new Set(items.filter(x=>x.competition_slug===scope).map(x=>x.id)).size,scopeRows,scope).run();
  const coverage=await db.prepare("SELECT count(*) total,sum(CASE WHEN last_success_utc IS NOT NULL THEN 1 ELSE 0 END) scanned,sum(events_count) scoped_events FROM betano_tipbot_scope_v3 WHERE enabled=1").first();
  const detail={region:"CZ",globalRows,scope,scopeRows,scopeStatus,schedulerMode,knownScopes,priorityScopes,coverage,rows:rows.length,matches:baseline+changed+unchanged,saved,baseline,changed,unchanged,identityRejected,regressed,fresh5:fresh,minAgeSec:ages.length?Math.min(...ages):null,maxAgeSec:ages.length?Math.max(...ages):null,sourceTime:"provider_reported_not_verified_poll_time",truncatedPossible:globalRows===null||globalRows>=1000||scopeStatus==="TRUNCATED",target_interval_ms:INTERVAL,endpoint,request_ms:requestStart,interval_ms:intervalMs,fetch_ms:fetchMs};
  await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,last_success_utc,status,rows_count,events_count,changed_count,unchanged_count,detail) VALUES(1,?,?,'OK',?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,last_success_utc=excluded.last_success_utc,status='OK',rows_count=excluded.rows_count,events_count=excluded.events_count,changed_count=excluded.changed_count,unchanged_count=excluded.unchanged_count,detail=excluded.detail").bind(stamp,receipt,rows.length,detail.matches,changed,unchanged,JSON.stringify(detail)).run();
  const detectorCoverage=await db.prepare("SELECT count(*) total,sum(CASE WHEN observation_status=\'SEEN_RECENTLY\' THEN 1 ELSE 0 END) eligible,sum(CASE WHEN observation_status=\'SEEN_RECENTLY\' AND last_change_observed_utc=last_seen_utc THEN 1 ELSE 0 END) changed_eligible FROM betano_tipbot_detector_v1").first();
  detail.detector_coverage=detectorCoverage;
  const hit=await db.prepare("INSERT OR IGNORE INTO betano_tipbot_detector_hits_v1(event_id,kickoff_utc,home,away,origin_utc,detected_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct) SELECT event_id,kickoff_utc,home,away,origin_utc,last_seen_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct FROM betano_tipbot_detector_v1 WHERE extreme_shadow=1 AND last_change_observed_utc=last_seen_utc").run();
  detail.shadow_hits_new=hit.meta?.changes||0;
  detail.alerts_enabled=operational;detail.operational_mode=operational?"OPERATIONAL_CZ":"SHADOW_ONLY";
  detail.process_ms=Date.now()-processingStart;detail.elapsed_ms=Date.now()-requestStart;
  return health(operational?"OPERATIONAL_CZ":"SHADOW_ONLY",detail,scopeBackoff);
 }catch(e){return health("FETCH_OR_PARSE_ERROR",{message:String(e.message||e).slice(0,120),endpoint,request_ms:requestStart,interval_ms:intervalMs,fetch_ms:fetchMs},Date.now()+300000)}
}
async function cycle(env){
 const db=env.DB;await fastInit(db);
 const owner=crypto.randomUUID(),start=Date.now(),deadline=start+55000;
 const lease=await db.prepare("UPDATE "+FAST+" SET owner=?,lease_until=? WHERE id=1 AND lease_until<=?").bind(owner,start+90000,start).run();
 if(!lease.meta?.changes)return;
 try{
  for(let i=0;i<12&&Date.now()<deadline;i++){
   const r=await run(env,owner);
   if(r.request_ms){
    await db.prepare("INSERT OR REPLACE INTO "+SAMPLES+" VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)").bind(Math.floor(r.request_ms/INTERVAL)%720,new Date(r.request_ms).toISOString(),r.request_ms,r.interval_ms??null,r.endpoint||"NONE",r.status,r.fetch_ms??null,r.process_ms??null,r.elapsed_ms??null,r.matches??null,r.changed??null,r.detector_coverage?.eligible??null,r.minAgeSec??null,r.maxAgeSec??null).run();
   }
   console.log(JSON.stringify(r));
   if(r.status!=="SHADOW_ONLY"&&r.status!=="OPERATIONAL_CZ")break;
   if(Date.now()+INTERVAL>=deadline)break;
   await wait((r.request_ms||Date.now())+INTERVAL-Date.now());
  }
 }finally{await db.prepare("UPDATE "+FAST+" SET owner='',lease_until=0 WHERE id=1 AND owner=?").bind(owner).run();}
}
export default {async scheduled(event,env,ctx){ctx.waitUntil(cycle(env))},async fetch(){return Response.json({status:"AUTHENTICATED_MOBILE_ONLY",note:"No public data or trigger."})}};
