/* SB Radar Breaking News v1: read-only football news enrichment.
 * Uses existing event_catalog. Writes only sb_news_* tables. No betting, alert or odds changes.
 * Public news titles/links only; no paywalls, paid feeds or full-text scraping.
 */
import {providerDecision,recordProvider} from "./gdelt-cooldown.mjs";

const FEEDS=[
 ["Antara Indonesia","https://www.antaranews.com/rss/sepakbola-liga-indonesia.xml"],
 ["Antara Jogja","https://jogja.antaranews.com/rss/olahraga.xml"],
 ["TRT Spor","https://www.trthaber.com/spor_articles.rss"],
 ["Yonhap Sports","https://en.yna.co.kr/RSS/sports.xml"]
];
const ALIASES={"psim yogyakarta":["psim jogja","psim"],"persikad depok":["persikad"],"1461 trabzon fk":["1461 trabzon","1461 trabzon fk"],"fc arges":["fc arges","fc argeș"],"bihor oradea":["fc bihor","bihor oradea"]};
const RULES=[
 ["RED_CARD",/red card|sent off|sending off|kart(?:u)? merah|kirmizi kart|cartonas rosu|eliminat|퇴장|tarjeta roja|expulsad|rote karte/iu],
 ["SUSPENSION",/suspend|suspens|banned|ban(?:ned)? for|skors|sanksi|larangan bermain|cezali|cezasi|disiplin|indisponibil|sanction|출전 정지|징계|sancion|gesperrt/iu],
 ["INJURY",/injur|fitness doubt|ruled out|cedera|badai cedera|sakat|accident|lesion|verletz|부상|결장/iu],
 ["ROTATION",/rotat|rotasi|rotasyon|rotatie|academy|akademi|junior|youth players|canteran|reserve team|echipa de rezerve|gen[cç] oyuncu|로테이션|유스/iu],
 ["SQUAD",/squad crisis|krisis pemain|krisis cedera|lot decimat|lipsa de jucatori|eksik oyuncu|line.?up|susunan pemain|ilk 11|titular|선발 명단|alineacion/iu],
 ["COACH",/press conference|coach said|coach confirm|manager confirm|konferensi pers|pelatih|basin toplantisi|teknik direktor|antrenor|conferinta de presa|기자회견|entrenador/iu],
 ["CLUB",/unpaid wages|financial crisis|salary arrears|gaji tertunggak|krisis keuangan|mali kriz|salarii restante|demit|sacked|fired|istifa|재정난/iu]
];
const OFFENSIVE=/striker|forward|goalscorer|top scorer|penyerang|striker|forvet|golcu|atacant|golgheter|extrema|winger|delantero|공격수|득점왕/iu;
const normalize=s=>String(s||"").normalize("NFKD").replace(/\p{M}/gu,"").toLowerCase().replace(/[^\p{L}\p{N}]+/gu," ").trim();
const db=(env,s,...p)=>env.DB.prepare(s).bind(...p);
const iso=x=>{let n=Date.parse(x);return Number.isFinite(n)?new Date(n).toISOString():null};
const stamp=()=>new Date().toISOString();
const safeUrl=s=>{try{let u=new URL(s);if(u.protocol!=="https:"&&u.protocol!=="http:")return null;u.hash="";for(let k of [...u.searchParams.keys()])if(/^utm_|^(fbclid|gclid)$/i.test(k))u.searchParams.delete(k);return u.href.slice(0,1000)}catch{return null}};
const clean=s=>String(s||"").replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g,"$1").replace(/<[^>]*>/g," ").replace(/&(?:amp|lt|gt|quot|apos|nbsp);/g,x=>({"&amp;":"&","&lt;":"<","&gt;":">","&quot;":'"',"&apos;":"'","&nbsp;":" "}[x]||" ")).replace(/&#(\d+);/g,(_,n)=>{let v=Number(n);return v<=0x10ffff?String.fromCodePoint(v):""}).replace(/\s+/g," ").trim();
const tag=(s,n)=>s.match(new RegExp("<"+n+"(?:\\s[^>]*)?>([\\s\\S]*?)<\\/"+n+">","i"))?.[1]||"";
async function getFeed(name,url){
 const r=await fetch(url,{headers:{Accept:"application/rss+xml, application/xml, text/xml;q=0.9","User-Agent":"SB-Radar-News/1.0"},signal:AbortSignal.timeout(10000)});
 if(!r.ok)throw Error("HTTP "+r.status);
 const xml=(await r.text()).slice(0,800000);
 if(!/<rss[\s>]|<feed[\s>]/i.test(xml))throw Error("not RSS/Atom");
 const entries=[...xml.matchAll(/<(item|entry)(?:\s[^>]*)?>([\s\S]*?)<\/\1>/gi)].slice(0,35);
 return entries.map(x=>{let s=x[2];return {source:name,title:clean(tag(s,"title")).slice(0,320),description:clean(tag(s,"description")||tag(s,"summary")).slice(0,1200),url:safeUrl(clean(tag(s,"link"))||s.match(/<link[^>]+href=["']([^"']+)/i)?.[1]),published:iso(clean(tag(s,"pubDate")||tag(s,"published")||tag(s,"dc:date")||tag(s,"updated"))),indexed:null}});
}
function teams(row){return String(row.fixture||"").split("·").map(x=>x.trim()).filter(Boolean)}
function aliases(team){let n=normalize(team);return [...new Set([n,...(ALIASES[n]||[]).map(normalize)])].filter(x=>x.length>=4)}
function isMentioned(text,team){return aliases(team).some(a=>(" "+text+" ").includes(" "+a+" "))}
function classify(a){let n=normalize(a.title+" "+(a.description||""));let types=RULES.filter(x=>x[1].test(n)).map(x=>x[0]);return {types,offensive:OFFENSIVE.test(n),text:n}}
function concreteNews(a,c){
 const n=c.text;
 const evidence=/(?:\b(?:injur\w*|ruled out|will miss|out injured|cedera|sakat\w*|accidentat\w*|lesion\w*|lesao|lesionado\w*|desfalque\w*|verletz\w*|suspend\w*|skors\w*|cezali|sancion\w*|gesperrt|red card|kartu merah|kart merah|kirmizi kart|cartonas rosu|tarjeta roja|unpaid wages|salary arrears|gaji tertunggak|salarii restante|salarios atrasados|maas krizi|refus\w* to play|boicot\w*|boycott\w*|krisis pemain|krisis cedera|squad crisis|lot decimat|lipsa de jucatori|no players available|indisponibil\w*|ausent\w*|bajas|eksik oyuncu|rotat\w*|rotasi|rotasyon|rodizio|poupar titulares|poupa titulares|time reserva|equipe alternativa|equipo alternativo|formula alternativa|menaj\w* titular\w*|academy players|youth players|reserve team|jucatori din academie|junior\w*|akademi|canteran\w*)\b|부상|결장|출전 정지|로테이션|유스|재정난)/iu;
 return evidence.test(n);
}
function associate(a,rows,now,stats){
 let c=classify(a);
 if(!a.title||!a.url){stats.missing_title_or_url++;return null;}
 if(!c.types.length||!concreteNews(a,c)){stats.no_concrete_topic++;return null;}
 let anchor=a.published||a.indexed, anchorMs=Date.parse(anchor);
 if(!anchor||!Number.isFinite(anchorMs)||anchorMs<now-72*3600000||anchorMs>now+300000){stats.invalid_article_window++;return null;}
 let mention=false;
 const matches=rows.map(r=>({r,hit:teams(r).filter(t=>isMentioned(c.text,t))})).filter(x=>{
  if(!x.hit.length)return false;
  mention=true;
  const start=Date.parse(x.r.kickoff_utc);
  return start>anchorMs&&start-anchorMs<=72*3600000;
 });
 if(!matches.length){stats[mention?"no_fixture_in_window":"no_team_mention"]++;return null;}
 matches.sort((x,y)=>y.hit.length-x.hit.length||Date.parse(x.r.kickoff_utc)-Date.parse(y.r.kickoff_utc));
 let best=matches[0];
 // If one-team-only and several plausible fixtures, do not attach an ambiguous report.
 if(best.hit.length===1&&matches.slice(1).some(x=>x.hit.length===1&&String(x.r.event_id)!==String(best.r.event_id))){stats.ambiguous_single_team++;return null;}
 return {event_id:best.r.event_id,fixture:best.r.fixture,kickoff:best.r.kickoff_utc,club:best.hit.join(" / "),confidence:best.hit.length>1?"PAIR_MENTION":"TEAM_MENTION_REVIEW",categories:c.types.join(","),offensive:c.offensive?1:0,suspension:c.types.includes("RED_CARD")||c.types.includes("SUSPENSION")?"REVIEW_COMPETITION":"NOT_APPLICABLE",late:now>=Date.parse(best.r.kickoff_utc)?1:0};
}
async function gdelt(rows,tick){
 const future=rows.filter(r=>Date.parse(r.kickoff_utc)>Date.now());const names=[...new Set(future.flatMap(teams))].filter(t=>normalize(t).length>=6&&t.length<=60).sort((a,b)=>a.localeCompare(b));
 if(!names.length)return null;
 const size=8,batches=Math.ceil(names.length/size),offset=(tick%batches)*size;
 const group=names.slice(offset,offset+size).map(t=>'"'+t.replace(/["\\]/g,"")+'"');
 const query="("+group.join(" OR ")+') (injury OR suspended OR "red card" OR rotation OR academy OR lineup OR "press conference")';
 const url=new URL("https://api.gdeltproject.org/api/v2/doc/doc");
 for(let [k,v] of Object.entries({query,mode:"artlist",format:"json",maxrecords:"35",timespan:"48h",sort:"DateDesc"}))url.searchParams.set(k,v);
 const r=await fetch(url,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(15000)});
 if(!r.ok)throw Object.assign(Error("HTTP "+r.status),{providerStatus:r.status,retryAfter:r.headers.get("Retry-After")});
 const p=await r.json();if(!Array.isArray(p.articles))throw Error("invalid article list");
 return p.articles.map(a=>{let d=String(a.seendate||"");let m=d.match(/^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})Z$/);return {source:String(a.domain||"GDELT").slice(0,150),title:clean(a.title).slice(0,320),description:"",url:safeUrl(a.url),published:null,indexed:m?iso(m[1]+"-"+m[2]+"-"+m[3]+"T"+m[4]+":"+m[5]+":"+m[6]+"Z"):iso(d)}});
}
async function hash(s){let b=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s));return [...new Uint8Array(b)].map(x=>x.toString(16).padStart(2,"0")).join("")}
async function run(env,scheduledTime){
 let now=Date.now(),utc=stamp(),report={at:utc,status:"OK",calendar:0,feed_ok:0,feed_errors:[],articles:0,matched:0,new_rows:0};
 try{
  // Atomic per-slot claim prevents duplicate work. 96 slots/day, 5 fetches max/slot.
  let slot=Math.floor(scheduledTime/900000);
  let claim=await db(env,"INSERT OR IGNORE INTO sb_news_runs_v1(slot,started_utc,status) VALUES(?,?,'RUNNING')",slot,utc).run();
  if(!claim.meta?.changes)return {status:"SKIPPED",reason:"slot already processed"};
  const from=new Date(now-24*3600000).toISOString(),to=new Date(now+48*3600000).toISOString();
  let rows=(await db(env,"SELECT event_id,fixture,kickoff_utc FROM event_catalog WHERE sport_id=5 AND kickoff_utc>=? AND kickoff_utc<? ORDER BY kickoff_utc LIMIT 1200",from,to).all()).results||[];
  report.calendar=rows.length;
  // Existing telemetry doubles as bounded recovery state. Missing/old reports are backward-compatible.
  const history=await db(env,"SELECT report_json FROM sb_news_runs_v1 WHERE slot>=? AND slot<? ORDER BY slot DESC LIMIT 8",slot-8,slot).all();
  let stored=null;
  for(const entry of history.results||[]){
   try{const state=JSON.parse(entry.report_json||"null")?.gdelt?.policy;if(state){stored=state;break;}}catch{}
  }
  const decision=providerDecision(stored,now);
  const sources=FEEDS.map(([n,u])=>[n,()=>getFeed(n,u)]);
  if(decision.attempt)sources.push(["GDELT",()=>gdelt(rows,slot)]);
  report.gdelt={outcome:decision.attempt?"not_started":"cooldown",policy:stored};
  const res=await Promise.allSettled(sources.map(async ([n,f])=>({name:n,items:await f()})));
  const found=[];
  res.forEach((v,i)=>{
   const name=sources[i][0],isGdelt=name==="GDELT";
   if(v.status==="fulfilled"){
    if(isGdelt){
     if(v.value.items===null){report.gdelt.outcome="no_candidates";return;}
     report.gdelt={outcome:"ok",policy:recordProvider(stored,{ok:true})};
    }
    report.feed_ok++;found.push(...v.value.items);
   }else{
    if(isGdelt){
     const policy=recordProvider(stored,{status:v.reason?.providerStatus,retry_after:v.reason?.retryAfter});
     report.gdelt={outcome:policy.state,policy};
    }
    report.feed_errors.push(name+": "+String(v.reason?.message||v.reason).slice(0,120));
   }
  });
  report.articles=found.length;
  const stats=report.association={missing_title_or_url:0,no_concrete_topic:0,invalid_article_window:0,no_team_mention:0,no_fixture_in_window:0,ambiguous_single_team:0,duplicate_url_event:0,matched_pair:0,matched_single_team:0,write_cap:0};
  let ops=[],seen=new Set();
  for(let a of found){
   let m=associate(a,rows,now,stats);if(!m)continue;
   let key=await hash(m.event_id+"|"+a.url);
   if(seen.has(key)){stats.duplicate_url_event++;continue;}
   seen.add(key);report.matched++;
   stats[m.confidence==="PAIR_MENTION"?"matched_pair":"matched_single_team"]++;
   if(ops.length>=8){stats.write_cap++;continue;}
   ops.push(db(env,"INSERT OR IGNORE INTO sb_news_items_v1(id,event_id,fixture,kickoff_utc,club,title,source,url,published_utc,indexed_utc,first_seen_utc,categories,offensive_mention,suspension_status,match_status,late) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",key,m.event_id,m.fixture,m.kickoff,m.club,a.title,a.source,a.url,a.published,a.indexed,utc,m.categories,m.offensive,m.suspension,m.confidence,m.late));
  }
  if(ops.length){let r=await env.DB.batch(ops);report.new_rows=r.reduce((n,x)=>n+Number(x.meta?.changes||0),0)}
  const complete=report.feed_errors.length===0&&report.gdelt.outcome!=="cooldown";
  report.status=complete?"OK":report.feed_ok?"PARTIAL":"ERROR";
  await db(env,"UPDATE sb_news_runs_v1 SET status=?,report_json=? WHERE slot=?",report.status,JSON.stringify(report),slot).run();
  // Retention of telemetry only; articles preserved.
  if(slot%96===0)await db(env,"DELETE FROM sb_news_runs_v1 WHERE slot<?",slot-96*14).run();
 }catch(e){report.status="ERROR";report.error=String(e?.message||e).slice(0,200);try{await db(env,"UPDATE sb_news_runs_v1 SET status='ERROR',report_json=? WHERE slot=?",JSON.stringify(report),Math.floor(scheduledTime/900000)).run()}catch{}}
 return report;
}
const headers={"Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Content-Type":"application/json; charset=utf-8"};
function response(x,status=200){return new Response(JSON.stringify(x),{status,headers})}
export default {
 async scheduled(controller,env,ctx){ctx.waitUntil(run(env,controller.scheduledTime||Date.now()))},
 async fetch(req,env){
  const u=new URL(req.url);
  if(req.method!=="GET")return response({error:"method"},405);
  if(u.pathname==="/health"){let last=await db(env,"SELECT started_utc,status,report_json FROM sb_news_runs_v1 ORDER BY slot DESC LIMIT 1").first();let c=await db(env,"SELECT COUNT(*) n FROM sb_news_items_v1").first();return response({service:"SB_RADAR_BREAKING_NEWS_V1",schedule:"*/15 * * * *",max_fetches_per_run:5,max_new_rows_per_run:8,provider_cost:"no paid providers",last:last?{at:last.started_utc,status:last.status,report:JSON.parse(last.report_json||"null")}:null,articles:c?.n||0})}
  if(u.pathname==="/api/news"){let id=u.searchParams.get("event_id");if(id&&!/^\d{1,16}$/.test(id))return response({error:"invalid event"},400);let q=id?db(env,"SELECT * FROM sb_news_items_v1 WHERE event_id=? ORDER BY first_seen_utc DESC LIMIT 30",id):db(env,"SELECT * FROM sb_news_items_v1 WHERE first_seen_utc>=? ORDER BY first_seen_utc DESC LIMIT 30",new Date(Date.now()-48*3600000).toISOString());return response({items:(await q.all()).results||[]})}
  return response({error:"not found"},404);
 }
};
