import assert from "node:assert/strict";
import {DatabaseSync} from "node:sqlite";
import {readFileSync} from "node:fs";
import worker,{run,retain} from "./worker.mjs";
import {fixture,identityConflict,opening,normalize,analyze} from "./core.mjs";
const db=new DatabaseSync(":memory:");
for(const f of ["schema.sql","002-queue.sql","003-candidates.sql","004-current.sql","005-retention.sql","006-notifications.sql","007-paper.sql","008-top-movers.sql"])db.exec(readFileSync(new URL(f,import.meta.url),"utf8"));
const D1={
 prepare(sql){return {bind(...params){return {sql,params,async first(){return db.prepare(sql).get(...params)??null},async all(){return {results:db.prepare(sql).all(...params)}},async run(){return {meta:{changes:Number(db.prepare(sql).run(...params).changes)}}}}}}},
 async batch(stmts){db.exec("BEGIN");try{const results=[];for(const s of stmts)results.push(await s.run());db.exec("COMMIT");return results}catch(e){db.exec("ROLLBACK");throw e}}
};
const now=1797008857, kickoff=1797021000;
const m={match_id:"df7eMtfL",home_team_id:"home1",away_team_id:"away1",home_team_en:"Mushuc Runa",away_team_en:"Dep. Cuenca",start_ts:kickoff,status_type:"SCHEDULED",is_live:false,bk:{"417":{h:4.06,d:3.66,a:1.82,t:1797006564},"141":{h:3.7,d:3.53,a:1.76,t:1797006564}}};
const makePoints=a=>a.map(([ct_ts,odd_home,odd_draw,odd_away])=>({ct_ts,odd_home,odd_draw,odd_away}));
const points=makePoints([[1796629384,2.06,3.32,3.52],[1796949414,5.01,3.95,1.62],[1796981964,3.49,3.64,1.98],[1797006564,4.06,3.66,1.82],[kickoff+1,8,7,1.1]]);
const points2=makePoints([[1796629387,1.9,3.08,3.22],[1796948518,4.85,3.73,1.5],[1796981818,3.55,3.56,1.89],[1797006564,3.7,3.53,1.76]]);
const books=[{id:417,name:"1xBet",x12:{opening:{"1":2.06,"X":3.32,"2":3.52},opening_ts:1796629384}},{id:141,name:"Betclic",x12:{opening:{"1":1.9,"X":3.08,"2":3.22},opening_ts:1796629387}}];
const env={EXTERNAL_DB:D1,SOURCE_APPROVED:"1",RESEARCH_TOKEN:"test-only"};
let calls=0;
const fake=async url=>{
 calls++;
 let d;
 if(url.includes("/top-deviations?"))d={bookmaker:{id:url.includes("417")?417:931},computed_at_ts:now-120,high_deviation:[m],crossed_home_away:[m]};
 else if(url.includes("/matches?"))d={matches:[m],page:1,total:1,total_pages:1};
 else if(url.endsWith("/odds-summary"))d={match_id:m.match_id,bookmakers:books};
 else if(url.includes("/odds?")){const id=Number(new URL(url).searchParams.get("b"));d={match_id:m.match_id,bookmaker:id,all_points:true,points:id===417?points:points2}}
 else throw Error("Unexpected URL "+url);
 return Response.json(d);
};
const r=await run(env,{now,fetcher:fake});
assert.equal(r.status,"OK",JSON.stringify(r));
assert.equal(r.histories,2);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_events").get().n,1);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_quotes").get().n,8);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_current").get().n,2);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_detections").get().n,2);
assert.equal(db.prepare("SELECT operator_id FROM external_detections ORDER BY first_hit LIMIT 1").get().operator_id,141);
assert.equal(db.prepare("SELECT fingerprint FROM external_detections WHERE operator_id=417").get().fingerprint,"ECHO_PROVISIONAL");
assert.equal(db.prepare("SELECT first_shared FROM external_operator_dna WHERE operator_id=141").get().first_shared,1);
const result=await worker.fetch(new Request("https://example.com/research/events",{headers:{Authorization:"Bearer test-only"}}),env);
assert.equal(result.status,200);
assert.equal((await worker.fetch(new Request("https://example.com/research/events"),env)).status,401);
const before=calls;
assert.equal((await run({...env,SOURCE_APPROVED:"0"},{now:now+301,fetcher:fake})).status,"BLOCKED");
assert.equal(calls,before);
assert.equal(identityConflict({home_id:"away1",away_id:"home1",kickoff},fixture(m)),true);
const swap=[{t:now-100,v:[7.17,4.55,1.39]},{t:now-50,v:[1.2,6.6,9.35]}];
assert.equal(analyze({t:now-100,v:swap[0].v},swap,kickoff,now).state,"IDENTITY_REVIEW");
assert.equal(analyze({t:now-101,v:swap[0].v},swap,kickoff,now).state,"OPENING_MISMATCH");
assert.throws(()=>normalize({match_id:m.match_id,bookmaker:931,all_points:true,points},m.match_id,417,kickoff,now));
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_quotes WHERE captured_at>=?").get(kickoff).n,0);
console.log("PASS: isolated D1 pipeline, independent operator histories, opening lock, ECHO, earliest observed operator, source approval, authentication, fixture quarantine, no in-play points");

assert.equal(db.prepare("SELECT COUNT(*) n FROM external_catalog_observations").get().n,2);
const t=now+40*86400;
for(const id of ["oldNormal","oldExtreme","oldReview"]){
 db.prepare("INSERT INTO external_events(match_id,home_id,away_id,home,away,kickoff,first_seen,last_seen,status,quarantine) VALUES(?,?,?,?,?,?,?,?,?,?)").run(id,"a","b","A","B",now-31*86400,now-32*86400,now-31*86400,"FINISHED",id==="oldReview"?"FIXTURE_IDENTITY_CHANGED":null);
 db.prepare("INSERT INTO external_quotes VALUES(?,?,?,?,?,?,?)").run(id,417,now-32*86400,2,3,4,now-32*86400);
 db.prepare("INSERT INTO external_catalog_observations VALUES(?,?,?,?,?,?,?)").run(id,417,now-32*86400,2,3,4,now-32*86400);
}
db.prepare("INSERT INTO external_detections VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)").run("oldExtreme",417,now-32*86400,now-32*86400,"HOME",1.3,4,8,"VECTOR",1.3,1.3,now-32*86400,"VERIFIED_HISTORY");
const cleanup=await retain(D1,now+3601);
assert.equal(cleanup.catalogDeleted,1);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_events WHERE match_id='oldNormal'").get().n,0);
for(const id of ["oldExtreme","oldReview","df7eMtfL"]) assert.equal(db.prepare("SELECT COUNT(*) n FROM external_events WHERE match_id=?").get(id).n,1);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_quotes WHERE match_id='oldExtreme'").get().n,1);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_quotes WHERE match_id='oldReview'").get().n,1);
console.log("PASS: seven-day raw retention, 30-day catalog retention, protected evidence, active fixture observations");

assert.equal(db.prepare("SELECT COUNT(*) n FROM external_paper_receipts").get().n,0);
const p=await worker.fetch(new Request("https://example.com/mobile/v1/overview"),env);
assert.equal(p.status,200);const payload=await p.json();assert.equal(payload.paper.length,0);assert.equal(payload.performance.pending,0);
const freshNow=now+10;
const freshMatch={...m,match_id:"freshPaper",home_team_id:"freshHome",away_team_id:"freshAway",start_ts:freshNow+2400};
const freshBook={id:417,name:"1xBet",x12:{opening:{"1":2.06,"X":3.32,"2":3.52},opening_ts:freshNow-300}};
const freshPoints=makePoints([[freshNow-300,2.06,3.32,3.52],[freshNow-70,5.01,3.95,1.62],[freshNow-40,4.90,4.02,1.64]]);
const fakeFresh=async url=>{
 let x;
 if(url.includes("/top-deviations?"))x={bookmaker:{id:url.includes("417")?417:931},computed_at_ts:freshNow-5,high_deviation:[freshMatch],crossed_home_away:[]};
 else if(url.includes("/matches?"))x={matches:[freshMatch],page:1,total:1,total_pages:1};
 else if(url.includes("/freshPaper/odds-summary"))x={match_id:"freshPaper",bookmakers:[freshBook]};
 else if(url.includes("/freshPaper/odds?"))x={match_id:"freshPaper",bookmaker:417,all_points:true,points:freshPoints};
 else return fake(url);
 return Response.json(x);
};
const fr=await run(env,{now:freshNow,fetcher:fakeFresh});
assert.equal(fr.status,"OK",JSON.stringify(fr));
const paper=db.prepare("SELECT * FROM external_paper_receipts WHERE match_id='freshPaper'").get();
assert.equal(paper.stake_lei,50);assert.equal(paper.odds,1.64);assert.equal(paper.side,"AWAY");assert.equal(paper.quote_at,freshNow-40);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_paper_receipts").get().n,1);
console.log("PASS: virtual research ledger, 50 lei fixed; no retrospective simulation");

const rc68=await (await worker.fetch(new Request("https://example.com/mobile/v1/overview"),env)).json();
assert.ok(Number.isInteger(rc68.counts.active_extreme_matches));
assert.ok(Number.isInteger(rc68.counts.active_confirmations));
assert.ok(rc68.counts.active_confirmations>=rc68.counts.active_extreme_matches);
console.log("PASS: distinct matches and separate confirmation counts");

const {topMoverSnapshot}=await import("./worker.mjs");
const tm=topMoverSnapshot({high_deviation:[{...m,odds_1:4.06,odds_x:3.66,odds_2:1.82,deviation:{home:97.09,draw:10.24,away:-48.30}},{...m,match_id:"finished1",status_type:"FINISHED",latest_score:"1:1",odds_1:1.7,odds_x:3.4,odds_2:4.2,deviation:{home:-41.38,draw:-2.86,away:110}},{...m,match_id:"invalid"}]});
assert.equal(tm.rows.length,2);assert.equal(tm.invalid_count,1);assert.equal(tm.rows[1].score,"1:1");
db.prepare("INSERT OR REPLACE INTO external_top_movers_snapshots VALUES(?,?,?,?,?,?,?)").run(417,"1xBet",now,now,tm.source_count,tm.invalid_count,JSON.stringify(tm.rows));
const list=await (await worker.fetch(new Request("https://example.com/mobile/v1/top-movers"),env)).json();
assert.equal(list.alert_eligible,false);assert.equal(list.category,"high_deviation");assert.equal(list.lists.find(x=>x.operator_id===417).rows.length,2);
assert.equal(db.prepare("SELECT COUNT(*) n FROM external_detections WHERE match_id='finished1'").get().n,0);
console.log("PASS: complete provider list including finished fixtures, invalid rows, no alert eligibility");
