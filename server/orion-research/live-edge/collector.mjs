const ORIGIN='https://production-superbet-offer-ro.freetls.fastly.net/v3/ro-RO/events';
function iso(t){return new Date(t).toISOString()}
function number(x){if(x===null||x===undefined||(typeof x==='string'&&!x.trim())||typeof x==='boolean')return null;let n=Number(x);return Number.isFinite(n)?n:null}
function groups(xs,n){const out=[];for(let i=0;i<xs.length;i+=n)out.push(xs.slice(i,i+n));return out}
async function scan(env){
 const now=Date.now(),timestamp=iso(now);
 const result=(await env.DB.prepare("SELECT event_id,fixture,kickoff_utc FROM quote_state WHERE settled=0 AND kickoff_utc<=? AND kickoff_utc>=? ORDER BY kickoff_utc DESC LIMIT 180").bind(timestamp,iso(now-5*3600000)).all()).results||[];
 // Keep each D1 query below the 100-parameter limit even when 180 events are active.
 const previous=[];
 for(const batch of groups(result,50)){
  const placeholders=batch.map(()=>'?').join(',');
  const rows=(await env.DB.prepare("SELECT event_id,last_json,captured_utc FROM live_state WHERE event_id IN ("+placeholders+")").bind(...batch.map(x=>x.event_id)).all()).results||[];
  previous.push(...rows);
 }
 const prev=new Map(previous.map(x=>[Number(x.event_id),x]));
 const newRows=[],packErrors=[];
 for(const pack of groups(result,16)){
  const url=new URL(ORIGIN);url.searchParams.set('events',pack.map(x=>Number(x.event_id)).sort((a,b)=>a-b).join(','));
  url.searchParams.set('includeOnly','fixture,inPlayStats,inPlayStatsMetadata,markets');
  url.searchParams.set('markets','547');
  let response,d,cap;try{response=await fetch(url.toString(),{headers:{Accept:'application/json','Cache-Control':'no-cache'},cache:'no-store',signal:AbortSignal.timeout(14000)});if(!response.ok)throw Error('HTTP '+response.status);const age=response.headers.get('age'),date=response.headers.get('date');if((age!==null&&(!Number.isFinite(Number(age))||Number(age)>10))||(date!==null&&(!Number.isFinite(Date.parse(date))||Date.now()-Date.parse(date)>45000||Date.parse(date)-Date.now()>10000)))throw Error('STALE_PROVIDER_RESPONSE');d=await response.json();cap=iso(Date.now());if(!Array.isArray(d.events))throw Error('INVALID_EVENTS');}catch(e){packErrors.push(String(e).slice(0,100));continue;}
  for(const e of d.events||[]){
   const st=e.inplay_stats,meta=e.inplay_stats_metadata;
   if(!st||meta?.status!=='STARTED')continue;
   const market=(e.markets||[]).find(m=>Number(m.id)===547);
   const o=Object.fromEntries((market?.odds||[]).filter(x=>['1','X','2'].includes(x.metadata?.name)).map(x=>[x.metadata.name,x]));
   const fixture=pack.find(x=>Number(x.event_id)===Number(e.event_id));
   if(!fixture)continue;
   const fields={minute:number(st.minutes),h:number(st.home_team_score),a:number(st.away_team_score),hc:number(st.home_team_corners),ac:number(st.away_team_corners),period:meta?.period_status||meta?.event_status_label||'LIVE',p1:number(o['1']?.price),px:number(o.X?.price),p2:number(o['2']?.price),gh:number(o['1']?.metadata?.extra?.generosity_prob_home),ga:number(o['2']?.metadata?.extra?.generosity_prob_away),increment:number(e.increment_id)};
   const smallStats=JSON.stringify({stats:st,metadata:meta});
   const signature=JSON.stringify([fields,smallStats]);
   const prior=prev.get(Number(e.event_id));
   if(prior?.last_json===signature)continue;
   newRows.push({id:Number(e.event_id),fixture:fixture.fixture,ko:fixture.kickoff_utc,cap,...fields,smallStats,signature});
  }
 }
 const stmts=[];
 for(const part of groups(newRows,5)){
  const cols=18,p='('+Array(cols).fill('?').join(',')+')';
  stmts.push(env.DB.prepare('INSERT OR IGNORE INTO live_snapshots(event_id,captured_utc,kickoff_utc,fixture,period,minute,home_score,away_score,home_corners,away_corners,p1,px,p2,generosity_home,generosity_away,increment_id,stats_json) VALUES '+part.map(()=> '('+Array(17).fill('?').join(',')+')').join(',')).bind(...part.flatMap(r=>[r.id,r.cap,r.ko,r.fixture,r.period,r.minute,r.h,r.a,r.hc,r.ac,r.p1,r.px,r.p2,r.gh,r.ga,r.increment,r.smallStats])));
  stmts.push(env.DB.prepare('INSERT INTO live_state(event_id,last_json,captured_utc) VALUES '+part.map(()=> '(?,?,?)').join(',')+' ON CONFLICT(event_id) DO UPDATE SET last_json=excluded.last_json,captured_utc=excluded.captured_utc WHERE excluded.captured_utc>=live_state.captured_utc').bind(...part.flatMap(r=>[r.id,r.signature,r.cap])));
 }
 let orionCaptures=[];
 if(stmts.length){
   const committed=await env.DB.batch(stmts);
   const packets=groups(newRows,5);
   for(let i=0;i<packets.length;i++){
    const block=packets[i];
    if(!committed[i*2]?.success||Number(committed[i*2]?.meta?.changes)!==block.length)continue;
    for(const r of block)if(['R1','R2'].includes(r.period)&&Number.isInteger(r.minute)&&r.minute>=15&&r.minute<=70&&[r.p1,r.px,r.p2].every(v=>Number.isFinite(v)&&v>1&&v<=300))orionCaptures.push({id:r.id,at:r.cap});
   }
   orionCaptures.sort((a,b)=>b.at.localeCompare(a.at)||a.id-b.id);
 }
 return {checked:result.length,saved:newRows.length,orionCaptures:orionCaptures.slice(0,6),error:packErrors.length?'PARTIAL_BATCH '+packErrors.length+': '+packErrors.join('; ').slice(0,300):null};
}
export default {async scheduled(e,env,ctx){ctx.waitUntil((async()=>{const started=new Date().toISOString();let saved=0,error=null,captures=[];try{const result=await scan(env);saved=result.saved;error=result.error;captures=result.orionCaptures}catch(e){error=String(e).slice(0,400)}await env.DB.prepare('INSERT INTO live_runs(started_utc,saved,error) VALUES(?,?,?)').bind(started,saved,error).run();if(error)throw new Error(error); if(env.ORION_CAPTURE_ENABLED==='1'&&env.ORION_CAPTURE&&Array.isArray(captures)&&captures.length){try{await env.ORION_CAPTURE.notify(captures);}catch{console.warn('ORION capture wake unavailable');}}})())},async fetch(req){return new Response('Not found',{status:404})}};