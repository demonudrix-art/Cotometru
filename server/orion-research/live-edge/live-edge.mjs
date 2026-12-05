// Additional proof from the same archived rows, not another market request.
export const LOCAL_PARTIAL='FEED_PARTIAL_LOCAL';
export const liveProofColumns=",CASE WHEN json_valid(stats_json) THEN json_extract(stats_json,'$.metadata.status') END AS source_status,CASE WHEN json_valid(stats_json) THEN coalesce(json_extract(stats_json,'$.metadata.period_status'),json_extract(stats_json,'$.metadata.event_status_label')) END AS source_period";
export function strictPartialCandidate(candidate,current,older,at,newestRunMs=null){
 const ok=r=>r?.source_status==='STARTED'&&['R1','R2'].includes(r.period)&&r.period===r.source_period;
 if(!ok(current))return null;
 if(Number.isFinite(newestRunMs)){const stamp=Date.parse(current.captured_utc);if(!Number.isFinite(stamp)||stamp<newestRunMs||stamp>newestRunMs+45000)return null;}
 // Preserve comparator order. An unproven nearer archived row is not skipped.
 const c=candidate(current,older,at);
 if(!c||!ok(c.old))return null;
 return c;
}
// Private LIVE capture delivery; no external HTTP API, no new odds collection.
const iso=t=>new Date(t).toISOString();
const valid=r=>r&&Number.isSafeInteger(r.id)&&r.id>0&&typeof r.at==='string'&&Number.isFinite(Date.parse(r.at))&&iso(Date.parse(r.at))===r.at;
export function edgeInputs(input,now) {
 if(!Array.isArray(input)||input.length>6)return [];
 const out=new Map();
 for(const r of input){
  if(!valid(r)||now-Date.parse(r.at)<0||now-Date.parse(r.at)>45000)continue;
  if(!out.has(r.id)||out.get(r.id).at<r.at)out.set(r.id,{id:r.id,at:r.at});
 }
 return [...out.values()];
}
export function archivedCandidate(rows,ref,now,candidate) {
 const latest=rows[0];if(!latest||latest.event_id!==ref.id||latest.captured_utc!==ref.at)return null;
 return candidate(latest,rows.slice(1),now);
}
export function makeCaptureHandler({candidateLive,feedPolicy,save},clock=Date.now,sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms))) {
 return async function handle(env,input){
  let at=clock(), refs=edgeInputs(input,at);
  if(!refs.length)return {status:'NO_FRESH_CAPTURE',registered:0};
  const slot=Math.floor(at/60000),db=env.ORION_DB,radar=env.RADAR_DB;
  const age=Math.max(...refs.map(r=>at-Date.parse(r.at)));
  const gate=await db.prepare("INSERT INTO orion_live_edge_state_v1(id,window_id,observed_utc,status,received,evaluated,registered,max_capture_age_ms) VALUES(1,?,?,'CHECKING',?,0,0,?) ON CONFLICT(id) DO UPDATE SET window_id=excluded.window_id,observed_utc=excluded.observed_utc,status=excluded.status,received=excluded.received,evaluated=0,registered=0,max_capture_age_ms=excluded.max_capture_age_ms WHERE excluded.window_id>orion_live_edge_state_v1.window_id").bind(slot,iso(at),refs.length,age).run();
  if(Number(gate.meta?.changes)!==1)return {status:'ALREADY_CHECKED',registered:0};
  let status='ERROR',evaluated=0,registered=0;
  try {
   const readPulse=()=>radar.prepare("SELECT status,observed_utc,detail,metric_json FROM sb_radar_pulse_state_v1 WHERE component='feed'").first();
   const feed=await readPulse();
   let decision=await feedPolicy(feed,at,radar);
   if(decision?.retryFreshPulse===true&&at%60000+4000<60000){
    // One point read for a late publication, never a relaxation of the freshness guard.
    await sleep(4000);
    const recheck=clock();
    if(recheck>=at&&Math.floor(recheck/60000)===slot){
     const currentRefs=edgeInputs(refs,recheck);
     if(currentRefs.length){
      const currentPulse=await readPulse(), published=Date.parse(currentPulse?.observed_utc);
      if(published>Date.parse(feed.observed_utc)&&published<=recheck){
       decision=await feedPolicy(currentPulse,recheck,radar);
       refs=currentRefs;at=recheck;
      }
     }
    }
   }
   const policy=typeof decision==='string'?decision:decision?.policy??'FEED_STALE';
   const strict=policy===LOCAL_PARTIAL;status=strict?'FEED_PARTIAL':policy;
   if(policy==='OK'||policy==='FEED_PARTIAL'||strict){
    const outcomes=await Promise.all(refs.map(async ref=>{
     const r=await radar.prepare('SELECT event_id,fixture,kickoff_utc,captured_utc,period,minute,home_score,away_score,p1,px,p2'+(strict?liveProofColumns:'')+' FROM live_snapshots INDEXED BY idx_live_evt WHERE event_id=? AND captured_utc>=? ORDER BY captured_utc DESC LIMIT 8').bind(ref.id,iso(Date.parse(ref.at)-240000)).all();
     return {found:(r.results??[])[0]?.captured_utc===ref.at,candidate:archivedCandidate(r.results??[],ref,at,strict?(a,b,t)=>strictPartialCandidate(candidateLive,a,b,t,decision?.newestRunMs):candidateLive)};
    }));
    evaluated=outcomes.filter(x=>x.found).length;
    const c=outcomes.map(x=>x.candidate).filter(Boolean).sort((a,b)=>b.p.lift-a.p.lift||a.now.event_id-b.now.event_id);
    for(const x of c){if(registered>=2)break;if(clock()-Date.parse(x.now.captured_utc)>80000)continue;if(await save(env,x,at))registered++;}
    if(registered>0&&env.ORION_FCM_RUNNER_ENABLED==='1'&&env.ORION_FCM){try{await env.ORION_FCM.deliverOrion();}catch{}}
   }
   return {status,evaluated,registered};
  } catch {
   status='ERROR'; return {status,evaluated,registered};
  } finally {
   await db.prepare('UPDATE orion_live_edge_state_v1 SET status=?,evaluated=?,registered=? WHERE id=1 AND window_id=?').bind(status,evaluated,registered,slot).run();
  }
 };
}
