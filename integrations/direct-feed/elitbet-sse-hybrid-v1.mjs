// ElitBet only: persistent SSE notifications prioritize existing verified REST. Never promotes unverified odds.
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

const LEASE=540000, WINDOW=480000;
async function permitted(db){
 const c=await db.prepare("SELECT s.permission_state,c.requested,c.collector_enabled,g.status guard_status,g.next_attempt_ms FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) LEFT JOIN direct_access_guard_v1 g USING(source) WHERE s.source='ELITBET'").first();
 return c?.permission_state==='APPROVED'&&c.requested===1&&c.collector_enabled===1&&c.guard_status!=='ACCESS_BLOCKED'&&!(c.guard_status==='BACKOFF'&&Number(c.next_attempt_ms)>Date.now());
}
export class ElitbetStream{
 constructor(ctx,env){this.ctx=ctx;this.env=env;this.running=false;}
 async fetch(req){
  if(new URL(req.url).pathname!=='/ensure')return new Response('Not found',{status:404});
  if(!this.running&&(await this.ctx.storage.getAlarm())===null)await this.ctx.storage.setAlarm(Date.now()+1);
  return new Response('OK');
 }
 async alarm(){
  if(this.running)return;
  this.running=true;
  const db=this.env.DB, run=crypto.randomUUID(), start=Date.now();
  let next=start+60000,claimed=false,c,timer,status='HYBRID_CONNECTING',fatal=false;
  const m={source:'ELITBET',transport:'SSE',mode:'HYBRID_REST_PRIORITY',direct_price_promotion:false,handshake:false,subscriptions:{},numericPatches:0,queued:0,frames:0,events:{},lastFrameMs:null,sessionStartMs:start,providerSequenceVerified:false,providerRevisionVerified:false};
  const pending=new Map();
  const write=async(state,release=false)=>{const t=Date.now();await db.prepare("UPDATE direct_elitbet_push_health_v1 SET checked_ms=?,status=?,lease_until_ms=?,next_probe_ms=?,detail_json=? WHERE id=1 AND run_id=?").bind(t,state,release?0:t+LEASE,release?next:0,JSON.stringify(m),run).run();};
  const flush=async()=>{if(!pending.size)return;const batch=[...pending.values()].slice(0,200);for(const x of batch)pending.delete(key(x.eventId,x.marketId));
    for(let i=0;i<batch.length;i+=40){const part=batch.slice(i,i+40);const results=await db.batch(part.map(x=>db.prepare("INSERT INTO direct_elitbet_push_signal_v1(event_id,market_id,kickoff_ms,signal_ms,consumed_ms) SELECT event_id,market_id,kickoff_ms,?,0 FROM direct_rest_current_v1 WHERE source='ELITBET' AND event_id=? AND market_id=? AND kickoff_ms>? AND observed_ms>=? AND observed_ms<=? AND (SELECT count(*) FROM direct_rest_current_v1 WHERE source='ELITBET' AND event_id=? AND market_id=? AND kickoff_ms>?)=1 ON CONFLICT(event_id,market_id,kickoff_ms) DO UPDATE SET signal_ms=excluded.signal_ms WHERE excluded.signal_ms>direct_elitbet_push_signal_v1.signal_ms").bind(x.receivedMs,x.eventId,x.marketId,x.receivedMs,x.receivedMs-360000,x.receivedMs,x.eventId,x.marketId,x.receivedMs)));m.queued+=results.reduce((n,r)=>n+Number(r.meta?.changes||0),0);}
  };
  try{
   await this.ctx.storage.setAlarm(start+LEASE+1000);
   if(!(await permitted(db))){next=start+60000;return;}
   const prior=await db.prepare("SELECT lease_until_ms,next_probe_ms,status FROM direct_elitbet_push_health_v1 WHERE id=1").first();
   if(prior?.status==='PUSH_ACCESS_BLOCKED'){next=start+60000;return;}
   if(Math.max(Number(prior?.lease_until_ms||0),Number(prior?.next_probe_ms||0))>start){next=Math.max(start+1000,Number(prior.lease_until_ms||0),Number(prior.next_probe_ms||0));return;}
   const claim=await db.prepare("UPDATE direct_elitbet_push_health_v1 SET checked_ms=?,status='HYBRID_CONNECTING',run_id=?,lease_until_ms=?,detail_json=? WHERE id=1 AND lease_until_ms<=? AND next_probe_ms<=?").bind(start,run,start+LEASE,JSON.stringify(m),start,start).run();
   if(Number(claim.meta?.changes)!==1){next=start+5000;return;}
   claimed=true;
   c=new AbortController();timer=setTimeout(()=>c.abort(),WINDOW);
   const u=new URL(HUB);u.searchParams.set('aid',run);const n=new URL(u);n.pathname+='/negotiate';n.searchParams.set('negotiateVersion','1');
   const nr=await request(n,{method:'POST',signal:AbortSignal.any([c.signal,AbortSignal.timeout(12000)])});m.negotiate=nr.status;const j=await nr.json();
   if(!j.connectionToken||!(j.availableTransports||[]).some(t=>t.transport==='ServerSentEvents'&&t.transferFormats?.includes('Text')))throw Error('SSE_NOT_AVAILABLE');
   u.searchParams.set('id',j.connectionToken);const res=await request(u,{headers:{Accept:'text/event-stream'},signal:c.signal});
   if(!res.body||!(res.headers.get('content-type')||'').toLowerCase().includes('text/event-stream'))throw Error('NOT_SSE');
   m.sse=true;
   const send=async f=>request(u,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify(f)+'\u001e',signal:AbortSignal.any([c.signal,AbortSignal.timeout(12000)])});
   await send({protocol:'json',version:1});
   const it=sseFrames(res.body)[Symbol.asyncIterator]();let read=it.next(),lastHeartbeat=start,lastPing=start,lastGuard=start,lastFlush=start;
   while(!c.signal.aborted){
    let tick;const got=await Promise.race([read.then(v=>({v})),new Promise(r=>tick=setTimeout(()=>r({tick:true}),2000))]);clearTimeout(tick);
    const now=Date.now();if(now-start>=WINDOW)break;
    if(got.v){
     if(got.v.done)throw Error('SSE_EOF');
     const f=got.v.value;m.lastFrameMs=now;m.frames++;
     if(!m.handshake&&!('type'in f)){
      if(f.error)throw Error('HANDSHAKE_REJECTED');m.handshake=true;
      await send({type:1,invocationId:'1',target:'SiteSubscribeForPrematchEventUpdates',arguments:[SITE]});
      await send({type:1,invocationId:'2',target:'SubscribeForPrematchPreviewMarkets',arguments:[[1],SITE]});
     }else if(f.type===3&&['1','2'].includes(f.invocationId)){
      m.subscriptions[f.invocationId]=f.error?'REJECTED':'ACK';if(f.error)throw Error('SUBSCRIPTION_REJECTED');
     }else if(f.type===7)throw Error('REMOTE_CLOSED');
     else if(f.type===1&&['updateEvents','updateMarkets','updateOdds','clearOdds','clearMarkets'].includes(f.target)){
      m.events[f.target]=(m.events[f.target]||0)+1;
      if(f.target==='updateOdds'&&m.subscriptions['1']==='ACK'&&m.subscriptions['2']==='ACK'){
       const items=f.arguments?.[0];if(!Array.isArray(items)||items.length>10000)throw Error('ODDS_FRAME_SCHEMA');
       for(const p of items){const x=decodeOdd(p,now);if(!x)continue;m.numericPatches++;const k=key(x.eventId,x.marketId);if(pending.size<200||pending.has(k))pending.set(k,x);else m.queueOverflow=(m.queueOverflow||0)+1;}
      }
     }
     read=it.next();
    }
    if(!m.handshake||m.subscriptions['1']!=='ACK'||m.subscriptions['2']!=='ACK'){if(now-start>25000)throw Error('SUBSCRIPTIONS_TIMEOUT');}
    else status='HYBRID_CONNECTED';
    if(now-(m.lastFrameMs||start)>45000)throw Error('STREAM_IDLE_TIMEOUT');
    if(now-lastFlush>=2000||pending.size>=100){await flush();lastFlush=now;}
    if(now-lastHeartbeat>=15000){await write(status);lastHeartbeat=now;}
    if(now-lastGuard>=30000){if(!(await permitted(db)))throw Error('CONTROL_BLOCKED');lastGuard=now;}
    if(now-lastPing>=15000){await send({type:6});lastPing=now;}
   }
   await flush();status='HYBRID_RECONNECTING';next=Date.now()+1000;
  }catch(e){
   const now=Date.now();m.error=String(e?.message||'ERROR').slice(0,120);
   if(e.http===401||e.http===403){status='PUSH_ACCESS_BLOCKED';fatal=true;next=now+60000;}
   else if(e.http===429){status='PUSH_BACKOFF_429';next=now+Math.max(3600000,Number(e.retryMs)||0);}
   else if(now-start>=WINDOW-2000){status='HYBRID_RECONNECTING';next=now+1000;}
   else{status='HYBRID_RECONNECTING';next=now+(m.handshake?10000:60000);}
  }finally{
   clearTimeout(timer);c?.abort();
   try{if(claimed){if(!fatal&&status!=='PUSH_BACKOFF_429')await flush();await write(status,true);await db.prepare("DELETE FROM direct_elitbet_push_signal_v1 WHERE kickoff_ms<=? OR signal_ms<?").bind(Date.now(),Date.now()-86400000).run();}}finally{this.running=false;await this.ctx.storage.setAlarm(Math.max(Date.now()+1000,next));}
  }
 }
}
export {decodeOdd,verifiedRestSelection,sseFrames};
export default {fetch(){return new Response('Not found',{status:404})},scheduled(_event,env,ctx){ctx.waitUntil(env.STREAM.get(env.STREAM.idFromName('elitbet-prematch')).fetch('https://internal/ensure').then(r=>{if(!r.ok)throw Error('STREAM_WATCHDOG_FAILED')}))}};
