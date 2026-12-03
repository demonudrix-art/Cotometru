// Confirmed-cause follow-ups are separate from discovery, original alerts and Twilio.
const TZ=new Intl.DateTimeFormat('en-GB',{timeZone:'Europe/Bucharest',hour:'2-digit',minute:'2-digit',second:'2-digit',hourCycle:'h23'});
const M=60000, iso=t=>new Date(t).toISOString();
const primaryHosts=new Set(['superbet.ro','www.superbet.ro','superbet.com','www.superbet.com']);
const validId=n=>Number.isSafeInteger(n)&&n>0;
const one=(db,s,...p)=>db.prepare(s).bind(...p).first(),all=(db,s,...p)=>db.prepare(s).bind(...p).all().then(r=>r.results||[]);
export function quietAt(at){
 const h=Number(TZ.formatToParts(new Date(at)).find(x=>x.type==='hour')?.value);
 return !Number.isInteger(h)||h>=22||h<5;
}
export function causeNotice(row,at){
 try{
  const verified=Date.parse(row?.verified_utc),published=Date.parse(row?.published_utc),detected=Date.parse(row?.detected_utc),kickoff=Date.parse(row?.kickoff_utc);
  const source=new URL(row?.source_url);
  const body=typeof row?.summary_ro==='string'?row.summary_ro.replace(/\s+/gu,' ').trim():'';
  const event=Number(row?.event_id);
  if(!validId(event)||row.proof_kind!=='OPERATOR_EXPLICIT'||row.revoked_utc
    ||source.protocol!=='https:'||source.username||source.password||!primaryHosts.has(source.hostname)
    ||![verified,published,detected,kickoff].every(Number.isFinite)||published<detected||verified<published||at<verified||kickoff<=at
    ||at-verified>=15*M||quietAt(at)||body.length<20||body.length>420)return null;
  const wall=Object.fromEntries(TZ.formatToParts(new Date(at)).map(x=>[x.type,x.value]));
  const untilQuiet=(22*3600-Number(wall.hour)*3600-Number(wall.minute)*60-Number(wall.second))*1000-(at%1000);
  const ttl=Math.floor(Math.min(verified+15*M-at,kickoff-at,untilQuiet)/1000);
  if(ttl<1)return null;
  return {android:{priority:'NORMAL',ttl:ttl+'s',collapse_key:'ct-cause-'+event,notification:{channel_id:'sb_radar_vibration_night_v2315',tag:'ct-cause-'+event}},
    notification:{title:'Motiv confirmat',body},
    data:{stage:'CUTREMUR_CAUSE_CONFIRMED',tab:'cutremur',event_id:String(event),cause_confirmed:'true',proof_kind:'OPERATOR_EXPLICIT',verified_utc:iso(verified),signal_label:'Motiv confirmat',body}};
 }catch{return null;}
}
const recent=`SELECT p.*,a.detected_utc AS alert_detected FROM sb_cutremur_cause_proof_v1 p
 JOIN sb_cutremur_extreme_v2 a ON a.event_id=p.event_id
 WHERE p.revoked_utc IS NULL AND p.verified_utc>=? AND p.kickoff_utc>?
   AND julianday(a.kickoff_utc)=julianday(p.kickoff_utc)
   AND julianday(a.detected_utc)=julianday(p.detected_utc)
   AND NOT EXISTS(SELECT 1 FROM match_results m WHERE m.event_id=a.event_id AND m.event_status='FINISHED')
 ORDER BY p.verified_utc DESC LIMIT 4`;
const devices=`SELECT r.device_id,r.fcm_token FROM sb_cutremur_recap_delivery_v1 a
 JOIN sb_radar_fcm_registry r ON r.device_id=a.device_id
 JOIN ghost_equal_mobile_devices m ON m.device_id=r.device_id
 JOIN sb_owner_authorized_devices ow ON ow.device_id=m.device_id
 JOIN sb_licenses l ON l.device_id=m.device_id
 WHERE a.event_id=? AND a.status='ACCEPTED' AND m.blocked=0 AND l.status='ACTIVE' AND l.expires_utc>? AND length(r.fcm_token)>20
 AND NOT EXISTS(SELECT 1 FROM sb_cutremur_cause_delivery_v1 d WHERE d.event_id=a.event_id AND d.device_id=a.device_id)
 LIMIT 4`;
export async function confirmedCauseTick(env,{parseServiceAccount,getAccessToken,send=fetch,clock=Date.now}){
 const at=clock();if(quietAt(at))return {status:'quiet'};
 const db=env.DB;
 const rows=await all(db,recent,iso(at-15*M),iso(at));
 if(!rows.length)return {status:'idle',accepted:0,not_confirmed:0};
 const cfg=await one(db,"SELECT enabled,notifications_enabled,activated_utc,mode FROM sb_cutremur_config_v1 WHERE id=1");
 if(cfg?.enabled!==1||cfg.notifications_enabled!==1||cfg.mode!=='EXTREME_RESEARCH_V2'||!Number.isFinite(Date.parse(cfg.activated_utc)))return {status:'disabled'};
 const pause=()=>one(db,'SELECT paused,reason FROM sb_radar_notification_pause_v1 WHERE id=1');
 const allowed=p=>p&&(p.paused===0||(p.paused===1&&p.reason==='FCM_COREA_ONLY'));
 if(!allowed(await pause()))return {status:'paused'};
 let accepted=0,not_confirmed=0,attempted=0,service,bearer;
 for(const row of rows){
  if(Date.parse(row.alert_detected??row.detected_utc)<Date.parse(cfg.activated_utc)||!causeNotice(row,clock()))continue;
  const recipients=await all(db,devices,row.event_id,iso(clock()));
  for(const d of recipients){
   if(attempted>=4)break;
   if(!d.fcm_token||!causeNotice(row,clock()))continue;
   if(!service){service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);if(!/^[A-Za-z0-9-]+$/.test(service?.project_id||''))return {status:'firebase_unavailable'};}
   if(!bearer){try{bearer=await getAccessToken(service);}catch{return {status:'firebase_unavailable'};}if(!bearer)return {status:'firebase_unavailable'};}
   const checked=await one(db,'SELECT * FROM sb_cutremur_cause_proof_v1 WHERE event_id=?',row.event_id);
   if(!allowed(await pause())||checked?.verified_utc!==row.verified_utc)continue;
   const msg=causeNotice(checked,clock());if(!msg)continue;
   const x=await db.prepare("INSERT INTO sb_cutremur_cause_delivery_v1(event_id,device_id,claimed_utc,status) SELECT ?,?,?,'CLAIMED' WHERE EXISTS(SELECT 1 FROM sb_cutremur_cause_proof_v1 p WHERE event_id=? AND verified_utc=? AND revoked_utc IS NULL) ON CONFLICT(event_id,device_id) DO NOTHING").bind(row.event_id,d.device_id,iso(clock()),row.event_id,row.verified_utc).run();
   if(Number(x.meta?.changes)!==1)continue;
   attempted++;
   let status='NOT_CONFIRMED';
   try{
    const out=await send('https://fcm.googleapis.com/v1/projects/'+service.project_id+'/messages:send',{method:'POST',headers:{authorization:'Bearer '+bearer,'content-type':'application/json'},body:JSON.stringify({message:{...msg,token:d.fcm_token}}),signal:AbortSignal.timeout(6000),redirect:'error'});
    if(out.ok)status='ACCEPTED';
   }catch{}
   await db.prepare("UPDATE sb_cutremur_cause_delivery_v1 SET status=?,completed_utc=? WHERE event_id=? AND device_id=? AND status='CLAIMED'").bind(status,iso(clock()),row.event_id,d.device_id).run();
   if(status==='ACCEPTED')accepted++;else not_confirmed++;
  }
 }
 return {status:attempted?'checked':'idle',accepted,not_confirmed};
}