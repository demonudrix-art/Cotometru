const BASE="https://api.totalcorner.com/v1/";
const validTime=x=>typeof x==="string"&&/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(x);
const validOdd=x=>typeof x==="number"&&Number.isFinite(x)&&x>1;
const identity=m=>["id","h_id","a_id","h","a","l"].every(k=>typeof m?.[k]==="string"&&m[k].length>0)&&m.h_id!==m.a_id&&validTime(m.start)&&!/esoccer|e-soccer|virtual|efootball/i.test(m.l);
export function parse(m){
 if(!identity(m))throw Error("INVALID_FIXTURE");
 const bs=m.bookmakers?.filter(b=>b.slug==="betano"&&b.name.toLowerCase()==="betano")||[];
 if(bs.length!==1)throw Error("OPERATOR_MISMATCH");
 const b=bs[0],rows=new Map();
 if(!Array.isArray(b.odds_list))throw Error("NO_HISTORY");
 for(const r of b.odds_list){
  if(!Array.isArray(r)||r.length!==8||r[0]!==null||!validTime(r[4])||r[4]>=m.start)continue;
  const closed=r[7]===1;if(!closed&&r[7]!==0)throw Error("BAD_STATUS");
  if(!closed&&!r.slice(1,4).every(validOdd))throw Error("BAD_ODDS");
  const row={time:r[4],closed,odds:closed?null:r.slice(1,4)};
  if(rows.has(row.time)&&JSON.stringify(rows.get(row.time))!==JSON.stringify(row))throw Error("CONFLICTING_TIMESTAMP");
  rows.set(row.time,row);
 }
 const history=[...rows.values()].sort((a,b)=>a.time.localeCompare(b.time));
 const first=history.find(x=>!x.closed),last=history.at(-1),open=b.odds?.open;
 if(!first||!last||!open||open.time!==first.time||JSON.stringify(first.odds)!==JSON.stringify([open.home,open.draw,open.away]))throw Error("ORIGIN_MISMATCH");
 let side=null,drop=0,rise=0,progress=0,extreme=false;
 if(!last.closed){for(const i of [0,2]){const j=2-i;if(first.odds[i]<=first.odds[j])continue;const d=1-last.odds[i]/first.odds[i],r=last.odds[j]/first.odds[j]-1;side=i===0?"home":"away";drop=d;rise=r;progress=last.odds[i]<last.odds[j]?Math.max(0,Math.min(d/0.5,r)):0;extreme=last.odds[i]<last.odds[j]&&last.odds[i]<=0.5*first.odds[i]&&last.odds[j]>=2*first.odds[j];}}
 return {m,history,first,last,side,drop,rise,progress,extreme};
}
async function save(db,m,received){
 const p=parse(m);const old=await db.prepare("SELECT home_id,away_id,kickoff_raw FROM tc_betano_fixtures WHERE event_id=?").bind(m.id).first();
 if(old&&(old.home_id!==m.h_id||old.away_id!==m.a_id||old.kickoff_raw!==m.start))throw Error("FIXTURE_IDENTITY_CHANGED");
 const writes=[db.prepare("INSERT OR IGNORE INTO tc_betano_fixtures(event_id,home_id,away_id,home,away,league,kickoff_raw,calendar_utc) VALUES(?,?,?,?,?,?,?,?)").bind(m.id,m.h_id,m.a_id,m.h,m.a,m.l,m.start,received)];
 for(const x of p.history)writes.push(db.prepare("INSERT OR IGNORE INTO tc_betano_quotes VALUES(?,?,?,?,?,?,?,?)").bind(m.id,m.start,x.time,received,Number(x.closed),...(x.odds||[null,null,null])));
 writes.push(db.prepare("INSERT INTO tc_betano_shadow VALUES(?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(event_id,kickoff_raw) DO UPDATE SET first_raw=excluded.first_raw,last_raw=excluded.last_raw,side=excluded.side,drop_pct=excluded.drop_pct,rise_pct=excluded.rise_pct,progress=excluded.progress,extreme=excluded.extreme,suspended=excluded.suspended,updated_utc=excluded.updated_utc WHERE excluded.last_raw>=tc_betano_shadow.last_raw").bind(m.id,m.start,p.first.time,p.last.time,p.side,p.drop*100,p.rise*100,p.progress,Number(p.extreme),Number(p.last.closed),received));
 writes.push(db.prepare("UPDATE tc_betano_fixtures SET last_poll_utc=? WHERE event_id=?").bind(received,m.id));
 await db.batch(writes);await db.prepare("INSERT OR IGNORE INTO tc_betano_hits SELECT * FROM tc_betano_first_hit_v1 WHERE event_id=? AND kickoff_raw=?").bind(m.id,m.start).run();return p.history.length;
}
async function api(env,path,params){const url=new URL(path,BASE);url.searchParams.set("token",env.TOTALCORNER_TOKEN);for(const [k,v] of Object.entries(params))url.searchParams.set(k,String(v));const r=await fetch(url,{headers:{Accept:"application/json"},redirect:"manual",signal:AbortSignal.timeout(12000)});if(!r.ok)throw Error("HTTP_"+r.status);let j;try{j=await r.json()}catch{throw Error("NON_JSON_RESPONSE")}if(j.success!==1){const c=j.error?.code;throw Error(/^[A-Z_]{1,60}$/.test(c||"")?c:"API_FAILURE")}return j;}
async function tick(env){
 const c=await env.DB.prepare("SELECT * FROM tc_betano_config WHERE id=1").first();
 if(!c?.enabled||!c.profile_utc_confirmed||!env.TOTALCORNER_TOKEN||env.TOTALCORNER_TOKEN.startsWith("tr_"))return;
 const now=new Date(),iso=now.toISOString(),slot=iso.slice(0,16);const claim=await env.DB.prepare("INSERT OR IGNORE INTO tc_betano_ticks VALUES(?,'RUNNING',NULL)").bind(slot).run();if(claim.meta.changes!==1)return;
 let count=0;try{
 const today=iso.slice(0,10),tomorrow=new Date(+now+86400000).toISOString().slice(0,10);
 const day=[today,tomorrow].includes(c.calendar_day)?c.calendar_day:today,page=day===c.calendar_day?c.calendar_page:1;
 const cal=await api(env,"match/schedule",{date:day.replaceAll("-",""),page});
 for(const m of cal.data.filter(identity)){const kt=Date.parse(m.start.replace(" ","T")+"Z");if(kt<=+now||kt>+now+172800000)continue;await env.DB.prepare("INSERT OR IGNORE INTO tc_betano_fixtures(event_id,home_id,away_id,home,away,league,kickoff_raw,calendar_utc) VALUES(?,?,?,?,?,?,?,?)").bind(m.id,m.h_id,m.a_id,m.h,m.a,m.l,m.start,iso).run();}
 await env.DB.prepare("UPDATE tc_betano_config SET calendar_day=?,calendar_page=? WHERE id=1").bind(cal.pagination?.next?day:day===today?tomorrow:today,cal.pagination?.next?page+1:1).run();
 const pending=(await env.DB.prepare("SELECT event_id FROM tc_betano_fixtures WHERE kickoff_raw>? AND kickoff_raw<=? ORDER BY COALESCE(last_poll_utc,''),kickoff_raw LIMIT 12").bind(iso.slice(0,19).replace("T"," "),new Date(+now+172800000).toISOString().slice(0,19).replace("T"," ")).all()).results;
 for(const f of pending){await new Promise(r=>setTimeout(r,2200));const j=await api(env,"match/bookmaker_odds/"+f.event_id,{bookmaker:"betano",columns:"oddsList"});const m=j.data?.find(x=>x.id===f.event_id);try{if(!m)throw Error("NO_MATCH");await save(env.DB,m,new Date().toISOString());count++;}catch{await env.DB.prepare("UPDATE tc_betano_fixtures SET last_poll_utc=? WHERE event_id=?").bind(iso,f.event_id).run();}}
 await env.DB.prepare("UPDATE tc_betano_ticks SET status='OK',detail=? WHERE slot=?").bind(JSON.stringify({histories:count}),slot).run();
 }catch(e){const code=/^[A-Z_0-9]{1,60}$/.test(e.message||"")?e.message:"ERROR";await env.DB.prepare("UPDATE tc_betano_ticks SET status='ERROR',detail=? WHERE slot=?").bind(code,slot).run();if(["TOKEN_ERROR","NO_PERMISSION","HTTP_401","HTTP_403"].includes(code))await env.DB.prepare("UPDATE tc_betano_config SET enabled=0,blocked_reason=? WHERE id=1").bind(code).run();}
}
async function backfill(env){
 const row=await env.DB.prepare("SELECT report_json,finished_utc FROM totalcorner_trial_runs WHERE id=2 AND status='RESPONSES_OK'").first();if(!row)return;
 const reports=JSON.parse(row.report_json);for(const r of reports.filter(x=>x.name.startsWith("betano_history")))for(const m of r.data||[])await save(env.DB,m,row.finished_utc);
}
async function boundedTrial(env){
 if(!env.TOTALCORNER_TOKEN?.startsWith("tr_")||Date.now()>=Date.parse("2026-12-16T15:29:00Z"))return;
 const claim=await env.DB.prepare("INSERT OR IGNORE INTO tc_betano_trial_final(id,started_utc,status) VALUES(1,?,'RUNNING')").bind(new Date().toISOString()).run();if(claim.meta.changes!==1)return;
 let report=[];
 try{const now=new Date(),date=now.toISOString().slice(0,10).replaceAll("-","");const cal=await api(env,"match/schedule",{date,page:1});const real=cal.data.filter(identity);for(const m of real){await env.DB.prepare("INSERT OR IGNORE INTO tc_betano_fixtures(event_id,home_id,away_id,home,away,league,kickoff_raw,calendar_utc) VALUES(?,?,?,?,?,?,?,?)").bind(m.id,m.h_id,m.a_id,m.h,m.a,m.l,m.start,now.toISOString()).run();}report.push({calendar:real.length,pagination:cal.pagination});
 const j=await api(env,"match/bookmaker_odds/206098047",{bookmaker:"betano",columns:"oddsList"});const m=j.data?.find(x=>x.id==="206098047");if(!m)throw Error("NO_MATCH");const n=await save(env.DB,m,new Date().toISOString());report.push({event_id:m.id,captures:n,latest:parse(m).last.time});
 }catch(e){report.push({error:/^[A-Z_0-9]{1,60}$/.test(e.message||"")?e.message:"ERROR"});}
 await env.DB.prepare("UPDATE tc_betano_trial_final SET finished_utc=?,status=?,detail=? WHERE id=1").bind(new Date().toISOString(),report.length===2&&!report.some(x=>x.error)?"OK":"PARTIAL",JSON.stringify(report)).run();
}
async function trialRefresh(env){
 if(!env.TOTALCORNER_TOKEN?.startsWith("tr_")||Date.now()>=Date.parse("2026-12-16T15:29:00Z"))return;
 const db=env.DB;
 const claim=await db.prepare("INSERT OR IGNORE INTO tc_betano_trial_refresh(id,started_utc,status) VALUES(1,?,'RUNNING')").bind(new Date().toISOString()).run();
 if(claim.meta.changes!==1)return;
 let report={},status="ERROR";
 try{
  const event="206098047";
  const before=await db.prepare("SELECT count(*) n,max(source_time_raw) latest FROM tc_betano_quotes WHERE event_id=?").bind(event).first();
  const url=new URL("match/bookmaker_odds/"+event,BASE);url.searchParams.set("token",env.TOTALCORNER_TOKEN);url.searchParams.set("bookmaker","betano");url.searchParams.set("columns","oddsList");
  const started=Date.now();
  const r=await fetch(url,{headers:{Accept:"application/json"},redirect:"manual",signal:AbortSignal.timeout(12000)});
  report={http:r.status,duration_ms:Date.now()-started,remaining:r.headers.get("X-Rate-Limit-Remaining"),before};
  if(!r.ok)throw Error("HTTP_"+r.status);
  let j;try{j=await r.json()}catch{throw Error("NON_JSON_RESPONSE")}
  if(Number(j.success)!==1){const code=j.error?.code;throw Error(/^[A-Z_0-9]{1,60}$/.test(code||"")?code:"API_FAILURE")}
  const m=j.data?.find(x=>String(x.id)===event);if(!m)throw Error("NO_MATCH");
  const p=parse(m);const received=new Date().toISOString();await save(db,m,received);
  const after=await db.prepare("SELECT count(*) n,max(source_time_raw) latest FROM tc_betano_quotes WHERE event_id=?").bind(event).first();
  Object.assign(report,{after,new_captures:after.n-before.n,first:p.first,last:p.last,received_utc:received,source_age_s:Math.round((Date.parse(received)-Date.parse(p.last.time.replace(" ","T")+"Z"))/1000)});
  status="OK";
 }catch(e){report.error=/^[A-Z_0-9]{1,60}$/.test(e?.message||"")?e.message:"FETCH_OR_STORAGE_ERROR";}
 await db.prepare("UPDATE tc_betano_trial_refresh SET status=?,finished_utc=?,report_json=? WHERE id=1").bind(status,new Date().toISOString(),JSON.stringify(report)).run();
}
async function trialCoverage(env){
 if(!env.TOTALCORNER_TOKEN?.startsWith("tr_")||Date.now()>=Date.parse("2026-12-16T15:29:00Z"))return;
 const db=env.DB;
 const prev=await db.prepare("SELECT seq,status,report_json FROM tc_betano_trial_coverage ORDER BY seq DESC LIMIT 1").first();
 if(prev&&(prev.seq>=25||["RUNNING","STOP"].includes(prev.status)))return;
 const seq=(prev?.seq||0)+1,now=new Date(),stamp=now.toISOString(),slot=seq<=12?stamp.slice(0,16):stamp.slice(0,16)+":"+seq;
 const claim=await db.prepare("INSERT OR IGNORE INTO tc_betano_trial_coverage(seq,slot,started_utc,status) VALUES(?,?,?,'RUNNING')").bind(seq,slot,stamp).run();if(claim.meta.changes!==1)return;
 let report={},status="ERROR";
 try{
 let endpoint,params,event=null;
 if(seq===13){endpoint="match/today";params={type:"upcoming",columns:"odds",page:4};}
 else if(seq===14){endpoint="match/schedule";params={date:new Date(+now+86400000).toISOString().slice(0,10).replaceAll("-",""),include_esoccer:0,page:1};}
 else if(seq===15||seq===16||seq===25){
 const known=(await db.prepare("SELECT event_id FROM tc_betano_fixtures WHERE event_id IN ('206098047','204333974') AND kickoff_raw>? ORDER BY CASE WHEN event_id=? THEN 0 ELSE 1 END LIMIT 1").bind(stamp.slice(0,19).replace("T"," "),seq===16?"204333974":"206098047").first());
 if(known)event=known.event_id;
 else {const fallback=await db.prepare("SELECT event_id FROM tc_betano_fixtures WHERE kickoff_raw>? ORDER BY COALESCE(last_poll_utc,''),kickoff_raw LIMIT 1").bind(stamp.slice(0,19).replace("T"," ")).first();if(!fallback)throw Error("NO_FUTURE_FIXTURE");event=fallback.event_id;}
 }
 else if(seq>=17){
 const row=await db.prepare("SELECT f.event_id FROM tc_betano_fixtures f WHERE f.kickoff_raw>? AND f.kickoff_raw<=? AND NOT EXISTS(SELECT 1 FROM tc_betano_trial_coverage c WHERE json_extract(c.report_json,'$.event_id')=f.event_id) ORDER BY CASE WHEN lower(f.home) LIKE '%chichester%' OR lower(f.home) LIKE '%welwalo%' OR lower(f.home) LIKE '%koge%' OR lower(f.home) LIKE '%køge%' THEN 0 ELSE 1 END,f.kickoff_raw,f.event_id LIMIT 1").bind(stamp.slice(0,19).replace("T"," "),new Date(+now+172800000).toISOString().slice(0,19).replace("T"," ")).first();
 if(row)event=row.event_id;else {const fallback=await db.prepare("SELECT event_id FROM tc_betano_fixtures WHERE kickoff_raw>? ORDER BY COALESCE(last_poll_utc,''),kickoff_raw LIMIT 1").bind(stamp.slice(0,19).replace("T"," ")).first();if(!fallback)throw Error("NO_FUTURE_FIXTURE");event=fallback.event_id;}
 }
 else if(seq===1||seq===2||seq===3){
 endpoint="match/today";params={type:"upcoming",columns:"odds",page:seq};
 }else if(seq===4||seq===12){event="206098047"}
 else if(seq===5||seq===11){event="204333974"}
 else{
 const row=await db.prepare("SELECT f.event_id FROM tc_betano_fixtures f WHERE f.kickoff_raw>? AND f.kickoff_raw<=? AND f.event_id NOT IN ('206098047','204333974') AND NOT EXISTS(SELECT 1 FROM tc_betano_trial_coverage c WHERE json_extract(c.report_json,'$.event_id')=f.event_id) ORDER BY f.kickoff_raw,f.event_id LIMIT 1").bind(stamp.slice(0,19).replace("T"," "),new Date(+now+172800000).toISOString().slice(0,19).replace("T"," ")).first();
 if(!row){event="206098047"}else event=row.event_id;
 }
 if(event){endpoint="match/bookmaker_odds/"+event;params={bookmaker:"betano",columns:"oddsList"};}
 report={endpoint,event_id:event,params};
 const u=new URL(endpoint,BASE);u.searchParams.set("token",env.TOTALCORNER_TOKEN);for(const [k,v] of Object.entries(params))u.searchParams.set(k,String(v));
 const t=Date.now();const r=await fetch(u,{headers:{Accept:"application/json"},redirect:"manual",signal:AbortSignal.timeout(12000)});
 Object.assign(report,{http:r.status,duration_ms:Date.now()-t,rate_window_remaining:r.headers.get("X-Rate-Limit-Remaining")});
 if(!r.ok)throw Error("HTTP_"+r.status);
 let j;try{j=await r.json()}catch{throw Error("NON_JSON_RESPONSE")}
 if(Number(j.success)!==1){const code=j.error?.code;throw Error(/^[A-Z_0-9]{1,60}$/.test(code||"")?code:"API_FAILURE")}
 if(!Array.isArray(j.data))throw Error("INVALID_DATA");
 if(!event){
 const future=j.data.filter(m=>identity(m)&&Date.parse(m.start.replace(" ","T")+"Z")>+now);
 for(const m of future)await db.prepare("INSERT OR IGNORE INTO tc_betano_fixtures(event_id,home_id,away_id,home,away,league,kickoff_raw,calendar_utc) VALUES(?,?,?,?,?,?,?,?)").bind(m.id,m.h_id,m.a_id,m.h,m.a,m.l,m.start,stamp).run();
 Object.assign(report,{calendar_rows:j.data.length,future_football:future.length,pagination:j.pagination,leagues:[...new Set(future.map(x=>x.l))]});status="OK";
 }else{
 const m=j.data.find(x=>String(x.id)===event);if(!m){status="NO_MATCH"}else{
 const before=await db.prepare("SELECT count(*) n,max(source_time_raw) latest FROM tc_betano_quotes WHERE event_id=?").bind(event).first();
 const b=m.bookmakers?.find(x=>x.slug==="betano");
 if(!b){status="NO_BETANO"}else{
 const p=parse(m);const received=new Date().toISOString();await save(db,m,received);
 const after=await db.prepare("SELECT count(*) n,max(source_time_raw) latest FROM tc_betano_quotes WHERE event_id=?").bind(event).first();
 Object.assign(report,{fixture:m.h+" - "+m.a,league:m.l,before,after,new_captures:after.n-before.n,first:p.first,last:p.last,received_utc:received,source_age_s:Math.round((Date.parse(received)-Date.parse(p.last.time.replace(" ","T")+"Z"))/1000)});status="OK";
 }
 }
 }
 }catch(e){const code=/^[A-Z_0-9]{1,60}$/.test(e?.message||"")?e.message:"FETCH_OR_STORAGE_ERROR";report.error=code;if(["TOKEN_ERROR","NO_PERMISSION","HTTP_401","HTTP_403","HTTP_429","TOO_MANY_REQUEST","TRIAL_EXPIRED","TRIAL_LIMIT_REACHED","TRIAL_QUOTA_EXCEEDED"].includes(code)||/QUOTA|TRIAL|LIMIT/.test(code))status="STOP";}
 await db.prepare("UPDATE tc_betano_trial_coverage SET status=?,finished_utc=?,report_json=? WHERE seq=?").bind(status,new Date().toISOString(),JSON.stringify(report),seq).run();
}
export default {async fetch(){return new Response("Not found",{status:404})},async scheduled(event,env,ctx){ctx.waitUntil((async()=>{if(!(await env.DB.prepare("SELECT 1 FROM tc_betano_quotes LIMIT 1").first()))await backfill(env);for(let i=0;i<13;i++){const before=await env.DB.prepare("SELECT seq,status FROM tc_betano_trial_coverage ORDER BY seq DESC LIMIT 1").first();if(before?.seq>=25||["RUNNING","STOP"].includes(before?.status))break;await trialCoverage(env);const after=await env.DB.prepare("SELECT seq,status FROM tc_betano_trial_coverage ORDER BY seq DESC LIMIT 1").first();if(!after||after.seq===(before?.seq||0)||after.seq>=25||["STOP","RUNNING"].includes(after.status))break;await new Promise(r=>setTimeout(r,2600));}await tick(env)})())}};