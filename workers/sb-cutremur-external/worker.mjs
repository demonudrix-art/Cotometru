import { fixture, identityConflict, opening, normalize, analyze, nextDue, sameOpening, validId, isOdds, validTs } from "./core.mjs";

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
  const clock=nowSec();
  const cooldown=await one(env.EXTERNAL_DB,"SELECT value FROM external_meta WHERE key='source_cooldown'");
  if(Number(cooldown?.value)>clock)throw Error("SOURCE_COOLDOWN");
  const r=await fetcher(ROOT+path,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(r.status===429||r.status===503){
    const raw=r.headers.get("Retry-After");const seconds=raw&&/^\d+$/.test(raw)?Number(raw):Math.ceil((Date.parse(raw||"")-Date.now())/1000);
    const until=clock+Math.max(300,Number.isFinite(seconds)?seconds:900);
    await exec(env.EXTERNAL_DB,"INSERT INTO external_meta(key,value) VALUES('source_cooldown',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",String(until));
    throw Error("SOURCE_COOLDOWN");
  }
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
async function catalogCurrent(db,m,raw,now){
  const entries=Object.entries(raw.bk||{}).filter(([id,b])=>Number.isSafeInteger(Number(id))&&Number(id)>0&&validTs(b?.t)&&b.t<m.kickoff&&b.t<=now&&[b.h,b.d,b.a].every(isOdds));
  if(!entries.length)return;
  const observations=entries.map(([id,b])=>stmt(db,"INSERT OR IGNORE INTO external_catalog_observations SELECT ?,?,?,?,?,?,? WHERE NOT EXISTS(SELECT 1 FROM external_current WHERE match_id=? AND operator_id=? AND (captured_at>=? OR (p1=? AND px=? AND p2=?)))",m.id,Number(id),b.t,b.h,b.d,b.a,now,m.id,Number(id),b.t,b.h,b.d,b.a));
  const latest=entries.map(([id,b])=>stmt(db,"INSERT INTO external_current VALUES(?,?,?,?,?,?,?) ON CONFLICT(match_id,operator_id) DO UPDATE SET captured_at=excluded.captured_at,p1=excluded.p1,px=excluded.px,p2=excluded.p2,ingested_at=excluded.ingested_at WHERE excluded.captured_at>external_current.captured_at",m.id,Number(id),b.t,b.h,b.d,b.a,now));
  await db.batch([...observations,...latest]);
}
async function candidatesFromCurrent(db,now){
  await exec(db,"INSERT INTO external_candidates(match_id,operator_id,category,source_ts,discovered_at) SELECT c.match_id,c.operator_id,'catalog_movement',c.captured_at,? FROM external_current c JOIN external_openings o USING(match_id,operator_id) JOIN external_events e USING(match_id) WHERE e.quarantine IS NULL AND e.kickoff>? AND c.captured_at>=? AND ((o.p1>o.p2 AND c.p1<=o.p1*.7 AND c.p1<c.p2) OR (o.p2>o.p1 AND c.p2<=o.p2*.7 AND c.p2<c.p1) OR c.p1>=o.p1*1.8 OR c.p2>=o.p2*1.8) ON CONFLICT(match_id,operator_id,category) DO UPDATE SET source_ts=excluded.source_ts,discovered_at=excluded.discovered_at WHERE excluded.source_ts>external_candidates.source_ts",now,now,now-21600);
  await exec(db,"UPDATE external_jobs SET next_due=MIN(next_due,?) WHERE COALESCE(last_error,'') NOT IN ('OPENING_CHANGED','OPENING_MISMATCH','IDENTITY_REVIEW','HISTORY_REVISED') AND EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=external_jobs.match_id AND c.discovered_at>=? AND c.source_ts>COALESCE(external_jobs.last_ok,0))",now,now-3600);
}
// Preserve the provider list verbatim in scope (including finished fixtures), with explicit source timestamp.
export function topMoverSnapshot(d){
  const valid=[];
  const raw=Array.isArray(d.high_deviation)?d.high_deviation:[];
  let invalid=0;const ids=new Set();
  for(const item of raw){
    try{
      const m=fixture(item),v=[item.odds_1,item.odds_x,item.odds_2],delta=[item.deviation?.home,item.deviation?.draw,item.deviation?.away];
      if(!v.every(isOdds)||!delta.every(x=>typeof x==="number"&&Number.isFinite(x))||ids.has(m.id))throw Error("INVALID_LIST_ROW");
      ids.add(m.id);
      valid.push({match_id:m.id,home:m.home,away:m.away,league:m.league,kickoff:m.kickoff,status:m.status,score:typeof item.latest_score==="string"&&/^\d{1,2}:\d{1,2}$/.test(item.latest_score)?item.latest_score:null,p1:v[0],px:v[1],p2:v[2],delta1:delta[0],deltax:delta[1],delta2:delta[2]});
    }catch{invalid++;}
  }
  return {rows:valid,source_count:raw.length,invalid_count:invalid};
}
async function topMovers(db,env,now,fetcher){
  const groups=["high_deviation","crossed_home_away"];
  const choices=[{id:417,q:"bookmaker=417&lang=en"},{id:931,q:"bookmaker=931"}];
  const result=[];
  for(const book of choices){
    const key="top_poll_"+book.id;
    const prev=await one(db,"SELECT value FROM external_meta WHERE key=?",key);
    if(now-Number(prev?.value||0)<1800)continue;
    await exec(db,"INSERT INTO external_meta(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",key,String(now));
    const d=await request("/top-deviations?"+book.q,env,fetcher);
    if(Number(d.bookmaker?.id)!==book.id||!validTs(d.computed_at_ts)||d.computed_at_ts>now+60||now-d.computed_at_ts>3600){result.push({operator:book.id,status:"REJECTED_SOURCE_ID_OR_AGE"});continue;}
    if(!Array.isArray(d.high_deviation)){result.push({operator:book.id,status:"INVALID_LIST"});continue;}
    const snapshot=topMoverSnapshot(d);
    await exec(db,"INSERT OR IGNORE INTO external_top_movers_snapshots VALUES(?,?,?,?,?,?,?)",book.id,String(d.bookmaker.name||book.id),d.computed_at_ts,now,snapshot.source_count,snapshot.invalid_count,JSON.stringify(snapshot.rows));
    let n=0;
    for(const category of groups)for(const raw of Array.isArray(d[category])?d[category]:[]){
      let m;try{m=fixture(raw)}catch{continue}
      if(m.live||m.status!=="SCHEDULED"||m.kickoff<=now||m.kickoff>now+172800)continue;
      if(!await recordFixture(db,m,now))continue;
      await exec(db,"INSERT INTO external_candidates VALUES(?,?,?,?,?) ON CONFLICT(match_id,operator_id,category) DO UPDATE SET source_ts=excluded.source_ts,discovered_at=excluded.discovered_at WHERE excluded.source_ts>external_candidates.source_ts",m.id,book.id,category,d.computed_at_ts,now);
      n++;
    }
    result.push({operator:book.id,status:"OK",candidates:n,sourceTs:d.computed_at_ts});
  }
  return result;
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
    if(await recordFixture(db,m,now)){accepted++;await catalogCurrent(db,m,raw,now);}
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
  // Prospective fixed virtual observation; no historical receipt backfills.
  if(a.hit&&a.hit.t>=now-1200&&a.last.t>=now-900&&job.kickoff>now&&a.last.t<=now){
    const origin=[o.p1,o.px,o.p2],i=a.side,j=2-i,v=a.last.v;
    if(v[i]<=origin[i]*.5+1e-9&&v[j]>=origin[j]*2-1e-9&&v[i]<Math.min(v[j],v[1])){
      await exec(db,"INSERT OR IGNORE INTO external_paper_receipts(match_id,operator_id,first_hit,created_at,quote_at,side,odds,stake_lei) SELECT ?,?,?,?,?,?,?,50 WHERE EXISTS(SELECT 1 FROM external_events e WHERE e.match_id=? AND e.quarantine IS NULL AND e.status='SCHEDULED' AND e.kickoff>?)",
      job.match_id,job.operator_id,a.hit.t,now,a.last.t,i===0?"HOME":"AWAY",v[i],job.match_id,now);
    }
  }
  await exec(db,"UPDATE external_jobs SET next_due=?,last_ok=?,attempts=0,last_error=NULL WHERE match_id=? AND operator_id=?",nextDue(now,job.kickoff),now,job.match_id,job.operator_id);
  return {points:rows.length,added:pending.length,state:a.state};
}
async function settle(db,env,now,fetcher){
  const pending=await many(db,"SELECT * FROM external_events WHERE quarantine IS NULL AND result_home IS NULL AND kickoff BETWEEN ? AND ? AND last_seen<? AND status NOT IN ('CANCELLED','POSTPONED') ORDER BY kickoff LIMIT 3",now-259200,now-5400,now-1800);
  let n=0;
  for(const event of pending){
    const raw=await request("/matches/"+encodeURIComponent(event.match_id),env,fetcher);
    const m=fixture(raw);
    if(m.id!==event.match_id||identityConflict(event,m)){
      await exec(db,"UPDATE external_events SET quarantine='FIXTURE_IDENTITY_CHANGED',last_seen=? WHERE match_id=?",now,event.match_id);
      await exec(db,"UPDATE external_detections SET quality='IDENTITY_REVIEW' WHERE match_id=?",event.match_id);
      continue;
    }
    const score=typeof raw.latest_score==="string"?raw.latest_score.match(/^(\d{1,2})\s*:\s*(\d{1,2})$/):null;
    if(raw.finished===true&&m.status==="FINISHED"&&score){
      await exec(db,"UPDATE external_events SET status='FINISHED',result_home=?,result_away=?,result_source='ODDSPLOT_FINAL_SCORE_90MIN_UNVERIFIED',last_seen=? WHERE match_id=?",Number(score[1]),Number(score[2]),now,event.match_id);
      n++;
    }else await exec(db,"UPDATE external_events SET status=?,last_seen=? WHERE match_id=?",m.status,now,event.match_id);
  }
  return n;
}
async function backoff(db,table,job,now,error){
  const args=table==="external_jobs"?[job.match_id,job.operator_id]:[job.match_id];
  const terminal=["OPENING_CHANGED","OPENING_MISMATCH","IDENTITY_REVIEW","HISTORY_REVISED"].includes(error);
  const delay=terminal?86400:Math.min(3600,300*2**Math.min(job.attempts||0,4));
  await exec(db,"UPDATE "+table+" SET attempts=attempts+1,last_error=?,next_due=? WHERE match_id=?"+(args.length===2?" AND operator_id=?":""),error,now+delay,...args);
}
// Retention is based on kickoff, never on an old opening timestamp of an active fixture.
export async function retain(db,now){
  const cutoff=now-7*86400, catalogCutoff=now-30*86400;
  const previous=await one(db,"SELECT value FROM external_meta WHERE key='retention_last'");
  if(now-Number(previous?.value||0)<3600)return {skipped:true};
  const guard="e.quarantine IS NULL AND NOT EXISTS(SELECT 1 FROM external_detections d WHERE d.match_id=e.match_id) AND NOT EXISTS(SELECT 1 FROM external_jobs j WHERE j.match_id=e.match_id AND j.last_error IN ('IDENTITY_REVIEW','OPENING_CHANGED','OPENING_MISMATCH','HISTORY_REVISED'))";
  let deleted=0;
  for(const table of ["external_quotes","external_catalog_observations"]){
    const res=await exec(db,"DELETE FROM "+table+" WHERE rowid IN (SELECT q.rowid FROM "+table+" q JOIN external_events e USING(match_id) WHERE e.kickoff<? AND "+guard+" LIMIT 5000)",cutoff);
    deleted+=Number(res.meta?.changes||0);
  }
  // Delete normal catalog metadata only after the raw history is cleared. All evidence, including quarantine, stays intact.
  const old=await many(db,"SELECT e.match_id FROM external_events e WHERE e.kickoff<? AND "+guard+" AND NOT EXISTS(SELECT 1 FROM external_quotes q WHERE q.match_id=e.match_id) AND NOT EXISTS(SELECT 1 FROM external_catalog_observations q WHERE q.match_id=e.match_id) LIMIT 100",catalogCutoff);
  if(old.length){
    const ids=old.map(x=>x.match_id), marks=ids.map(()=>"?").join(",");
    await db.batch(["external_current","external_candidates","external_jobs","external_summary_jobs","external_openings","external_events"].map(table=>stmt(db,"DELETE FROM "+table+" WHERE match_id IN ("+marks+")",...ids)));
  }
  await exec(db,"DELETE FROM external_runs WHERE rowid IN (SELECT rowid FROM external_runs WHERE finished_at<? LIMIT 1000)",catalogCutoff);
  await exec(db,"DELETE FROM external_top_movers_snapshots WHERE rowid IN (SELECT rowid FROM external_top_movers_snapshots WHERE source_ts<? LIMIT 1000)",cutoff);
  await exec(db,"INSERT INTO external_meta(key,value) VALUES('retention_last',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",String(now));
  return {rawDeleted:deleted,catalogDeleted:old.length,rawDays:7,catalogDays:30,evidenceRetained:true};
}
export async function run(env,{now=nowSec(),fetcher=fetch}={}){
  const db=env.EXTERNAL_DB,runId=crypto.randomUUID();
  const detail={catalog:null,top:[],summaries:0,histories:0,settled:0,errors:[]};
  const deadline=Date.now()+175000;
  let status="BLOCKED", lease=false;
  try{
    requireApproval(env);
    await exec(db,"INSERT OR IGNORE INTO external_meta(key,value) VALUES('lease','0')");
    const lock=await exec(db,"UPDATE external_meta SET value=? WHERE key='lease' AND CAST(value AS INTEGER)<?",String(now+240),now);
    if(!lock.meta?.changes)throw Error("RUN_ALREADY_ACTIVE");
    lease=true;status="OK";
    try{detail.top=await topMovers(db,env,now,fetcher)}catch(e){detail.errors.push("top:"+message(e))}
    try{detail.catalog=await discover(db,env,now,fetcher)}catch(e){detail.errors.push("catalog:"+message(e))}
    await candidatesFromCurrent(db,now);
    const summaries=await many(db,"SELECT j.*,e.kickoff FROM external_summary_jobs j JOIN external_events e USING(match_id) WHERE j.next_due<=? AND e.quarantine IS NULL AND e.kickoff>? ORDER BY CASE WHEN e.kickoff>? AND EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=j.match_id AND c.category='high_deviation') THEN 0 WHEN e.kickoff>? AND EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=j.match_id) THEN 1 WHEN e.kickoff>? THEN 2 ELSE 3 END,CASE WHEN j.last_ok IS NULL THEN 0 ELSE 1 END,e.kickoff LIMIT 6",now,now-86400,now,now,now);
    for(const j of summaries){
      if(Date.now()>deadline||detail.errors.some(e=>e.includes("SOURCE_COOLDOWN")))break;
      try{await summarize(db,env,j,now,fetcher);detail.summaries++}catch(e){detail.errors.push("summary:"+j.match_id+":"+message(e));await backoff(db,"external_summary_jobs",j,now,message(e));}
    }
    await candidatesFromCurrent(db,now);
    const jobs=await many(db,"SELECT j.*,e.kickoff FROM external_jobs j JOIN external_events e USING(match_id) WHERE j.next_due<=? AND e.quarantine IS NULL AND e.kickoff>? AND COALESCE(j.last_error,'') NOT IN ('OPENING_CHANGED','OPENING_MISMATCH','IDENTITY_REVIEW','HISTORY_REVISED') ORDER BY CASE WHEN e.kickoff>? AND EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=j.match_id AND c.category='high_deviation') THEN 0 WHEN e.kickoff>? AND EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=j.match_id) THEN 1 WHEN e.kickoff>? THEN 2 ELSE 3 END,CASE WHEN j.last_ok IS NULL THEN 0 ELSE 1 END,CASE WHEN EXISTS(SELECT 1 FROM external_candidates c WHERE c.match_id=j.match_id AND c.operator_id=j.operator_id) THEN 0 ELSE 1 END,e.kickoff,j.operator_id LIMIT 10",now,now-86400,now,now,now);
    for(const j of jobs){
      if(Date.now()>deadline||detail.errors.some(e=>e.includes("SOURCE_COOLDOWN")))break;
      try{await history(db,env,j,now,fetcher);detail.histories++}catch(e){detail.errors.push("history:"+j.match_id+":"+j.operator_id+":"+message(e));await backoff(db,"external_jobs",j,now,message(e));}
    }
    if(Date.now()<deadline&&!detail.errors.some(e=>e.includes("SOURCE_COOLDOWN")))try{detail.settled=await settle(db,env,now,fetcher)}catch(e){detail.errors.push("settlement:"+message(e))}
    try{detail.retention=await retain(db,now)}catch(e){detail.errors.push("retention:"+message(e))}
    if(detail.errors.length)status="PARTIAL";
  }catch(e){detail.errors.push(message(e));status=lease?"ERROR":"BLOCKED";}
  finally{
    try{await exec(db,"INSERT INTO external_runs VALUES(?,?,?,?,?)",runId,now,nowSec(),status,JSON.stringify(detail));}
    finally{if(lease)await exec(db,"UPDATE external_meta SET value='0' WHERE key='lease' AND value=?",String(now+240));}
  }
  return {runId,status,...detail};
}
const json=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store"}});
async function mobileResearch(req,env,u){
  const db=env.EXTERNAL_DB,now=nowSec();
  // Public, read-only derived research summaries: never return device IDs, notification logs or credentials.
  if(u.pathname==="/mobile/v1/top-movers"){
    const rows=await many(db,"SELECT s.* FROM external_top_movers_snapshots s WHERE s.source_ts=(SELECT MAX(t.source_ts) FROM external_top_movers_snapshots t WHERE t.operator_id=s.operator_id) ORDER BY s.operator_id");
    const lists=rows.map(({rows_json,...s})=>({...s,stale:now-s.source_ts>3600,rows:JSON.parse(rows_json)}));
    return Response.json({source:"ODDSPLOT",as_of:now,category:"high_deviation",alert_eligible:false,lists,retention_days:7},{headers:{"Cache-Control":"public,max-age=30"}});
  }
  if(u.pathname==="/mobile/v1/overview"){
    const [counts,last,rows,dna,paper]=await Promise.all([
      one(db,"SELECT (SELECT COUNT(*) FROM external_events WHERE kickoff>? AND quarantine IS NULL) AS scheduled,(SELECT COUNT(*) FROM external_operators) AS operators,(SELECT COUNT(*) FROM external_detections d JOIN external_events e USING(match_id) WHERE d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL) AS detections,(SELECT COUNT(DISTINCT d.match_id) FROM external_detections d JOIN external_events e USING(match_id) WHERE d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL AND e.kickoff>?) AS active_extreme_matches,(SELECT COUNT(*) FROM external_detections d JOIN external_events e USING(match_id) WHERE d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL AND e.kickoff>?) AS active_confirmations,(SELECT COUNT(*) FROM external_summary_jobs j JOIN external_events e USING(match_id) WHERE e.kickoff>? AND j.last_ok IS NULL) AS unopened",now,now,now,now),
      one(db,"SELECT started_at,finished_at,status FROM external_runs ORDER BY started_at DESC LIMIT 1"),
      many(db,"SELECT d.match_id,e.home,e.away,e.league,e.kickoff,e.status,e.result_home,e.result_away,e.result_source,d.operator_id,o.name AS operator,d.first_hit,d.discovered_at,d.side,d.p1,d.px,d.p2,d.fingerprint,d.latest,d.latest_at,d.peak,b.p1 AS opening_1,b.px AS opening_x,b.p2 AS opening_2,b.opening_ts FROM external_detections d JOIN external_events e USING(match_id) JOIN external_operators o USING(operator_id) JOIN external_openings b USING(match_id,operator_id) WHERE d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL AND e.kickoff>=? ORDER BY d.discovered_at DESC,d.first_hit LIMIT 200",now-30*86400),
      many(db,"SELECT o.name AS operator,d.* FROM external_operator_dna d JOIN external_operators o USING(operator_id) ORDER BY d.first_shared DESC,d.detected_matches DESC LIMIT 50"),
      many(db,"SELECT p.*,e.home,e.away,e.league,e.kickoff,e.status,e.result_source,o.name AS operator,CASE WHEN p.side='HOME' THEN '1' ELSE '2' END AS selection,CASE WHEN e.quarantine IS NOT NULL OR d.quality IS NULL OR d.quality<>'VERIFIED_HISTORY' THEN 'REVIEW' WHEN e.status IN ('CANCELLED','POSTPONED') THEN 'VOID' WHEN e.result_source='ODDSPLOT_REGULATION_SCORE_VERIFIED' AND e.result_home IS NOT NULL AND e.result_away IS NOT NULL THEN CASE WHEN (p.side='HOME' AND e.result_home>e.result_away) OR (p.side='AWAY' AND e.result_away>e.result_home) THEN 'WIN' ELSE 'LOSS' END ELSE 'PENDING' END AS result_status,CASE WHEN e.result_source='ODDSPLOT_REGULATION_SCORE_VERIFIED' THEN e.result_home END AS result_home,CASE WHEN e.result_source='ODDSPLOT_REGULATION_SCORE_VERIFIED' THEN e.result_away END AS result_away FROM external_paper_receipts p JOIN external_events e USING(match_id) JOIN external_operators o USING(operator_id) LEFT JOIN external_detections d ON d.match_id=p.match_id AND d.operator_id=p.operator_id ORDER BY p.created_at DESC LIMIT 200")
    ]);
    const performance={wins:0,losses:0,pending:0,profit:0,settled_stake:0};
    for(const r of paper){if(r.result_status==="WIN"){performance.wins++;performance.profit+=50*(r.odds-1);performance.settled_stake+=50;r.virtual_net_lei=50*(r.odds-1)}else if(r.result_status==="LOSS"){performance.losses++;performance.profit-=50;performance.settled_stake+=50;r.virtual_net_lei=-50}else if(r.result_status!=="VOID")performance.pending++;}
    return Response.json({source:"ODDSPLOT",as_of:now,counts,last,rows,dna,paper,performance,retention:{raw_days:7,catalog_days:30},mode:"INFORMATION_ONLY"},{headers:{"Cache-Control":"public,max-age=15"}});
  }
  if(u.pathname==="/mobile/v1/graph"){
    const id=u.searchParams.get("match"),book=Number(u.searchParams.get("operator"));
    if(!validId(id)||!Number.isSafeInteger(book)||book<1)return json({error:"BAD_QUERY"},400);
    const verified=await one(db,"SELECT d.first_hit,d.side,e.kickoff FROM external_detections d JOIN external_events e USING(match_id) WHERE d.match_id=? AND d.operator_id=? AND d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL",id,book);
    if(!verified)return json({error:"NOT_FOUND"},404);
    const data=await many(db,"SELECT captured_at,p1,px,p2 FROM external_quotes WHERE match_id=? AND operator_id=? AND captured_at<? ORDER BY captured_at LIMIT 15000",id,book,verified.kickoff);
    const step=Math.max(1,Math.ceil(data.length/600));
    const selected=data.filter((r,i)=>i===0||i===data.length-1||i%step===0||r.captured_at===verified.first_hit);
    return Response.json({source:"ODDSPLOT",match_id:id,operator_id:book,first_hit:verified.first_hit,side:verified.side,total_points:data.length,points:selected,downsampled:step>1},{headers:{"Cache-Control":"public,max-age=30"}});
  }
  return json({error:"NOT_FOUND"},404);
}
export default {
  async scheduled(_controller,env,ctx){ctx.waitUntil(run(env));},
  async fetch(req,env){
    const u=new URL(req.url);
    if(u.pathname==="/health"&&req.method==="GET"){
      await one(env.EXTERNAL_DB,"SELECT 1 AS ok");
      const last=await one(env.EXTERNAL_DB,"SELECT started_at,finished_at,status FROM external_runs ORDER BY started_at DESC LIMIT 1");
      return json({service:"sb-cutremur-external-v1",isolated:true,sourceApproved:env.SOURCE_APPROVED==="1",mode:env.SOURCE_APPROVED==="1"?"RESEARCH":"DISABLED",retention:{rawDays:7,catalogDays:30,extremeEvidence:"permanent"},lastRun:last});
    }
    if(req.method==="GET"&&u.pathname.startsWith("/mobile/v1/"))return mobileResearch(req,env,u);
    if(!env.RESEARCH_TOKEN||req.headers.get("Authorization")!=="Bearer "+env.RESEARCH_TOKEN)return json({error:"UNAUTHORIZED"},401);
    if(u.pathname==="/research/run"&&req.method==="POST")return json(await run(env));
    if(req.method!=="GET")return json({error:"METHOD_NOT_ALLOWED"},405);
    if(u.pathname==="/research/status")return json({events:await one(env.EXTERNAL_DB,"SELECT COUNT(*) AS n FROM external_events"),operators:await one(env.EXTERNAL_DB,"SELECT COUNT(*) AS n FROM external_operators"),quotes:await one(env.EXTERNAL_DB,"SELECT COUNT(*) AS n FROM external_quotes"),jobs:await one(env.EXTERNAL_DB,"SELECT COUNT(*) AS n FROM external_jobs"),detections:await one(env.EXTERNAL_DB,"SELECT COUNT(*) AS n FROM external_detections"),runs:await many(env.EXTERNAL_DB,"SELECT * FROM external_runs ORDER BY started_at DESC LIMIT 5")});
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
