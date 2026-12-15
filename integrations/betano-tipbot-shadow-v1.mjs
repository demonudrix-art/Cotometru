// Isolated Betano CZ feed diagnostic. Never writes to production odds or emits alerts.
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
async function run(env){
 const db=env.DB;await init(db);
 const previous=await db.prepare("SELECT * FROM "+HEALTH+" WHERE id=1").first();
 const now=Date.now(), stamp=new Date(now).toISOString();
 const first=previous?.first_utc||stamp;
 const control=await db.prepare("SELECT enabled FROM betano_tipbot_control_v3 WHERE id=1").first();
 if(!control?.enabled)return {status:"DISABLED"};
 if((previous?.backoff_until||0)>now)return {status:"BACKOFF"};
 const health=async(status,detail,backoff=0)=>{if(status!=="SHADOW_ONLY"){await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,status,detail) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,status=excluded.status,detail=excluded.detail").bind(stamp,status,JSON.stringify(detail)).run();}await db.prepare("INSERT INTO "+HEALTH+" VALUES(1,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail=excluded.detail,backoff_until=excluded.backoff_until").bind(stamp,status,JSON.stringify(detail),backoff,first).run();return {status,...detail};};
 try{
  const res=await fetch(URL,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(!res.ok)return health("HTTP_"+res.status,{},now+(res.status===429||res.status===403?3600000:300000));
  let rows=await res.json();if(!Array.isArray(rows))return health("BAD_SCHEMA",{},now+600000);
  const globalRows=rows.length;
  const catalog=await db.prepare("SELECT * FROM betano_tipbot_catalog_v3 WHERE id=1").first();
  let scope=null,scopeRows=0,scopeStatus="NOT_RUN",scopeFull=false,scopeBackoff=0,schedulerMode="CATALOG_REFRESH",knownScopes=0,priorityScopes=0;
  if(!catalog||now-Date.parse(catalog.last_success_utc)>3600000){
   const c=await fetch("https://tipbot.cz/api/competitions",{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
   if(!c.ok)return health("CATALOG_HTTP_"+c.status,{},now+(c.status===429||c.status===403?3600000:300000));
   const data=await c.json();if(!Array.isArray(data))return health("CATALOG_BAD_SCHEMA",{},now+600000);
   const leagues=data.filter(x=>x.sport_slug==="fotbal"&&x.active===true&&x.in_season===true&&typeof x.slug==="string"&&/^[a-z0-9-]{1,120}$/.test(x.slug));
   const seen=new Set(leagues.map(x=>x.slug));
   const old=(await db.prepare("SELECT slug FROM betano_tipbot_scope_v3 WHERE enabled=1").all()).results;
   const q=[...leagues.map(x=>db.prepare("INSERT INTO betano_tipbot_scope_v3(slug,label,enabled) VALUES(?,?,1) ON CONFLICT(slug) DO UPDATE SET label=excluded.label,enabled=1").bind(x.slug,String(x.name||x.slug))),...old.filter(x=>!seen.has(x.slug)).map(x=>db.prepare("UPDATE betano_tipbot_scope_v3 SET enabled=0 WHERE slug=?").bind(x.slug))];
   for(let i=0;i<q.length;i+=40)await db.batch(q.slice(i,i+40));
   await db.prepare("INSERT INTO betano_tipbot_catalog_v3 VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET last_success_utc=excluded.last_success_utc,competitions_count=excluded.competitions_count").bind(stamp,seen.size).run();
   scopeStatus="CATALOG_REFRESH";
  }else{
   const scopes=(await db.prepare("SELECT slug,last_attempt_utc,last_success_utc,status FROM betano_tipbot_scope_v3 WHERE enabled=1").all()).results;
   const known=(await db.prepare("SELECT s.event_id,s.kickoff_utc,s.home,s.away,s.league,s.source_utc,s.last_seen_utc,e.slug FROM "+STATE+" s JOIN betano_tipbot_event_scope_v3 e ON e.event_id=s.event_id AND e.kickoff_utc=s.kickoff_utc WHERE s.kickoff_utc>? AND s.kickoff_utc<=?").bind(stamp,new Date(now+172800000).toISOString()).all()).results;
   // The global response may cover some leagues; never count a stale/regressed or mismatched row as a reconfirmation.
   const global=new Map(),conflicts=new Set();
   for(const x of rows){
    if(x.sport_label!=="Fotbal"||x.bookmaker_slug!=="betano"||x.result!=null||!x.id||!Number.isFinite(Date.parse(x.match_datetime))||!Number.isFinite(Date.parse(x.last_updated))||Date.parse(x.last_updated)>now+5000||Date.parse(x.last_updated)>=Date.parse(x.match_datetime)||![x.k1,x.kx,x.k2].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1))continue;
    const k=String(x.id)+"|"+new Date(x.match_datetime).toISOString(),prev=global.get(k);
    if(prev&&[prev.home,prev.away,prev.competition,prev.last_updated,prev.k1,prev.kx,prev.k2].join("|")!==[x.home,x.away,x.competition,x.last_updated,x.k1,x.kx,x.k2].join("|"))conflicts.add(k);
    global.set(k,x);
   }
   const stats=new Map();
   for(const x of known){
    const k=x.event_id+"|"+x.kickoff_utc,g=global.get(k);
    const covered=g&&!conflicts.has(k)&&g.home===x.home&&g.away===x.away&&String(g.competition||"")===x.league&&Date.parse(g.last_updated)>=Date.parse(x.source_utc);
    const y=stats.get(x.slug)||{upcoming:0,uncovered:0,due:0,oldest:0,imminent:false};
    y.upcoming++;
    if(!covered){
      const age=Math.max(0,now-Date.parse(x.last_seen_utc));y.uncovered++;y.oldest=Math.max(y.oldest,age);
      if(age>=60000)y.due++;
      if(Date.parse(x.kickoff_utc)-now<=7200000)y.imminent=true;
    }
    stats.set(x.slug,y);
   }
   knownScopes=stats.size;
   const attempted=x=>Date.parse(x.last_attempt_utc)||0;
   const priority=scopes.filter(x=>(stats.get(x.slug)?.uncovered||0)>0).sort((a,b)=>{
     // Rotate by last actual attempt to prevent a permanently missing event from monopolizing collection.
     const score=x=>Math.max(0,now-attempted(x))+(stats.get(x.slug)?.imminent?45000:0);
     return score(b)-score(a)||a.slug.localeCompare(b.slug);
   });
   priorityScopes=priority.length;
   const discovery=scopes.slice().sort((a,b)=>attempted(a)-attempted(b)||a.slug.localeCompare(b.slug));
   const phase=Math.floor(now/60000)%4;
   // One of four scope slots is reserved for catalog discovery, with no increase in upstream request rate.
   const reserveDiscovery=phase===0;
   const activeCandidate=priority.find(x=>now-attempted(x)>=60000);
   const next=reserveDiscovery?discovery[0]:(activeCandidate||discovery[0]);
   schedulerMode=reserveDiscovery?"DISCOVERY_RESERVED":activeCandidate?"ACTIVE_FIXTURE_PRIORITY":"DISCOVERY_FALLBACK";
   if(next){
    scope=next.slug;
    await db.prepare("UPDATE betano_tipbot_scope_v3 SET last_attempt_utc=?,status='RUNNING' WHERE slug=?").bind(stamp,scope).run();
    const c=await fetch(URL+"?competition="+encodeURIComponent(scope),{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
    if(!c.ok){scopeStatus="HTTP_"+c.status;await db.prepare("UPDATE betano_tipbot_scope_v3 SET status=? WHERE slug=?").bind(scopeStatus,scope).run();scopeBackoff=now+(c.status===429||c.status===403?3600000:300000);}
    else{const data=await c.json();if(!Array.isArray(data)||data.some(x=>x.competition_slug!==scope)){scopeStatus="BAD_SCHEMA";await db.prepare("UPDATE betano_tipbot_scope_v3 SET status=? WHERE slug=?").bind(scopeStatus,scope).run();scopeBackoff=now+600000;}
    else{scopeRows=data.length;scopeFull=scopeRows<1000;scopeStatus=scopeFull?"OK":"TRUNCATED";rows=[...rows.filter(x=>x.competition_slug!==scope),...data];}}
   }
  }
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
  const detail={region:"CZ",globalRows,scope,scopeRows,scopeStatus,schedulerMode,knownScopes,priorityScopes,coverage,rows:rows.length,matches:baseline+changed+unchanged,saved,baseline,changed,unchanged,identityRejected,regressed,fresh5:fresh,minAgeSec:ages.length?Math.min(...ages):null,maxAgeSec:ages.length?Math.max(...ages):null,sourceTime:"provider_reported_not_verified_poll_time",truncatedPossible:globalRows>=1000||scopeStatus==="TRUNCATED"};
  await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,last_success_utc,status,rows_count,events_count,changed_count,unchanged_count,detail) VALUES(1,?,?,'OK',?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,last_success_utc=excluded.last_success_utc,status='OK',rows_count=excluded.rows_count,events_count=excluded.events_count,changed_count=excluded.changed_count,unchanged_count=excluded.unchanged_count,detail=excluded.detail").bind(stamp,receipt,rows.length,detail.matches,changed,unchanged,JSON.stringify(detail)).run();
  const detectorCoverage=await db.prepare("SELECT count(*) total,sum(CASE WHEN observation_status=\'SEEN_RECENTLY\' THEN 1 ELSE 0 END) eligible,sum(CASE WHEN observation_status=\'SEEN_RECENTLY\' AND last_change_observed_utc=last_seen_utc THEN 1 ELSE 0 END) changed_eligible FROM betano_tipbot_detector_v1").first();
  detail.detector_coverage=detectorCoverage;
  const hit=await db.prepare("INSERT OR IGNORE INTO betano_tipbot_detector_hits_v1(event_id,kickoff_utc,home,away,origin_utc,detected_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct) SELECT event_id,kickoff_utc,home,away,origin_utc,last_seen_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct FROM betano_tipbot_detector_v1 WHERE extreme_shadow=1 AND last_change_observed_utc=last_seen_utc").run();
  detail.shadow_hits_new=hit.meta?.changes||0;
  detail.alerts_enabled=false;
  return health("SHADOW_ONLY",detail,scopeBackoff);
 }catch(e){return health("FETCH_OR_PARSE_ERROR",{message:String(e.message||e).slice(0,120)},now+300000)}
}
export default {async scheduled(event,env,ctx){ctx.waitUntil(run(env).then(r=>console.log(JSON.stringify(r))))},async fetch(){return Response.json({status:"SHADOW_ONLY",note:"No public data or trigger."})}};
