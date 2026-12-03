// Observational pre-match market monitor. No betting instructions, transactions, or synthetic prices.
export const MODEL_VERSION="OBSERVED_CHECKPOINTS_V1";
const MIN=60000, HOUR=3600000,MAX_EVENTS=1000,MAX_REPLAYS=60,MAX_POINTS=1000;
const time=v=>typeof v==="string"?Date.parse(v):NaN;
const valid=p=>p&&[p.p1,p.px,p.p2].every(v=>Number.isFinite(Number(v))&&Number(v)>1);
const iso=n=>new Date(n).toISOString();
const n2=n=>Math.round(n*100)/100;
export const CANDIDATE_SQL="SELECT q.event_id,q.fixture,q.kickoff_utc,q.captured_utc,q.p1,q.px,q.p2,b.captured_utc baseline_utc,b.p1 opening_1,b.px opening_x,b.p2 opening_2,e.detected_utc FROM quote_state q JOIN event_catalog c ON c.event_id=q.event_id AND c.sport_id=5 JOIN quote_snapshots b ON b.id=(SELECT s.id FROM quote_snapshots s WHERE s.event_id=q.event_id AND s.captured_utc<q.kickoff_utc AND s.p1>1 AND s.px>1 AND s.p2>1 ORDER BY s.captured_utc LIMIT 1) LEFT JOIN sb_cutremur_extreme_v2 e ON e.event_id=q.event_id AND e.kickoff_utc=q.kickoff_utc WHERE q.settled=0 AND q.kickoff_utc>? AND q.kickoff_utc<? AND q.captured_utc<q.kickoff_utc AND q.p1>1 AND q.px>1 AND q.p2>1 AND NOT EXISTS(SELECT 1 FROM match_results r WHERE r.event_id=q.event_id AND r.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED')) ORDER BY q.kickoff_utc LIMIT 1001";
export function possible(r){
 return Boolean(r.detected_utc||r.opening_1>r.opening_2&&r.p1<=.85*r.opening_1&&r.p2>r.opening_2||r.opening_2>r.opening_1&&r.p2<=.85*r.opening_2&&r.p1>r.opening_1);
}
export function checkpoints(row,raw,news=[],now=Date.now()){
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
  timeline.push({at:p.captured_utc,p1:p.p1,px:p.px,p2:p.p2,zone:z,drop_pct:n2(drop)});
  prior=z;
 }
 const current=timeline[timeline.length-1];if(Number.isFinite(actual)&&actual<=now){current.zone=5;stages[5]||={at:row.detected_utc,prices:null};}
 if(current.zone<2)return {zone:1};
 const age=Math.max(0,now-stamp),reference=stages[current.zone]?.at||current.at,ref=time(reference);
 const related=news.filter(n=>Number(n.event_id)===Number(row.event_id)&&n.kickoff_utc===row.kickoff_utc&&/^https?:\/\//i.test(String(n.url||""))).slice(0,3).map(n=>({title:String(n.title||"").slice(0,280),source:String(n.source||"").slice(0,120),url:n.url,published_utc:n.published_utc,first_seen_utc:n.first_seen_utc,verified:["MANUAL_VERIFIED","RETROSPECTIVE_VERIFIED"].includes(n.match_status),known_at_checkpoint:Number.isFinite(time(n.published_utc))&&Number.isFinite(time(n.first_seen_utc))&&time(n.published_utc)<=ref&&time(n.first_seen_utc)<=ref}));
 const step=Math.max(1,Math.ceil(timeline.length/80)),graph=timeline.filter((p,i)=>i===0||i===timeline.length-1||i%step===0||p.zone!==timeline[i-1]?.zone);
 return {event_id:row.event_id,fixture:row.fixture,kickoff_utc:row.kickoff_utc,captured_utc:row.captured_utc,zone:current.zone,stages,opening:[first.p1,first.px,first.p2],current:[last.p1,last.px,last.p2],observed_side:side,drop_pct:current.drop_pct,age_s:Math.floor(age/1000),fresh_observation:age<=7*MIN,graph,news:related,cause:"Motiv neconfirmat",actual_extreme_utc:row.detected_utc||null,points:pts.length};
}
export async function collectCheckpointSnapshot(db,now=Date.now()){
 const all=(await db.prepare(CANDIDATE_SQL).bind(iso(now),iso(now+48*HOUR)).all()).results||[];
 const rows=all.slice(0,MAX_EVENTS),candidates=rows.filter(possible),bounded=candidates.slice(0,MAX_REPLAYS);
 const items=[],counts=[0,rows.length-candidates.length,0,0,0,0];let unknown=candidates.length-bounded.length,reads=0;
 // Each batch is bounded; no full-table history scan.
 for(let i=0;i<bounded.length;i+=8){
  const group=bounded.slice(i,i+8),queries=group.flatMap(r=>[db.prepare("SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? AND captured_utc<=? ORDER BY captured_utc LIMIT 1001").bind(r.event_id,r.captured_utc),db.prepare("SELECT event_id,kickoff_utc,title,source,url,match_status,published_utc,first_seen_utc FROM sb_news_items_v1 WHERE event_id=? AND kickoff_utc=? ORDER BY CASE WHEN match_status IN ('MANUAL_VERIFIED','RETROSPECTIVE_VERIFIED') THEN 0 ELSE 1 END,first_seen_utc DESC LIMIT 3").bind(r.event_id,r.kickoff_utc)]);
  const result=await db.batch(queries);for(let k=0;k<group.length;k++){const a=result[2*k],b=result[2*k+1];reads+=Number(a.meta?.rows_read||0)+Number(b.meta?.rows_read||0);const r=checkpoints(group[k],a.results||[],b.results||[],now);if(!r){unknown++;continue;}counts[r.zone]++;if(r.zone>1)items.push(r);}
 }
 items.sort((a,b)=>b.zone-a.zone||Date.parse(a.kickoff_utc)-Date.parse(b.kickoff_utc));
 return {model:MODEL_VERSION,computed_utc:iso(now),window_hours:48,coverage:rows.length,counts:counts.slice(1),unknown,truncated:all.length>MAX_EVENTS||candidates.length>MAX_REPLAYS,history_rows_read:reads,items};
}
export async function scanCheckpointTick(env){
 const db=env.DB;
 const collector=await db.prepare("SELECT finished_utc,http_status,error FROM collection_runs ORDER BY id DESC LIMIT 1").first();
 if(!collector||collector.http_status!==200||collector.error||!collector.finished_utc)return {status:"COLLECTOR_UNAVAILABLE"};
 const prev=await db.prepare("SELECT collector_utc FROM sb_pre_cutremur_live_state_v1 WHERE id=1").first();
 if(prev?.collector_utc===collector.finished_utc)return {status:"UNCHANGED"};
 const snapshot=await collectCheckpointSnapshot(db);
 const payload=JSON.stringify({...snapshot,collector_utc:collector.finished_utc});
 await db.prepare("INSERT INTO sb_pre_cutremur_live_state_v1(id,collector_utc,computed_utc,payload_json) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET collector_utc=excluded.collector_utc,computed_utc=excluded.computed_utc,payload_json=excluded.payload_json WHERE excluded.collector_utc>sb_pre_cutremur_live_state_v1.collector_utc").bind(collector.finished_utc,snapshot.computed_utc,payload).run();
 return {status:"OK",coverage:snapshot.coverage,counts:snapshot.counts,unknown:snapshot.unknown};
}
export async function readCheckpointSnapshot(db){
 const r=await db.prepare("SELECT payload_json FROM sb_pre_cutremur_live_state_v1 WHERE id=1").first();
 if(!r)return {status:"WAITING_FOR_FIRST_SCAN",items:[],counts:null};
 const d=JSON.parse(r.payload_json),now=Date.now(),age=now-time(d.collector_utc);
 const visible=(d.items||[]).filter(x=>time(x.kickoff_utc)>now).map(x=>({...x,age_s:Math.max(0,Math.floor((now-time(x.captured_utc))/1000)),fresh_observation:now-time(x.captured_utc)<=7*MIN}));
 return {...d,items:visible,status:Number.isFinite(age)&&age>=0&&age<=7*MIN?"OK":"STALE",expired_since_scan:d.items.length-visible.length};
}
