import test from 'node:test';
import assert from 'node:assert/strict';
import {registerHooks} from 'node:module';
registerHooks({resolve(s,c,n){ return s==='cloudflare:workers'?{url:'data:text/javascript,export class WorkerEntrypoint {}',shortCircuit:true}:n(s,c); }});
const {run,OrionCaptureInternal}=await import('./runner.mjs');
const at=Date.parse('2026-12-06T17:00:00Z');
const failDB={prepare(){throw new Error('unexpected DB read or mutation')}};
const config={ORION_SINGLE_SIMULATIONS_PAUSED:'1',ORION_CAPTURE_INTAKE:'1',ORION_DB:failDB,RADAR_DB:failDB};
test('nonhour pause skips all singles work',async()=>{
 assert.deepEqual(await run(config,at,at+300000),{state:'SINGLES_PAUSED',registered:0,prematch:0,settled:0,checked_at:new Date(at).toISOString()});
});
test('hourly pause still invokes existing settlement path',async()=>{
 let seen=false;
 const db={prepare(sql){assert.match(sql,/SELECT .* orion_projection_v1/);seen=true;return {bind(status){assert.equal(status,'PENDING');return {all:async()=>({results:[]})}}};}};
 const r=await run({...config,ORION_DB:db},at,at);
 assert(seen);assert.equal(r.registered+r.prematch,0);
});
test('capture RPC pause returns existing disabled contract',async()=>{
 const x=new OrionCaptureInternal();x.env=config;
 assert.deepEqual(await x.notify([{event_id:1}]),{status:'DISABLED',registered:0});
});