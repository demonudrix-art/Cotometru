// Independent observations. Never merge regional series. Generic Betano is not a verified country.
export function parseBetano(text) {
  const lines=text.split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
  const market=lines.indexOf("1X2"),full=lines.indexOf("Full Time"),book=lines.indexOf("Bookmakers");
  if(market<0||full<market||book<full)return {status:"market_unverified",rows:[]};
  const stop=lines.findIndex((s,i)=>i>book&&/^(My coupon|User Predictions|OddsAlert|Previous Matches)/i.test(s));
  const section=lines.slice(book,stop<0?undefined:stop);
  const found=[];const counts=new Map();
  for(let i=0;i<section.length;i++){
    const m=/^Betano(?:[.\s-]([a-z]{2}(?:\.[a-z]{2})?))?$/i.exec(section[i]);
    if(!m)continue;
    const region=m[1]?.toUpperCase()||"UNSPECIFIED";
    const operatorKey="betano:"+region.toLowerCase();
    counts.set(operatorKey,(counts.get(operatorKey)||0)+1);
    let row=section.slice(i+1,i+5);
    if(/^(claim bonus|bonus)$/i.test(row[0]))row.shift();
    if(row.length>=3&&row.slice(0,3).every(x=>/^\d+\.\d+$/.test(x)&&Number(x)>1))found.push({operator:section[i],operatorKey,region,odds:{home:Number(row[0]),draw:Number(row[1]),away:Number(row[2])}});
  }
  const rows=found.filter(x=>counts.get(x.operatorKey)===1);
  return {status:rows.length?"observed":counts.size?"odds_unverified":"operator_missing",rows};
}

export async function collectMatch(page,url){
 const u=new URL(url);
 if(u.origin!=="https://www.oddsportal.com"||!u.pathname.startsWith("/football/h2h/")||u.pathname.includes("/inplay-odds/")||!/^#[A-Za-z0-9]{8}$/.test(u.hash))throw Error("INVALID_EVENT_URL");
 const response=await page.goto(u.href,{waitUntil:"domcontentloaded",timeout:12000});
 if(response?.status()!==200)return {status:"http_error",http:response?.status(),rows:[]};
 await page.waitForTimeout(2500);
 const result=parseBetano(await page.locator("body").innerText());
 return {...result,eventId:u.hash.slice(1),observedAt:new Date().toISOString(),sourceTimestamp:null,source:"oddsportal_browser",eligibleForAlert:false};
}
