import test from "node:test";
import assert from "node:assert/strict";
import {webcrypto} from "node:crypto";
import worker from "./news.mjs";

test("429 Retry-After persisted across four cron slots without dropping RSS or relaxing associations", async ()=>{
  const start=Date.parse("2026-12-03T05:30:00Z");
  const runs=new Map(), itemIDs=new Set(), calls={gdelt:0,rss:0};
  const items=[];
  const keep=[globalThis.fetch, Date.now, globalThis.crypto];
  const row={event_id:1234,fixture:"PSIM Yogyakarta·Persikad Depok",kickoff_utc:new Date(start+3600000).toISOString()};
  const rss='<rss><channel><item><title>PSIM Jogja Persikad rotation</title><link>https://example.com/verified-pair</link><pubDate>Thu, 03 Dec 2026 05:20:00 GMT</pubDate></item><item><title>Unrelated title</title><link>https://example.com/unknown</link><pubDate>Thu, 03 Dec 2026 05:20:00 GMT</pubDate></item></channel></rss>';
  const DB={
    prepare(sql){return {bind(...args){return {async run(){
      if(sql.startsWith("INSERT OR IGNORE INTO sb_news_runs_v1")){const [slot]=args;if(runs.has(slot))return {meta:{changes:0}};runs.set(slot,null);return {meta:{changes:1}};}
      if(sql.startsWith("UPDATE sb_news_runs_v1 SET status=?")){const [status, report, slot]=args;runs.set(slot,report);return {meta:{changes:1}};}
      if(sql.startsWith("INSERT OR IGNORE INTO sb_news_items_v1")){const [id]=args;if(itemIDs.has(id))return {meta:{changes:0}};itemIDs.add(id);items.push(args);return {meta:{changes:1}};}
      throw Error("Unexpected write: "+sql);
    },async all(){
      if(sql.includes("FROM event_catalog"))return {results:[row]};
      if(sql.includes("FROM sb_news_runs_v1")){const [lo,hi]=args;return {results:[...runs.entries()].filter(([s])=>s>=lo&&s<hi).sort(([a],[b])=>b-a).slice(0,8).map(([_,report_json])=>({report_json}))};}
      throw Error("Unexpected query: "+sql);
    },async first(){
      if(sql.includes("FROM sb_news_runs_v1")){let r=JSON.parse([...runs.values()].at(-1));return {started_utc:r.at,status:r.status,report_json:JSON.stringify(r)};}
      if(sql.includes("COUNT(*)"))return {n:items.length};
      throw Error("Unexpected query: "+sql);
    }}}}},
    batch(ops){return Promise.all(ops.map(op=>op.run()));}
  };
  Object.defineProperty(globalThis,"crypto",{value:webcrypto,configurable:true});
  try {
    globalThis.fetch=async (url)=>{
      if(String(url).includes("gdeltproject")){calls.gdelt++;if(calls.gdelt===1)return new Response("",{status:429,headers:{"Retry-After":"2700"}});return Response.json({articles:[]});}
      calls.rss++;return new Response(rss);
    };
    async function tick(minute){
      const t=start+60000*minute;
      Date.now=()=>t;let pending;
      await worker.scheduled({scheduledTime:t},{DB},{waitUntil(p){pending=p;}});
      const report=await pending;
      const health=await worker.fetch(new Request("https://example.com/health"),{DB});
      assert.equal(health.status,200);
      assert.equal((await health.json()).last.status,report.status);
      return report;
    }
    const first=await tick(0);
    assert.deepEqual([first.status,first.gdelt.outcome,first.feed_ok,first.new_rows],["PARTIAL","rate_limited",4,1]);
    assert.equal(first.gdelt.policy.next_at,start+2700000);
    assert.equal(first.association.matched_pair,1);
    assert.equal(first.association.duplicate_url_event,3);
    assert.equal(first.association.no_concrete_topic,4);
    assert.equal(items[0][14],"PAIR_MENTION");
    for(const slot of [15,30]){const r=await tick(slot);assert.deepEqual([r.status,r.gdelt.outcome,r.feed_ok,r.new_rows],["PARTIAL","cooldown",4,0]);}
    const recovered=await tick(45);
    assert.deepEqual([recovered.status,recovered.gdelt.outcome,recovered.feed_ok,recovered.gdelt.policy.failures],["OK","ok",5,0]);
    assert.deepEqual(calls,{rss:16,gdelt:2});
  } finally {globalThis.fetch=keep[0];Date.now=keep[1];Object.defineProperty(globalThis,"crypto",{value:keep[2],configurable:true});}
});
