const window=['2026-11-26T00:00:00.000Z','2026-12-03T00:00:00.000Z'];
const mm=60000, norm=v=>{const t=v.reduce((s,n)=>s+n,0);return v.map(n=>n/t)};
const calc=(r,k,cut,max)=>{
 const cap=Date.parse(r[k+'_at']),ko=Date.parse(r.kickoff_utc),age=ko-cut*mm-cap;
 if(!Number.isFinite(cap)||!Number.isFinite(ko)||!Number.isFinite(age)||age<0||age>max*mm||Date.parse(r[k+'_ko'])!==ko)return null;
 const odds=[r[k+'1'],r[k+'x'],r[k+'2']];if(!odds.every(v=>Number.isFinite(v)&&v>1&&v<=300))return null;
 const inv=odds.map(v=>1/v),sum=inv.reduce((s,n)=>s+n,0);return sum>=.98&&sum<=1.30?norm(inv):null;
};
const score=(p,i)=>({brier:p.reduce((s,n,j)=>s+(n-(i===j?1:0))**2,0),logloss:-Math.log(p[i])});
const aggregate=(l)=>l.length?Object.fromEntries(['brier','logloss'].map(k=>[k,l.reduce((s,v)=>s+v[k],0)/l.length])):null;
const runPilot=rows=>{
 const tracked={market:[],continuation:[],reversal:[],close_market:[],close_quote:[]};
 const coverage={total:rows.length,older:0,entry:0,within_2_to_12min:0,missing_pair:0,status_changed_or_missing:0,paired:0,paired_with_close:0};
 for(const r of rows){
  const a=calc(r,'a',60,15),b=calc(r,'b',30,15),c=calc(r,'c',2,10),y=['1','X','2'].indexOf(r.winner);
  if(a)coverage.older++;if(b)coverage.entry++;if(c)coverage.within_2_to_12min++;
  if(!a||!b){coverage.missing_pair++;continue;}
  if(typeof r.a_st!=='string'||!r.a_st.trim()||r.a_st!==r.b_st){coverage.status_changed_or_missing++;continue;}
  coverage.paired++;
  tracked.market.push(score(b,y));tracked.continuation.push(score(norm(b.map((n,j)=>n*Math.sqrt(n/a[j]))),y));tracked.reversal.push(score(norm(b.map((n,j)=>n/Math.sqrt(n/a[j]))),y));
  if(!c||r.c_st!==r.b_st)continue;
  coverage.paired_with_close++;tracked.close_market.push(score(b,y));tracked.close_quote.push(score(c,y));
 }
 return {window,coverage,scores:Object.fromEntries(Object.entries(tracked).map(([k,v])=>[k,aggregate(v)]))};
};
export {window,runPilot};
