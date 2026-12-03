import assert from 'node:assert/strict';import {test} from 'node:test';import {candidateLive,pick,rates} from './runner.mjs';import {DatabaseSync} from 'node:sqlite';import {readFileSync} from 'node:fs';
const at=Date.parse('2026-12-03T05:30:00Z'), anchor='2026-12-03T05:00:00.000Z';
const old={event_id:1,fixture:'A · B',period:'R1',minute:29,kickoff_utc:anchor,home_score:1,away_score:0,p1:2.55,px:3.2,p2:2.9,captured_utc:new Date(at-67000).toISOString()};
const cur={...old,p1:1.75,px:3.6,p2:4.7,minute:30,captured_utc:new Date(at-2000).toISOString()};
test('genuine same-score movement can enter the paper ledger',()=>{assert.equal(candidateLive(cur,[old],at)?.p.choice,'1');});
test('refuse stale, wrong period, changed score and inconsistent price',()=>{
 assert.equal(candidateLive({...cur,captured_utc:old.captured_utc},[old],at+90000),null);
 assert.equal(candidateLive({...cur,period:'R2'},[old],at),null);
 assert.equal(candidateLive({...cur,home_score:2},[old],at),null);
 assert.equal(candidateLive({...cur,p1:1.001,px:1.001,p2:1.001},[old],at),null);
 assert.equal(candidateLive({...cur,minute:79},[old],at),null);
 assert.equal(candidateLive({...cur,p1:old.p1,px:old.px,p2:old.p2},[old],at),null);
});
test('schema accepts timestamped LIVE and rejects stale LIVE and post-kickoff PREMATCH',()=>{
 const db=new DatabaseSync(':memory:');db.exec(readFileSync(new URL('./schema.sql',import.meta.url),'utf8'));
 const t=Date.now(),iso=ms=>new Date(ms).toISOString();
 const write=db.prepare("INSERT INTO orion_predictions_v1(event_id,fixture,model_version,kickoff_utc,cutoff_utc,phase,choice,odds_bp,evidence_json,rationale) VALUES(?,'A','v',?,?,?,'1',17000,'{}','probe')");
 assert.equal(write.run(1,iso(t-600000),iso(t-12000),'LIVE').changes,1);
 assert.throws(()=>write.run(2,iso(t-600000),iso(t-120000),'LIVE'),/CHECK constraint/);
 assert.throws(()=>write.run(3,iso(t-600000),iso(t-12000),'PREMATCH'),/CHECK constraint/);
});