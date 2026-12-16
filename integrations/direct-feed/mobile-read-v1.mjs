// Read-only owner-authorized view of staging. Not a production detector.
const DIRECT_SOURCES=['NESINE','ELITBET'];
const DIRECT_CANDIDATES_SQL="WITH seen AS (SELECT o.source,json_extract(k.value,'$[0]') event_id,json_extract(k.value,'$[1]') market_id,json_extract(k.value,'$[2]') kickoff_raw,o.received_ms observed_ms FROM direct_collection_observation_v1 o,json_each(o.observed_keys_json) k WHERE o.source=?), eligible AS (SELECT c.*,s.observed_ms FROM direct_collection_current_v1 c JOIN seen s USING(source,event_id,market_id,kickoff_raw) WHERE c.source=? AND (c.source='ELITBET' OR (CAST(c.kickoff_raw AS INTEGER)>? AND CAST(c.kickoff_raw AS INTEGER)<=?))) SELECT e.source,e.event_id,e.market_id,e.kickoff_raw,e.home,e.away,e.payload_json,e.received_ms,e.observed_ms,(SELECT h.payload_json FROM direct_collection_changes_v1 h WHERE h.source=e.source AND h.event_id=e.event_id AND h.market_id=e.market_id AND h.kickoff_raw=e.kickoff_raw ORDER BY h.received_ms LIMIT 1) first_json FROM eligible e ORDER BY e.received_ms DESC LIMIT 250";
function directTriplet(x){
 if(!x)return null;
 let a;
 if(x.source==='NESINE'){
 const p=new Map((x.rawOutcomes||[]).map(o=>[o.code,o.price]));a=[p.get(1),p.get(2),p.get(3)];
 }else if(x.source==='ELITBET')a=[x.p1,x.px,x.p2];
 else return null;
 return a.every(n=>typeof n==='number'&&Number.isFinite(n)&&n>1&&n<=1000)?a:null;
}
function directCandidate(r,now){
 let p,f;try{p=JSON.parse(r.payload_json);f=JSON.parse(r.first_json||'null')}catch{return null;}
 const q=directTriplet(p),open=directTriplet(f);
 if(!q||p.source!==r.source||p.eventId!==r.event_id||p.marketId!==r.market_id||p.home!==r.home||p.away!==r.away)return null;
 const kickoff=Number.isSafeInteger(p.kickoffMs)?p.kickoffMs:null;
 const fresh=now-Number(r.observed_ms)<=900000&&Number(r.observed_ms)<=now+5000;
 const identity=!!open&&f.source===p.source&&f.eventId===p.eventId&&f.marketId===p.marketId&&f.home===p.home&&f.away===p.away&&f.kickoffMs===p.kickoffMs&&f.kickoffRaw===p.kickoffRaw;
 let progress=null;
 if(identity&&fresh&&kickoff!==null&&kickoff>now&&kickoff<=now+172800000){
 const i=open[0]>open[2]?0:open[2]>open[0]?2:-1;
 if(i>=0){const j=2-i;progress=Math.max(0,Math.min(100,200*(1-q[i]/open[i]),100*(q[j]/open[j]-1)));}
 }
 return {source:r.source,event_id:r.event_id,market_id:r.market_id,kickoff_raw:r.kickoff_raw,kickoff_ms:kickoff,home:r.home,away:r.away,league:p.league||null,country:p.country||p.countryCode||null,odds:q,first_odds:identity?open:null,first_seen_ms:identity?f.receivedMs:null,last_change_ms:r.received_ms,observed_ms:r.observed_ms,fresh,progress_observed:progress,verification:'STAGING',blocker:p.blocker||'VALIDATION_REQUIRED'};
}
async function directOverview(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const statuses=(await db.prepare("SELECT s.source,s.validation_state,s.enabled,c.collector_enabled,c.mode,d.checked_utc,d.status diagnostic_status,o.received_ms last_receipt_ms,o.observed_count,o.scope,(SELECT COUNT(*) FROM direct_collection_current_v1 x WHERE x.source=s.source) saved_count FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) LEFT JOIN direct_diagnostic_runs_v1 d USING(source) LEFT JOIN direct_collection_observation_v1 o USING(source) WHERE s.source IN ('NESINE','ELITBET') ORDER BY s.source").all()).results||[];
 const sources=await Promise.all(DIRECT_SOURCES.map(async source=>{
 const status=statuses.find(x=>x.source===source)||{source};
 const rows=(await db.prepare(DIRECT_CANDIDATES_SQL).bind(source,source,now,now+172800000).all()).results||[];
 const candidates=rows.map(r=>directCandidate(r,now)).filter(Boolean);
 const ranked=candidates.filter(r=>r.progress_observed!==null).sort((a,b)=>b.progress_observed-a.progress_observed||a.kickoff_ms-b.kickoff_ms);
 const list=source==='NESINE'?[...ranked,...candidates.filter(r=>r.progress_observed===null)].slice(0,60):candidates.slice(0,48);
 return {...status,production_detector:Number(status.enabled)===1,rank_kind:'OBSERVATIONAL_ONLY',ranked_count:ranked.length,rows:list};
 }));
 return {ok:true,now_ms:now,production:false,sources};
}
async function directHistory(req,env){
 const u=new URL(req.url),source=u.searchParams.get('source'),event=u.searchParams.get('event_id'),market=u.searchParams.get('market_id'),kickoff=u.searchParams.get('kickoff_raw');
 if(!DIRECT_SOURCES.includes(source)||!event||!market||!kickoff||[event,market,kickoff].some(v=>v.length>80))return {error:'invalid_identity'};
 const db=env.DIRECT_DB;
 const raw=(await db.prepare("SELECT received_ms,payload_json FROM direct_collection_changes_v1 WHERE source=? AND event_id=? AND market_id=? AND kickoff_raw=? ORDER BY received_ms DESC LIMIT 240").bind(source,event,market,kickoff).all()).results||[];
 const rows=raw.reverse().flatMap(r=>{try{const p=JSON.parse(r.payload_json),q=directTriplet(p);return q?[{received_ms:r.received_ms,odds:q}]:[]}catch{return []}});
 return {ok:true,source,event_id:event,market_id:market,kickoff_raw:kickoff,rows,production:false};
}

export {directOverview,directHistory,directCandidate,directTriplet};
