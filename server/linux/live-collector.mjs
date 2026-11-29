import { DatabaseSync } from 'node:sqlite';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
const API='https://production-superbet-offer-ro.freetls.fastly.net/v3/ro-RO/events';
const num=x=>x===null||x===undefined||x===''?NaN:Number(x);
const integer=x=>Number.isSafeInteger(x)&&x>=0;
export function discoveryURL(now=Date.now()){
 const u=new URL(API);const start=new Date(Math.floor((now-21600000)/3600000)*3600000).toISOString(),end=new Date(Math.ceil((now+7200000)/3600000)*3600000).toISOString();
 for(const [k,v] of Object.entries({index:'active-live',sports:'5',startDate:start,endDate:end,includeOnly:'fixture,inPlayStats,inPlayStatsMetadata,markets'}))u.searchParams.set(k,v);
 return u.toString();
}
export function normalize(e,received){
 const f=e?.fixture||{},s=e?.inplay_stats||{},m=e?.inplay_stats_metadata||{};
 const id=num(e?.event_id),minute=num(s.minutes),home=num(s.home_team_score),away=num(s.away_team_score),period=m.period_status;
 const fixture=String(f.event_name||'').trim().slice(0,260),ko=Date.parse(f.utc_date);
 if(!Number.isSafeInteger(id)||id<=0||!fixture||!Number.isFinite(ko)||m.status!=='STARTED'||!['R1','P','R2'].includes(period)||!integer(minute)||minute>130||!integer(home)||!integer(away))return null;
 const market=(Array.isArray(e.markets)?e.markets:[]).find(x=>Number(x.id)===547);
 const odds=Object.fromEntries((Array.isArray(market?.odds)?market.odds:[]).filter(x=>['1','X','2'].includes(x.metadata?.name)).map(x=>[x.metadata.name,x]));
 const p1=num(odds['1']?.price),px=num(odds.X?.price),p2=num(odds['2']?.price),gh=num(odds['1']?.metadata?.extra?.generosity_prob_home),ga=num(odds['2']?.metadata?.extra?.generosity_prob_away);
 if(![p1,px,p2].every(x=>Number.isFinite(x)&&x>1)||![gh,ga].every(x=>Number.isFinite(x)&&x>=0&&x<=1))return null;
 const redHome=num(s.home_team_red_cards),redAway=num(s.away_team_red_cards);
 return {id,fixture,kickoff:new Date(ko).toISOString(),received,period,minute,home,away,p1,px,p2,gh,ga,redHome:integer(redHome)?redHome:null,redAway:integer(redAway)?redAway:null};
}
export function openLive(path){
 const db=new DatabaseSync(path);db.exec(`PRAGMA journal_mode=WAL; PRAGMA busy_timeout=5000;
 CREATE TABLE IF NOT EXISTS v8_live_snapshots(event_id INTEGER NOT NULL, received_utc TEXT NOT NULL, fixture TEXT NOT NULL, kickoff_utc TEXT NOT NULL, period TEXT NOT NULL, minute INTEGER NOT NULL, home_score INTEGER NOT NULL, away_score INTEGER NOT NULL, p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, gh REAL NOT NULL, ga REAL NOT NULL, red_home INTEGER, red_away INTEGER, PRIMARY KEY(event_id,received_utc));
 CREATE INDEX IF NOT EXISTS v8_live_by_time ON v8_live_snapshots(received_utc);
 CREATE TABLE IF NOT EXISTS v8_live_current(event_id INTEGER PRIMARY KEY, received_utc TEXT NOT NULL);
 CREATE TABLE IF NOT EXISTS v8_feed_state(id INTEGER PRIMARY KEY CHECK(id=1),checked_utc TEXT NOT NULL,ok INTEGER NOT NULL,provider_total INTEGER NOT NULL,valid INTEGER NOT NULL,error TEXT);
 `);return db;
}
export async function collect(db,{fetcher=fetch,now=()=>Date.now()}={}){
 const checked=new Date(now()).toISOString();let total=0;
 const setState=db.prepare('INSERT INTO v8_feed_state VALUES(1,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_utc=excluded.checked_utc,ok=excluded.ok,provider_total=excluded.provider_total,valid=excluded.valid,error=excluded.error');
 try{
  const res=await fetcher(discoveryURL(now()),{headers:{Accept:'application/json','Cache-Control':'no-cache'},cache:'no-store',signal:AbortSignal.timeout(14000)});
  if(!res.ok)throw Error('FEED_HTTP_'+res.status);
  const payload=await res.json();if(!Array.isArray(payload?.events))throw Error('FEED_INVALID');
  total=payload.events.length;if(total>2000)throw Error('FEED_LIMIT');
  const received=new Date(now()).toISOString();const date=Date.parse(res.headers.get('date')||'');const age=num(res.headers.get('age')??0);
  if((Number.isFinite(date)&&Math.abs(now()-date)>30000)||!Number.isFinite(age)||age>15)throw Error('FEED_HTTP_STALE');
  const rows=new Map();for(const e of payload.events){const r=normalize(e,received);if(r)rows.set(r.id,r);}
  if(total>0&&rows.size===0)throw Error('NO_VALID_FRAMES');
  const insert=db.prepare('INSERT OR IGNORE INTO v8_live_snapshots VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)');
  const current=db.prepare('INSERT INTO v8_live_current VALUES(?,?)');
  db.exec('BEGIN');try{db.exec('DELETE FROM v8_live_current');for(const r of rows.values()){insert.run(r.id,r.received,r.fixture,r.kickoff,r.period,r.minute,r.home,r.away,r.p1,r.px,r.p2,r.gh,r.ga,r.redHome,r.redAway);current.run(r.id,r.received);}setState.run(received,1,total,rows.size,null);db.exec('COMMIT');}catch(e){db.exec('ROLLBACK');throw e;}
  return {ok:true,total,valid:rows.size,received};
 }catch(e){setState.run(checked,0,total,0,String(e?.message||e).slice(0,120));return {ok:false,error:String(e?.message||e).slice(0,120)};}
}
export function status(db,now=Date.now()){
 const s=db.prepare('SELECT * FROM v8_feed_state WHERE id=1').get();const age=s?now-Date.parse(s.checked_utc):Infinity;
 const fresh=s?.ok===1&&age>=0&&age<=30000;
 const rows=fresh?db.prepare('SELECT s.* FROM v8_live_current c JOIN v8_live_snapshots s ON s.event_id=c.event_id AND s.received_utc=c.received_utc WHERE c.received_utc=? ORDER BY s.minute DESC,s.event_id LIMIT 2000').all(s.checked_utc):[];
 return {mode:'observation_only',fresh:!!fresh,source:'Superbet REST',timestamp:s?.checked_utc||null,provider_total:s?.provider_total??null,valid:s?.valid??null,error:s?.error||null,items:rows,signals_enabled:false,notifications_enabled:false};
}
if(process.argv[1]&&pathToFileURL(resolve(process.argv[1])).href===import.meta.url){
 if(process.env.SBRADAR_LIVE_OPT_IN!=='YES'||!process.env.SBRADAR_LIVE_DB)throw Error('Explicit opt-in and separate SBRADAR_LIVE_DB required');
 const db=openLive(process.env.SBRADAR_LIVE_DB);try{const result=await collect(db);console.log(JSON.stringify(result));if(!result.ok)process.exitCode=1;}finally{db.close();}
}
