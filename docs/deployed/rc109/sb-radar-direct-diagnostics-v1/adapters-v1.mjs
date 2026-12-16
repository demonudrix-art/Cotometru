function validPrice(v){return (typeof v==="number"||typeof v==="string"&&/^\d+(?:\.\d+)?$/.test(v))&&Number.isFinite(Number(v))&&Number(v)>1&&Number(v)<=1000}

function parseNesineSnapshot(payload,receivedMs){
  if(!Number.isSafeInteger(receivedMs))throw Error("INVALID_RECEIPT_TIME");
  const sg=payload?.d?.sg;if(!Array.isArray(sg?.EAW))throw Error("NESINE_BAD_SCHEMA");
  const leagues=new Map((sg.LA||[]).map(l=>[l.LID,l]));
  const rows=[];
  for(const entry of sg.EAW){
    const e=entry?.E;if(e?.GT!==1||!Number.isSafeInteger(e.ESD)||e.ESD<=receivedMs||!e.C||!e.HN||!e.AN||e.HN===e.AN)continue;
    const markets=(entry.MA||[]).filter(m=>m.MTID===1&&m.MS===1&&m.ID&&Array.isArray(m.OCA)&&m.OCA.length===3);
    if(markets.length!==1)continue;
    const m=markets[0],p=new Map(m.OCA.map(o=>[o.N,o.O]));
    if(p.size!==3||![1,2,3].every(k=>validPrice(p.get(k))))continue;
    const l=leagues.get(e.LC);
    rows.push({source:"NESINE",eventId:String(e.C),externalMatchId:e.BRID?String(e.BRID):null,home:e.HN,away:e.AN,kickoffMs:e.ESD,league:l?.N||null,countryCode:l?.CC||null,marketId:String(m.ID),marketTypeId:m.MTID,rawOutcomes:m.OCA.map(x=>({code:x.N,price:Number(x.O)})),receivedMs,sourceMs:null,providerVersions:{event:sg.eventVersion,market:sg.marketVersion,odd:sg.oddVersion},status:"CANDIDATE",blocker:"MARKET_LABEL_AND_PUSH_NOT_VERIFIED"});
  }return rows;
}

function parseElitbetSnapshot(events,receivedMs){
  if(!Number.isSafeInteger(receivedMs)||!Array.isArray(events))throw Error("ELITBET_BAD_SCHEMA");
  const rows=[];
  for(const e of events){
    if(e?.sportType?.name!=="Soccer"||e.status!=="Not started"||e.bettingAvailability!==1||!e.id||!Array.isArray(e.activeMarkets)||!Array.isArray(e.activeOdds))continue;
    const m=e.activeMarkets.filter(m=>m.marketTypeID===1&&m.previewType===2&&m.bettingAvailability===1&&m.eventID===e.id&&String(m.marketSpecifications||"").startsWith("0-")&&/^(Краен Резултат|Full Time Result|Match Result|1X2)$/i.test(String(m.name||"").trim()));
    if(m.length!==1)continue;
    const odds=e.activeOdds.filter(o=>o.marketID===m[0].id&&o.matchID===e.id&&o.bettingAvailability===1);
    const p=new Map(odds.map(o=>[String(o.name).toLowerCase(),o.value]));
    if(odds.length!==3||p.size!==3||!["1","x","2"].every(k=>validPrice(p.get(k))))continue;
    const home=e.originalHomeTeamName||e.homeTeamName,away=e.originalAwayTeamName||e.awayTeamName;
    if(!home||!away||home===away)continue;
    const raw=String(e.dateOfMatch||"");const explicit=/(Z|[+-]\d\d:\d\d)$/i.test(raw);const ko=explicit?Date.parse(raw):null;
    if(explicit&&(!Number.isFinite(ko)||ko<=receivedMs))continue;
    rows.push({source:"ELITBET",eventId:String(e.id),home,away,league:e.tournament?.fullName||e.tournament?.name||null,country:e.category?.originalName||null,kickoffRaw:raw,kickoffMs:ko,marketId:String(m[0].id),marketKind:"FT_1X2",p1:Number(p.get("1")),px:Number(p.get("x")),p2:Number(p.get("2")),receivedMs,sourceMs:null,status:"CANDIDATE",blocker:explicit?"PUSH_AND_IDENTITY_NOT_VERIFIED":"KICKOFF_TIMEZONE_UNVERIFIED"});
  }return rows;
}

function parseCalientePriceFrame(schema,frame,receivedMs){
  if(!Number.isSafeInteger(receivedMs)||!Array.isArray(schema?.P?.cols)||schema.P.name!=="PRICE")throw Error("CALIENTE_SCHEMA_NOT_VERIFIED");
  const cols=schema.P.cols;if(new Set(cols).size!==cols.length||!["dec_prc","ev_id","mkt_id","seln_id"].every(x=>cols.includes(x)))throw Error("CALIENTE_SCHEMA_INVALID");
  if(frame?.msg_type!=="U"||!Array.isArray(frame.updates))return [];
  const rows=[];
  for(const u of frame.updates){
    if(u?.obj_type!=="P"||!Array.isArray(u.data))continue;
    const mapped={};let good=true;
    for(const pair of u.data){if(!Array.isArray(pair)||pair.length!==2||!Number.isInteger(pair[0])||pair[0]<0||pair[0]>=cols.length||Object.hasOwn(mapped,cols[pair[0]])){good=false;break;}mapped[cols[pair[0]]]=pair[1]}
    if(!good||!validPrice(mapped.dec_prc)||!mapped.ev_id||!mapped.mkt_id||!mapped.seln_id)continue;
    rows.push({source:"CALIENTE",eventId:String(mapped.ev_id),marketId:String(mapped.mkt_id),selectionId:String(mapped.seln_id),price:Number(mapped.dec_prc),providerSequence:frame.msg_num??null,sourceTimestampRaw:frame.originTimestamp??null,receivedMs,status:"PARTIAL_PRICE_PATCH",blocker:"FULL_PREMATCH_1X2_IDENTITY_REQUIRED"});
  }return rows;
}

export {parseNesineSnapshot,parseElitbetSnapshot,parseCalientePriceFrame};
