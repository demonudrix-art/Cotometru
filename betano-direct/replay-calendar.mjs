// Offline-only replay of the exact production normalizer. No network or DB writes.
// Usage: node replay-calendar.mjs <calendar.json> <observed-ISO-UTC> <day-ISO-UTC>
import {readFileSync} from "node:fs";
import {normalize} from "./pilot.mjs";
const [file, observed, calendarDay] = process.argv.slice(2);
const now=Date.parse(observed),day=Date.parse(calendarDay);
if(!file||!Number.isFinite(now)||!Number.isFinite(day)||day%86400000!==0)throw Error("Supply file, observed ISO timestamp and UTC midnight");
const payload=JSON.parse(readFileSync(file,"utf8").replace(/^\uFEFF/,""));
if(!Array.isArray(payload?.data?.blocks))throw Error("SCHEMA_BLOCKS");
const counts={},seen=new Map(),conflicts=new Set(),excluded=[];
let markets=0,events=0;
for(const block of payload.data.blocks){
 if(!Array.isArray(block.events))continue;
 for(const raw of block.events){
  events++;markets+=(raw.markets||[]).length;
  const e=normalize(raw,now,day);
  if(!e){counts.OUTSIDE_SCOPE=(counts.OUTSIDE_SCOPE||0)+1;continue;}
  const key=e.id+":"+e.ko, prior=seen.get(key);
  if(prior&&JSON.stringify(prior)!==JSON.stringify(e))conflicts.add(key);
  else seen.set(key,e);
 }
}
for(const [key,e] of seen){
 const state=conflicts.has(key)?"IDENTITY_REVIEW":e.state;
 counts[state]=(counts[state]||0)+1;
 if(state!=="AVAILABLE")excluded.push({id:e.id,state,reason:conflicts.has(key)?"CONFLICTING_DUPLICATE":e.reason});
}
console.log(JSON.stringify({mode:"OFFLINE_REPLAY",observed,calendarDay,blocks:payload.data.blocks.length,events,markets,uniqueInScope:seen.size,counts,excluded},null,2));
