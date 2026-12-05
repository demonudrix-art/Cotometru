import test from 'node:test';
import assert from 'node:assert/strict';
import {registerHooks} from 'node:module';
registerHooks({resolve(specifier,context,next) {
 if(specifier==='cloudflare:workers')return {url:'data:text/javascript,export class WorkerEntrypoint {}',shortCircuit:true};
 return next(specifier,context);
},load(url, context, next) {
 const result=next(url,context);
 if(url===new URL('./runner.mjs',import.meta.url).href)return {...result,source:String(result.source)+'\nexport {liveFeedPolicy,resolveLiveHealth};'};
 return result;
}});
const at=Date.parse('2026-12-03T11:50:31.034Z'), iso=t=>new Date(t).toISOString();
const systemClock=Date.now;Date.now=()=>at;
const {feedPolicy,liveFeedPolicy,resolveLiveHealth,candidateLive,run,OrionCaptureInternal}=await import('./runner.mjs');
Date.now=systemClock;
const {LOCAL_PARTIAL,strictPartialCandidate,makeCaptureHandler}=await import('./live-edge.mjs');
const feed=()=>({status:'warn',observed_utc:iso(at-4000),detail:'Cote incomplete: 6 oferte nerezolvate; scannerul și fallback-ul sunt monitorizate',metric_json:JSON.stringify({sample_age_sec:19,scan_run_age_sec:19,catalog_age_sec:21,guardian_status:'DEGRADED',guardian_unresolved:6,guardian_missing_quotes:6,guardian_age_sec:25,redundancy:{checked_utc:iso(at-23000),requested:28,primary_errors:0,primary_missing:6,unresolved:6,stale_rejected:1,notes:'PRIMARY+SINGLE_EVENT+FRESH_COLLECTOR; same Superbet upstream; provider_absent=0; offer_incomplete=6; unresolved_absent=0; unresolved_incomplete=6'}})});
test('localized stale fallback no longer closes LIVE; prematch stays closed',()=>{
 assert.equal(feedPolicy(feed(),at),'FEED_STALE');
 assert.equal(liveFeedPolicy(feed(),at),LOCAL_PARTIAL);
});
test('global failure, majority incomplete, stale evidence and malformed metrics still block',()=>{
 for(const patch of [
  m=>m.redundancy.primary_errors=1,m=>m.redundancy.requested=11,m=>m.scan_run_age_sec=100,
  m=>m.sample_age_sec=80,m=>m.redundancy.checked_utc=iso(at-91000),
  m=>m.redundancy.notes=m.redundancy.notes.replace('provider_absent=0','provider_absent=1'),
  m=>m.redundancy.notes+='; provider_absent=1',m=>m.guardian_missing_quotes=7,m=>m.redundancy.stale_rejected=7
 ]){const f=feed(),m=JSON.parse(f.metric_json);patch(m);f.metric_json=JSON.stringify(m);assert.equal(liveFeedPolicy(f,at),'FEED_STALE');}
 for(const f of [{...feed(),observed_utc:iso(at-100000)},{...feed(),metric_json:'{'},{...feed(),status:'error'},{...feed(),detail:'Upstream unavailable'}])
 assert.equal(liveFeedPolicy(f,at),'FEED_STALE');
});
const row=(id=11)=>({event_id:id,fixture:'A – B',kickoff_utc:iso(at-21*60000),captured_utc:iso(at-400),period:'R1',minute:21,home_score:0,away_score:0,p1:1.9,px:3.4,p2:4.2,source_status:'STARTED',source_period:'R1'});
const prior=(id=11)=>({...row(id),captured_utc:iso(at-60500),minute:20,p1:2.55,px:3.05,p2:3.1});
test('valid pair is evaluated; reject unknown, suspended, score mismatch and stale snapshots',()=>{
 assert.ok(strictPartialCandidate(candidateLive,row(),[prior()],at));
 for(const cur of [{...row(),source_status:'SUSPENDED'},{...row(),p2:null},{...row(),p1:1},{...row(),captured_utc:iso(at-85000)},{...row(),source_period:'R2'},{...row(),home_score:1}])assert.equal(strictPartialCandidate(candidateLive,cur,[prior()],at),null);
 assert.equal(strictPartialCandidate(candidateLive,row(),[{...prior(),source_status:null}],at),null);
});
function mock(f,collectorRuns=[]){
 const log={local:0,prematch:0,edge:0,writes:0,notifs:0};
 return {log,env:{ORION_CAPTURE_INTAKE:'1',ORION_FCM_RUNNER_ENABLED:'1',ORION_FCM:{async deliverOrion(){log.notifs++;}},RADAR_DB:{prepare(sql){return {params:[],bind(...p){this.params=p;return this;},
 async all(){if(sql.includes('legacy_live_paused=1')){log.collector=(log.collector??0)+1;assert.match(sql,/ORDER BY id DESC LIMIT 2/);return {results:collectorRuns};} if(sql.includes('idx_live_evt')){log.edge++;assert.match(sql,/json_valid/);const id=this.params[0];return {results:[id===11?row():{...row(12),p2:null},prior(id)]};}
 if(sql.includes('FROM live_snapshots')){log.local++;assert.match(sql,/LIMIT 48/);return {results:[row(),{...row(12),p2:null},prior(),prior(12)]};}
 if(sql.includes('FROM event_catalog'))log.prematch++;return {results:[]};},
 async first(){return sql.includes('pulse_state')?f:{sport_id:5,kickoff_utc:row().kickoff_utc};}
 };}},ORION_DB:{prepare(sql){return {bind(){return this;},async run(){return {meta:{changes:1}};},
 async first(){if(sql.includes('count(*) AS n'))return {n:0};if(sql.includes('INSERT INTO')){log.writes++;return {id:1};}return null;},async all(){return {results:[]};}};}}}};
}
test('actual cron path limits reads, registers only good simulated pair, leaves prematch gate closed',async()=>{
 const x=mock(feed());const result=await run(x.env,at,Date.parse('2026-12-03T11:00:00Z'));
 assert.equal(result.state,'FEED_PARTIAL');assert.equal(result.match_level_guard,true);assert.equal(result.candidates,1);assert.equal(result.registered,1);
 assert.deepEqual(x.log,{local:1,prematch:0,edge:0,writes:1,notifs:0});
});
test('actual RPC evaluates exact archived refs; dispatch only upon actual ledger write',async()=>{
 const original=Date.now;Date.now=()=>at;
 try{
  const x=mock(feed()), receiver=new OrionCaptureInternal();receiver.env=x.env;
  const r=await receiver.notify([{id:11,at:row().captured_utc},{id:12,at:row(12).captured_utc}]);
  assert.deepEqual(r,{status:'FEED_PARTIAL',evaluated:2,registered:1});
  assert.equal(x.log.writes,1);assert.equal(x.log.notifs,1);
  const y=mock({...feed(),status:'error'});receiver.env=y.env;
  assert.equal((await receiver.notify([{id:11,at:row().captured_utc}])).status,'FEED_STALE');
  assert.equal(y.log.edge,0);assert.equal(y.log.writes,0);assert.equal(y.log.notifs,0);
 }finally{Date.now=original;}
});

const paused=()=>({status:'down',observed_utc:iso(at-4500),detail:'Scannerul de cote nu mai confirmă procesarea (ultima rulare 3927s)',metric_json:JSON.stringify({source:'scanner+live_snapshots+catalog',catalog_age_sec:19})});
const completed=()=>[{pause_utc:iso(at-360000),started_utc:iso(at-1500),saved:40,successful:1},{pause_utc:iso(at-360000),started_utc:iso(at-61500),saved:38,successful:1}];
test('explicit pause, working archive and controlled proof restore both LIVE routes but not PREMATCH',async()=>{
 const x=mock(paused(),completed());const c=await run(x.env,at,Date.parse('2026-12-03T11:00:00Z'));
 assert.equal(c.priority_collector_guard,true);assert.equal(c.registered,1);assert.equal(x.log.prematch,0);
 const rpc=new OrionCaptureInternal();rpc.env=x.env;
 assert.deepEqual(await rpc.notify([{id:11,at:row().captured_utc}]),{status:'FEED_PARTIAL',evaluated:1,registered:1});
});
test('inactive priority, error, empty runs, old data or wrong outage reason cannot take the alternative',async()=>{
 for(const rs of [[],completed().slice(0,1),[{...completed()[0],successful:0},completed()[1]],[{...completed()[0],saved:0},completed()[1]],
 [{...completed()[0],started_utc:iso(at-81000)},completed()[1]],completed().map(x=>({...x,pause_utc:iso(at-61000)}))]){
  assert.equal((await resolveLiveHealth(paused(),at,mock(paused(),rs).env.RADAR_DB)).policy,'FEED_STALE');
 }
 for(const f of [{...paused(),detail:'Upstream unavailable'},{...paused(),observed_utc:iso(at-180000)},{...paused(),metric_json:'not JSON'}]){
  assert.equal((await resolveLiveHealth(f,at,mock(f,completed()).env.RADAR_DB)).policy,'FEED_STALE');
 }
});
test('in priority mode a capture older than the last successful run is not selected',()=>{
 assert.ok(strictPartialCandidate(candidateLive,row(),[prior()],at,at-1500));
 assert.equal(strictPartialCandidate(candidateLive,row(),[prior()],at,at-200),null);
});

const coverage=(patch={})=>({status:'warn',observed_utc:iso(at-56000),detail:'Superbet online: 823 valide, 12 absente din ofertă',metric_json:JSON.stringify({age_sec:19,received:823,valid:823,missing:12,invalid:0,archive_verified:1,...patch})});
test('new warning leaves PREMATCH closed and both LIVE routes use only proven archived rows',async()=>{
 const f=coverage();assert.equal(feedPolicy(f,at),'FEED_STALE');
 const x=mock(f,completed()), c=await run(x.env,at,Date.parse('2026-12-03T11:00:00Z'));
 assert.equal(c.priority_collector_guard,true);
 assert.equal(c.candidates,1);assert.equal(c.registered,1);
 assert.deepEqual(x.log,{local:1,prematch:0,edge:0,writes:1,notifs:0,collector:1});
 const priorClock=Date.now;Date.now=()=>at;
 try{
   const y=mock(f,completed()), rpc=new OrionCaptureInternal();rpc.env=y.env;
   assert.deepEqual(await rpc.notify([{id:11,at:row().captured_utc},{id:12,at:row(12).captured_utc},{id:13,at:iso(at-401)}]),{status:'FEED_PARTIAL',evaluated:2,registered:1});
   assert.deepEqual(y.log,{local:0,prematch:0,edge:3,writes:1,notifs:1,collector:1});
 }finally{Date.now=priorClock;}
});
test('only fresh verified coverage with a small missing-only cohort qualifies',async()=>{
 for(const f of [
   coverage({archive_verified:0}),coverage({archive_verified:'1'}),coverage({received:830}),coverage({invalid:1}),
   coverage({valid:0}),coverage({missing:0}),coverage({age_sec:25}),coverage({age_sec:-1}),coverage({age_sec:'19'}),
   {...coverage({missing:80}),detail:'Superbet online: 823 valide, 80 absente din ofertă'},
   {...coverage(),detail:'Superbet online: 823 valide, 11 absente din ofertă'},
   {...coverage(),detail:'Generic warning'}, {...coverage(),metric_json:'{'},{...coverage(),metric_json:'null'},
   {...coverage(),observed_utc:iso(at+6000)},{...coverage(),observed_utc:iso(at-90000)},
   {...coverage(),status:'down'}
 ]) {
   const x=mock(f,completed());
   assert.equal((await resolveLiveHealth(f,at,x.env.RADAR_DB)).policy,'FEED_STALE');
   assert.equal(x.log.collector,undefined);
 }
});
test('new warning fails closed when collector proof is inactive, stale, empty or noncontiguous',async()=>{
 const [latest,earlier]=completed();
 for(const runs of [[],[latest],[{...latest,successful:0},earlier],[{...latest,saved:0},earlier],
   [{...latest,started_utc:iso(at-81000)},earlier],[latest,{...earlier,started_utc:iso(at-101500)}],
   [latest,{...earlier,pause_utc:iso(at-55000)}]]) {
   const f=coverage(),x=mock(f,runs);
   const c=await run(x.env,at);assert.equal(c.state,'FEED_STALE');
   assert.deepEqual(x.log,{local:0,prematch:0,edge:0,writes:0,notifs:0,collector:1});
 }
});

const mixed=(opts={})=>{
 const metrics={age_sec:19,received:1114,valid:1113,missing:9,invalid:1,archive_verified:1,...opts};
 return {status:'warn',observed_utc:iso(at-56000),detail:`Superbet online: ${metrics.valid} valide, ${metrics.missing} absente din ofertă`,metric_json:JSON.stringify(metrics)};
};
test('one invalid offer does not suppress another proven event on cron and RPC',async()=>{
 const f=mixed();
 assert.equal(feedPolicy(f,at),'FEED_STALE');
 const x=mock(f,completed()), c=await run(x.env,at,Date.parse('2026-12-03T11:00:00Z'));
 assert.equal(c.priority_collector_guard,true);
 assert.equal(c.candidates,1); assert.equal(c.registered,1);
 assert.deepEqual(x.log,{local:1,prematch:0,edge:0,writes:1,notifs:0,collector:1});
 const priorClock=Date.now;Date.now=()=>at;
 try{
   const y=mock(f,completed()), rpc=new OrionCaptureInternal();rpc.env=y.env;
   const bad={id:12,at:row(12).captured_utc};
   assert.equal((await rpc.notify([bad])).registered,0); assert.equal(y.log.notifs,0);
   assert.deepEqual(await rpc.notify([{id:11,at:row().captured_utc},bad]),{status:'FEED_PARTIAL',evaluated:2,registered:1});
   assert.equal(y.log.writes,1); assert.equal(y.log.notifs,1);
 }finally{Date.now=priorClock;}
 assert.equal((await resolveLiveHealth(mixed({missing:0}),at,mock(f,completed()).env.RADAR_DB)).policy,LOCAL_PARTIAL);
});
test('inconsistent counts, higher corruption, excessive gaps and old mixed pulses fail closed',async()=>{
 for(const patch of [
  {invalid:-1}, {invalid:'1'}, {invalid:0.5}, {invalid:2,valid:1112},
  {received:999,valid:998}, {valid:1114}, {valid:'1113'}, {missing:55},
  {age_sec:25}, {missing:-1}, {archive_verified:0}
 ]){
  const f=mixed(patch),x=mock(f,completed());
  assert.equal((await resolveLiveHealth(f,at,x.env.RADAR_DB)).policy,'FEED_STALE');
  assert.equal(x.log.collector,undefined);
 }
});

test('RPC replays a late fresh warning once, without reusing the stale pulse',async()=>{
 const old={...coverage(),observed_utc:iso(at-62100)};
 const fresh={...coverage(),observed_utc:iso(at+2308)};
 const x=mock(old,completed());
 const radar=x.env.RADAR_DB,prepare=radar.prepare; let reads=0,now=at,waits=0;
 radar.prepare=sql=>sql.includes('pulse_state')?{async first(){return ++reads===1?old:fresh;}}:prepare(sql);
 const h=makeCaptureHandler({candidateLive,feedPolicy:resolveLiveHealth,save:async()=>false},()=>now,async delay=>{waits++;now+=delay;});
 assert.deepEqual(await h(x.env,[{id:11,at:row().captured_utc}]),{status:'FEED_PARTIAL',evaluated:1,registered:0});
 assert.equal(reads,2);assert.equal(waits,1);assert.equal(x.log.notifs,0);
});
test('RPC retry fails closed for unchanged or newly invalid archive warning',async()=>{
 for(const next of ['unchanged','invalid','wrong counts']){
  const old={...coverage(),observed_utc:iso(at-62100)};
  const fresh=next==='unchanged'?old:{...coverage(next==='invalid'?{invalid:2,valid:821}:{received:829}),observed_utc:iso(at+2400)};
  const x=mock(old,completed());const radar=x.env.RADAR_DB,prepare=radar.prepare;let reads=0,now=at;
  radar.prepare=sql=>sql.includes('pulse_state')?{async first(){return ++reads===1?old:fresh;}}:prepare(sql);
  const h=makeCaptureHandler({candidateLive,feedPolicy:resolveLiveHealth,save:async()=>assert.fail('write')},()=>now,async delay=>{now+=delay;});
  assert.equal((await h(x.env,[{id:11,at:row().captured_utc}])).status,'FEED_STALE');
  assert.equal(reads,2);assert.equal(x.log.edge,0);assert.equal(x.log.notifs,0);
 }
});
test('RPC starts no retry for malformed freshness or non-age rejection',async()=>{
 for(const f of [coverage({archive_verified:0}),coverage({age_sec:80}),{...coverage(),metric_json:'{'}]){
  const x=mock(f,completed());const h=makeCaptureHandler({candidateLive,feedPolicy:resolveLiveHealth,save:async()=>assert.fail('write')},()=>at,async()=>assert.fail('retry timer'));
  assert.equal((await h(x.env,[{id:11,at:row().captured_utc}])).status,'FEED_STALE');
  assert.equal(x.log.edge,0);assert.equal(x.log.notifs,0);
 }
});

test('RPC drops an exact ref that exceeds 45 seconds while waiting',async()=>{
 const old={...coverage(),observed_utc:iso(at-62100)};
 const x=mock(old,completed());const radar=x.env.RADAR_DB,prepare=radar.prepare;let reads=0,now=at;
 radar.prepare=sql=>sql.includes('pulse_state')?{async first(){reads++;return old;}}:prepare(sql);
 const h=makeCaptureHandler({candidateLive,feedPolicy:resolveLiveHealth,save:async()=>assert.fail('write')},()=>now,async delay=>{now+=delay;});
 assert.equal((await h(x.env,[{id:11,at:iso(at-44000)}])).status,'FEED_STALE');
 assert.equal(reads,1);assert.equal(x.log.edge,0);assert.equal(x.log.notifs,0);
});
