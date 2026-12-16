// Sneak Peek Research Lab v1 — isolated, retrospective, no provider calls or betting actions.
const SOURCES=['SUPERBET','NESINE','ELITBET'], H=[5,15,30], MIN_MOVE=.02, MINUTE=60000;
const valid=q=>Array.isArray(q)&&q.length===3&&q.every(x=>typeof x==='number'&&Number.isFinite(x)&&x>1&&x<=1000);
const normalized=q=>{const x=q.map(v=>1/v),sum=x.reduce((a,b)=>a+b,0);return x.map(v=>v/sum)};
const fresh=(t,now,max=120000)=>Number.isFinite(t)&&t>0&&t<=now+5000&&now-t<=max;
const key=(id,ko)=>String(id)+'|'+String(ko);
const asMs=t=>Date.parse(t);
const group=(m,k)=>{if(!m.has(k))m.set(k,{source:k.split('|')[0],target:k.split('|')[1],selection:k.split('|')[2],horizon_min:Number(k.split('|')[3]),cohort:k.split('|')[4],same:0,opposite:0,flat:0,simultaneous:0,uncertain:0});return m.get(k)};
function evaluate(samples,kickoff){
 const map=new Map(),used=new Set(),counts=new Map();
 for(const s of samples){if(s.slot_ms>=kickoff)continue;let x;try{x=JSON.parse(s.providers_json)}catch{continue}if(!Array.isArray(x.providers))continue;map.set(s.slot_ms,{at:x.sampled_ms,p:new Map(x.providers.filter(p=>SOURCES.includes(p.source)&&valid(p.odds)).map(p=>[p.source,p]))});}
 const slots=[...map.keys()].sort((a,b)=>a-b);
 for(const t of slots){const a=map.get(t-MINUTE),b=map.get(t);if(!a||!b)continue;
 for(const src of SOURCES){const x=a.p.get(src),y=b.p.get(src);if(!x||!y||!fresh(x.observed_ms,a.at)||!fresh(y.observed_ms,b.at)||!Number.isFinite(y.changed_ms)||y.changed_ms<=x.changed_ms||y.changed_ms>y.observed_ms+5000)continue;
 const old=normalized(x.odds),cur=normalized(y.odds);
 for(const dst of SOURCES){if(dst===src)continue;const u=a.p.get(dst),v=b.p.get(dst);if(!u||!v||!fresh(u.observed_ms,a.at)||!fresh(v.observed_ms,b.at))continue;
 const pp=normalized(u.odds),qq=normalized(v.odds);
 const rankCount=[...b.p.values()].filter(z=>Number.isInteger(z.rank)&&z.rank>=1&&z.rank<=3).length;
 const cohort=rankCount>=2?'COMMON_TOP3':rankCount===1?'ONE_TOP3':'OUTSIDE_TOP3';
 for(let i=0;i<3;i++){const move=cur[i]-old[i];if(Math.abs(move)<MIN_MOVE)continue;
 for(const h of H){const end=t+h*MINUTE;if(end>=kickoff)continue;const unique=[src,dst,i,h].join('|');if(used.has(unique))continue;
 const g=group(counts,[src,dst,['1','X','2'][i],h,cohort].join('|'));
 // Both feeds must be observed in order; an outdated target is not evidence of lag.
 if(Math.abs(qq[i]-pp[i])>=MIN_MOVE){g.simultaneous++;used.add(unique);continue;}
 if(v.observed_ms<y.changed_ms){g.uncertain++;used.add(unique);continue;}
 const c=map.get(end),w=c?.p.get(dst);
 if(!w||!fresh(w.observed_ms,c.at)||w.observed_ms<=v.observed_ms){g.uncertain++;used.add(unique);continue;}
 const change=normalized(w.odds)[i]-qq[i];
 if(Math.abs(change)<MIN_MOVE)g.flat++;else if(Math.sign(change)===Math.sign(move))g.same++;else g.opposite++;
 used.add(unique);
 }
 }
 }
 }
 }
 return [...counts.values()];
}
async function archive(env,slot,now){
 const db=env.DIRECT_DB,sb=env.DB;
 const feed=await sb.prepare("SELECT checked_utc,status FROM quote_feed_coverage_v1 WHERE id=1").first();
 if(feed?.status!=='OK'||!fresh(asMs(feed.checked_utc),now,180000))return {status:'SUPERBET_UNVERIFIED',pairs:0};
 const sbRows=(await sb.prepare("SELECT event_id,fixture,kickoff_utc,current1,currentx,current2,current_utc,confirmed_utc,current_progress progress FROM sb_market_universe_current_v1 ORDER BY current_progress DESC,event_id LIMIT 3001").all()).results||[];
 if(sbRows.length>3000)return {status:'SB_RANK_LIMIT',pairs:0};
 const sbMap=new Map();
 for(let i=0;i<sbRows.length;i++){const r=sbRows[i],ko=asMs(r.kickoff_utc),odds=[r.current1,r.currentx,r.current2],obs=asMs(r.confirmed_utc),ch=asMs(r.current_utc);if(ko<=now||ko>now+172800000||!valid(odds)||!fresh(obs,now,180000)||!Number.isFinite(ch)||ch>obs+5000)continue;const k=key(r.event_id,ko);if(sbMap.has(k)){sbMap.set(k,null);continue;}sbMap.set(k,{id:r.event_id,ko,fixture:r.fixture,providers:[{source:'SUPERBET',odds,rank:i<3?i+1:null,observed_ms:obs,changed_ms:ch}]});}
 const raw=(await db.prepare("SELECT r.* FROM direct_rest_current_v1 r JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_collection_observation_v1 o USING(source) JOIN direct_diagnostic_runs_v1 d USING(source) WHERE r.kickoff_ms>? AND r.kickoff_ms<=? AND r.observed_ms>=? AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND d.status='REST_STAGING' AND (r.source='ELITBET' OR r.observed_ms=o.received_ms) ORDER BY r.observed_ms DESC LIMIT 301").bind(now,now+172800000,now-360000).all()).results||[];
 if(raw.length>300)return {status:'DIRECT_RANK_LIMIT',pairs:0};
 for(const source of ['NESINE','ELITBET']){
  const rows=[];for(const r of raw.filter(x=>x.source===source)){let p;try{p=JSON.parse(r.payload_json)}catch{continue}if(!valid(p.odds)||!Number.isFinite(p.drop)||!Number.isFinite(p.rise))continue;rows.push({r,p,progress:Math.max(0,Math.min(100,p.drop*2,p.rise))});}
  rows.sort((a,b)=>b.progress-a.progress||Number(a.r.event_id)-Number(b.r.event_id));
  for(let i=0;i<rows.length;i++){const {r,p}=rows[i],m=sbMap.get(key(r.sb_event_id,r.kickoff_ms));if(!m||!fresh(r.observed_ms,now,360000)||r.changed_ms>r.observed_ms||m.providers.some(z=>z.source===source))continue;m.providers.push({source,odds:p.odds,rank:i<3?i+1:null,observed_ms:r.observed_ms,changed_ms:r.changed_ms});}
 }
 const pairs=[...sbMap.values()].filter(x=>x&&x.providers.length>=2);
 const statements=[];
 for(const m of pairs){statements.push(db.prepare("INSERT OR IGNORE INTO sneak_research_samples_v1(slot_ms,sb_event_id,kickoff_ms,fixture,providers_json) VALUES(?,?,?,?,?)").bind(slot,m.id,m.ko,m.fixture,JSON.stringify({sampled_ms:now,providers:m.providers})),db.prepare("INSERT INTO sneak_research_matches_v1(sb_event_id,kickoff_ms,fixture,first_ms,last_ms) VALUES(?,?,?,?,?) ON CONFLICT(sb_event_id,kickoff_ms) DO UPDATE SET last_ms=max(last_ms,excluded.last_ms)").bind(m.id,m.ko,m.fixture,slot,slot));}
 for(let i=0;i<statements.length;i+=40)await db.batch(statements.slice(i,i+40));
 return {status:'OK',pairs:pairs.length,sb_ranked:sbRows.length,direct_ranked:raw.length};
}
async function finalize(env,now){
 const d=env.DIRECT_DB;
 const due=(await d.prepare("SELECT m.* FROM sneak_research_matches_v1 m LEFT JOIN sneak_research_results_v1 r USING(sb_event_id,kickoff_ms) WHERE m.kickoff_ms<=? AND r.sb_event_id IS NULL ORDER BY m.kickoff_ms LIMIT 24").bind(now-7200000).all()).results||[];
 for(const m of due){
  const final=await env.DB.prepare("SELECT event_status,period_status,verified,home_score,away_score,kickoff_utc FROM match_results WHERE event_id=?").bind(m.sb_event_id).first();
  const verified=final?.event_status==='FINISHED'&&final.period_status==='FIN'&&final.verified===1&&asMs(final.kickoff_utc)===m.kickoff_ms&&Number.isInteger(final.home_score)&&Number.isInteger(final.away_score)&&final.home_score>=0&&final.away_score>=0;
  if(!verified&&now-m.kickoff_ms<86400000)continue;
  const rows=(await d.prepare("SELECT slot_ms,providers_json FROM sneak_research_samples_v1 WHERE sb_event_id=? AND kickoff_ms=? AND slot_ms<? ORDER BY slot_ms LIMIT 2881").bind(m.sb_event_id,m.kickoff_ms,m.kickoff_ms).all()).results||[];
  if(rows.length>2880)throw Error('sample limit exceeded');
  const result={fixture:m.fixture,samples:rows.length,groups:evaluate(rows,m.kickoff_ms),final_score:verified?[final.home_score,final.away_score]:null};
  await d.prepare("INSERT OR IGNORE INTO sneak_research_results_v1 VALUES(?,?,?,?)").bind(m.sb_event_id,m.kickoff_ms,now,JSON.stringify(result)).run();
 }
}
async function summarize(env,now,archiveStatus){
 const d=env.DIRECT_DB;
 const inventory=await d.prepare("SELECT COUNT(*) matches,COALESCE(MAX(last_ms),0) last_sample_ms FROM sneak_research_matches_v1").first();
 const results=(await d.prepare("SELECT payload_json FROM sneak_research_results_v1 WHERE completed_ms>=? ORDER BY completed_ms DESC LIMIT 5001").bind(now-7*86400000).all()).results||[];
 if(results.length>5000)throw Error('summary limit exceeded');
 const totals=new Map();let samples=0,withScore=0;
 for(const row of results){const r=JSON.parse(row.payload_json);samples+=r.samples;if(r.final_score)withScore++;for(const x of r.groups){const g=group(totals,[x.source,x.target,x.selection,x.horizon_min,x.cohort].join('|'));for(const f of ['same','opposite','flat','simultaneous','uncertain'])g[f]+=x[f];}}
 const payload={version:'1.0.0',status:archiveStatus.status,updated_ms:now,cadence_sec:60,window_days:7,min_move_pp:2,inventory:Number(inventory?.matches||0),last_sample_ms:Number(inventory?.last_sample_ms||0),current_pairs:archiveStatus.pairs,completed_matches:results.length,completed_with_score:withScore,completed_samples:samples,groups:[...totals.values()],note:'Retrospectiv; ordine observata la colectare, nu timp dovedit al operatorului. Fara predictii sau semnale live.'};
 await d.prepare("INSERT INTO sneak_research_state_v1 VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET updated_ms=excluded.updated_ms,payload_json=excluded.payload_json WHERE excluded.updated_ms>sneak_research_state_v1.updated_ms").bind(now,JSON.stringify(payload)).run();
}
async function run(env,scheduledTime){
 const now=Date.now(),slot=Math.floor(scheduledTime/MINUTE)*MINUTE;
 if(now-slot<0||now-slot>90000)return;
 const archiveStatus=await archive(env,slot,now);
 if(Math.floor(slot/MINUTE)%5===0)await finalize(env,now);
 await summarize(env,now,archiveStatus);
 if(Math.floor(slot/MINUTE)%60===0){
 await env.DIRECT_DB.prepare("DELETE FROM sneak_research_samples_v1 WHERE slot_ms<? AND EXISTS(SELECT 1 FROM sneak_research_results_v1 r WHERE r.sb_event_id=sneak_research_samples_v1.sb_event_id AND r.kickoff_ms=sneak_research_samples_v1.kickoff_ms)").bind(now-7*86400000).run();
 }
}
export {evaluate};
export default {async fetch(){return new Response('Not found',{status:404})},async scheduled(event,env,ctx){ctx.waitUntil(run(env,event.scheduledTime));}};
