import {readFileSync} from "node:fs";
import {DatabaseSync} from "node:sqlite";
import assert from "node:assert/strict";
import {normalize,ingestStatements,responseFreshness,browserTransportHealth} from "./pilot.mjs";
const db=new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./schema.sql",import.meta.url),"utf8"));
const adapter={prepare(sql){const q=db.prepare(sql);return {bind(...args){return {run(){return q.run(...args)},first(){return q.get(...args)}}}}}};
const day=Date.UTC(2030,0,1),t=day+3600000,ko=day+72000000;
function raw(id,p1,px,p2,{promo=false,suspended=false,swap=false}={}){
 const h=swap?"A":"H",a=swap?"H":"A";
 return {id,sportId:"FOOT",startTime:ko,leagueId:"L",participants:[{id:h,name:h},{id:a,name:a}],
 markets:[{id:"M"+id,type:promo?"MR12":"MRES",typeId:promo?2850:1,handicap:0,suspended,
 selections:[{name:"1",id:"H"+id,teamId:h,columnIndex:0,price:p1},{name:"X",id:"X"+id,columnIndex:1,price:px},{name:"2",id:"A"+id,teamId:a,columnIndex:2,price:p2}]}]};
}
function ingest(e,time){
 const n=normalize(e,time,day);assert.ok(n);
 const {a}=ingestStatements(adapter,n,time,"OFFLINE_QA",time,0);
 db.exec("BEGIN");try{for(const q of a)q.run();db.exec("COMMIT")}catch(e){db.exec("ROLLBACK");throw e}return n.state;
}
const count=(table,id)=>db.prepare("SELECT COUNT(*) n FROM "+table+" WHERE event_id=?").get(id).n;
const tests=[];
function test(name,fn){fn();tests.push(name)}
test("HOME threshold exact, immutable opening and held outbox",()=>{
 ingest(raw("h",4,3.5,2),t);
 ingest(raw("h",2,3.5,4),t+1000);
 assert.equal(db.prepare("SELECT side FROM betano_detections WHERE event_id='h'").get().side,"HOME");
 assert.equal(db.prepare("SELECT p1 FROM betano_openings WHERE event_id='h'").get().p1,4);
 assert.equal(db.prepare("SELECT state FROM betano_outbox WHERE event_id='h'").get().state,"HELD_SHADOW");
 ingest(raw("h",1.9,3.5,4.2),t+2000);
 ingest(raw("h",1.9,3.5,4.2),t+3000);
 assert.equal(count("betano_detections","h"),1);assert.equal(count("betano_quotes","h"),3);
});
test("AWAY threshold exact",()=>{
 ingest(raw("a",2,3.5,4),t);ingest(raw("a",4,3.5,2),t+1000);
 assert.equal(db.prepare("SELECT side FROM betano_detections WHERE event_id='a'").get().side,"AWAY");
});
test("Just below threshold cannot trigger",()=>{
 ingest(raw("near",4,3.5,2),t);ingest(raw("near",2.01,3.5,4),t+1000);
 assert.equal(count("betano_detections","near"),0);
});
test("Promo and suspension excluded",()=>{
 assert.equal(ingest(raw("promo",4,3.5,2,{promo:true}),t),"NO_1X2");
 assert.equal(ingest(raw("susp",4,3.5,2,{suspended:true}),t),"SUSPENDED");
 assert.equal(count("betano_quotes","promo"),0);assert.equal(count("betano_quotes","susp"),0);
});
test("Identity change quarantined",()=>{
 ingest(raw("swap",4,3.5,2),t);ingest(raw("swap",2,3.5,4,{swap:true}),t+1000);
 assert.equal(db.prepare("SELECT quality FROM betano_fixture WHERE event_id='swap'").get().quality,"IDENTITY_REVIEW");
 assert.equal(count("betano_detections","swap"),0);assert.equal(count("betano_quotes","swap"),1);
});
test("No post kickoff ingestion",()=>{assert.equal(normalize(raw("late",4,3.5,2),ko,day),null)});
test("No delivery or settlement enabled",()=>{
 for(const key of ["alerts_enabled","settlement_enabled","collection_enabled"])assert.equal(db.prepare("SELECT value FROM betano_meta WHERE key=?").get(key).value,"0");
 assert.equal(db.prepare("SELECT COUNT(*) n FROM betano_outbox WHERE state<>'HELD_SHADOW'").get().n,0);
});
test("HTTP response freshness and unknown-age protection",()=>{
 const now=Date.UTC(2030,0,1,0,2,0);
 const h=(obj)=>new Headers(obj);
 assert.equal(responseFreshness(h({"Date":new Date(now-56000).toUTCString(),"Age":"56"}),now).age,56);
 assert.equal(responseFreshness(h({"Date":new Date(now-30000).toUTCString(),"Age":"14"}),now).age,30);
 assert.equal(responseFreshness(h({"Age":"14"}),now).date,now-14000);
 assert.throws(()=>responseFreshness(h({}),now),/SOURCE_FRESHNESS_UNVERIFIED/);
 assert.throws(()=>responseFreshness(h({"Age":"121"}),now),/CACHE_TOO_OLD/);
 assert.throws(()=>responseFreshness(h({"Age":"invalid"}),now),/CACHE_AGE_INVALID/);
 assert.throws(()=>responseFreshness(h({"Date":new Date(now+10000).toUTCString()}),now),/SOURCE_CLOCK_SKEW/);
});
test("Browser transport status is independent of historical REST failure",()=>{
 const now=Date.UTC(2030,0,1);
 const absent=browserTransportHealth(null,null,now);
 assert.equal(absent.collectorStatus,"NO_RECEIPTS");
 assert.equal(absent.upstreamAccess,"UNVERIFIED");
 assert.equal(absent.detectorEnabled,false);
 const last={accepted_ms:now-1000,source_date_ms:now-1000};
 assert.equal(browserTransportHealth(last,{receipts:1,days:1},now).collectorStatus,"SHADOW_RECEIVING");
 assert.equal(browserTransportHealth({...last,accepted_ms:now-121000},null,now).collectorStatus,"STALE_RECEIPT");
 assert.equal(browserTransportHealth({...last,source_date_ms:now-121000},null,now).collectorStatus,"STALE_SOURCE");
});
console.log(JSON.stringify({status:"PASS",testCount:tests.length,tests,db:":memory:",networkRequests:0},null,2));
db.close();
