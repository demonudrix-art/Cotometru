import {WorkerEntrypoint} from 'cloudflare:workers';
import {makeCaptureHandler,liveProofColumns,strictPartialCandidate,LOCAL_PARTIAL} from './live-edge.mjs';
import {runMarketShadow} from '../market-shadow.mjs';
import {registerSimulation,recordVerifiedOutcome} from './writer.mjs';
const DAY=86400000, M=60000, liveModel='live-persistence-v0.1.0', preModel='prematch-persistence-v0.1.0';
const timeout=(n)=>new Date(n).toISOString();
const outcome=['1','X','2'];
export function rates(row){const a=[row.p1,row.px,row.p2];if(!a.every(v=>Number.isFinite(v)&&v>1&&v<=300))return null;const t=a.reduce((s,v)=>s+1/v,0);if(t<0.98||t>1.3)return null;return a.map(v=>1/v/t);}
export function pick(now,old,minMove){
 const q=rates(now),prev=rates(old);if(!q||!prev)return null;
 const w=q.map((v,i)=>v*Math.sqrt(v/prev[i])),norm=w.reduce((x,y)=>x+y,0),model=w.map(v=>v/norm);
 const i=model.indexOf(Math.max(...model)),odds=[now.p1,now.px,now.p2][i],lift=model[i]-q[i];
 return lift>=minMove&&odds>=1.55&&odds<=3.75?{choice:outcome[i],odds,lift,model,q}:null;
}
const age=(r,at)=>at-Date.parse(r.captured_utc);
export function candidateLive(now,older,at){
 if(age(now,at)<0||age(now,at)>80000||!['R1','R2'].includes(now.period)||!Number.isInteger(now.minute)||now.minute<15||now.minute>70||!now.fixture||!Number.isFinite(Date.parse(now.kickoff_utc))||!Number.isInteger(now.home_score)||!Number.isInteger(now.away_score))return null;
 const old=older.find(r=>r.event_id===now.event_id&&r.period===now.period&&r.home_score===now.home_score&&r.away_score===now.away_score&&now.minute-r.minute>=1&&now.minute-r.minute<=4&&Date.parse(now.captured_utc)-Date.parse(r.captured_utc)>=45000&&Date.parse(now.captured_utc)-Date.parse(r.captured_utc)<=240000);
 const p=old&&pick(now,old,0.015);return p?{now,old,p}:null;
}
const selected=(x,phase,version,at)=>({phase,event_id:x.now.event_id,fixture:x.now.fixture,model_version:version,kickoff_utc:timeout(Date.parse(x.now.kickoff_utc)),cutoff_utc:phase==='LIVE'?timeout(Date.parse(x.now.captured_utc)):timeout(at),choice:x.p.choice,odds_bp:Math.round(x.p.odds*10000),rationale:phase==='LIVE'?'Persistență experimentală între două capturi cu același scor și aceeași repriză.':'Persistență experimentală între două capturi înainte de start.',evidence:{captures:[x.old,x.now],baseline_1X2:x.p.q,model_1X2:x.p.model}});
const rows=async(db,sql,...params)=>(await db.prepare(sql).bind(...params).all()).results;
async function save(env,x,phase,version,at){
 if(phase==='LIVE'){
  const known=await env.RADAR_DB.prepare('SELECT sport_id,kickoff_utc FROM event_catalog WHERE event_id=?').bind(x.now.event_id).first();
  if(known?.sport_id!==5||Date.parse(known.kickoff_utc)!==Date.parse(x.now.kickoff_utc))return false;
 }
 const already=await env.ORION_DB.prepare('SELECT id FROM orion_predictions_v1 WHERE event_id=? AND model_version=?').bind(x.now.event_id,version).first();if(already)return false;
 return !!await registerSimulation(env.ORION_DB,selected(x,phase,version,at),{enforceCaps:true});
}
async function live(env,at,limit,strict=false,newestRunMs=null){
 if(!limit)return {recent:0,candidates:0,registered:0};
 const sql='SELECT event_id,fixture,kickoff_utc,captured_utc,period,minute,home_score,away_score,p1,px,p2'+(strict?liveProofColumns:'')+' FROM live_snapshots WHERE captured_utc>=? ORDER BY captured_utc DESC LIMIT 48';
 const r=await rows(env.RADAR_DB,sql,timeout(at-240000));
 const seen=new Set(), candidates=[];
 for(const a of r){if(seen.has(a.event_id))continue;seen.add(a.event_id);const c=strict?strictPartialCandidate(candidateLive,a,r,at,newestRunMs):candidateLive(a,r,at);if(c)candidates.push(c);}
 candidates.sort((a,b)=>b.p.lift-a.p.lift||a.now.event_id-b.now.event_id);
 let registered=0;for(const c of candidates.slice(0,8)){if(registered>=limit)break;if(await save(env,c,'LIVE',liveModel,at))registered++;}
 return {recent:r.length,candidates:candidates.length,registered};
}
async function prematch(env,at,limit){
 if(!limit)return 0;
 const r=await rows(env.RADAR_DB,'SELECT event_id,fixture,kickoff_utc FROM event_catalog WHERE kickoff_utc>=? AND kickoff_utc<? AND sport_id=5 ORDER BY kickoff_utc LIMIT 12',timeout(at+45*M),timeout(at+120*M));
 let registered=0;
 for(const f of r){
   if(registered>=limit)break;
   const now=await env.RADAR_DB.prepare('SELECT captured_utc,p1,px,p2,event_offer_status FROM quote_snapshots WHERE event_id=? AND captured_utc<=? ORDER BY captured_utc DESC LIMIT 1').bind(f.event_id,timeout(at)).first();
   if(!now||age(now,at)>15*M)continue;
   const earlier=await env.RADAR_DB.prepare('SELECT captured_utc,p1,px,p2,event_offer_status FROM quote_snapshots WHERE event_id=? AND captured_utc<=? ORDER BY captured_utc DESC LIMIT 1').bind(f.event_id,timeout(Date.parse(now.captured_utc)-15*M)).first();
   if(!earlier||earlier.event_offer_status!==now.event_offer_status||Date.parse(now.captured_utc)-Date.parse(earlier.captured_utc)>90*M)continue;
   const p=pick(now,earlier,0.003);
   if(p&&await save(env,{now:{...f,...now},old:earlier,p},'PREMATCH',preModel,at))registered++;
 }
 return registered;
}
async function settle(env,at){
 // Read only exact event IDs from the existing result feed. No guesses/final scores
 // inferred from LIVE; conflicting/missing verification remains PENDING.
 const pending=await rows(env.ORION_DB,'SELECT p.id,p.event_id,p.kickoff_utc FROM orion_projection_v1 x JOIN orion_predictions_v1 p ON p.id=x.prediction_id WHERE x.status=? ORDER BY x.prediction_id DESC LIMIT 60','PENDING');
 const due=pending.filter(p=>Date.parse(p.kickoff_utc)<=at-95*M).slice(0,24);
 if(!due.length)return 0;
 const ids=[...new Set(due.map(x=>x.event_id))],q=ids.map(()=>'?').join(',');
 const finals=await rows(env.RADAR_DB,'SELECT m.event_id,m.checked_utc,m.winner_1x2,s.winner FROM match_results m JOIN settlements s ON s.event_id=m.event_id WHERE m.event_id IN ('+q+') AND m.verified=1 AND m.event_status=? AND m.period_status=?',...ids,'FINISHED','FIN');
 let n=0;
 for(const p of due){const v=finals.find(x=>x.event_id===p.event_id);if(!v||!outcome.includes(v.winner_1x2)||v.winner!==v.winner_1x2)continue;
   await recordVerifiedOutcome(env.ORION_DB,{prediction_id:p.id,outcome:v.winner_1x2,verified:true,evidence_ref:'Verified match_results and settlements; event '+p.event_id+'; '+v.checked_utc});n++;}
 return n;
}
export function feedPolicy(feed,at){
 const t=at-Date.parse(feed?.observed_utc);
 if(!Number.isFinite(t)||t< -30000||t>360000)return 'FEED_STALE';
 if(feed.status==='ok')return 'OK';
 if(feed.status!=='warn'||!/^Cote incomplete:/.test(feed.detail??''))return 'FEED_STALE';
 let m;try{m=JSON.parse(feed.metric_json)}catch{return 'FEED_STALE';}
 const r=m?.redundancy, notes=r?.notes??'';
 const n=Number(notes.match(/\bunresolved_incomplete=(\d+)\b/)?.[1]);
 return Number.isInteger(n)&&n>0&&r.unresolved===n&&r.primary_errors===0&&r.stale_rejected===0
   &&m.guardian_status==='DEGRADED'&&m.guardian_unresolved===n&&m.guardian_missing_quotes===n
   &&Number.isFinite(m.sample_age_sec)&&m.sample_age_sec>=0&&m.sample_age_sec<=80
   &&Number.isFinite(m.guardian_age_sec)&&m.guardian_age_sec>=0&&m.guardian_age_sec<=180
   &&/\bprovider_absent=0\b/.test(notes)&&/\bunresolved_absent=0\b/.test(notes)
   ? 'FEED_PARTIAL' : 'FEED_STALE';
}
// Pulse and Guardian count different universes. A verified LIVE fixture is not
// blocked merely because Guardian saw an unrelated incomplete offer.
function liveFeedPolicy(feed,at){
 const base=feedPolicy(feed,at);if(base!=='FEED_STALE')return base;
 if(feed?.status!=='warn'||!/^Cote incomplete:/.test(feed?.detail??''))return 'FEED_STALE';
 const elapsed=at-Date.parse(feed.observed_utc);
 if(!Number.isFinite(elapsed)||elapsed< -30000||elapsed>180000)return 'FEED_STALE';
 let m;try{m=JSON.parse(feed.metric_json)}catch{return 'FEED_STALE';}
 const r=m?.redundancy, guardian=m?.guardian_unresolved, notes=r?.notes;
 // Only use local evidence when both monitors explicitly delimit the issue
 // to incomplete offers, most queried events remain healthy, and telemetry is current.
 const n=guardian,t=Math.max(0,elapsed)/1000;
 const counts=typeof notes==='string'&&Object.fromEntries(
   ['provider_absent','offer_incomplete','unresolved_absent','unresolved_incomplete'].map(k=>{
     const x=[...notes.matchAll(new RegExp('(?:^|[; ])'+k+'=(\\d+)(?=;| |$)','g'))];
     return [k,x.length===1?Number(x[0][1]):null];
   }));
 const fresh=(v,max)=>Number.isFinite(v)&&v>=0&&v+t<=max;
 const rAge=at-Date.parse(r?.checked_utc);
 if(elapsed>=-5000&&elapsed<=75000&&Number.isFinite(rAge)&&rAge>=-5000&&rAge<=90000
    &&Number.isInteger(n)&&n>=1&&m.guardian_status==='DEGRADED'&&m.guardian_missing_quotes===n
    &&Number.isInteger(r?.requested)&&r.requested>=Math.max(n*2,n+2)
    &&r.primary_errors===0&&Number.isInteger(r.primary_missing)&&r.primary_missing>=n&&r.primary_missing<=r.requested
    &&r.unresolved===n&&Number.isInteger(r.stale_rejected)&&r.stale_rejected>=1&&r.stale_rejected<=n
    &&counts?.provider_absent===0&&counts.unresolved_absent===0&&counts.unresolved_incomplete===n
    &&counts.offer_incomplete===r.primary_missing
    &&fresh(m.sample_age_sec,80)&&fresh(m.scan_run_age_sec,90)&&fresh(m.catalog_age_sec,150)
    &&fresh(m.guardian_age_sec,150))return LOCAL_PARTIAL;

 const redundancyAge=at-Date.parse(r?.checked_utc);
 if(!r||typeof notes!=='string'||!Number.isInteger(guardian)||guardian<1
    ||m.guardian_status!=='DEGRADED'||m.guardian_missing_quotes!==guardian
    ||!Number.isFinite(m.sample_age_sec)||m.sample_age_sec<0||m.sample_age_sec>80
    ||!Number.isFinite(m.guardian_age_sec)||m.guardian_age_sec<0||m.guardian_age_sec+Math.max(0,elapsed)/1000>180
    ||!Number.isFinite(redundancyAge)||redundancyAge< -30000||redundancyAge>180000
    ||!Number.isInteger(r.requested)||r.requested<1
    ||r.primary_errors!==0||r.primary_missing!==0||r.stale_rejected!==0||r.unresolved!==0
    ||!/\bprovider_absent=0\b/.test(notes)||!/\boffer_incomplete=0\b/.test(notes)
    ||!/\bunresolved_absent=0\b/.test(notes)||!/\bunresolved_incomplete=0\b/.test(notes))return 'FEED_STALE';
 return 'FEED_PARTIAL';
}
const priorityRunSQL=`SELECT priority.updated_utc AS pause_utc,
 runs.started_utc,runs.saved,runs.error IS NULL AS successful
 FROM sb_cutremur_priority_mode_v1 priority
 CROSS JOIN (SELECT started_utc,saved,error FROM live_runs ORDER BY id DESC LIMIT 2) runs
 WHERE priority.id=1 AND priority.legacy_live_paused=1
 ORDER BY runs.started_utc DESC`;
async function resolveLiveHealth(feed,at,db){
 const base=liveFeedPolicy(feed,at);
 if(base!=='FEED_STALE')return {policy:base};
 const detail=feed?.detail??'';
 const legacyPause=feed?.status==='down'&&/^Scannerul de cote nu mai confirmă procesarea \(ultima rulare \d+s\)$/.test(detail);
 const archiveWarning=feed?.status==='warn'&&/^Superbet online: \d+ valide, \d+ absente din ofertă$/.test(detail);
 if(!legacyPause&&!archiveWarning)return {policy:base};
 const age=at-Date.parse(feed.observed_utc);let m;
 try{m=JSON.parse(feed.metric_json)}catch{return {policy:base};}
 if(!Number.isFinite(age)||age< -5000||age>135000)return {policy:base};
 if(legacyPause){
   if(m?.source!=='scanner+live_snapshots+catalog'
     ||!Number.isFinite(m.catalog_age_sec)||m.catalog_age_sec<0||m.catalog_age_sec+Math.max(age,0)/1000>150)return {policy:base};
 }else{
   // Documented system-pulse producer: OK coverage and verified archive,
   // but a small number of offers are absent or invalid. Only the strict archived LIVE path
   // may continue; this is not evidence that a specific event or PREMATCH is OK.
   if(!m||m.archive_verified!==1||!Number.isSafeInteger(m.received)||m.received<1
     ||!Number.isSafeInteger(m.invalid)||m.invalid<0||m.invalid>1||m.invalid>m.received/1000
     ||!Number.isSafeInteger(m.valid)||m.valid<1||m.valid!==m.received-m.invalid
     ||!Number.isSafeInteger(m.missing)||m.missing<0
     ||m.missing+m.invalid<1||m.missing+m.invalid>m.received/20
     ||!Number.isFinite(m.age_sec)||m.age_sec<0
     ||detail!==`Superbet online: ${m.valid} valide, ${m.missing} absente din ofertă`)return {policy:base};
   if(m.age_sec+Math.max(age,0)/1000>80)return {policy:base,retryFreshPulse:m.age_sec<80};
 }
 try{
   const r=(await db.prepare(priorityRunSQL).all()).results??[];
   const [head,prev]=r;
   const h=Date.parse(head?.started_utc),p=Date.parse(prev?.started_utc),pause=Date.parse(head?.pause_utc);
   if(r.length!==2||!Number.isFinite(h)||!Number.isFinite(p)||!Number.isFinite(pause)
     ||head.pause_utc!==prev.pause_utc||pause>p||h>at||at-h>80000||h-p<35000||h-p>95000
     ||!r.every(x=>x.successful===1&&Number.isInteger(x.saved)&&x.saved>0))return {policy:base};
   return {policy:LOCAL_PARTIAL,newestRunMs:h,priorityCollector:true};
 }catch{return {policy:base};}
}
export async function run(env,at=Date.now(),slot=at){
 if(env.ORION_SINGLE_SIMULATIONS_PAUSED==='1'){
  const settled=new Date(slot).getUTCMinutes()===0?await settle(env,at):0;
  return {state:'SINGLES_PAUSED',registered:0,prematch:0,settled,checked_at:timeout(at)};
 }
 const start=new Date(at);start.setUTCHours(0,0,0,0);
 const spend=await env.ORION_DB.prepare('SELECT count(*) AS n FROM orion_predictions_v1 WHERE registered_utc>=? AND registered_utc<?').bind(start.toISOString(),timeout(start.getTime()+DAY)).first();
 const remaining=Math.max(0,12-Number(spend?.n||0));
 const feed=await env.RADAR_DB.prepare("SELECT status,observed_utc,detail,metric_json FROM sb_radar_pulse_state_v1 WHERE component='feed'").first();
 const policy=feedPolicy(feed,at), fresh=policy==='OK'||policy==='FEED_PARTIAL';
 const liveHealth=await resolveLiveHealth(feed,at,env.RADAR_DB), livePolicy=liveHealth.policy, liveFresh=livePolicy==='OK'||livePolicy==='FEED_PARTIAL'||livePolicy===LOCAL_PARTIAL;
 const step=await live(env,at,liveFresh?Math.min(2,remaining):0,livePolicy===LOCAL_PARTIAL,liveHealth.newestRunMs);
 const isHour=new Date(slot).getUTCMinutes()===0;
 const pre=isHour&&fresh?await prematch(env,at,Math.min(2,remaining-step.registered)):0;
 const settled=isHour?await settle(env,at):0;
 return {...step,prematch:pre,settled,checked_at:timeout(at),state:!liveFresh?livePolicy:remaining?(livePolicy===LOCAL_PARTIAL?'FEED_PARTIAL':livePolicy):'DAILY_CAP',...(livePolicy===LOCAL_PARTIAL?{match_level_guard:true,...(liveHealth.priorityCollector?{priority_collector_guard:true}:{})}:{})};
}
const state=(db,r)=>db.prepare('INSERT INTO orion_runner_state_v1(id,checked_utc,status,summary_json) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,summary_json=excluded.summary_json').bind(r.checked_at,r.state,JSON.stringify(r)).run();
export default {
 fetch(){return new Response('Not found',{status:404});},
 async scheduled(event,env,ctx){
 ctx.waitUntil(runMarketShadow(env,Date.now(),event.scheduledTime).catch(()=>{console.warn('ORION market shadow unavailable');}));
 ctx.waitUntil((async()=>{
  try{const r=await run(env,Date.now(),event.scheduledTime);
  let notifications='disabled';
  if(env.ORION_FCM_RUNNER_ENABLED==='1'&&env.ORION_FCM){try{const t=await env.ORION_FCM.deliverOrion();notifications=['disabled','quiet','paused','idle','checked','unavailable'].includes(t?.state)?t.state:'unavailable';}catch{notifications='unavailable';}}
  await state(env.ORION_DB,{...r,notifications});}
  catch(e){await state(env.ORION_DB,{checked_at:timeout(Date.now()),state:'ERROR'}).catch(()=>{});throw new Error('ORION runner unavailable');}
 })());}
};

const processCapture=makeCaptureHandler({candidateLive,feedPolicy:resolveLiveHealth,save:(env,x,at)=>save(env,x,'LIVE',liveModel,at)});
export class OrionCaptureInternal extends WorkerEntrypoint {
 async notify(captures){if(this.env.ORION_SINGLE_SIMULATIONS_PAUSED==='1'||this.env.ORION_CAPTURE_INTAKE!=='1')return {status:'DISABLED',registered:0};return processCapture(this.env,captures);}
}
