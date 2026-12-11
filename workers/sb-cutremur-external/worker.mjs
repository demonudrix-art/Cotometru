import { fixture, identityConflict, opening, normalize, analyze, nextDue, sameOpening, validId } from "./core.mjs";

const ROOT="https://oddsplot.com/api";
const nowSec=()=>Math.floor(Date.now()/1000);
const stmt=(db,sql,...params)=>db.prepare(sql).bind(...params);
const one=(db,sql,...p)=>stmt(db,sql,...p).first();
const many=async(db,sql,...p)=>(await stmt(db,sql,...p).all()).results;
const exec=(db,sql,...p)=>stmt(db,sql,...p).run();
const message=e=>String(e?.message||e).slice(0,200);
const dateRO=t=>new Intl.DateTimeFormat("sv-SE",{timeZone:"Europe/Bucharest",year:"numeric",month:"2-digit",day:"2-digit"}).format(new Date(t*1000));
function requireApproval(env){if(env.SOURCE_APPROVED!=="1")throw Error("SOURCE_APPROVAL_REQUIRED");}
async function request(path,env,fetcher=fetch){
  requireApproval(env);
  const r=await fetcher(ROOT+path,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(!r.ok)throw Error("SOURCE_HTTP_"+r.status);
  const d=await r.json();if(!d||typeof d!=="object")throw Error("SOURCE_SCHEMA");return d;
}
async function recordFixture(db,m,now){
  const old=await one(db,"SELECT * FROM external_events WHERE match_id=?",m.id);
  if(identityConflict(old,m)){
    await db.batch([stmt(db,"UPDATE external_events SET quarantine='FIXTURE_IDENTITY_CHANGED',last_seen=? WHERE match_id=?",now,m.id),
      stmt(db,"UPDATE external_detections SET quality='IDENTITY_REVIEW' WHERE match_id=?",m.id)]);
    return false;
  }
  await db.batch([
    stmt(db,"INSERT INTO external_events(match_id,home_id,away_id,home,away,league,kickoff,first_seen,last_seen,status) VALUES(?,?,?,?,?,?,?,?,?,?) ON CONFLICT(match_id) DO UPDATE SET last_seen=excluded.last_seen,status=excluded.status",m.id,m.homeId,m.awayId,m.home,m.away,m.league,m.kickoff,now,now,m.status),
    stmt(db,"INSERT OR IGNORE INTO external_summary_jobs(match_id,next_due) VALUES(?,?)",m.id,now)
  ]);
  return !old?.quarantine;
}
async function discover(db,env,now,fetcher){
  // Bound requests and persist the catalog cursor; no need to re-read all pages at once.
  const cursor=await one(db,"SELECT value FROM external_meta WHERE key='catalog_cursor'");
  const dates=[...new Set([dateRO(now),dateRO(now+86400),dateRO(now+172800)])];
  let c;try{c=JSON.parse(cursor?.value||"{}")}catch{c={}}
  let di=dates.indexOf(c.date);if(di<0)di=0;
  let page=Number.isSafeInteger(c.page)&&c.page>0&&dates[di]===c.date?c.page:1;
  const date=dates[di];
  const d=await request("/matches?date="+date+"&tz=Europe%2FBucharest&lang=en&per_page=200&page="+page,env,fetcher);
  if(!Array.isArray(d.matches)||Number(d.page)!==page||!Number.isSafeInteger(Number(d.total_pages)))throw Error("CATALOG_SCHEMA");
  let accepted=0,invalid=0;
  for(const raw of d.matches){
    let m;try{m=fixture(raw)}catch{invalid++;continue;}
    if(m.status!=="SCHEDULED"||m.live||m.kickoff<=now||m.kickoff>now+172800)continue;
    if(await recordFixture(db,m,now))accepted++;
  }
  if(page<Number(d.total_pages))page++;else{di=(di+1)%dates.length;page=1;}
  await exec(db,"INSERT INTO external_meta(key,value) VALUES('catalog_cursor',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",JSON.stringify({date:dates[di],page}));
  return {date,pageFetched:Number(d.page),total:Number(d.total),accepted,invalid};
}
async function summarize(db,env,event,now,fetcher){
  const d=await request("/matches/"+encodeURIComponent(event.match_id)+"/odds-summary",env,fetcher);
  if(d.match_id!==event.match_id||!Array.isArray(d.bookmakers))throw Error("SUMMARY_IDENTITY");
  let n=0, invalid=0;
  for(const b of d.bookmakers){
    let o;try{o=opening(b,event.kickoff,now)}catch{invalid++;continue;}
    const old=await one(db,"SELECT * FROM external_openings WHERE match_id=? AND operator_id=?",event.match_id,o.operatorId);
    if(old&&!sameOpening(old,o)){
      await db.batch([stmt(db,"UPDATE external_detections SET quality='OPENING_CHANGED' WHERE match_id=? AND operator_id=?",event.match_id,o.operatorId),
        stmt(db,"UPDATE external_jobs SET last_error='OPENING_CHANGED',next_due=? WHERE match_id=? AND operator_id=?",now+86400,event.match_id,o.operatorId)]);
      invalid++;continue;
    }
    await db.batch([
      stmt(db,"INSERT INTO external_operators VALUES(?,?,?,?) ON CONFLICT(operator_id) DO UPDATE SET last_seen=excluded.last_seen,name=excluded.name",o.operatorId,o.name,now,now),
      stmt(db,"INSERT OR IGNORE INTO external_openings VALUES(?,?,?,?,?,?,?)",event.match_id,o.operatorId,o.t,...o.v,now),
      stmt(db,"INSERT OR IGNORE INTO external_jobs(match_id,operator_id,next_due) VALUES(?,?,?)",event.match_id,o.operatorId,now)
    ]);
    n++;
  }
  if(!n)throw Error("NO_VALID_OPENINGS");
  await exec(db,"UPDATE external_summary_jobs SET last_ok=?,next_due=?,attempts=0,last_error=NULL WHERE match_id=?",now,nextDue(now,event.kickoff),event.match_id);
  return {operators:n,invalid};
}
async function history(db,env,job,now,fetcher){
  const o=await one(db,"SELECT * FROM external_openings WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
  if(!o)throw Error("MISSING_LOCKED_OPENING");
  const d=await request("/matches/"+encodeURIComponent(job.match_id)+"/odds?b="+job.operator_id+"&all=1",env,fetcher);
  const rows=normalize(d,job.match_id,job.operator_id,job.kickoff,now);
  const a=analyze({t:o.opening_ts,v:[o.p1,o.px,o.p2]},rows,job.kickoff,now);
  if(["OPENING_MISMATCH","IDENTITY_REVIEW","INSUFFICIENT"].includes(a.state)){
    await exec(db,"UPDATE external_detections SET quality=? WHERE match_id=? AND operator_id=?",a.state,job.match_id,job.operator_id);
    throw Error(a.state);
  }
  if(rows.length>15000)throw Error("HISTORY_SIZE_REVIEW");
  const oldRows=await many(db,"SELECT captured_at,p1,px,p2 FROM external_quotes WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
  const old=new Map(oldRows.map(r=>[r.captured_at,[r.p1,r.px,r.p2]]));
  const fresh=new Map(rows.map(r=>[r.t,r.v]));
  for(const [t,v] of old)if(!fresh.has(t)||!fresh.get(t).every((x,i)=>Math.abs(x-v[i])<1e-8)){
    await exec(db,"UPDATE external_detections SET quality='HISTORY_REVISED' WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
    throw Error("HISTORY_REVISED");
  }
  await exec(db,"UPDATE external_detections SET quality='RECHECK_PENDING' WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
  const pending=rows.filter(r=>!old.has(r.t));
  for(let i=0;i<pending.length;i+=75)await db.batch(pending.slice(i,i+75).map(r=>stmt(db,"INSERT OR IGNORE INTO external_quotes VALUES(?,?,?,?,?,?,?)",job.match_id,job.operator_id,r.t,...r.v,now)));
  if(a.hit){
    const previous=await one(db,"SELECT first_hit,side FROM external_detections WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
    const side=a.side===0?"HOME":"AWAY";
    if(previous&&(previous.first_hit!==a.hit.t||previous.side!==side)){
      await exec(db,"UPDATE external_detections SET quality='HISTORY_REVISED' WHERE match_id=? AND operator_id=?",job.match_id,job.operator_id);
      throw Error("HISTORY_REVISED");
    }
    await exec(db,"INSERT INTO external_detections VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(match_id,operator_id) DO UPDATE SET fingerprint=excluded.fingerprint,peak=excluded.peak,latest=excluded.latest,latest_at=excluded.latest_at,quality=excluded.quality",
      job.match_id,job.operator_id,a.hit.t,now,side,...a.hit.v,a.state,a.peak?.v[a.side]??null,a.last.v[a.side],a.last.t,"VERIFIED_HISTORY");
  }
  await exec(db,"UPDATE external_jobs SET next_due=?,last_ok=?,attempts=0,last_error=NULL WHERE match_id=? AND operator_id=?",nextDue(now,job.kickoff),now,job.match_id,job.operator_id);
  return {points:rows.length,added:pending.length,state:a.state};
}
async function backoff(db,table,job,now,error){
  const args=table==="external_jobs"?[job.match_id,job.operator_id]:[job.match_id];
  const terminal=["OPENING_CHANGED","OPENING_MISMATCH","IDENTITY_REVIEW","HISTORY_REVISED"].includes(error);
  const delay=terminal?86400:Math.min(3600,300*2**Math.min(job.attempts||0,4));
  await exec(db,"UPDATE "+table+" SET attempts=attempts+1,last_error=?,next_due=? WHERE match_id=?"+(args.length===2?" AND operator_id=?":""),error,now+delay,...args);
}
export async function run(env,{now=nowSec(),fetcher=fetch}={}){
  const db=env.EXTERNAL_DB,runId=crypto.randomUUID();
  const detail={catalog:null,summaries:0,histories:0,errors:[]};
  let status="BLOCKED", lease=false;
  try{
    requireApproval(env);
    await exec(db,"INSERT OR IGNORE INTO external_meta(key,value) VALUES('lease','0')");
    const lock=await exec(db,"UPDATE external_meta SET value=? WHERE key='lease' AND CAST(value AS INTEGER)<?",String(now+240),now);
    if(!lock.meta?.changes)throw Error("RUN_ALREADY_ACTIVE");
    lease=true;status="OK";
    try{detail.catalog=await discover(db,env,now,fetcher)}catch(e){detail.errors.push("catalog:"+message(e))}
    const summaries=await many(db,"SELECT j.*,e.kickoff FROM external_summary_jobs j JOIN external_events e USING(match_id) WHERE j.next_due<=? AND e.quarantine IS NULL AND e.kickoff>? ORDER BY CASE WHEN j.last_ok IS NULL THEN 0 ELSE 1 END,e.kickoff LIMIT 6",now,now-3600);
    for(const j of summaries){
      try{await summarize(db,env,j,now,fetcher);detail.summaries++}catch(e){detail.errors.push("summary:"+j.match_id+":"+message(e));await backoff(db,"external_summary_jobs",j,now,message(e));}
    }
    const jobs=await many(db,"SELECT j.*,e.kickoff FROM external_jobs j JOIN external_events e USING(match_id) WHERE j.next_due<=? AND e.quarantine IS NULL AND e.kickoff>? AND COALESCE(j.last_error,'') NOT IN ('OPENING_CHANGED','OPENING_MISMATCH','IDENTITY_REVIEW','HISTORY_REVISED') ORDER BY CASE WHEN j.last_ok IS NULL THEN 0 ELSE 1 END,e.kickoff,j.operator_id LIMIT 10",now,now-3600);
    for(const j of jobs){
      try{await history(db,env,j,now,fetcher);detail.histories++}catch(e){detail.errors.push("history:"+j.match_id+":"+j.operator_id+":"+message(e));await backoff(db,"external_jobs",j,now,message(e));}
    }
    if(detail.errors.length)status="PARTIAL";
  }catch(e){detail.errors.push(message(e));status=lease?"ERROR":"BLOCKED";}
  finally{
    try{await exec(db,"INSERT INTO external_runs VALUES(?,?,?,?,?)",runId,now,nowSec(),status,JSON.stringify(detail));}
    finally{if(lease)await exec(db,"UPDATE external_meta SET value='0' WHERE key='lease' AND value=?",String(now+240));}
  }
  return {runId,status,...detail};
}
const json=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store"}});
export default {
  async scheduled(_controller,env,ctx){ctx.waitUntil(run(env));},
  async fetch(req,env){
    const u=new URL(req.url);
    if(req.method!=="GET")return json({error:"METHOD_NOT_ALLOWED"},405);
    if(u.pathname==="/health"){
      await one(env.EXTERNAL_DB,"SELECT 1 AS ok");
      return json({service:"sb-cutremur-external-v1",isolated:true,sourceApproved:env.SOURCE_APPROVED==="1",mode:env.SOURCE_APPROVED==="1"?"RESEARCH":"DISABLED"});
    }
    if(!env.RESEARCH_TOKEN||req.headers.get("Authorization")!=="Bearer "+env.RESEARCH_TOKEN)return json({error:"UNAUTHORIZED"},401);
    if(u.pathname==="/research/operators")return json(await many(env.EXTERNAL_DB,"SELECT o.name,d.* FROM external_operator_dna d JOIN external_operators o USING(operator_id) ORDER BY first_shared DESC,operator_id"));
    if(u.pathname==="/research/events")return json(await many(env.EXTERNAL_DB,"SELECT e.match_id,e.home,e.away,e.kickoff,e.status,e.quarantine,d.operator_id,o.name,d.first_hit,d.discovered_at,d.side,d.fingerprint,d.quality FROM external_events e LEFT JOIN external_detections d USING(match_id) LEFT JOIN external_operators o USING(operator_id) ORDER BY e.kickoff DESC LIMIT 200"));
    if(u.pathname==="/research/graph"){
      const id=u.searchParams.get("match"),book=Number(u.searchParams.get("operator"));
      if(!validId(id)||!Number.isSafeInteger(book)||book<1)return json({error:"BAD_QUERY"},400);
      return json(await many(env.EXTERNAL_DB,"SELECT captured_at,p1,px,p2 FROM external_quotes WHERE match_id=? AND operator_id=? ORDER BY captured_at LIMIT 15000",id,book));
    }
    return json({error:"NOT_FOUND"},404);
  }
};
