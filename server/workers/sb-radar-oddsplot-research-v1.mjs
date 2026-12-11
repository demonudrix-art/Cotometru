// OddsPlot research adapter. No production alerts, no writes, no betting actions.
const SOURCE = "https://oddsplot.com";
export const GROUPS = Object.freeze([
  "high_deviation","crossed_home_away","anomaly","double_drop","double_spike",
  "draw_pressure","draw_double","steady_line","frozen_line",
  "top5_home","top5_draw","top5_away","dropping_home","dropping_draw","dropping_away"
]);
const odds = v => typeof v==="number" && Number.isFinite(v) && v>1;
const ts = v => Number.isSafeInteger(v) && v>0;
const id = v => typeof v==="string" && /^[A-Za-z0-9_-]{1,80}$/.test(v);
export function parseTop(payload, expectedBook, now = Math.floor(Date.now()/1000), maxAge=3600) {
  if (!payload || Number(payload.bookmaker?.id)!==Number(expectedBook)) throw Error("BOOKMAKER_MISMATCH");
  if (!ts(payload.computed_at_ts) || payload.computed_at_ts>now+60 || now-payload.computed_at_ts>maxAge) throw Error("STALE_LIST");
  const matches = new Map();
  for (const group of GROUPS) {
    if (!Array.isArray(payload[group])) continue;
    for (const m of payload[group]) {
      if (!id(m.match_id) || !ts(m.start_ts) || m.start_ts<=now || m.start_ts>now+48*3600 ||
          m.is_live || m.status_type!=="SCHEDULED") continue;
      const previous = matches.get(m.match_id);
      if (previous && previous.kickoff!==m.start_ts) throw Error("CONFLICTING_KICKOFF");
      if (previous) { previous.groups.push(group); continue; }
      matches.set(m.match_id,{externalId:m.match_id,bookmakerId:Number(expectedBook),kickoff:m.start_ts,
        home:m.home_team_en||m.home_team,away:m.away_team_en||m.away_team,groups:[group],
        computedAt:payload.computed_at_ts,source:SOURCE});
    }
  }
  return [...matches.values()];
}
export function normalizeHistory(payload, expectedMatch, expectedBook, kickoff, asOf) {
  if (payload?.match_id!==expectedMatch || Number(payload?.bookmaker)!==Number(expectedBook)) throw Error("HISTORY_IDENTITY_MISMATCH");
  if (payload.all_points!==true || !Array.isArray(payload.points)) throw Error("INCOMPLETE_HISTORY");
  if (!ts(kickoff)||!ts(asOf)) throw Error("INVALID_TIME");
  const byTime=new Map();
  for (const p of payload.points) {
    const t=p.ct_ts, v=[p.odd_home,p.odd_draw,p.odd_away];
    if(!ts(t)||t>=kickoff||t>asOf||!v.every(odds)) continue;
    if(byTime.has(t)&&byTime.get(t).some((n,i)=>n!==v[i])) throw Error("CONFLICTING_CAPTURE");
    byTime.set(t,v);
  }
  return [...byTime].sort((a,b)=>a[0]-b[0]).map(([t,v])=>({t,v}));
}
export function describeHistory(rows, kickoff, asOf, minDrift=.05) {
  if(rows.length<2) return {state:"INSUFFICIENT"};
  const first=rows[0],last=rows.at(-1),o=first.v;
  let hit=null,side=null;
  for(const r of rows) {
    for(const i of [0,2]) {
      const j=2-i;
      if(o[i]>o[j]&&r.v[i]<Math.min(r.v[j],r.v[1])&&r.v[i]<=o[i]*.5+1e-9&&r.v[j]>=2*o[j]-1e-9) {
        hit=r; side=i;break;
      }
    }
    if(hit)break;
  }
  if(!hit)return {state:"NO_EXTREME",first,last};
  const after=rows.filter(r=>r.t>hit.t);
  if(!after.length)return {state:"EXTREME_UNCLASSIFIED",side,first,hit,last};
  const peak=after.reduce((a,b)=>b.v[side]>a.v[side]?b:a,hit);
  const drift=peak.v[side]/hit.v[side]-1;
  const recompression=1-last.v[side]/peak.v[side];
  const closed=asOf>=kickoff&&kickoff-last.t<=1800;
  let state="EXTREME_UNCLASSIFIED";
  if(drift>=minDrift&&recompression>=.05&&last.t>peak.t) state=closed?"ECHO":"ECHO_PROVISIONAL";
  else if(drift>=minDrift)state="DRIFT_PENDING";
  else if(closed&&last.v[side]<=hit.v[side])state=drift>0?"ECHO_MINOR":"VECTOR";
  return {state,side,first,hit,peak,last,drift,recompression,closed,observations:rows.length};
}
export function verifyCanonicalLink(candidate, event, link) {
  // Explicit reviewed provider-ID mapping only; no automatic fuzzy name matches.
  return Boolean(link?.verified===true&&link.external_id===candidate.externalId&&
    String(link.event_id)===String(event?.event_id)&&event?.sport_id===5&&
    Math.abs(Date.parse(event.kickoff_utc)/1000-candidate.kickoff)<=120);
}
async function request(path, fetcher) {
  const res=await fetcher(SOURCE+path,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(12000)});
  if(!res.ok)throw Error("HTTP_"+res.status); return res.json();
}
// Enable network only after provider permission/terms and operational limits have been reviewed.
export async function fetchTop(book, {approved=false,fetcher=fetch,now=Math.floor(Date.now()/1000)}={}) {
  if(!approved)throw Error("SOURCE_APPROVAL_REQUIRED");
  const query=Number(book)===417?"bookmaker=417&lang=en":"bookmaker="+encodeURIComponent(book);
  return parseTop(await request("/api/top-deviations?"+query,fetcher),book,now);
}
export async function fetchHistory(match,book,kickoff,{approved=false,fetcher=fetch,now=Math.floor(Date.now()/1000)}={}) {
  if(!approved)throw Error("SOURCE_APPROVAL_REQUIRED");
  if(!id(match)||!Number.isSafeInteger(Number(book)))throw Error("INVALID_ID");
  const path="/api/matches/"+encodeURIComponent(match)+"/odds?b="+encodeURIComponent(book)+"&all=1";
  return normalizeHistory(await request(path,fetcher),match,book,kickoff,now);
}
