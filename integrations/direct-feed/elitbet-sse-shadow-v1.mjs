// ELITBET only: bounded read-only SSE validation. Never writes to production odds or hits.
const HUB='https://sport.oddstech.net/api/bettingfeed/SportHub';
const SITE='ELBG', ORIGIN='https://elitbet.bg';
const HEADERS={Origin:ORIGIN,'x-platform-site':SITE,'x-platform-channel':'Web'};
const label=/^(Краен Резултат|Full Time Result|Match Result|1X2)$/i;
const validPrice=v=>typeof v==='number'&&Number.isFinite(v)&&v>1&&v<=1000;
const id=v=>typeof v==='number'&&Number.isSafeInteger(v)&&v>0?String(v):typeof v==='string'&&/^[1-9]\d{0,15}$/.test(v)?v:null;
const key=(e,m)=>e+'|'+m;
function decodeOdd(p,receivedMs){
 if(!p||typeof p!=='object'||Array.isArray(p)||!Number.isSafeInteger(receivedMs))return null;
 const selectionId=id(p[1]),marketId=id(p[2]),eventId=id(p[3]);
 if(!selectionId||!marketId||!eventId||!validPrice(p[4])||p[5]!==2||p[7]!==1)return null;
 return {selectionId,marketId,eventId,price:p[4],receivedMs};
}
function verifiedRestSelection(event,seed,patch,now){
 if(!event||id(event.id)!==seed.event_id||event.sportType?.name!=='Soccer'||event.status!=='Not started'||event.isLive===true||event.bettingAvailability!==1||seed.kickoff_ms<=now)return null;
 let prev;try{prev=JSON.parse(seed.payload_json)}catch{return null}
 if(prev.transport!=='REST_SNAPSHOT'||String(event.dateOfMatch||'')!==String(prev.kickoff_raw||'')||(event.originalHomeTeamName||event.homeTeamName)!==seed.home||(event.originalAwayTeamName||event.awayTeamName)!==seed.away)return null;
 const markets=(event.activeMarkets||[]).filter(m=>m.marketTypeID===1&&m.previewType===2&&m.bettingAvailability===1&&id(m.eventID)===seed.event_id&&String(m.marketSpecifications||'').startsWith('0-')&&label.test(String(m.name||'').trim()));
 if(markets.length!==1||id(markets[0].id)!==seed.market_id||patch.marketId!==seed.market_id||patch.eventId!==seed.event_id)return null;
 const rows=(event.activeOdds||[]).filter(o=>id(o.marketID)===seed.market_id&&id(o.matchID)===seed.event_id&&o.bettingAvailability===1);
 const names=new Set(rows.map(o=>String(o.name||'').toUpperCase()));
 const ids=new Set(rows.map(o=>id(o.id)));
 if(rows.length!==3||ids.has(null)||ids.size!==3||names.size!==3||!['1','X','2'].every(k=>names.has(k))||!rows.every(o=>validPrice(o.value)))return null;
 const o=rows.find(o=>id(o.id)===patch.selectionId);
 if(!o)return null;
 const outcome=String(o.name).toUpperCase(),i=['1','X','2'].indexOf(outcome);
 return {outcome,restPrice:o.value,previousPrice:validPrice(prev.odds?.[i])?prev.odds[i]:null};
}
async function *sseFrames(stream){
 const reader=stream.getReader(),decoder=new TextDecoder();let buffer='',data=[];
 try{
  while(true){
   const {done,value}=await reader.read();if(done)break;
   buffer+=decoder.decode(value,{stream:true});
   if(buffer.length>262144)throw Error('SSE_BUFFER_LIMIT');
   for(let i;(i=buffer.indexOf('\n'))>=0;){
    const line=buffer.slice(0,i).replace(/\r$/,'');buffer=buffer.slice(i+1);
    if(line.startsWith('data:')){data.push(line.slice(5).replace(/^ /,''));if(data.join('').length>262144)throw Error('SSE_EVENT_LIMIT');}
    else if(!line&&data.length){const payload=data.join('\n');data=[];if(!payload.endsWith('\u001e'))throw Error('SIGNALR_FRAME_INCOMPLETE');for(const x of payload.split('\u001e'))if(x)yield JSON.parse(x);}
   }
  }
 }finally{try{await reader.cancel()}catch{}}
}
async function request(url,options={}){
 const r=await fetch(url,{...options,redirect:'manual',headers:{...HEADERS,...options.headers}});
 if(!r.ok){const e=Error('HTTP_'+r.status);e.http=r.status;const h=r.headers.get('Retry-After');const n=Number(h);e.retryMs=h?Number.isFinite(n)?Math.max(0,n*1000):Math.max(0,Date.parse(h)-Date.now()):0;throw e;}return r;
}
async function collect(env){
 const db=env.DB, start=Date.now(),run=crypto.randomUUID();
 const control=await db.prepare("SELECT s.permission_state,c.requested,c.collector_enabled FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) WHERE s.source='ELITBET'").first();
 if(control?.permission_state!=='APPROVED'||control.requested!==1||control.collector_enabled!==1){
  await db.prepare("UPDATE direct_elitbet_push_health_v1 SET checked_ms=?,status='PERMISSION_OR_COLLECTION_BLOCKED',detail_json='{}' WHERE id=1").bind(start).run();return;
 }
 const claim=await db.prepare("UPDATE direct_elitbet_push_health_v1 SET status='RUNNING',checked_ms=?,lease_until_ms=?,run_id=?,detail_json='{}' WHERE id=1 AND lease_until_ms<=? AND next_probe_ms<=?").bind(start,start+100000,run,start,start).run();
 if(Number(claim.meta?.changes)!==1)return;
 const m={source:'ELITBET',transport:'SSE',production:false,negotiate:0,sse:false,handshake:false,subscriptions:{},events:{},numericPatches:0,seedLinked:0,valueMatches:0,valueDiffUnordered:0,previousRestDifferent:0,invalidPatches:0,blockedEvents:0,matchedSamples:0,restSeedCount:0,providerSequenceVerified:false,providerRevisionVerified:false,firstFrameMs:null,lastFrameMs:null,windowMs:0};
 let status='TRANSPORT_ERROR',backoff=0;const latest=new Map(),blocked=new Set();let timer,c,stop=false;
 try{
  const seeds=(await db.prepare("SELECT event_id,market_id,kickoff_ms,home,away,observed_ms,payload_json FROM direct_rest_current_v1 WHERE source='ELITBET' AND kickoff_ms>? AND observed_ms BETWEEN ? AND ? LIMIT 400").bind(start,start-360000,start).all()).results||[];
  const byKey=new Map();for(const x of seeds){const k=key(x.event_id,x.market_id);byKey.set(k,byKey.has(k)?null:x);}m.restSeedCount=seeds.length;
  c=new AbortController();timer=setTimeout(()=>{stop=true;c.abort()},35000);
  const u=new URL(HUB);u.searchParams.set('aid',run);
  const n=new URL(u);n.pathname+='/negotiate';n.searchParams.set('negotiateVersion','1');
  const nr=await request(n,{method:'POST',signal:c.signal});m.negotiate=nr.status;const j=await nr.json();
  if(!j.connectionToken||!(j.availableTransports||[]).some(t=>t.transport==='ServerSentEvents'&&t.transferFormats?.includes('Text')))throw Error('SSE_NOT_AVAILABLE');
  u.searchParams.set('id',j.connectionToken);
  const res=await request(u,{headers:{Accept:'text/event-stream'},signal:c.signal});
  if(!(res.headers.get('content-type')||'').toLowerCase().includes('text/event-stream')||!res.body)throw Error('NOT_SSE');
  m.sse=true;
  const send=async frame=>request(u,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify(frame)+'\u001e',signal:c.signal});
  await send({protocol:'json',version:1});
  let ordinal=0;
  try{
   for await(const f of sseFrames(res.body)){
    const at=Date.now();if(stop||at-start>35000)break;
    if(!m.handshake&&!('type'in f)){if(f.error)throw Error('HANDSHAKE_REJECTED');m.handshake=true;
     await send({type:1,invocationId:'1',target:'SiteSubscribeForPrematchEventUpdates',arguments:[SITE]});
     await send({type:1,invocationId:'2',target:'SubscribeForPrematchPreviewMarkets',arguments:[[1],SITE]});continue;
    }
    if(f.type===3&&['1','2'].includes(f.invocationId)){m.subscriptions[f.invocationId]=f.error?'REJECTED':'ACK';if(f.error)throw Error('SUBSCRIPTION_REJECTED');continue;}
    if(f.type===7)throw Error('REMOTE_CLOSED');
    if(f.type!==1||!['updateEvents','updateMarkets','updateOdds','clearOdds','clearMarkets'].includes(f.target))continue;
    m.firstFrameMs??=at;m.lastFrameMs=at;m.events[f.target]=(m.events[f.target]||0)+1;
    const items=f.arguments?.[0];if(!Array.isArray(items)){m.invalidPatches++;continue;}
    if(items.length>10000)throw Error('FRAME_ITEM_LIMIT');
    if(f.target==='updateEvents'){for(const p of items){const eid=id(p?.[1]);if(eid)blocked.add(eid);}continue;}
    if(f.target==='updateMarkets'){for(const p of items){const eid=id(p?.[2]);if(eid&&(p?.[3]!==2||p?.[4]!==1))blocked.add(eid);}continue;}
    if(f.target==='clearOdds'||f.target==='clearMarkets'){m.clearSeen=true;continue;}
    for(const p of items){const x=decodeOdd(p,at);if(!x){m.invalidPatches++;continue;}m.numericPatches++;const seed=byKey.get(key(x.eventId,x.marketId));
     if(!seed||at>=seed.kickoff_ms)continue;m.seedLinked++;if(latest.size>=1000&&!latest.has(x.eventId+'|'+x.marketId+'|'+x.selectionId))continue;
     latest.set(x.eventId+'|'+x.marketId+'|'+x.selectionId,{...x,seed,ordinal:++ordinal});
    }
   }
  }catch(e){if(!stop)throw e;}
  clearTimeout(timer);c.abort();m.windowMs=Date.now()-start;m.blockedEvents=blocked.size;
  if(!m.handshake||m.subscriptions['1']!=='ACK'||m.subscriptions['2']!=='ACK')throw Error('SUBSCRIPTIONS_NOT_CONFIRMED');
  status=m.numericPatches?'SHADOW_ODDS_RECEIVED':'SHADOW_NO_ODDS';
  // Reconciliation is a latest-value check, not a same-version claim.
  const candidates=[...latest.values()].filter(x=>!blocked.has(x.eventId)&&!m.clearSeen);
  const eventIds=[...new Set(candidates.map(x=>x.eventId))].slice(0,6);
  if(eventIds.length){
   const d=new URL('https://sport.oddstech.net/api/bettingfeed/matches/by-ids');d.searchParams.set('LangCode','bg-BG');for(const v of eventIds)d.searchParams.append('matchIds',v);
   const detail=await request(d,{headers:{Accept:'application/json'},signal:AbortSignal.timeout(10000)});const events=await detail.json(),now=Date.now();if(!Array.isArray(events))throw Error('REST_SCHEMA_INVALID');
   const writes=[];
   for(const x of candidates){if(!eventIds.includes(x.eventId))continue;const found=events.filter(e=>id(e?.id)===x.eventId);if(found.length!==1)continue;
    const v=verifiedRestSelection(found[0],x.seed,x,now);if(!v)continue;
    const matched=x.price===v.restPrice;if(matched)m.valueMatches++;else m.valueDiffUnordered++;if(v.previousPrice!==null&&v.previousPrice!==x.price)m.previousRestDifferent++;
    writes.push(db.prepare("INSERT OR IGNORE INTO direct_elitbet_push_samples_v1(run_id,ordinal,received_ms,event_id,market_id,selection_id,kickoff_ms,outcome,push_price,rest_price,previous_rest_price,rest_observed_ms,rest_seed_ms,status) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)").bind(run,x.ordinal,x.receivedMs,x.eventId,x.marketId,x.selectionId,x.seed.kickoff_ms,v.outcome,x.price,v.restPrice,v.previousPrice,now,x.seed.observed_ms,matched?'VALUE_MATCH':'VALUE_DIFF_UNORDERED'));
   }
   for(let i=0;i<writes.length;i+=40)await db.batch(writes.slice(i,i+40));m.matchedSamples=writes.length;
   if(m.valueMatches>0)status='SHADOW_VALUE_MATCH';
  }
  if(m.clearSeen)status='SHADOW_CLEAR_REVIEW';
 }catch(e){m.error=String(e?.message||'ERROR').slice(0,140);if(e.http===403||e.http===429){status='BACKOFF_HTTP_'+e.http;backoff=Math.max(600000,Math.min(86400000,Number(e.retryMs)||0));}else if(status.startsWith('SHADOW')){status='SHADOW_RECONCILIATION_ERROR';backoff=120000;}else{status='TRANSPORT_ERROR';backoff=120000;}}
 finally{
  clearTimeout(timer);c?.abort();m.windowMs||=(Date.now()-start);const t=Date.now();
  await db.prepare("UPDATE direct_elitbet_push_health_v1 SET checked_ms=?,status=?,lease_until_ms=0,next_probe_ms=?,detail_json=? WHERE id=1 AND run_id=?").bind(t,status,t+backoff,JSON.stringify(m),run).run();
  await db.prepare("DELETE FROM direct_elitbet_push_samples_v1 WHERE received_ms<?").bind(t-86400000).run();
 }
}
export {decodeOdd,verifiedRestSelection,sseFrames,collect};
export default {fetch(){return new Response('Not found',{status:404})},scheduled(_event,env,ctx){ctx.waitUntil(collect(env))}};
