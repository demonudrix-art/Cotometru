// Isolated Betano CZ feed diagnostic. Never writes to production odds or emits alerts.
const URL="https://tipbot.cz/api/matches";
const HEALTH="betano_tipbot_shadow_health_v1";
const QUOTES="betano_tipbot_shadow_quotes_v1";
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
 const health=async(status,detail,backoff=0)=>{await db.prepare("INSERT INTO "+HEALTH+" VALUES(1,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail=excluded.detail,backoff_until=excluded.backoff_until").bind(stamp,status,JSON.stringify(detail),backoff,first).run();return {status,...detail};};
 try{
  const res=await fetch(URL,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(!res.ok)return health("HTTP_"+res.status,{},now+(res.status===429||res.status===403?3600000:300000));
  const rows=await res.json();if(!Array.isArray(rows))return health("BAD_SCHEMA",{},now+600000);
  const items=rows.filter(x=>x.sport_label==="Fotbal"&&x.bookmaker_slug==="betano"&&x.result==null&&x.id&&typeof x.home==="string"&&typeof x.away==="string"&&x.home!==x.away&&!/esoccer|e-soccer|virtual|esport/i.test(x.competition||"")&&Date.parse(x.match_datetime)>now&&Date.parse(x.match_datetime)<=now+172800000&&Date.parse(x.last_updated)<=now+5000&&Date.parse(x.last_updated)<Date.parse(x.match_datetime)&&[x.k1,x.kx,x.k2].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1));
  let saved=0,fresh=0;const ages=[];for(let i=0;i<items.length;i+=40){const batch=items.slice(i,i+40).map(x=>{const age=Math.max(0,Math.floor((now-Date.parse(x.last_updated))/1000));ages.push(age);if(age<=300)fresh++;return db.prepare("INSERT OR IGNORE INTO "+QUOTES+" VALUES (?,?,?,?,?,?,?,?,?,?,?)").bind(String(x.id),x.home,x.away,String(x.competition||""),new Date(x.match_datetime).toISOString(),new Date(x.last_updated).toISOString(),stamp,x.k1,x.kx,x.k2,age)});const result=await db.batch(batch);saved+=result.reduce((a,b)=>a+(b.meta?.changes||0),0);}
  return health("SHADOW_ONLY",{region:"CZ",rows:rows.length,matches:new Set(items.map(x=>x.id)).size,saved,fresh5:fresh,minAgeSec:ages.length?Math.min(...ages):null,maxAgeSec:ages.length?Math.max(...ages):null,sourceTime:"row_last_updated_not_per_selection",truncatedPossible:rows.length>=1000});
 }catch(e){return health("FETCH_OR_PARSE_ERROR",{message:String(e.message||e).slice(0,120)},now+300000)}
}
export default {async scheduled(event,env,ctx){ctx.waitUntil(run(env).then(r=>console.log(JSON.stringify(r))))},async fetch(){return Response.json({status:"SHADOW_ONLY",note:"No public data or trigger."})}};
