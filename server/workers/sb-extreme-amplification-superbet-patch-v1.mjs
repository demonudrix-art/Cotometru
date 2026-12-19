// Preserve existing Superbet receipt and virtual settlement pipeline; classify using the original baseline.
export function patchPush(s){
 function rep(a,b){const n=s.split(a).length-1;if(n!==1)throw Error('push anchor count '+n+' '+a.slice(0,100));s=s.replace(a,b);}
 rep("WITH eligible AS (SELECT o.*,'SUPERBET' source,o.detected_utc available_utc FROM sb_cutremur_extreme_v2 o JOIN quote_state q", "WITH eligible AS (SELECT o.*,'SUPERBET' source,o.detected_utc available_utc FROM sb_extreme_kind_v1 o JOIN quote_state q");
 rep("if(row.source!=='SUPERBET'||String(row.detected_utc)","if(row.signal_kind==='AMPLIFICATION'||row.source!=='SUPERBET'||String(row.detected_utc)");
 rep("for(const d of devices)for(const row of rows){\n   const t=Date.now()", "for(const d of devices)for(const row of rows){\n   if(row.signal_kind==='AMPLIFICATION'&&Number(String(d.app_version||'').match(/^3\\.0\\.0-rc(\\d+)(?:-|$)/)?.[1]||0)<136)continue;\n   const t=Date.now()");
 rep("+'CUTREMUR EXTREM · '+row.source+(row.signal_source", "+'CUTREMUR EXTREM · '+(row.signal_kind==='AMPLIFICATION'?'AMPLIFICARE · ':'')+row.source+(row.signal_source");
 rep("signal_label:'CUTREMUR EXTREM · '+row.source,signal_source:", "signal_label:'CUTREMUR EXTREM · '+(row.signal_kind==='AMPLIFICATION'?'AMPLIFICARE · ':'')+row.source,signal_kind:row.signal_kind,signal_source:");
 rep("p.result_status,d.device_id,d.fcm_token,m.app_version FROM sb_radar_paper_results_v1 p JOIN match_results mr ON mr.event_id=p.event_id CROSS JOIN", "p.result_status,COALESCE(k.signal_kind,'INVERSION') signal_kind,d.device_id,d.fcm_token,m.app_version FROM sb_radar_paper_results_v1 p JOIN match_results mr ON mr.event_id=p.event_id LEFT JOIN sb_extreme_kind_v1 k ON k.event_id=p.event_id AND p.filter_id='CUTREMUR' CROSS JOIN");
 rep("(p.result_status='WIN' OR (?=1 AND p.result_status='LOSS'", "(p.result_status='WIN' OR (k.signal_kind='AMPLIFICATION' AND p.result_status='LOSS') OR (?=1 AND p.result_status='LOSS'");
 rep("const label=labels[row.filter_id]||String(row.filter_id);", "const label=row.signal_kind==='AMPLIFICATION'?'CUTREMUR · AMPLIFICARE':labels[row.filter_id]||String(row.filter_id);");
 rep(":'SB Radar · WIN SIMULAT';\n    const body=label",":(won?'SB Radar · WIN SIMULAT':'SB Radar · LOSS SIMULAT');\n    const body=label");
 rep("stage:won?'PAPER_WIN':'PAPER_LOSS',paper_only:'true',filter_id:", "stage:won?'PAPER_WIN':'PAPER_LOSS',paper_only:'true',signal_kind:row.signal_kind,filter_id:");
 return s;
}
export function patchGhost(s){
 function rep(a,b){const n=s.split(a).length-1;if(n!==1)throw Error('ghost anchor count '+n+' '+a.slice(0,100));s=s.replace(a,b);}
 const kind="CASE WHEN (o.side='HOME' AND o.opening_1<o.opening_2) OR (o.side='AWAY' AND o.opening_2<o.opening_1) THEN 'AMPLIFICATION' ELSE 'INVERSION' END signal_kind";
 rep("SELECT p.event_id,p.fixture,p.selection,p.odds,p.stake_lei,o.kickoff_utc,l.captured_utc AS live_utc","SELECT p.event_id,p.fixture,p.selection,p.odds,p.stake_lei,o.kickoff_utc,"+kind+",l.captured_utc AS live_utc");
 rep("SELECT p.event_id,p.fixture,p.selection,p.odds,p.stake_lei,p.result_status,o.kickoff_utc,l.captured_utc AS live_utc","SELECT p.event_id,p.fixture,p.selection,p.odds,p.stake_lei,p.result_status,o.kickoff_utc,"+kind+",l.captured_utc AS live_utc");
 rep("o.p1,o.px,o.p2,o.lead_min,r.event_status,CASE WHEN r.verified","o.p1,o.px,o.p2,o.lead_min,"+kind+",r.event_status,CASE WHEN r.verified");
 rep("return json({external_extreme:await sbExternalExtremeData(env),performance,enabled:",`const performance_by_kind=(await env.DB.prepare("SELECT k.signal_kind,count(*) total,coalesce(sum(p.result_status='WIN'),0) wins,coalesce(sum(p.result_status='LOSS'),0) losses,coalesce(sum(p.result_status='PENDING'),0) pending FROM sb_radar_paper_results_v1 p JOIN sb_extreme_kind_v1 k ON p.event_id=k.event_id WHERE p.filter_id='CUTREMUR' GROUP BY k.signal_kind").all()).results||[];
 return json({external_extreme:await sbExternalExtremeData(env),performance,performance_by_kind,enabled:`);
 return s;
}
