// Isolated ORION mobile preference route. The host supplies its real mobile owner verifier.
const PATH = '/api/orion/notification-preference';
const headers = {'Cache-Control':'private, no-store',Vary:'Authorization','X-Content-Type-Options':'nosniff'};
const reply = (value,status=200,extra={})=>Response.json(value,{status,headers:{...headers,...extra}});
const summarize = row=>({source:'ORION_AI',enabled:Number(row?.enabled)===1,enabled_at:row?.enabled_at||null,quiet_hours:'22:00–05:00 Europe/Bucharest'});
async function readFlag(request){
  if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('Content-Type')||''))return null;
  const reader=request.body?.getReader();
  if(!reader)return null;
  const bytes=new Uint8Array(64);let used=0;
  try{
    while(true){
      const {value,done}=await reader.read();if(done)break;
      if(used+value.byteLength>bytes.byteLength){await reader.cancel();return null;}
      bytes.set(value,used);used+=value.byteLength;
    }
    const body=JSON.parse(new TextDecoder().decode(bytes.subarray(0,used)));
    if(!body||Array.isArray(body)||typeof body!=='object'||Object.keys(body).length!==1||typeof body.enabled!=='boolean')return null;
    return body.enabled;
  }catch{return null;}
}
export function makeOrionPreferenceHandler({mobileWho,hasPrivateAnalytics}){
  if(typeof mobileWho!=='function'||typeof hasPrivateAnalytics!=='function')throw new Error('ORION owner gate required');
  return async (request,env)=>{
    if(new URL(request.url).pathname!==PATH)return null;
    if(!['GET','POST'].includes(request.method))return reply({error:'Metodă neacceptată'},405,{Allow:'GET, POST'});
    if(!/^Bearer [A-Za-z0-9_-]{40,128}$/i.test(request.headers.get('Authorization')||''))return reply({error:'Dispozitiv neautorizat'},401);
    if(!env.ORION_DB)return reply({error:'Preferință indisponibilă'},503);
    try{
      const who=await mobileWho(request,env);
      if(!/^[A-Za-z0-9-]{30,80}$/.test(who?.device_id||''))return reply({error:'Dispozitiv neautorizat'},401);
      if(await hasPrivateAnalytics(env,who.device_id)!==true)return reply({error:'Acces rezervat proprietarului'},403);
      if(request.method==='POST'){
        const enabled=await readFlag(request);
        if(enabled===null)return reply({error:'Preferință invalidă'},400);
        const now=new Date().toISOString();
        await env.ORION_DB.prepare(`INSERT INTO orion_notification_prefs_v1(device_id,enabled,enabled_at,updated_at)
          VALUES(?,?,?,?) ON CONFLICT(device_id) DO UPDATE SET enabled=excluded.enabled,
          enabled_at=CASE WHEN excluded.enabled=0 THEN NULL WHEN orion_notification_prefs_v1.enabled=1
            THEN orion_notification_prefs_v1.enabled_at ELSE excluded.enabled_at END,updated_at=excluded.updated_at`)
         .bind(who.device_id,enabled?1:0,enabled?now:null,now).run();
      }
      const row=await env.ORION_DB.prepare('SELECT enabled,enabled_at FROM orion_notification_prefs_v1 WHERE device_id=?').bind(who.device_id).first();
      return reply(summarize(row));
    }catch{return reply({error:'Preferință indisponibilă'},503);}
  };
}
