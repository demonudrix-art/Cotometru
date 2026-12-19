// D1 efficiency pass: preserve evidence and exact upsert semantics. Diagnostic cache only.
export function patchCollector(s){
 const a='return env.DB.prepare("INSERT INTO direct_collection_current_v1 VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET fingerprint=excluded.fingerprint,payload_json=excluded.payload_json,received_ms=excluded.received_ms,home=excluded.home,away=excluded.away WHERE excluded.received_ms>direct_collection_current_v1.received_ms AND excluded.fingerprint<>direct_collection_current_v1.fingerprint").bind(r.source,r.eventId,r.marketId,kickoff,r.home,r.away,fingerprint,JSON.stringify(r),r.receivedMs);\n});if(batch.length){const res=await env.DB.batch(batch);changed+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}}';
 const sql='INSERT INTO direct_collection_current_v1 SELECT '+Array.from({length:9},(_,i)=>"json_extract(value,'$["+i+"]')").join(',')+' FROM json_each(?) WHERE 1 ORDER BY CAST(key AS INTEGER) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET fingerprint=excluded.fingerprint,payload_json=excluded.payload_json,received_ms=excluded.received_ms,home=excluded.home,away=excluded.away WHERE excluded.received_ms>direct_collection_current_v1.received_ms AND excluded.fingerprint<>direct_collection_current_v1.fingerprint';
 const b='return [r.source,r.eventId,r.marketId,kickoff,r.home,r.away,fingerprint,JSON.stringify(r),r.receivedMs];\n});if(batch.length){const payload=JSON.stringify(batch);if(new TextEncoder().encode(payload).length<=90000){const res=await env.DB.prepare('+JSON.stringify(sql)+').bind(payload).run();changed+=res.meta?.changes||0;}else{const res=await env.DB.batch(batch.map(r=>env.DB.prepare("INSERT INTO direct_collection_current_v1 VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET fingerprint=excluded.fingerprint,payload_json=excluded.payload_json,received_ms=excluded.received_ms,home=excluded.home,away=excluded.away WHERE excluded.received_ms>direct_collection_current_v1.received_ms AND excluded.fingerprint<>direct_collection_current_v1.fingerprint").bind(...r)));changed+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}}}';
 if(s.split(a).length!==2)throw Error('collector anchor mismatch');return s.replace(a,b)
}
export function patchPulse(s){
 const a='async function latencySummary(env){';
 const b=`// Diagnostic-only cache, never used to gate detection or notification.
let latencyMemo=null,latencyInFlight=null;
async function latencySummary(env){
 const now=Date.now(),fresh=x=>x&&Number.isSafeInteger(x.measured_ms)&&now-x.measured_ms>=0&&now-x.measured_ms<300000&&Array.isArray(x.rows)&&Array.isArray(x.display_sources);
 if(fresh(latencyMemo))return latencyMemo;
 if(latencyInFlight)return latencyInFlight;
 latencyInFlight=(async()=>{try{const p=await env.DB.prepare("SELECT metric_json FROM sb_radar_pulse_state_v1 WHERE component='direct_latency'").first();const v=JSON.parse(p?.metric_json||'null');if(fresh(v)){latencyMemo=v;return v;}}catch{}
 const result=await computeLatencySummary(env);latencyMemo={...result,measured_ms:Date.now(),refresh_interval_ms:300000};return latencyMemo;})();
 try{return await latencyInFlight;}finally{latencyInFlight=null;}
}
async function computeLatencySummary(env){`;
 if(s.split(a).length!==2)throw Error('pulse anchor mismatch');return s.replace(a,b)
}
export function patchInventory(s){
 const a='INSERT OR IGNORE INTO direct_provider_local_push_archive_v2 SELECT *,CAST(round(unixepoch(\'subsec\')*1000) AS INTEGER) FROM direct_provider_complete_push_observation_v4';
 if(s.split(a).length!==2)throw Error('archive anchor mismatch');return s.replace(a,a.replace('direct_provider_complete_push_observation_v4','direct_unarchived_complete_push_v1'))
}
