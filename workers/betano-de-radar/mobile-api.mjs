const reply=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});

// Same mathematical ranking definitions as SB market universe / peak views.
// Provider freshness and coverage remain independent.
function move(o,p){
 const side=o[0]>o[2]?0:2,opp=2-side;
 const reversed=o[0]!==o[2]&&p[side]<p[opp];
 const drop=100*(1-p[side]/o[side]),rise=100*(p[opp]/o[opp]-1);
 const amplitude=q=>(1/q[0]-1/q[2])/(1/q[0]+1/q[1]+1/q[2]);
 return {reversed,drop_pct:drop,rise_pct:rise,threshold_progress:Math.max(0,Math.min(drop/50,rise/100)*100),progress:reversed?Math.max(0,Math.min(drop/50,rise/100)*100):0,inversion_amplitude_pp:100*Math.abs(amplitude(p)-amplitude(o))};
}
function iso(v){return v?v.replace(" ","T")+"Z":null}
function ranks(fixtures,quotes,mode,hours,now,includePast=false){
 const by=new Map();for(const q of quotes){if(!by.has(q.event_id))by.set(q.event_id,[]);by.get(q.event_id).push(q);}
 const rows=[];
 for(const f of fixtures){
  const h=by.get(f.event_id)||[],first=h.find(q=>q.closed===0),last=h.at(-1);
  if(!first||!last||last.closed!==0||(!includePast&&f.kickoff_raw<=now)||first.o1===first.o2)continue;
  const o=[first.o1,first.ox,first.o2],current=[last.o1,last.ox,last.o2],c=move(o,current);
  const cutoff=new Date(Date.parse(iso(f.kickoff_raw<now?f.kickoff_raw:now))-hours*3600000).toISOString().slice(0,19).replace("T"," ");
  const before=h.filter(q=>q.source_time_raw<cutoff).at(-1);const window=[...(before?[before]:[]),...h.filter(q=>q.source_time_raw>=cutoff)].filter(q=>q.closed===0);
  let peak=last,m=c;
  if(mode!=="current"){
   const candidates=window.map(q=>({q,m:move(o,[q.o1,q.ox,q.o2])})).filter(x=>x.m.reversed&&(mode==="inversion"||(x.m.drop_pct>0&&x.m.rise_pct>0)));
   candidates.sort((a,b)=>(mode==="inversion"?b.m.inversion_amplitude_pp-a.m.inversion_amplitude_pp:b.m.progress-a.m.progress)||b.q.source_time_raw.localeCompare(a.q.source_time_raw));
   if(!candidates.length)continue;peak=candidates[0].q;m=candidates[0].m;
  }
  rows.push({event_id:f.event_id,fixture:f.home+" · "+f.away,league:f.league,kickoff_utc:iso(f.kickoff_raw),o1:o[0],ox:o[1],o2:o[2],current1:current[0],currentx:current[1],current2:current[2],p1:peak.o1,px:peak.ox,p2:peak.o2,ts:iso(peak.source_time_raw),current_utc:iso(last.source_time_raw),last_received:f.last_poll_utc,observed_utc:null,origin_utc:iso(first.source_time_raw),current_progress:c.progress,...m,ranking_metric:mode==="inversion"?"INVERSION_AMPLITUDE":mode==="extreme"?"PEAK_EXTREME_PROGRESS":"CURRENT_EXTREME_PROGRESS",operator:"Betano"});
 }
 return rows.sort((a,b)=>(mode==="inversion"?b.inversion_amplitude_pp-a.inversion_amplitude_pp:mode==="current"?b.threshold_progress-a.threshold_progress:b.progress-a.progress)||b.progress-a.progress||a.event_id.localeCompare(b.event_id)).map((r,i)=>({...r,rank:i+1}));
}

export default {async fetch(req,env){
 const u=new URL(req.url);
 if(req.method!=="GET"||!["/mobile/v1/overview","/mobile/v1/history","/mobile/v1/ranking","/mobile/v1/compare"].includes(u.pathname))return reply({error:"NOT_FOUND"},404);
 const auth=req.headers.get("Authorization");
 if(!auth||!/^Bearer [A-Za-z0-9_-]{20,200}$/.test(auth))return reply({error:"UNAUTHORIZED"},401);
 try{
 const access=await env.AUTH.fetch("https://ghost-equal-alert-v1.drix-beast-xray.workers.dev/api/mobile/cutremur-health",{headers:{Authorization:auth,Accept:"application/json"},redirect:"manual"});
 if(access.status!==200)return reply({error:"OWNER_AUTH_REQUIRED"},403);
 const proof=await access.json();if(!proof||typeof proof!=="object"||proof.error)return reply({error:"OWNER_AUTH_REQUIRED"},403);
 const db=env.DB;
 const c=await db.prepare("SELECT enabled,profile_utc_confirmed,blocked_reason FROM tc_betano_config WHERE id=1").first();
 const tick=await db.prepare("SELECT slot,status FROM tc_betano_ticks ORDER BY slot DESC LIMIT 1").first();
 const last=await db.prepare("SELECT max(received_utc) AS last_received,count(*) AS captures FROM tc_betano_quotes").first();
 const age=tick?Date.now()-Date.parse(tick.slot+":00Z"):Infinity;
 const productionActive=!!(c?.enabled&&c.profile_utc_confirmed&&tick?.status==="OK"&&age>=0&&age<600000);
 const trial=await db.prepare("SELECT seq,status,finished_utc FROM tc_betano_trial_coverage WHERE status='OK' ORDER BY seq DESC LIMIT 1").first();
 const trialAge=trial?Date.now()-Date.parse(trial.finished_utc):Infinity;
 const trialActive=!!(c?.enabled&&c.profile_utc_confirmed&&c.blocked_reason==="PRODUCTION_TOKEN_REQUIRED"&&Date.now()<Date.parse("2026-12-16T15:29:00Z")&&trialAge>=0&&trialAge<15*60000);
 const active=productionActive||trialActive;
 const meta={source:"TOTALCORNER",operator:"Betano",region:"UNSPECIFIED",mode:active?"SHADOW_ACTIVE":"TRIAL_OR_OFFLINE",alerts_enabled:active,reason:trialActive?"TRIAL_TEST_ONLY":productionActive?"SHADOW_ONLY":c?.blocked_reason||"NO_RECENT_TICK",trial_active:trialActive,production_active:productionActive,trial_last_success:trial?.finished_utc||null,trial_seq:trial?.seq||0,last_received:last?.last_received||null,captures:last?.captures||0};
 if(u.pathname.endsWith("/compare")){
 const now=new Date().toISOString().slice(0,19).replace("T"," ");
 const fixtures=(await db.prepare("SELECT event_id,home,away,league,kickoff_raw,last_poll_utc FROM tc_betano_fixtures WHERE kickoff_raw>? AND last_poll_utc IS NOT NULL ORDER BY kickoff_raw LIMIT 300").bind(now).all()).results;
 const quotes=(await db.prepare("SELECT q.event_id,q.source_time_raw,q.closed,q.o1,q.ox,q.o2 FROM tc_betano_quotes q JOIN tc_betano_fixtures f USING(event_id,kickoff_raw) WHERE f.kickoff_raw>? AND q.source_time_raw<f.kickoff_raw AND q.source_time_raw<=? ORDER BY q.event_id,q.source_time_raw LIMIT 30000").bind(now,now).all()).results;
 const bet=ranks(fixtures,quotes,"current",6,now).filter(x=>{const age=Date.now()-Date.parse(x.last_received);return active&&age>=0&&age<(trialActive?15*60000:180000)}).slice(0,3);
 const response=await env.AUTH.fetch("https://ghost-equal-alert-v1.drix-beast-xray.workers.dev/api/mobile/cutremur-ranking?hours=6&mode=current",{headers:{Authorization:auth,Accept:"application/json"},redirect:"manual"});
 if(response.status!==200)return reply({error:"SUPERBET_UNAVAILABLE"},503);
 const sb=await response.json();if(!Array.isArray(sb.rows))return reply({error:"SUPERBET_UNAVAILABLE"},503);
 const links=(await db.prepare("SELECT * FROM tc_betano_sb_links WHERE kickoff_raw>?").bind(now).all()).results;
 const norm=v=>String(v||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/\(f\)|\(w\)/g," women ").replace(/[^a-z0-9]+/g," ").trim();
 const split=v=>String(v||"").split(/\s*[·–—]\s*|\s+-\s+/);
 const sbTop=sb.rows.slice(0,3);
 const pairs=[];
 for(let bi=0;bi<bet.length;bi++){
  const b=bet[bi],f=fixtures.find(x=>x.event_id===b.event_id);if(!f)continue;
  const matches=sb.rows.filter(x=>{
   if(Date.parse(x.kickoff_utc)!==Date.parse(b.kickoff_utc))return false;
   const names=split(x.fixture);
   const id=String(x.sb_event_id??x.event_id);
   const verified=links.some(l=>l.event_id===b.event_id&&l.sb_event_id===id&&l.kickoff_raw===f.kickoff_raw&&l.sb_fixture===x.fixture&&l.betano_home===f.home&&l.betano_away===f.away);
   return verified||(names.length===2&&norm(names[0])===norm(f.home)&&norm(names[1])===norm(f.away));
  });
  if(matches.length!==1)continue;
  const a=matches[0],sid=String(a.sb_event_id??a.event_id),ai=sbTop.findIndex(x=>String(x.sb_event_id??x.event_id)===sid);
  if(ai<0)continue;
  const fresh=(t,limit)=>{const age=Date.now()-Date.parse(t);return age>=0&&age<=limit};
  const sbFresh=fresh(a.observed_utc||a.confirmed_utc,180000);
  const betFresh=fresh(b.current_utc,180000)&&fresh(b.last_received,180000)&&productionActive;
  pairs.push({fixture:b.fixture,kickoff_utc:b.kickoff_utc,sb_event_id:sid,betano_event_id:b.event_id,sb_rank:ai+1,betano_rank:bi+1,sb:{o1:a.current1,ox:a.currentx,o2:a.current2,captured_utc:a.current_utc,confirmed_utc:a.observed_utc||a.confirmed_utc,fresh:sbFresh},betano:{o1:b.current1,ox:b.currentx,o2:b.current2,captured_utc:b.current_utc,confirmed_utc:b.last_received,fresh:betFresh},both_fresh:sbFresh&&betFresh,trial_sample:!productionActive});
 }
 return reply({...meta,pairs,sb_top_count:sbTop.length,betano_top_count:bet.length,compare_state:!active?"BETANO_OFFLINE":bet.length===0?"NO_BETANO_ROWS":pairs.length===0?"NO_COMMON_TOP3":"MATCHED",comparison:"TOP3_CURRENT_SUPERBET_AND_BETANO_THRESHOLD",betano_archive:!productionActive});
 }
 if(u.pathname.endsWith("/ranking")){
 const mode=["current","extreme","inversion"].includes(u.searchParams.get("mode"))?u.searchParams.get("mode"):"current";
 const hours=[1,3,6,12,24,48].includes(Number(u.searchParams.get("hours")))?Number(u.searchParams.get("hours")):6;
 const now=new Date().toISOString().slice(0,19).replace("T"," ");
 const fixtures=(await db.prepare("SELECT event_id,home,away,league,kickoff_raw,last_poll_utc FROM tc_betano_fixtures WHERE last_poll_utc IS NOT NULL AND kickoff_raw>=? ORDER BY kickoff_raw DESC LIMIT 300").bind(new Date(Date.now()-7*86400000).toISOString().slice(0,19).replace("T"," ")).all()).results;
 const quotes=(await db.prepare("SELECT q.event_id,q.source_time_raw,q.closed,q.o1,q.ox,q.o2 FROM tc_betano_quotes q JOIN tc_betano_fixtures f USING(event_id,kickoff_raw) WHERE f.kickoff_raw>=? AND q.source_time_raw<f.kickoff_raw AND q.source_time_raw<=? ORDER BY q.event_id,q.source_time_raw LIMIT 30000").bind(new Date(Date.now()-7*86400000).toISOString().slice(0,19).replace("T"," "),now).all()).results;
 const archive=ranks(fixtures,quotes,mode,hours,now,true).map(x=>({...x,archive_only:true}));
 const rows=active?ranks(fixtures,quotes,mode,hours,now).filter(x=>{const pollAge=Date.now()-Date.parse(x.last_received);return pollAge>=0&&pollAge<(trialActive?15*60000:180000)}).map(x=>({...x,observed_utc:!trialActive||Date.now()-Date.parse(x.current_utc)<180000?x.last_received:null,trial_sample:trialActive})):[];
 console.log(JSON.stringify({kind:"BETANO_MOBILE_RANK",trial:trialActive,production:productionActive,rows:rows.length,archive:archive.length,captures:meta.captures}));
 return reply({...meta,mode,hours,rows,archive_rows:archive,coverage:{eligible:rows.length,reversed:rows.filter(x=>x.reversed).length,ranked:rows.length,archive_ranked:archive.length,archive_reversed:archive.filter(x=>x.reversed).length}});
 }
 if(u.pathname.endsWith("/history")){
 const id=u.searchParams.get("event_id")||"";if(!/^\d{1,15}$/.test(id))return reply({error:"INVALID_EVENT"},400);
 const fixture=await db.prepare("SELECT event_id,home,away,league,kickoff_raw FROM tc_betano_fixtures WHERE event_id=?").bind(id).first();if(!fixture)return reply({error:"NOT_FOUND"},404);
 const rows=(await db.prepare("SELECT source_time_raw,closed,o1,ox,o2 FROM tc_betano_quotes WHERE event_id=? AND kickoff_raw=? ORDER BY source_time_raw ASC LIMIT 2000").bind(id,fixture.kickoff_raw).all()).results;
 return reply({...meta,fixture,rows});
 }
 const rows=(await db.prepare("SELECT f.event_id,f.home,f.away,f.league,f.kickoff_raw,f.last_poll_utc,s.first_raw,s.last_raw,s.side,s.drop_pct,s.rise_pct,s.progress,s.extreme,s.suspended,s.updated_utc FROM tc_betano_fixtures f LEFT JOIN tc_betano_shadow s USING(event_id,kickoff_raw) ORDER BY f.kickoff_raw DESC LIMIT 200").all()).results;
 const now=new Date().toISOString().slice(0,19).replace("T"," ");
 const candidates=active?rows.filter(x=>x.kickoff_raw>now&&x.progress>0&&!x.suspended&&Date.now()-Date.parse(x.updated_utc)<600000).sort((a,b)=>b.progress-a.progress).slice(0,3):[];
 const observations=(await db.prepare("SELECT h.*,f.home,f.away,f.league,f.last_poll_utc FROM tc_betano_first_hit_v1 h JOIN tc_betano_fixtures f USING(event_id,kickoff_raw) ORDER BY h.hit_raw DESC LIMIT 200").all()).results;
 const points=observations.map(h=>{
 const hitAge=Date.now()-Date.parse(iso(h.hit_raw)),recvAge=Date.now()-Date.parse(h.observed_utc),pollAge=Date.now()-Date.parse(h.last_poll_utc);
 const fresh=active&&hitAge>=0&&hitAge<=300000&&recvAge>=0&&recvAge<=300000&&pollAge>=0&&pollAge<=300000&&h.kickoff_raw>now;
 return {event_id:h.event_id,fixture:h.home+" · "+h.away,league:h.league,kickoff_utc:iso(h.kickoff_raw),detected_utc:iso(h.hit_raw),received_utc:h.observed_utc,drop:h.drop_pct,rise:h.rise_pct,opening_1:h.o1,opening_x:h.ox,opening_2:h.o2,p1:h.p1,px:h.px,p2:h.p2,selection:h.selection,status:fresh?"ACTIV":"OBSERVAT",archive_only:!fresh,alert_eligible:fresh};
 });
 console.log(JSON.stringify({kind:"BETANO_MOBILE_OVERVIEW",trial:trialActive,production:productionActive,captures:meta.captures,fixtures:rows.length}));
 return reply({...meta,rows,top3:productionActive?candidates:[],points,paperTickets:[],performance:null,pending:null,total:points.length});
 }catch{return reply({error:"BACKEND_UNAVAILABLE"},503);}
}};