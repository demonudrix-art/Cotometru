import {test} from 'node:test';
import assert from 'node:assert/strict';
import {providerDecision,recordProvider,retryAfterMs} from './gdelt-cooldown.mjs';
const m=60000;
test('429 honors server Retry-After and makes next tick skip',()=>{
 const now=1000000000;
 const r=recordProvider(null,{status:429,retry_after:'5400'},now);
 assert.equal(r.next_at,now+90*m);
 assert.equal(providerDecision(r,now+15*m).attempt,false);
 assert.equal(providerDecision(r,now+90*m).attempt,true);
});
test('timeout backs off and recovery resets; max 6h for local backoff',()=>{
 const now=1000000000;let r=recordProvider(null,{status:0},now);
 assert.equal(r.next_at,now+15*m);
 r=recordProvider(r,{status:0},r.next_at);assert.equal(r.next_at,now+45*m);
 r=recordProvider({failures:8},{status:0},now);assert.equal(r.next_at,now+360*m);
 assert.deepEqual(recordProvider(r,{ok:true},now),{state:'ok',failures:0,next_at:null});
});
test('supports valid provider HTTP date, rejects malformed, past clamps to zero',()=>{
 const now=1000000000;
 assert.equal(retryAfterMs(new Date(now+5*m).toUTCString(),now),5*m);
 assert.equal(retryAfterMs('garbage',now),null);
 assert.equal(retryAfterMs(new Date(now-1000).toUTCString(),now),0);
});
