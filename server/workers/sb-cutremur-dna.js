// Descriptive historical comparison; scores are distances, not outcome probabilities.
const valid=n=>Number.isFinite(Number(n))&&Number(n)>1;
const t=s=>Date.parse(s);
const round=n=>Math.round(n*100)/100;
function oriented(r,side){return side==="HOME"?[Number(r.p1),Number(r.px),Number(r.p2)]:[Number(r.p2),Number(r.px),Number(r.p1)];}
export function signature(row,raw){
 const start=t(row.baseline_utc),end=t(row.detected_utc),kick=t(row.kickoff_utc);
 if(![start,end,kick].every(Number.isFinite)||end<=start||kick<=end||!["HOME","AWAY"].includes(row.side))return null;
 const points=raw.filter(p=>t(p.captured_utc)>=start&&t(p.captured_utc)<=end&&[p.p1,p.px,p.p2].every(valid)).sort((a,b)=>t(a.captured_utc)-t(b.captured_utc));
 if(points.length<3||points[0].captured_utc!==row.baseline_utc||points[points.length-1].captured_utc!==row.detected_utc)return null;
 const opening=oriented(points[0],row.side),closing=oriented(points[points.length-1],row.side);
 const norm=p=>oriented(p,row.side).map((v,i)=>Math.log(v/opening[i]));
 const path=[];let j=0;
 for(let k=0;k<=20;k++){const target=start+(end-start)*k/20;while(j+1<points.length&&t(points[j+1].captured_utc)<=target)j++;path.push(norm(points[j]));}
 return {path,opening,closing,duration:(end-start)/60000,lead:(kick-end)/60000,points:points.length,max_gap_min:round(Math.max(...points.slice(1).map((p,i)=>(t(p.captured_utc)-t(points[i].captured_utc))/60000)))};
}
export function distance(a,b){
 const rms=(xs)=>Math.sqrt(xs.reduce((s,v)=>s+v*v,0)/xs.length);
 const shape=rms(a.path.flatMap((p,i)=>p.map((v,j)=>v-b.path[i][j])));
 const opening=rms(a.opening.map((v,i)=>Math.log(v/b.opening[i])));
 const movement=rms(a.closing.map((v,i)=>Math.log(v/a.opening[i])-Math.log(b.closing[i]/b.opening[i])));
 const timing=rms([Math.log((1+a.duration)/(1+b.duration)),Math.log((1+a.lead)/(1+b.lead))]);
 return {total:round(.45*shape+.20*opening+.25*movement+.10*timing),shape:round(shape),opening:round(opening),movement:round(movement),timing:round(timing)};
}
export async function historicalDNA(db,id){
 id=Number(id);if(!Number.isSafeInteger(id)||id<1)throw Error("INVALID_EVENT_ID");
 const target=await db.prepare("SELECT * FROM sb_cutremur_extreme_v2 WHERE event_id=?").bind(id).first();
 if(!target)throw Error("NO_DETECTION");
 const history=(await db.prepare("SELECT e.*,r.winner_1x2,r.home_score,r.away_score FROM sb_cutremur_extreme_v2 e JOIN match_results r USING(event_id) WHERE e.event_id<>? AND e.kickoff_utc<? AND r.verified=1 AND r.event_status='FINISHED' AND r.winner_1x2 IN ('1','X','2') ORDER BY e.kickoff_utc DESC LIMIT 100").bind(id,target.detected_utc).all()).results||[];
 const load=async row=>{const r=(await db.prepare("SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? AND captured_utc>=? AND captured_utc<=? ORDER BY captured_utc LIMIT 1001").bind(row.event_id,row.baseline_utc,row.detected_utc).all()).results||[];return r.length>1000?null:signature(row,r);};
 const a=await load(target);if(!a)return {status:"INSUFFICIENT_CAPTURES",eligible:history.length};
 const items=[];let skipped=0;
 for(let i=0;i<history.length;i+=8){for(const [row,b] of await Promise.all(history.slice(i,i+8).map(async r=>[r,await load(r)]))){if(!b){skipped++;continue;}items.push({event_id:row.event_id,fixture:row.fixture,kickoff_utc:row.kickoff_utc,signature:b,distance:distance(a,b),score:[row.home_score,row.away_score],result:row.winner_1x2});}}
 items.sort((x,y)=>x.distance.total-y.distance.total||x.event_id-y.event_id);
 const top=items.slice(0,5);
 const related=await Promise.all([target,...top].map(async row=>({event_id:row.event_id,news:(await db.prepare("SELECT title,source,url,published_utc,first_seen_utc FROM sb_news_items_v1 WHERE event_id=? AND kickoff_utc=? AND match_status='MANUAL_VERIFIED' ORDER BY first_seen_utc DESC LIMIT 3").bind(row.event_id,row.kickoff_utc).all()).results||[]})));
 return {status:"OK",model:"DNA_DISTANCE_V1",target:{fixture:target.fixture,signature:a,detected_utc:target.detected_utc},eligible:history.length,compared:items.length,skipped,limit:100,matches:top,related};
}
function dnaClient(){
 const root=document.getElementById("ctDNA");if(!root)return;
 const out=root.querySelector("[data-dna-out]"),status=root.querySelector("[data-dna-status]"),details=root.querySelector("details");let loaded=false,busy=false;
 const el=(tag,txt,cls)=>{const a=document.createElement(tag);if(txt!=null)a.textContent=String(txt);if(cls)a.className=cls;return a;};
 const fmt=n=>Number(n).toFixed(2).replace(".",",");
 const dt=s=>new Date(s).toLocaleString("ro-RO",{timeZone:"Europe/Bucharest",day:"2-digit",month:"2-digit",hour:"2-digit",minute:"2-digit"});
 function graph(a,b){
  const ns="http://www.w3.org/2000/svg",s=document.createElementNS(ns,"svg");s.setAttribute("viewBox","0 0 320 105");s.setAttribute("role","img");s.setAttribute("aria-label","Comparație descriptivă a traiectoriilor normalizate");
  const values=[...a.path,...b.path].map(p=>p[0]),min=Math.min(0,...values),max=Math.max(0,...values),y=v=>94-84*(v-min)/Math.max(.01,max-min);
  for(const [p,c,d] of [[a,"#62d6c1",""],[b,"#e4b15d","5 4"]]){const l=document.createElementNS(ns,"polyline");l.setAttribute("points",p.path.map((v,i)=>(5+310*i/20)+","+y(v[0])).join(" "));l.setAttribute("fill","none");l.setAttribute("stroke",c);l.setAttribute("stroke-width","2");if(d)l.setAttribute("stroke-dasharray",d);s.append(l);}return s;
 }
 function news(list){const d=el("div",null,"dna-news");if(!list?.length){d.append(el("small","Fără știri verificate în arhivă."));return d;}for(const n of list){const a=el("a",n.title);if(/^https?:\/\//i.test(n.url)){a.href=n.url;a.target="_blank";a.rel="noopener noreferrer";}d.append(a,el("small",(n.source||"")+" · publicat "+(n.published_utc?dt(n.published_utc):"necunoscut")));}return d;}
 async function load(){if(busy||loaded)return;busy=true;status.textContent="Analiză…";try{
 const token=window.DrixNative?.getToken?.()||"",id=new URLSearchParams(location.search).get("event_id");if(!token||!/^\d{1,16}$/.test(id||""))throw Error("Autorizare necesară");
 const r=await fetch("/api/mobile/cutremur-dna?event_id="+encodeURIComponent(id),{headers:{Authorization:"Bearer "+token},cache:"no-store"});const d=await r.json();if(!r.ok)throw Error("HTTP "+r.status);out.replaceChildren();if(d.status!=="OK"){status.textContent="Date insuficiente";out.append(el("p","Capturile necesare comparației nu sunt complete."));return;}
 status.textContent=d.compared+" comparate";out.append(el("small",d.compared+" din "+d.eligible+" meciuri eligibile · "+d.skipped+" cu date insuficiente. Distanță mai mică = traseu mai apropiat; nu este probabilitate de rezultat."));
 const target=d.target.signature,lookup=new Map(d.related.map(x=>[x.event_id,x.news]));const context=el("details");context.append(el("summary","News Intelligence · meci analizat"),news(d.related[0]?.news));out.append(context);
 for(const m of d.matches){const c=el("article",null,"dna-card");c.append(el("h3",m.fixture),el("small",dt(m.kickoff_utc)+" · distanță "+fmt(m.distance.total)),graph(target,m.signature),el("small","Turcoaz: meci analizat · auriu: istoric · timp normalizat"));
 const g=el("div",null,"dna-grid");for(const [name,v] of [["Formă",m.distance.shape],["Cote inițiale",m.distance.opening],["Amplitudine",m.distance.movement],["Timp",m.distance.timing]]){const cell=el("div");cell.append(el("small",name),el("strong",fmt(v)));g.append(cell);}c.append(g,el("small","Capturi: "+m.signature.points+" · interval maxim: "+m.signature.max_gap_min+" min"),el("p","Rezultat istoric verificat: "+m.score.join(" – ")+" ("+m.result+")"));
 const n=el("details");n.append(el("summary","News Intelligence · context istoric"),news(lookup.get(m.event_id)));c.append(n);const a=el("a","Deschide fișa istorică");a.href="/app?cutremur=1&event_id="+m.event_id;c.append(a);out.append(c);}
 out.append(el("small","Comparație orientată după partea cu scădere la detecție, cu timp normalizat și eșantionare pe ultima captură disponibilă. Știrile sunt context separat, nu factor de scor; nu se deduce cauzalitate sau profitabilitate."));loaded=true;
 }catch(e){status.textContent="Indisponibil";out.replaceChildren(el("p",String(e.message||e)));}finally{busy=false;}}
 details.addEventListener("toggle",()=>{if(details.open)load()});
}
export function withDNA(html){
 if(typeof html!=="string"||html.includes('id="ctDNA"'))return html;
 const anchor='<section><h2>Probabilități implicite normalizate</h2>';if(!html.includes(anchor))throw Error("DNA anchor missing");
 const css='<style>#ctDNA{border-color:#447f7a;background:linear-gradient(145deg,#19312f,#171f2c)}#ctDNA>details>summary{cursor:pointer;display:flex;align-items:center;gap:8px;color:#62d6c1;font-weight:800;font-size:13px}#ctDNA [data-dna-status]{margin-left:auto;font-size:11px;color:#a6b6c8}#ctDNA .dna-card{border:1px solid #3b575e;background:#101a25;border-radius:12px;padding:10px;margin:10px 0}#ctDNA h3{font-size:14px;margin:0 0 5px}#ctDNA svg{display:block;width:100%;margin:7px 0}#ctDNA .dna-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:5px;margin:7px 0}#ctDNA .dna-grid>div{background:#1b2935;border-radius:7px;padding:6px}#ctDNA strong,#ctDNA small{display:block}#ctDNA .dna-news a,#ctDNA .dna-news small{display:block;margin:4px 0}#ctDNA article details{margin:8px 0}#ctDNA p{font-size:12px}</style>';
 const panel='<section id="ctDNA"><details><summary>◎ CUTREMUR DNA <small data-dna-status>Arhivă comparativă</small></summary><p>Comparație istorică a mișcărilor observate până la detecție.</p><div data-dna-out></div></details></section>';
 return html.replace("</head>",css+"</head>").replace(anchor,panel+anchor).replace("</body>","<script>("+dnaClient.toString()+")();</script></body>");
}
