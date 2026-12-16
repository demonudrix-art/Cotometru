import {parseNesineSnapshot,parseElitbetSnapshot} from './adapters-v1.mjs';
const sources=['NESINE','ELITBET','CALIENTE'];
async function getJSON(url,origin){const r=await fetch(url,{headers:{Accept:'application/json',Origin:origin},redirect:'manual',signal:AbortSignal.timeout(12000)});if(!r.ok)throw Error('HTTP_'+r.status);return r.json();}
async function record(env,source,status,detail){await env.DB.prepare("INSERT INTO direct_diagnostic_runs_v1(source,checked_utc,status,detail_json) VALUES(?,?,?,?) ON CONFLICT(source) DO UPDATE SET checked_utc=excluded.checked_utc,status=excluded.status,detail_json=excluded.detail_json").bind(source,new Date().toISOString(),status,JSON.stringify(detail)).run();}
async function run(env,source){
const permission=await env.DB.prepare("SELECT permission_state FROM direct_sources_v1 WHERE source=?").bind(source).first();
if(permission?.permission_state!=='APPROVED')return record(env,source,'PERMISSION_BLOCKED',{});
try{
if(source==='NESINE'){
const j=await getJSON('https://cdnbulten.nesine.com/v2/Bulten/GetPreBulten?sportId=1&nsnIds=268_38_12_3_1','https://www.nesine.com');
const rows=parseNesineSnapshot(j,Date.now());
return record(env,source,'REST_DIAGNOSTIC',{count:rows.length,catalog_count:j.d?.sg?.EAW?.length||0,versions:j.d?.sg?{event:j.d.sg.eventVersion,market:j.d.sg.marketVersion,odd:j.d.sg.oddVersion}:null,sample:rows.slice(0,3),production:false});
}
if(source==='ELITBET'){
const base='https://sport.oddstech.net/api/bettingfeed/';
const j=await getJSON(base+'matches/prematch?LangCode=bg-BG','https://elitbet.bg');
if(!Array.isArray(j))throw Error('CATALOG_SCHEMA');
const soccer=j.filter(e=>e.sportType?.name==='Soccer'&&e.status==='Not started'&&e.bettingAvailability===1&&e.id);
const u=new URL(base+'matches/by-ids');u.searchParams.set('LangCode','bg-BG');for(const e of soccer.slice(0,6))u.searchParams.append('matchIds',String(e.id));
const rows=soccer.length?parseElitbetSnapshot(await getJSON(u,'https://elitbet.bg'),Date.now()):[];
return record(env,source,'REST_DIAGNOSTIC',{catalog_count:j.length,soccer_count:soccer.length,detail_sample_count:rows.length,sample:rows.slice(0,3),production:false});
}
return record(env,source,'PREMATCH_MAPPING_REQUIRED',{production:false,note:'Observed WebSocket prices correspond to live matches; no prematch data committed.'});
}catch(e){return record(env,source,'ERROR',{error:String(e.message||e).slice(0,150),production:false});}}
export default {async scheduled(event,env,ctx){ctx.waitUntil(Promise.all(sources.map(s=>run(env,s))))},async fetch(req,env){const u=new URL(req.url);if(req.method==='GET'&&u.pathname==='/health')return Response.json({service:'sb-radar-direct-diagnostics-v1',mode:'diagnostic_only',production:false});return new Response('Not found',{status:404})}};