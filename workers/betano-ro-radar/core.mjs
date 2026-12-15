// Betano RO shadow core. No production notifications or network access.
// A provider adapter must prove operator identity; labels alone are insufficient.
export function normalize(raw, expectedBookmakerId, now=Date.now()){
  if(!expectedBookmakerId || raw?.bookmakerId!==expectedBookmakerId || raw.country!=="RO" || raw.operator!=="Betano.RO") throw Error("SOURCE_ID_MISMATCH");
  if(raw.sport!=="football"||raw.market!=="1X2_FT"||raw.phase!=="prematch") throw Error("MARKET_MISMATCH");
  for(const field of ["eventId","homeId","awayId","home","away"]){if(typeof raw[field]!=="string"||!raw[field].trim())throw Error("MISSING_"+field);}
  if(raw.homeId===raw.awayId)throw Error("TEAM_ID_MISMATCH");
  const sourceTs=Date.parse(raw.sourceTimestamp),kickoff=Date.parse(raw.kickoff);
  if(!Number.isFinite(sourceTs)||!Number.isFinite(kickoff)||sourceTs>now+30000||kickoff<=now||sourceTs>=kickoff)throw Error("INVALID_TIMESTAMP");
  if(now-sourceTs>300000)throw Error("STALE");
  if(!["active","suspended"].includes(raw.status))throw Error("UNKNOWN_STATUS");
  const odds=raw.status==="active"?["home","draw","away"].map(k=>raw.odds?.[k]):null;
  if(odds&&odds.some(x=>typeof x!=="number"||!Number.isFinite(x)||x<=1))throw Error("INVALID_ODDS");
  return {eventId:raw.eventId,bookmakerId:raw.bookmakerId,homeId:raw.homeId,awayId:raw.awayId,home:raw.home,away:raw.away,kickoff,sourceTs,receivedTs:now,status:raw.status,odds};
}

export function assess(first,current){
  if(first.eventId!==current.eventId||first.bookmakerId!==current.bookmakerId||first.homeId!==current.homeId||first.awayId!==current.awayId||first.kickoff!==current.kickoff)throw Error("FIXTURE_IDENTITY_CHANGED");
  if(current.sourceTs<=first.sourceTs||first.status!=="active"||current.status!=="active")return null;
  const a=first.odds,b=current.odds;
  // Provisional interpretation; parity with production detector is not verified.
  const sides=[0,2];
  for(const i of sides){
    const j=2-i,drop=1-b[i]/a[i],rise=b[j]/a[j]-1;
    if(a[i]>a[j]&&b[i]<b[j]&&b[i]<b[1]&&drop>=0.5&&rise>=1)return {side:i===0?"home":"away",drop,rise,baselineType:"first_observed",leadMs:current.kickoff-current.sourceTs};
  }
  return null;
}
