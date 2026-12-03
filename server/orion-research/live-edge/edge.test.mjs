import test from 'node:test';
import assert from 'node:assert/strict';
import {edgeInputs,archivedCandidate,makeCaptureHandler} from './live-edge.mjs';
import collector from './collector.mjs';
import {registerSimulation} from './writer.mjs';
const ms=Date.parse('2026-12-03T08:00:00.000Z'), at=new Date(ms).toISOString();
const ref={id:81,at};
const latest={event_id:81,captured_utc:at};
test('inputs are deduplicated and reject stale, future, malformed or oversized events',()=>{
 assert.deepEqual(edgeInputs([ref,ref,{id:5,at:new Date(ms-45001).toISOString()},{id:6,at:new Date(ms+1).toISOString()},{id:-1,at}],ms),[ref]);
 assert.deepEqual(edgeInputs(Array(7).fill(ref),ms),[]);
});
test('archive must exactly match latest persisted capture',()=>{
 assert.equal(archivedCandidate([{...latest,event_id:99}],ref,ms,()=>1),null);
 assert.equal(archivedCandidate([{...latest,captured_utc:new Date(ms+1).toISOString()},latest],ref,ms,()=>1),null);
 assert.equal(archivedCandidate([latest],ref,ms,()=>1),1);
});
function mock({policy='OK',changes=1,write=true}={}){
 let sends=0,register=0,fetches=0;
 const env={ORION_FCM_RUNNER_ENABLED:'1',ORION_FCM:{async deliverOrion(){sends++;}},
  RADAR_DB:{prepare(sql){return {async first(){return {};},bind(){return this;},async all(){fetches++;assert.match(sql,/idx_live_evt/);return {results:[latest]};}}}},
  ORION_DB:{prepare(sql){return {bind(){return this;},async run(){return {meta:{changes}};}}}}};
 const cb=makeCaptureHandler({candidateLive:()=>({now:latest,p:{lift:.1}}),feedPolicy:()=>policy,save:async()=>{register++;return write;}},()=>ms);
 return {env,cb,reads:()=>({sends,register,fetches})};
}
test('eligible paired capture uses only event index and sends only after ledger insert',async()=>{
 const good=mock();assert.deepEqual(await good.cb(good.env,[ref]),{status:'OK',evaluated:1,registered:1});
 assert.deepEqual(good.reads(),{sends:1,register:1,fetches:1});
 const dup=mock({write:false});await dup.cb(dup.env,[ref]);assert.equal(dup.reads().sends,0);
});
test('stale health, duplicate window and oversized input cannot register or dispatch',async()=>{
 for(const bad of [mock({policy:'FEED_STALE'}),mock({changes:0})]){await bad.cb(bad.env,[ref]);assert.deepEqual(bad.reads(),{sends:0,register:0,fetches:0});}
});
test('collector sends a private RPC only after successful capture commit and never on ignored packet',async()=>{
 const _fetch=globalThis.fetch;
 const fixture={event_id:81,fixture:'A – B',kickoff_utc:'2026-12-03T07:30:00.000Z'};
 globalThis.fetch=async()=>new Response(JSON.stringify({events:[{event_id:81,increment_id:123,inplay_stats:{minutes:27,home_team_score:0,away_team_score:0},inplay_stats_metadata:{status:'STARTED',period_status:'R1'},markets:[{id:547,odds:[['1',2],['X',3],['2',4]].map(([name,price])=>({metadata:{name},price}))}]}]}));
 try{
  for(const committed of [0,1]){
   const order=[];
   const db={prepare(sql){return {bind(){return this;},async all(){return {results:sql.includes('quote_state')?[{...fixture,kickoff_utc:new Date(Date.now()-27*60000).toISOString()}]:[]};},async run(){order.push('log');}};},async batch(){order.push('commit');return [{success:true,meta:{changes:committed}},{success:true,meta:{changes:1}}];}};
   const tasks=[];await collector.scheduled({}, {DB:db,ORION_CAPTURE_ENABLED:'1',ORION_CAPTURE:{async notify(x){assert.equal(x[0].id,81);order.push('rpc');}}},{waitUntil(p){tasks.push(p);}});await Promise.all(tasks);
   assert.deepEqual(order,committed===1?['commit','log','rpc']:['commit','log']);
  }
 }finally{globalThis.fetch=_fetch;}
});
test('writer shares DB-side caps and duplicate check for live and cron, leaves legacy calls unchanged',async()=>{
 const p={phase:'LIVE',event_id:81,model_version:'m',fixture:'A – B',kickoff_utc:new Date(ms-27*60000).toISOString(),cutoff_utc:at,choice:'1',odds_bp:20000,rationale:'Test',evidence:{captures:[{captured_utc:at}]}};
 let seen=[];const db={prepare(s){return {bind(...params){seen=[s,params];return this;},async first(){return null;}};}};
 await registerSimulation(db,p,{enforceCaps:true});assert.match(seen[0],/NOT EXISTS/);assert.match(seen[0],/<12/);assert.match(seen[0],/<2/);assert.equal(seen[1].length,12);
 await registerSimulation(db,p);assert.match(seen[0],/VALUES/);assert.equal(seen[1].length,10);
});
