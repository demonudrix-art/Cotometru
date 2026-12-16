// Nesine authorized public market stream: only observations, never direct detector writes.
const WINDOW=480000, LEASE=540000;
const ident=x=>typeof x==='number'&&Number.isSafeInteger(x)&&x>0?String(x):typeof x==='string'&&/^[1-9]\d{0,15}$/.test(x)?x:null;
const validPrice=x=>typeof x==='number'&&Number.isFinite(x)&&x>1&&x<=1000;
const version=x=>Number.isSafeInteger(x)&&x>0;
function decodeFrame(raw,now){
 if(typeof raw!=='string'||raw.length>262144||!raw.startsWith('42'))return [];
 const p=JSON.parse(raw.slice(2));if(!Array.isArray(p)||p[0]!=='iddaa_1_1'||!Array.isArray(p[1]))return [];
 const rows=[];for(const m of p[1]){
  if(![22,24].includes(m?.MT)||!m.M||typeof m.M!=='object')continue;
  for(const [e,markets] of Object.entries(m.M)){if(!ident(e)||!markets||typeof markets!=='object')continue;
   for(const [market,data] of Object.entries(markets)){if(!ident(market)||!data||typeof data!=='object')continue;
    if(m.MT===22){for(const [k,v] of Object.entries(data)){
      if(!['1','2','3'].includes(k)||!v||ident(v.C)!==e||ident(v.NID)!==e||!version(v.V)||!validPrice(v.NO)||!validPrice(v.PO)||v.NO===v.PO)continue;
      rows.push({eventId:e,marketId:market,kind:22,outcome:Number(k),version:v.V,receivedMs:now,old:v.PO,price:v.NO});
    }}else{
      if(ident(data.C)!==e||ident(data.NID)!==e||data.MTID!==1||data.MS!==1||!version(data.MV)||!data.OC||Object.keys(data.OC).length!==3||!['1','2','3'].every(k=>validPrice(data.OC[k])))continue;
      rows.push({eventId:e,marketId:market,kind:24,outcome:0,version:data.MV,receivedMs:now,odds:['1','2','3'].map(k=>data.OC[k])});
    }
    if(rows.length>1000)throw Error('FRAME_LIMIT');
   }
  }
 }return rows;
}
async function permitted(db){
 const c=await db.prepare("SELECT s.permission_state,c.requested,c.collector_enabled,g.status guard_status,g.next_attempt_ms FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) LEFT JOIN direct_access_guard_v1 g USING(source) WHERE s.source='NESINE'").first();
 return c?.permission_state==='APPROVED'&&c.requested===1&&c.collector_enabled===1&&c.guard_status!=='ACCESS_BLOCKED'&&!(c.guard_status==='BACKOFF'&&Number(c.next_attempt_ms)>Date.now());
}
export class NesineStream{
 constructor(ctx,env){this.ctx=ctx;this.env=env;this.running=false;}
 async fetch(req){
  if(new URL(req.url).pathname!=='/ensure')return new Response('Not found',{status:404});
  if(!this.running&&(await this.ctx.storage.getAlarm())===null)await this.ctx.storage.setAlarm(Date.now()+1);
  return new Response('OK');
 }
 async alarm(){
  if(this.running)return;this.running=true;
  const db=this.env.DB,start=Date.now(),run=crypto.randomUUID();
  let next=start+60000,claimed=false,ws,status='WS_CONNECTING',closed=false,closeReason='',lastPing=start,pingLimit=45000,opened=false,connected=false,lastFlush=start,lastHealth=start,lastGuard=start;
  const m={source:'NESINE',transport:'WEBSOCKET',mode:'HYBRID_REST_CONFIRMED',direct_price_promotion:false,handshake:false,subscribed:false,frames:0,priceFrames:0,validPatches:0,linkedSamples:0,duplicates:0,versionConflicts:0,sessionStartMs:start,lastFrameMs:null};
  const pending=[],messages=[];let wake;
  const write=async(state,release=false)=>{const t=Date.now();await db.prepare("UPDATE direct_nesine_push_health_v1 SET checked_ms=?,status=?,lease_until_ms=?,next_probe_ms=?,detail_json=? WHERE id=1 AND run_id=?").bind(t,state,release?0:t+LEASE,release?next:0,JSON.stringify(m),run).run();};
  const flush=async()=>{if(!pending.length)return;
   const batch=pending.splice(0,200);
   for(const x of batch){
    const t=x.receivedMs;
    const seed=await db.prepare("SELECT event_id,market_id,kickoff_ms FROM direct_rest_current_v1 WHERE source='NESINE' AND event_id=? AND market_id=? AND kickoff_ms>? AND observed_ms BETWEEN ? AND ? LIMIT 2").bind(x.eventId,x.marketId,t,t-360000,t).all();
    if(seed.results?.length!==1)continue;const s=seed.results[0];
    const payload=JSON.stringify(x.kind===22?{old:x.old,price:x.price}:{odds:x.odds});
    const old=await db.prepare("SELECT payload_json FROM direct_nesine_push_samples_v1 WHERE event_id=? AND market_id=? AND kickoff_ms=? AND kind=? AND outcome=? AND provider_version=?").bind(x.eventId,x.marketId,s.kickoff_ms,x.kind,x.outcome,x.version).first();
    if(old){if(old.payload_json===payload)m.duplicates++;else m.versionConflicts++;continue;}
    const r=await db.prepare("INSERT OR IGNORE INTO direct_nesine_push_samples_v1 VALUES(?,?,?,?,?,?,?,?)").bind(x.eventId,x.marketId,s.kickoff_ms,x.kind,x.outcome,x.version,t,payload).run();
    if(Number(r.meta?.changes)!==1)continue;m.linkedSamples++;
    await db.prepare("INSERT INTO direct_nesine_push_signal_v1(event_id,market_id,kickoff_ms,signal_ms,consumed_ms) VALUES(?,?,?,?,0) ON CONFLICT(event_id,market_id,kickoff_ms) DO UPDATE SET signal_ms=excluded.signal_ms WHERE excluded.signal_ms>direct_nesine_push_signal_v1.signal_ms").bind(x.eventId,x.marketId,s.kickoff_ms,t).run();
   }
  };
  try{
   await this.ctx.storage.setAlarm(start+LEASE+1000);
   if(!(await permitted(db)))return;
   const prior=await db.prepare("SELECT lease_until_ms,next_probe_ms,status FROM direct_nesine_push_health_v1 WHERE id=1").first();
   if(prior?.status==='WS_ACCESS_BLOCKED')return;
   if(Math.max(Number(prior?.lease_until_ms||0),Number(prior?.next_probe_ms||0))>start){next=Math.max(start+1000,Number(prior.lease_until_ms||0),Number(prior.next_probe_ms||0));return;}
   const claim=await db.prepare("UPDATE direct_nesine_push_health_v1 SET checked_ms=?,status='WS_CONNECTING',run_id=?,lease_until_ms=?,detail_json=? WHERE id=1 AND lease_until_ms<=? AND next_probe_ms<=?").bind(start,run,start+LEASE,JSON.stringify(m),start,start).run();
   if(Number(claim.meta?.changes)!==1){next=start+5000;return;}claimed=true;
   const url=new URL('https://rt.nesine.com/socket.io/');url.searchParams.set('platformid','1');url.searchParams.set('userAgent','SB-Radar/1.0');url.searchParams.set('EIO','4');url.searchParams.set('transport','websocket');
   const connectController=new AbortController();const connectTimer=setTimeout(()=>connectController.abort(),12000);let res;try{res=await fetch(url,{headers:{Upgrade:'websocket',Origin:'https://www.nesine.com','User-Agent':'SB-Radar/1.0'},redirect:'manual',signal:connectController.signal});}finally{clearTimeout(connectTimer);}m.http=res.status;m.upgradeMs=Date.now();
   if(res.status!==101||!res.webSocket){const e=Error('HTTP_'+res.status);e.http=res.status;const retry=res.headers.get('Retry-After');e.retryMs=retry?(Number.isFinite(Number(retry))?Number(retry)*1000:Math.max(0,Date.parse(retry)-Date.now())):0;throw e;}
   ws=res.webSocket;
   ws.addEventListener('message',ev=>{if(typeof ev.data!=='string'||ev.data.length>262144||messages.length>=256){closed=true;closeReason='WS_BUFFER_LIMIT';wake?.();return;}messages.push({data:ev.data,at:Date.now()});wake?.();});
   ws.addEventListener('close',ev=>{closed=true;closeReason='WS_CLOSE_'+ev.code;wake?.();});
   ws.addEventListener('error',()=>{closed=true;closeReason='WS_ERROR';wake?.();});ws.accept();
   while(Date.now()-start<WINDOW){
    if(closed&&!messages.length)throw Error(closeReason);
    if(!messages.length){let timer;await new Promise(r=>{wake=r;timer=setTimeout(r,1000)});clearTimeout(timer);wake=null;}
    for(const entry of messages.splice(0,128)){
     const raw=entry.data,at=entry.at;m.frames++;m.lastFrameMs=at;
     if(!opened&&raw.startsWith('0{')){const h=JSON.parse(raw.slice(1));if(!h.sid||!Number.isFinite(h.pingInterval)||!Number.isFinite(h.pingTimeout)||h.pingInterval<=0||h.pingTimeout<=0)throw Error('ENGINE_HANDSHAKE_INVALID');pingLimit=Math.min(90000,h.pingInterval+h.pingTimeout+2000);lastPing=at;opened=true;ws.send('40');}
     else if(raw==='2'||raw.startsWith('2probe')){lastPing=at;ws.send('3'+raw.slice(1));}
     else if(opened&&!connected&&raw.startsWith('40')){connected=true;m.handshake=true;ws.send('42'+JSON.stringify(['joinroom','iddaa_1_1_V3']));m.subscriptionSent=true;status='WS_SUBSCRIPTION_SENT';await write(status);lastHealth=Date.now();}
     else if(raw.startsWith('44')||raw==='41'||raw==='1')throw Error('WS_NAMESPACE_REJECTED_OR_CLOSED');
     else if(connected&&raw.startsWith('42')){
      const frame=JSON.parse(raw.slice(2));if(frame?.[0]==='iddaa_1_1'&&Array.isArray(frame[1])){m.subscribed=true;status='HYBRID_CONNECTED';m.priceFrames++;const rows=decodeFrame(raw,at);m.validPatches+=rows.length;for(const x of rows){if(pending.length>=1000)throw Error('SAMPLE_BUFFER_LIMIT');pending.push(x);}}
     }
    }
    const now=Date.now();
    if(!connected&&now-start>25000)throw Error('WS_HANDSHAKE_TIMEOUT');
    if(now-lastPing>pingLimit)throw Error('ENGINE_PING_TIMEOUT');
    if(now-lastFlush>=2000||pending.length>=100){await flush();lastFlush=now;}
    if(now-lastHealth>=15000){await write(status);lastHealth=now;}
    if(now-lastGuard>=30000){if(!(await permitted(db)))throw Error('CONTROL_BLOCKED');lastGuard=now;}
   }
   status='WS_RECONNECTING';next=Date.now()+1000;
  }catch(e){m.error=String(e?.message||'ERROR').slice(0,120);const t=Date.now();if(e.http===401||e.http===403||e.http===407){status='WS_ACCESS_BLOCKED';next=t+60000;}else if(e.http===429){status='WS_BACKOFF_429';next=t+Math.max(3600000,Number(e.retryMs)||0);}else{status='WS_RECONNECTING';next=t+(m.subscribed?10000:60000);}}
  finally{
   try{ws?.close(1000,'session end')}catch{}
   try{if(claimed){try{if(!['WS_ACCESS_BLOCKED','WS_BACKOFF_429'].includes(status))await flush();}catch(e){m.flushError=String(e?.message||e).slice(0,100);}m.sessionDurationMs=Date.now()-start;await write(status,true);await db.batch([db.prepare("INSERT OR IGNORE INTO direct_nesine_ws_session_log_v1(run_id,started_ms,ended_ms,status,detail_json) VALUES(?,?,?,?,?)").bind(run,start,Date.now(),status,JSON.stringify(m)),db.prepare("DELETE FROM direct_nesine_ws_session_log_v1 WHERE ended_ms<?").bind(Date.now()-86400000),db.prepare("DELETE FROM direct_nesine_push_samples_v1 WHERE received_ms<?").bind(Date.now()-86400000),db.prepare("DELETE FROM direct_nesine_push_signal_v1 WHERE kickoff_ms<=? OR signal_ms<?").bind(Date.now(),Date.now()-86400000)]);}}
   finally{this.running=false;await this.ctx.storage.setAlarm(Math.max(Date.now()+1000,next));}
  }
 }
}
export {decodeFrame};
export default {fetch(){return new Response('Not found',{status:404})},scheduled(_event,env,ctx){ctx.waitUntil(env.STREAM.get(env.STREAM.idFromName('nesine-prematch')).fetch('https://internal/ensure').then(r=>{if(!r.ok)throw Error('WATCHDOG_FAILED')}))}};
