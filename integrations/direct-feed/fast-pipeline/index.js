import {WorkerEntrypoint} from 'cloudflare:workers';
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
  else if(fa>aa+120)state.notifications=phase('warn','Există semnal recent fără confirmarea trimiterii FCM',{latest_signal_age_sec:a --- TRUNCATED --- 40,246 chars