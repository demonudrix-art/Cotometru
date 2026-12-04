import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {dispatchOrion} from './orion-notifications.mjs';
const DAY='2026-12-04T12:00:00.000Z', now=Date.parse(DAY), iso=t=>new Date(t).toISOString();
const device='fake-eligible-device-00000000000001';
function d1(db){return {prepare(sql){return {bind(...args){const stmt=db.prepare(sql);return {first:async()=>stmt.get(...args),all:async()=>({results:stmt.all(...args)}),run:async()=>({meta:{changes:stmt.run(...args).changes}})}}}}}}
function setup(t=now){
 const l=new DatabaseSync(':memory:'),d=new DatabaseSync(':memory:');
 l.exec(`CREATE TABLE orion_notification_config_v1(id INTEGER PRIMARY KEY,enabled,activated_at);
 CREATE TABLE orion_notification_prefs_v1(device_id TEXT PRIMARY KEY,enabled,enabled_at,updated_at);
 CREATE TABLE orion_predictions_v1(id INTEGER PRIMARY KEY,source,fixture,phase,registered_utc TEXT,kickoff_utc);
 CREATE INDEX reg_idx ON orion_predictions_v1(registered_utc);
 CREATE TABLE orion_projection_v1(prediction_id INTEGER PRIMARY KEY,status);
 CREATE TABLE orion_notification_claims_v1(device_id,ticket_id,claimed_at,status,finalized_at,PRIMARY KEY(device_id,ticket_id));
 CREATE TABLE orion_notification_outcomes_v1(device_id,ticket_id,observed_at,code,http_status,PRIMARY KEY(device_id,ticket_id));`);
 d.exec(`CREATE TABLE sb_radar_notification_pause_v1(id INTEGER PRIMARY KEY,paused,reason);
 INSERT INTO sb_radar_notification_pause_v1 VALUES(1,0,'');
 CREATE TABLE sb_radar_fcm_registry(device_id,fcm_token);CREATE TABLE ghost_equal_mobile_devices(device_id,app_version,blocked);
 CREATE TABLE sb_licenses(device_id,status,expires_utc);CREATE TABLE sb_owner_authorized_devices(device_id);
 CREATE TABLE sb_device_profiles(device_id,username,is_owner);CREATE TABLE sb_admin(id,username);`);
 l.prepare('INSERT INTO orion_notification_config_v1 VALUES(1,1,?)').run(iso(t-3600000));
 l.prepare('INSERT INTO orion_notification_prefs_v1 VALUES(?,1,?,?)').run(device,iso(t-3600000),iso(t-3600000));
 d.prepare('INSERT INTO sb_radar_fcm_registry VALUES(?,?)').run(device,'fake-fcm-only-test-123456789');
 d.prepare("INSERT INTO ghost_equal_mobile_devices VALUES(?,'2.3.77',0)").run(device);
 d.prepare("INSERT INTO sb_licenses VALUES(?,'ACTIVE',?)").run(device,iso(t+3600000));
 d.prepare("INSERT INTO sb_owner_authorized_devices VALUES(?)").run(device);
 const env={ORION_NOTIFY_PROD_DB:d1(l),DB:d1(d),ORION_FCM_ENV:'production',ORION_FCM_ENABLED:'1',ORION_FCM_MIN_VERSION:'2.3.70',ORION_FCM_UNCAPPED_AFTER_UTC:iso(t-600000)};
 function ticket(id,age=2000,phase='LIVE',kick=t+300000,status='PENDING'){l.prepare("INSERT INTO orion_predictions_v1 VALUES(?,'ORION_AI','Home - Away',?,?,?)").run(id,phase,iso(t-age),iso(kick));l.prepare('INSERT INTO orion_projection_v1 VALUES(?,?)').run(id,status)}
 function claim(id,status){l.prepare('INSERT INTO orion_notification_claims_v1 VALUES(?,?,?,?,NULL)').run(device,'ORION_'+id,iso(t-1000),status)}
 return {l,d,env,ticket,claim,clock:()=>t}
}
const run=(s,f)=>dispatchOrion(s.env,f,s.clock);
test('old failed claims do not suppress distinct new tickets, oldest first, atomic dedup on second dispatch',async()=>{
 const s=setup();for(let i=100;i<104;i++)s.claim(i,'NOT_CONFIRMED');
 for(let i=1;i<=12;i++)s.ticket(i,599000-i*100);
 const got=[];const cb=async m=>{got.push(m.data.ticket_id);return true};
 assert.deepEqual(await run(s,cb),{state:'checked',accepted:12,not_confirmed:0});
 assert.deepEqual(got,Array.from({length:12},(_,i)=>'ORION_'+(i+1)));
 assert.equal((await run(s,cb)).accepted,0);
});
test('second bounded batch drains the backlog, already claimed rows cannot crowd it out',async()=>{
 const s=setup();for(let i=1;i<=21;i++)s.ticket(i,500000-i*100);
 for(let i=20;i<=21;i++)s.claim(i,'ACCEPTED');
 assert.equal((await run(s,async()=>true)).accepted,16);
 assert.equal((await run(s,async()=>true)).accepted,3);
 assert.equal((await run(s,async()=>true)).accepted,0);
});
test('do not replay pre-cutover, expired, settled, future, or started pre-match; allow current eligible',async()=>{
 const s=setup();s.env.ORION_FCM_UNCAPPED_AFTER_UTC=iso(now-100000);
 s.ticket(1,100000);s.ticket(2,600001);s.ticket(3,2000,'LIVE',now,'WIN');s.ticket(4,-1000);s.ticket(5,2000,'PREMATCH',now-1);s.ticket(6,2000);const sent=[];
 assert.equal((await run(s,async m=>{sent.push(m.data.ticket_id);return true})).accepted,1);assert.deepEqual(sent,['ORION_6']);
});
test('quiet hours and absent cutover fail closed',async()=>{
 const s=setup(Date.parse('2026-12-04T21:00:00.000Z'));s.ticket(1);
 assert.equal((await run(s,async()=>assert.fail())).state,'quiet');
 const d=setup();d.ticket(1);delete d.env.ORION_FCM_UNCAPPED_AFTER_UTC;
 assert.equal((await run(d,async()=>assert.fail())).state,'disabled');
});
test('duplicate invocations claim once and never retry an uncertain transport outcome',async()=>{
 const s=setup();s.ticket(1);let calls=0;
 const send=async()=>{calls++;return false};
 const results=await Promise.all([run(s,send),run(s,send)]);
 assert.equal(calls,1); assert.equal(results.reduce((n,r)=>n+r.not_confirmed,0),1);
 assert.equal((await run(s,send)).state,'idle');assert.equal(calls,1);
});
