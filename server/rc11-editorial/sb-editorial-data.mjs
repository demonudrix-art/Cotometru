export function projectEditorial(row,id,kickoff){
 const parse=x=>{try{return typeof x==="string"?JSON.parse(x):x||null}catch{return null}};
 const str=x=>typeof x==="string"?x.trim().slice(0,2000):"";
 const url=x=>typeof x==="string"&&x.startsWith("https://")&&x.length<2048?x:null;
 const urls=x=>Array.isArray(x)?[...new Set(x.map(url).filter(Boolean))].slice(0,12):[];
 const date=x=>typeof x==="string"&&/^\d{4}-\d{2}-\d{2}$/.test(x)&&Number.isFinite(Date.parse(x))&&new Date(x).toISOString().slice(0,10)===x?x:null;
 const checked=x=>Number.isFinite(Date.parse(x))?x:null;
 const before=x=>date(x)&&Number.isFinite(Date.parse(kickoff))&&Date.parse(x)<Date.parse(kickoff);
 const doc=parse(row?.editorial_json)||{};
 const pack=parse(row?.sports_lineups_json);
 const l=pack?.data||pack||doc.lineups;
 const list=x=>Array.isArray(x)?x.filter(n=>typeof n==="string"&&n.trim()&&n.length<=120).map(n=>n.trim()).slice(0,30):null;
 const team=x=>{
  if(!x||!Array.isArray(x.starting_xi)||x.starting_xi.length!==11||!x.starting_xi.every(n=>typeof n==="string"&&n.trim()&&n.length<=120)||new Set(x.starting_xi.map(n=>n.trim().toLowerCase())).size!==11)return null;
  const f=typeof x.formation==="string"&&/^[1-9](?:-[1-9]){1,4}$/.test(x.formation)&&x.formation.split("-").reduce((s,n)=>s+Number(n),0)===10?x.formation:null;
  return {formation:f,starting_xi:x.starting_xi.map(n=>n.trim()),reserves:list(x.reserves),absent:list(x.absent),checked_utc:checked(x.checked_utc)||checked(pack?.checked_utc)||checked(row?.sports_lineups_checked_utc)||(!pack?checked(row?.editorial_checked_utc):null)};
 };
 let lineups=null;
 if(l&&["XI_REPORTED","XI_CONFIRMED"].includes(l.evidence)&&urls(l.source_urls).length){
  const home=team(l.home),away=team(l.away);
  if(home||away)lineups={evidence:l.evidence,source_urls:urls(l.source_urls),checked_utc:checked(pack?.checked_utc)||checked(row?.sports_lineups_checked_utc)||(!pack?checked(row?.editorial_checked_utc):null),home,away};
 }
 const side=x=>x&&Number.isInteger(x.changed)&&Number.isInteger(x.retained)&&x.changed>=0&&x.retained>=0&&x.changed+x.retained===11?{club:str(x.club),changed:x.changed,retained:x.retained,goalkeeper_changed:typeof x.goalkeeper_changed==="boolean"?x.goalkeeper_changed:null,comparison_date:date(x.comparison_date)}:null;
 const rot=doc.rotation;
 const rotation=rot?.evidence==="XI_COMPARISON"&&rot.basis==="LAST_COMPETITIVE_XI"&&urls(rot.source_urls).length?{home:side(rot.home),away:side(rot.away),home_youth_min:Number.isInteger(rot.home_youth_min)&&rot.home_youth_min>=0&&rot.home_youth_min<=11?rot.home_youth_min:null,source_urls:urls(rot.source_urls),checked_utc:checked(row?.editorial_checked_utc)}:null;
 const compare=x=>{
  if(!Array.isArray(x))return [];
  const seen=new Set();
  return x.filter(a=>a&&before(a.date)&&str(a.opponent)&&str(a.competition)&&a.competitive===true&&Number.isInteger(a.changed)&&a.changed>=0&&a.changed<=11&&url(a.source_url)).sort((a,b)=>b.date.localeCompare(a.date)).filter(a=>{const key=a.date+"|"+a.opponent+"|"+a.competition;if(seen.has(key))return false;seen.add(key);return true}).slice(0,3).map(a=>({date:a.date,opponent:str(a.opponent),competition:str(a.competition),competitive:true,changed:a.changed,retained:11-a.changed,source_url:url(a.source_url)}));
 };
 const comparison={home:compare(doc.comparison?.home),away:compare(doc.comparison?.away)};
 const seen=new Set(),h2h=(Array.isArray(doc.h2h)?doc.h2h:[]).filter(a=>a&&before(a.date)&&str(a.competition)&&str(a.home)&&str(a.away)&&/^\d{1,2}\s*[-–:]\s*\d{1,2}$/.test(str(a.score))&&url(a.source_url)).sort((a,b)=>b.date.localeCompare(a.date)).filter(a=>{const k=a.date+"|"+a.home+"|"+a.away;if(seen.has(k))return false;seen.add(k);return true}).slice(0,12).map(a=>({date:a.date,competition:str(a.competition),home:str(a.home),away:str(a.away),score:str(a.score),source_url:url(a.source_url)}));
 const textList=x=>Array.isArray(x)?x.filter(a=>typeof a==="string"&&a.trim()).slice(0,8).map(str):[];
 const notes={confirmed:textList(doc.confirmed),context:textList(doc.context),sources:Array.isArray(doc.sources)?doc.sources.filter(x=>url(x?.url)).slice(0,12).map(x=>({label:str(x.label),url:url(x.url)})):[],checked_utc:checked(row?.editorial_checked_utc)};
 return {event_id:id,kickoff_utc:kickoff,rotation,lineups,comparison,h2h,notes};
}

export async function loadEditorial(db,id,kickoff){
 if(!Number.isSafeInteger(Number(id))||Number(id)<1||!Number.isFinite(Date.parse(kickoff)))throw Error("INVALID_FIXTURE");
 const row=await db.prepare("SELECT j.summary_json AS editorial_json,j.checked_utc AS editorial_checked_utc,sl.lineups_json AS sports_lineups_json,sl.checked_utc AS sports_lineups_checked_utc FROM event_catalog e LEFT JOIN sb_news_investigations_v1 j ON j.event_id=e.event_id AND julianday(j.kickoff_utc)=julianday(e.kickoff_utc) LEFT JOIN sb_sports_lineups_v1 sl ON sl.event_id=e.event_id AND julianday(sl.kickoff_utc)=julianday(e.kickoff_utc) WHERE e.event_id=? AND julianday(e.kickoff_utc)=julianday(?) ORDER BY sl.checked_utc DESC,j.checked_utc DESC LIMIT 1").bind(id,kickoff).first();
 if(!row)return null;
 return projectEditorial(row,id,kickoff);
}

export function verifyExpectedKickoff(expected,actual){return expected===null||expected===undefined||(Number.isFinite(Date.parse(expected))&&Number.isFinite(Date.parse(actual))&&Date.parse(expected)===Date.parse(actual))}
