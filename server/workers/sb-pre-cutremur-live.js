// Observational pre-match market monitor. No betting instructions, transactions, or synthetic prices.
export const MODEL_VERSION="OBSERVED_CHECKPOINTS_V1";
// V2 records observations; it does not change the V1 stage thresholds.
export function checkpointMemory(timeline){
 const transitions=[],episodes=[],dwell=[0,0,0,0,0];let prev=null,peak=null,maxZone=1,first4=null,last4=null,reentries=0,lastState="",state="MONITORING",gapMinutes=0,peakDrop=0,maxRebound=0,entryVelocity=null,entryDrop=null,first3=null;
 for(const p of timeline){
  const z=p.zone,dt=time(p.at),drop=Number(p.drop_pct),v=p.velocity_pp;
  maxZone=Math.max(maxZone,z);peakDrop=Math.max(peakDrop,drop);maxRebound=Math.max(maxRebound,peakDrop-drop);
  if(prev){const m=Math.max(0,(dt-time(prev.at))/MIN);dwell[prev.zone-1]+=Math.min(15,m);gapMinutes+=Math.max(0,m-15);}
  if(z===3&&!first3)first3=p.at;
  if(z===4){
   if(!prev||prev.zone!==4){if(first4)reentries++;else{first4=p.at;entryVelocity=v;entryDrop=drop;}last4=p.at;episodes.push({entered_utc:p.at,last_observed_utc:p.at,exit_utc:null,entry_drop_pct:drop,velocity_pp:v,observed_span_min:0});}
   const e=episodes[episodes.length-1];e.last_observed_utc=p.at;e.observed_span_min=n2((dt-time(e.entered_utc))/MIN);
  }else if(prev?.zone===4){const e=episodes[episodes.length-1];e.exit_utc=p.at;}
  if(first4)peak=peak===null?drop:Math.max(peak,drop);
  const retreat=peak===null?null:n2(Math.max(0,peak-drop));
  state=z===5?"EXTREME":z===4?(reentries?"REACCELERATION":"ACTIVE"):!first4?(z===3?"PRE":z===2?"ANOMALY":"MONITORING"):retreat>=10?"WITHDRAWAL":retreat<=6&&drop>=40?"CONSOLIDATION":"AFTER_ACCEL_UNCERTAIN";
  if(!prev||z!==prev.zone||state!==lastState)transitions.push({at:p.at,zone:z,state,drop_pct:drop,velocity_pp:v,prices:[p.p1,p.px,p.p2]});
  prev=p;lastState=state;
 }
 return {model:"ACCELERATION_SHADOW_V2",state,max_zone:maxZone,first_acceleration_utc:first4,last_acceleration_entry_utc:last4,entries:episodes.length,reentries,exits:episodes.filter(e=>e.exit_utc!==null&&!(timeline[timeline.length-1]?.zone===5&&e.exit_utc===timeline[timeline.length-1]?.at)).length,peak_drop_pct:n2(peakDrop),rebound_from_acc_peak_pp:peak===null?null:n2(Math.max(0,peak-Number(prev?.drop_pct))),max_rebound_pp:n2(maxRebound),first_entry_drop_pct:entryDrop,first_entry_velocity_pp:entryVelocity,pre_to_acc_min:first3&&first4&&time(first4)>=time(first3)?n2((time(first4)-time(first3))/MIN):null,estimated_minutes_by_zone:dwell.map(n2),unobserved_gap_minutes:n2(gapMinutes),episodes,transitions};
}
const newestAcceleration=x=>x.memory?.last_acceleration_entry_utc||x.stages?.[4]?.at;
async function saveCheckpointMemory(db,snapshot){
 const statements=snapshot.items.filter(x=>x.memory?.max_zone>=2).map(x=>db.prepare("INSERT INTO sb_pre_checkpoint_memory_v2(event_id,kickoff_utc,fixture,captured_utc,zone,max_zone,shadow_state,memory_json,updated_utc) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(event_id,kickoff_utc) DO UPDATE SET fixture=excluded.fixture,captured_utc=excluded.captured_utc,zone=excluded.zone,max_zone=excluded.max_zone,shadow_state=excluded.shadow_state,memory_json=excluded.memory_json,updated_utc=excluded.updated_utc WHERE excluded.captured_utc>sb_pre_checkpoint_memory_v2.captured_utc OR (excluded.captured_utc=sb_pre_checkpoint_memory_v2.captured_utc AND excluded.memory_json<>sb_pre_checkpoint_memory_v2.memory_json)").bind(x.event_id,x.kickoff_utc,x.fixture,x.captured_utc,x.zone,x.memory.max_zone,x.memory.state,JSON.stringify(x.memory),snapshot.computed_utc));
 for(let i=0;i<statements.length;i+=20)await db.batch(statements.slice(i,i+20));
}

const MIN=60000, HOUR=3600000,MAX_EVENTS=1000,MAX_REPLAYS=60,MAX_POINTS=1000;
const time=v=>typeof v==="string"?Date.parse(v):NaN;
const valid=p=>p&&[p.p1,p.px,p.p2].every(v=>Number.isFinite(Number(v))&&Number(v)>1);
const iso=n=>new Date(n).toISOString();
const n2=n=>Math.round(n*100)/100;
export const CANDIDATE_SQL="SELECT q.event_id,q.fixture,q.kickoff_utc,q.captured_utc,q.p1,q.px,q.p2,b.captured_utc baseline_utc,b.p1 opening_1,b.px opening_x,b.p2 opening_2,e.detected_utc FROM quote_state q JOIN event_catalog c ON c.event_id=q.event_id AND c.sport_id=5 JOIN quote_snapshots b ON b.id=(SELECT s.id FROM quote_snapshots s WHERE s.event_id=q.event_id AND s.captured_utc<q.kickoff_utc AND s.p1>1 AND s.px>1 AND s.p2>1 ORDER BY s.captured_utc LIMIT 1) LEFT JOIN sb_cutremur_extreme_v2 e ON e.event_id=q.event_id AND e.kickoff_utc=q.kickoff_utc WHERE q.settled=0 AND q.kickoff_utc>? AND q.kickoff_utc<? AND q.captured_utc<q.kickoff_utc AND q.p1>1 AND q.px>1 AND q.p2>1 AND NOT EXISTS(SELECT 1 FROM match_results r WHERE r.event_id=q.event_id AND r.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED')) ORDER BY q.kickoff_utc LIMIT 1001";
export function possible(r){
 return Boolean(r.detected_utc||r.opening_1>r.opening_2&&r.p1<=.85*r.opening_1&&r.p2>r.opening_2||r.opening_2>r.opening_1&&r.p2<=.85*r.opening_2&&r.p1>r.opening_1);
}
export function checkpoints(row,raw,news=[],now=Date.now(),research=false){
 const kickoff=time(row.kickoff_utc),stamp=time(row.captured_utc);
 if(!Number.isFinite(kickoff)||kickoff<=now||!Number.isFinite(stamp)||stamp>now+10000||!valid(row)||raw.length>MAX_POINTS)return null;
 const pts=raw.filter(p=>valid(p)&&Number.isFinite(time(p.captured_utc))&&time(p.captured_utc)<kickoff&&time(p.captured_utc)<=stamp).map(p=>({...p,p1:Number(p.p1),px:Number(p.px),p2:Number(p.p2)})).sort((a,b)=>time(a.captured_utc)-time(b.captured_utc));
 if(!pts.length)return null;
 const first=pts[0],last=pts[pts.length-1];
 if(first.captured_utc!==row.baseline_utc||last.captured_utc!==row.captured_utc||['p1','px','p2'].some(k=>last[k]!==Number(row[k])))return null;
 const side=first.p1>first.p2?"1":first.p2>first.p1?"2":null,target=side==="1"?"p1":"p2",other=side==="1"?"p2":"p1",opening=first[target];
 const stages={},timeline=[];let prior=0,j=0;
 const actual=time(row.detected_utc);
 for(let i=0;i<pts.length;i++){
  const p=pts[i],t=time(p.captured_utc),prev=pts[i-1];while(j<i&&t-time(pts[j].captured_utc)>15*MIN)j++;
  const drop=side?100*(1-p[target]/opening):0;
  const velocity=j<i?100*(pts[j][target]-p[target])/opening:null;
  const persistent=!!prev&&prev[target]<opening&&p[target]<=prev[target];
  const divergence=side&&p[other]>first[other];
  let z=1;if(drop>=15&&divergence)z=2;if(drop>=25&&divergence&&persistent)z=3;if(drop>=40&&divergence&&persistent&&velocity!==null&&velocity>=3)z=4;if(Number.isFinite(actual)&&actual<=t)z=5;
  if(!stages[z])stages[z]={at:p.captured_utc,prices:[p.p1,p.px,p.p2]};
  timeline.push({at:p.captured_utc,p1:p.p1,px:p.px,p2:p.p2,zone:z,drop_pct:n2(drop),velocity_pp:velocity===null?null:n2(velocity)});
  prior=z;
 }
 const current=timeline[timeline.length-1];if(Number.isFinite(actual)&&actual<=now){current.zone=5;stages[5]||={at:row.detected_utc,prices:null};}
 const memory=checkpointMemory(timeline);
 if(current.zone<2&&memory.max_zone<2&&!research)return {zone:1};
 const age=Math.max(0,now-stamp),reference=stages[current.zone]?.at||current.at,ref=time(reference);
 const related=news.filter(n=>Number(n.event_id)===Number(row.event_id)&&n.kickoff_utc===row.kickoff_utc&&/^https?:\/\//i.test(String(n.url||""))).slice(0,3).map(n=>({title:String(n.title||"").slice(0,280),source:String(n.source||"").slice(0,120),url:n.url,published_utc:n.published_utc,first_seen_utc:n.first_seen_utc,verified:["MANUAL_VERIFIED","RETROSPECTIVE_VERIFIED"].includes(n.match_status),known_at_checkpoint:Number.isFinite(time(n.published_utc))&&Number.isFinite(time(n.first_seen_utc))&&time(n.published_utc)<=ref&&time(n.first_seen_utc)<=ref}));
 const step=Math.max(1,Math.ceil(timeline.length/80)),graph=timeline.filter((p,i)=>i===0||i===timeline.length-1||i%step===0||p.zone!==timeline[i-1]?.zone);
 return {event_id:row.event_id,fixture:row.fixture,kickoff_utc:row.kickoff_utc,captured_utc:row.captured_utc,zone:current.zone,stages,opening:[first.p1,first.px,first.p2],current:[last.p1,last.px,last.p2],observed_side:side,drop_pct:current.drop_pct,age_s:Math.floor(age/1000),fresh_observation:age<=7*MIN,graph,news:related,cause:"Motiv neconfirmat",actual_extreme_utc:row.detected_utc||null,points:pts.length,memory};
}
export async function collectCheckpointSnapshot(db,now=Date.now()){
 const all=(await db.prepare(CANDIDATE_SQL).bind(iso(now),iso(now+48*HOUR)).all()).results||[];
 const remembered=(await db.prepare("SELECT event_id,kickoff_utc FROM sb_pre_checkpoint_memory_v2 WHERE kickoff_utc>? AND kickoff_utc<? AND max_zone>=2 LIMIT 1000").bind(iso(now),iso(now+48*HOUR)).all()).results||[];
 const keys=new Set(remembered.map(x=>x.event_id+"|"+x.kickoff_utc));
 const rows=all.slice(0,MAX_EVENTS),candidates=rows.filter(r=>possible(r)||keys.has(r.event_id+"|"+r.kickoff_utc)),bounded=candidates.slice(0,MAX_REPLAYS);
 const items=[],counts=[0,rows.length-candidates.length,0,0,0,0];let unknown=candidates.length-bounded.length,reads=0;
 // Each batch is bounded; no full-table history scan.
 for(let i=0;i<bounded.length;i+=8){
  const group=bounded.slice(i,i+8),queries=group.flatMap(r=>[db.prepare("SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? AND captured_utc<=? ORDER BY captured_utc LIMIT 1001").bind(r.event_id,r.captured_utc),db.prepare("SELECT event_id,kickoff_utc,title,source,url,match_status,published_utc,first_seen_utc FROM sb_news_items_v1 WHERE event_id=? AND kickoff_utc=? ORDER BY CASE WHEN match_status IN ('MANUAL_VERIFIED','RETROSPECTIVE_VERIFIED') THEN 0 ELSE 1 END,first_seen_utc DESC LIMIT 3").bind(r.event_id,r.kickoff_utc)]);
  const result=await db.batch(queries);for(let k=0;k<group.length;k++){const a=result[2*k],b=result[2*k+1];reads+=Number(a.meta?.rows_read||0)+Number(b.meta?.rows_read||0);const r=checkpoints(group[k],a.results||[],b.results||[],now);if(!r){unknown++;continue;}counts[r.zone]++;if(r.zone>1||r.memory?.max_zone>=2)items.push(r);}
 }
 items.sort((a,b)=>b.zone-a.zone||Date.parse(a.kickoff_utc)-Date.parse(b.kickoff_utc));
 return {model:MODEL_VERSION,computed_utc:iso(now),window_hours:48,coverage:rows.length,counts:counts.slice(1),unknown,truncated:all.length>MAX_EVENTS||candidates.length>MAX_REPLAYS,history_rows_read:reads,items};
}
export async function scanCheckpointTick(env){
 const db=env.DB;
 const cfg=await db.prepare("SELECT enabled FROM sb_pre_cutremur_live_config_v1 WHERE id=1").first();
 if(Number(cfg?.enabled)!==1)return {status:"PAUSED"};
 const collector=await db.prepare("SELECT finished_utc,http_status,error FROM collection_runs ORDER BY id DESC LIMIT 1").first();
 if(!collector||collector.http_status!==200||collector.error||!collector.finished_utc)return {status:"COLLECTOR_UNAVAILABLE"};
 const prev=await db.prepare("SELECT collector_utc FROM sb_pre_cutremur_live_state_v1 WHERE id=1").first();
 if(prev?.collector_utc===collector.finished_utc)return {status:"UNCHANGED"};
 const snapshot=await collectCheckpointSnapshot(db);
 await saveCheckpointMemory(db,snapshot);
 const payload=JSON.stringify({...snapshot,collector_utc:collector.finished_utc});
 await db.prepare("INSERT INTO sb_pre_cutremur_live_state_v1(id,collector_utc,computed_utc,payload_json) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET collector_utc=excluded.collector_utc,computed_utc=excluded.computed_utc,payload_json=excluded.payload_json WHERE excluded.collector_utc>sb_pre_cutremur_live_state_v1.collector_utc").bind(collector.finished_utc,snapshot.computed_utc,payload).run();
 return {status:"OK",coverage:snapshot.coverage,counts:snapshot.counts,unknown:snapshot.unknown};
}
export async function readCheckpointSnapshot(db){
 const r=await db.prepare("SELECT payload_json FROM sb_pre_cutremur_live_state_v1 WHERE id=1").first();
 if(!r)return {status:"WAITING_FOR_FIRST_SCAN",items:[],counts:null};
 const d=JSON.parse(r.payload_json),now=Date.now(),age=now-time(d.collector_utc);
 const visible=(d.items||[]).filter(x=>time(x.kickoff_utc)>now).map(x=>({...x,age_s:Math.max(0,Math.floor((now-time(x.captured_utc))/1000)),fresh_observation:now-time(x.captured_utc)<=7*MIN}));
 const research=await db.prepare("SELECT enabled,processed,cursor_ko,last_ok_utc,status FROM sb_pre_checkpoint_research_cursor_v2 WHERE id=1").first();
 const report=await db.prepare("SELECT report_json FROM sb_pre_checkpoint_research_report_v2 WHERE id=1").first();
 return {...d,items:visible,research:research?{...research,report:report?JSON.parse(report.report_json):null}:null,status:Number.isFinite(age)&&age>=0&&age<=7*MIN?"OK":"STALE",expired_since_scan:d.items.length-visible.length};
}

export async function notifyCheckpointTick(env,{parseServiceAccount,getAccessToken}){
 const db=env.DB,cfg=await db.prepare("SELECT enabled,notifications_enabled,activated_utc FROM sb_pre_cutremur_live_config_v1 WHERE id=1").first();
 if(Number(cfg?.enabled)!==1||Number(cfg?.notifications_enabled)!==1||!env.FIREBASE_SERVICE_ACCOUNT_JSON)return {status:"PAUSED"};
 const guard=await db.prepare("SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1").first();
 if(!guard||(Number(guard.paused)!==0&&guard.reason!=="FCM_COREA_ONLY"))return {status:"PAUSED_GLOBAL"};
 const snapshot=await readCheckpointSnapshot(db),now=Date.now();
 if(snapshot.status!=="OK")return {status:"NO_FRESH_SNAPSHOT"};
 const rows=snapshot.items.filter(x=>x.zone===4&&x.fresh_observation&&!x.actual_extreme_utc&&time(newestAcceleration(x))>=time(cfg.activated_utc)&&now-time(newestAcceleration(x))<=10*MIN&&now-time(newestAcceleration(x))>=0&&time(x.kickoff_utc)>now).slice(0,12);
 if(!rows.length)return {status:"NO_NEW_ACCELERATION"};
 const devices=(await db.prepare("SELECT r.device_id,r.fcm_token FROM sb_radar_fcm_registry r JOIN ghost_equal_mobile_devices m USING(device_id) JOIN sb_owner_authorized_devices ow USING(device_id) WHERE m.blocked=0 AND LENGTH(r.fcm_token)>20 LIMIT 8").all()).results||[];
 if(!devices.length)return {status:"NO_DEVICE"};
 const service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);if(!service||!/^[a-zA-Z0-9-]+$/.test(service.project_id||""))return {status:"INVALID_PROJECT"};
 let bearer=null,sent=0,failed=0;
 for(const x of rows)for(const d of devices){
   const t=Date.now();if(t>=time(x.kickoff_utc)||t-time(x.captured_utc)>7*MIN||t-time(newestAcceleration(x))>10*MIN)continue;
   const check=await db.prepare("SELECT 1 ok FROM sb_cutremur_extreme_v2 WHERE event_id=? AND kickoff_utc=?").bind(x.event_id,x.kickoff_utc).first();if(check)continue;
   const stamp=iso(t),key=[x.event_id,x.kickoff_utc,d.device_id];
   await db.prepare("INSERT OR IGNORE INTO sb_pre_cutremur_live_delivery_v1(event_id,kickoff_utc,device_id,observed_utc,updated_utc,status) VALUES(?,?,?,?,?,'PENDING')").bind(...key,newestAcceleration(x),stamp).run();
   const claim=await db.prepare("UPDATE sb_pre_cutremur_live_delivery_v1 SET status='SENDING',attempts=attempts+1,updated_utc=? WHERE event_id=? AND kickoff_utc=? AND device_id=? AND status='PENDING' AND attempts=0").bind(stamp,...key).run();
   if(Number(claim.meta?.changes||0)!==1)continue;
   try{
    if(!bearer)bearer=await getAccessToken(service);
    const title="PRE-CUTREMUR · ACCELERAȚIE";
    const i=x.observed_side==="1"?0:2,team=String(x.fixture||"").split("·")[i===0?0:1]||"",f=n=>Number(n).toFixed(2).replace(".",",");
    const verified=x.news.filter(n=>n.verified&&n.known_at_checkpoint).slice(0,1);
    const body=String(x.fixture||"Meci").slice(0,120)+"\nCheckpoint 4/5 · "+(x.observed_side?"Cotă "+x.observed_side+" "+team.trim()+" în scădere: "+f(x.opening[i])+" → "+f(x.current[i])+". ":"")+"Inversare extremă neconfirmată. "+(verified.length?"Știre asociată: "+verified[0].title.slice(0,100)+". ":"")+"Motiv neconfirmat.";
    const data={stage:"PRE_CUTREMUR_ACCELERATION",tab:"cutremur",pre_event_id:String(x.event_id),observed_utc:String(newestAcceleration(x)),title,body,signal_label:"PRE-CUTREMUR · observație"};
    const msg={token:d.fcm_token,notification:{title,body},android:{priority:"HIGH",ttl:"180s",collapse_key:"ct-pre-"+x.event_id,notification:{channel_id:"sb_radar_vibration_night_v2315",tag:"ct-pre-"+x.event_id}},data};
    const res=await fetch("https://fcm.googleapis.com/v1/projects/"+service.project_id+"/messages:send",{method:"POST",headers:{authorization:"Bearer "+bearer,"content-type":"application/json"},body:JSON.stringify({message:msg})});
    if(!res.ok)throw Error("FCM HTTP "+res.status);
    await db.prepare("UPDATE sb_pre_cutremur_live_delivery_v1 SET status='ACCEPTED',updated_utc=?,last_error=NULL WHERE event_id=? AND kickoff_utc=? AND device_id=?").bind(iso(Date.now()),...key).run();sent++;
   }catch(e){failed++;await db.prepare("UPDATE sb_pre_cutremur_live_delivery_v1 SET status='FAILED',updated_utc=?,last_error=? WHERE event_id=? AND kickoff_utc=? AND device_id=?").bind(iso(Date.now()),String(e).slice(0,180),...key).run();}
 }
 return {status:"OK",sent,failed};
}
// Bounded chronological research ledger. Historical labels never enter the live classifier.
const RESEARCH_START="2026-11-04T00:00:00Z",RESEARCH_SPLIT="2026-11-30T00:00:00Z",RESEARCH_HOLDOUT_END="2026-12-03T00:00:00Z",FORWARD_START="2026-12-03T13:16:10Z";
const researchCohort=ko=>ko<RESEARCH_SPLIT?"DISCOVERY":ko<RESEARCH_HOLDOUT_END?"HISTORICAL_HOLDOUT":ko<FORWARD_START?"RECENT_REPLAY":"FORWARD_REPLAY";
async function refreshCheckpointResearchReport(db,now){
 const counts=(await db.prepare("SELECT cohort,status,extreme,COUNT(*) n FROM sb_pre_checkpoint_research_v2 GROUP BY cohort,status,extreme").all()).results||[];
 const acc=(await db.prepare("SELECT cohort,extreme,winner,summary_json FROM sb_pre_checkpoint_research_v2 WHERE status='OK' AND json_extract(summary_json,'$.entries')>0 LIMIT 2000").all()).results||[];
 const g=new Map(),median=xs=>{const a=xs.filter(v=>typeof v==="number"&&Number.isFinite(v)).sort((a,b)=>a-b);return a.length?n2((a[Math.floor((a.length-1)/2)]+a[Math.floor(a.length/2)])/2):null;};
 for(const r of acc){const k=r.cohort+"|"+r.extreme;if(!g.has(k))g.set(k,[]);g.get(k).push(JSON.parse(r.summary_json));}
 const medians=[...g].map(([key,a])=>({cohort:key.split("|")[0],extreme:Number(key.split("|")[1]),n:a.length,first_drop_pct:median(a.map(x=>x.first_entry_drop_pct)),velocity_pp:median(a.map(x=>x.first_entry_velocity_pp)),pre_to_acc_min:median(a.map(x=>x.pre_to_acc_min)),dwell_acc_min:median(a.map(x=>x.dwell_acc_min)),lead_to_extreme_min:median(a.map(x=>x.lead_to_extreme_min)),max_rebound_pp:median(a.map(x=>x.max_rebound_pp)),entries:median(a.map(x=>x.entries))}));
 const data={computed_utc:iso(now),counts,medians,acceleration_rows:acc.length,truncated:acc.length>=2000,disclaimer:"Descriptive retrospective comparison; trajectory metrics are not first-entry predictors."};
 await db.prepare("INSERT INTO sb_pre_checkpoint_research_report_v2(id,computed_utc,report_json) VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET computed_utc=excluded.computed_utc,report_json=excluded.report_json").bind(data.computed_utc,JSON.stringify(data)).run();
 return data;
}

export async function researchCheckpointTick(db,now=Date.now()){
 const cfg=await db.prepare("SELECT * FROM sb_pre_checkpoint_research_cursor_v2 WHERE id=1").first();
 if(Number(cfg?.enabled)!==1)return {status:"PAUSED"};
 if(cfg.last_attempt_utc&&now-time(cfg.last_attempt_utc)<5*MIN)return {status:"RATE_LIMITED"};
 const stamp=iso(now),claim=await db.prepare("UPDATE sb_pre_checkpoint_research_cursor_v2 SET last_attempt_utc=?,status='RUNNING' WHERE id=1 AND enabled=1 AND (last_attempt_utc IS NULL OR last_attempt_utc<=?)").bind(stamp,iso(now-5*MIN)).run();
 if(Number(claim.meta?.changes)!==1)return {status:"RATE_LIMITED"};
 try{
 const end=iso(now-24*HOUR);
 const rows=(await db.prepare("SELECT r.event_id,r.fixture,r.kickoff_utc,r.winner_1x2,e.detected_utc,e.baseline_utc extreme_baseline FROM match_results r JOIN event_catalog c USING(event_id) LEFT JOIN sb_cutremur_extreme_v2 e ON e.event_id=r.event_id AND e.kickoff_utc=r.kickoff_utc WHERE r.verified=1 AND r.event_status='FINISHED' AND c.sport_id=5 AND r.kickoff_utc>=? AND r.kickoff_utc<? AND (r.kickoff_utc>? OR (r.kickoff_utc=? AND r.event_id>?)) ORDER BY r.kickoff_utc,r.event_id LIMIT 40").bind(cfg.cursor_ko||RESEARCH_START,end,cfg.cursor_ko||RESEARCH_START,cfg.cursor_ko||RESEARCH_START,Number(cfg.cursor_event)||0).all()).results||[];
 let processed=0;
 for(let i=0;i<rows.length;i+=8){
 const group=rows.slice(i,i+8),raw=await db.batch(group.map(r=>db.prepare("SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? AND kickoff_utc=? AND captured_utc<kickoff_utc AND captured_utc<=? AND p1>1 AND px>1 AND p2>1 ORDER BY captured_utc LIMIT 1001").bind(r.event_id,r.kickoff_utc,r.detected_utc||r.kickoff_utc)));
 const writes=[];
 for(let j=0;j<group.length;j++){const r=group[j],pts=raw[j].results||[];let status="OK",summary=null;
 if(!pts.length)status="NO_CAPTURES";else if(pts.length<3)status="INSUFFICIENT_CAPTURES";else if(pts.length>1000)status="TRUNCATED";else if(Number(pts[0].p1)===Number(pts[0].p2))status="TIE_BASELINE";else if(r.detected_utc&&pts[0].captured_utc!==r.extreme_baseline)status="BASELINE_MISMATCH";else if(r.detected_utc&&pts[pts.length-1].captured_utc!==r.detected_utc)status="DETECTION_CAPTURE_MISSING";else{
 const first=pts[0],last=pts[pts.length-1],x=checkpoints({...r,...last,baseline_utc:first.captured_utc},pts,[],time(last.captured_utc),true);
 if(!x?.memory)status="INVALID_REPLAY";else{const m=x.memory;summary={max_zone:m.max_zone,entries:m.entries,reentries:m.reentries,exits:m.exits,first_entry_drop_pct:m.first_entry_drop_pct,first_entry_velocity_pp:m.first_entry_velocity_pp,pre_to_acc_min:m.pre_to_acc_min,dwell_acc_min:m.estimated_minutes_by_zone[3],max_rebound_pp:m.max_rebound_pp,peak_drop_pct:m.peak_drop_pct,first_acceleration_utc:m.first_acceleration_utc,lead_to_extreme_min:r.detected_utc&&m.first_acceleration_utc?n2((time(r.detected_utc)-time(m.first_acceleration_utc))/MIN):null,observed_side:x.observed_side,points:x.points,entry_features_prefix_only:true,trajectory_features_retrospective:true};}
 }
 writes.push(db.prepare("INSERT OR REPLACE INTO sb_pre_checkpoint_research_v2(event_id,kickoff_utc,cohort,status,extreme,winner,summary_json,computed_utc) VALUES(?,?,?,?,?,?,?,?)").bind(r.event_id,r.kickoff_utc,researchCohort(r.kickoff_utc),status,r.detected_utc?1:0,r.winner_1x2,summary?JSON.stringify(summary):null,stamp));}
 await db.batch(writes);processed+=group.length;
 }
 const last=rows[rows.length-1];await db.prepare("UPDATE sb_pre_checkpoint_research_cursor_v2 SET cursor_ko=?,cursor_event=?,processed=processed+?,last_ok_utc=?,status=? WHERE id=1").bind(last?.kickoff_utc||cfg.cursor_ko,last?.event_id||cfg.cursor_event,processed,iso(Date.now()),rows.length<40?"CAUGHT_UP":"RUNNING").run();
 const prevReport=await db.prepare("SELECT computed_utc FROM sb_pre_checkpoint_research_report_v2 WHERE id=1").first();
 if(!prevReport||now-time(prevReport.computed_utc)>=60*MIN||rows.length>0&&rows.length<40)await refreshCheckpointResearchReport(db,now);
 return {status:rows.length<40?"CAUGHT_UP":"OK",processed};
 }catch(e){await db.prepare("UPDATE sb_pre_checkpoint_research_cursor_v2 SET status='ERROR' WHERE id=1").run();throw e;}
}

export async function checkpointScheduledTick(env,helpers){
 const result=await scanCheckpointTick(env);
 const delivery=await notifyCheckpointTick(env,helpers);
 const research=await researchCheckpointTick(env.DB).catch(e=>({status:"ERROR",error:String(e).slice(0,150)}));
 return {scan:result,delivery,research};
}
