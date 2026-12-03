/* Additive, read-only Breaking News widget for the existing SB Radar Worker. */
const db=(env,s,...p)=>env.DB.prepare(s).bind(...p);
export async function sbBreakingNewsApi(req,env){
 const u=new URL(req.url),id=u.searchParams.get("event_id");
 if(id&&!/^\d{1,16}$/.test(id))return Response.json({error:"invalid event"}, {status:400});
 try{
  const columns="event_id,fixture,kickoff_utc,club,title,source,url,published_utc,indexed_utc,first_seen_utc,categories,offensive_mention,suspension_status,match_status,late";
  const q=id?db(env,"SELECT "+columns+" FROM sb_news_items_v1 WHERE event_id=? ORDER BY first_seen_utc DESC LIMIT 30",id):db(env,"SELECT "+columns+" FROM sb_news_items_v1 WHERE first_seen_utc>=? ORDER BY late ASC,first_seen_utc DESC LIMIT 30",new Date(Date.now()-48*3600000).toISOString());
  const [rows,last]=await Promise.all([q.all(),db(env,"SELECT started_utc,status,report_json FROM sb_news_runs_v1 ORDER BY slot DESC LIMIT 1").first()]);
  let report=null;try{report=JSON.parse(last?.report_json||"null")}catch{}
  return Response.json({items:rows.results||[],health:last?{at:last.started_utc,status:last.status,feed_ok:report?.feed_ok??null}:null},{headers:{"Cache-Control":"public,max-age=60","X-Content-Type-Options":"nosniff"}});
 }catch{return Response.json({items:[],error:"NEWS_DATA_UNAVAILABLE"},{status:503,headers:{"Cache-Control":"no-store"}})}
}
const CSS="<style id='sbBreakingNewsStyle'>#sbBreakingNews{border:1px solid #6f343f;background:linear-gradient(145deg,#241923,#101723);color:#f7ecf2;border-radius:13px;margin:9px 0;padding:11px;box-shadow:0 3px 14px #0002;font-family:Inter,Arial,sans-serif;font-size:12px;box-sizing:border-box}#sbBreakingNews *{box-sizing:border-box}#sbBreakingNews .bn-header{display:flex;align-items:center;justify-content:space-between;gap:8px;font-size:12px;font-weight:800;letter-spacing:.7px;color:#ff8b95}#sbBreakingNews .bn-sub{font-size:10px;color:#aeb9c8;margin:5px 0 7px;line-height:1.35}#sbBreakingNews .bn-card{padding:9px 0;border-top:1px solid #ffffff18}#sbBreakingNews .bn-fixture{font-size:13px;color:#fff;font-weight:800;text-decoration:none;display:block;margin:0 0 5px}#sbBreakingNews .bn-fixture:focus-visible,#sbBreakingNews a:focus-visible{outline:2px solid #ffb3bb}#sbBreakingNews .bn-title{display:block;color:#e8eaf0;text-decoration:none;line-height:1.4;margin-top:5px;font-size:12px;overflow-wrap:anywhere}#sbBreakingNews .bn-meta{font-size:10px;color:#aeb9c8;line-height:1.45;margin:3px 0}#sbBreakingNews .bn-kind{font-size:10px;font-weight:750;color:#ffd2a1}#sbBreakingNews .bn-archive{font-size:10px;color:#aeb9c8}#sbBreakingNews details>summary{cursor:pointer;color:#d3d9e3;font-weight:700;margin:7px 0}#sbBreakingNews .bn-link{color:#ffb6bf;text-decoration:none;font-size:11px;display:inline-block;margin-top:5px}#sbBreakingNews{position:relative;overflow:hidden;padding:0;box-shadow:0 0 16px #f0445524,inset 0 1px 0 #ff7b7822}#sbBreakingNews .bn-shell>summary{position:relative;display:flex;align-items:center;justify-content:space-between;gap:8px;min-height:44px;padding:10px 12px;margin:0;list-style:none;background:linear-gradient(110deg,#3b1725,#201825 55%,#111b29);color:#ff929d;overflow:hidden}#sbBreakingNews .bn-shell>summary::-webkit-details-marker{display:none}#sbBreakingNews .bn-shell>summary:focus-visible{outline:2px solid #ffc0c5;outline-offset:-3px}#sbBreakingNews .bn-shell>summary::after{content:'';position:absolute;inset:0;pointer-events:none;background:linear-gradient(105deg,transparent 35%,#ffb2b21a 50%,transparent 65%);transform:translateX(-100%);animation:bnSweep 6s ease-in-out 2}#sbBreakingNews .bn-header{position:relative;flex:1;min-width:0}#sbBreakingNews .bn-count{color:#fbd5d9;font-size:10px;white-space:nowrap}#sbBreakingNews .bn-dot{display:inline-block;width:7px;height:7px;border-radius:50%;background:#ff6578;box-shadow:0 0 9px #ff6578;margin-right:6px;vertical-align:1px}#sbBreakingNews .bn-chevron{width:8px;height:8px;border-right:2px solid currentColor;border-bottom:2px solid currentColor;transform:rotate(45deg);margin:0 3px 4px;transition:transform .18s ease;flex-shrink:0}#sbBreakingNews .bn-shell[open]>summary .bn-chevron{transform:rotate(225deg);margin-bottom:0}#sbBreakingNews .bn-panel{padding:0 11px 9px}#sbBreakingNews .bn-shell[open]>.bn-panel{animation:bnReveal .2s ease-out}@keyframes bnSweep{0%,30%{transform:translateX(-100%)}70%,100%{transform:translateX(100%)}}@keyframes bnReveal{from{opacity:0;transform:translateY(-3px)}to{opacity:1;transform:translateY(0)}}@media(prefers-reduced-motion:reduce){#sbBreakingNews .bn-shell>summary::after,#sbBreakingNews .bn-shell[open]>.bn-panel{animation:none}#sbBreakingNews .bn-chevron{transition:none}}</style>";
function browser(){
 const p=new URLSearchParams(location.search),id=p.get("event_id");
 const match=p.get("cutremur")==="1"||(p.get("tab")==="live"&&p.get("bet_id")==="0"&&id);
 const kinds={RED_CARD:"Cartonaș roșu",SUSPENSION:"Suspendare",INJURY:"Accidentare",ROTATION:"Rotație / juniori",SQUAD:"Situația lotului",COACH:"Declarație antrenor",CLUB:"Situația clubului"};
 function el(tag,cls,content){const n=document.createElement(tag);if(cls)n.className=cls;if(content!==undefined)n.textContent=content;return n}
 function date(s){const t=new Date(s);return s&&Number.isFinite(t.getTime())?t.toLocaleString("ro-RO",{timeZone:"Europe/Bucharest",day:"2-digit",month:"2-digit",hour:"2-digit",minute:"2-digit"}):"necunoscut"}
 function safe(href){try{let u=new URL(href);return ["http:","https:"].includes(u.protocol)?u.href:null}catch{return null}}
 function link(text,href,cls,external){let a=el("a",cls,text);a.href=href;if(external){a.target="_blank";a.rel="noopener noreferrer"}return a}
 function renderCard(group,container){
  let x=group[0],card=el("div","bn-card"),path="/app?cutremur=1&event_id="+encodeURIComponent(x.event_id);
  if(match)card.append(el("div","bn-fixture",x.fixture.replace("·"," – ")));
  else card.append(link(x.fixture.replace("·"," – ")+"  ›",path,"bn-fixture",false));
  let all=[...new Set(group.flatMap(y=>String(y.categories||"").split(",")))].filter(y=>kinds[y]);
  card.append(el("div","bn-kind",all.map(y=>kinds[y]).join(" · ")));
  for(let y of group.slice(0,3)){
   const u=safe(y.url);
   if(u)card.append(link(y.title,u,"bn-title",true));
   else card.append(el("div","bn-title",y.title));
   let meta=y.source+" · "+(y.published_utc?"Publicat "+date(y.published_utc):"Indexat "+date(y.indexed_utc)+" (publicare neconfirmată)")+" · Detectat "+date(y.first_seen_utc);
   if(y.late)meta+=" · Retrospectiv";
   if(y.match_status==="TEAM_MENTION_REVIEW")meta+=" · Asociere de verificat";
   card.append(el("div","bn-meta",meta));
   if(y.offensive_mention)card.append(el("div","bn-meta","Mențiune jucător ofensiv; importanța necesită confirmare."));
   if(y.suspension_status==="REVIEW_COMPETITION")card.append(el("div","bn-meta","Suspendarea la acest meci nu este încă confirmată."));
  }
  if(!match)card.append(link("Deschide fișa meciului / grafic",path,"bn-link",false));
  container.append(card);
 }
 async function start(){
  if(document.getElementById("sbBreakingNews"))return;
  const target=match?(document.querySelector("main")||document.body):document.getElementById("live");
  if(!target)return;
  const root=el("section");root.id="sbBreakingNews";
  const shell=el("details","bn-shell"),summary=el("summary"),head=el("span","bn-header"),label=el("span"),count=el("span","bn-count","Se încarcă…"),chevron=el("span","bn-chevron");
  const dot=el("span","bn-dot");dot.setAttribute("aria-hidden","true");label.append(dot,document.createTextNode("BREAKING NEWS"));
  count.setAttribute("aria-live","polite");chevron.setAttribute("aria-hidden","true");head.append(label,count);summary.append(head,chevron);
  const panel=el("div","bn-panel"),body=el("div"),status=el("div","bn-sub","Se încarcă sursele de știri...");
  shell.open=Boolean(match&&id);panel.append(status,body);shell.append(summary,panel);root.append(shell);target.prepend(root);
  async function load(){
   try{
    let r=await fetch("/api/breaking-news"+(match&&id?"?event_id="+encodeURIComponent(id):""),{cache:"no-cache"});
    if(!r.ok)throw Error("unavailable");let data=await r.json();let h=data.health;
    status.textContent=h?"Ultima scanare: "+date(h.at)+" · "+h.status+(h.feed_ok!==null?" · Surse OK: "+h.feed_ok+"/5":""):"Colector instalat · prima scanare în așteptare";
    body.replaceChildren();let groups=new Map();
    for(let n of data.items||[]){if(!n.event_id||!n.fixture)continue;let key=String(n.event_id);if(!groups.has(key))groups.set(key,[]);groups.get(key).push(n)}
    let current=[...groups.values()].filter(g=>g.some(x=>!x.late)),past=[...groups.values()].filter(g=>g.every(x=>x.late));
    count.textContent=groups.size+" "+(groups.size===1?"meci":"meciuri")+" · "+[...groups.values()].reduce((sum,g)=>sum+g.length,0)+" știri";
    if(match){for(let g of [...current,...past])renderCard(g,body);if(!groups.size)body.append(el("div","bn-sub","Nu există încă știri asociate acestui meci."));return}
    if(!current.length)body.append(el("div","bn-sub","Nicio știre nouă asociată înainte de start."));
    for(let g of current.slice(0,4))renderCard(g,body);
    if(current.length>4){let d=el("details");d.append(el("summary","","Mai multe știri ("+(current.length-4)+")"));for(let g of current.slice(4))renderCard(g,d);body.append(d)}
    if(past.length){let d=el("details");d.append(el("summary","","Arhivă retrospectivă ("+past.length+")"));for(let g of past)renderCard(g,d);body.append(d)}
   }catch{count.textContent="Indisponibil";status.textContent="Datele de știri sunt momentan indisponibile."; }
  }
  await load();
  setInterval(()=>{if(!document.hidden&&root.isConnected)load()},300000);
 }
 if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
}
export function sbBreakingNewsInject(html){
 if(typeof html!=="string"||html.includes("id='sbBreakingNewsStyle'"))return html;
 const script="<script>("+browser.toString()+")();</"+"script>";
 return html.replace("</body>",CSS+script+"</body>");
}
