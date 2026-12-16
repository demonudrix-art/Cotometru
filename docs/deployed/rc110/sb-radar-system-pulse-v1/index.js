import {syncDirectRest,restPipelineOverview} from './rest-pipeline-v1.mjs';
// SB Radar System Pulse: passive read-only diagnostics. Never creates or retries bets.
const ORIGIN = 'https://ghost-equal-alert-v1.drix-beast-xray.workers.dev';
const HEADERS = {'content-type':'application/json; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff'};
const json = (body,status=200,origin=false) => new Response(JSON.stringify(body),{status,headers:{...HEADERS,...(origin?{'access-control-allow-origin':ORIGIN,'vary':'Origin'}:{})}});
const seconds = value => {
  if(!value) return Infinity;
  let v=String(value).trim().replace(' ','T');
  if(!/[zZ]$|[+-]\d\d:\d\d$/.test(v)) v+='Z';
  const n=Date.parse(v);
  return Number.isFinite(n)?Math.max(0,Math.floor((Date.now()-n)/1000)):Infinity;
};
const phase=(status,detail,metric={})=>({status,detail:String(detail||'').slice(0,240),metric});
const read=async(db,sql)=> {
  try{return {row:await db.prepare(sql).first()};}
  catch(e){return {error:String(e).slice(0,150)};}
};
async function ownerDevice(req,env){
  const t=(req.headers.get('authorization')||'').replace(/^Bearer\s+/i,'').trim();
  if(!/^[A-Za-z0-9_-]{40,128}$/.test(t))return null;
  const h=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(t));
  const hash=btoa(String.fromCharCode(...new Uint8Array(h))).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
  return env.DB.prepare('SELECT d.device_id FROM ghost_equal_mobile_devices d JOIN sb_owner_authorized_devices o ON o.device_id=d.device_id WHERE d.token_hash=? AND d.blocked=0 LIMIT 1').bind(hash).first();
}
async function evaluate(env){
 const priority=await env.DB.prepare('SELECT legacy_live_paused,updated_utc FROM sb_cutremur_priority_mode_v1 WHERE id=1').first();if(Number(priority?.legacy_live_paused)===1)return evaluateCurrent(env,priority);
  const queries={
    db:"SELECT 1 AS ok",
    scanner:"SELECT * FROM sb_radar_scan_health WHERE id=1",
    // The 57-minute scanner samples are the authoritative live-price observations.
    // quote_state is the independently refreshed event catalog, not the live feed.
    samples:"SELECT captured_utc AS last_sample FROM ghost_equal_samples ORDER BY captured_utc DESC LIMIT 1",
    scanRun:"SELECT checked_utc,fixtures,samples,error FROM ghost_equal_runs ORDER BY id DESC LIMIT 1",
    zeroLive:"SELECT COUNT(*) AS fixtures, COALESCE(SUM(CASE WHEN home_score=0 AND away_score=0 AND minute BETWEEN 1 AND 90 THEN 1 ELSE 0 END),0) AS active_00, COALESCE(SUM(CASE WHEN home_score=0 AND away_score=0 AND minute BETWEEN 45 AND 60 THEN 1 ELSE 0 END),0) AS near57_00 FROM live_snapshots WHERE captured_utc=(SELECT captured_utc FROM live_snapshots ORDER BY captured_utc DESC LIMIT 1)",
    quotes:"SELECT MAX(captured_utc) AS last_quote FROM quote_state",
    latestLive:"SELECT id,started_utc,saved,error FROM live_runs ORDER BY id DESC LIMIT 1",
    lastGoodLive:"SELECT id,started_utc,saved FROM live_runs WHERE error IS NULL ORDER BY id DESC LIMIT 1",
    snapshot:"SELECT captured_utc FROM live_snapshots ORDER BY captured_utc DESC LIMIT 1",
    alerts:"SELECT event_id,triggered_utc FROM (SELECT event_id,triggered_utc FROM ghost_equal_alerts WHERE stage='BET_NOW' AND triggered_utc>=strftime('%Y-%m-%dT%H:%M:%fZ','now','-30 minutes') AND ((source='SB_RADAR_GOLDEN_V2' AND signal_family='GOLDEN_TICKET' AND model_version='SB_GOLDEN_CLASSIC_00_M57_1PP_V1' AND minute=57 AND home_score=0 AND away_score=0 AND gh>=0 AND gh<0.30 AND ga>=0 AND ga<0.30 AND dgh10<=-0.009999 AND dga10<=-0.009999 AND p1>1 AND px>1 AND p2>1 AND NOT EXISTS (SELECT 1 FROM ghost_equal_red_exclusions x WHERE x.event_id=ghost_equal_alerts.event_id)) OR (source='SB_RADAR_ML_LOGREG_V1' AND signal_family='MACHINE_LEARNING' AND model_version='SB_RADAR_ML_LOGREG_V1' AND home_score=0 AND away_score=0 AND minute BETWEEN 57 AND 59 AND px>=2.05 AND px<2.10 AND dgh10 IS NOT NULL AND dga10 IS NOT NULL AND (-100.0*(dgh10+dga10))>=5.0 AND (-100.0*(dgh10+dga10))<7.0 AND NOT EXISTS (SELECT 1 FROM ghost_equal_red_exclusions x WHERE x.event_id=ghost_equal_alerts.event_id))) UNION ALL SELECT g.event_id,g.triggered_utc FROM sb_radar_gap_live_signals_v1 g JOIN sb_radar_gap_live_config_v1 c ON c.id=1 WHERE c.enabled=1 AND c.phone_enabled=1 AND g.triggered_utc>=c.activated_utc AND g.triggered_utc>=strftime('%Y-%m-%dT%H:%M:%fZ','now','-30 minutes') AND NOT EXISTS (SELECT 1 FROM ghost_equal_red_exclusions x WHERE x.event_id=g.event_id)) ORDER BY triggered_utc DESC LIMIT 1",
    fcm:"SELECT updated_utc,status FROM sb_radar_fcm_sent ORDER BY updated_utc DESC LIMIT 1",
    gaps:"SELECT COUNT(*) n FROM sb_radar_scan_gaps WHERE datetime(detected_utc)>=datetime('now','-15 minutes')",
    mobile:"SELECT foreground,app_version,last_heartbeat_utc FROM sb_radar_pulse_mobile_v1 ORDER BY last_heartbeat_utc DESC LIMIT 1",
    recovery:"SELECT run_utc,provider_total,errors FROM sb_radar_live_recovery_runs_v1 ORDER BY id DESC LIMIT 1",
    feedResilience:"SELECT * FROM sb_radar_feed_resilience_v1 WHERE id=1",
    feedGuardian:"SELECT checked_utc,severity,unresolved,missing_quotes,near57_gaps_2h FROM sb_radar_feed_guardian_v1 ORDER BY checked_utc DESC LIMIT 1"
  };
  const keys=Object.keys(queries);
  const values=await Promise.all(keys.map(k=>read(env.DB,queries[k])));
  const q=Object.fromEntries(keys.map((k,i)=>[k,values[i]]));
  const got=k=>q[k].row||{};
  const bad=k=>!!q[k].error;
  const state={};
  state.cloudflare=phase('ok','Worker System Pulse execută diagnosticul');
  state.database=bad('db')?phase('down','Citirea D1 a eșuat: '+q.db.error):phase('ok','Cloudflare D1 răspunde');
  const scan=got('scanner'),sa=seconds(scan.updated_utc);
  state.scanner=bad('scanner')?phase('down','Nu pot citi jurnalul scannerului'):sa>150?phase('down','Scanner fără procesare confirmată de '+sa+'s',{age_sec:sa}):sa>75||Number(scan.error_count)>0?phase('warn','Scanner degradat; ultima actualizare '+sa+'s',{age_sec:sa,errors:scan.error_count}):phase('ok','Scanner activ; '+Number(scan.scanned_candidates||0)+' candidați verificați, '+Number(scan.skipped_candidates||0)+' omiși',{age_sec:sa,scanned:scan.scanned_candidates,skipped:scan.skipped_candidates,alerts:scan.alerts});
  const live=got('latestLive'),good=got('lastGoodLive'),snapshot=got('snapshot');
  const la=seconds(live.started_utc),ga=seconds(good.started_utc),sn=seconds(snapshot.captured_utc);
  const liveSample=got('samples'),quote=got('quotes'),scanRun=got('scanRun'),zero=got('zeroLive');
  const saLive=seconds(liveSample.last_sample),catalogAge=seconds(quote.last_quote),runAge=seconds(scanRun.checked_utc);
  const sampleAge=Number.isFinite(saLive)?saLive:null;
  const quoteAge=Number.isFinite(catalogAge)?catalogAge:null;
  const active00=Number(zero.active_00||0),near57=Number(zero.near57_00||0);
  const recovery=got('recovery'),recoveryAge=seconds(recovery.run_utc);
  const feedMetrics={sample_age_sec:sampleAge,catalog_age_sec:quoteAge,scan_run_age_sec:Number.isFinite(runAge)?runAge:null,active_00:active00,near_57_00:near57,source:'scanner+live_snapshots+catalog',redundancy:{...got("feedResilience"),independent_upstreams:1}};
  // Absence of a new sample is NORMAL when no 0-0 fixtures need sampling.
  // Detect genuine stalls via scanner runs, independent collector health and current 0-0 demand.
  if(bad('samples')||bad('quotes')||bad('scanRun')||bad('zeroLive'))
    state.feed=phase('warn','Diagnostic cote incomplet; una dintre sursele D1 nu poate fi citită',feedMetrics);
  else if(!Number.isFinite(runAge)||runAge>150||sa>150)
    state.feed=phase('down','Scannerul de cote nu mai confirmă procesarea (ultima rulare '+(Number.isFinite(runAge)?runAge+'s':'necunoscut')+')',feedMetrics);
  else if(scanRun.error)
    state.feed=phase('warn','Scannerul a raportat eroare: '+String(scanRun.error).slice(0,130),feedMetrics);
  else if(!bad('latestLive')&&!bad('recovery')&&Number(live.saved||0)===0&&!live.error&&la<160&&recoveryAge<160&&Number(recovery.provider_total||0)===0&&!recovery.errors)
    state.feed=phase('ok','Fără meciuri live confirmate de provider; colectorul și recuperarea rulează normal',feedMetrics);
  else if(la>660||sn>660)
    state.feed=phase('down','Capturile live nu mai sunt actualizate ('+Math.min(la,sn)+'s)',feedMetrics);
  else if(catalogAge>660)
    state.feed=phase('down','Catalogul cotelor nu mai este actualizat ('+catalogAge+'s)',feedMetrics);
  else if(!Number.isFinite(saLive)||saLive>180){
    if(near57>0)
      state.feed=phase('down','Există '+near57+' meciuri 0–0 aproape de 57′, fără mostre recente de cote',feedMetrics);
    else if(active00>0)
      state.feed=phase('warn','Există '+active00+' meciuri 0–0 active, dar fără mostre noi de cote',feedMetrics);
    else
      state.feed=phase('ok','Cote și scanner active; fără meciuri 0–0 de eșantionat în ultima captură live',feedMetrics);
  } else if(saLive>75)
    state.feed=phase('warn','Ultima mostră a scannerului are '+saLive+'s; colectarea funcționează',feedMetrics);
  else
    state.feed=phase('ok','Cote live verificate de scanner acum '+saLive+'s',feedMetrics);
  if(bad('feedResilience'))state.feed=phase('warn','Redundancy audit is unavailable',feedMetrics);
   else if(Number(got('feedResilience').primary_errors||0)>0)state.feed=phase('warn','The primary feed had errors; fallback status is in metrics',feedMetrics);
  const guardian=got('feedGuardian'), guardianAge=seconds(guardian.checked_utc);
  if(bad('feedGuardian')||guardianAge>180){
    if(state.feed.status==='ok')state.feed=phase('warn','Feed Guardian nu are un audit recent; verifică sursa cotelor',feedMetrics);
  }else if(String(guardian.severity).toUpperCase()==='CRITICAL'){
    state.feed=phase('down','Feed Guardian CRITICAL: verifică colectarea, cotele și scannerul',{...feedMetrics,guardian_status:guardian.severity,guardian_unresolved:Number(guardian.unresolved||0),guardian_age_sec:guardianAge});
  }else if(String(guardian.severity).toUpperCase()==='DEGRADED' && state.feed.status!=='down'){
    state.feed=phase('warn','Cote incomplete: '+Number(guardian.unresolved||0)+' oferte nerezolvate; scannerul și fallback-ul sunt monitorizate',{...feedMetrics,guardian_status:guardian.severity,guardian_unresolved:Number(guardian.unresolved||0),guardian_missing_quotes:Number(guardian.missing_quotes||0),guardian_age_sec:guardianAge});
  }
   if(bad('latestLive')||bad('lastGoodLive')||bad('snapshot'))state.history=phase('down','Nu pot citi ingestia de instantanee live');
  else if(live.error){
    const detail='Instantanee istorice: '+String(live.error).slice(0,145)+' · ultimul succes '+(Number.isFinite(ga)?ga+'s':'necunoscut');
    state.history=phase(ga>900?'down':'warn',detail,{age_sec:la,last_success_age_sec:Number.isFinite(ga)?ga:null});
  }else if(la>900) state.history=phase('down','Instantanee istorice blocate de '+la+'s',{age_sec:la});
  else if(la>420) state.history=phase('warn','Instantanee istorice întârziate '+la+'s',{age_sec:la});
  else state.history=phase('ok','Arhivare instantanee: ultima rulare '+la+'s, '+Number(live.saved||0)+' salvări',{age_sec:la,snapshot_age_sec:Number.isFinite(sn)?sn:null});
  const signal=got('alerts'),fcm=got('fcm'),aa=seconds(signal.triggered_utc),fa=seconds(fcm.updated_utc);
  if(bad('alerts')||bad('fcm'))state.notifications=phase('warn','Istoricul FCM nu poate fi citit');
  else if(aa>900)state.notifications=phase('ok','Fără semnale recente de livrat (nu este eroare)',{latest_signal_age_sec:Number.isFinite(aa)?aa:null});
  else if(fa>aa+120)state.notifications=phase('warn','Există semnal recent fără confirmarea trimiterii FCM',{latest_signal_age_sec:aa,fcm_age_sec:fa});
  else state.notifications=phase('ok','FCM: trimitere înregistrată; nu garantează afișarea pe telefon',{latest_signal_age_sec:aa,fcm_age_sec:fa});
  const gaps=got('gaps'),problems=Number(gaps.n||0);
  state.pipeline=bad('gaps')?phase('warn','Audit scanner indisponibil'):problems?phase('warn',problems+' goluri de scanare în ultimele 15 minute',{gaps:problems}):phase('ok','Fără goluri de scanner în ultimele 15 minute');
  const mob=got('mobile'),ma=seconds(mob.last_heartbeat_utc);
  state.android=bad('mobile')?phase('warn','Nu pot citi heartbeat Android'):!Number.isFinite(ma)?phase('warn','APK fără heartbeat nou; necesită versiune cu System Pulse'):ma>160?phase('warn','APK fără heartbeat de '+ma+'s (poate fi în fundal)',{age_sec:ma,foreground:!!mob.foreground}):!mob.foreground?phase('ok','APK în fundal; ultima comunicare '+ma+'s',{age_sec:ma,foreground:false}):phase('ok','APK activ; ultima comunicare '+ma+'s',{age_sec:ma,foreground:true,app_version:mob.app_version});
  return state;
}
async function record(env,states){
  const now=new Date().toISOString();
  for(const [name,s] of Object.entries(states)){
    const old=await env.DB.prepare('SELECT status FROM sb_radar_pulse_state_v1 WHERE component=?').bind(name).first();
    if(old&&old.status!==s.status)await env.DB.prepare('INSERT INTO sb_radar_pulse_incidents_v1(component,previous_status,new_status,detail,observed_utc) VALUES(?,?,?,?,?)').bind(name,old.status,s.status,s.detail,now).run();
    await env.DB.prepare("INSERT INTO sb_radar_pulse_state_v1(component,status,detail,metric_json,observed_utc) VALUES(?,?,?,?,?) ON CONFLICT(component) DO UPDATE SET status=excluded.status,detail=excluded.detail,metric_json=excluded.metric_json,observed_utc=excluded.observed_utc").bind(name,s.status,s.detail,JSON.stringify(s.metric),now).run();
  }
}
export default {
 async fetch(req,env){
  const p=new URL(req.url).pathname;
  if(p==='/health'&&req.method==='GET')return json({ok:true,service:'sb-radar-system-pulse',version:'1.5.0-direct-isolation-outbox'});
  const cors=req.headers.get('origin')===ORIGIN;
  if(req.method==='OPTIONS'&&cors)return new Response(null,{status:204,headers:{'access-control-allow-origin':ORIGIN,'access-control-allow-headers':'Authorization, Content-Type','access-control-allow-methods':'GET,POST,OPTIONS','access-control-max-age':'600'}});
  if(p!=='/v1/pulse'&&p!=='/v1/mobile/heartbeat'&&p!=='/v1/direct/overview'&&p!=='/v1/direct/history'&&p!=='/v1/direct/pipeline'&&p!=='/v1/direct/receipt'&&p!=='/v1/direct/match')return json({error:'not_found'},404,cors);
  const who=await ownerDevice(req,env);
  if(!who)return json({error:'owner_authorization_required'},401,cors);
  if(p==='/v1/direct/match'&&req.method==='GET'){const m=await directMatchDetail(env,req);return json(m,m.ok?200:404,cors);}
  if(p==='/v1/direct/receipt'&&req.method==='POST')return json(await directMobileReceipt(req,env,who.device_id),200,cors);
  if(p==='/v1/direct/pipeline'&&req.method==='GET')return json(await restPipelineOverview(env),200,cors);
  if(p==='/v1/direct/overview'&&req.method==='GET')return json(await directOverview(env),200,cors);
  if(p==='/v1/direct/history'&&req.method==='GET'){const d=await directHistory(req,env);return json(d,d.error?400:200,cors); }
  if(p==='/v1/mobile/heartbeat'&&req.method==='POST'){
   const j=await req.json().catch(()=>({}));
   await env.DB.prepare("INSERT INTO sb_radar_pulse_mobile_v1(device_id,foreground,app_version,last_heartbeat_utc) VALUES(?,?,?,?) ON CONFLICT(device_id) DO UPDATE SET foreground=excluded.foreground,app_version=excluded.app_version,last_heartbeat_utc=excluded.last_heartbeat_utc").bind(who.device_id,j.foreground===true?1:0,String(j.app_version||'').slice(0,25),new Date().toISOString()).run();
   return json({ok:true,interval_sec:30},200,cors);
  }
  if(p==='/v1/pulse'&&req.method==='GET'){
   let rows=(await env.DB.prepare('SELECT component,status,detail,metric_json,observed_utc FROM sb_radar_pulse_state_v1 WHERE component NOT IN (\'news\',\'dossier_xi\',\'dossier_context\',\'oddsplot\') ORDER BY component').all()).results||[];
   // Cron changes can take time to propagate. A privileged Admin read bootstraps
   // the pulse and refreshes stale data, never touching the betting pipeline.
   if(!rows.length || seconds(rows[0].observed_utc)>140){
     await record(env,await evaluate(env));
     rows=(await env.DB.prepare('SELECT component,status,detail,metric_json,observed_utc FROM sb_radar_pulse_state_v1 WHERE component NOT IN (\'news\',\'dossier_xi\',\'dossier_context\',\'oddsplot\') ORDER BY component').all()).results||[];
   }
   const incidents=(await env.DB.prepare('SELECT component,previous_status,new_status,detail,observed_utc FROM sb_radar_pulse_incidents_v1 WHERE component NOT IN (\'news\',\'dossier_xi\',\'dossier_context\',\'oddsplot\') ORDER BY id DESC LIMIT 20').all()).results||[];
   const generated=rows[0]?.observed_utc||null;
   return json({ok:true,generated_utc:generated,age_sec:Number.isFinite(seconds(generated))?seconds(generated):null,stale:seconds(generated)>140,components:rows.map(r=>({component:r.component,status:r.status,detail:r.detail,metrics:JSON.parse(r.metric_json||'{}'),observed_utc:r.observed_utc})),incidents},200,cors);
  }
  return json({error:'method_not_allowed'},405,cors);
 },
 async scheduled(event,env,ctx){ctx.waitUntil((async()=>{try{await syncDirectRest(env)}catch(e){console.error('direct_rest_tick',String(e).slice(0,300))}await record(env,await evaluate(env))})().catch(e=>console.error('system_pulse_tick',String(e).slice(0,300))));}
};

async function evaluateCurrent(env,priority){
 const queries={
 db:"SELECT 1 ok",
 quote:"SELECT checked_utc,status,received,valid_count,invalid_count,missing_count,changed_count,archived_count,json_extract(payload_json,'$.archive_verified') archive_verified FROM quote_feed_coverage_v1 WHERE id=1",
 detector:"SELECT h.last_executed_utc,h.last_capture_utc,c.enabled,c.notifications_enabled FROM sb_cutremur_detector_health_v1 h JOIN sb_cutremur_config_v1 c USING(id) WHERE h.id=1",
 live:"SELECT started_utc,saved,error FROM live_runs ORDER BY id DESC LIMIT 1",
 guard:"SELECT checked_utc,severity,details FROM sb_radar_feed_guardian_v1 ORDER BY checked_utc DESC LIMIT 1",
 origin:"SELECT * FROM sb_origin_shield_health_v1",
 sse:"SELECT r.started_utc,r.finished_utc,r.status,r.http_status,r.transport_ok,r.identity_matched,r.matched_same_increment,r.mismatch_same_increment,r.observed_changes,r.corroborated_changes,json_extract(r.details_json,'$.crosscheck.identity_conflicts') identity_conflicts,json_extract(r.details_json,'$.crosscheck.provider_identity_changes_confirmed') provider_identity_changes_confirmed,json_extract(r.details_json,'$.crosscheck.rest_missing_but_stream_present') availability_conflicts,(SELECT finished_utc FROM sb_sse_integrity_runs_v1 WHERE corroborated_changes>0 AND transport_ok=1 AND mismatch_same_increment=0 ORDER BY started_utc DESC LIMIT 1) last_price_proof_utc,cfg.enabled hybrid_enabled,cfg.daily_cap,COALESCE(d.accepted,0) accepted_today,h.session_utc,h.checked_utc heartbeat_utc,h.status session_status,h.last_frame_utc,h.accepted session_accepted,h.offered session_offered,h.error session_error FROM sb_sse_integrity_runs_v1 r LEFT JOIN sb_sse_hybrid_config_v1 cfg ON cfg.id=1 LEFT JOIN sb_sse_hybrid_day_v1 d ON d.day_utc=strftime('%Y-%m-%d','now') LEFT JOIN sb_sse_hybrid_health_v1 h ON h.id=1 ORDER BY r.started_utc DESC LIMIT 1",
 fcm:"SELECT * FROM sb_radar_fcm_pipeline_health_v1 WHERE id=1",
 dualfcm:"SELECT * FROM sb_cutremur_dispatch_health_v1 WHERE id=1",
 device:"SELECT COUNT(*) n FROM sb_radar_fcm_registry f JOIN ghost_equal_mobile_devices m USING(device_id) JOIN sb_owner_authorized_devices ow USING(device_id) WHERE m.blocked=0 AND LENGTH(f.fcm_token)>20",
 mobile:"SELECT foreground,app_version,last_heartbeat_utc FROM sb_radar_pulse_mobile_v1 ORDER BY last_heartbeat_utc DESC LIMIT 1",
 results:"SELECT finished_utc,errors FROM results_runs ORDER BY id DESC LIMIT 1",
 };
 const keys=Object.keys(queries),values=await Promise.all(keys.map(k=>read(env.DB,queries[k]))),q=Object.fromEntries(keys.map((k,i)=>[k,values[i]]));
 const got=k=>q[k].row||{},bad=k=>!!q[k].error,age=(k,f)=>seconds(got(k)[f]),st={};
 st.cloudflare=phase('ok','Worker System Pulse execută diagnosticul');
 st.database=bad('db')?phase('down','Citirea D1 a eșuat'):phase('ok','Cloudflare D1 răspunde');
 const d=got('detector'),da=age('detector','last_executed_utc');
 st.scanner=bad('detector')||!d.enabled||da>420?phase('warn','Detector Cutremur: verificare necesară',{age_sec:da,enabled:d.enabled,legacy_paused:true}):phase('ok','Detector Cutremur activ; scannerul vechi oprit intenționat',{age_sec:da,legacy_paused:true});
 const s=got('quote'),qa=age('quote','checked_utc'),sm={age_sec:qa,received:s.received,valid:s.valid_count,missing:s.missing_count,invalid:s.invalid_count,archive_verified:s.archive_verified};
 st.feed=bad('quote')||s.status!=='OK'||qa>120||Number(s.archive_verified)!==1?phase('down','Superbet: colectare sau arhivare neverificată',sm):Number(s.missing_count||0)||Number(s.invalid_count||0)?phase('warn','Superbet online: '+s.valid_count+' valide, '+s.missing_count+' absente din ofertă',sm):phase('ok','Superbet online: '+s.valid_count+' cote valide',sm);
 const o=got('origin'),oage=age('origin','last_wide_scan');
 st.origin=bad('origin')||oage>420?phase('warn','Origin Shield: verificare necesară',{age_sec:oage}):phase('ok','Origin Shield activ · '+o.active_origins+' origini active',{age_sec:oage,origins:o.active_origins,sse_status:o.sse_status});
 const se=got('sse'),sea=age('sse','finished_utc'),proofAge=seconds(se.last_price_proof_utc),ha=seconds(se.heartbeat_utc),hybrid=Number(se.hybrid_enabled)===1,conflict=Number(se.mismatch_same_increment)>0||Number(se.identity_conflicts||0)>Number(se.provider_identity_changes_confirmed||0)||se.status==='CROSSCHECK_ERROR';
 st.sse=bad('sse')||sea>1200||Number(se.transport_ok)!==1?phase('warn','SSE: transport neverificat sau întârziat',se):hybrid&&(ha>150||se.session_error||se.session_status==='DISCONNECTED')?phase('warn','SSE hibrid: verifică heartbeat; REST rămâne activ',se):conflict?phase('warn','SSE: conflict de date; capturile suspecte sunt excluse',se):hybrid&&Number(se.accepted_today)>=Number(se.daily_cap)?phase('warn','SSE: plafon zilnic atins; REST activ',se):proofAge<=86400?phase('ok','SSE '+(hybrid?'hibrid activ':'validat')+' · '+Number(se.accepted_today||0)+' capturi suplimentare azi; '+Number(se.provider_identity_changes_confirmed||0)+' identități izolate',se):phase('warn','SSE: transport activ, delta preț neconfirmată recent',se);
 const l=got('live'),la=age('live','started_utc');
 st.history=bad('live')||l.error||la>150?phase('warn','Colectare live: verificare necesară',{age_sec:la,error:l.error}):phase('ok','Colectare live activă: '+l.saved+' salvări',{age_sec:la});
 const f=got('fcm'),df=got('dualfcm'),fa=age('fcm','checked_utc'),dfa=age('dualfcm','checked_utc'),devices=Number(got('device').n||0);
 const fm={age_sec:fa,cutremur_dispatch_age_sec:dfa,devices,events:df.events,accepted:df.sent,failed:df.failed,error:df.error};
 st.notifications=bad('fcm')||fa>180||f.status!=='ok'||!devices?phase('warn','FCM general: verificare necesară',fm):bad('dualfcm')||dfa>180||df.status!=='ok'?phase('warn','FCM Cutremur: heartbeat neconfirmat sau eroare',fm):phase('ok','FCM Cutremur activ · '+devices+' dispozitiv(e) autorizat(e); '+Number(df.events||0)+' evenimente eligibile',fm);
 const g=got('guard'),ga=age('guard','checked_utc');
 st.pipeline=bad('guard')||ga>180?phase('warn','Guardian fără audit recent',{age_sec:ga}):phase(g.severity==='CRITICAL'?'down':g.severity==='DEGRADED'?'warn':'ok','Guardian '+g.severity+' · monitorizare Cutremur',{age_sec:ga,severity:g.severity});
 const m=got('mobile'),ma=age('mobile','last_heartbeat_utc');
 st.android=bad('mobile')||!Number.isFinite(ma)?phase('warn','Heartbeat APK indisponibil'):ma>86400?phase('warn','APK fără contact peste 24h',{age_sec:ma,app_version:m.app_version}):!m.foreground?phase('ok','APK în fundal · ultim contact '+ma+'s',{age_sec:ma,foreground:false,app_version:m.app_version}):ma>900?phase('warn','APK: ultim contact '+ma+'s; starea foreground nu mai este confirmată',{age_sec:ma,app_version:m.app_version}):phase('ok','APK · ultim contact '+ma+'s',{age_sec:ma,foreground:!!m.foreground,app_version:m.app_version});
 const rr=got('results'),ra=age('results','finished_utc');st.results=bad('results')||rr.errors||ra>660?phase('warn','Rezultate: verificare necesară',{age_sec:ra}):phase('ok','Rezultate actualizate',{age_sec:ra});


 const direct=await env.DIRECT_DB.prepare("SELECT s.source,s.validation_state,s.enabled,c.collector_enabled,c.mode,a.status access_status,a.reason access_reason,d.checked_utc,d.status diagnostic_status,o.received_ms AS last_receipt_ms,o.observed_count,o.scope,(SELECT COUNT(*) FROM direct_collection_current_v1 x WHERE x.source=s.source) saved_count FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) LEFT JOIN direct_access_guard_v1 a USING(source) LEFT JOIN direct_diagnostic_runs_v1 d USING(source) LEFT JOIN direct_collection_observation_v1 o USING(source) ORDER BY s.source").all().then(r=>r.results).catch(()=>null);

 const now=Date.now();
 const configured=(direct||[]).filter(x=>['NESINE','ELITBET'].includes(x.source));
 const rest=await env.DIRECT_DB.prepare("SELECT source,observed_ms,processed_ms,status,detail_json FROM direct_rest_pipeline_state_v1").all().then(r=>r.results).catch(()=>null);
 const mobile=await env.DIRECT_DB.prepare("SELECT source,MAX(last_poll_ms) last_poll_ms,MAX(CASE WHEN last_poll_ms>=? THEN notifications_allowed ELSE 0 END) allowed FROM direct_mobile_heartbeat_v1 GROUP BY source").bind(now-180000).all().then(r=>r.results).catch(()=>null);
 const hits=await env.DIRECT_DB.prepare("SELECT source,COUNT(*) hits,SUM(CASE WHEN settlement='PENDING' THEN 1 ELSE 0 END) pending,SUM(CASE WHEN settlement='PENDING' AND kickoff_ms<? THEN 1 ELSE 0 END) overdue FROM direct_rest_hits_v1 GROUP BY source").bind(now-14400000).all().then(r=>r.results).catch(()=>null);
 const receipts=await env.DIRECT_DB.prepare("SELECT source,COUNT(*) receipts,MAX(received_ms) last_receipt_ms FROM direct_rest_receipts_v1 GROUP BY source").all().then(r=>r.results).catch(()=>null);
 const runs=await env.DIRECT_DB.prepare('SELECT * FROM direct_rest_run_health_v2').all().then(r=>r.results).catch(()=>null);
 const dispatch=await env.DB.prepare('SELECT * FROM sb_direct_rest_dispatch_health_v1 WHERE id=1').first().catch(()=>null);
 let collecting=0,processing=0;
 for(const source of ['NESINE','ELITBET']){
  const c=configured.find(x=>x.source===source),r=rest?.find(x=>x.source===source),m=mobile?.find(x=>x.source===source),h=hits?.find(x=>x.source===source),ack=receipts?.find(x=>x.source===source);
  const age=t=>Number.isFinite(Number(t))&&Number(t)>0&&Number(t)<=now+5000?Math.max(0,Math.floor((now-Number(t))/1000)):null;
  const run=runs?.find(x=>x.source===source);const ra=age(run?.checked_ms);
  const ca=age(c?.last_receipt_ms),pa=age(r?.processed_ms),ma=age(m?.last_poll_ms),lag=c?.last_receipt_ms&&r?.observed_ms?Math.max(0,Math.round((c.last_receipt_ms-r.observed_ms)/1000)):null;
  const co=!!c&&c.collector_enabled===1&&c.access_status==='OPEN'&&ca!==null&&ca<=360;
  const pr=co&&!!r&&r.status==='REST_VERIFIED_SUBSET'&&pa!==null&&pa<=360&&lag!==null&&lag<=180&&ra!==null&&ra<=180&&['PROCESSED','NO_NEW_OBSERVATION','OBSERVATION_ADVANCED'].includes(run?.status);
  if(co)collecting++;if(pr)processing++;
  let coverage={};try{coverage=JSON.parse(r?.detail_json||'{}')}catch{}
  const metrics={collection_age_sec:ca,processing_age_sec:pa,processing_lag_sec:lag,run_age_sec:ra,run_status:run?.status??null,observed_count:c?.observed_count??null,coverage,push_verified:false,hits:h?.hits??0,pending:h?.pending??0,settlement_overdue:h?.overdue??0};
  const key='direct_'+source.toLowerCase();
  st[key]=!co||!pr?phase('down',source+': '+(!co?'colector REST blocat/vechi':'detector REST blocat/vechi'),metrics):phase(coverage.rejected>0||coverage.matched===0||metrics.settlement_overdue>0?'warn':'ok',source+' REST activ · '+Number(coverage.matched||0)+'/'+Number(coverage.input||0)+' identități · PUSH nevalidat',metrics);
  st[key+'_mobile']=phase(ma!==null&&ma<=180&&Number(m?.allowed)===1?'ok':'warn',source+' · '+(ma===null?'fără heartbeat RC108':ma>180?'heartbeat APK vechi':Number(m?.allowed)!==1?'notificări nepermise':'poll APK confirmat')+' · '+Number(ack?.receipts||0)+' postări raportate',{last_poll_age_sec:ma,notifications_allowed:m?.allowed??null,receipts:ack?.receipts??0,last_post_age_sec:age(ack?.last_receipt_ms),proof:'ANDROID_POSTED_NOT_USER_SEEN'});
 }
 let dispatchMetrics={};try{dispatchMetrics=JSON.parse(dispatch?.detail_json||'{}')}catch{}
 st.direct_delivery=phase(!dispatch||now-dispatch.checked_ms>180000?'warn':dispatch.status==='OK'?'ok':'warn',!dispatch?'Dispecer direct neconfirmat':'FCM wake · '+dispatch.status+' · '+Number(dispatchMetrics.posted||0)+' postări confirmate',dispatchMetrics);
 st.direct_feeds=phase(collecting===2&&processing===2?'ok':'warn','REST: '+collecting+'/2 colectează; '+processing+'/2 detectoare active · PUSH nevalidat',{collection_count:collecting,rest_detector_count:processing,push_verified_count:0});
 return st;
}


// Read-only owner-authorized view of staging. Not a production detector.
const DIRECT_SOURCES=['NESINE','ELITBET'];
const DIRECT_CANDIDATES_SQL="WITH seen AS (SELECT o.source,json_extract(k.value,'$[0]') event_id,json_extract(k.value,'$[1]') market_id,json_extract(k.value,'$[2]') kickoff_raw,o.received_ms observed_ms FROM direct_collection_observation_v1 o,json_each(o.observed_keys_json) k WHERE o.source=?), eligible AS (SELECT c.*,s.observed_ms FROM direct_collection_current_v1 c JOIN seen s USING(source,event_id,market_id,kickoff_raw) WHERE c.source=? AND (c.source='ELITBET' OR (CAST(c.kickoff_raw AS INTEGER)>? AND CAST(c.kickoff_raw AS INTEGER)<=?))) SELECT e.source,e.event_id,e.market_id,e.kickoff_raw,e.home,e.away,e.payload_json,e.received_ms,e.observed_ms,(SELECT h.payload_json FROM direct_collection_changes_v1 h WHERE h.source=e.source AND h.event_id=e.event_id AND h.market_id=e.market_id AND h.kickoff_raw=e.kickoff_raw ORDER BY h.received_ms LIMIT 1) first_json FROM eligible e ORDER BY e.received_ms DESC LIMIT 250";
function directTriplet(x){
 if(!x)return null;
 let a;
 if(x.source==='NESINE'){
 const p=new Map((x.rawOutcomes||[]).map(o=>[o.code,o.price]));a=[p.get(1),p.get(2),p.get(3)];
 }else if(x.source==='ELITBET')a=[x.p1,x.px,x.p2];
 else return null;
 return a.every(n=>typeof n==='number'&&Number.isFinite(n)&&n>1&&n<=1000)?a:null;
}
function directCandidate(r,now){
 let p,f;try{p=JSON.parse(r.payload_json);f=JSON.parse(r.first_json||'null')}catch{return null;}
 const q=directTriplet(p),open=directTriplet(f);
 if(!q||p.source!==r.source||p.eventId!==r.event_id||p.marketId!==r.market_id||p.home!==r.home||p.away!==r.away)return null;
 const kickoff=Number.isSafeInteger(p.kickoffMs)?p.kickoffMs:null;
 const fresh=now-Number(r.observed_ms)<=900000&&Number(r.observed_ms)<=now+5000;
 const identity=!!open&&f.source===p.source&&f.eventId===p.eventId&&f.marketId===p.marketId&&f.home===p.home&&f.away===p.away&&f.kickoffMs===p.kickoffMs&&f.kickoffRaw===p.kickoffRaw;
 let progress=null;
 if(identity&&fresh&&kickoff!==null&&kickoff>now&&kickoff<=now+172800000){
 const i=open[0]>open[2]?0:open[2]>open[0]?2:-1;
 if(i>=0){const j=2-i;progress=Math.max(0,Math.min(100,200*(1-q[i]/open[i]),100*(q[j]/open[j]-1)));}
 }
 return {source:r.source,event_id:r.event_id,market_id:r.market_id,kickoff_raw:r.kickoff_raw,kickoff_ms:kickoff,home:r.home,away:r.away,league:p.league||null,country:p.country||p.countryCode||null,odds:q,first_odds:identity?open:null,first_seen_ms:identity?f.receivedMs:null,last_change_ms:r.received_ms,observed_ms:r.observed_ms,fresh,progress_observed:progress,verification:'STAGING',blocker:p.blocker||'VALIDATION_REQUIRED'};
}
async function directOverview(env){
 const now=Date.now(),db=env.DIRECT_DB;
 const statuses=(await db.prepare("SELECT s.source,s.validation_state,s.enabled,c.collector_enabled,c.mode,d.checked_utc,d.status diagnostic_status,o.received_ms last_receipt_ms,o.observed_count,o.scope,(SELECT COUNT(*) FROM direct_collection_current_v1 x WHERE x.source=s.source) saved_count FROM direct_sources_v1 s JOIN direct_collection_control_v1 c USING(source) LEFT JOIN direct_diagnostic_runs_v1 d USING(source) LEFT JOIN direct_collection_observation_v1 o USING(source) WHERE s.source IN ('NESINE','ELITBET') ORDER BY s.source").all()).results||[];
 const sources=await Promise.all(DIRECT_SOURCES.map(async source=>{
 const status=statuses.find(x=>x.source===source)||{source};
 const rows=(await db.prepare(DIRECT_CANDIDATES_SQL).bind(source,source,now,now+172800000).all()).results||[];
 const candidates=rows.map(r=>directCandidate(r,now)).filter(Boolean);
 const ranked=candidates.filter(r=>r.progress_observed!==null).sort((a,b)=>b.progress_observed-a.progress_observed||a.kickoff_ms-b.kickoff_ms);
 const list=source==='NESINE'?[...ranked,...candidates.filter(r=>r.progress_observed===null)].slice(0,60):candidates.slice(0,48);
 return {...status,production_detector:Number(status.enabled)===1,rank_kind:'OBSERVATIONAL_ONLY',ranked_count:ranked.length,rows:list};
 }));
 return {ok:true,now_ms:now,production:false,sources};
}
async function directHistory(req,env){
 const u=new URL(req.url),source=u.searchParams.get('source'),event=u.searchParams.get('event_id'),market=u.searchParams.get('market_id'),kickoff=u.searchParams.get('kickoff_raw');
 if(!DIRECT_SOURCES.includes(source)||!event||!market||!kickoff||[event,market,kickoff].some(v=>v.length>80))return {error:'invalid_identity'};
 const db=env.DIRECT_DB;
 const raw=(await db.prepare("SELECT received_ms,payload_json FROM direct_collection_changes_v1 WHERE source=? AND event_id=? AND market_id=? AND kickoff_raw=? ORDER BY received_ms DESC LIMIT 240").bind(source,event,market,kickoff).all()).results||[];
 const rows=raw.reverse().flatMap(r=>{try{const p=JSON.parse(r.payload_json),q=directTriplet(p);return q?[{received_ms:r.received_ms,odds:q}]:[]}catch{return []}});
 return {ok:true,source,event_id:event,market_id:market,kickoff_raw:kickoff,rows,production:false};
}


async function directMobileReceipt(req,env,device){
 const j=await req.json().catch(()=>null),now=Date.now(),db=env.DIRECT_DB;
 if(!j||!['NESINE','ELITBET'].includes(j.source))return {ok:false,error:'invalid_source'};
 if(j.kind==='poll'){
  if(!Number.isSafeInteger(j.api_ms)||j.api_ms>now+5000||now-j.api_ms>180000)return {ok:false,error:'invalid_api_time'};
  await db.prepare("INSERT INTO direct_mobile_heartbeat_v1(source,device_id,last_poll_ms,last_api_ms,notifications_allowed,app_version) VALUES(?,?,?,?,?,?) ON CONFLICT(source,device_id) DO UPDATE SET last_poll_ms=excluded.last_poll_ms,last_api_ms=excluded.last_api_ms,notifications_allowed=excluded.notifications_allowed,app_version=excluded.app_version WHERE excluded.last_api_ms>=direct_mobile_heartbeat_v1.last_api_ms").bind(j.source,device,now,j.api_ms,j.notifications_allowed===true?1:0,String(j.app_version||'').slice(0,80)).run();
  return {ok:true};
 }
 if(j.kind==='posted'&&['HIT','SETTLEMENT'].includes(j.stage)&&/^[0-9]{1,16}$/.test(String(j.event_id))&&Number.isSafeInteger(j.kickoff_ms)&&Number.isSafeInteger(j.posted_ms)&&j.posted_ms<=now+5000&&j.posted_ms>=now-604800000){
  const hit=await db.prepare("SELECT detected_ms,settlement,settled_ms FROM direct_rest_hits_v1 WHERE source=? AND event_id=? AND kickoff_ms=?").bind(j.source,String(j.event_id),j.kickoff_ms).first();
  if(!hit||j.posted_ms<hit.detected_ms||j.stage==='SETTLEMENT'&&(!['WIN','LOSS','VOID'].includes(hit.settlement)||j.posted_ms<hit.settled_ms))return {ok:false,error:'unknown_detection_or_settlement'};
  await db.prepare("INSERT INTO direct_rest_receipts_v1(source,event_id,kickoff_ms,device_id,stage,posted_ms,received_ms) VALUES(?,?,?,?,?,?,?) ON CONFLICT(source,event_id,kickoff_ms,device_id,stage) DO NOTHING").bind(j.source,String(j.event_id),j.kickoff_ms,device,j.stage,j.posted_ms,now).run();
  return {ok:true,proof:'ANDROID_POSTED_NOT_USER_SEEN'};
 }
 return {ok:false,error:'invalid_receipt'};
}


async function directMatchDetail(env,req){
 const u=new URL(req.url),source=u.searchParams.get('source'),event=u.searchParams.get('event_id'),ko=Number(u.searchParams.get('kickoff_ms'));
 if(!['NESINE','ELITBET'].includes(source)||!/^[0-9]{1,16}$/.test(event||'')||!Number.isSafeInteger(ko)||ko<=0)return {ok:false,error:'INVALID_IDENTITY'};
 const db=env.DIRECT_DB,now=Date.now();
 const cur=await db.prepare("SELECT * FROM direct_rest_current_v1 WHERE source=? AND event_id=? AND kickoff_ms=?").bind(source,event,ko).first();
 const hit=await db.prepare("SELECT * FROM direct_rest_hits_v1 WHERE source=? AND event_id=? AND kickoff_ms=?").bind(source,event,ko).first();
 if(!cur&&!hit)return {ok:false,error:'MATCH_NOT_FOUND'};
 if(cur&&hit&&(cur.sb_event_id!==hit.sb_event_id||cur.market_id!==hit.market_id||cur.home!==hit.home||cur.away!==hit.away))return {ok:false,error:'IDENTITY_CONFLICT'};
 const r=hit||cur,p=JSON.parse(r.payload_json),latest=cur?JSON.parse(cur.payload_json):null;
 const live=await env.DB.prepare("SELECT home_score,away_score,minute,period,captured_utc FROM live_snapshots WHERE event_id=? AND kickoff_utc IS NOT NULL AND CAST(ROUND((julianday(kickoff_utc)-2440587.5)*86400000) AS INTEGER)=? AND julianday(captured_utc)>=julianday('now','-2 minutes') ORDER BY captured_utc DESC LIMIT 1").bind(r.sb_event_id,ko).first();
 const l=live&&ko<=now&&Date.parse(live.captured_utc)>=ko&&now-Date.parse(live.captured_utc)>=-5000&&now-Date.parse(live.captured_utc)<=120000&&['R1','R2','HT','1H','2H'].includes(live.period)&&Number.isInteger(live.home_score)&&Number.isInteger(live.away_score)&&live.home_score>=0&&live.away_score>=0?{score:[live.home_score,live.away_score],minute:live.minute,period:live.period,observed_ms:Date.parse(live.captured_utc),source:'Superbet matched live'}:null;
 const review=hit?await db.prepare("SELECT status,detail,checked_ms FROM direct_rest_settlement_review_v1 WHERE source=? AND event_id=? AND kickoff_ms=?").bind(source,event,ko).first():null;
 const observationFresh=!!cur&&cur.observed_ms<=now+5000&&now-cur.observed_ms<=360000&&ko>now;
 return {ok:true,now_ms:now,match:{...p,source,event_id:event,kickoff_ms:ko,market_id:r.market_id,sb_event_id:r.sb_event_id,home:r.home,away:r.away,kickoff_raw:p.kickoff_raw||latest?.kickoff_raw||null,observed_ms:cur?.observed_ms??hit?.detected_ms??null,latest_odds:latest?.odds??null,latest_progress:latest?.progress??null,observation_fresh:observationFresh,detected_ms:hit?.detected_ms??null,settlement:hit?.settlement??null,settled_ms:hit?.settled_ms??null,result:hit?.result_json?JSON.parse(hit.result_json):null,live:hit&&hit.settlement!=='PENDING'?null:l,settlement_review:review}};
}
