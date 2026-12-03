// Patch a downloaded Worker staging bundle, never production automatically.
const prefix = "UPDATE sb_cutremur_recap_delivery_v1 SET status='ACCEPTED',sent_utc=?,last_error=NULL WHERE event_id=? AND device_id=?";
const receiptWrite = 'await env.DB.prepare("'+prefix+'").bind(ts,row.event_id,d.device_id).run();sent++;';
const fixed = 'await env.DB.prepare("'+prefix+'").bind(new Date().toISOString(),row.event_id,d.device_id).run();sent++;';
export function recordActualCutremurAcceptance(source) {
 if(typeof source!=='string'||source.split(receiptWrite).length!==2)throw new Error('Expected exactly one original Cutremur receipt write');
 const at=source.indexOf(receiptWrite), from=source.lastIndexOf('async function sbCutremurRecapTick(',at);
 const previous=source.slice(Math.max(from,at-650),at);
 if(from<0||!previous.includes("if(!res.ok)throw Error('FCM HTTP '+res.status);"))throw new Error('FCM 2xx guard not found before receipt write');
 return source.replace(receiptWrite,fixed);
}
