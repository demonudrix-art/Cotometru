// Pure planning for the GDELT provider only. Do not retry within the same tick.
const MINUTE=60000, MAX=6*60*MINUTE;
export function retryAfterMs(value, now=Date.now()) {
  if(typeof value!=='string'||!value.trim())return null;
  const s=value.trim();
  if(/^\d+$/.test(s)){
    const seconds=Number(s);
    return Number.isFinite(seconds)?Math.min(seconds*1000,7*24*60*MINUTE):null;
  }
  const stamp=Date.parse(s);
  return Number.isFinite(stamp)?Math.min(Math.max(0,stamp-now),7*24*60*MINUTE):null;
}
export function providerDecision(prior, now=Date.now()) {
  const end=Number(prior?.next_at);
  return Number.isFinite(end)&&end>now?{attempt:false,next_at:end}:{attempt:true};
}
export function recordProvider(prior, result, now=Date.now()) {
  if(result?.ok)return {state:'ok',failures:0,next_at:null};
  const failures=Math.min(8,Math.max(0,Number(prior?.failures)||0)+1);
  const base=(result?.status===429?30:15)*MINUTE;
  const next=now+Math.max(Math.min(MAX,base*2**(failures-1)),retryAfterMs(result?.retry_after,now)??0);
  return {state:result?.status===429?'rate_limited':'unavailable',failures,next_at:next};
}
