import {normalize,responseFreshness} from "./pilot.mjs";
const MAX_BYTES=4*1024*1024, DAY=86400000;
const json=(value,status=200)=>Response.json(value,{status,headers:{"Cache-Control":"no-store"}});
const hex=bytes=>Array.from(new Uint8Array(bytes),x=>x.toString(16).padStart(2,"0")).join("");
async function authorized(req,env){
 const secret=env.BETANO_BROWSER_TOKEN;
 if(typeof secret!=="string"||secret.length<32)return false;
 const a=req.headers.get("Authorization")||"";
 if(a.length>512||!a.startsWith("Bearer "))return false;
 const enc=new TextEncoder();
 const [x,y]=await Promise.all([a.slice(7),secret].map(v=>crypto.subtle.digest("SHA-256",enc.encode(v))));
 let diff=0;const b=new Uint8Array(x),c=new Uint8Array(y);
 for(let i=0;i<b.length;i++)diff|=b[i]^c[i];
 return diff===0;
}
export function validateCapture(p,now){
 if(p?.schema!=="BETANO_BROWSER_CALENDAR_V1"||p.collectorId!=="betano-playwright-v1")throw Error("SCHEMA");
 if(!/^[a-f0-9-]{36}$/i.test(p.captureId||""))throw Error("CAPTURE_ID");
 if(!Number.isSafeInteger(p.receivedMs)||p.receivedMs>now+5000||now-p.receivedMs>120000)throw Error("STALE_CAPTURE");
 if(!Number.isSafeInteger(p.dayMs)||p.dayMs%DAY!==0||p.dayMs<Math.floor(now/DAY)*DAY||p.dayMs>Math.floor(now/DAY)*DAY+2*DAY)throw Error("DAY_RANGE");
 if(p.httpStatus!==200)throw Error("UPSTREAM_NOT_OK");
 const h=new Headers();
 for(const k of ["age","date","content-type"])if(typeof p.headers?.[k]==="string")h.set(k,p.headers[k]);
 if(!(h.get("content-type")||"").toLowerCase().includes("json"))throw Error("NOT_JSON");
 const {date,age}=responseFreshness(h,p.receivedMs);
 if(now-date>120000)throw Error("STALE_SOURCE");
 const blocks=p.payload?.data?.blocks;
 if(!Array.isArray(blocks)||blocks.length>500||blocks.some(b=>!Array.isArray(b.events)))throw Error("SCHEMA_BLOCKS");
 const raw=blocks.flatMap(b=>b.events);
 if(raw.length>1500)throw Error("TOO_MANY_EVENTS");
 const rows=new Map(),conflicts=new Set();
 for(const e of raw){
  const n=normalize(e,now,p.dayMs);if(!n)continue;
  const k=n.id+":"+n.ko,old=rows.get(k);
  if(old&&JSON.stringify(old)!==JSON.stringify(n))conflicts.add(k);else rows.set(k,n);
 }
 for(const k of conflicts){const n=rows.get(k);rows.set(k,{id:n.id,ko:n.ko,state:"IDENTITY_REVIEW",reason:"CONFLICTING_DUPLICATE"});}
 const list=[...rows.values()].sort((a,b)=>a.ko-b.ko||(a.id<b.id?-1:a.id>b.id?1:0));
 return {date,age,rows:list,valid:list.filter(r=>r.state==="AVAILABLE").length};
}
export default {async fetch(req,env){
 const u=new URL(req.url);
 if(u.pathname!=="/v1/browser-ingest"||req.method!=="POST")return json({error:"NOT_FOUND"},404);
 if(!await authorized(req,env))return json({error:"UNAUTHORIZED"},401);
 if(!(req.headers.get("content-type")||"").toLowerCase().includes("application/json"))return json({error:"CONTENT_TYPE"},415);
 let body;try{
  const reader=req.body?.getReader();if(!reader)return json({error:"EMPTY"},400);
  const chunks=[];let total=0;
  while(true){const {done,value}=await reader.read();if(done)break;total+=value.byteLength;if(total>MAX_BYTES){await reader.cancel();return json({error:"TOO_LARGE"},413);}chunks.push(value);}
  body=new Uint8Array(total);let at=0;for(const c of chunks){body.set(c,at);at+=c.length;}
 }catch{return json({error:"READ_FAILED"},400);}
 let p,v;const now=Date.now();
 try{p=JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(body));v=validateCapture(p,now);}catch(e){return json({error:String(e.message||"INVALID").slice(0,100)},422);}
 const sha=hex(await crypto.subtle.digest("SHA-256",body)),db=env.BETANO_DB;
 const prior=await db.prepare("SELECT sha256,event_count,valid_count FROM betano_browser_receipts_v1 WHERE capture_id=?").bind(p.captureId).first();
 if(prior)return prior.sha256===sha?json({status:"DUPLICATE",eventCount:prior.event_count,validCount:prior.valid_count}):json({error:"CAPTURE_ID_CONFLICT"},409);
 const statements=[db.prepare("INSERT INTO betano_browser_receipts_v1 VALUES(?,?,?,?,?,?,?,?,?,?,?)").bind(p.captureId,sha,p.collectorId,p.dayMs,p.receivedMs,now,v.date,v.age,v.rows.length,v.valid,"SHADOW_BROWSER_CAPTURE")];
 const fingerprint=hex(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(JSON.stringify([p.dayMs,v.rows]))));
 statements.push(db.prepare("INSERT OR IGNORE INTO betano_browser_snapshots_v2(fingerprint,canonical_capture_id,day_ms,created_ms) VALUES(?,?,?,?)").bind(fingerprint,p.captureId,p.dayMs,now));
 statements.push(db.prepare("INSERT INTO betano_browser_snapshot_links_v2(capture_id,fingerprint) VALUES(?,?)").bind(p.captureId,fingerprint));
 for(let i=0;i<v.rows.length;i+=100){
  const rows=v.rows.slice(i,i+100);
  statements.push(db.prepare("INSERT INTO betano_browser_rows_v1(capture_id,event_id,kickoff_ms,state,normalized_json) SELECT ?,json_extract(value,'$.id'),json_extract(value,'$.ko'),json_extract(value,'$.state'),json(value) FROM json_each(?) WHERE EXISTS(SELECT 1 FROM betano_browser_snapshots_v2 WHERE fingerprint=? AND canonical_capture_id=?)").bind(p.captureId,JSON.stringify(rows),fingerprint,p.captureId));
 }
 try{await db.batch(statements);}catch{
  const x=await db.prepare("SELECT sha256 FROM betano_browser_receipts_v1 WHERE capture_id=?").bind(p.captureId).first();
  if(x)return x.sha256===sha?json({status:"DUPLICATE"}):json({error:"CAPTURE_ID_CONFLICT"},409);
  return json({error:"WRITE_FAILED"},503);
 }
 const stored=await db.prepare("SELECT canonical_capture_id FROM betano_browser_snapshots_v2 WHERE fingerprint=?").bind(fingerprint).first();
 return json({status:"ACCEPTED_SHADOW",eventCount:v.rows.length,validCount:v.valid,cacheAgeSec:v.age,unchangedSnapshot:stored?.canonical_capture_id!==p.captureId},201);
}};