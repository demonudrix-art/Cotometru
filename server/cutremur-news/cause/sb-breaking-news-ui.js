/* Additive, read-only Breaking News widget for the existing SB Radar Worker. */
const db=(env,s,...p)=>env.DB.prepare(s).bind(...p);
export async function sbBreakingNewsApi(req,env){
 const u=new URL(req.url),id=u.searchParams.get("event_id");
 if(id&&!/^\d{1,16}$/.test(id))return Response.json({error:"invalid event"}, {status:400});
 try{
  const columns="event_id,fixture,kickoff_utc,club,title,source,url,published_utc,indexed_utc,first_seen_utc,categories,offensive_mention,suspension_status,match_status,late";
  const q=id?db(env,"SELECT "+columns+" FROM sb_news_items_v1 WHERE event_id=? AND match_status IN ('MANUAL_VERIFIED','RETROSPECTIVE_VERIFIED') AND categories <> '' ORDER BY first_seen_utc DESC LIMIT 30",id):db(env,"SELECT "+columns+" FROM sb_news_items_v1 WHERE first_seen_utc>=? AND match_status IN ('MANUAL_VERIFIED','RETROSPECTIVE_VERIFIED') AND categories <> '' ORDER BY CASE WHEN kickoff_utc>=? AND late=0 THEN 0 ELSE 1 END,kickoff_utc ASC,first_seen_utc DESC LIMIT 30",new Date(Date.now()-48*3600000).toISOString(),new Date().toISOString());
  const [rows,last]=await Promise.all([q.all(),db(env,"SELECT started_utc,status,report_json FROM sb_news_runs_v1 ORDER BY slot DESC LIMIT 1").first()]);
  let report=null;try{report=JSON.parse(last?.report_json||"null")}catch{}
  let snapshotHistory=null;
  if(id&&u.searchParams.get("snapshots")==="1"){
   try{
    const event=await db(env,"SELECT event_id,fixture,kickoff_utc FROM event_catalog WHERE event_id=? AND sport_id=5",id).first();
    const result=event?await db(env,"SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? ORDER BY captured_utc DESC LIMIT 241",id).all():{results:[]};
    const history=result.results||[];
    snapshotHistory={event:event||null,points:history.slice(0,240).reverse(),truncated:history.length>240};
   }catch{snapshotHistory={error:"SNAPSHOTS_UNAVAILABLE"};}
  }
  let coachContext=null;
  if(id&&u.searchParams.get("snapshots")==="1"){
   try{const c=await db(env,"SELECT club,coach,historical_date,historical_fixture,score,club_result,rotation_type,context,source_url,result_url,verification FROM sb_news_coach_context_v1 WHERE event_id=? ORDER BY historical_date DESC LIMIT 20",id).all();coachContext={items:c.results||[]};}catch{coachContext={error:"COACH_CONTEXT_UNAVAILABLE"};}
  }
  let confirmedObservation=null;
  if(id&&u.searchParams.get("snapshots")==="1"){
   try{confirmedObservation=await db(env,"SELECT event_id,detected_utc,baseline_utc,lead_min FROM sb_cutremur_extreme_v2 WHERE event_id=? LIMIT 1",id).first()||null;}catch{confirmedObservation={error:"OBSERVATION_UNAVAILABLE"};}
  }
  let investigation=null;if(id){try{investigation=await db(env,"SELECT a.event_id,a.detected_utc,j.status,j.last_checked_utc,j.candidate_count,j.attempts FROM sb_cutremur_extreme_v2 a LEFT JOIN sb_news_alert_research_v1 j ON j.event_id=a.event_id WHERE a.event_id=? LIMIT 1",id).first()}catch{investigation={status:"UNAVAILABLE"}}}
  if(investigation&&investigation.event_id){
   try {
    const row=await db(env,"SELECT state,checked_utc,next_due_utc,kickoff_utc,summary_json FROM sb_news_investigations_v1 WHERE event_id=? LIMIT 1",id).first();
    if(row){
     const x=JSON.parse(row.summary_json);
     const clip=v=>Array.isArray(v)?v.filter(y=>typeof y==="string"&&y.trim()).slice(0,6).map(y=>y.trim().slice(0,450)):[];
     const sources=Array.isArray(x?.sources)?x.sources.slice(0,10).flatMap(y=>{try{const u=new URL(y?.url);return u.protocol==="https:"&&!u.username&&!u.password&&typeof y?.label==="string"&&y.label.trim()?[{label:y.label.trim().slice(0,130),url:u.href}]:[]}catch{return []}}):[];
     const active=["XI_PENDING","XI_PARTIAL"].includes(row.state), after=Date.parse(row.kickoff_utc)<=Date.now();
     const editorial_state=active&&after?(row.state==="XI_PARTIAL"?"KICKOFF_XI_PARTIAL":"KICKOFF_NO_XI"):row.state;
     investigation.editorial={state:editorial_state,checked_utc:row.checked_utc,next_due_utc:!after?row.next_due_utc:null,confirmed:clip(x?.confirmed),context:clip(x?.context),unconfirmed:clip(x?.unconfirmed),sources};
    }
   } catch { /* Editorial cache is optional; the original API must remain available. */ }
   investigation.cause_label="Motiv neconfirmat";
   try{
    const p=await db(env,"SELECT p.source_url,p.summary_ro,p.verified_utc FROM sb_cutremur_cause_proof_v1 p JOIN sb_cutremur_extreme_v2 a USING(event_id) WHERE p.event_id=? AND p.proof_kind='OPERATOR_EXPLICIT' AND p.revoked_utc IS NULL AND julianday(p.kickoff_utc)=julianday(a.kickoff_utc) AND julianday(p.detected_utc)=julianday(a.detected_utc) AND p.verified_utc<=? LIMIT 1",id,new Date().toISOString()).first();
    if(p){const u=new URL(p.source_url);
      if(u.protocol==="https:"&&!u.username&&!u.password&&["superbet.ro","www.superbet.ro","superbet.com","www.superbet.com"].includes(u.hostname)&&typeof p.summary_ro==="string"&&p.summary_ro.length>=20&&p.summary_ro.length<=420){
       investigation.cause_label="Motiv confirmat";investigation.verified_cause={summary:p.summary_ro,source:u.href,verified_utc:p.verified_utc};
      }}
   }catch{/* No proof is never an error or positive cause. */}

  }
  const publishedItems=(rows.results||[]).map(x=>{
   if(!investigation?.detected_utc)return x;
   const published=x.published_utc?Date.parse(x.published_utc):NaN, detected=Date.parse(investigation.detected_utc);
   return {...x,publication_vs_alert:!Number.isFinite(published)||!Number.isFinite(detected)?"UNKNOWN":published<detected?"BEFORE":published>detected?"AFTER":"AT_ALERT"};
  });
 return Response.json({investigation,items:publishedItems,snapshot_history:snapshotHistory,coach_context:coachContext,confirmed_observation:confirmedObservation,health:last?{at:last.started_utc,status:last.status,feed_ok:report?.feed_ok??null}:null},{headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
 }catch{return Response.json({items:[],error:"NEWS_DATA_UNAVAILABLE"},{status:503,headers:{"Cache-Control":"no-store"}})}
}
const CSS="<style id='sbBreakingNewsStyle'>\n#sbBreakingNews{position:relative;isolation:isolate;box-sizing:border-box;margin:12px 0 16px;padding:13px;border:1px solid #674b51;border-radius:20px;background:radial-gradient(ellipse at 0% 0%,#6a26312e,transparent 58%),linear-gradient(155deg,#1c1b29,#101824);color:#eaf1fa;box-shadow:0 12px 30px #0003;font:14px/1.45 system-ui,sans-serif}\n#sbBreakingNews *{box-sizing:border-box}#sbBreakingNews h2,#sbBreakingNews h3,#sbBreakingNews p{margin:0}#sbBreakingNews a:focus-visible,#sbBreakingNews button:focus-visible,#sbBreakingNews summary:focus-visible{outline:2px solid #ffbdc3;outline-offset:3px}\n#sbBreakingNews .bn-header{display:flex;align-items:center;gap:10px}#sbBreakingNews .bn-mark{display:grid;place-items:center;width:42px;height:42px;flex-shrink:0;border:1px solid #a34a55;border-radius:13px;background:#472431;color:#ffc3bc;font-size:23px;box-shadow:0 0 15px #f86c6b24}#sbBreakingNews .bn-headcopy{flex:1;min-width:0}#sbBreakingNews .bn-kicker{font-size:10px;letter-spacing:1.6px;color:#c5a9a7;font-weight:800}#sbBreakingNews .bn-heading{font-size:20px;color:#fff4f1;letter-spacing:-.3px;font-weight:850}#sbBreakingNews .bn-refresh{width:38px;height:38px;border:1px solid #654950;border-radius:12px;background:#242332;color:#ffcbcb;font-size:21px;cursor:pointer}#sbBreakingNews .bn-sub{color:#9eafbf;font-size:11px;margin:9px 0 13px}#sbBreakingNews .bn-date-group{color:#d5c1a8;font-size:11px;font-weight:800;text-transform:uppercase;letter-spacing:.8px;margin:13px 0 7px}\n#sbBreakingNews .bn-card{padding:13px;margin:8px 0;border:1px solid #344354;border-radius:15px;background:linear-gradient(150deg,#222b39,#151d2b);box-shadow:0 5px 12px #0002;overflow:hidden}#sbBreakingNews .bn-next{border-color:#b48761;box-shadow:0 0 18px #e4ab6320}#sbBreakingNews .bn-when{display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:8px}#sbBreakingNews .bn-clock{font:800 21px/1 system-ui;color:#ffd9a3;font-variant-numeric:tabular-nums}#sbBreakingNews .bn-day{font-size:11px;color:#b5c3d4}#sbBreakingNews .bn-countdown{margin-left:auto;font-size:10px;font-weight:700;color:#e3c9a6;background:#302b29;border:1px solid #63513d;border-radius:20px;padding:4px 8px}#sbBreakingNews .bn-fixture{font-size:16px;line-height:1.3;font-weight:800;color:#f5f7fb;overflow-wrap:anywhere}\n#sbBreakingNews .bn-tags{display:flex;flex-wrap:wrap;gap:5px;margin:9px 0}#sbBreakingNews .bn-tag{font-size:10px;font-weight:750;border:1px solid #596374;border-radius:6px;padding:3px 7px;color:#d7e5f4;background:#273346}#sbBreakingNews .bn-injury,#sbBreakingNews .bn-red_card{background:#502a36;border-color:#98515e;color:#ffc5c5}#sbBreakingNews .bn-suspension,#sbBreakingNews .bn-rotation{background:#42362a;border-color:#826442;color:#ffe0ac}#sbBreakingNews .bn-article{margin:8px 0 12px;padding-top:9px;border-top:1px solid #ffffff12}#sbBreakingNews .bn-club{font-size:10px;letter-spacing:.6px;text-transform:uppercase;color:#b7c8df;font-weight:800;margin-bottom:4px}#sbBreakingNews .bn-title{font-size:13px;color:#e7edf5;line-height:1.55;overflow-wrap:anywhere}#sbBreakingNews .bn-warning{font-size:11px;color:#ffdcac;padding:7px 8px;border-left:2px solid #ba915b;background:#ad733415;margin:7px 0}#sbBreakingNews .bn-meta{font-size:11px;color:#aab8ca;margin-top:8px}#sbBreakingNews summary{cursor:pointer}#sbBreakingNews .bn-provenance{overflow-wrap:anywhere;margin:5px 0}#sbBreakingNews .bn-source,#sbBreakingNews .bn-back{color:#e8bc78;font-weight:650;display:inline-block;margin:4px 0}\n#sbBreakingNews .bn-button{display:flex;align-items:center;justify-content:center;position:relative;min-height:44px;text-decoration:none!important;border-radius:11px;border:1px solid #b98c65;background:linear-gradient(115deg,#533a35,#82553e,#533a35);background-size:200% 100%;color:#fff3dc!important;font-size:13px;font-weight:800;box-shadow:0 4px 13px #d69a4628;transition:background-position .35s,transform .15s,box-shadow .25s}#sbBreakingNews .bn-button:hover{background-position:100% 0;box-shadow:0 0 20px #e0b26a45}#sbBreakingNews .bn-button:active{transform:scale(.985)}#sbBreakingNews .bn-more{margin-top:12px;color:#bccbd9;font-size:12px}#sbBreakingNews .bn-more>summary{padding:9px;border-radius:10px;background:#1a2532;font-weight:700}#sbBreakingNews .bn-empty,#sbBreakingNews .bn-eventid{font-size:12px;color:#aebdcb;padding:8px 0}body:has(#sbBreakingNews) #sbWinterSleigh{opacity:0!important;visibility:hidden!important}@media(prefers-reduced-motion:reduce){#sbBreakingNews *{transition:none!important}}\n</style>";
function browser(){
  const p=new URLSearchParams(location.search);
  const detail=p.get("news_event"), cutremur=p.get("tab")==="cutremur", actual=p.get("event_id")&&(p.get("cutremur")==="1"||(p.get("tab")==="live"&&p.get("bet_id")==="0"));
  if(!cutremur&&!actual&&!detail)return;
  const id=detail||(actual?p.get("event_id"):null);
  const kinds={RED_CARD:"Cartonaș roșu",SUSPENSION:"Suspendare",INJURY:"Accidentare",ROTATION:"Rotație / juniori",SQUAD:"Situația lotului",COACH:"Declarație antrenor",CLUB:"Situația clubului"};
  function el(tag,cls,content){const n=document.createElement(tag);if(cls)n.className=cls;if(content!==undefined)n.textContent=content;return n}
  function fmt(s,opt){const t=new Date(s);return s&&Number.isFinite(t.getTime())?t.toLocaleString("ro-RO",Object.assign({timeZone:"Europe/Bucharest"},opt)):"Necunoscut"}
  const date=s=>fmt(s,{day:"2-digit",month:"2-digit",hour:"2-digit",minute:"2-digit"});
  function safe(href){try{let u=new URL(href);return ["http:","https:"].includes(u.protocol)?u.href:null}catch{return null}}
  function link(text,href,cls,ext){const a=el("a",cls,text);a.href=href;if(ext){a.target="_blank";a.rel="noopener noreferrer"}return a}
  function ts(s){const v=Date.parse(s);return Number.isFinite(v)?v:Infinity}
  function countdown(s){const m=Math.ceil((ts(s)-Date.now())/60000);if(!Number.isFinite(m))return "Oră neconfirmată";if(m<=0)return "Start programat depășit";if(m<60)return "În "+m+" min";return "În "+Math.floor(m/60)+"h "+String(m%60).padStart(2,"0")+"m"}
  function renderSnapshots(data,container){
  const panel=el("article","bn-card bn-market");
  panel.append(el("div","bn-market-kicker","SUPERBET · ISTORIC 1X2"),el("h3","bn-market-title","Meci și evoluția cotelor"));
  const history=data.snapshot_history;
  if(!history||history.error){panel.append(el("p","bn-empty","Istoricul cotelor este momentan indisponibil. Știrile rămân accesibile."));container.append(panel);return}
  const event=history.event;
  if(event){panel.append(el("div","bn-market-fixture",event.fixture.replace("·"," – ")),el("div","bn-market-meta","Start: "+date(event.kickoff_utc)+" · ora României"));}
  const points=(history.points||[]).filter(r=>Number.isFinite(Date.parse(r.captured_utc)));
  if(!points.length){panel.append(el("p","bn-empty","Nu există încă snapshot-uri salvate pentru acest meci."));container.append(panel);return}
  const last=points[points.length-1],first=points[0],series=[{key:"p1",label:"1",name:"Gazde",color:"#65d8d0"},{key:"px",label:"X",name:"Egal",color:"#e5bc7c"},{key:"p2",label:"2",name:"Oaspeți",color:"#ec94ae"}];
  const value=v=>v!==null&&v!==undefined&&Number.isFinite(Number(v))&&Number(v)>1?Number(v):null;
  const number=v=>value(v)===null?"—":value(v).toFixed(2).replace(".",",");
  const tiles=el("div","bn-odds");
  for(const s of series){const t=el("div","bn-odd");t.style.setProperty("--bn-series",s.color);t.append(el("div","bn-odd-label",s.label+" · "+s.name),el("strong","bn-odd-value",number(last[s.key])));tiles.append(t)}
  panel.append(tiles,el("div","bn-market-meta","Ultimul snapshot: "+date(last.captured_utc)+" · date salvate, nu feed live"));
  const vals=points.flatMap(r=>series.map(s=>value(r[s.key]))).filter(v=>v!==null);
  if(vals.length){
    const W=340,H=190,L=43,R=9,T=10,B=33,plotW=W-L-R,plotH=H-T-B;
    let lo=Math.min(...vals),hi=Math.max(...vals);const spread=Math.max(hi-lo,.25),pad=spread*.1;
    lo=Math.max(1,lo-pad);hi=hi+pad;if(hi-lo<.25)hi=lo+.25;
    const t0=Date.parse(first.captured_utc),t1=Date.parse(last.captured_utc),x=r=>L+(t1===t0?plotW/2:(Date.parse(r.captured_utc)-t0)/(t1-t0)*plotW),y=v=>T+(hi-v)/(hi-lo)*plotH;
    const ns="http://www.w3.org/2000/svg";
    function svgEl(tag,attrs,content){const n=document.createElementNS(ns,tag);for(const [k,v] of Object.entries(attrs||{}))n.setAttribute(k,String(v));if(content!==undefined)n.textContent=content;return n}
    const chart=svgEl("svg",{viewBox:"0 0 "+W+" "+H,role:"img","aria-label":"Evoluția istorică a cotelor 1 X 2 din snapshot-urile salvate",class:"bn-market-chart"});
    for(let i=0;i<5;i++){const v=hi-(hi-lo)*i/4,yy=y(v);chart.append(svgEl("line",{x1:L,y1:yy,x2:W-R,y2:yy,stroke:"#ffffff14","stroke-width":1}),svgEl("text",{x:L-6,y:yy+3,"text-anchor":"end",fill:"#aebed0","font-size":9},v.toFixed(2).replace(".",",")))}
    chart.append(svgEl("line",{x1:L,y1:H-B,x2:W-R,y2:H-B,stroke:"#ffffff30"}));
    for(const s of series){let path="",open=false;let lastValid=null;for(const r of points){const v=value(r[s.key]);if(v===null){open=false;continue}path+=(open?" L":"M")+x(r).toFixed(2)+" "+y(v).toFixed(2);open=true;lastValid={r,v}}if(path)chart.append(svgEl("path",{d:path,fill:"none",stroke:s.color,"stroke-width":2,"stroke-linejoin":"round","stroke-linecap":"round","vector-effect":"non-scaling-stroke"}));if(lastValid)chart.append(svgEl("circle",{cx:x(lastValid.r),cy:y(lastValid.v),r:3,fill:s.color,stroke:"#18212e","stroke-width":1}));}
    chart.append(svgEl("text",{x:L,y:H-10,fill:"#aebed0","font-size":9},date(first.captured_utc)),svgEl("text",{x:W-R,y:H-10,"text-anchor":"end",fill:"#aebed0","font-size":9},date(last.captured_utc)));
    const legend=el("div","bn-market-legend");for(const s of series){const item=el("span","bn-market-legend-item"),dot=el("i","bn-market-dot");dot.style.backgroundColor=s.color;item.append(dot,el("span","",s.label+" · "+s.name));legend.append(item)}
    panel.append(chart,legend);
  }
  panel.append(el("div","bn-market-meta",points.length+" snapshot-uri afișate"+(history.truncated?" · ultimele 240 înregistrări disponibile în această fișă":"")+" · "+date(first.captured_utc)+" — "+date(last.captured_utc)));
  const fold=el("details","bn-snapshot-fold");fold.append(el("summary","","Snapshot-uri cote · "+points.length));
  const scroll=el("div","bn-snapshot-scroll"),table=el("table","bn-snapshot-table"),thead=el("thead"),header=el("tr");
  for(const label of ["Ora RO","1","X","2"])header.append(el("th","",label));thead.append(header);table.append(thead);
  const tbody=el("tbody");
  for(const r of [...points].reverse()){const tr=el("tr");tr.append(el("td","",date(r.captured_utc)));for(const s of series)tr.append(el("td","",number(r[s.key])));tbody.append(tr)}
  table.append(tbody);scroll.append(table);fold.append(scroll);panel.append(fold);container.append(panel);
}
  function renderCoachContext(data,container){
 const panel=el("article","bn-card bn-coach");
 panel.append(el("div","bn-coach-kicker","HISTORICAL COACH CONTEXT"),el("h3","bn-coach-heading","Istoricul deciziilor antrenorului"));
 const history=data.coach_context;
 if(!history||history.error){panel.append(el("p","bn-empty","Istoricul antrenorului este momentan indisponibil."));container.append(panel);return}
 const rows=history.items||[];
 if(!rows.length){panel.append(el("p","bn-empty","Nu există încă precedente documentate pentru acest meci."));container.append(panel);return}
 panel.append(el("div","bn-coach-note","Exemple istorice selectate, nu eșantion complet și nu predicție. Scorurile sunt în ordinea gazde – oaspeți."));
 const groups=new Map();
 for(const r of rows){const k=r.club+" | "+r.coach;if(!groups.has(k))groups.set(k,[]);groups.get(k).push(r)}
 for(const group of groups.values()){
  const head=el("div","bn-coach-group");head.append(el("div","bn-coach-club",group[0].club),el("strong","bn-coach-name",group[0].coach));panel.append(head);
  for(const r of group){
   const item=el("div","bn-coach-case"),line=el("div","bn-coach-line"),score=el("div","bn-coach-score",r.score);
   const outcome={WIN:"Victorie",DRAW:"Egal",LOSS:"Înfrângere"}[r.club_result]||"Rezultat";
   score.setAttribute("aria-label","Scor "+r.score);
   const title=el("div","bn-coach-case-title");
   title.append(el("div","bn-coach-date",String(r.historical_date).split("-").reverse().join(".")),el("strong","",r.historical_fixture),el("div","bn-coach-outcome",r.club+": "+outcome));
   line.append(title,score);item.append(line,el("span","bn-coach-type",r.rotation_type),el("p","bn-coach-context",r.context));
   const details=el("details","bn-meta");details.append(el("summary","","Surse și verificare"),el("div","bn-provenance",r.verification==="DIRECT_VERIFIED"?"Articol original consultat direct.":"Surse concordante din text indexat; pagina originală nu a putut fi deschisă direct."));
   for(const [label,url] of [["Context / rotație ↗",r.source_url],["Rezultat / confirmare ↗",r.result_url]]){const u=safe(url);if(u){const a=link(label,u,"bn-source",true);details.append(a,el("div",""));}}
   item.append(details);panel.append(item);
  }
 }
 container.append(panel);
}
  function renderCard(group,container,first){
    const x=group[0],card=el("article","bn-card"+(first?" bn-next":"")),when=el("div","bn-when");
    when.append(el("span","bn-clock",fmt(x.kickoff_utc,{hour:"2-digit",minute:"2-digit"})),el("span","bn-day",fmt(x.kickoff_utc,{weekday:"short",day:"2-digit",month:"short"})),el("span","bn-countdown",countdown(x.kickoff_utc)));
    card.append(when,el("h3","bn-fixture",x.fixture.replace("·"," – ")));
    const all=[...new Set(group.flatMap(y=>String(y.categories||"").split(",").map(z=>z.trim())))].filter(y=>kinds[y]);
    const tags=el("div","bn-tags");for(const k of all)tags.append(el("span","bn-tag bn-"+k.toLowerCase(),kinds[k]));card.append(tags);
    const relevance=y=>{
      const c=String(y?.categories||"").split(",").map(x=>x.trim());
      if(c.some(x=>["XI","LINEUP","ROTATION","INJURY","SUSPENSION","SQUAD"].includes(x)))return 0;
      if(c.includes("OFFICIAL_CONTEXT")||c.includes("REFEREE")||c.includes("VENUE"))return 2;
      return 1;
    };
    for(const y of group.slice().sort((a,b)=>relevance(a)-relevance(b)).slice(0,id?30:3)){
      const article=el("div","bn-article"),u=safe(y.url);
      if(y.club)article.append(el("div","bn-club",y.club));
      article.append(el("p","bn-title",y.title));
      if(!["MANUAL_VERIFIED","RETROSPECTIVE_VERIFIED"].includes(y.match_status))article.append(el("div","bn-warning","Asocierea cu meciul necesită verificare."));
      if(y.suspension_status==="REVIEW_COMPETITION")article.append(el("div","bn-warning","Suspendarea la acest meci nu este încă confirmată."));
      if(y.offensive_mention)article.append(el("div","bn-warning","Mențiune jucător ofensiv; importanța necesită confirmare."));
      const relation={BEFORE:"Publicat înainte de alertă",AFTER:"Publicat după alertă",AT_ALERT:"Același moment ca alerta",UNKNOWN:"Ora publicării față de alertă nu este confirmată"}[y.publication_vs_alert];if(relation)article.append(el("div","bn-market-meta",relation));
      const meta=el("details","bn-meta");meta.append(el("summary","", "Sursă și verificare"),el("div","bn-provenance",y.source+" · "+(y.published_utc?"Publicat "+date(y.published_utc):"Publicare neconfirmată")+" · Detectat "+date(y.first_seen_utc)+(y.late?" · Retrospectiv":"")));
      if(u)meta.append(link("Articol original ↗",u,"bn-source",true));
      article.append(meta);card.append(article);
    }
    if(!id)card.append(link("Deschide fișa meciului  →","/app?tab=cutremur&news_event="+encodeURIComponent(x.event_id),"bn-button",false));
    if(detail)card.append(el("div","bn-eventid","Eveniment SB Radar · #"+x.event_id+" · Ora României"));
    container.append(card);
  }
  async function start(){
    if(document.getElementById("sbBreakingNews"))return;
    const target=document.querySelector("main")||document.body,root=el("section");
    root.id="sbBreakingNews";root.setAttribute("aria-label","Breaking News");
    const head=el("div","bn-header"),mark=el("span","bn-mark","✦"),copy=el("div","bn-headcopy"),status=el("div","bn-sub","Se încarcă știrile…"),body=el("div","bn-body"),refresh=el("button","bn-refresh","↻");
    refresh.type="button";refresh.setAttribute("aria-label","Actualizează știrile");
    copy.append(el("div","bn-kicker","CUTREMUR / NEWS INTEL"),el("h2","bn-heading",detail?"Fișa de știri a meciului":"Breaking News"));head.append(mark,copy,refresh);root.append(head,status,body);
    const anchor=document.querySelector(".ct-compact-header");
    if(anchor&&!id)anchor.after(root);else target.prepend(root);
    let loading=false,lastContent=null,failures=0;
    async function load(){
      if(loading)return;loading=true;refresh.disabled=true;
      try{
        const r=await fetch("/api/breaking-news"+(id?"?event_id="+encodeURIComponent(id)+(detail?"&snapshots=1":""):""),{cache:"no-store",signal:AbortSignal.timeout(12000)});
        if(!r.ok)throw Error("unavailable");const data=await r.json(),h=data.health; failures=0;
        const groups=new Map();
        for(const n of data.items||[]){if(!n.event_id||!n.fixture)continue;const key=String(n.event_id);if(!groups.has(key))groups.set(key,[]);groups.get(key).push(n)}
        const ordered=[...groups.values()].sort((a,b)=>ts(a[0].kickoff_utc)-ts(b[0].kickoff_utc));
        const current=ordered.filter(g=>ts(g[0].kickoff_utc)>Date.now()&&g.some(x=>!x.late)),past=ordered.filter(g=>!current.includes(g));
        status.textContent=id?"Meci și informații asociate · ora României":current.length+" meciuri viitoare · ordine cronologică · "+(h?"Scanare "+date(h.at):"Colector automat: scanare neînregistrată");
        const contentKey=JSON.stringify([data.items,data.snapshot_history,data.coach_context,data.confirmed_observation,data.investigation]); status.textContent+=" · sincronizare automată"; if(contentKey===lastContent)return; lastContent=contentKey; const oldOpen=[...body.querySelectorAll("details")].filter(x=>x.open).map(x=>x.querySelector("summary")?.textContent); body.replaceChildren(); queueMicrotask(()=>{for(const d of body.querySelectorAll("details"))if(oldOpen.includes(d.querySelector("summary")?.textContent))d.open=true;});
        if(id){if(data.investigation){const j=data.investigation,box=el("div","bn-card"),labels={SEARCHING:"Căutare automată în curs",CANDIDATES_REVIEW:"Surse candidate în verificare",NO_CANDIDATES:"Căutare efectuată, fără rezultate relevante confirmate",PROVIDER_LIMITED:"Furnizor temporar limitat",PROVIDER_ERROR:"Căutare parțială / furnizor indisponibil",UNAVAILABLE:"Stare investigație indisponibilă"};box.append(el("strong","","Investigație Cutremur Extrem"),el("p","bn-title",labels[j.status]||"Investigație automată în așteptare"),el("div","bn-market-meta",(data.items||[]).length+" știri verificate · "+(j.candidate_count||0)+" surse candidate nevalidate"),el("p","bn-market-meta","Informațiile documentate pot explica contextul; cauza modificării cotelor nu este demonstrată."));if(j.last_checked_utc)box.append(el("div","bn-market-meta","Ultima căutare automată: "+date(j.last_checked_utc)));
          if(j.cause_label)box.append(el("h3","bn-title",j.cause_label));
          if(j.verified_cause){
           box.append(el("p","bn-title",j.verified_cause.summary),el("div","bn-market-meta","Dovadă verificată: "+date(j.verified_cause.verified_utc)));
           const proof=safe(j.verified_cause.source);if(proof)box.append(link("Sursa originală a motivului ↗",proof,"bn-source",true));
          }
          const e=j.editorial;
          if(e){
           const es={XI_PENDING:"Echipele oficiale sunt așteptate",XI_PARTIAL:"Primul 11 a apărut; comparația este incompletă",XI_COMPARED:"Primul 11 comparat cu ultimele trei meciuri",KICKOFF_NO_XI:"Start programat depășit; primul 11 nu a fost verificat",KICKOFF_XI_PARTIAL:"Start programat depășit; comparația rămâne parțială"}[e.state];
           if(es)box.append(el("div","bn-market-meta",es+" · verificat "+date(e.checked_utc)));
           for(const [k,label] of [["confirmed","Confirmat"],["context","Context relevant"],["unconfirmed","Neconfirmat"]]){
            if(!Array.isArray(e[k])||!e[k].length)continue;box.append(el("strong","bn-market-meta",label));for(const row of e[k])box.append(el("p","bn-title",row));
           }
           for(const s of e.sources||[]){const u=safe(s.url);if(u)box.append(link(s.label+" ↗",u,"bn-source",true));}
          }
          body.append(box)}if(detail)body.append(link("‹ Înapoi la Cutremur","/app?tab=cutremur","bn-back",false));if(actual&&!detail)body.append(link("Vezi fișa completă: știri și grafice  →","/app?tab=cutremur&news_event="+encodeURIComponent(id),"bn-button",false));if(detail&&data.confirmed_observation?.detected_utc){const o=el("div","bn-card");o.append(el("strong","","CUTREMUR EXTREM · detecție înregistrată"),el("p","bn-market-meta","Detectat "+date(data.confirmed_observation.detected_utc)+" · asocierea temporală nu demonstrează cauzalitate."),link("Deschide observația originală  →","/app?cutremur=1&event_id="+encodeURIComponent(id),"bn-button",false));body.append(o)}if(detail)renderSnapshots(data,body);for(const g of ordered)renderCard(g,body,false);if(!ordered.length)body.append(el("div","bn-empty","Nu există încă știri verificate asociate acestui eveniment. Cercetarea automată continuă în limita intervalului disponibil."));if(detail)renderCoachContext(data,body);return}
        if(!current.length)body.append(el("div","bn-empty","Nicio știre concretă, verificată, pentru meciurile viitoare."));
        let previous="";
        for(let i=0;i<Math.min(current.length,6);i++){const g=current[i],day=fmt(g[0].kickoff_utc,{weekday:"long",day:"2-digit",month:"long"});if(day!==previous){body.append(el("div","bn-date-group",day));previous=day}renderCard(g,body,i===0)}
        if(current.length>6){const d=el("details","bn-more");d.append(el("summary","","Mai multe meciuri ("+(current.length-6)+")"));for(const g of current.slice(6))renderCard(g,d,false);body.append(d)}
        if(past.length){const d=el("details","bn-more");d.append(el("summary","","Arhivă · meciuri cu start depășit ("+past.length+")"));for(const g of past)renderCard(g,d,false);body.append(d)}
      }catch{failures++;status.textContent="Conexiune întreruptă · reconectare automată. Ultimele informații rămân afișate."}finally{loading=false;refresh.disabled=false}
    }
    refresh.addEventListener("click",load);await load();
    async function tick(){if(!root.isConnected)return;if(!document.hidden&&navigator.onLine)await load();setTimeout(tick,Math.min(180000,(id?20000:60000)*Math.pow(2,Math.min(failures,3))));} setTimeout(tick,id?20000:60000); document.addEventListener("visibilitychange",()=>{if(!document.hidden)load()}); window.addEventListener("online",load); window.addEventListener("pageshow",load);
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
}
export function sbBreakingNewsInject(html){
 if(typeof html!=="string"||html.includes("id='sbBreakingNewsStyle'"))return html;
 const script="<script>("+browser.toString()+")();</"+"script>";
 return html.replace("</body>",CSS+"<style id=\"sbNewsMatchHistoryStyle\">\n#sbBreakingNews .bn-market{background:radial-gradient(ellipse at 10% 0%,#285b5a28,transparent 65%),linear-gradient(145deg,#222b39,#151d2b);border-color:#466062;margin:12px 0}\n#sbBreakingNews .bn-market-kicker{font-size:10px;font-weight:800;letter-spacing:1.3px;color:#84c7c1}\n#sbBreakingNews .bn-market-title{color:#f4f7fb;font-size:17px;margin:5px 0 7px}\n#sbBreakingNews .bn-market-fixture{font-size:15px;font-weight:800;color:#f4f7fb;overflow-wrap:anywhere}\n#sbBreakingNews .bn-market-meta{font-size:11px;color:#aab8ca;margin:7px 0;line-height:1.4}\n#sbBreakingNews .bn-odds{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:7px;margin:13px 0 8px}\n#sbBreakingNews .bn-odd{border:1px solid #3c4b5c;border-top:2px solid var(--bn-series);border-radius:11px;background:#17212e;padding:9px 5px;text-align:center;min-width:0}\n#sbBreakingNews .bn-odd-label{font-size:10px;color:#b1c2d3;font-weight:650;white-space:nowrap}\n#sbBreakingNews .bn-odd-value{display:block;color:var(--bn-series);font-size:21px;line-height:1.4;font-variant-numeric:tabular-nums}\n#sbBreakingNews .bn-market-chart{display:block;width:100%;height:auto;margin:10px 0 0;overflow:visible}\n#sbBreakingNews .bn-market-legend{display:flex;flex-wrap:wrap;justify-content:center;gap:12px;color:#c3cede;font-size:10px}\n#sbBreakingNews .bn-market-legend-item{display:flex;align-items:center;gap:5px}\n#sbBreakingNews .bn-market-dot{width:7px;height:7px;border-radius:50%;display:inline-block}\n#sbBreakingNews .bn-snapshot-fold{margin-top:12px;padding:10px 8px;border:1px solid #3c4b5c;border-radius:10px;background:#192330;font-size:12px;color:#d9e3ed}\n#sbBreakingNews .bn-snapshot-fold>summary{font-weight:750}\n#sbBreakingNews .bn-snapshot-scroll{max-height:300px;overflow:auto;margin-top:8px;overscroll-behavior:contain}\n#sbBreakingNews .bn-snapshot-table{width:100%;border-collapse:collapse;font-size:11px;font-variant-numeric:tabular-nums}\n#sbBreakingNews .bn-snapshot-table th,#sbBreakingNews .bn-snapshot-table td{text-align:right;border-bottom:1px solid #ffffff12;padding:7px 4px;white-space:nowrap}\n#sbBreakingNews .bn-snapshot-table th:first-child,#sbBreakingNews .bn-snapshot-table td:first-child{text-align:left}\n#sbBreakingNews .bn-snapshot-table th{position:sticky;top:0;background:#243141;color:#c4d2e0}\n</style>"+"<style id=\"sbCoachContextStyle\">\n#sbBreakingNews .bn-coach{border-color:#685d86;background:radial-gradient(ellipse at 0% 0%,#554b762e,transparent 55%),linear-gradient(145deg,#22293b,#141d2a)}\n#sbBreakingNews .bn-coach-kicker{font-size:10px;font-weight:800;letter-spacing:1.4px;color:#c1b6e4}\n#sbBreakingNews .bn-coach-heading{font-size:18px;color:#f0ecfb;margin:5px 0 7px}\n#sbBreakingNews .bn-coach-note{font-size:11px;color:#b3b8c9;line-height:1.5;margin:8px 0}\n#sbBreakingNews .bn-coach-group{border-top:1px solid #ffffff1a;padding-top:12px;margin:12px 0 7px}\n#sbBreakingNews .bn-coach-club{color:#b4bfd2;font-size:10px;letter-spacing:.8px;font-weight:800;text-transform:uppercase}\n#sbBreakingNews .bn-coach-name{font-size:16px;display:block;margin:3px 0}\n#sbBreakingNews .bn-coach-case{background:#151d2b;border:1px solid #414a60;border-radius:12px;padding:11px;margin:9px 0}\n#sbBreakingNews .bn-coach-line{display:flex;align-items:center;gap:8px}\n#sbBreakingNews .bn-coach-case-title{flex:1;min-width:0;font-size:13px;overflow-wrap:anywhere}\n#sbBreakingNews .bn-coach-date,#sbBreakingNews .bn-coach-outcome{font-size:11px;color:#adb9cc;margin:3px 0}\n#sbBreakingNews .bn-coach-score{font-size:21px;font-weight:800;color:#e8d4a9;white-space:nowrap;font-variant-numeric:tabular-nums}\n#sbBreakingNews .bn-coach-type{display:inline-block;font-size:10px;font-weight:750;color:#dbcdf8;background:#39334d;border:1px solid #6d608a;padding:3px 7px;border-radius:6px;margin:8px 0}\n#sbBreakingNews .bn-coach-context{font-size:12px;line-height:1.5;color:#e3e9f4}\n</style>"+script+"</body>");
}
