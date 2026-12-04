// Uses the existing FCM worker's OAuth helpers; no credentials outside that Worker.
import {orionOutcome,classifyOrionFcmResponse,classifyOrionFetchError,classifyOrionOauthError} from './orion-fcm-diagnostics.mjs';
export function makeOrionFcmTransport(env,{parseServiceAccount,getAccessToken,send=(...args)=>fetch(...args)}){
 let bearer,project;
 return async msg=>{
   if(msg?.data?.stage!=='ORION_NEW_SIM_TICKET'||msg?.data?.source!=='ORION_AI'
      ||msg?.data?.simulation_only!=='true'||msg?.data?.paper_only!=='true'
      ||msg?.android?.priority!=='NORMAL'||msg.notification||!msg.token)return orionOutcome('FCM_LOCAL_GUARD');
   if(!bearer){
     let service;
     try{service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);}
     catch{return orionOutcome('OAUTH_CONFIG');}
     project=service?.project_id;
     if(!/^[a-zA-Z0-9-]+$/.test(project||''))return orionOutcome('OAUTH_CONFIG');
     try{bearer=await getAccessToken(service);}
     catch(err){return classifyOrionOauthError(err);}
     if(!bearer)return orionOutcome('OAUTH_FAILED');
   }
   try{
     const response=await send('https://fcm.googleapis.com/v1/projects/'+project+'/messages:send',{
       method:'POST',headers:{authorization:'Bearer '+bearer,'content-type':'application/json'},
       body:JSON.stringify({message:msg}),redirect:'manual',signal:AbortSignal.timeout(6000),
     });
     return await classifyOrionFcmResponse(response);
   }catch(err){return classifyOrionFetchError(err);}
 };
}
