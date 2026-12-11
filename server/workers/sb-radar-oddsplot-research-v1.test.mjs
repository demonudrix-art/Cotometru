import assert from "node:assert/strict";
import {parseTop,normalizeHistory,describeHistory,verifyCanonicalLink,fetchTop} from "./sb-radar-oddsplot-research-v1.mjs";
const now=1797008857, kickoff=1797021000;
const fixture={match_id:"df7eMtfL",start_ts:kickoff,status_type:"SCHEDULED",is_live:false,home_team_en:"Mushuc Runa",away_team_en:"Dep. Cuenca"};
const top={bookmaker:{id:417},computed_at_ts:1797007825,high_deviation:[fixture],crossed_home_away:[fixture,{...fixture,match_id:"live",is_live:true}]};
const candidates=parseTop(top,417,now);
assert.equal(candidates.length,1);
assert.deepEqual(candidates[0].groups,["high_deviation","crossed_home_away"]);
assert.throws(()=>parseTop(top,931,now),/BOOKMAKER_MISMATCH/);
assert.throws(()=>parseTop(top,417,now+3601),/STALE_LIST/);
const points=[
 [1796629384,2.06,3.32,3.52],[1796949414,5.01,3.95,1.62],
 [1796981964,3.49,3.64,1.98],[1797006564,4.06,3.66,1.82],
 [kickoff+1,8,7,1.1],[now-1,0,3,2]
].map(([ct_ts,odd_home,odd_draw,odd_away])=>({ct_ts,odd_home,odd_draw,odd_away}));
const payload={match_id:"df7eMtfL",bookmaker:417,all_points:true,points};
const rows=normalizeHistory(payload,fixture.match_id,417,kickoff,now);
assert.equal(rows.length,4);
assert.equal(describeHistory(rows,kickoff,now).state,"ECHO_PROVISIONAL");
assert.equal(describeHistory(rows,kickoff,now).side,2);
assert.throws(()=>normalizeHistory(payload,"wrong",417,kickoff,now),/HISTORY_IDENTITY_MISMATCH/);
assert.throws(()=>normalizeHistory({...payload,all_points:false},fixture.match_id,417,kickoff,now),/INCOMPLETE_HISTORY/);
assert.equal(describeHistory([rows[0],rows[1],{t:kickoff-300,v:[5.5,4,1.3]}],kickoff,kickoff).state,"VECTOR");
assert.equal(describeHistory([rows[0],rows[1]],kickoff,now).state,"EXTREME_UNCLASSIFIED");
const event={event_id:16159109,sport_id:5,kickoff_utc:new Date(kickoff*1000).toISOString()};
assert.equal(verifyCanonicalLink(candidates[0],event,{verified:true,external_id:"df7eMtfL",event_id:16159109}),true);
assert.equal(verifyCanonicalLink(candidates[0],event,{verified:false,external_id:"df7eMtfL",event_id:16159109}),false);
await assert.rejects(fetchTop(417),/SOURCE_APPROVAL_REQUIRED/);
console.log("PASS: provenance, stale lists, deduplication, historical classification, pre-kickoff filter, canonical mapping, approval gate");
