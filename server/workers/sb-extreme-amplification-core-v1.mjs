// Shared pure classifier; use only with verified same-provider FT 1X2 history.
// This module does not send notifications or place bets.
export function classifyAmplification({opening,current,history=[],baselineMs,captureMs,kickoffMs,activatedMs=0,nowMs=captureMs}) {
 const valid=a=>Array.isArray(a)&&a.length===3&&a.every(x=>typeof x==="number"&&Number.isFinite(x)&&x>1&&x<=1000);
 if(!valid(opening)||!valid(current)||![baselineMs,captureMs,kickoffMs,activatedMs,nowMs].every(Number.isFinite)||baselineMs>captureMs||captureMs>=kickoffMs||captureMs>nowMs||opening[0]===opening[2])return null;
 const i=opening[0]<opening[2]?0:2,j=2-i;
 if(current[i]>=current[j])return null;
 if(history.some(a=>!valid(a)||a[i]>a[j]))return null;
 const drop=100*(1-current[i]/opening[i]),rise=100*(current[j]/opening[j]-1);
 if(drop<=0||rise<=0)return null;
 const leadMs=kickoffMs-captureMs,extreme=drop>=50-1e-9&&rise>=100-1e-9;
 return {kind:"AMPLIFICATION",side:i===0?"HOME":"AWAY",drop_pct:drop,rise_pct:rise,progress:Math.min(drop*2,rise),extreme,lead_ms:leadMs,alert_eligible:extreme&&leadMs<36000000&&captureMs>=activatedMs&&nowMs<kickoffMs,observed_history_only:true};
}
