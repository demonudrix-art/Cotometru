// Shared FCM transport extension. The detector and delivery ledger live in separate D1.
// Existing Superbet delivery handlers, configuration and source data are not changed.
function externalInfoAppVersion(v){
  const m=String(v||"").match(/^3\.0\.0-rc(\d+)(?:-|$)/);
  return Boolean(m&&Number(m[1])>=66);
}
function externalInfoPayload(r){
  const f=n=>Number(n).toFixed(2).replace(".",",");
  const fixture=(String(r.home)+" — "+String(r.away)).slice(0,140);
  const title="CUTREMUR EXTREM EXTERN · "+String(r.operator).slice(0,70);
  const body="OddsPlot · "+String(r.operator).slice(0,70)+"\n"+fixture+"\n1X2: "+[r.opening_1,r.opening_x,r.opening_2].map(f).join(" / ")+" → "+[r.p1,r.px,r.p2].map(f).join(" / ")+" · captură observată";
  return {stage:"CUTREMUR_EXTERNAL_INFO",source:"ODDSPLOT",information_only:"true",
    external_match_id:String(r.match_id),operator:String(r.operator).slice(0,70),operator_id:String(r.operator_id),
    first_hit:String(r.first_hit),discovered_at:String(r.discovered_at),kickoff:String(r.kickoff),fixture,title,body};
}
async function externalInfoDispatch(env,transport,clock=()=>Math.floor(Date.now()/1000)){
  const db=env.EXTREME_EXTERNAL_DB,registry=env.DB;
  if(!db||!registry||typeof transport!=="function")return {status:"DISABLED"};
  const now=clock();
  const cfg=await db.prepare("SELECT enabled,activated_at FROM external_notification_config WHERE id=1").first();
  if(!cfg||Number(cfg.enabled)!==1||cfg.activated_at>now)return {status:"DISABLED"};
  const hour=Number(new Intl.DateTimeFormat("en-GB",{timeZone:"Europe/Bucharest",hour:"2-digit",hourCycle:"h23"}).format(new Date(now*1000)));
  if(hour>=22||hour<5)return {status:"QUIET_HOURS"};
  // Keep the owner's existing global emergency pause intact. The existing Extrem
  // informational transport permits only the explicitly known COREA-only legacy mode.
  const allowed=async()=>{
    const g=await registry.prepare("SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1").first();
    return !!g&&(Number(g.paused)===0||g.reason==="FCM_COREA_ONLY");
  };
  if(!await allowed())return {status:"OWNER_PAUSE"};
  const events=(await db.prepare("WITH eligible AS (SELECT d.*,e.home,e.away,e.kickoff,o.name AS operator,b.p1 AS opening_1,b.px AS opening_x,b.p2 AS opening_2,ROW_NUMBER() OVER(PARTITION BY d.match_id ORDER BY d.first_hit,d.operator_id) AS rn FROM external_detections d JOIN external_events e USING(match_id) JOIN external_operators o USING(operator_id) JOIN external_openings b USING(match_id,operator_id) WHERE d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL AND e.status='SCHEDULED' AND e.kickoff>? AND d.first_hit BETWEEN ? AND ? AND d.discovered_at BETWEEN ? AND ? AND d.first_hit<=d.discovered_at AND d.latest_at>=? AND d.latest_at<=?) SELECT * FROM eligible WHERE rn=1 ORDER BY first_hit LIMIT 12").bind(now,Math.max(cfg.activated_at,now-1200),now,Math.max(cfg.activated_at,now-600),now,now-900,now).all()).results||[];
  if(!events.length)return {status:"IDLE",events:0};
  const devices=(await registry.prepare("SELECT r.device_id,r.fcm_token,m.app_version FROM sb_radar_fcm_registry r JOIN ghost_equal_mobile_devices m USING(device_id) JOIN sb_owner_authorized_devices ow USING(device_id) WHERE m.blocked=0 AND LENGTH(r.fcm_token)>20 LIMIT 8").all()).results||[];
  const eligibleDevices=devices.filter(d=>externalInfoAppVersion(d.app_version));
  if(!eligibleDevices.length)return {status:"AWAITING_RC66",events:events.length,devices:0};
  let sent=0,failed=0;
  for(const d of eligibleDevices)for(const r of events){
    const t=clock();
    if(r.kickoff<=t||t-r.first_hit>1200||t-r.discovered_at>600)continue;
    if(!await allowed())return {status:"OWNER_PAUSE",sent,failed};
    const valid=await db.prepare("SELECT 1 ok FROM external_detections d JOIN external_events e USING(match_id) JOIN external_notification_config c ON c.id=1 WHERE d.match_id=? AND d.operator_id=? AND d.first_hit=? AND d.quality='VERIFIED_HISTORY' AND e.quarantine IS NULL AND e.status='SCHEDULED' AND e.kickoff>? AND c.enabled=1 AND d.first_hit>=c.activated_at").bind(r.match_id,r.operator_id,r.first_hit,t).first();
    if(!valid)continue;
    await db.prepare("INSERT OR IGNORE INTO external_notification_delivery(match_id,device_id,operator_id,first_hit,created_at,updated_at,status) VALUES(?,?,?,?,?,?,'PENDING')").bind(r.match_id,d.device_id,r.operator_id,r.first_hit,t,t).run();
    const claim=await db.prepare("UPDATE external_notification_delivery SET status='SENDING',attempts=attempts+1,updated_at=?,operator_id=?,first_hit=?,error=NULL WHERE match_id=? AND device_id=? AND attempts<2 AND (status IN ('PENDING','FAILED') OR (status='SENDING' AND updated_at<?))").bind(t,r.operator_id,r.first_hit,r.match_id,d.device_id,t-120).run();
    if(Number(claim.meta?.changes)!==1)continue;
    try{
      await transport(d,externalInfoPayload(r));
      await db.prepare("UPDATE external_notification_delivery SET status='ACCEPTED',updated_at=?,error=NULL WHERE match_id=? AND device_id=? AND status='SENDING'").bind(clock(),r.match_id,d.device_id).run();
      sent++;
    }catch(e){
      await db.prepare("UPDATE external_notification_delivery SET status='FAILED',updated_at=?,error=? WHERE match_id=? AND device_id=? AND status='SENDING'").bind(clock(),String(e?.message||"TRANSPORT_ERROR").slice(0,80),r.match_id,d.device_id).run();
      failed++;
    }
  }
  return {status:failed?"PARTIAL":"OK",events:events.length,devices:eligibleDevices.length,sent,failed};
}
async function externalInfoTick(env){
  let bearer=null,service=null;
  return externalInfoDispatch(env,async(device,data)=>{
    if(!service)service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);
    if(!service||!/^[a-zA-Z0-9-]+$/.test(service.project_id||""))throw Error("FCM_CONFIG_INVALID");
    if(!bearer)bearer=await getAccessToken(service);
    const response=await fetch("https://fcm.googleapis.com/v1/projects/"+service.project_id+"/messages:send",{
      method:"POST",headers:{authorization:"Bearer "+bearer,"content-type":"application/json"},
      body:JSON.stringify({message:{token:device.fcm_token,android:{priority:"HIGH",ttl:"120s",collapse_key:"sb-ext-"+data.external_match_id},data}})
    });
    if(!response.ok)throw Error("FCM_HTTP_"+response.status);
  });
}
