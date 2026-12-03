// Diagnostic forecasts only. No imports from slip writers or FCM, and no alert-triggering writes.
const M=60000, DAY=86400000;
const utc=t=>new Date(t).toISOString();
const values=['1','X','2'];
const all=(db,sql,...a)=>db.prepare(sql).bind(...a).all().then(r=>r.results||[]);
const one=(db,sql,...a)=>db.prepare(sql).bind(...a).first();
const norm=p=>{const s=p.reduce((x,v)=>x+v,0);return p.map(n=>n/s);};
function valid(q,ko,decision){
 const qko=Date.parse(q?.kickoff_utc),at=Date.parse(q?.captured_utc),age=decision-at;
 const a=[q?.p1,q?.px,q?.p2];
 if(qko!==ko||!Number.isFinite(age)||age<0||age>15*M||!a.every(v=>Number.isFinite(v)&&v>1&&v<=300))return null;
 const odds=a.map(v=>1/v),sum=odds.reduce((s,n)=>s+n,0);
 return sum>=0.98&&sum<=1.30?norm(odds):null;
}
export function shadowForecast(a,b,ko,now){
 const t=ko-30*M;
 if(!Number.isFinite(t)||now<t||now>t+8*M||now>=ko)return null;
 const older=valid(a,ko,ko-60*M),market=valid(b,ko,t);
 if(!older||!market)return {state:'PAIR_MISSING'};
 if(typeof a.event_offer_status!=='string'||!a.event_offer_status.trim()||a.event_offer_status!==b.event_offer_status)return {state:'OFFER_MISMATCH'};
 return {state:'ELIGIBLE',olderUtc:a.captured_utc,marketUtc:b.captured_utc,market,
   continuation:norm(market.map((v,i)=>v*Math.sqrt(v/older[i]))),
   reversal:norm(market.map((v,i)=>v/Math.sqrt(v/older[i])))};
}
const findQuote="SELECT kickoff_utc,captured_utc,event_offer_status,p1,px,p2 FROM quote_snapshots INDEXED BY idx_quotes_event_time WHERE event_id=? AND captured_utc<=? ORDER BY captured_utc DESC LIMIT 1";
const calcScore=(p,i)=>[p.reduce((s,n,j)=>s+(n-(i===j?1:0))**2,0),-Math.log(p[i])];
async function capture(l,d,at,slot,starts){
 if(at<slot||at>slot+3*M)return 0;
 const midnight=new Date(at);midnight.setUTCHours(0,0,0,0);
 const used=await one(l,'SELECT count(*) n FROM orion_market_shadow_v1 WHERE recorded_utc>=? AND recorded_utc<?',midnight.toISOString(),utc(midnight.getTime()+DAY));
 const left=96-Number(used?.n||0);if(left<=0)return 0;
 const fs=await all(d,'SELECT event_id,kickoff_utc,first_seen_utc FROM event_catalog INDEXED BY idx_catalog_ko WHERE kickoff_utc>? AND kickoff_utc<=? AND sport_id=5 ORDER BY kickoff_utc,event_id LIMIT ?',utc(slot+25*M),utc(slot+30*M),Math.min(16,left));
 const pending=[];
 for(const f of fs){
  const k=Date.parse(f.kickoff_utc),first=Date.parse(f.first_seen_utc);
  if(!Number.isFinite(first)||first>k-30*M||k-30*M<starts||!Number.isSafeInteger(f.event_id))continue;
  const [a,b]=await Promise.all([one(d,findQuote,f.event_id,utc(k-60*M)),one(d,findQuote,f.event_id,utc(k-30*M))]);
  const x=shadowForecast(a,b,k,at);if(!x)continue;
  pending.push(l.prepare('INSERT OR IGNORE INTO orion_market_shadow_v1(event_id,kickoff_utc,recorded_utc,decision_utc,earlier_utc,market_utc,state,market_json,continuation_json,reversal_json) VALUES(?,?,?,?,?,?,?,?,?,?)')
    .bind(f.event_id,utc(k),utc(at),utc(k-30*M),x.olderUtc??null,x.marketUtc??null,x.state,x.market?JSON.stringify(x.market):null,x.continuation?JSON.stringify(x.continuation):null,x.reversal?JSON.stringify(x.reversal):null));
 }
 if(!pending.length)return 0;
 return (await l.batch(pending)).reduce((n,r)=>n+Number(r.meta?.changes>0),0);
}
async function settle(l,d,at){
 const remaining=await all(l,"SELECT a.event_id,a.market_json,a.continuation_json,a.reversal_json FROM orion_market_shadow_v1 a LEFT JOIN orion_market_shadow_outcome_v1 b ON b.event_id=a.event_id WHERE a.state='ELIGIBLE' AND a.kickoff_utc>=? AND a.kickoff_utc<=? AND b.event_id IS NULL ORDER BY a.kickoff_utc DESC LIMIT 48",utc(at-7*DAY),utc(at-95*M));
 if(!remaining.length)return 0;
 const results=await all(d,"SELECT m.event_id,m.winner_1x2 winner FROM match_results m JOIN settlements s ON s.event_id=m.event_id AND s.winner=m.winner_1x2 WHERE m.event_id IN ("+remaining.map(()=>'?').join(',')+") AND m.verified=1 AND m.event_status='FINISHED' AND m.period_status='FIN' AND m.winner_1x2 IN ('1','X','2')",...remaining.map(r=>r.event_id));
 const map=new Map(results.map(x=>[x.event_id,values.indexOf(x.winner)])),writes=[];
 for(const x of remaining){
  const i=map.get(x.event_id);if(i===undefined||i<0)continue;
  const s=['market_json','continuation_json','reversal_json'].map(k=>calcScore(JSON.parse(x[k]),i));
  writes.push(l.prepare('INSERT OR IGNORE INTO orion_market_shadow_outcome_v1 VALUES(?,?,?,?,?,?,?,?,?)').bind(x.event_id,values[i],utc(at),...s.map(v=>v[0]),...s.map(v=>v[1])));
 }
 return writes.length?(await l.batch(writes)).reduce((n,r)=>n+Number(r.meta?.changes>0),0):0;
}
export async function runMarketShadow(env,at,slot){
 const l=env.ORION_DB,d=env.RADAR_DB;
 const c=await one(l,'SELECT starts_utc,capture_ends_utc,end_grace_utc FROM orion_market_shadow_control_v1 WHERE id=1');
 const start=Date.parse(c?.starts_utc),end=Date.parse(c?.capture_ends_utc),grace=Date.parse(c?.end_grace_utc);
 if(!Number.isFinite(start)||!Number.isFinite(end)||!Number.isFinite(grace)||at<start||at>=grace)return {state:'OFF'};
 const captured=at<end?await capture(l,d,at,slot,start):0;
 const settled=new Date(slot).getUTCMinutes()===0?await settle(l,d,at):0;
 return {state:at<end?'RUNNING':'SETTLEMENT_ONLY',captured,settled};
}