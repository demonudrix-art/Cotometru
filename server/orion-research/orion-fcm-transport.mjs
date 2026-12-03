// Bind the existing FCM worker's OAuth helpers here; no credentials outside that Worker.
// Successful HTTP response means ACCEPTED by FCM, not delivered to Android.
export function makeOrionFcmTransport(env,{parseServiceAccount,getAccessToken,send=fetch}){
 let bearer,project;
 return async msg=>{
   if(msg?.data?.stage!=='ORION_NEW_SIM_TICKET'||msg?.data?.source!=='ORION_AI'
      ||msg?.data?.simulation_only!=='true'||msg?.data?.paper_only!=='true'
      ||msg?.android?.priority!=='NORMAL'||msg.notification||!msg.token)return false;
   if(!bearer){
     const service=parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT_JSON);
     project=service?.project_id;
     if(!/^[a-zA-Z0-9-]+$/.test(project||''))return false;
     bearer=await getAccessToken(service);
     if(!bearer)return false;
   }
   const response=await send('https://fcm.googleapis.com/v1/projects/'+project+'/messages:send',{
     method:'POST',headers:{authorization:'Bearer '+bearer,'content-type':'application/json'},
     body:JSON.stringify({message:msg}),redirect:'error',signal:AbortSignal.timeout(6000),
   });
   return response.ok;
 };
}
