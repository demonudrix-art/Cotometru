import {test} from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {quietHours,acceptsClient,makePayload,dispatchOrion} from './orion-notifications.mjs';
import {makeOrionPreferenceHandler} from './orion-preference.mjs';
import {readFileSync} from 'node:fs';
const schema=readFileSync(new URL('./notification-schema.sql',import.meta.url),'utf8')+readFileSync(new URL('./notification-outcome-schema.sql',import.meta.url),'utf8');
const when=Date.parse('2026-12-03T08:30:00.000Z'),iso=x=>new Date(x).toISOString();
const dev='a'.repeat(40), token='synthetic-token-not-real-0000000000000';
function d1(db){return {prepare(sql){const stmt=db.prepare(sql);return {bind(...params){return {all:async()=>({results:stmt.all(...params)}),first:async()=>stmt.get(...params),run:async()=>({meta:{changes:stmt.run(...params).changes}})}}};}};}
function setup(){
 const ledger=new DatabaseSync(':memory:'), radar=new DatabaseSync(':memory:');
 ledger.exec(schema);
 ledger.exec("CREATE TABLE orion_predictions_v1(id INTEGER PRIMARY KEY, source TEXT, fixture TEXT, phase TEXT, registered_utc TEXT, kickoff_utc TEXT);CREATE TABLE orion_projection_v1(prediction_id INTEGER PRIMARY KEY,status TEXT)");
 radar.exec("CREATE TABLE sb_radar_fcm_registry(device_id TEXT,fcm_token TEXT);CREATE TABLE ghost_equal_mobile_devices(device_id TEXT,app_version TEXT,blocked INTEGER);CREATE TABLE sb_licenses(device_id TEXT,status TEXT,expires_utc TEXT);CREATE TABLE sb_owner_authorized_devices(device_id TEXT);CREATE TABLE sb_device_profiles(device_id TEXT,username TEXT,is_owner INTEGER);CREATE TABLE sb_admin(id INTEGER,username TEXT);CREATE TABLE sb_radar_notification_pause_v1(id INTEGER,paused INTEGER,reason TEXT);INSERT INTO sb_radar_notification_pause_v1 VALUES(1,0,'')");
 radar.prepare("INSERT INTO sb_radar_fcm_registry VALUES(?,?)").run(dev,token);
 radar.prepare("INSERT INTO ghost_equal_mobile_devices VALUES(?,'2.3.70',0)").run(dev);
 radar.prepare("INSERT INTO sb_licenses VALUES(?,'ACTIVE',?)").run(dev,iso(when+10000000));
 radar.prepare("INSERT INTO sb_owner_authorized_devices VALUES(?)").run(dev);
 const env={ORION_NOTIFY_PROD_DB:d1(ledger),DB:d1(radar),ORION_FCM_ENABLED:'1',ORION_FCM_ENV:'production',ORION_FCM_MIN_VERSION:'2.3.70',ORION_FCM_UNCAPPED_AFTER_UTC:iso(when-600000)};
 const enable=ms=>ledger.prepare("UPDATE orion_notification_config_v1 SET enabled=1,activated_at=?").run(iso(ms));
 const opt=ms=>ledger.prepare("INSERT INTO orion_notification_prefs_v1 VALUES(?,1,?,?)").run(dev,iso(ms),iso(ms));
 const add=(id,created=when-30000,phase='PREMATCH',status='PENDING')=>{
  ledger.prepare("INSERT INTO orion_predictions_v1 VALUES(?,'ORION_AI','A – B',?,?,?)").run(id,phase,iso(created),iso(phase==='LIVE'?when-1000000:when+1000000));
  ledger.prepare("INSERT INTO orion_projection_v1 VALUES(?,?)").run(id,status);
 };
 return {ledger,radar,env,enable,opt,add};
}
test('device preference default off, protected and idempotent',async()=>{
 const x=setup();
 const host=makeOrionPreferenceHandler({mobileWho:async()=>({device_id:dev}),hasPrivateAnalytics:async()=>true});
 const ownerless=makeOrionPreferenceHandler({mobileWho:async()=>({device_id:dev}),hasPrivateAnalytics:async()=>false});
 const url='https://test.invalid/api/orion/notification-preference';
 const headers={'Authorization':'Bearer '+'b'.repeat(64),'Content-Type':'application/json'};
 const send=(data)=>host(new Request(url,{method:'POST',headers,body:JSON.stringify(data)}),{ORION_DB:d1(x.ledger)});
 assert.equal((await host(new Request(url),{ORION_DB:d1(x.ledger)})).status,401);
 assert.equal((await ownerless(new Request(url,{headers}),{ORION_DB:d1(x.ledger)})).status,403);
 assert.equal((await send({enabled:true,device_id:'spoof'})).status,400);
 assert.equal((await send({enabled:'true'})).status,400);
 assert.equal((await send({enabled:true,ignore:'x'.repeat(140)})).status,400);
 const pre=await host(new Request(url,{headers}),{ORION_DB:d1(x.ledger)});
 assert.equal(pre.headers.get('Cache-Control'),'private, no-store');
 assert.equal((await pre.json()).enabled,false);
 const on=await (await send({enabled:true})).json();
 assert.equal(on.enabled,true);
 assert.equal((await (await send({enabled:true})).json()).enabled_at,on.enabled_at);
 assert.deepEqual(await (await send({enabled:false})).json(),{source:'ORION_AI',enabled:false,enabled_at:null,quiet_hours:'22:00–05:00 Europe/Bucharest'});
});
test('quiet hours honor Bucharest winter and summer boundaries; no quiet replay',()=>{
 assert.equal(quietHours(Date.parse('2026-12-03T20:00:00Z')),true);
 assert.equal(quietHours(Date.parse('2026-12-03T03:00:00Z')),false);
 assert.equal(quietHours(Date.parse('2026-06-03T19:00:00Z')),true);
 assert.equal(quietHours(Date.parse('2026-06-03T02:00:00Z')),false);
 const a=Date.parse('2026-12-03T03:01:00Z');
 assert.equal(makePayload({id:1,source:'ORION_AI',status:'PENDING',fixture:'A – B',phase:'PREMATCH',registered_utc:iso(a-120000),kickoff_utc:iso(a+1000000)},a),null);
});
test('dispatcher is default off; stage and global pause are fail-closed',async()=>{
 const x=setup();const no=()=>assert.fail('never send');
 x.add(1);x.opt(when-90000);
 assert.equal((await dispatchOrion(x.env,no,()=>when)).state,'disabled');
 x.enable(when-60000);
 assert.equal((await dispatchOrion({...x.env,ORION_FCM_ENV:'staging'},no,()=>when)).state,'disabled');
 x.radar.exec("UPDATE sb_radar_notification_pause_v1 SET paused=1,reason='FCM_COREA_ONLY'");
 assert.equal((await dispatchOrion(x.env,no,()=>when)).state,'paused');
 x.radar.exec("UPDATE sb_radar_notification_pause_v1 SET reason='GLOBAL_PAUSE'");
 assert.equal((await dispatchOrion({...x.env,ORION_FCM_ALLOW_DURING_COREA_ONLY:'1'},no,()=>when)).state,'paused');
});
test('proof, owner device, version and opt-in each enforced',async()=>{
 const x=setup();x.enable(when-80000);x.opt(when-60000);
 x.add(1,when-90000);x.add(2,when-70000);x.add(3,when-30000,'LIVE','WIN');x.add(4,when-30000,'LIVE');
 const seen=[];const tx=async msg=>{seen.push(msg);return true;};
 x.radar.exec("UPDATE ghost_equal_mobile_devices SET app_version='2.3.69'");
 assert.equal((await dispatchOrion(x.env,tx,()=>when)).accepted,0);
 x.radar.exec("UPDATE ghost_equal_mobile_devices SET app_version='2.3.70';DELETE FROM sb_owner_authorized_devices");
 assert.equal((await dispatchOrion(x.env,tx,()=>when)).accepted,0);
 x.radar.prepare('INSERT INTO sb_owner_authorized_devices VALUES(?)').run(dev);
 assert.equal((await dispatchOrion(x.env,tx,()=>when)).accepted,1);
 assert.equal(seen.length,1);const p=seen[0];
 assert.equal(p.token,token);assert.equal(p.android.priority,'NORMAL');
 assert.ok(Number(p.android.ttl.slice(0,-1))<=600);
 assert.deepEqual(p.data,{stage:'ORION_NEW_SIM_TICKET',source:'ORION_AI',simulation_only:'true',paper_only:'true',ticket_id:'ORION_4',fixture:'A – B',created_at:iso(when-30000)});
 assert.equal((await dispatchOrion(x.env,tx,()=>when)).accepted,0);
 assert.equal(seen.length,1);
});
test('no retry on unknown outcome, all distinct eligible tickets are attempted',async()=>{
 const x=setup();x.enable(when-90000);x.opt(when-89000);
 x.add(1,when-40000);x.add(2,when-39000);x.add(3,when-38000);
 let calls=0;const bad=async()=>{calls++;throw Error('network unknown');};
 assert.equal((await dispatchOrion(x.env,bad,()=>when)).not_confirmed,3);
 assert.equal((await dispatchOrion(x.env,bad,()=>when)).not_confirmed,0);
 assert.equal(calls,3);
 assert.deepEqual(x.ledger.prepare('SELECT ticket_id,status FROM orion_notification_claims_v1 ORDER BY ticket_id').all().map(x=>[x.ticket_id,x.status]),[['ORION_1','NOT_CONFIRMED'],['ORION_2','NOT_CONFIRMED'],['ORION_3','NOT_CONFIRMED']]);
});
test('build gate is numeric and fails closed on unknown versions',()=>{
 assert.equal(acceptsClient('2.3.70','2.3.70'),true);
 assert.equal(acceptsClient('2.3.100','2.3.70'),true);
 assert.equal(acceptsClient('2.3.7','2.3.70'),false);
 assert.equal(acceptsClient('2.3.70-test','2.3.70'),false);
});

test('FCM adapter reuses OAuth per tick and accepts a data-only normal alert only',async()=>{
 const {makeOrionFcmTransport}=await import('./orion-fcm-transport.mjs');
 let mint=0,calls=0;
 const f=makeOrionFcmTransport({},{
   parseServiceAccount:()=>({project_id:'example-proj'}),
   getAccessToken:async()=>{mint++;return 'synthetic-bearer';},
   send:async (url,options)=>{
     calls++;assert.equal(url,'https://fcm.googleapis.com/v1/projects/example-proj/messages:send');
     assert.equal(options.redirect,'manual');
     const {message}=JSON.parse(options.body);assert.equal(message.android.priority,'NORMAL');
     assert.equal(message.notification,undefined);return new Response(null,{status:200});
   }
 });
 const msg={token:'dummy-not-real',android:{priority:'NORMAL'},data:{stage:'ORION_NEW_SIM_TICKET',source:'ORION_AI',simulation_only:'true',paper_only:'true'}};
 assert.equal((await f({...msg,notification:{title:'bad'}})).code,'FCM_LOCAL_GUARD');
 assert.equal((await f(msg)).accepted,true);assert.equal((await f(msg)).accepted,true);
 assert.equal(mint,1);assert.equal(calls,2);
});

test('only allowlisted FCM and OAuth codes escape; errors carry no provider content',async()=>{
 const {classifyOrionFcmResponse,classifyOrionOauthError}=await import('./orion-fcm-diagnostics.mjs');
 const tokenSentinel='VERY_SENSITIVE_TEST_RAW';
 const f=(status,details)=>Response.json({error:{message:tokenSentinel,details}},{status});
 let got=await classifyOrionFcmResponse(f(404,[{'@type':'type.googleapis.com/google.firebase.fcm.v1.FcmError',errorCode:'UNREGISTERED',extra:tokenSentinel}]));
 assert.deepEqual(got,{accepted:false,code:'FCM_UNREGISTERED',http_status:404});
 got=await classifyOrionFcmResponse(f(403,[{'@type':'type.googleapis.com/google.firebase.fcm.v1.FcmError',errorCode:'SENDER_ID_MISMATCH'}]));
 assert.equal(got.code,'FCM_SENDER_ID_MISMATCH');
 got=await classifyOrionFcmResponse(f(400,[{'@type':'type.googleapis.com/google.rpc.BadRequest',fieldViolations:[{field:tokenSentinel}]}]));
 assert.deepEqual(got,{accepted:false,code:'FCM_HTTP',http_status:400});
 got=await classifyOrionFcmResponse(f(400,[{'@type':'type.googleapis.com/google.rpc.BadRequest',fieldViolations:[{field:'message.android.ttl',description:tokenSentinel}]}]));
 assert.equal(got.code,'FCM_PAYLOAD_REJECTED');
 got=await classifyOrionFcmResponse(f(400,[{'@type':'type.googleapis.com/google.rpc.BadRequest',fieldViolations:[{field:'message.token'}]}]));
 assert.equal(got.code,'FCM_TOKEN_REJECTED');
 got=await classifyOrionFcmResponse(f(400,[{'@type':'type.googleapis.com/google.firebase.fcm.v1.FcmError',errorCode:'INVALID_ARGUMENT'}]));
 assert.equal(got.code,'FCM_INVALID_ARGUMENT');
 got=await classifyOrionFcmResponse(Response.json({error:{message:tokenSentinel.repeat(2000)}},{status:500}));
 assert.deepEqual(got,{accepted:false,code:'FCM_HTTP',http_status:500});
 assert.deepEqual(classifyOrionOauthError(Error('oauth_http_403')),{accepted:false,code:'OAUTH_HTTP',http_status:403});
 assert.equal(classifyOrionOauthError(Error(tokenSentinel)).code,'OAUTH_FAILED');
 assert.ok(!JSON.stringify(got).includes(tokenSentinel));
});
test('dispatcher records exact transport failure once; old and rejected claims stay deduplicated',async()=>{
 const x=setup();x.enable(when-90000);x.opt(when-89000);
 x.add(6,when-40000);x.add(7,when-39000);
 x.ledger.prepare("INSERT INTO orion_notification_claims_v1 VALUES(?,'ORION_7',?,'NOT_CONFIRMED',?)").run(dev,iso(when-1000),iso(when-500));
 let calls=0;
 const veryBad=async()=>{
  calls++;return {accepted:false,code:'FCM_UNREGISTERED',http_status:404,extra:'MUST_NOT_PERSIST'};
 };
 assert.equal((await dispatchOrion(x.env,veryBad,()=>when)).not_confirmed,1);
 assert.equal((await dispatchOrion(x.env,veryBad,()=>when)).not_confirmed,0);
 assert.equal(calls,1);
 assert.deepEqual(x.ledger.prepare('SELECT ticket_id,code,http_status FROM orion_notification_outcomes_v1').all().map(row=>[row.ticket_id,row.code,row.http_status]),[['ORION_6','FCM_UNREGISTERED',404]]);
 assert.equal(x.ledger.prepare("SELECT status FROM orion_notification_claims_v1 WHERE ticket_id='ORION_6'").get().status,'NOT_CONFIRMED');
});
test('the exact policy veto is retained without reaching FCM',async()=>{
 const x=setup();x.enable(when-90000);x.opt(when-89000);x.add(8,when-40000);
 const env={...x.env,DB:{prepare(sql){
  if(!sql.includes('SELECT paused,reason'))return x.env.DB.prepare(sql);
  return x.env.DB.prepare(sql);
 }}};
 let n=0;
 const base=env.DB;
 env.DB={prepare(sql){
  if(sql.includes('SELECT paused,reason'))return {bind(){return {first:async()=>++n>=3?{paused:1,reason:'GLOBAL_PAUSE'}:{paused:0,reason:''}};}};
  return base.prepare(sql);
 }};
 const result=await dispatchOrion(env,()=>assert.fail('provider forbidden'),()=>when);
 assert.equal(result.not_confirmed,1);
 assert.equal(x.ledger.prepare('SELECT code FROM orion_notification_outcomes_v1').get().code,'POLICY_CHANGED');
});

test('ORION works on old Cloudflare redirect semantics and never follows upstream redirects',async()=>{
 const {makeOrionFcmTransport}=await import('./orion-fcm-transport.mjs');
 let calls=0;
 const f=makeOrionFcmTransport({},{
  parseServiceAccount:()=>({project_id:'example-proj'}),getAccessToken:async()=> 'synthetic-bearer',
  send:async (url,options)=>{
   calls++;assert.equal(new URL(url).hostname,'fcm.googleapis.com');
   if(options.redirect==='error')throw TypeError('redirect mode unsupported on old Worker compatibility date');
   assert.equal(options.redirect,'manual');
   return new Response(null,{status:307,headers:{location:'https://example.invalid/never-follow'}});
  }
 });
 const msg={token:'dummy-not-real',android:{priority:'NORMAL'},data:{stage:'ORION_NEW_SIM_TICKET',source:'ORION_AI',simulation_only:'true',paper_only:'true'}};
 assert.deepEqual(await f(msg),{accepted:false,code:'FCM_HTTP',http_status:307});
 assert.equal(calls,1);
});
