import {normalizeOrionTransport,orionOutcome} from './orion-fcm-diagnostics.mjs';
// Called only by the FCM Worker's private, no-arguments RPC. No wires to bets or public routes.
const M=60000, AGE=10*M;
const tz=new Intl.DateTimeFormat('en-GB',{timeZone:'Europe/Bucharest',hour:'2-digit',hourCycle:'h23'});
const stamp=v=>typeof v==='string'&&Number.isFinite(Date.parse(v))&&new Date(v).toISOString()===v?Date.parse(v):NaN;
const text=v=>String(v||'').replace(/[\p{C}\s]+/gu,' ').trim().slice(0,120);
const deviceId=v=>/^[A-Za-z0-9-]{30,80}$/.test(v||'');
export function quietHours(ms){
  const n=Number(tz.formatToParts(new Date(ms)).find(p=>p.type==='hour')?.value);
  return !Number.isInteger(n)||n>=22||n<5;
}
export function acceptsClient(version,minimum){
  const parse=v=>/^\d{1,4}\.\d{1,4}\.\d{1,4}$/.test(v||'')?v.split('.').map(Number):null;
  const a=parse(version),b=parse(minimum);if(!a||!b)return false;
  for(let i=0;i<3;i++)if(a[i]!==b[i])return a[i]>b[i];return true;
}
export function allowedPause(guard,flag){
  return guard?.paused===0||(guard?.paused===1&&guard.reason==='FCM_COREA_ONLY'&&flag==='1');
}
export function makePayload(ticket,now){
  const id=Number(ticket?.id),ms=stamp(ticket?.registered_utc),ko=stamp(ticket?.kickoff_utc),fixture=text(ticket?.fixture);
  if(!Number.isSafeInteger(id)||id<1||ticket.source!=='ORION_AI'||ticket.status!=='PENDING'||!fixture
     ||!Number.isFinite(ms)||ms>now||now-ms>=AGE||quietHours(ms)||quietHours(now)
     ||!Number.isFinite(ko)||!['PREMATCH','LIVE'].includes(ticket.phase))return null;
  const remaining=Math.min(ms+AGE-now,ticket.phase==='PREMATCH'?ko-now:AGE);
  if(remaining<1000)return null;
  return {android:{priority:'NORMAL',ttl:String(Math.floor(remaining/1000))+'s'},data:{
    stage:'ORION_NEW_SIM_TICKET',source:'ORION_AI',simulation_only:'true',paper_only:'true',
    ticket_id:'ORION_'+id,fixture,created_at:ticket.registered_utc
  }};
}
const iso=ms=>new Date(ms).toISOString();
const read=(db,sql,...params)=>db.prepare(sql).bind(...params).all().then(r=>r.results||[]);
const row=(db,sql,...params)=>db.prepare(sql).bind(...params).first();
const AUTHORIZED=`SELECT r.fcm_token,m.app_version
  FROM sb_radar_fcm_registry r
  JOIN ghost_equal_mobile_devices m ON m.device_id=r.device_id
  JOIN sb_licenses l ON l.device_id=m.device_id
  WHERE r.device_id=? AND m.blocked=0 AND l.status='ACTIVE' AND l.expires_utc>?
    AND length(r.fcm_token)>20
    AND (EXISTS(SELECT 1 FROM sb_owner_authorized_devices ow WHERE ow.device_id=m.device_id)
       OR EXISTS(SELECT 1 FROM sb_device_profiles p JOIN sb_admin a ON a.id=1 AND LOWER(a.username)=LOWER(p.username)
                 WHERE p.device_id=m.device_id AND p.is_owner=1))
  LIMIT 1`;
const CLAIM=`INSERT INTO orion_notification_claims_v1(device_id,ticket_id,claimed_at,status)
  SELECT ?,?,?,'CLAIMED'
  WHERE EXISTS (SELECT 1 FROM orion_notification_config_v1 WHERE id=1 AND enabled=1 AND activated_at<?)
    AND EXISTS (SELECT 1 FROM orion_notification_prefs_v1 WHERE device_id=? AND enabled=1 AND enabled_at<?)
  ON CONFLICT(device_id,ticket_id) DO NOTHING`;
export async function dispatchOrion(env,transport,clock=Date.now){
  const l=env.ORION_NOTIFY_PROD_DB,d=env.DB;
  if(env.ORION_FCM_ENV!=='production'||env.ORION_FCM_ENABLED!=='1'||!d||!l||typeof transport!=='function')return {state:'disabled'};
  try{
    const at=clock();
    if(quietHours(at))return {state:'quiet'};
    const cfg=await row(l,'SELECT enabled,activated_at FROM orion_notification_config_v1 WHERE id=1');
    const active=stamp(cfg?.activated_at), cutover=stamp(env.ORION_FCM_UNCAPPED_AFTER_UTC);
    if(cfg?.enabled!==1||!Number.isFinite(active)||active>at||!Number.isFinite(cutover)||cutover>at)return {state:'disabled'};
    const checkpoint=()=>row(d,'SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1');
    if(!allowedPause(await checkpoint(),env.ORION_FCM_ALLOW_DURING_COREA_ONLY))return {state:'paused'};
    const prefs=await read(l,'SELECT device_id,enabled_at FROM orion_notification_prefs_v1 WHERE enabled=1 ORDER BY updated_at DESC LIMIT 4');
    if(!prefs.length)return {state:'idle',accepted:0,not_confirmed:0};
    let accepted=0,not_confirmed=0,ready=0;
    for(const pref of prefs){
      if(!deviceId(pref.device_id)||!Number.isFinite(stamp(pref.enabled_at)))continue;
      const t=clock(), now=iso(t);
      if(quietHours(t)||!allowedPause(await checkpoint(),env.ORION_FCM_ALLOW_DURING_COREA_ONLY))break;
      const device=await row(d,AUTHORIZED,pref.device_id,now);
      if(!device?.fcm_token||!acceptsClient(device.app_version,env.ORION_FCM_MIN_VERSION))continue;
      // Bound the work per invocation, not the number of tickets a device may receive per hour/day.
      // Already-claimed rows never occupy the batch; older eligible new tickets get the first chance.
      const tickets=await read(l,`SELECT p.id,p.source,p.fixture,p.phase,p.registered_utc,p.kickoff_utc,x.status
        FROM orion_predictions_v1 p JOIN orion_projection_v1 x ON x.prediction_id=p.id
        WHERE p.registered_utc>? AND p.registered_utc<=? AND p.source='ORION_AI' AND x.status='PENDING'
          AND (p.phase='LIVE' OR (p.phase='PREMATCH' AND p.kickoff_utc>?))
          AND NOT EXISTS (SELECT 1 FROM orion_notification_claims_v1 c
            WHERE c.device_id=? AND c.ticket_id='ORION_'||p.id)
        ORDER BY p.registered_utc ASC,p.id ASC LIMIT 16`,iso(Math.max(t-AGE,active,cutover,stamp(pref.enabled_at))),now,now,pref.device_id);
      ready+=tickets.length;
      for(const ticket of tickets){
        const claimAt=clock();
        const payload=makePayload(ticket,claimAt);
        if(!payload||ticket.registered_utc<=pref.enabled_at)continue;
        const id=payload.data.ticket_id;
        const claim=await l.prepare(CLAIM).bind(pref.device_id,id,iso(claimAt),ticket.registered_utc,
          pref.device_id,ticket.registered_utc).run();
        if(Number(claim.meta?.changes)!==1)continue;
        // An unknown transport outcome never retries this claim: at-most-once across crashes.
        let outcome=orionOutcome('TRANSPORT_UNCLASSIFIED');
        try{
          const nowForSend=clock();
          const msg=makePayload(ticket,nowForSend);
          const [stillOptedIn,stillActive,stillClear]=await Promise.all([
            row(l,'SELECT enabled,enabled_at FROM orion_notification_prefs_v1 WHERE device_id=?',pref.device_id),
            row(l,'SELECT enabled,activated_at FROM orion_notification_config_v1 WHERE id=1'),checkpoint()]);
          if(stillOptedIn?.enabled!==1||ticket.registered_utc<=stillOptedIn.enabled_at
            ||stillActive?.enabled!==1||ticket.registered_utc<=stillActive.activated_at
            ||!allowedPause(stillClear,env.ORION_FCM_ALLOW_DURING_COREA_ONLY))outcome=orionOutcome('POLICY_CHANGED');
          else if(!msg)outcome=orionOutcome('STALE_OR_QUIET');
          else outcome=normalizeOrionTransport(await transport({...msg,token:device.fcm_token}));
        }catch{}
        const status=outcome.accepted?'ACCEPTED':'NOT_CONFIRMED',finalized=iso(clock());
        await l.prepare("UPDATE orion_notification_claims_v1 SET status=?,finalized_at=? WHERE device_id=? AND ticket_id=? AND status='CLAIMED'")
          .bind(status,finalized,pref.device_id,id).run();
        try{
          await l.prepare("INSERT INTO orion_notification_outcomes_v1(device_id,ticket_id,observed_at,code,http_status) VALUES(?,?,?,?,?) ON CONFLICT(device_id,ticket_id) DO NOTHING")
            .bind(pref.device_id,id,finalized,outcome.code,outcome.http_status).run();
        }catch{}
        if(status==='ACCEPTED')accepted++;else not_confirmed++;
      }
    }
    return {state:ready?'checked':'idle',accepted,not_confirmed};
  }catch{return {state:'unavailable'};}
}
