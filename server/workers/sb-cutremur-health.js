function buildHealth(rows,now=Date.now()){
 const age=ts=>{const t=Date.parse(ts||"");return Number.isFinite(t)&&t<=now+10000?Math.max(0,Math.floor((now-t)/1000)):null};
 const component=(key,label,ts,limit,detail,condition="ok")=>{const a=age(ts);return {key,label,at:ts||null,age_s:a,status:a===null?"unknown":a>limit?"stale":condition,detail};};
 const {collector:c,live:l,results:r,guardian:g,backup:b,recovery:v,news:n,fcm:f,config:d,detector:h}=rows;
 let report={};try{report=JSON.parse(n?.report_json||'{}')}catch{};const gd=report.gdelt||{},retry=Number(gd.policy?.next_at);
 const items=[
 component("prematch","Cote pre-meci",c?.finished_utc,420,c?`${c.fetched_events} evenimente · ${c.inserted_snapshots} capturi noi`:"Fără telemetrie",c?.error||c?.http_status!==200?"warn":"ok"),
 component("live","Colector live",l?.started_utc,150,l?`${l.saved} salvări`:"Fără telemetrie",l?.error?"warn":"ok"),
 component("guardian","Feed Guardian · live comun",g?.checked_utc,240,g?`${g.severity} · ${g.unresolved} oferte live incomplete la furnizor`:"Fără telemetrie",g?.severity==="OK"?"ok":g?.severity==="CRITICAL"?"down":"warn"),
 component("backup","Backup live",b?.checked_utc,300,b?`${b.primary_state} · ${b.saved} salvări`:"Fără telemetrie",b?.errors?"warn":"ok"),
 component("recovery","Recuperare live",v?.run_utc,300,v?`${v.recovered} recuperate · ${v.missing_before} lipsă inițial`:"Fără telemetrie",v?.errors?"warn":"ok"),
 component("news","News Intelligence",n?.started_utc,1200,n?`${n.status} · ${Number(report.feed_ok)||0} surse funcționale`:"Fără telemetrie",n?.status==="OK"?"ok":"warn"),
 component("gdelt","GDELT",n?.started_utc,1200,gd.outcome==="cooldown"?`Cooldown · reîncercare permisă după ${Number.isFinite(retry)&&retry>0?new Date(retry).toLocaleTimeString("ro-RO",{timeZone:"Europe/Bucharest"}):"—"}`:String(gd.outcome||"Fără telemetrie"),gd.outcome==="ok"?"ok":"warn"),
 component("results","Rezultate",r?.finished_utc,420,r?.errors?"Erori raportate":"Ultima execuție",r?.errors?"warn":"ok"),
 component("fcm","FCM comun",f?.checked_utc,180,f?`${f.status} · ${f.sent} trimise / ${f.failed} erori la ultima rulare`:"Fără telemetrie",f?.status==="ok"&&!f?.failed?"ok":"warn"),
 d?.enabled===0?{key:"detector",label:"Detector Extrem",status:"paused",age_s:null,at:null,detail:"În pauză"}:component("detector","Detector Extrem",h?.last_executed_utc,420,h?.last_executed_utc?`Evaluare reală D1 · captură ${h.last_capture_utc||"—"}`:"Nicio evaluare eligibilă înregistrată încă.",d?.enabled===1?"ok":"unknown")
 ];return {now:new Date(now).toISOString(),items};
}

export async function cutremurHealthSnapshot(env){
 const queries={
 collector:"SELECT finished_utc,fetched_events,inserted_snapshots,http_status,error FROM collection_runs ORDER BY id DESC LIMIT 1",
 live:"SELECT started_utc,saved,error FROM live_runs ORDER BY id DESC LIMIT 1",
 results:"SELECT finished_utc,errors FROM results_runs ORDER BY id DESC LIMIT 1",
 guardian:"SELECT checked_utc,severity,unresolved FROM sb_radar_feed_guardian_v1 ORDER BY checked_utc DESC LIMIT 1",
 backup:"SELECT checked_utc,primary_state,saved,errors FROM sb_radar_live_backup_runs_v1 ORDER BY id DESC LIMIT 1",
 recovery:"SELECT run_utc,recovered,missing_before,errors FROM sb_radar_live_recovery_runs_v1 ORDER BY id DESC LIMIT 1",
 news:"SELECT started_utc,status,report_json FROM sb_news_runs_v1 ORDER BY slot DESC LIMIT 1",
 detector:"SELECT last_executed_utc,last_capture_utc FROM sb_cutremur_detector_health_v1 WHERE id=1",
 fcm:"SELECT checked_utc,status,sent,failed FROM sb_radar_fcm_pipeline_health_v1 WHERE id=1",
 config:"SELECT enabled FROM sb_cutremur_config_v1 WHERE id=1"};
 const rows=Object.fromEntries(await Promise.all(Object.entries(queries).map(async ([k,sql])=>{try{return [k,await env.DB.prepare(sql).first()]}catch{return [k,null]}})));
 return buildHealth(rows);
}

function healthClient(){
 const root=document.getElementById("ctHealthPriority");if(!root)return;
 const list=root.querySelector("[data-health-list]"),summary=root.querySelector("[data-health-summary]"),mini=root.querySelector("[data-health-mini]");let busy=false;
 const labels={ok:"OK",warn:"ATENȚIE",down:"EROARE",unknown:"NECONFIRMAT",stale:"EXPIRAT",paused:"PAUZĂ"};
 async function refresh(){if(busy||document.hidden)return;busy=true;try{
 const token=window.DrixNative?.getToken?.()||"";if(!token)throw Error("Autorizare necesară");
 const r=await fetch("/api/mobile/cutremur-health",{headers:{authorization:"Bearer "+token},cache:"no-store"});if(!r.ok)throw Error("HTTP "+r.status);
 const d=await r.json();if(!Array.isArray(d.items))throw Error("Date invalide");list.replaceChildren();mini.replaceChildren();
 for(const x of d.items){const e=document.createElement("div");e.className="ct-health-item";e.dataset.state=x.status;const h=document.createElement("span");h.className="ct-health-heart";h.textContent="♥";const b=document.createElement("b");b.textContent=x.label;const v=document.createElement("small");v.textContent=(labels[x.status]||"NECONFIRMAT")+(Number.isFinite(x.age_s)?" · "+x.age_s+"s":"");const detail=document.createElement("small");detail.className="ct-health-detail";detail.textContent=x.detail||"";e.append(h,b,v,detail);list.append(e);const dot=document.createElement("span");dot.className="ct-mini-heart";dot.dataset.state=x.status;dot.textContent="♥";dot.title=x.label+" · "+(labels[x.status]||"NECONFIRMAT");dot.setAttribute("aria-label",dot.title);mini.append(dot)}
 const issues=d.items.filter(x=>x.status!=="ok"&&x.status!=="paused").length;summary.textContent=issues?issues+" atenționări":"OK";
 }catch(e){summary.textContent="Indisponibil";list.replaceChildren();mini.replaceChildren()}finally{busy=false}}
 refresh();setInterval(refresh,60000);document.addEventListener("visibilitychange",()=>{if(!document.hidden)refresh()});
}

export function withCutremurHealth(html){
 if(typeof html!=="string"||html.includes('id="ctHealthPriority"'))return html;
 const style=`<style>#ctHealthPriority{border-color:#66563c;background:#171e29;padding:5px 9px;margin:6px 0}#ctHealthPriority summary{cursor:pointer;color:#e8bc78;font-weight:800;display:flex;align-items:center;gap:6px;min-height:26px;padding:2px 0;list-style:none;font-size:10px;white-space:nowrap}#ctHealthPriority summary::-webkit-details-marker{display:none}#ctHealthPriority .ct-health-title{letter-spacing:.04em}#ctHealthPriority [data-health-mini]{display:flex;align-items:center;gap:2px;margin-left:auto}#ctHealthPriority [data-health-summary]{font-size:10px;white-space:nowrap}#ctHealthPriority .ct-mini-heart{font-size:11px;color:#8292a5}#ctHealthPriority .ct-mini-heart[data-state=ok]{color:#6ed4a7}#ctHealthPriority .ct-mini-heart[data-state=warn],#ctHealthPriority .ct-mini-heart[data-state=stale]{color:#e4b15d}#ctHealthPriority .ct-mini-heart[data-state=down]{color:#f18a95}#ctHealthPriority details[open] .ct-health-arrow{transform:rotate(180deg)}#ctHealthPriority [data-health-list]{margin-top:7px}#ctHealthPriority [data-health-list]{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:7px}.ct-health-item{display:grid;grid-template-columns:auto 1fr;gap:3px 6px;padding:8px;border:1px solid #394655;border-radius:10px;font-size:12px;min-width:0}.ct-health-heart{color:#8292a5}.ct-health-item[data-state=ok] .ct-health-heart{color:#6ed4a7;animation:ctHealthBeat 1.7s ease infinite}.ct-health-item[data-state=warn] .ct-health-heart,.ct-health-item[data-state=stale] .ct-health-heart{color:#e4b15d}.ct-health-item[data-state=down] .ct-health-heart{color:#f18a95}.ct-health-item small{grid-column:2;overflow-wrap:anywhere}.ct-health-detail{font-size:10px;opacity:.8}@keyframes ctHealthBeat{50%{transform:scale(1.2)}}@media(prefers-reduced-motion:reduce){.ct-health-heart{animation:none!important}}</style>`;
 const panel=`<section id="ctHealthPriority"><details><summary><span class="ct-health-title">SYSTEM PULSE</span><span data-health-mini aria-label="Stare componente"></span><small data-health-summary>Verificare…</small><span class="ct-health-arrow" aria-hidden="true">⌄</span></summary><div data-health-list></div><p class="muted">Telemetrie tehnică comună; stările nu confirmă livrarea individuală a unei alerte.</p></details></section>`;
 return html.replace("</head>",style+"</head>").replace("</header>", "</header>"+panel).replace("</body>","<script>("+healthClient.toString()+")();</script></body>");
}