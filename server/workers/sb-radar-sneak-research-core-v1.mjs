// Sneak Peek retrospective research core. No live signals or bets.
// Input: verified observations with sbId, kickoffMs, source, ms, odds, optional top3.
// Feed adapter must prove identity, market FT_1X2, timing and freshness before calling.
export function normalized(odds) {
  if(!Array.isArray(odds)||odds.length!==3||!odds.every(x=>Number.isFinite(x)&&x>1&&x<=1000))return null;
  const inv=odds.map(x=>1/x), sum=inv.reduce((a,b)=>a+b,0);
  return {p:inv.map(x=>x/sum),margin:sum-1};
}

export function auditSeries(rows,options={}) {
  const cutoff=options.cutoffMs??Date.now(), horizon=options.horizonMs??300000, minMove=options.minMove??0.02;
  const by=new Map();
  for(const r of rows){
    if(!r.identityVerified||!Number.isFinite(r.ms)||!Number.isFinite(r.kickoffMs)||r.ms>=r.kickoffMs||r.ms>cutoff||!normalized(r.odds)||!["SUPERBET","NESINE","ELITBET"].includes(r.source))continue;
    const k=JSON.stringify([r.sbId,r.kickoffMs]);if(!by.has(k))by.set(k,new Map());
    const m=by.get(k);if(!m.has(r.source))m.set(r.source,[]);m.get(r.source).push(r);
  }
  const totals=new Map();
  for(const [fixture,sources] of by){
    for(const points of sources.values())points.sort((a,b)=>a.ms-b.ms);
    for(const [src,points] of sources){
      for(const [dst,follow] of sources){
        if(src===dst||follow.length<2)continue;
        for(let i=1;i<points.length;i++){
          const a=points[i-1],b=points[i];if(a.ms>=b.ms)continue;
          if(b.ms+horizon>Math.min(cutoff,b.kickoffMs))continue;
          let pre=-1;for(let j=0;j<follow.length&&follow[j].ms<=b.ms;j++)pre=j;
          if(pre<0||b.ms-follow[pre].ms>horizon)continue;
          const after=follow.filter(r=>r.ms>b.ms&&r.ms<=b.ms+horizon);
          if(!after.length)continue;
          const pa=normalized(a.odds).p,pb=normalized(b.odds).p,ref=normalized(follow[pre].odds).p;
          for(let s=0;s<3;s++){
            const delta=pb[s]-pa[s];if(Math.abs(delta)<minMove)continue;
            const key=JSON.stringify([src,dst,["1","X","2"][s],b.top3===true?"TOP3":b.top3===false?"OUTSIDE":"UNKNOWN"]);
            if(!totals.has(key))totals.set(key,{source:src,target:dst,selection:["1","X","2"][s],cohort:b.top3===true?"TOP3":b.top3===false?"OUTSIDE":"UNKNOWN",n:0,same:0,opposite:0,other:0,fixtures:new Set()});
            const t=totals.get(key);t.n++;t.fixtures.add(fixture);
            const change=normalized(after[after.length-1].odds).p[s]-ref[s];
            if(Math.abs(change)<minMove)t.other++;else if(Math.sign(change)===Math.sign(delta))t.same++;else t.opposite++;
          }
        }
      }
    }
  }
  return {fixtures:by.size,windowMs:horizon,minMove,groups:[...totals.values()].map(({fixtures,...x})=>({...x,distinctFixtures:fixtures.size})),limitations:["Observed receipt timestamps, not proven operator update times.","Only complete observed windows; missing observations are not scored as no response.","Repeated moves in one match are dependent; descriptive counts only.","Top3 unknown remains a separate cohort."]};
}
