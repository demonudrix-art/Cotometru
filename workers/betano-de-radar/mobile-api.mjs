const reply=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
export default {async fetch(req,env){
 const u=new URL(req.url);
 if(req.method!=="GET"||!["/mobile/v1/overview","/mobile/v1/history"].includes(u.pathname))return reply({error:"NOT_FOUND"},404);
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
 const active=!!(c?.enabled&&c.profile_utc_confirmed&&tick?.status==="OK"&&age>=0&&age<600000);
 const meta={source:"TOTALCORNER",operator:"Betano",region:"UNSPECIFIED",mode:active?"SHADOW_ACTIVE":"TRIAL_OR_OFFLINE",alerts_enabled:false,reason:active?"SHADOW_ONLY":c?.blocked_reason||"NO_RECENT_TICK",last_received:last?.last_received||null,captures:last?.captures||0};
 if(u.pathname.endsWith("/history")){
 const id=u.searchParams.get("event_id")||"";if(!/^\d{1,15}$/.test(id))return reply({error:"INVALID_EVENT"},400);
 const fixture=await db.prepare("SELECT event_id,home,away,league,kickoff_raw FROM tc_betano_fixtures WHERE event_id=?").bind(id).first();if(!fixture)return reply({error:"NOT_FOUND"},404);
 const rows=(await db.prepare("SELECT source_time_raw,closed,o1,ox,o2 FROM tc_betano_quotes WHERE event_id=? AND kickoff_raw=? ORDER BY source_time_raw ASC LIMIT 2000").bind(id,fixture.kickoff_raw).all()).results;
 return reply({...meta,fixture,rows});
 }
 const rows=(await db.prepare("SELECT f.event_id,f.home,f.away,f.league,f.kickoff_raw,f.last_poll_utc,s.first_raw,s.last_raw,s.side,s.drop_pct,s.rise_pct,s.progress,s.extreme,s.suspended,s.updated_utc FROM tc_betano_fixtures f LEFT JOIN tc_betano_shadow s USING(event_id,kickoff_raw) ORDER BY f.kickoff_raw DESC LIMIT 200").all()).results;
 const now=new Date().toISOString().slice(0,19).replace("T"," ");
 const candidates=active?rows.filter(x=>x.kickoff_raw>now&&x.progress>0&&!x.suspended&&Date.now()-Date.parse(x.updated_utc)<600000).sort((a,b)=>b.progress-a.progress).slice(0,3):[];
 return reply({...meta,rows,top3:candidates});
 }catch{return reply({error:"BACKEND_UNAVAILABLE"},503);}
}};