// Pure offline validator. Inputs must be normalized by a verified, authorized adapter.
// Never writes to production or infers transport from REST deltas.
export function validatePushCapture(records){
 const states=new Map(), pairs=new Map(), metrics={seeds:0,pushUpdates:0,matchedChanges:0,duplicates:0,conflicts:0,gaps:0,reconnects:0,invalid:0};
 const sources=new Set(["NESINE","ELITBET"]);
 const valid=r=>sources.has(r.source)&&typeof r.eventId==="string"&&r.eventId.length>0&&typeof r.marketId==="string"&&r.marketId.length>0&&Number.isSafeInteger(r.kickoffMs)&&Number.isSafeInteger(r.receivedMs)&&r.receivedMs<r.kickoffMs&&r.marketKind==="FT_1X2"&&typeof r.home==="string"&&r.home.length>0&&typeof r.away==="string"&&r.away.length>0&&r.home!==r.away&&typeof r.revision==="string"&&r.revision.length>0&&Array.isArray(r.odds)&&r.odds.length===3&&r.odds.every(n=>Number.isFinite(n)&&n>1&&n<=1000);
 const key=r=>JSON.stringify([r.source,r.eventId,r.marketId,r.kickoffMs,r.home,r.away]);
 const same=(a,b)=>a.every((n,i)=>n===b[i]);
 for(const r of records){
  if(!sources.has(r.source)){metrics.invalid++;continue;}
  if(r.kind==="DISCONNECT"){
   for(const [k,s] of states)if(s.source===r.source)states.delete(k);
   metrics.reconnects++;continue;
  }
  if(!valid(r)){metrics.invalid++;continue;}
  const k=key(r), rev=JSON.stringify([k,r.revision]), p=pairs.get(rev)||{};
  if(r.kind==="REST"){
   if(p.rest&&!same(p.rest,r.odds))metrics.conflicts++;
   p.rest=r.odds;pairs.set(rev,p);
   if(!states.has(k)){states.set(k,{source:r.source,odds:r.odds,revision:r.revision,receivedMs:r.receivedMs,session:null,seq:null});metrics.seeds++;}
  }else if(r.kind==="PUSH"){
   if(!["SSE","WEBSOCKET"].includes(r.transport)||typeof r.session!=="string"||!r.session||!Number.isSafeInteger(r.sequence)||r.sequence<0){metrics.invalid++;continue;}
   const s=states.get(k);
   if(!s){metrics.gaps++;continue;}
   if(r.receivedMs<s.receivedMs){metrics.conflicts++;states.delete(k);continue;}
   if(s.session!==null&&(s.session!==r.session||r.sequence>s.seq+1||r.sequence<s.seq)){metrics.gaps++;states.delete(k);continue;}
   if(s.session===r.session&&r.sequence===s.seq){if(r.revision===s.revision&&same(s.odds,r.odds))metrics.duplicates++;else{metrics.conflicts++;states.delete(k);}continue;}
   if(r.revision===s.revision&&!same(s.odds,r.odds)){metrics.conflicts++;states.delete(k);continue;}
   if(p.push&&!same(p.push,r.odds)){metrics.conflicts++;states.delete(k);continue;}
   const changed=!same(s.odds,r.odds);
   p.push=r.odds;p.changed=Boolean(p.changed||changed);pairs.set(rev,p);
   states.set(k,{source:r.source,odds:r.odds,revision:r.revision,receivedMs:r.receivedMs,session:r.session,seq:r.sequence});
   metrics.pushUpdates++;
  }else metrics.invalid++;
 }
 for(const p of pairs.values())if(p.rest&&p.push){if(!same(p.rest,p.push))metrics.conflicts++;else if(p.changed)metrics.matchedChanges++;}
 return {...metrics,status:metrics.invalid||metrics.conflicts||metrics.gaps?"REVIEW_REQUIRED":metrics.matchedChanges>0?"MATCHED_NUMERIC_CHANGE":"INSUFFICIENT_EVIDENCE",productionEnabled:false};
}
