// Sanitized ORION FCM diagnostics: no provider messages, OAuth contents, tokens, or request payloads.
const ORION_CODES=new Set([
 'ACCEPTED','POLICY_CHANGED','STALE_OR_QUIET','TRANSPORT_UNCLASSIFIED','FCM_LOCAL_GUARD',
 'FCM_TIMEOUT','FCM_NETWORK','FCM_HTTP','FCM_UNREGISTERED','FCM_SENDER_ID_MISMATCH',
 'FCM_INVALID_ARGUMENT','FCM_THIRD_PARTY_AUTH_ERROR','FCM_UNAVAILABLE','FCM_QUOTA_EXCEEDED','FCM_INTERNAL',
 'FCM_PAYLOAD_REJECTED','FCM_TOKEN_REJECTED','OAUTH_CONFIG','OAUTH_HTTP','OAUTH_FAILED'
]);
const FCM_CODES=new Set(['UNREGISTERED','SENDER_ID_MISMATCH','INVALID_ARGUMENT','THIRD_PARTY_AUTH_ERROR','UNAVAILABLE','QUOTA_EXCEEDED','INTERNAL']);
function httpCode(value){return Number.isInteger(value)&&value>=100&&value<=599?value:null;}
export function orionOutcome(code,http_status=null){
 const safe=ORION_CODES.has(code)?code:'TRANSPORT_UNCLASSIFIED';
 return {accepted:safe==='ACCEPTED',code:safe,http_status:httpCode(http_status)};
}
export function normalizeOrionTransport(value){
 if(value===true)return orionOutcome('ACCEPTED');
 if(!value||typeof value!=='object')return orionOutcome('TRANSPORT_UNCLASSIFIED');
 if(value.accepted===true&&value.code!=='ACCEPTED')return orionOutcome('TRANSPORT_UNCLASSIFIED');
 if(value.accepted!==true&&value.code==='ACCEPTED')return orionOutcome('TRANSPORT_UNCLASSIFIED');
 return orionOutcome(value.code,value.http_status);
}
export function classifyOrionFetchError(err){
 return orionOutcome(['TimeoutError','AbortError'].includes(err?.name)?'FCM_TIMEOUT':'FCM_NETWORK');
}
export function classifyOrionOauthError(err){
 const m=/^oauth_http_(\d{3})$/.exec(err?.message||'');
 return m?orionOutcome('OAUTH_HTTP',Number(m[1])):orionOutcome('OAUTH_FAILED');
}
async function boundedJSON(response){
 const reader=response.body?.getReader();
 if(!reader)return null;
 try{
  const out=new Uint8Array(8192);let bytes=0;
  while(true){
   const {value,done}=await reader.read();if(done)break;
   if(bytes+value.byteLength>8192){await reader.cancel();return null;}
   out.set(value,bytes);bytes+=value.byteLength;
  }
  return JSON.parse(new TextDecoder().decode(out.subarray(0,bytes)));
 }catch{return null;}
}
export async function classifyOrionFcmResponse(response){
 const code=httpCode(response?.status);
 if(response?.ok===true)return orionOutcome('ACCEPTED',code);
 if(!response)return orionOutcome('FCM_NETWORK');
 const body=(await boundedJSON(response))?.error;
 const recognized=Array.isArray(body?.details)?body.details.find(d=>d?.['@type']==='type.googleapis.com/google.firebase.fcm.v1.FcmError'&&FCM_CODES.has(d.errorCode))?.errorCode:null;
 if(recognized)return orionOutcome('FCM_'+recognized,code);
 const invalid=Array.isArray(body?.details)?body.details.find(d=>d?.['@type']==='type.googleapis.com/google.rpc.BadRequest'):null;
 const fields=Array.isArray(invalid?.fieldViolations)?invalid.fieldViolations.slice(0,16).map(o=>String(o?.field||'')):[];
 const group=fields.some(f=>/^message\.(?:android|data)(?:\.|\[|$)/.test(f))?'FCM_PAYLOAD_REJECTED':fields.includes('message.token')?'FCM_TOKEN_REJECTED':'FCM_HTTP';
 return orionOutcome(group,code);
}
