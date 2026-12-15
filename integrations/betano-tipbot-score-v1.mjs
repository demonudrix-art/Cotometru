// Independent result reconciliation; never settles a real wager.
// The regular-time 1X2 winner is sourced from the verified Superbet result market.
const norm=v=>String(v||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[^a-z0-9]+/g," ").trim().replace(/ (z|f|women|feminin|feminine)$/," women");
const teams=v=>String(v||"").split(/\s*[·–—]\s*|\s+-\s+/);
const stamp=t=>new Date(t).toISOString();
const validScore=v=>typeof v==="number"&&Number.isInteger(v)&&v>=0&&v<=99;
export async function sync(env){
 const db=env.DB,sb=env.SB_READ,now=Date.now(),utc=stamp(now);
 await db.prepare("CREATE TABLE IF NOT EXISTS betano_tipbot_score_v1(event_id TEXT NOT NULL,kickoff_utc TEXT NOT NULL,sb_event_id TEXT NOT NULL,score_status TEXT NOT NULL,home_score INTEGER,away_score INTEGER,minute INTEGER,period TEXT,score_utc TEXT,verified_winner TEXT,result_source TEXT,checked_utc TEXT NOT NULL,PRIMARY KEY(event_id,kickoff_utc))").run();
 const rows=(await db.prepare("SELECT s.event_id,s.kickoff_utc,s.home,s.away FROM betano_tipbot_shadow_state_v2 s WHERE s.kickoff_utc BETWEEN ? AND ? OR EXISTS(SELECT 1 FROM betano_tipbot_detector_hits_v1 h WHERE h.event_id=s.event_id AND h.kickoff_utc=s.kickoff_utc) ORDER BY s.kickoff_utc DESC LIMIT 300").bind(stamp(now-48*3600000),stamp(now+48*3600000)).all()).results;
 let matched=0,live=0,final=0,ambiguous=0,unmatched=0;const writes=[];
 const times=[...new Set(rows.map(r=>Date.parse(r.kickoff_utc)).filter(Number.isFinite))];
 let catalog=[];
 for(let i=0;i<times.length;i+=40){const ts=times.slice(i,i+40).flatMap(t=>[stamp(t),stamp(t).replace(".000Z","Z")]);catalog.push(...(await sb.prepare("SELECT c.event_id,c.fixture,c.kickoff_utc,c.betradar_id,c.fixture_uuid FROM event_catalog c WHERE c.sport_id=5 AND c.kickoff_utc IN ("+ts.map(()=>"?").join(",")+") AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 q WHERE q.event_id=c.event_id AND q.status='QUARANTINED')").bind(...ts).all()).results);}
 const pairs=[];
 for(const r of rows){const a=catalog.filter(c=>{const t=teams(c.fixture);return t.length===2&&Date.parse(c.kickoff_utc)===Date.parse(r.kickoff_utc)&&norm(t[0])===norm(r.home)&&norm(t[1])===norm(r.away)});if(a.length!==1){a.length?ambiguous++:unmatched++;continue;}const c=a[0];const reverse=rows.filter(b=>Date.parse(b.kickoff_utc)===Date.parse(r.kickoff_utc)&&norm(b.home)===norm(r.home)&&norm(b.away)===norm(r.away));if(reverse.length!==1){ambiguous++;continue;}pairs.push({r,c});}
 const ids=[...new Set(pairs.map(p=>p.c.event_id))],lmap=new Map(),fmap=new Map();
 for(let i=0;i<ids.length;i+=50){const group=ids.slice(i,i+50),q=group.map(()=>"?").join(",");const a=await sb.batch([sb.prepare("SELECT event_id,last_json,captured_utc FROM live_state WHERE event_id IN ("+q+")").bind(...group),sb.prepare("SELECT event_id,kickoff_utc,betradar_id,fixture_uuid,checked_utc,event_status,period_status,home_score,away_score,winner_1x2,verified,result_source FROM match_results WHERE event_id IN ("+q+")").bind(...group)]);for(const x of a[0].results)lmap.set(String(x.event_id),x);for(const x of a[1].results)fmap.set(String(x.event_id),x);}
 for(const {r,c} of pairs){
  matched++;const ko=Date.parse(r.kickoff_utc),l=lmap.get(String(c.event_id)),f=fmap.get(String(c.event_id));let status=ko>now?"SCHEDULED":"UNVERIFIED",h=null,a=null,minute=null,period=null,at=null,winner=null,source=null;
  // Do not infer settlement from a scoreboard, extra-time score, or an unverified outcome.
  if(f&&f.verified===1&&f.event_status==="FINISHED"&&Date.parse(f.kickoff_utc)===ko&&String(f.betradar_id||"")===String(c.betradar_id||"")&&String(f.fixture_uuid||"")===String(c.fixture_uuid||"")&&["1","X","2"].includes(f.winner_1x2)&&/547/.test(String(f.result_source||""))&&Date.parse(f.checked_utc)>=ko){
   status="FINISHED";winner=f.winner_1x2;at=f.checked_utc;source=f.result_source;period=f.period_status||null;if(validScore(f.home_score)&&validScore(f.away_score)){h=f.home_score;a=f.away_score;}final++;
  }else if(l&&now-Date.parse(l.captured_utc)>=0&&now-Date.parse(l.captured_utc)<=120000&&Date.parse(l.captured_utc)>=ko){
   try{const j=JSON.parse(l.last_json),v=j[0],meta=typeof j[1]==="string"?JSON.parse(j[1]):j[1];if(meta?.metadata?.status==="STARTED"&&validScore(v?.h)&&validScore(v?.a)){status="LIVE";h=v.h;a=v.a;minute=Number.isInteger(v.minute)&&v.minute>=0?v.minute:null;period=String(v.period||"");at=l.captured_utc;source="SUPERBET_MATCHED_LIVE";live++;}}catch{}
  }
  writes.push(db.prepare("INSERT INTO betano_tipbot_score_v1 VALUES(?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(event_id,kickoff_utc) DO UPDATE SET sb_event_id=excluded.sb_event_id,score_status=excluded.score_status,home_score=excluded.home_score,away_score=excluded.away_score,minute=excluded.minute,period=excluded.period,score_utc=excluded.score_utc,verified_winner=excluded.verified_winner,result_source=excluded.result_source,checked_utc=excluded.checked_utc WHERE betano_tipbot_score_v1.score_status<>'FINISHED' OR excluded.score_status='FINISHED'").bind(r.event_id,r.kickoff_utc,String(c.event_id),status,h,a,minute,period,at,winner,source,utc));
 }
 for(let i=0;i<writes.length;i+=40)await db.batch(writes.slice(i,i+40));
 await db.prepare("CREATE TABLE IF NOT EXISTS betano_tipbot_score_health_v1(id INTEGER PRIMARY KEY,checked_utc TEXT,detail TEXT)").run();
 const detail={rows:rows.length,matched,unmatched,ambiguous,live,final,source:"SUPERBET_VERIFIED_547",scope:"MATCHED_FIXTURES_ONLY"};
 await db.prepare("INSERT INTO betano_tipbot_score_health_v1 VALUES(1,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,detail=excluded.detail").bind(utc,JSON.stringify(detail)).run();
 return detail;
}
export default {async scheduled(event,env,ctx){ctx.waitUntil(sync(env).then(x=>console.log(JSON.stringify(x))))},async fetch(){return Response.json({status:"INTERNAL_ONLY"},{status:404})}};