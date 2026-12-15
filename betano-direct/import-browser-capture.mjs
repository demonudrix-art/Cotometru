// Import previously saved Playwright OFFLINE_USER_CAPTURE JSON into quarantine only.
// Node 22+. Set CF_ACCOUNT_ID, CF_CAPTURE_DB_ID and a D1-scoped CF_API_TOKEN in environment.
// node import-browser-capture.mjs capture-stage.json
import {readFileSync} from "node:fs";
import assert from "node:assert/strict";
const input=JSON.parse(readFileSync(process.argv[2],"utf8"));
const {CF_ACCOUNT_ID:a,CF_CAPTURE_DB_ID:d,CF_API_TOKEN:token}=process.env;
assert.match(a||"",/^[a-f0-9]{32}$/i);assert.match(d||"",/^[a-f0-9-]{36}$/i);assert.ok(token,"D1-scoped API credential required");
assert.match(input.capture_sha,/^[a-f0-9]{64}$/);assert.equal(input.source,"OFFLINE_USER_CAPTURE");assert.equal(input.source_observed_ms,null);
assert.ok(Number.isSafeInteger(input.received_ms)&&input.received_ms>0&&input.received_ms<=Date.now());
assert.ok(Array.isArray(input.rows)&&input.rows.length<=5000);assert.equal(input.events,input.rows.length);
assert.equal(input.valid,input.rows.filter(r=>r[3]==="AVAILABLE").length);
assert.equal(new Set(input.rows.map(r=>r[0]+":"+r[1])).size,input.events);
for(const r of input.rows){
  assert.equal(r.length,11);assert.match(r[0],/^[A-Za-z0-9_-]{1,80}$/);assert.ok(Number.isSafeInteger(r[1])&&r[1]>0);
  assert.ok(["AVAILABLE","NO_1X2","SUSPENDED","IDENTITY_REVIEW"].includes(r[3]));
  if(r[3]==="AVAILABLE"){assert.ok(r[2]&&r[4]&&r[5]&&r[4]!==r[5]);assert.ok(r.slice(8).every(x=>Number.isFinite(x)&&x>1&&x<=10000));}
  else assert.ok(r.slice(8).every(x=>x===null));
}
const path="https://api.cloudflare.com/client/v4/accounts/"+a+"/d1/database/"+d+"/query";
async function query(sql,params=[]){
  const res=await fetch(path,{method:"POST",headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify({sql,params}),redirect:"error",signal:AbortSignal.timeout(20000)});
  if(!res.ok)throw Error("D1 HTTP "+res.status);
  const p=await res.json();if(!p.success||!p.result?.[0]?.success)throw Error("D1 query failed");return p.result[0];
}
const b=input;
await query("INSERT OR IGNORE INTO betano_capture_batches_v1(capture_sha,source,received_ms,imported_ms,source_observed_ms,blocks,events,markets,valid,browser_engine) VALUES(?,?,?,?,?,?,?,?,?,?)",[b.capture_sha,b.source,b.received_ms,Date.now(),null,b.blocks,b.events,b.markets,b.valid,b.browser_engine]);
const sql="INSERT INTO betano_capture_stage_v1(capture_sha,event_id,kickoff_ms,market_id,state,home_id,away_id,home,away,p1,px,p2) SELECT ?,json_extract(value,'$[0]'),json_extract(value,'$[1]'),json_extract(value,'$[2]'),json_extract(value,'$[3]'),json_extract(value,'$[4]'),json_extract(value,'$[5]'),json_extract(value,'$[6]'),json_extract(value,'$[7]'),json_extract(value,'$[8]'),json_extract(value,'$[9]'),json_extract(value,'$[10]') FROM json_each(?) WHERE 1 ON CONFLICT(capture_sha,event_id,kickoff_ms) DO NOTHING";
let inserted=0;
for(let i=0;i<b.rows.length;i+=100){
  const r=await query(sql,[b.capture_sha,JSON.stringify(b.rows.slice(i,i+100))]);inserted+=r.meta.changes||0;
}
const audit=(await query("SELECT * FROM betano_capture_audit_v1 WHERE capture_sha=?",[b.capture_sha])).results[0];
assert.equal(audit.status,"COMPLETE_OFFLINE_CAPTURE");assert.equal(audit.staged_events,b.events);assert.equal(audit.staged_valid,b.valid);
console.log(JSON.stringify({inserted,audit},null,2));
