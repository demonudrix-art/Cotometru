import {fixture,identityConflict,opening,normalize,analyze,sameOpening,validId,isOdds} from "./core.mjs";
const ROOT="https://oddsplot.com/api";
const clock=()=>Math.floor(Date.now()/1000);
const stmt=(db,s,...p)=>db.prepare(s).bind(...p);
const one=(db,s,...p)=>stmt(db,s,...p).first();
const many=async(db,s,...p)=>(await stmt(db,s,...p).all()).results||[];
const exec=(db,s,...p)=>stmt(db,s,...p).run();
const msg=e=>String(e?.message||e).slice(0,180);
const dateRO=t=>new Intl.DateTimeFormat("sv-SE",{timeZone:"Europe/Bucharest",year:"numeric",month:"2-digit",day:"2-digit"}).format(new Date(t*1000));
const norm=s=>String(s||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[^a-z0-9]/g,"");
function priorityOf(m,refs){
 return refs.some(r=>r.kickoff===m.kickoff&&norm(r.fixture)===norm(m.home+" "+m.away))?100:0;
}
async function request(path,env,fetcher,now){
 if(env.SOURCE_APPROVED!=="1")throw Error("SOURCE_APPROVAL_REQUIRED");
 const db=env.EXTERNAL_DB;
 const c=await one(db,"SELECT value FROM external_meta WHERE key='source_cooldown'");
 const r=await one(db,"SELECT value FROM external_retro_meta WHERE key='cooldown'");
 if(Math.max(Number(c?.value||0),Number(r?.value||0))>now)throw Error("SOURCE_COOLDOWN");
 const res=await fetcher(ROOT+path,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
 if(res.status===429||res.status===503){
  const raw=res.headers.get("Retry-After"),s=raw&&/^\d+$/.test(raw)?Number(raw):Math.ceil((Date.parse(raw||"")-Date.now())/1000);
  await exec(db,"INSERT INTO external_retro_meta VALUES('cooldown',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",String(now+Math.max(900,Number.isFinite(s)?s:1800)));
  throw Error("SOURCE_COOLDOWN");
 }
 if(!res.ok)throw Error("SOURCE_HTTP_"+res.status);
 return res.json();
}
async function addFixture(db,m,priority=0){
 if(m.status!=="FINISHED"||m.live)return false;
 const old=await one(db,"SELECT * FROM external_retro_fixtures WHERE match_id=?",m.id);
 if(identityConflict(old,m)){
  await exec(db,"UPDATE external_retro_fixtures SET scan_status='IDENTITY_REVIEW',error='FIXTURE_IDENTITY_CHANGED' WHERE match_id=?",m.id);
  return false;
 }
 await exec(db,"INSERT INTO external_retro_fixtures(match_id,home_id,away_id,home,away,league,kickoff,status,priority) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(match_id) DO UPDATE SET priority=MAX(priority,excluded.priority)",m.id,m.homeId,m.awayId,m.home,m.away,m.league,m.kickoff,m.status,priority);
 return true;
}
async function catalog(db,env,day,now,fetcher){
 const d=await request("/matches?date="+day.day+"&tz=Europe%2FBucharest&lang=en&per_page=200&page="+day.page,env,fetcher,now);
 if(!Array.isArray(d.matches)||Number(d.page)!==day.page||!Number.isSafeInteger(Number(d.total_pages)))throw Error("CATALOG_SCHEMA");
 const refs=await many(db,"SELECT * FROM external_retro_sb_reference WHERE kickoff BETWEEN ? AND ?",now-200*86400,now);
 let accepted=0,invalid=0;
 for(const raw of d.matches){
  try{const m=fixture(raw);if(dateRO(m.kickoff)!==day.day||m.kickoff>=now)throw Error("CATALOG_DATE");if(await addFixture(db,m,priorityOf(m,refs)+day.priority))accepted++;}
  catch{invalid++;}
 }
 const pages=Number(d.total_pages);
 const state=Number(d.total)===0?"EMPTY_SOURCE":day.page>=pages?"CATALOG_DONE":"PENDING";
 await exec(db,"UPDATE external_retro_days SET page=?,pages=?,source_total=?,status=?,checked_at=?,error=NULL WHERE day=?",state==="PENDING"?day.page+1:day.page,pages,Number(d.total),state,now,day.day);
 return {day:day.day,page:day.page,accepted,invalid,status:state};
}
async function summarize(db,env,event,now,fetcher){
 const d=await request("/matches/"+encodeURIComponent(event.match_id)+"/odds-summary",env,fetcher,now);
 if(d.match_id!==event.match_id||!Array.isArray(d.bookmakers))throw Error("SUMMARY_IDENTITY");
 let count=0;
 for(const b of d.bookmakers){
  let o;try{o=opening(b,event.kickoff,now)}catch{continue}
  const cur=[b.x12?.current?.["1"],b.x12?.current?.["X"],b.x12?.current?.["2"]];
  // Closing movement is only a queue hint. No valid series is excluded on that basis.
  const amp=cur.every(isOdds)?Math.max(...cur.map((v,i)=>Math.abs(v/o.v[i]-1))):0;
  const priority=event.priority+Math.min(50,Math.floor(amp*20));
  await exec(db,"INSERT OR IGNORE INTO external_retro_series(match_id,operator_id,operator,opening_ts,p1,px,p2,priority) VALUES(?,?,?,?,?,?,?,?)",event.match_id,o.operatorId,o.name,o.t,...o.v,priority);
  count++;
 }
 await exec(db,"UPDATE external_retro_fixtures SET scan_status=?,checked_at=?,error=NULL WHERE match_id=?",count?"QUEUED":"NO_VALID_OPENING",now,event.match_id);
 return count;
}
export async function inspectSeries(env,j,now,fetcher=fetch){
 const db=env.EXTERNAL_DB;
 const event=await one(db,"SELECT * FROM external_retro_fixtures WHERE match_id=?",j.match_id);
 if(!event||event.kickoff>=now||event.status!=="FINISHED"||event.scan_status==="IDENTITY_REVIEW")throw Error("INVALID_RETRO_FIXTURE");
 const url="/matches/"+encodeURIComponent(j.match_id)+"/odds?b="+j.operator_id+"&all=1";
 const d=await request(url,env,fetcher,now);
 const rows=normalize(d,j.match_id,j.operator_id,event.kickoff,now);
 const o={t:j.opening_ts,v:[j.p1,j.px,j.p2]};
 const a=analyze(o,rows,event.kickoff,now);
 if(!a.hit){
  await exec(db,"UPDATE external_retro_series SET status=?,checked_at=?,captures=?,error=NULL WHERE match_id=? AND operator_id=?",a.state,now,rows.length,j.match_id,j.operator_id);
  return {state:a.state,points:rows.length};
 }
 if(rows.length>15000)throw Error("HISTORY_SIZE_REVIEW");
 const raw=await request("/matches/"+encodeURIComponent(j.match_id),env,fetcher,now);
 const m=fixture(raw);
 if(identityConflict(event,m)||m.status!=="FINISHED"||raw.finished!==true)throw Error("IDENTITY_REVIEW");
 const existing=await one(db,"SELECT * FROM external_events WHERE match_id=?",m.id);
 if(identityConflict(existing,m)||existing?.quarantine)throw Error("IDENTITY_REVIEW");
 const lock=await one(db,"SELECT * FROM external_openings WHERE match_id=? AND operator_id=?",m.id,j.operator_id);
 if(lock&&!sameOpening(lock,o))throw Error("OPENING_CHANGED");
 const old=await one(db,"SELECT * FROM external_detections WHERE match_id=? AND operator_id=?",m.id,j.operator_id);
 const side=a.side===0?"HOME":"AWAY";
 if(old&&(old.first_hit!==a.hit.t||old.side!==side||old.quality!=="VERIFIED_HISTORY"))throw Error("HISTORY_REVISED");
 const prior=await many(db,"SELECT captured_at,p1,px,p2 FROM external_quotes WHERE match_id=? AND operator_id=?",m.id,j.operator_id);
 const current=new Map(rows.map(x=>[x.t,x.v]));
 for(const p of prior)if(!current.has(p.captured_at)||![p.p1,p.px,p.p2].every((v,i)=>Math.abs(v-current.get(p.captured_at)[i])<1e-8))throw Error("HISTORY_REVISED");
 const digest=Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(JSON.stringify(rows))))).map(b=>b.toString(16).padStart(2,"0")).join("");
 const score=typeof raw.latest_score==="string"?raw.latest_score.match(/^(\d{1,2})\s*:\s*(\d{1,2})$/):null;
 // Existing live evidence is never overwritten. Only insert new finished fixtures.
 await db.batch([
  stmt(db,"INSERT OR IGNORE INTO external_events(match_id,home_id,away_id,home,away,league,kickoff,first_seen,last_seen,status,result_home,result_away,result_source) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",m.id,m.homeId,m.awayId,m.home,m.away,m.league,m.kickoff,now,now,"FINISHED",score?Number(score[1]):null,score?Number(score[2]):null,score?"ODDSPLOT_FINAL_SCORE_90MIN_UNVERIFIED":null),
  stmt(db,"INSERT OR IGNORE INTO external_operators VALUES(?,?,?,?)",j.operator_id,j.operator,now,now),
  stmt(db,"INSERT OR IGNORE INTO external_openings VALUES(?,?,?,?,?,?,?)",m.id,j.operator_id,o.t,...o.v,now)
 ]);
 const known=new Set(prior.map(x=>x.captured_at));
 const pending=rows.filter(x=>!known.has(x.t));
 for(let i=0;i<pending.length;i+=75)await db.batch(pending.slice(i,i+75).map(r=>stmt(db,"INSERT OR IGNORE INTO external_quotes VALUES(?,?,?,?,?,?,?)",m.id,j.operator_id,r.t,...r.v,now)));
 // Publish the verified detection and provenance together, after evidence is durable.
 await db.batch([
  stmt(db,"INSERT OR IGNORE INTO external_detections VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",m.id,j.operator_id,a.hit.t,now,side,...a.hit.v,a.state,a.peak?.v[a.side]??null,a.last.v[a.side],a.last.t,"VERIFIED_HISTORY"),
  stmt(db,"INSERT OR IGNORE INTO external_retro_cases VALUES(?,?,?,?,?,?,?,?,?,?)",m.id,j.operator_id,now,a.hit.t,ROOT+url,digest,rows.length,a.last.t,a.complete?1:0,"RETROSPECTIVE"),
  stmt(db,"UPDATE external_retro_series SET status='EXTREME',checked_at=?,captures=?,error=NULL WHERE match_id=? AND operator_id=?",now,rows.length,m.id,j.operator_id)
 ]);
 return {state:"EXTREME",points:rows.length,match_id:m.id,operator:j.operator,first_hit:a.hit.t,side,fingerprint:a.state};
}
async function fail(db,table,j,error,now){
 const series=table==="external_retro_series",terminal=["IDENTITY_REVIEW","HISTORY_REVISED","OPENING_CHANGED","CONFLICTING_TIMESTAMP","HISTORY_SIZE_REVIEW"].includes(error);
 await exec(db,"UPDATE "+table+" SET "+(series?"status":"scan_status")+"=?,attempts=attempts+1,next_due=?,error=?,checked_at=? WHERE match_id=?"+(series?" AND operator_id=?":""),terminal?error:j.attempts>=2?"FAILED":"PENDING",now+Math.min(86400,900*2**Math.min(j.attempts||0,5)),error,now,j.match_id,...(series?[j.operator_id]:[]));
}

// Focused mode: only recorded Top Movers source lists qualify. No historical catalog or broad summaries.
export async function seedMoverJobs(db,now){
 const lists=await many(db,"SELECT operator_id,operator,source_ts,rows_json FROM external_top_movers_snapshots WHERE source_ts<=? ORDER BY source_ts",now);
 let accepted=0;
 for(const s of lists){
  let rows;try{rows=JSON.parse(s.rows_json)}catch{continue}
  if(!Array.isArray(rows)||!Number.isSafeInteger(s.operator_id)||s.operator_id<1)continue;
  for(const r of rows){
   if(!validId(r.match_id)||!Number.isSafeInteger(r.kickoff)||r.kickoff<=0||typeof r.home!=="string"||typeof r.away!=="string")continue;
   const deltas=[r.delta1,r.deltax,r.delta2];
   if(!deltas.every(v=>typeof v==="number"&&Number.isFinite(v)))continue;
   const amp=Math.max(...deltas.map(Math.abs));if(amp<=80)continue;
   const old=await one(db,"SELECT * FROM external_retro_mover_jobs WHERE match_id=? AND operator_id=?",r.match_id,s.operator_id);
   if(old&&(old.kickoff!==r.kickoff||norm(old.home)!==norm(r.home)||norm(old.away)!==norm(r.away))){
    await exec(db,"UPDATE external_retro_mover_jobs SET status='IDENTITY_REVIEW',error='SNAPSHOT_FIXTURE_CHANGED' WHERE match_id=? AND operator_id=?",r.match_id,s.operator_id);continue;
   }
   await exec(db,"INSERT INTO external_retro_mover_jobs(match_id,operator_id,operator,kickoff,home,away,first_source_ts,last_source_ts,max_deviation,next_due) VALUES(?,?,?,?,?,?,?,?,?,?) ON CONFLICT(match_id,operator_id) DO UPDATE SET first_source_ts=MIN(first_source_ts,excluded.first_source_ts),last_source_ts=MAX(last_source_ts,excluded.last_source_ts),max_deviation=MAX(max_deviation,excluded.max_deviation)",r.match_id,s.operator_id,s.operator,r.kickoff,r.home,r.away,s.source_ts,s.source_ts,amp,r.status==="FINISHED"?now:r.kickoff+7200);
   accepted++;
  }
 }
 return accepted;
}
async function inspectMover(env,j,now,fetcher){
 const db=env.EXTERNAL_DB;
 const raw=await request("/matches/"+encodeURIComponent(j.match_id),env,fetcher,now),m=fixture(raw);
 if(m.id!==j.match_id||m.kickoff!==j.kickoff||norm(m.home)!==norm(j.home)||norm(m.away)!==norm(j.away))throw Error("IDENTITY_REVIEW");
 if(["CANCELLED","CANCELED","POSTPONED","ABANDONED"].includes(m.status))return "EXCLUDED_"+m.status;
 if(m.status!=="FINISHED"||raw.finished!==true||m.live){
  await exec(db,"UPDATE external_retro_mover_jobs SET next_due=?,checked_at=? WHERE match_id=? AND operator_id=?",now+3600,now,j.match_id,j.operator_id);
  return "WAIT_FINISHED";
 }
 if(!await addFixture(db,m,0))throw Error("IDENTITY_REVIEW");
 const prior=await one(db,"SELECT * FROM external_retro_series WHERE match_id=? AND operator_id=?",m.id,j.operator_id);
 if(prior&&prior.status!=="PENDING"&&prior.status!=="FAILED")return prior.status;
 const d=await request("/matches/"+encodeURIComponent(m.id)+"/odds-summary",env,fetcher,now);
 if(d.match_id!==m.id||!Array.isArray(d.bookmakers))throw Error("SUMMARY_IDENTITY");
 const b=d.bookmakers.find(x=>x.id===j.operator_id);
 if(!b)return "NO_OPERATOR_SERIES";
 let o;try{o=opening(b,m.kickoff,now)}catch{return "NO_VALID_OPENING"}
 if(prior&&!sameOpening({opening_ts:prior.opening_ts,p1:prior.p1,px:prior.px,p2:prior.p2},o))throw Error("OPENING_CHANGED");
 await exec(db,"INSERT OR IGNORE INTO external_retro_series(match_id,operator_id,operator,opening_ts,p1,px,p2,priority) VALUES(?,?,?,?,?,?,?,0)",m.id,o.operatorId,o.name,o.t,...o.v);
 const series=await one(db,"SELECT * FROM external_retro_series WHERE match_id=? AND operator_id=?",m.id,j.operator_id);
 const result=await inspectSeries(env,series,now,fetcher);
 return result.state;
}
export async function run(env,{now=clock(),fetcher=fetch}={}){
 const db=env.EXTERNAL_DB,runId=crypto.randomUUID(),detail={mode:"TOP_MOVERS_ONLY",seed_rows:0,series:0,extreme:0,errors:[]};
 const deadline=Date.now()+150000;let lease=false,status="OK";
 try{
  if(env.SOURCE_APPROVED!=="1")throw Error("SOURCE_APPROVAL_REQUIRED");
  await exec(db,"INSERT OR IGNORE INTO external_retro_meta VALUES('lease','0')");
  const l=await exec(db,"UPDATE external_retro_meta SET value=? WHERE key='lease' AND CAST(value AS INTEGER)<?",String(now+240),now);
  if(!l.meta?.changes)throw Error("RUN_ALREADY_ACTIVE");lease=true;
  detail.seed_rows=await seedMoverJobs(db,now);
  const jobs=await many(db,"SELECT * FROM external_retro_mover_jobs WHERE status='PENDING' AND kickoff<? AND next_due<=? ORDER BY next_due,kickoff,operator_id LIMIT 5",now,now);
  for(const j of jobs){
   if(Date.now()>deadline||detail.errors.some(e=>e.includes("SOURCE_COOLDOWN")))break;
   try{
    const state=await inspectMover(env,j,now,fetcher);
    if(state==="WAIT_FINISHED")continue;
    await exec(db,"UPDATE external_retro_mover_jobs SET status=?,checked_at=?,error=NULL WHERE match_id=? AND operator_id=?",state,now,j.match_id,j.operator_id);
    detail.series++;if(state==="EXTREME")detail.extreme++;
   }catch(e){
    const error=msg(e),terminal=["IDENTITY_REVIEW","HISTORY_REVISED","OPENING_CHANGED","CONFLICTING_TIMESTAMP","HISTORY_SIZE_REVIEW"].includes(error);
    await exec(db,"UPDATE external_retro_mover_jobs SET status=?,attempts=attempts+1,next_due=?,checked_at=?,error=? WHERE match_id=? AND operator_id=?",terminal?error:j.attempts>=2?"FAILED":"PENDING",now+Math.min(86400,900*2**Math.min(j.attempts||0,5)),now,error,j.match_id,j.operator_id);
    detail.errors.push("mover:"+j.match_id+":"+j.operator_id+":"+error);
   }
  }
  if(detail.errors.length)status="PARTIAL";
 }catch(e){status=lease?"ERROR":"BLOCKED";detail.errors.push(msg(e));}
 finally{try{await exec(db,"INSERT INTO external_retro_runs VALUES(?,?,?,?,?)",runId,now,clock(),status,JSON.stringify(detail));}finally{if(lease)await exec(db,"UPDATE external_retro_meta SET value='0' WHERE key='lease' AND value=?",String(now+240));}}
 return {runId,status,...detail};
}
export default {
 async scheduled(_controller,env,ctx){ctx.waitUntil(run(env));},
 async fetch(req,env){
  const u=new URL(req.url);
  if(req.method!=="GET"||u.pathname!=="/health")return new Response("Not found",{status:404});
  const db=env.EXTERNAL_DB;
  const [days,fixtures,series,cases,last,movers]=await Promise.all([
   many(db,"SELECT status,COUNT(*) n FROM external_retro_days GROUP BY status"),
   many(db,"SELECT scan_status,COUNT(*) n FROM external_retro_fixtures GROUP BY scan_status"),
   many(db,"SELECT status,COUNT(*) n FROM external_retro_series GROUP BY status"),
   one(db,"SELECT COUNT(*) confirmations,COUNT(DISTINCT match_id) matches FROM external_retro_cases"),
   one(db,"SELECT * FROM external_retro_runs ORDER BY started_at DESC LIMIT 1"),
   many(db,"SELECT status,COUNT(*) n FROM external_retro_mover_jobs GROUP BY status")
  ]);
  return Response.json({source:"ODDSPLOT",mode:"TOP_MOVERS_ONLY",alerts:false,paper:false,exhaustive_paused:true,days,fixtures,series,cases,last,movers},{headers:{"Cache-Control":"no-store"}});
 }
};
