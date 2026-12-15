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
 if(now-Date.parse(first)>20*60000)return {status:"TRIAL_COMPLETE",first};
 if((previous?.backoff_until||0)>now)return {status:"BACKOFF"};
 const health=async(status,detail,backoff=0)=>{if(status!=="SHADOW_ONLY"){await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,status,detail) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,status=excluded.status,detail=excluded.detail").bind(stamp,status,JSON.stringify(detail)).run();}await db.prepare("INSERT INTO "+HEALTH+" VALUES(1,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail=excluded.detail,backoff_until=excluded.backoff_until").bind(stamp,status,JSON.stringify(detail),backoff,first).run();return {status,...detail};};
 try{
  const res=await fetch(URL,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(!res.ok)return health("HTTP_"+res.status,{},now+(res.status===429||res.status===403?3600000:300000));
  const rows=await res.json();if(!Array.isArray(rows))return health("BAD_SCHEMA",{},now+600000);
  const items=rows.filter(x=>x.sport_label==="Fotbal"&&x.bookmaker_slug==="betano"&&x.result==null&&x.id&&typeof x.home==="string"&&typeof x.away==="string"&&x.home!==x.away&&!/esoccer|e-soccer|virtual|esport/i.test(x.competition||"")&&Date.parse(x.match_datetime)>now&&Date.parse(x.match_datetime)<=now+172800000&&Date.parse(x.last_updated)<=now+5000&&Date.parse(x.last_updated)<Date.parse(x.match_datetime)&&[x.k1,x.kx,x.k2].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1));
  const receipt=new Date().toISOString();
  const priorRows=(await db.prepare("SELECT * FROM "+STATE+" WHERE kickoff_utc>?").bind(stamp).all()).results;
  const prior=new Map(priorRows.map(x=>[x.event_id+"|"+x.kickoff_utc,x]));
  let saved=0,fresh=0,changed=0,unchanged=0,baseline=0,identityRejected=0,regressed=0;const ages=[];
  const unique=new Map(), conflicts=new Set();
  for(const x of items){const key=String(x.id)+"|"+new Date(x.match_datetime).toISOString();const old=unique.get(key);if(old&&[old.home,old.away,old.k1,old.kx,old.k2,old.last_updated].join("|")!==[x.home,x.away,x.k1,x.kx,x.k2,x.last_updated].join("|"))conflicts.add(key);unique.set(key,x);}
  const writes=[];
  for(const [key,x] of unique){
   if(conflicts.has(key)){identityRejected++;continue;}
   const id=String(x.id),kick=new Date(x.match_datetime).toISOString(),source=new Date(x.last_updated).toISOString(),old=prior.get(key);
   if(old&&(old.home!==x.home||old.away!==x.away||old.league!==String(x.competition||""))){identityRejected++;continue;}
   if(old&&source<old.source_utc){regressed++;continue;}
   const age=Math.max(0,Math.floor((Date.parse(receipt)-Date.parse(source))/1000));ages.push(age);if(age<=300)fresh++;
   const priceChanged=!!old&&(old.p1!==x.k1||old.px!==x.kx||old.p2!==x.k2);
   if(!old)baseline++;else if(priceChanged)changed++;else unchanged++;
   writes.push(db.prepare("INSERT OR IGNORE INTO "+QUOTES+" VALUES (?,?,?,?,?,?,?,?,?,?,?)").bind(id,x.home,x.away,String(x.competition||""),kick,source,receipt,x.k1,x.kx,x.k2,age));
   writes.push(db.prepare("INSERT INTO "+STATE+" (event_id,kickoff_utc,home,away,league,p1,px,p2,first_seen_utc,last_seen_utc,source_utc,last_change_observed_utc,change_source_utc,observations) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,1) ON CONFLICT(event_id,kickoff_utc) DO UPDATE SET p1=excluded.p1,px=excluded.px,p2=excluded.p2,last_seen_utc=excluded.last_seen_utc,source_utc=excluded.source_utc,last_change_observed_utc=excluded.last_change_observed_utc,change_source_utc=excluded.change_source_utc,observations=observations+1").bind(id,kick,x.home,x.away,String(x.competition||""),x.k1,x.kx,x.k2,old?.first_seen_utc||receipt,receipt,source,priceChanged?receipt:old?.last_change_observed_utc||null,priceChanged?source:old?.change_source_utc||null));
  }
  for(let i=0;i<writes.length;i+=40){const result=await db.batch(writes.slice(i,i+40));saved+=result.reduce((a,b,j)=>a+(j%2===0?(b.meta?.changes||0):0),0);}
  const detail={region:"CZ",rows:rows.length,matches:baseline+changed+unchanged,saved,baseline,changed,unchanged,identityRejected,regressed,fresh5:fresh,minAgeSec:ages.length?Math.min(...ages):null,maxAgeSec:ages.length?Math.max(...ages):null,sourceTime:"provider_reported_not_verified_poll_time",truncatedPossible:rows.length>=1000};
  await db.prepare("INSERT INTO "+POLL+" (id,last_attempt_utc,last_success_utc,status,rows_count,events_count,changed_count,unchanged_count,detail) VALUES(1,?,?,'OK',?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET last_attempt_utc=excluded.last_attempt_utc,last_success_utc=excluded.last_success_utc,status='OK',rows_count=excluded.rows_count,events_count=excluded.events_count,changed_count=excluded.changed_count,unchanged_count=excluded.unchanged_count,detail=excluded.detail").bind(stamp,receipt,rows.length,detail.matches,changed,unchanged,JSON.stringify(detail)).run();
  const hit=await db.prepare("INSERT OR IGNORE INTO betano_tipbot_detector_hits_v1(event_id,kickoff_utc,home,away,origin_utc,detected_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct) SELECT event_id,kickoff_utc,home,away,origin_utc,last_seen_utc,source_utc,opening1,openingx,opening2,p1,px,p2,drop_pct,rise_pct FROM betano_tipbot_detector_v1 WHERE extreme_shadow=1 AND last_change_observed_utc=last_seen_utc").run();
  detail.shadow_hits_new=hit.meta?.changes||0;
  detail.alerts_enabled=false;
  return health("SHADOW_ONLY",detail);
 }catch(e){return health("FETCH_OR_PARSE_ERROR",{message:String(e.message||e).slice(0,120)},now+300000)}
}
export default {async scheduled(event,env,ctx){ctx.waitUntil(run(env).then(r=>console.log(JSON.stringify(r))))},async fetch(){return Response.json({status:"SHADOW_ONLY",note:"No public data or trigger."})}};
