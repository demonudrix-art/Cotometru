import { test } from 'node:test';
import assert from 'node:assert/strict';
import { explainTicket,projectScore } from './route.mjs';
const date = n => new Date(Date.parse('2026-01-03T13:00:00Z')+n*60000).toISOString();
const ticket={event_id:17,choice:'X',odds_bp:20200,phase:'LIVE',model_version:'live-persistence-v0.1.0',kickoff_utc:date(0),cutoff_utc:date(46),registered_utc:date(47),rationale:'Arhivă fără context'};
const frame=(n,px)=>({event_id:17,kickoff_utc:date(0),captured_utc:date(n),period:'R2',minute:n,home_score:0,away_score:0,px});
const rationale = (a,b) => JSON.stringify({captures:[a,b],baseline_1X2:[.32,.437,.243],model_1X2:[.31,.472,.218]});
test('LIVE explanation uses original archived snapshots, not subsequently observed data',()=>{
 assert.match(explainTicket({...ticket,evidence_json:rationale(frame(45,2.4),frame(46,2.02))}),/2,40 la 2,02.*0–0.*46.*47,2.*43,7/);
 assert.equal(explainTicket({...ticket,evidence_json:rationale(frame(45,2.4),frame(48,2.02))}),ticket.rationale);
 assert.equal(explainTicket({...ticket,evidence_json:rationale(frame(45,2.4),{...frame(46,2.02),event_id:18})}),ticket.rationale);
});
test('scheduled, live, stale, final and mismatched kickoff are distinct',()=>{
 assert.equal(projectScore(ticket,null,null,Date.parse(date(-10))).status,'SCHEDULED');
 assert.equal(projectScore(ticket,null,null,Date.parse(date(46))).status,'UNKNOWN');
 assert.deepEqual(projectScore(ticket,frame(46,2.02),null,Date.parse(date(47))),{status:'LIVE',minute:46,home_score:0,away_score:0,updated_at:date(46),period:'R2'});
 assert.equal(projectScore(ticket,frame(46,2.02),null,Date.parse(date(50))).home_score,null);
 assert.equal(projectScore(ticket,{...frame(46,2.02),kickoff_utc:date(1)},null,Date.parse(date(47))).status,'UNKNOWN');
 const final={event_status:'FINISHED',period_status:'FIN',verified:1,home_score:2,away_score:1,winner_1x2:'1',checked_utc:date(97),kickoff_utc:date(0)};
 assert.equal(projectScore(ticket,null,final,Date.parse(date(98))).status,'FINISHED');
 assert.equal(projectScore(ticket,null,{...final,verified:0},Date.parse(date(98))).status,'UNKNOWN');
 assert.equal(projectScore(ticket,null,{...final,winner_1x2:'2'},Date.parse(date(98))).status,'UNKNOWN');
});
