// Betano shadow collector using Odds-API.io v3. No alerts or production writes.
// Bind DB to betano-radar-shadow and configure BETANO_ODDS_API_KEY as a Worker secret.
// Run manually/scheduled only after provider access and quota are confirmed.
const BASE = "https://api.odds-api.io/v3";
const BOOK = "Betano";
export function normalize(event, now = Date.now()) {
  const kickoff = Date.parse(event.date);
  if (!event.id || !event.home || !event.away || event.home === event.away ||
      event.sport?.slug !== "football" || event.status && event.status !== "pending" ||
      !Number.isFinite(kickoff) || kickoff <= now || kickoff > now+172800000) return null;
  const markets = event.bookmakers?.[BOOK];
  if (!Array.isArray(markets)) return null;
  const ml = markets.filter(m => m.name === "ML");
  if (ml.length !== 1 || ml[0].odds?.length !== 1) return null;
  const t = Date.parse(ml[0].updatedAt);
  const x = ml[0].odds[0];
  const prices = [x.home,x.draw,x.away].map(Number);
  if (!Number.isFinite(t) || t > now+60000 || t >= kickoff ||
      prices.some(v=>!Number.isFinite(v)||v<=1)) return null;
  return {id:String(event.id),home:event.home,away:event.away,
    league:event.league?.name??"",kickoff:new Date(kickoff).toISOString(),
    source:new Date(t).toISOString(),received:new Date(now).toISOString(),
    prices, stale:now-t>300000};
}
async function request(env,path,params) {
  const u=new URL(BASE+path);
  for(const [k,v] of Object.entries(params)) u.searchParams.set(k,String(v));
  u.searchParams.set("apiKey",env.BETANO_ODDS_API_KEY);
  let r;
  try { r=await fetch(u,{signal:AbortSignal.timeout(15000)}); }
  catch { throw new Error("UPSTREAM_NETWORK"); }
  if(!r.ok) throw new Error("UPSTREAM_HTTP_"+r.status);
  const data=await r.json();
  if(!Array.isArray(data)) throw new Error("UNEXPECTED_SCHEMA");
  return data;
}
export async function collect(env) {
  if(!env.BETANO_ODDS_API_KEY) return {status:"BLOCKED",reason:"API_KEY_REQUIRED"};
  const now=Date.now();
  const events=await request(env,"/events",{sport:"football",bookmaker:BOOK});
  const eligible=events.filter(e=>e.id && e.status==="pending" && e.sport?.slug==="football" &&
     Date.parse(e.date)>now && Date.parse(e.date)<=now+172800000 &&
     !/esoccer|e-soccer|virtual|esports/i.test(e.league?.name??""));
  // Bounded trial only: at most 50 events per invocation. No production SLA implied.
  const sorted=eligible.sort((a,b)=>Date.parse(a.date)-Date.parse(b.date));
  const selected=sorted.slice(0,50);
  let saved=0,stale=0,rejected=0;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS betano_oddsapi_shadow_v1 (event_id TEXT NOT NULL, home TEXT NOT NULL, away TEXT NOT NULL, league TEXT NOT NULL, kickoff_utc TEXT NOT NULL, source_utc TEXT NOT NULL, received_utc TEXT NOT NULL, p1 REAL NOT NULL, px REAL NOT NULL, p2 REAL NOT NULL, PRIMARY KEY(event_id,kickoff_utc,source_utc))").run();
  for(let i=0;i<selected.length;i+=10){
    const chunk=selected.slice(i,i+10);
    const byId=new Map(chunk.map(e=>[String(e.id),e]));
    const odds=await request(env,"/odds/multi",{eventIds:chunk.map(e=>e.id).join(","),bookmakers:BOOK});
    const rows=[];
    for(const e of odds){
      const ref=byId.get(String(e.id));
      if(!ref || ref.home!==e.home || ref.away!==e.away || Date.parse(ref.date)!==Date.parse(e.date)){rejected++;continue;}
      const q=normalize(e,Date.now());
      if(!q){rejected++;continue;}
      if(q.stale)stale++;
      rows.push(env.DB.prepare("INSERT OR IGNORE INTO betano_oddsapi_shadow_v1 VALUES (?,?,?,?,?,?,?,?,?,?)")
        .bind(q.id,q.home,q.away,q.league,q.kickoff,q.source,q.received,...q.prices));
    }
    if(rows.length){const results=await env.DB.batch(rows);saved+=results.reduce((n,r)=>n+(r.meta?.changes??0),0);}
  }
  return {status:"SHADOW_ONLY",eligible:eligible.length,checked:selected.length,saved,stale,rejected,
    region_verified:false,coverage_complete:selected.length===eligible.length};
}
export default {
  async fetch(){return Response.json({status:"SHADOW_ONLY",note:"No public collection endpoint; API secret required."});},
  async scheduled(_event,env,ctx){ctx.waitUntil(collect(env).then(result=>console.log(JSON.stringify(result))).catch(error=>console.log(JSON.stringify({status:"BLOCKED",reason:String(error.message).replace(/[^A-Z0-9_]/g,"").slice(0,80)}))));}
};
