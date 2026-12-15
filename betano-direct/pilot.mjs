
const SOURCE = "BETANO_RO_DIRECT";
const HOST = "https://ro.betano.com";
const MAX_AGE = 120;
const HORIZON = 48*60*60*1000;
const validId = x => typeof x === "string" && /^[A-Za-z0-9_-]{1,80}$/.test(x);
const validOdd = x => typeof x === "number" && Number.isFinite(x) && x>1 && x<=10000;
function normalize(e, now, day) {
  if (!e || e.sportId !== "FOOT" || !validId(e.id) || !Number.isSafeInteger(e.startTime)
      || e.startTime < day || e.startTime >= day+86400000 || e.startTime<=now || e.startTime>now+HORIZON
      || e.isLive===true || e.live===true) return null;
  let base={id:e.id,ko:e.startTime};
  const markets=(e.markets||[]).filter(m=>m.type==="MRES" && m.typeId===1 && Number(m.handicap||0)===0);
  if (!markets.length) return {...base,state:"NO_1X2",reason:"STANDARD_MRES_MISSING"};
  if (markets.length!==1) return {...base,state:"IDENTITY_REVIEW",reason:"MULTIPLE_MRES"};
  const m=markets[0];
  if (!validId(m.id)) return {...base,state:"IDENTITY_REVIEW",reason:"MARKET_ID"};
  base.market=m.id;
  if (m.suspended===true || m.isSuspended===true || m.isActive===false || m.isAvailable===false || m.status==="SUSPENDED")
    return {...base,state:"SUSPENDED",reason:"SOURCE_EXPLICIT_SUSPENSION"};
  const participants=e.participants;
  if (!Array.isArray(participants)||participants.length!==2||!participants.every(p=>validId(p.id)&&typeof p.name==="string"&&p.name.trim())||participants[0].id===participants[1].id||!validId(e.leagueId))
    return {...base,state:"IDENTITY_REVIEW",reason:"PARTICIPANTS"};
  const s=m.selections;
  if (!Array.isArray(s)||s.length!==3) return {...base,state:"NO_1X2",reason:"INCOMPLETE_SELECTIONS"};
  const vals=["1","X","2"].map(n=>s.filter(x=>x.name===n));
  if (vals.some(x=>x.length!==1)) return {...base,state:"IDENTITY_REVIEW",reason:"SELECTION_LABELS"};
  const [h,x,a]=vals.map(v=>v[0]);
  if (h.teamId!==participants[0].id || a.teamId!==participants[1].id || h.columnIndex!==0 || x.columnIndex!==1 || a.columnIndex!==2 ||
      ![h,x,a].every(v=>validId(v.id))||new Set([h.id,x.id,a.id]).size!==3)
    return {...base,state:"IDENTITY_REVIEW",reason:"SELECTION_SIDE_MAPPING"};
  if ([h,x,a].some(v=>v.suspended===true||v.isSuspended===true||v.isActive===false||v.isAvailable===false))
    return {...base,state:"SUSPENDED",reason:"SELECTION_SUSPENDED"};
  if (![h,x,a].every(v=>validOdd(v.price))) return {...base,state:"NO_1X2",reason:"INVALID_PRICE"};
  return {...base,state:"AVAILABLE",homeId:participants[0].id,awayId:participants[1].id,home:participants[0].name,away:participants[1].name,
    leagueId:e.leagueId,league:e.leagueName||e.leagueDescription||null,region:e.regionName||null,
    br:e.betRadarId&&/^[0-9]+$/.test(String(e.betRadarId))?String(e.betRadarId):null,
    sel1:h.id,selx:x.id,sel2:a.id,p1:h.price,px:x.price,p2:a.price};
}
const stmt=(db,sql,...p)=>db.prepare(sql).bind(...p);
const meta=async(db,key)=>(await stmt(db,"SELECT value FROM betano_meta WHERE key=?",key).first())?.value;
const set=async(db,key,value)=>stmt(db,"INSERT INTO betano_meta(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",key,String(value)).run();
function stateStmt(db,e,t){
 return stmt(db,"INSERT INTO betano_market_state(event_id,kickoff_ms,observed_ms,state,market_id,reason) VALUES(?,?,?,?,?,?) ON CONFLICT(event_id,kickoff_ms) DO UPDATE SET observed_ms=excluded.observed_ms,state=excluded.state,market_id=excluded.market_id,reason=excluded.reason WHERE excluded.observed_ms>=betano_market_state.observed_ms",e.id,e.ko,t,e.state,e.market??null,e.reason??null);
}
function ingestStatements(db,e,t,run,date,age){
 if(e.state!=="AVAILABLE"){
   let a=[stateStmt(db,e,t)];
   if(e.state==="IDENTITY_REVIEW")a.push(stmt(db,"UPDATE betano_fixture SET quality='IDENTITY_REVIEW' WHERE event_id=? AND kickoff_ms=? AND last_seen_ms<=?",e.id,e.ko,t));
   return {a,idx:-1};
 }
 const a=[];
 // Record conflicting identity before the upsert, without replacing identity or opening.
 a.push(stmt(db,"INSERT INTO betano_identity_rejections(event_id,kickoff_ms,observed_ms,reason,details) SELECT event_id,kickoff_ms,?,'IDENTITY_CHANGED',? FROM betano_fixture WHERE event_id=? AND kickoff_ms=? AND quality='FIRST_OBSERVED' AND (home_id<>? OR away_id<>? OR market_id<>? OR sel_home<>? OR sel_draw<>? OR sel_away<>? OR league_id<>? OR (br_id IS NOT NULL AND ? IS NOT NULL AND br_id<>?))",t,JSON.stringify({homeId:e.homeId,awayId:e.awayId,marketId:e.market,br:e.br}),e.id,e.ko,e.homeId,e.awayId,e.market,e.sel1,e.selx,e.sel2,e.leagueId,e.br,e.br));
 a.push(stmt(db,"INSERT INTO betano_fixture(event_id,kickoff_ms,home_id,away_id,home,away,league_id,league,region,br_id,market_id,sel_home,sel_draw,sel_away,first_seen_ms,last_seen_ms) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(event_id,kickoff_ms) DO UPDATE SET last_seen_ms=MAX(betano_fixture.last_seen_ms,excluded.last_seen_ms),quality=CASE WHEN betano_fixture.home_id<>excluded.home_id OR betano_fixture.away_id<>excluded.away_id OR betano_fixture.market_id<>excluded.market_id OR betano_fixture.sel_home<>excluded.sel_home OR betano_fixture.sel_draw<>excluded.sel_draw OR betano_fixture.sel_away<>excluded.sel_away OR betano_fixture.league_id<>excluded.league_id OR (betano_fixture.br_id IS NOT NULL AND excluded.br_id IS NOT NULL AND betano_fixture.br_id<>excluded.br_id) THEN 'IDENTITY_REVIEW' ELSE betano_fixture.quality END",e.id,e.ko,e.homeId,e.awayId,e.home,e.away,e.leagueId,e.league,e.region,e.br,e.market,e.sel1,e.selx,e.sel2,t,t));
 // Store only changes; triggers lock baseline, store first detection and held virtual ticket.
 a.push(stmt(db,"INSERT INTO betano_quotes(event_id,kickoff_ms,observed_ms,run_id,market_id,p1,px,p2,source_date_ms,cache_age_sec) SELECT ?,?,?,?,?,?,?,?,?,? WHERE EXISTS(SELECT 1 FROM betano_fixture WHERE event_id=? AND kickoff_ms=? AND quality='FIRST_OBSERVED' AND market_id=?) AND NOT EXISTS(SELECT 1 FROM betano_current WHERE event_id=? AND kickoff_ms=? AND (observed_ms>=? OR (p1=? AND px=? AND p2=?)))",e.id,e.ko,t,run,e.market,e.p1,e.px,e.p2,date,age,e.id,e.ko,e.market,e.id,e.ko,t,e.p1,e.px,e.p2));
 a.push(stmt(db,"UPDATE betano_current SET observed_ms=?,source_date_ms=?,cache_age_sec=? WHERE event_id=? AND kickoff_ms=? AND market_id=? AND observed_ms<? AND p1=? AND px=? AND p2=? AND EXISTS(SELECT 1 FROM betano_fixture WHERE event_id=? AND kickoff_ms=? AND quality='FIRST_OBSERVED')",t,date,age,e.id,e.ko,e.market,t,e.p1,e.px,e.p2,e.id,e.ko));
 a.push(stmt(db,"INSERT INTO betano_market_state(event_id,kickoff_ms,observed_ms,state,market_id,reason) SELECT event_id,kickoff_ms,?,CASE WHEN quality='FIRST_OBSERVED' THEN 'AVAILABLE' ELSE 'IDENTITY_REVIEW' END,market_id,CASE WHEN quality='FIRST_OBSERVED' THEN NULL ELSE 'IDENTITY_CHANGED' END FROM betano_fixture WHERE event_id=? AND kickoff_ms=? ON CONFLICT(event_id,kickoff_ms) DO UPDATE SET observed_ms=excluded.observed_ms,state=excluded.state,market_id=excluded.market_id,reason=excluded.reason WHERE excluded.observed_ms>=betano_market_state.observed_ms",t,e.id,e.ko));
 return {a,idx:2};
}

/** Only provider-approved server-to-server configuration, never browser session cookies. */
function licensedRestConfig(env){
 const raw=String(env.BETANO_REST_URL||"");
 if(!raw)throw Error("LICENSED_REST_URL_MISSING");
 let u;try{u=new URL(raw)}catch{throw Error("LICENSED_REST_URL_INVALID")}
 if(u.protocol!=="https:"||u.username||u.password||u.hash||u.search)throw Error("LICENSED_REST_URL_INVALID");
 if(env.BETANO_REST_SCHEMA!=="CALENDAR_V1")throw Error("LICENSED_REST_SCHEMA_UNVERIFIED");
 const mode=String(env.BETANO_REST_AUTH_MODE||"");
 if(!["none","authorization","api-key"].includes(mode))throw Error("LICENSED_REST_AUTH_MODE_MISSING");
 const headers={Accept:"application/json"};
 if(mode!=="none"){
  const credential=String(env.BETANO_REST_CREDENTIAL||"");
  if(!credential||/[\r\n]/.test(credential))throw Error("LICENSED_REST_CREDENTIAL_MISSING_OR_INVALID");
  if(mode==="authorization")headers.Authorization=credential;
  else {
   const name=String(env.BETANO_REST_API_KEY_HEADER||"");
   if(!/^[A-Za-z0-9-]{1,60}$/.test(name)||/^(cookie|set-cookie|host|origin|referer|user-agent|authorization|sec-.*|cf-.*)$/i.test(name))throw Error("LICENSED_API_KEY_HEADER_INVALID");
   headers[name]=credential;
  }
 }
 return {url:u.href,headers};
}
function calendarUrl(config,day){
 const u=new URL(config.url);
 u.searchParams.set("timeZoneId","UTC");u.searchParams.set("day",String(day));u.searchParams.set("sort","Leagues");
 return u.href;
}
/** Distinguish receipt time from HTTP cache freshness; unknown is not fresh. */
function responseFreshness(headers,receivedMs){
 const ageRaw=headers.get("Age");
 const age=ageRaw!==null&&/^\d+$/.test(ageRaw)?Number(ageRaw):null;
 if(ageRaw!==null&&(age===null||!Number.isSafeInteger(age)))throw Error("CACHE_AGE_INVALID");
 const parsed=Date.parse(headers.get("Date")||"");
 const date=Number.isFinite(parsed)?parsed:null;
 if(date!==null&&date>receivedMs+5000)throw Error("SOURCE_CLOCK_SKEW");
 if(age===null&&date===null)throw Error("SOURCE_FRESHNESS_UNVERIFIED");
 const effectiveAge=Math.max(age??0,date===null?0:Math.ceil(Math.max(0,receivedMs-date)/1000));
 if(effectiveAge>MAX_AGE)throw Error("CACHE_TOO_OLD");
 const sourceDate=date===null?receivedMs-effectiveAge*1000:Math.min(date,receivedMs-effectiveAge*1000);
 return {date:sourceDate,age:effectiveAge};
}
async function recordHttpDiagnostic(db,run,day,res){
 const safe={};
 for(const k of ["cf-ray","cf-mitigated","content-type","retry-after","age","date","last-modified","etag","cache-control","cf-cache-status"]){
  const v=res.headers.get(k);if(v)safe[k]=v.slice(0,200);
 }
 await stmt(db,"INSERT OR REPLACE INTO betano_http_diagnostics_v1(run_id,day_ms,checked_ms,http_status,headers_json) VALUES(?,?,?,?,?)",run,day,Date.now(),res.status,JSON.stringify(safe)).run();
}

async function collect(env){
 const db=env.BETANO_DB, now=Date.now();
 if(await meta(db,"collection_enabled")!=="1")return;
 if(Number(await meta(db,"cooldown_until")||0)>now)return;
 const expiry=now+120000,run=crypto.randomUUID();
 let lock=await stmt(db,"UPDATE betano_meta SET value=? WHERE key='lease_until' AND CAST(value AS INTEGER)<?",String(expiry),now).run();
 if(lock.meta?.changes!==1)return;
 let pages=0,seen=0,valid=0,changed=0,maxAge=null,err=[],blocked=false;
 try{
  await stmt(db,"UPDATE betano_runs SET status='ERROR',completed_ms=?,error='LEASE_EXPIRED' WHERE status='RUNNING' AND started_ms<?",now,now-120000).run();
  await stmt(db,"INSERT INTO betano_runs(run_id,started_ms,status) VALUES(?,?,'RUNNING')",run,now).run();
  let config;try{config=licensedRestConfig(env)}catch(e){blocked=true;err.push(e.message);await set(db,"collection_enabled","0");return;}
  let day0=Math.floor(now/86400000)*86400000;
  for(let i=0;i<3;i++){
   let day=day0+i*86400000;
   try{
    let url=calendarUrl(config,day);
    let res=await fetch(url,{headers:config.headers,redirect:"manual",signal:AbortSignal.timeout(12000)});
    await recordHttpDiagnostic(db,run,day,res);
    if([401,403,429,503].includes(res.status)){
     let ra=res.headers.get("Retry-After"),sec=ra&&/^\d+$/.test(ra)?Number(ra):Math.ceil((Date.parse(ra||"")-Date.now())/1000);
     await set(db,"cooldown_until",Date.now()+Math.max([401,403].includes(res.status)?86400:900,Number.isFinite(sec)?sec:0)*1000);
     if([401,403].includes(res.status))await set(db,"collection_enabled","0");
     blocked=true;err.push("HTTP_"+res.status);break;
    }
    if(!res.ok)throw Error("HTTP_"+res.status);
    if(!(res.headers.get("content-type")||"").toLowerCase().includes("json"))throw Error("NOT_JSON");
    let payload=await res.json(),t=Date.now();
    const {date,age}=responseFreshness(res.headers,t);
    maxAge=maxAge===null?age:Math.max(maxAge,age);
    if(!Array.isArray(payload?.data?.blocks))throw Error("SCHEMA_BLOCKS");
    let entries=payload.data.blocks.flatMap(b=>Array.isArray(b.events)?b.events:[]);
    let uniq=new Map(), conflicts=new Set();
    for(let raw of entries){let e=normalize(raw,t,day);if(!e)continue;let key=e.id+":"+e.ko;let prev=uniq.get(key);if(prev&&JSON.stringify(prev)!==JSON.stringify(e))conflicts.add(key);else uniq.set(key,e);}
    for(let k of conflicts){let e=uniq.get(k);uniq.set(k,{id:e.id,ko:e.ko,market:e.market,state:"IDENTITY_REVIEW",reason:"CONFLICTING_DUPLICATE"});}
    let rows=[...uniq.values()];
    seen+=rows.length;valid+=rows.filter(e=>e.state==="AVAILABLE").length;
    for(let j=0;j<rows.length;j+=15){let batch=[],quoteIdx=[];for(let e of rows.slice(j,j+15)){let a=ingestStatements(db,e,t,run,date,age);if(a.idx>=0)quoteIdx.push(batch.length+a.idx);batch.push(...a.a);}
     if(batch.length){let results=await db.batch(batch);changed+=quoteIdx.reduce((n,k)=>n+Number(results[k]?.meta?.changes||0),0);}
    }
    await stmt(db,"UPDATE betano_market_state SET observed_ms=?,state='NOT_OBSERVED',reason='ABSENT_FROM_SUCCESSFUL_CALENDAR' WHERE kickoff_ms>=? AND kickoff_ms<? AND kickoff_ms>? AND kickoff_ms<=? AND observed_ms<?",t,day,day+86400000,t,t+HORIZON,t).run();
    pages++;
   }catch(e){let m=String(e?.message||"");err.push(/^(HTTP_\d+|NOT_JSON|SCHEMA_BLOCKS|CACHE_TOO_OLD|CACHE_AGE_INVALID|SOURCE_CLOCK_SKEW|SOURCE_FRESHNESS_UNVERIFIED)$/.test(m)?m:"COLLECT_PAGE_ERROR");}
  }
 }catch(e){err.push(String(e?.message||e).slice(0,100));}
 finally{
  changed=Number((await stmt(db,"SELECT COUNT(*) n FROM betano_quotes WHERE run_id=?",run).first())?.n||0);
  let status=blocked?(pages?"PARTIAL":"BLOCKED"):err.length?(pages?"PARTIAL":"ERROR"):pages===3&&valid>0?"OK":"PARTIAL";
  await stmt(db,"UPDATE betano_runs SET completed_ms=?,status=?,pages_ok=?,events_seen=?,quotes_valid=?,quotes_changed=?,cache_age_sec=?,error=? WHERE run_id=?",Date.now(),status,pages,seen,valid,changed,maxAge,err.join("|")||null,run).run();
  await stmt(db,"UPDATE betano_meta SET value='0' WHERE key='lease_until' AND value=?",String(expiry)).run();
 }
}

async function monitor(env,scheduledMs){
 const db=env.BETANO_DB,now=Date.now(),slot=Math.floor(scheduledMs/60000)*60000;
 const h=await db.prepare("SELECT * FROM betano_feed_health_v1").first();
 const status=h?.status||"MISSING";
 if(Math.floor(slot/60000)%2===0){
  await stmt(db,"INSERT OR IGNORE INTO betano_guardian_v1(slot_ms,checked_ms,status,details) VALUES(?,?,?,?)",slot,now,status,JSON.stringify(h||{})).run();
 }
 if(Math.floor(slot/60000)%5===0){
  const archive=stmt(db,"INSERT OR IGNORE INTO betano_top3_archive_v1(slot_ms,rank,event_id,kickoff_ms,source,payload) SELECT ?,rank,event_id,kickoff_ms,source,json_object('source',source,'rank',rank,'eventId',event_id,'kickoffMs',kickoff_ms,'home',home,'away',away,'side',side,'baselineMs',baseline,'capturedMs',captured_ms,'confirmedMs',confirmed_ms,'o1',o1,'ox',ox,'o2',o2,'p1',p1,'px',px,'p2',p2,'progress',progress,'inversionAmplitudePp',inversion_amplitude_pp) FROM betano_rank_live_v1 WHERE NOT EXISTS(SELECT 1 FROM betano_top3_archive_runs_v1 WHERE slot_ms=?)",slot,slot);
  const marker=stmt(db,"INSERT OR IGNORE INTO betano_top3_archive_runs_v1(slot_ms,checked_ms,status,archived_count) SELECT ?,?,?,COUNT(*) FROM betano_top3_archive_v1 WHERE slot_ms=?",slot,now,status,slot);
  await db.batch([archive,marker]);
 }
}
// The direct REST collector and the browser receiver are independent transports.
// A historical REST error is not evidence of a current browser/source rejection.
function browserTransportHealth(last,recent,now=Date.now()){
 const collectorStatus=!last?"NO_RECEIPTS":now-last.accepted_ms>120000?"STALE_RECEIPT":now-last.source_date_ms>120000?"STALE_SOURCE":"SHADOW_RECEIVING";
 return {mode:"SHADOW_BROWSER_CAPTURE",transport:"PLAYWRIGHT",requestedCadenceMs:1000,verifiedCadence:false,collectorStatus,
  upstreamAccess:last?"LAST_RECEIPT_ACCEPTED":"UNVERIFIED",lastReceipt:last??null,recentReceipts:recent?.receipts??0,recentDays:recent?.days??0,
  detectorEnabled:false,alertsEnabled:false};
}
async function readOnly(req,env){
 if(req.method!=="GET")return new Response("Method not allowed",{status:405});
 const db=env.BETANO_DB,u=new URL(req.url),p=u.pathname;
 const result=async(q)=> (await q.all()).results||[];
 let h=await db.prepare("SELECT * FROM betano_feed_health_v1").first();
 let base={source:SOURCE,mode:"SHADOW",health:h||{status:"MISSING"},alertsEnabled:false};
 let data;
 if(p==="/v1/status"){
  let configStatus="CONFIGURED";try{licensedRestConfig(env)}catch(e){configStatus=String(e.message);}
  const captureAudit=await db.prepare("SELECT COUNT(*) complete_captures,COALESCE(SUM(staged_events),0) staged_events,COALESCE(SUM(staged_valid),0) staged_valid,MAX(imported_ms) latest_import_ms FROM betano_capture_audit_v1 WHERE status='COMPLETE_OFFLINE_CAPTURE'").first();
  const lastBrowser=await db.prepare("SELECT received_ms,accepted_ms,source_date_ms,cache_age_sec,event_count,valid_count FROM betano_browser_receipts_v1 ORDER BY accepted_ms DESC LIMIT 1").first();
  const recentBrowser=await stmt(db,"SELECT COUNT(*) receipts,COUNT(DISTINCT day_ms) days FROM betano_browser_receipts_v1 WHERE accepted_ms>=?",Date.now()-60000).first();
  const browserTransport=browserTransportHealth(lastBrowser,recentBrowser);
  const directReadiness=await db.prepare("SELECT * FROM betano_release_readiness_v1").first();
  const directEnabled=(await meta(db,"collection_enabled"))==="1";
  data={...base,readiness:directReadiness,readinessScope:"LEGACY_DIRECT_REST",preferredTransport:"PLAYWRIGHT",collectorStatus:browserTransport.collectorStatus,summary:await db.prepare("SELECT * FROM betano_financial_summary").first(),fixtureCount:(await db.prepare("SELECT COUNT(*) n FROM betano_fixture").first()).n,transport:{transport:"DIRECT_REST",configStatus,collectionEnabled:directEnabled,collectorStatus:directEnabled?(directReadiness?.collector_gate??"UNVERIFIED"):"DISABLED",lastHistoricalError:directReadiness?.last_run_error??null,lastHistoricalErrorAt:directReadiness?.last_run_ms??null,cadenceSeconds:60,maxResponseAgeSeconds:MAX_AGE,alertsEnabled:false},captureAudit,browserTransport};
 }
 else if(p==="/v1/top3")data={...base,items:await result(db.prepare("SELECT * FROM betano_rank_live_v1"))};
 else if(p==="/v1/radar")data={...base,items:await result(db.prepare("SELECT d.*,f.home,f.away,f.league,t.status ticket_status,t.odds,t.stake_bani,t.payout_bani FROM betano_detections d JOIN betano_fixture f USING(event_id,kickoff_ms) JOIN betano_virtual_tickets t USING(event_id,kickoff_ms) ORDER BY d.detected_ms DESC LIMIT 100"))};
 else if(p==="/v1/archive"){
  const before=Number(u.searchParams.get("beforeMs")||Date.now()+1),id=u.searchParams.get("beforeId"),koText=u.searchParams.get("beforeKickoffMs"),ko=Number(koText);
  if(!Number.isSafeInteger(before)||before<=0||(id!==null&&(!validId(id)||koText===null||!Number.isSafeInteger(ko)||ko<=0))||(id===null&&koText!==null))return new Response("Invalid cursor",{status:400});
  const rows=await result(stmt(db,"SELECT d.*,f.home,f.away,f.league,t.status ticket_status,t.odds,t.stake_bani,t.payout_bani,t.settled_ms,t.result_version,r.home90,r.away90 FROM betano_detections d JOIN betano_fixture f USING(event_id,kickoff_ms) JOIN betano_virtual_tickets t USING(event_id,kickoff_ms) LEFT JOIN betano_results r ON r.event_id=t.event_id AND r.kickoff_ms=t.kickoff_ms AND r.result_version=t.result_version WHERE d.detected_ms<? OR (d.detected_ms=? AND ? IS NOT NULL AND (d.event_id>? OR (d.event_id=? AND d.kickoff_ms>?))) ORDER BY d.detected_ms DESC,d.event_id,d.kickoff_ms LIMIT 101",before,before,id,id,id,ko));
  const items=rows.slice(0,100),last=items.at(-1),nextCursor=rows.length>100?{beforeMs:last.detected_ms,beforeId:last.event_id,beforeKickoffMs:last.kickoff_ms}:null;
  data={...base,items,nextCursor};
 }
 else if(p==="/v1/financial")data={...base,summary:await db.prepare("SELECT * FROM betano_financial_summary").first()};
 else if(p==="/v1/match"){
  let id=u.searchParams.get("id"),ko=Number(u.searchParams.get("kickoffMs"));
  if(!validId(id)||!Number.isSafeInteger(ko)||ko<=0)return new Response("Invalid identity",{status:400});
  let f=await stmt(db,"SELECT * FROM betano_fixture WHERE event_id=? AND kickoff_ms=?",id,ko).first();
  if(!f)return new Response("Not found",{status:404});
  let before=Number(u.searchParams.get("beforeMs")||ko);
  if(!Number.isSafeInteger(before)||before<=0)return new Response("Invalid cursor",{status:400});
  let quotes=await result(stmt(db,"SELECT observed_ms,p1,px,p2,source_date_ms,cache_age_sec FROM betano_quotes WHERE event_id=? AND kickoff_ms=? AND observed_ms<? ORDER BY observed_ms DESC LIMIT 1001",id,ko,before));
  const more=quotes.length>1000;quotes=quotes.slice(0,1000);let cursor=more?quotes.at(-1)?.observed_ms:null;quotes.reverse();
  data={...base,fixture:f,opening:await stmt(db,"SELECT * FROM betano_openings WHERE event_id=? AND kickoff_ms=?",id,ko).first(),current:await stmt(db,"SELECT * FROM betano_current WHERE event_id=? AND kickoff_ms=?",id,ko).first(),marketState:await stmt(db,"SELECT * FROM betano_market_state WHERE event_id=? AND kickoff_ms=?",id,ko).first(),detection:await stmt(db,"SELECT * FROM betano_detections WHERE event_id=? AND kickoff_ms=?",id,ko).first(),ticket:await stmt(db,"SELECT * FROM betano_virtual_tickets WHERE event_id=? AND kickoff_ms=?",id,ko).first(),quotes,nextBeforeMs:cursor};
 }else return new Response("Not found",{status:404});
 return Response.json(data,{headers:{"Cache-Control":"no-store"}});
}

export {normalize,licensedRestConfig,calendarUrl,ingestStatements,responseFreshness,browserTransportHealth};
export default {
 async scheduled(controller,env,ctx){ctx.waitUntil((async()=>{try{await collect(env);}finally{await monitor(env,controller.scheduledTime);}})());},
 async fetch(req,env){return readOnly(req,env);}
};
