// Standalone OddsPlot research model. No dependency on Superbet.
export const isOdds = v => typeof v === "number" && Number.isFinite(v) && v > 1;
export const validId = v => typeof v === "string" && /^[A-Za-z0-9_-]{1,80}$/.test(v);
export const validTs = v => Number.isSafeInteger(v) && v > 0;
const close=(a,b)=>Math.abs(a-b)<1e-8;
export function fixture(raw) {
  if(!validId(raw?.match_id)||!validId(raw.home_team_id)||!validId(raw.away_team_id)||
     raw.home_team_id===raw.away_team_id||!validTs(raw.start_ts)) throw Error("INVALID_FIXTURE_IDENTITY");
  const home=raw.home_team_en||raw.home_team, away=raw.away_team_en||raw.away_team;
  if(typeof home!=="string"||!home.trim()||typeof away!=="string"||!away.trim())throw Error("INVALID_TEAM_NAME");
  return {id:raw.match_id,homeId:raw.home_team_id,awayId:raw.away_team_id,home,away,league:raw.league_en||raw.league||null,kickoff:raw.start_ts,status:String(raw.status_type||"UNKNOWN"),live:raw.is_live===true};
}
export function identityConflict(old,m) {
  return Boolean(old&&(old.home_id!==m.homeId||old.away_id!==m.awayId||old.kickoff!==m.kickoff));
}
export function opening(book,kickoff,asOf){
  const x=book?.x12, v=[x?.opening?.["1"],x?.opening?.["X"],x?.opening?.["2"]], t=x?.opening_ts;
  if(!Number.isSafeInteger(book?.id)||book.id<1||!validTs(t)||t>=kickoff||t>asOf||!v.every(isOdds))throw Error("INVALID_OPENING");
  return {operatorId:book.id,name:String(book.name||book.id),t,v};
}
export function normalize(payload,matchId,bookId,kickoff,asOf){
  if(payload?.match_id!==matchId||Number(payload.bookmaker)!==bookId||payload.all_points!==true||!Array.isArray(payload.points))throw Error("HISTORY_IDENTITY_OR_COMPLETENESS");
  const map=new Map();
  for(const p of payload.points){
    const t=p.ct_ts,v=[p.odd_home,p.odd_draw,p.odd_away];
    if(!validTs(t)||t>=kickoff||t>asOf||!v.every(isOdds))continue;
    if(map.has(t)&&!map.get(t).every((x,i)=>close(x,v[i])))throw Error("CONFLICTING_TIMESTAMP");
    map.set(t,v);
  }
  return [...map].sort((a,b)=>a[0]-b[0]).map(([t,v])=>({t,v}));
}
export function analyze(o,rows,kickoff,asOf){
  if(!rows.length)return {state:"INSUFFICIENT"};
  // Opening reported by the provider must agree with the first complete series point.
  if(rows[0].t!==o.t||!rows[0].v.every((x,i)=>close(x,o.v[i])))return {state:"OPENING_MISMATCH"};
  // Potential historical orientation/fixture correction: a discontinuity of extreme magnitude requires review.
  for(let n=1;n<rows.length;n++){
    const a=rows[n-1].v,b=rows[n].v;
    for(const i of [0,2])if(a[i]>a[2-i]&&b[i]<b[2-i]&&b[i]<=a[i]*.3&&b[2-i]>=a[2-i]*4)
      return {state:"IDENTITY_REVIEW",at:rows[n].t};
  }
  let hit=null,side=null;
  for(const r of rows){
    for(const i of [0,2])if(o.v[i]>Math.min(o.v[2-i],o.v[1])&&o.v[i]>o.v[2-i]&&r.v[i]<Math.min(r.v[2-i],r.v[1])&&r.v[i]<=o.v[i]*.5+1e-9&&r.v[2-i]>=o.v[2-i]*2-1e-9){hit=r;side=i;break;}
    if(hit)break;
  }
  const last=rows.at(-1), complete=asOf>=kickoff&&last.t>=kickoff-1800;
  if(!hit)return {state:"NO_EXTREME",last,complete};
  const after=rows.filter(r=>r.t>hit.t);
  if(!after.length)return {state:"EXTREME_UNCLASSIFIED",hit,side,last,complete};
  const peak=after.reduce((a,b)=>b.v[side]>a.v[side]?b:a,hit);
  const drift=peak.v[side]/hit.v[side]-1,recompression=1-last.v[side]/peak.v[side];
  let state="EXTREME_UNCLASSIFIED";
  if(drift>=.05&&recompression>=.05&&last.t>peak.t)state=complete?"ECHO":"ECHO_PROVISIONAL";
  else if(drift>=.05)state="DRIFT_PENDING";
  else if(complete&&last.v[side]<=hit.v[side])state=drift>0?"ECHO_MINOR":"VECTOR";
  return {state,hit,side,last,peak,drift,recompression,complete};
}
export function nextDue(now,kickoff){
  const seconds=kickoff-now;
  if(seconds<=0)return now+86400;
  return now+(seconds<=3600?300:seconds<=21600?900:1800);
}
export function sameOpening(old,o){return old.opening_ts===o.t&&[old.p1,old.px,old.p2].every((v,i)=>close(v,o.v[i]));}
