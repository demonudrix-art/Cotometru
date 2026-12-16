import {parseNesineSnapshot,parseElitbetSnapshot} from './adapters-v1.mjs';
import {parseBwinSnapshot} from './bwin-adapter-v1.mjs';
const sources=['NESINE','ELITBET','BWIN'];
async function getJSON(url,origin){const r=await fetch(url,{headers:{Accept:'application/json',Origin:origin,...(new URL(url).hostname==='sport.oddstech.net'?{'x-platform-site':'ELBG','x-platform-channel':'Web'}:{})},redirect:'manual',signal:AbortSignal.timeout(12000)});if(!r.ok)throw Error('HTTP_'+r.status);return r.json();}
async function record(env,source,status,detail){await env.DB.prepare("INSERT INTO direct_diagnostic_runs_v1(source,checked_utc,status,detail_json) VALUES(?,?,?,?) ON CONFLICT(source) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail_json=excluded.detail_json").bind(source,new Date().toISOString(),status,JSON.stringify(detail)).run();}
async function stage(env,rows){
let changed=0;
for(let i=0;i<rows.length;i+=40){const batch=rows.slice(i,i+40).map(r=>{
const kickoff=String(r.kickoffMs??r.kickoffRaw??'');
const quote=r.rawOutcomes? r.rawOutcomes.map(x=>[x.code,x.price]).sort((a,b)=>a[0]-b[0]):[r.p1,r.px,r.p2];
const fingerprint=JSON.stringify([r.home,r.away,quote,r.status,r.blocker,r.selectionIds||null]);
return env.DB.prepare("INSERT INTO direct_collection_current_v1 VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET fingerprint=excluded.fingerprint,payload_json=excluded.payload_json,received_ms=excluded.received_ms,home=excluded.home,away=excluded.away WHERE excluded.received_ms>direct_collection_current_v1.received_ms AND excluded.fingerprint<>direct_collection_current_v1.fingerprint").bind(r.source,r.eventId,r.marketId,kickoff,r.home,r.away,fingerprint,JSON.stringify(r),r.receivedMs);
});if(batch.length){const res=await env.DB.batch(batch);changed+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}}
return changed;
}
async function run(env,source){
const permission=await env.DB.prepare("SELECT permission_state FROM direct_sources_v1 WHERE source=?").bind(source).first();
if(permission?.permission_state!=='APPROVED')return record(env,source,'PERMISSION_BLOCKED',{});
const control=await env.DB.prepare('SELECT collector_enabled,mode FROM direct_collection_control_v1 WHERE source=?').bind(source).first();
try{
if(!control?.collector_enabled)return record(env,source,'PREMATCH_MAPPING_REQUIRED',{collection_requested:true,collector_active:false,mode:control?.mode,production:false});
if(source==='NESINE'){
const j=await getJSON('https://cdnbulten.nesine.com/v2/Bulten/GetPreBulten?sportId=1&nsnIds=268_38_12_3_1','https://www.nesine.com');
const rows=parseNesineSnapshot(j,Date.now());
const staged=await stage(env,rows);
return record(env,source,'REST_STAGING',{staged,count:rows.length,catalog_count:j.d?.sg?.EAW?.length||0,versions:j.d?.sg?{event:j.d.sg.eventVersion,market:j.d.sg.marketVersion,odd:j.d.sg.oddVersion}:null,sample:rows.slice(0,3),production:false});
}
if(source==='ELITBET'){
const base='https://sport.oddstech.net/api/bettingfeed/';
const j=await getJSON(base+'matches/prematch?LangCode=bg-BG','https://elitbet.bg');
if(!Array.isArray(j))throw Error('CATALOG_SCHEMA');if(j.length===0)throw Error('EMPTY_PROVIDER_CATALOG');
const soccer=j.filter(e=>e.sportType?.name==='Soccer'&&e.status==='Not started'&&e.bettingAvailability===1&&e.id);
const cursor=await env.DB.prepare("SELECT offset FROM direct_collection_cursor_v1 WHERE source='ELITBET'").first();
soccer.sort((a,b)=>String(a.id).localeCompare(String(b.id)));
const offset=soccer.length?(Number(cursor?.offset||0)%soccer.length):0;
const selected=soccer.slice(offset,offset+48);const rows=[];let checked=0;
for(let i=0;i<selected.length;i+=6){const u=new URL(base+'matches/by-ids');u.searchParams.set('LangCode','bg-BG');for(const e of selected.slice(i,i+6))u.searchParams.append('matchIds',String(e.id));const data=await getJSON(u,'https://elitbet.bg');const allowed=new Set(selected.slice(i,i+6).map(e=>String(e.id)));rows.push(...parseElitbetSnapshot(data,Date.now()).filter(r=>allowed.has(r.eventId)));checked+=selected.slice(i,i+6).length;}
const staged=await stage(env,rows);
await env.DB.prepare("INSERT INTO direct_collection_cursor_v1 VALUES('ELITBET',?) ON CONFLICT(source) DO UPDATE SET offset=excluded.offset").bind(soccer.length?(offset+checked)%soccer.length:0).run();
return record(env,source,'REST_STAGING',{staged,catalog_count:j.length,soccer_count:soccer.length,detail_checked:checked,detail_sample_count:rows.length,next_offset:soccer.length?(offset+checked)%soccer.length:0,sample:rows.slice(0,3),production:false});
}
if(source==='BWIN'){
const u=new URL('https://www.bwin.mx/es/sports/api/widget/widgetdata');
for(const [k,v] of Object.entries({layoutSize:'Large',page:'SportLobby',sportId:'4',widgetId:'/mobilesports-v1.0/layout/layout_standards/modules/sportgrid',shouldIncludePayload:'true'}))u.searchParams.set(k,v);
const res=await fetch(u,{headers:{Accept:'application/json','x-bwin-sports-api':'prod','sports-api-version':'SportsAPIv2'},redirect:'manual',signal:AbortSignal.timeout(12000)});
if(!res.ok)throw Error('HTTP_'+res.status);
const rows=parseBwinSnapshot(await res.json(),Date.now());
if(!rows.length)throw Error('NO_VERIFIED_WIDGET_CANDIDATES');
await stage(env,rows);
return record(env,source,'REST_WIDGET_STAGING',{count:rows.length,production:false,coverage:'SPORTGRID_ONLY',push_prematch_verified:false});
}
return record(env,source,'UNKNOWN_SOURCE',{production:false});
}catch(e){return record(env,source,'ERROR',{error:String(e.message||e).slice(0,150),production:false});}}
export default {async scheduled(event,env,ctx){ctx.waitUntil(Promise.all(sources.map(s=>run(env,s))))},async fetch(req,env){const u=new URL(req.url);if(req.method==='GET'&&u.pathname==='/health')return Response.json({service:'sb-radar-direct-diagnostics-v1',mode:'staging_and_diagnostics',production:false});return new Response('Not found',{status:404})}};