function norm(s){return String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/\b(fc|afc|cf|sc|ssc|ac|as|fk|club)\b/g,'').replace(/[^a-z0-9]/g,'');}
function identityMatch(p,catalog,now){
 const kickoff=p.source==='NESINE'?p.kickoffMs:typeof p.kickoffRaw==='string'&&/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?$/.test(p.kickoffRaw)?Date.parse(p.kickoffRaw+'Z'):p.kickoffMs;
 if(!Number.isSafeInteger(kickoff)||kickoff<=now||kickoff>now+172800000)return null;
 const h=norm(p.home),a=norm(p.away);if(!h||!a||h===a)return null;
 const match=catalog.filter(x=>{if(Date.parse(x.kickoff_utc)!==kickoff)return false;const t=String(x.fixture).split(/\s*·\s*|\s+[—–-]\s+/);return t.length===2&&norm(t[0])===h&&norm(t[1])===a&&(p.source==='ELITBET'||(p.externalMatchId&&String(p.externalMatchId)===String(x.betradar_id)))});
 return match.length===1?{id:match[0].event_id,kickoff,method:p.source==='NESINE'?'BETRADAR_ID_ORDERED_TEAMS_UTC':'UNIQUE_ORDERED_TEAMS_UTC'}:null;
}
function seriesCheck(history,row,link,now){
 if(!history.length||history.length>2000)return null;
 let first=null,last=null,hit=null;
 for(const entry of history){
  let p;try{p=JSON.parse(entry.payload_json)}catch{return null;}
  if(p.source!==row.source||p.eventId!==row.event_id||p.marketId!==row.market_id||p.home!==row.home||p.away!==row.away||p.status!=='CANDIDATE'||String(p.kickoffMs??p.kickoffRaw??'')!==row.kickoff_raw||entry.received_ms!==p.receivedMs||entry.received_ms>=link.kickoff||entry.received_ms>now+5000||last&&entry.received_ms<=last.received_ms)return null;
  if(row.source==='NESINE'&&(p.marketTypeId!==1||!p.externalMatchId||String(p.externalMatchId)!==String(link.provider_id)))return null;
  if(row.source==='ELITBET'&&p.marketKind!=='FT_1X2')return null;
  const q=directTriplet(p);if(!q)return null;
  if(!first)first={received_ms:entry.received_ms,odds:q};
  const i=first.odds[0]>first.odds[2]?0:first.odds[2]>first.odds[0]?2:-1;
  let drop=0,rise=0,progress=0,inverted=false;
  if(i>=0){const j=2-i;drop=100*(1-q[i]/first.odds[i]);rise=100*(q[j]/first.odds[j]-1);inverted=q[i]<q[j];progress=Math.max(0,Math.min(100,drop*2,rise));}
  last={received_ms:entry.received_ms,odds:q,drop,rise,progress,inverted,side:i===0?'HOME':i===2?'AWAY':null};
  if(!hit&&i>=0&&q[i]<=first.odds[i]*0.5&&q[2-i]>=first.odds[2-i]*2&&inverted)hit={...last,first_odds:first.odds,first_seen_ms:first.received_ms,stake_lei:50,odds_at_detection:q[i]};
 }
 if(last.received_ms!==row.received_ms)return null;
 return {first,last,hit};
}
function directTriplet(x){if(!x)return null;let a;if(x.source==='NESINE'){const p=new Map((x.rawOutcomes||[]).map(o=>[o.code,o.price]));a=[p.get(1),p.get(2),p.get(3)];}else if(x.source==='ELITBET')a=[x.p1,x.px,x.p2];else return null;return a.every(n=>typeof n==='number'&&Number.isFinite(n)&&n>1&&n<=1000)?a:null;}

const REST_SOURCE_STATES={NESINE:'REST_1X2_DELTA_PRICE_VERIFIED',ELITBET:'SSE_SUBSCRIPTIONS_REST_1X2_VERIFIED'};
const REST_SEEN_SQL="SELECT c.* FROM direct_collection_current_v1 c JOIN direct_collection_observation_v1 o USING(source) JOIN json_each(o.observed_keys_json) k ON c.event_id=json_extract(k.value,'$[0]') AND c.market_id=json_extract(k.value,'$[1]') AND c.kickoff_raw=json_extract(k.value,'$[2]') WHERE c.source=? LIMIT 300";
const REST_HISTORY_SQL="SELECT h.event_id,h.market_id,h.kickoff_raw,h.received_ms,h.payload_json FROM direct_collection_changes_v1 h JOIN direct_collection_observation_v1 o USING(source) JOIN json_each(o.observed_keys_json) k ON h.event_id=json_extract(k.value,'$[0]') AND h.market_id=json_extract(k.value,'$[1]') AND h.kickoff_raw=json_extract(k.value,'$[2]') WHERE h.source=? ORDER BY h.event_id,h.market_id,h.kickoff_raw,h.received_ms LIMIT 15001";
const restKey=r=>JSON.stringify([r.event_id,r.market_id,r.kickoff_raw]);
async function syncDirectRest(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const catalog=(await env.DB.prepare("SELECT e.event_id,e.fixture,e.kickoff_utc,e.betradar_id FROM event_catalog e WHERE e.sport_id=5 AND julianday(e.kickoff_utc)>julianday('now') AND julianday(e.kickoff_utc)<=julianday('now','+2 days') AND NOT EXISTS(SELECT 1 FROM match_results m WHERE m.event_id=e.event_id AND m.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED','STARTED','LIVE')) AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 k WHERE k.event_id=e.event_id AND k.status='QUARANTINED') LIMIT 3000").all()).results||[];
 for(const source of ['NESINE','ELITBET']){
  const control=await db.prepare("SELECT s.permission_state,s.validation_state,c.collector_enabled,o.received_ms,d.status diagnostic_status FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) JOIN direct_collection_observation_v1 o USING(source) JOIN direct_diagnostic_runs_v1 d USING(source) WHERE s.source=?").bind(source).first();
  if(control?.permission_state!=='APPROVED'||control.validation_state!==REST_SOURCE_STATES[source]||control.collector_enabled!==1||control.diagnostic_status!=='REST_STAGING'||!Number.isSafeInteger(control.received_ms)||control.received_ms>now+5000||now-control.received_ms>360000)continue;
  const old=await db.prepare("SELECT observed_ms FROM direct_rest_pipeline_state_v1 WHERE source=?").bind(source).first();
  if(old&&old.observed_ms>=control.received_ms)continue;
  const rows=(await db.prepare(REST_SEEN_SQL).bind(source).all()).results||[];
  const history=(await db.prepare(REST_HISTORY_SQL).bind(source).all()).results||[];
  if(history.length>=15001)throw Error('REST_HISTORY_LIMIT');
  const grouped=new Map();for(const h of history){const k=restKey(h);if(!grouped.has(k))grouped.set(k,[]);grouped.get(k).push(h);}
  const checked=[];
  for(const row of rows){
   let p;try{p=JSON.parse(row.payload_json)}catch{continue}
   const link=identityMatch(p,catalog,now);if(!link)continue;
   link.provider_id=p.externalMatchId;
   const series=seriesCheck(grouped.get(restKey(row))||[],row,link,now);if(!series)continue;
   if(series.last.received_ms>control.received_ms||series.first.received_ms>series.last.received_ms)continue;
   checked.push({row,link,series,p});
  }
  const unique=checked.filter(a=>checked.filter(b=>b.link.id===a.link.id||b.row.event_id===a.row.event_id).length===1);
  let writes=0,hitCount=0;
  for(let i=0;i<unique.length;i+=20){
   const statements=[];
   for(const {row,link,series,p} of unique.slice(i,i+20)){
    const payload={transport:'REST_SNAPSHOT',identity_method:link.method,kickoff_raw:row.kickoff_raw,league:p.league||null,country:p.country||p.countryCode||null,first_odds:series.first.odds,first_seen_ms:series.first.received_ms,odds:series.last.odds,drop:series.last.drop,rise:series.last.rise,progress:series.last.progress,inverted:series.last.inverted,side:series.last.side,observed_ms:control.received_ms};
    statements.push(db.prepare("INSERT INTO direct_rest_current_v1 VALUES(?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(source,event_id,kickoff_ms) DO UPDATE SET observed_ms=excluded.observed_ms,changed_ms=excluded.changed_ms,payload_json=excluded.payload_json WHERE excluded.observed_ms>direct_rest_current_v1.observed_ms AND excluded.changed_ms>=direct_rest_current_v1.changed_ms AND excluded.market_id=direct_rest_current_v1.market_id AND excluded.sb_event_id=direct_rest_current_v1.sb_event_id AND excluded.home=direct_rest_current_v1.home AND excluded.away=direct_rest_current_v1.away AND excluded.baseline_ms=direct_rest_current_v1.baseline_ms").bind(source,row.event_id,row.market_id,link.kickoff,link.id,row.home,row.away,series.first.received_ms,control.received_ms,series.last.received_ms,JSON.stringify(payload)));
    if(series.hit){
     const hit={...series.hit,transport:'REST_SNAPSHOT',identity_method:link.method,kickoff_raw:row.kickoff_raw,league:p.league||null};
     statements.push(db.prepare("INSERT OR IGNORE INTO direct_rest_hits_v1(source,event_id,market_id,kickoff_ms,sb_event_id,detected_ms,home,away,payload_json) SELECT ?,?,?,?,?,?,?,?,? WHERE EXISTS(SELECT 1 FROM direct_rest_current_v1 WHERE source=? AND event_id=? AND kickoff_ms=? AND market_id=? AND sb_event_id=? AND observed_ms=? AND baseline_ms=?)").bind(source,row.event_id,row.market_id,link.kickoff,link.id,series.hit.received_ms,row.home,row.away,JSON.stringify(hit),source,row.event_id,link.kickoff,row.market_id,link.id,control.received_ms,series.first.received_ms));
    }
   }
   if(statements.length){const res=await db.batch(statements);writes+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}
  }
  await db.prepare("INSERT INTO direct_rest_pipeline_state_v1 VALUES(?,?,?,?,?) ON CONFLICT(source) DO UPDATE SET observed_ms=excluded.observed_ms,processed_ms=excluded.processed_ms,status=excluded.status,detail_json=excluded.detail_json WHERE excluded.observed_ms>direct_rest_pipeline_state_v1.observed_ms").bind(source,control.received_ms,now,'REST_VERIFIED_SUBSET',JSON.stringify({input:rows.length,matched:unique.length,rejected:rows.length-unique.length,writes,coverage:'IDENTITY_VERIFIED_SUBSET',push_verified:false})).run();
 }
 // Settle only final regulation time, matching event and kickoff, with coherent score and confirmed 1X2 market.
 const pending=(await db.prepare("SELECT * FROM direct_rest_hits_v1 WHERE settlement='PENDING' AND kickoff_ms<? ORDER BY kickoff_ms LIMIT 100").bind(now).all()).results||[];
 for(const h of pending){
  const r=await env.DB.prepare("SELECT event_status,period_status,home_score,away_score,winner_1x2,result_source,verified,kickoff_utc,checked_utc FROM match_results WHERE event_id=?").bind(h.sb_event_id).first();
  if(!r||r.verified!==1||r.event_status!=='FINISHED'||r.period_status!=='FIN'||r.result_source!=='Superbet 547 settlement'||Date.parse(r.kickoff_utc)!==h.kickoff_ms||!Number.isInteger(r.home_score)||!Number.isInteger(r.away_score)||r.home_score<0||r.away_score<0)continue;
  const expected=r.home_score>r.away_score?'1':r.home_score<r.away_score?'2':'X';if(r.winner_1x2!==expected)continue;
  const hit=JSON.parse(h.payload_json),win=(hit.side==='HOME'?'1':'2')===expected;
  await db.prepare("UPDATE direct_rest_hits_v1 SET settlement=?,settled_ms=?,result_json=? WHERE source=? AND event_id=? AND kickoff_ms=? AND settlement='PENDING'").bind(win?'WIN':'LOSS',now,JSON.stringify({score:[r.home_score,r.away_score],winner_1x2:expected,source:r.result_source,checked_utc:r.checked_utc}),h.source,h.event_id,h.kickoff_ms).run();
 }
}
async function restPipelineOverview(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const state=(await db.prepare("SELECT source,observed_ms,processed_ms,status,detail_json FROM direct_rest_pipeline_state_v1 ORDER BY source").all()).results||[];
 const raw=(await db.prepare("SELECT r.* FROM direct_rest_current_v1 r JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_collection_observation_v1 o USING(source) JOIN direct_diagnostic_runs_v1 d USING(source) WHERE r.kickoff_ms>? AND r.kickoff_ms<=? AND r.observed_ms>=? AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND d.status='REST_STAGING' AND (r.source='ELITBET' OR r.observed_ms=o.received_ms) ORDER BY r.observed_ms DESC LIMIT 300").bind(now,now+172800000,now-360000).all()).results||[];
 const hits=(await db.prepare("SELECT * FROM direct_rest_hits_v1 ORDER BY detected_ms DESC LIMIT 100").all()).results||[];

 const pendingLive=hits.filter(r=>r.settlement==='PENDING'&&r.kickoff_ms<=now&&r.kickoff_ms>=now-14400000);
 let liveRows=[];
 if(pendingLive.length){
  const ids=JSON.stringify([...new Set(pendingLive.map(r=>r.sb_event_id))]);
  try{liveRows=(await env.DB.prepare("SELECT event_id,kickoff_utc,captured_utc,period,minute,home_score,away_score FROM live_snapshots WHERE event_id IN (SELECT value FROM json_each(?)) AND julianday(captured_utc)>=julianday('now','-3 minutes') ORDER BY captured_utc DESC LIMIT 1000").bind(ids).all()).results||[];}catch(e){console.error('direct_live_score_read',String(e).slice(0,200));}
 }
 const liveFor=r=>{
  const l=liveRows.find(x=>x.event_id===r.sb_event_id&&Date.parse(x.kickoff_utc)===r.kickoff_ms&&Date.parse(x.captured_utc)>=r.kickoff_ms&&now-Date.parse(x.captured_utc)>=-5000&&now-Date.parse(x.captured_utc)<=120000&&['R1','R2','HT','1H','2H'].includes(x.period)&&Number.isInteger(x.home_score)&&x.home_score>=0&&Number.isInteger(x.away_score)&&x.away_score>=0);
  return l?{score:[l.home_score,l.away_score],minute:l.minute,period:l.period,observed_ms:Date.parse(l.captured_utc),source:'Superbet matched live'}:null;
 };

 const sbRank=(await env.DB.prepare("SELECT event_id,fixture,kickoff_utc,current1,currentx,current2,current_utc,confirmed_utc,current_progress progress FROM sb_market_universe_current_v1 ORDER BY current_progress DESC,event_id LIMIT 3000").all()).results||[];
 const sbTop=new Map(sbRank.slice(0,3).map((r,i)=>[r.event_id,i+1]));
 const sources=['NESINE','ELITBET'].map(source=>{
  const rows=raw.filter(r=>r.source===source).map(r=>{const p=JSON.parse(r.payload_json);return {...p,progress:Math.max(0,Math.min(100,p.drop*2,p.rise)),kickoff_raw:p.kickoff_raw||(source==='NESINE'?String(r.kickoff_ms):new Date(r.kickoff_ms).toISOString().replace(/\.000Z$/,'').replace(/Z$/,'')),source,event_id:r.event_id,market_id:r.market_id,sb_event_id:r.sb_event_id,home:r.home,away:r.away,kickoff_ms:r.kickoff_ms,last_change_ms:r.changed_ms};}).sort((a,b)=>b.progress-a.progress||Number(a.event_id)-Number(b.event_id));
  const top3=rows.slice(0,3).map((r,i)=>({...r,rank:i+1}));
  const det=hits.filter(r=>r.source===source).map(r=>({...JSON.parse(r.payload_json),source,event_id:r.event_id,market_id:r.market_id,sb_event_id:r.sb_event_id,kickoff_ms:r.kickoff_ms,detected_ms:r.detected_ms,home:r.home,away:r.away,settlement:r.settlement,settled_ms:r.settled_ms,result:r.result_json?JSON.parse(r.result_json):null,live:r.settlement==='PENDING'?liveFor(r):null,currently_extreme:rows.some(x=>x.event_id===r.event_id&&x.market_id===r.market_id&&x.kickoff_ms===r.kickoff_ms&&x.inverted&&x.drop>=50&&x.rise>=100),alert_eligible:r.settlement==='PENDING'&&r.kickoff_ms>now&&now-r.detected_ms>=0&&now-r.detected_ms<=360000&&state.some(h=>h.source===source&&h.status==='REST_VERIFIED_SUBSET'&&now-h.processed_ms>=0&&now-h.processed_ms<=360000)}));
  const h=state.find(x=>x.source===source);
  return {source,transport:'REST_SNAPSHOT',status:h?.status||'NOT_PROCESSED',last_processed_ms:h?.processed_ms||null,coverage:h?JSON.parse(h.detail_json):null,ranked_count:rows.length,top3,rows,detections:det};
 });
 const pairs=[];
 const ids=new Map();
 for(const a of sources)for(const r of a.rows)if(a.top3.some(t=>t.event_id===r.event_id)||sbTop.has(r.sb_event_id))ids.set(r.sb_event_id+'|'+r.kickoff_ms,r);
 for(const r of ids.values()){
  const providers=[];
  for(const a of sources){
   const q=a.rows.find(x=>x.sb_event_id===r.sb_event_id&&x.kickoff_ms===r.kickoff_ms);
   if(q){const rank=a.top3.find(x=>x.event_id===q.event_id)?.rank??null;providers.push({source:a.source,rank,odds:q.odds,observed_ms:q.observed_ms});}
  }
  const s=sbRank.find(x=>x.event_id===r.sb_event_id&&Date.parse(x.kickoff_utc)===r.kickoff_ms);
  if(s)providers.unshift({source:'SUPERBET',rank:sbTop.get(s.event_id)||null,odds:[s.current1,s.currentx,s.current2],observed_ms:Date.parse(s.confirmed_utc)});
  if(providers.length<2)continue;
  pairs.push({sb_event_id:r.sb_event_id,kickoff_ms:r.kickoff_ms,home:r.home,away:r.away,providers,common_top3:providers.filter(p=>p.rank!==null).length>=2});
 }
 pairs.sort((a,b)=>Number(b.common_top3)-Number(a.common_top3)||a.kickoff_ms-b.kickoff_ms);
 return {ok:true,now_ms:now,push_verified:false,sources,pairs};
}

export {syncDirectRest,restPipelineOverview,identityMatch,seriesCheck};
