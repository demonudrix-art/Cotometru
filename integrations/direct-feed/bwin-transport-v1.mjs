import {parseBwinSnapshot} from './bwin-adapter-v1.mjs';
import {applyBwinMarketUpdate} from './bwin-push-reconcile-v1.mjs';
const RS=String.fromCharCode(30);
const hostFor={REST:'www.bwin.mx',WEBSOCKET:'cds-push.bwin.mx'};
async function report(env,transport,status,tag,detail){
 await env.DB.prepare("INSERT INTO direct_transport_state_v1 VALUES('BWIN',?,?,?,?,?) ON CONFLICT(source,transport) DO UPDATE SET status=excluded.status,checked_utc=excluded.checked_utc,config_tag=excluded.config_tag,detail_json=excluded.detail_json").bind(transport,status,new Date().toISOString(),tag,JSON.stringify(detail)).run();
 return {transport,status,...detail};
}
async function config(env,t){
 const rest=t==='REST',raw=rest?env.BWIN_AUTHORIZED_REST_URL:env.BWIN_AUTHORIZED_WS_URL,token=rest?env.BWIN_AUTHORIZED_REST_TOKEN:env.BWIN_AUTHORIZED_WS_TOKEN;
 if(typeof raw!=='string'||!raw)return {missing:true};
 const u=new URL(raw);
 if(u.hostname!==hostFor[t]||u.protocol!==(rest?'https:':'wss:')||u.username||u.password||u.hash||u.port)throw Error('INVALID_PROVIDER_URL');
 const headers=rest?{Accept:'application/json'}:{Upgrade:'websocket'};
 if(token)headers.Authorization='Bearer '+token;
 const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(raw+'\n'+(token||'')));
 const tag=Array.from(new Uint8Array(digest),x=>x.toString(16).padStart(2,'0')).join('');
 return {u,headers,tag};
}
async function guard(env,t,c){
 const last=await env.DB.prepare("SELECT status,config_tag,detail_json FROM direct_transport_state_v1 WHERE source='BWIN' AND transport=?").bind(t).first();
 if(last?.config_tag===c.tag&&last.status==='AUTH_REQUIRED')return {transport:t,status:'AUTH_REQUIRED',network_request:false,reason:'Provider denied this transport configuration; use approved server credentials'};
 if(last?.config_tag===c.tag&&last.status==='RATE_LIMITED'&&Number(JSON.parse(last.detail_json).next_attempt_ms)>Date.now())return {transport:t,status:'RATE_LIMITED',network_request:false};
 return null;
}
async function denied(env,t,c,res){
 const status=res.status;
 if(status===401||status===403)return report(env,t,'AUTH_REQUIRED',c.tag,{http_status:status,network_request:true});
 if(status===429){const h=res.headers.get('retry-after');const n=Number(h);const parsed=Date.parse(h||'');const delay=h&&Number.isFinite(n)?n*1000:Number.isFinite(parsed)?parsed-Date.now():3600000;return report(env,t,'RATE_LIMITED',c.tag,{http_status:status,next_attempt_ms:Date.now()+Math.max(3600000,delay)});}
 return report(env,t,'HTTP_ERROR',c.tag,{http_status:status,network_request:true});
}
export async function collectBwinRest(env,stage,observe){
 let c;
 try{
 c=await config(env,'REST');
 if(c.missing)return {rows:[],health:await report(env,'REST','PROVIDER_CONFIG_REQUIRED',null,{previous_http_status:403,network_request:false,reason:'BWIN_AUTHORIZED_REST_URL not provisioned'})};
 const hold=await guard(env,'REST',c);if(hold)return {rows:[],health:hold};
 const res=await fetch(c.u.toString(),{headers:c.headers,redirect:'manual',signal:AbortSignal.timeout(12000)});
 if(!res.ok)return {rows:[],health:await denied(env,'REST',c,res)};
 const rows=parseBwinSnapshot(await res.json(),Date.now());
 if(!rows.length)return {rows:[],health:await report(env,'REST','NO_VALID_SNAPSHOT',c.tag,{http_status:res.status,count:0})};
 await stage(env,rows);await observe(env,'BWIN',rows,'AUTHORIZED_REST_SCOPE');
 return {rows,health:await report(env,'REST','REST_STAGING',c.tag,{http_status:res.status,count:rows.length})};
 }catch(e){return {rows:[],health:await report(env,'REST','ERROR',c?.tag||null,{error_code:e?.message==='INVALID_PROVIDER_URL'?'INVALID_PROVIDER_URL':'REST_FETCH_OR_PARSE_FAILED'})};}
}
export function subscriptionCandidates(rows,now){
 return rows.filter(r=>r.source==='BWIN'&&r.status==='CANDIDATE'&&r.kickoffMs>now&&r.kickoffMs<=now+172800000&&/^2:\d+$/.test(r.eventId)&&Number.isSafeInteger(r.providerCursor)&&r.providerCursor>0&&r.providerCursor/1000<=now+5000)
 .slice(0,100).map(r=>({topic:'v2|es|'+r.eventId+'_72_any|grd',since:r.providerCursor}));
}
export async function collectBwinPush(env,rows,stage){
 let c,ws;
 try{
 c=await config(env,'WEBSOCKET');
 if(c.missing)return report(env,'WEBSOCKET','PROVIDER_CONFIG_REQUIRED',null,{network_request:false,reason:'BWIN_AUTHORIZED_WS_URL not provisioned'});
 const hold=await guard(env,'WEBSOCKET',c);if(hold)return hold;
 const u=new URL(c.u);u.protocol='https:';
 const res=await fetch(u.toString(),{headers:c.headers,redirect:'manual',signal:AbortSignal.timeout(12000)});
 if(res.status!==101||!res.webSocket)return denied(env,'WEBSOCKET',c,res);
 ws=res.webSocket;
 const topics=subscriptionCandidates(rows,Date.now());
 const activeIds=new Set(topics.map(t=>t.topic.split('|')[2].split('_')[0]));
 const current=new Map(rows.filter(r=>activeIds.has(r.eventId)).map(r=>[r.eventId+'|'+r.marketId,r]));
 const updates=[],stats={http_status:101,handshake:false,connection_ack:false,subscription_ack:false,topics:topics.length,frames:0,matched_prices:0,changed_prices:0,suspended:0,rejected:0,main_to_live:0};
 let buf='',subscribed=false,closed=false;
 await new Promise(resolve=>{
 const timer=setTimeout(()=>finish('WINDOW_END'),25000);
 function finish(reason){if(closed)return;closed=true;clearTimeout(timer);stats.close_reason=reason;try{ws.close(1000,'Diagnostic complete')}catch{}resolve();}
 function send(o){ws.send(JSON.stringify(o)+RS);}
 function subscribe(){if(subscribed||!stats.handshake||!stats.connection_ack)return;subscribed=true;send({target:'SyncClock',arguments:[],invocationId:'0',type:1});if(topics.length)send({target:'Subscribe',arguments:[{topics}],invocationId:'1',type:1});}
 ws.addEventListener('message',ev=>{
 try{
 if(closed)return;buf+=typeof ev.data==='string'?ev.data:new TextDecoder().decode(ev.data);
 if(buf.length>2000000){finish('FRAME_LIMIT');return;}
 const parts=buf.split(RS);buf=parts.pop();
 for(const part of parts){if(!part.trim())continue;if(++stats.frames>1000){finish('FRAME_LIMIT');return;}
 let x;try{x=JSON.parse(part)}catch{stats.rejected++;continue;}
 if(!stats.handshake&&Object.keys(x).length===0){stats.handshake=true;subscribe();continue;}
 if(x.type===6){send({type:6});continue;}
 if(x.type===3&&x.invocationId==='1'){if(!x.error)stats.subscription_ack=true;else stats.subscription_error=true;continue;}
 const msg=x.arguments?.[0];
 if(msg?.messageType==='ConnectionAck'){stats.connection_ack=true;subscribe();continue;}
 if(msg?.messageType==='MainToLiveUpdate'){stats.main_to_live++;continue;}
 if(msg?.messageType!=='OptionMarketUpdate'||!stats.subscription_ack)continue;
 const key=msg.payload?.fixtureId+'|'+msg.payload?.optionMarket?.id;
 const prev=current.get(key);if(!prev)continue;
 const r=applyBwinMarketUpdate(x,prev,Date.now());
 if(r.status==='SUSPENDED'){current.delete(key);stats.suspended++;continue;}
 if(r.status==='REJECTED'){stats.rejected++;continue;}
 if(r.status==='CHANGED'||r.status==='RECONFIRMED'){stats.matched_prices++;current.set(key,r.row);if(r.status==='CHANGED'){updates.push({...r.row,blocker:'PUSH_CANDIDATE_REQUIRES_REST_RECONCILIATION'});stats.changed_prices++;if(updates.length>=100){finish('CHANGE_LIMIT');return;}}}
 }
 }catch{finish('MESSAGE_ERROR');}
 });
 ws.addEventListener('close',()=>finish('REMOTE_CLOSE'));
 ws.addEventListener('error',()=>finish('SOCKET_ERROR'));
 try{ws.accept();send({protocol:'json',version:1});}catch{finish('HANDSHAKE_SEND_FAILED');}
 });
 if(updates.length)await stage(env,updates);
 return report(env,'WEBSOCKET',stats.matched_prices?'PUSH_STAGING':stats.handshake&&stats.connection_ack?(topics.length?'CONNECTED_NO_MATCHED_PRICE':'CONNECTED_NO_BASELINE'):'HANDSHAKE_UNCONFIRMED',c.tag,stats);
 }catch(e){try{ws?.close()}catch{}return report(env,'WEBSOCKET','ERROR',c?.tag||null,{error_code:e?.message==='INVALID_PROVIDER_URL'?'INVALID_PROVIDER_URL':'WEBSOCKET_CONNECT_OR_STAGE_FAILED'});}
}
