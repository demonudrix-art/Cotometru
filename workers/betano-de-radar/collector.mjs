// Browser DOM parser for Betano Germany, not Betano Romania.
// Observation timestamps are receipt times, not bookmaker update times.
export function parseBetanoDe(text){
 const lines=text.split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
 const market=lines.indexOf("1X2"), full=lines.indexOf("Full Time"), book=lines.indexOf("Bookmakers");
 if(market<0||full<market||book<full)return {status:"market_unverified"};
 const stop=lines.findIndex((s,i)=>i>book&&/^(My coupon|User Predictions|OddsAlert|Previous Matches)/i.test(s));
 const section=lines.slice(book,stop<0?undefined:stop);
 const indexes=section.flatMap((s,i)=>/^betano\.de$/i.test(s)?[i]:[]);
 if(indexes.length!==1)return {status:indexes.length?"ambiguous_operator":"operator_missing"};
 let row=section.slice(indexes[0]+1,indexes[0]+6);
 if(/^(claim bonus|bonus)$/i.test(row[0]))row.shift();
 if(row.length<3||!row.slice(0,3).every(x=>/^\d+\.\d+$/.test(x)&&Number(x)>1))return {status:"odds_unverified"};
 return {status:"observed",operator:"Betano.de",country:"DE",market:"1X2_FT",odds:{home:Number(row[0]),draw:Number(row[1]),away:Number(row[2])}};
}

export async function collectMatch(page, url) {
 const u=new URL(url);
 if(u.origin!=="https://www.oddsportal.com"||!u.pathname.startsWith("/football/h2h/")||u.pathname.includes("/inplay-odds/")||!/^#[A-Za-z0-9]{8}$/.test(u.hash))throw Error("INVALID_EVENT_URL");
 const response=await page.goto(u.href,{waitUntil:"domcontentloaded",timeout:12000});
 if(response?.status()!==200)return {status:"http_error",http:response?.status()};
 await page.waitForTimeout(2500);
 const observedAt=new Date().toISOString();
 const result=parseBetanoDe(await page.locator("body").innerText());
 return {...result,eventId:u.hash.slice(1),observedAt,sourceTimestamp:null,source:"oddsportal_browser",eligibleForAlert:false};
}
