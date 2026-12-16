import {parseNesineSnapshot,parseElitbetSnapshot} from './adapters-v1.mjs';
import {collectBwinRest,collectBwinPush} from './bwin-transport-v1.mjs';
const sources=['NESINE','ELITBET','BWIN'];
async function getJSON(url,origin){const r=await fetch(url,{headers:{Accept:'application/json',Origin:origin,...(new URL(url).hostname==='sport.oddstech.net'?{'x-platform-site':'ELBG','x-platform-channel':'Web'}:{})},redirect:'manual',signal:AbortSignal.timeout(12000)});if(!r.ok)throw Error('HTTP_'+r.status);return r.json();}
async function record(env,source,status,detail){
const now=new Date().toISOString(),body=JSON.stringify(detail),bucket=Math.floor(Date.now()/300000)%2016;
await env.DB.batch([
env.DB.prepare("INSERT INTO direct_diagnostic_runs_v1(source,checked_utc,status,detail_json) VALUES(?,?,?,?) ON CONFLICT(source) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail_json=excluded.detail_json").bind(source,now,status,body),
env.DB.prepare("INSERT INTO direct_collection_run_log_v1 VALUES(?,?,?,?,?) ON CONFLICT(source,bucket) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail_json=excluded.detail_json").bind(source,bucket,now,status,JSON.stringify({...detail,sample:undefined}))]);
}
async function observe(env,source,rows,scope){
const now=Date.now(),keys=rows.map(r=>[r.eventId,r.marketId,String(r.kickoffMs??r.kickoffRaw??'')]);
await env.DB.prepare("INSERT INTO direct_collection_observation_v1 VALUES(?,?,?,?,?) ON CONFLICT(source) DO UPDATE SET received_ms=excluded.received_ms,scope=excluded.scope,observed_count=excluded.observed_count,observed_keys_json=excluded.observed_keys_json WHERE excluded.received_ms>=direct_collection_observation_v1.received_ms").bind(source,now,scope,rows.length,JSON.stringify(keys)).run();
}
async function stage(env,rows){
let changed=0;
for(let i=0;i<rows.length;i+=40){const batch=rows.slice(i,i+40).map(r=>{
const kickoff=String(r.kickoffMs??r.kickoffRaw??'');
const quote=r.rawOutcomes? r.rawOutcomes.map(x=>[x.code,x.price]).sort((a,b)=>a[0]-b[0]):[r.p1,r.px,r.p2];
const fingerprint=JSON.stringify(r.source==='BWIN'?[r.home,r.away,quote,r.status,null,r.selectionIds||null,r.teamIds||null]:[r.home,r.away,quote,r.status,r.blocker,r.selectionIds||null]);
return env.DB.prepare("INSERT INTO direct_collection_current_v1 VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET fingerprint=excluded.fingerprint,payload_json=excluded.payload_json,received_ms=excluded.received_ms,home=excluded.home,away=excluded.away WHERE excluded.received_ms>direct_collection_current_v1.received_ms AND excluded.fingerprint<>direct_collection_current_v1.fingerprint").bind(r.source,r.eventId,r.marketId,kickoff,r.home,r.away,fingerprint,JSON.stringify(r),r.receivedMs);
});if(batch.length){const res=await env.DB.batch(batch);changed+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}}
return changed;
}
async function run(env,source){
const permission=await env.DB.prepare("SELECT permission_state FROM direct_sources_v1 WHERE source=?").bind(source).first();
if(permission?.permission_state!=='APPROVED')return record(env,source,'PERMISSION_BLOCKED',{});
const control=await env.DB.prepare('SELECT collector_enabled,mode FROM direct_collection_control_v1 WHERE source=?').bind(source).first();
if(source==='BWIN'){
 if(!control?.collector_enabled)return record(env,source,'COLLECTION_DISABLED',{production:false});
 const rest=await collectBwinRest(env,stage,observe);
 const push=await collectBwinPush(env,rest.rows,stage);
 return record(env,source,rest.rows.length||push.status==='PUSH_STAGING'?'TRANSPORT_STAGING':'TRANSPORT_DIAGNOSTIC',{rest:rest.health,push,production:false});
}
const access=await env.DB.prepare("SELECT status,reason,next_attempt_ms FROM direct_access_guard_v1 WHERE source=?").bind(source).first();
try{
if(access?.status==='ACCESS_BLOCKED')return record(env,source,'ACCESS_BLOCKED',{production:false,reason:access.reason,network_request:false});
if(access?.status==='BACKOFF'&&Number(access.next_attempt_ms)>Date.now())return record(env,source,'BACKOFF',{production:false,next_attempt_ms:access.next_attempt_ms,network_request:false});
if(!control?.collector_enabled)return record(env,source,'PREMATCH_MAPPING_REQUIRED',{collection_requested:true,collector_active:false,mode:control?.mode,production:false});
if(source==='NESINE'){
const j=await getJSON('https://cdnbulten.nesine.com/v2/Bulten/GetPreBulten?sportId=1&nsnIds=268_38_12_3_1','https://www.nesine.com');
const rows=parseNesineSnapshot(j,Date.now());
const staged=await stage(env,rows);
await observe(env,source,rows,'FULL_CATALOG');
const pushPending=(await env.DB.prepare("SELECT p.event_id,p.market_id,p.kickoff_ms,p.signal_ms,r.home,r.away FROM direct_nesine_push_signal_v1 p JOIN direct_rest_current_v1 r ON r.source='NESINE' AND r.event_id=p.event_id AND r.market_id=p.market_id AND r.kickoff_ms=p.kickoff_ms WHERE p.signal_ms>p.consumed_ms AND p.signal_ms>=? AND p.kickoff_ms>? ORDER BY p.signal_ms LIMIT 400").bind(Date.now()-360000,Date.now()).all()).results||[];
const pushBy=new Map(rows.map(r=>[r.eventId+'|'+r.marketId+'|'+r.kickoffMs,r]));const consumed=[];for(const x of pushPending){const r=pushBy.get(x.event_id+'|'+x.market_id+'|'+x.kickoff_ms);if(!r||r.home!==x.home||r.away!==x.away||r.receivedMs<x.signal_ms||r.receivedMs>=x.kickoff_ms)continue;consumed.push(env.DB.prepare("UPDATE direct_nesine_push_signal_v1 SET consumed_ms=max(consumed_ms,?) WHERE event_id=? AND market_id=? AND kickoff_ms=? AND signal_ms>=?").bind(x.signal_ms,x.event_id,x.market_id,x.kickoff_ms,x.signal_ms));}for(let i=0;i<consumed.length;i+=40)await env.DB.batch(consumed.slice(i,i+40));
return record(env,source,'REST_STAGING',{staged,push_identity_rechecked:consumed.length,push_pending_count:pushPending.length,push_mode:'WS_HINT_REST_SNAPSHOT',count:rows.length,catalog_count:j.d?.sg?.EAW?.length||0,versions:j.d?.sg?{event:j.d.sg.eventVersion,market:j.d.sg.marketVersion,odd:j.d.sg.oddVersion}:null,sample:rows.slice(0,3),production:false});
}
if(source==='ELITBET'){
const base='https://sport.oddstech.net/api/bettingfeed/';
const j=await getJSON(base+'matches/prematch?LangCode=bg-BG','https://elitbet.bg');
if(!Array.isArray(j))throw Error('CATALOG_SCHEMA');if(j.length===0)throw Error('EMPTY_PROVIDER_CATALOG');
const soccer=j.filter(e=>e.sportType?.name==='Soccer'&&e.status==='Not started'&&e.bettingAvailability===1&&e.id);
const cursor=await env.DB.prepare("SELECT offset FROM direct_collection_cursor_v1 WHERE source='ELITBET'").first();
const scanNow=Date.now(),horizon=172800000,zoneMargin=50400000;
const due=soccer.filter(e=>{const raw=String(e.dateOfMatch||'');const explicit=/(Z|[+-]\d\d:\d\d)$/i.test(raw);const wall=/^\d{4}-\d\d-\d\dT\d\d:\d\d(?::\d\d(?:\.\d+)?)?$/.test(raw);const t=explicit?Date.parse(raw):wall?Date.parse(raw+'Z'):NaN;return Number.isFinite(t)&&t>scanNow-(explicit?0:zoneMargin)&&t<=scanNow+horizon+(explicit?0:zoneMargin);});
due.sort((a,b)=>String(a.id).localeCompare(String(b.id)));
const known=(await env.DB.prepare("SELECT event_id,observed_ms FROM direct_rest_current_v1 WHERE source='ELITBET' AND kickoff_ms>? AND kickoff_ms<=? ORDER BY observed_ms ASC LIMIT 400").bind(scanNow,scanNow+horizon).all()).results||[];
const knownBy=new Map(known.map(x=>[String(x.event_id),x.observed_ms]));
const knownDue=due.filter(x=>knownBy.has(String(x.id))).sort((a,b)=>knownBy.get(String(a.id))-knownBy.get(String(b.id)));
const signals=(await env.DB.prepare("SELECT p.event_id,p.market_id,p.kickoff_ms,p.signal_ms,r.home,r.away,json_extract(r.payload_json,'$.kickoff_raw') kickoff_raw FROM direct_elitbet_push_signal_v1 p JOIN direct_rest_current_v1 r ON r.source='ELITBET' AND r.event_id=p.event_id AND r.market_id=p.market_id AND r.kickoff_ms=p.kickoff_ms WHERE p.signal_ms>p.consumed_ms AND p.signal_ms>=? AND p.signal_ms<=? AND p.kickoff_ms>? AND r.observed_ms>=? ORDER BY p.signal_ms ASC LIMIT 100").bind(scanNow-180000,scanNow,scanNow,scanNow-360000).all()).results||[];
const signalBy=new Map();for(const x of signals){if(signalBy.has(x.event_id))signalBy.set(x.event_id,null);else signalBy.set(x.event_id,x);}
const pushed=knownDue.filter(x=>signalBy.get(String(x.id))).sort((a,b)=>signalBy.get(String(a.id)).signal_ms-signalBy.get(String(b.id)).signal_ms).slice(0,16);const pushedIDs=new Set(pushed.map(x=>String(x.id)));
const priority=[...pushed,...knownDue.filter(x=>!pushedIDs.has(String(x.id))).slice(0,32-pushed.length)];const priorityIDs=new Set(priority.map(x=>String(x.id)));
const acceptedWindow=e=>{const raw=String(e.dateOfMatch||'');const t=Date.parse(/(Z|[+-]\d\d:\d\d)$/i.test(raw)?raw:raw+'Z');return Number.isFinite(t)&&t>scanNow&&t<=scanNow+horizon;};
const rest=due.filter(x=>!knownBy.has(String(x.id))&&!priorityIDs.has(String(x.id))&&acceptedWindow(x));
const offset=rest.length?(Number(cursor?.offset||0)%rest.length):0;
const room=48-priority.length;const exploration=rest.length?[...rest.slice(offset),...rest.slice(0,offset)].slice(0,room):[];
const exploreIDs=new Set(exploration.map(x=>String(x.id)));const spare=knownDue.filter(x=>!priorityIDs.has(String(x.id))&&!exploreIDs.has(String(x.id))).slice(0,room-exploration.length);
const selected=[...priority,...exploration,...spare];const rows=[];let checked=0;
for(let i=0;i<selected.length;i+=6){const u=new URL(base+'matches/by-ids');u.searchParams.set('LangCode','bg-BG');for(const e of selected.slice(i,i+6))u.searchParams.append('matchIds',String(e.id));const data=await getJSON(u,'https://elitbet.bg');const allowed=new Set(selected.slice(i,i+6).map(e=>String(e.id)));rows.push(...parseElitbetSnapshot(data,Date.now()).filter(r=>allowed.has(r.eventId)));checked+=selected.slice(i,i+6).length;}
const staged=await stage(env,rows);
await observe(env,source,rows,'ROTATING_BATCH');
const consumed=[];for(const r of rows){const x=signalBy.get(String(r.eventId));if(!x||!pushedIDs.has(String(r.eventId))||String(r.marketId)!==x.market_id||r.home!==x.home||r.away!==x.away||String(r.kickoffRaw)!==String(x.kickoff_raw)||r.receivedMs<x.signal_ms||r.receivedMs>=x.kickoff_ms)continue;consumed.push(env.DB.prepare("UPDATE direct_elitbet_push_signal_v1 SET consumed_ms=max(consumed_ms,?) WHERE event_id=? AND market_id=? AND kickoff_ms=? AND signal_ms>=?").bind(x.signal_ms,x.event_id,x.market_id,x.kickoff_ms,x.signal_ms));}if(consumed.length)await env.DB.batch(consumed);
await env.DB.prepare("INSERT INTO direct_collection_cursor_v1 VALUES('ELITBET',?) ON CONFLICT(source) DO UPDATE SET offset=excluded.offset").bind(rest.length?(offset+exploration.length)%rest.length:0).run();
return record(env,source,'REST_STAGING',{staged,catalog_count:j.length,soccer_count:soccer.length,priority_window_count:due.length,known_priority_count:knownDue.length,known_checked:priority.length+spare.length,push_priority_count:pushed.length,push_priority_confirmed:consumed.length,push_priority_mode:'SSE_HINT_REST_VALIDATED',exploration_checked:exploration.length,exploration_pool_count:rest.length,priority_window_hours:48,unverified_zone_margin_hours:14,detail_checked:checked,detail_sample_count:rows.length,next_offset:rest.length?(offset+exploration.length)%rest.length:0,sample:rows.slice(0,3),production:false});
}
return record(env,source,'UNKNOWN_SOURCE',{production:false});
}catch(e){
const error=String(e.message||e).slice(0,150);
if(error==='HTTP_403'||error==='HTTP_401'){
 await env.DB.prepare("UPDATE direct_access_guard_v1 SET status='ACCESS_BLOCKED',blocked_utc=?,reason=?,next_attempt_ms=NULL WHERE source=?").bind(new Date().toISOString(),error+'; provider server-side access required',source).run();
 return record(env,source,'ACCESS_BLOCKED',{error,production:false});
}
if(error==='HTTP_429'){
 const next=Date.now()+3600000;
 await env.DB.prepare("UPDATE direct_access_guard_v1 SET status='BACKOFF',blocked_utc=?,reason=?,next_attempt_ms=? WHERE source=?").bind(new Date().toISOString(),error,next,source).run();
 return record(env,source,'BACKOFF',{error,next_attempt_ms:next,production:false});
}
return record(env,source,'ERROR',{error,production:false});}}
async function elitbetMinute(env,scheduledTime){
 const now=Date.now(),slot=Math.floor(scheduledTime/60000),token=crypto.randomUUID();
 if(!Number.isSafeInteger(slot)||scheduledTime>now+10000||now-scheduledTime>90000)return;
 const claim=await env.DB.prepare("UPDATE direct_elitbet_minute_lease_v1 SET last_slot=?,lease_until_ms=?,run_id=?,started_ms=? WHERE id=1 AND last_slot<? AND lease_until_ms<=?").bind(slot,now+600000,token,now,slot,now).run();
 if(Number(claim.meta?.changes)!==1)return;
 try{await run(env,'ELITBET')}finally{await env.DB.prepare("UPDATE direct_elitbet_minute_lease_v1 SET lease_until_ms=0,finished_ms=? WHERE id=1 AND run_id=?").bind(Date.now(),token).run();}
}
async function nesineMinute(env,scheduledTime){
 const now=Date.now(),slot=Math.floor(scheduledTime/60000),token=crypto.randomUUID();
 if(!Number.isSafeInteger(slot)||scheduledTime>now+10000||now-scheduledTime>90000)return;
 const claim=await env.DB.prepare("UPDATE direct_nesine_minute_lease_v1 SET last_slot=?,lease_until_ms=?,run_id=?,started_ms=? WHERE id=1 AND last_slot<? AND lease_until_ms<=?").bind(slot,now+600000,token,now,slot,now).run();
 if(Number(claim.meta?.changes)!==1)return;
 try{await run(env,'NESINE')}finally{await env.DB.prepare("UPDATE direct_nesine_minute_lease_v1 SET lease_until_ms=0,finished_ms=? WHERE id=1 AND run_id=?").bind(Date.now(),token).run();}
}
function minuteSources(time){return Math.floor(time/60000)%2===0?['BWIN']:[];}
export default {async scheduled(event,env,ctx){const time=Number(event.scheduledTime||Date.now());ctx.waitUntil(Promise.allSettled([Promise.allSettled([elitbetMinute(env,time),nesineMinute(env,time)]).then(async results=>{for(const r of results)if(r.status==='rejected')console.error('direct_collect',String(r.reason).slice(0,200));await fastAfterCollection(env);}),...minuteSources(time).map(s=>run(env,s))]).then(results=>{for(const r of results)if(r.status==='rejected')console.error('direct_minute_tick',String(r.reason).slice(0,200))}));},async fetch(req,env){const u=new URL(req.url);if(req.method==='GET'&&u.pathname==='/health')return Response.json({service:'sb-radar-direct-diagnostics-v1',mode:'staging_and_diagnostics',production:false});return new Response('Not found',{status:404})}};async function fastAfterCollection(env){
 try{const r=await env.FAST_DETECTOR.process();if(!r?.ok&&r?.status!=='BUSY')console.error('direct_fast_result',String(r?.status||'UNKNOWN'));}
 catch(e){console.error('direct_fast_binding',String(e).slice(0,200));}
}
