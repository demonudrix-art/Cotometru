async function sbDirectRestWakeTick(env){
 const db=env.DB,now=Date.now();let health='OK',metrics={eligible:0,sent:0,failed:0,posted:0,overdue:0};
 try{
  const cfg=await db.prepare("SELECT enabled,notifications_enabled,mode FROM sb_cutremur_config_v1 WHERE id=1").first(),guard=await db.prepare("SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1").first();
  const permitted=cfg?.enabled===1&&cfg.notifications_enabled===1&&cfg.mode==='EXTREME_RESEARCH_V2'&&guard&&(guard.paused===0||guard.reason==='FCM_COREA_ONLY');
  await db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='EXPIRED',updated_ms=? WHERE expires_ms<=? AND status NOT IN ('POSTED','EXPIRED','CANCELLED')").bind(now,now).run();
  if(!permitted){health='PAUSED';return;}
  const rows=(await db.prepare("SELECT o.*,f.fcm_token FROM sb_direct_rest_alert_outbox_v1 o JOIN sb_owner_authorized_devices ow USING(device_id) JOIN ghost_equal_mobile_devices m USING(device_id) JOIN sb_radar_fcm_registry f USING(device_id) WHERE m.blocked=0 AND LENGTH(f.fcm_token)>20 AND o.expires_ms>? AND o.next_attempt_ms<=? AND o.attempts<6 AND o.status IN ('PENDING','FAILED','ACCEPTED','SENDING') AND (o.stage='SETTLEMENT' OR (o.kickoff_ms>? AND EXISTS(SELECT 1 FROM event_catalog e WHERE e.event_id=o.sb_event_id AND e.sport_id=5 AND CAST(ROUND((julianday(e.kickoff_utc)-2440587.5)*86400000) AS INTEGER)=o.kickoff_ms) AND NOT EXISTS(SELECT 1 FROM sb_identity_quarantine_v1 k WHERE k.event_id=o.sb_event_id AND k.status='QUARANTINED') AND NOT EXISTS(SELECT 1 FROM match_results r WHERE r.event_id=o.sb_event_id AND r.event_status IN ('FINISHED','CANCELLED','CANCELED','POSTPONED','ABANDONED','STARTED','LIVE')))) ORDER BY o.next_attempt_ms,o.created_ms LIMIT 24").bind(now,now,now).all()).results||[];
  metrics.eligible=rows.length;
  if(rows.length){
   const service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);if(!service||!/^[a-zA-Z0-9-]+$/.test(service.project_id||''))throw Error('FIREBASE_CONFIG_MISSING');
   let bearer=null;
   for(const r of rows){
    const t=Date.now();if(t>=r.expires_ms)continue;
    const k=[r.source,r.event_id,r.kickoff_ms,r.stage,r.device_id];
    const claim=await db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='SENDING',attempts=attempts+1,next_attempt_ms=?,updated_ms=? WHERE source=? AND event_id=? AND kickoff_ms=? AND stage=? AND device_id=? AND attempts<6 AND expires_ms>? AND next_attempt_ms<=? AND status IN ('PENDING','FAILED','ACCEPTED','SENDING')").bind(t+180000,t,...k,t,t).run();
    if(Number(claim.meta?.changes||0)!==1)continue;
    try{
     if(!bearer)bearer=await getAccessToken(service);
     const data={stage:'DIRECT_REST_SYNC_V1',source:r.source,event_id:String(r.event_id),kickoff_ms:String(r.kickoff_ms),delivery_stage:r.stage,paper_only:'true'};
     const ttl=Math.max(1,Math.min(300,Math.floor((r.expires_ms-t)/1000)));
     const msg={token:r.fcm_token,android:{priority:'HIGH',ttl:ttl+'s',collapse_key:'direct-'+r.source+'-'+r.event_id+'-'+r.stage},data};
     const res=await fetch('https://fcm.googleapis.com/v1/projects/'+service.project_id+'/messages:send',{method:'POST',headers:{authorization:'Bearer '+bearer,'content-type':'application/json'},body:JSON.stringify({message:msg})});
     if(!res.ok)throw Error('FCM_HTTP_'+res.status);
     await db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='ACCEPTED',updated_ms=?,next_attempt_ms=?,last_error=NULL WHERE source=? AND event_id=? AND kickoff_ms=? AND stage=? AND device_id=? AND status='SENDING'").bind(Date.now(),Date.now()+180000,...k).run();metrics.sent++;
    }catch(e){metrics.failed++;await db.prepare("UPDATE sb_direct_rest_alert_outbox_v1 SET status='FAILED',updated_ms=?,next_attempt_ms=?,last_error=? WHERE source=? AND event_id=? AND kickoff_ms=? AND stage=? AND device_id=? AND status='SENDING'").bind(Date.now(),Date.now()+Math.min(300000,60000*Math.pow(2,Math.min(3,r.attempts))),String(e).slice(0,160),...k).run();}
   }
  }
  const stat=await db.prepare("SELECT SUM(CASE WHEN status='POSTED' THEN 1 ELSE 0 END) posted,SUM(CASE WHEN status NOT IN ('POSTED','EXPIRED','CANCELLED') AND expires_ms>? AND (attempts>=6 OR created_ms<?) THEN 1 ELSE 0 END) overdue,SUM(CASE WHEN status='EXPIRED' THEN 1 ELSE 0 END) expired FROM sb_direct_rest_alert_outbox_v1").bind(now,now-300000).first();
  metrics={...metrics,posted:Number(stat?.posted||0),overdue:Number(stat?.overdue||0),expired:Number(stat?.expired||0)};
  if(metrics.failed||metrics.overdue)health='DEGRADED';
 }catch(e){health='ERROR';metrics.error=String(e).slice(0,200);console.error('DIRECT_FCM_WAKE',metrics.error);}
 finally{await db.prepare("INSERT INTO sb_direct_rest_dispatch_health_v1(id,checked_ms,status,detail_json) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET checked_ms=excluded.checked_ms,status=excluded.status,detail_json=excluded.detail_json").bind(Date.now(),health,JSON.stringify(metrics)).run();}
}
