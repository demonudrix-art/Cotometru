/** ADAPTIVE SHADOW LAB v1 — offline probability evaluation only.
 * Inputs: one immutable pre-outcome observation per event_id, observed_at,
 * odds_1/odds_x/odds_2, optional external_x and external_observed_at,
 * optional result ("1"/"X"/"2") and verified settled_at.
 * Requires explicit asOf ISO timestamp. No external dependencies or I/O.
 * Rolling training uses ONLY settlements strictly before prediction time.
 * Reports compare model and no-vig market on identical evaluated events.
 * Historical replay is not a genuine prospective holdout. No notifications,
 * recommendations, automatic selections, wagers or deployment hooks.
 * Run selfTest() for synthetic checks. This file is not connected to DB1.
 */
export function evaluateShadow(rows, {asOf, trainDays=7, minTrain=30}={}) {
  const DAY=86400000, eps=1e-6;
  const stamp=(x,name)=>{
    if(typeof x!=="string"||!/(Z|[+-]\d\d:\d\d)$/.test(x)||!Number.isFinite(Date.parse(x)))throw Error("Invalid "+name+" (timezone required)");
    return Date.parse(x);
  };
  if(!Array.isArray(rows)||!Number.isInteger(trainDays)||trainDays<1||trainDays>30||!Number.isInteger(minTrain)||minTrain<1)throw Error("Invalid configuration");
  const end=stamp(asOf,"asOf"), ids=new Set();
  const clip=x=>Math.max(eps,Math.min(1-eps,x));
  const data=rows.map(r=>{
    if(typeof r.event_id!=="string"||!r.event_id||ids.has(r.event_id))throw Error("Missing/duplicate event_id");
    ids.add(r.event_id);
    const t=stamp(r.observed_at,"observed_at");
    if(t>end)throw Error("Observation after asOf");
    const o=[r.odds_1,r.odds_x,r.odds_2];
    if(o.some(v=>typeof v!=="number"||!Number.isFinite(v)||v<=1))throw Error("Invalid odds");
    const inv=o.map(v=>1/v), market=inv[1]/inv.reduce((a,b)=>a+b,0);
    let s=null,y=null;
    if(r.settled_at!=null){
      s=stamp(r.settled_at,"settled_at");
      if(s<=t||!["1","X","2"].includes(r.result))throw Error("Invalid settlement");
      y=r.result==="X"?1:0;
    }else if(r.result!=null)throw Error("Result without settlement timestamp");
    let ext=null;
    if(r.external_x!=null){
      const extAt=stamp(r.external_observed_at,"external_observed_at");
      if(extAt>t||typeof r.external_x!=="number"||!Number.isFinite(r.external_x)||r.external_x<0||r.external_x>1)throw Error("Invalid external prediction");
      ext=r.external_x;
    }
    return {t,s,y,market,ext};
  }).sort((a,b)=>a.t-b.t);
  const known=data.filter(r=>r.s!=null&&r.s<=end).sort((a,b)=>a.s-b.s);
  const models=["rolling_prior","market_residual","external_fixed_blend"];
  const windows=[1,3,7,14,30];
  const reports=windows.map(days=>({days,events:0,settled:0,pending:0,models:Object.fromEntries(models.map(m=>[m,{predictions:0,n:0,draws:0,forecast:0,marketForecast:0,brier:0,marketBrier:0,logLoss:0,marketLogLoss:0}]))}));
  let right=0,left=0,sumY=0,sumMarket=0;
  const ll=(p,y)=>-(y*Math.log(clip(p))+(1-y)*Math.log(1-clip(p)));
  for(const row of data){
    while(right<known.length&&known[right].s<row.t){sumY+=known[right].y;sumMarket+=known[right].market;right++;}
    while(left<right&&known[left].s<row.t-trainDays*DAY){sumY-=known[left].y;sumMarket-=known[left].market;left++;}
    const n=right-left;
    const predictions={
      rolling_prior:n>=minTrain?clip((sumY+10*row.market)/(n+10)):null,
      market_residual:n>=minTrain?clip(row.market+(sumY-sumMarket)/(n+30)):null,
      external_fixed_blend:row.ext==null?null:clip((row.ext+row.market)/2)
    };
    const settled=row.s!=null&&row.s<=end;
    for(const w of reports){
      if(row.t<=end-w.days*DAY)continue;
      w.events++;if(settled)w.settled++;else w.pending++;
      for(const m of models){
        const p=predictions[m], a=w.models[m];if(p==null)continue;
        a.predictions++;if(!settled)continue;
        a.n++;a.draws+=row.y;a.forecast+=p;a.marketForecast+=row.market;
        a.brier+=(p-row.y)**2;a.marketBrier+=(row.market-row.y)**2;
        a.logLoss+=ll(p,row.y);a.marketLogLoss+=ll(row.market,row.y);
      }
    }
  }
  for(const w of reports)for(const m of models){
    const a=w.models[m], n=a.n;
    w.models[m]={predictions:a.predictions,evaluated:n,pending:a.predictions-n,observed_rate:n?a.draws/n:null,mean_forecast:n?a.forecast/n:null,mean_market:n?a.marketForecast/n:null,brier:n?a.brier/n:null,market_brier:n?a.marketBrier/n:null,brier_delta:n?(a.brier-a.marketBrier)/n:null,log_loss:n?a.logLoss/n:null,market_log_loss:n?a.marketLogLoss/n:null};
  }
  return {version:"adaptive-shadow-v1",as_of:asOf,training_window_days:trainDays,min_train:minTrain,input_events:data.length,mode:"offline_historical_replay",windows:reports};
}

export function selfTest(){
 const row=(id,observed,settled,result,external=0.45)=>({event_id:id,observed_at:observed,settled_at:settled,result,odds_1:2.1,odds_x:3.2,odds_2:3.5,external_x:external,external_observed_at:observed});
 const a=row("A","2026-11-29T08:00:00Z","2026-11-29T10:00:00Z","X");
 const b=row("B","2026-11-29T09:00:00Z","2026-11-29T11:00:00Z","1");
 const c=row("C","2026-11-29T12:00:00Z","2026-11-29T14:00:00Z","X");
 const d=row("D","2026-11-30T12:00:00Z","2026-12-01T14:00:00Z","2");
 const r=evaluateShadow([d,c,a,b],{asOf:"2026-12-01T12:00:00Z",minTrain:1});
 const w=r.windows.find(w=>w.days===3);
 const assert=(ok,msg)=>{if(!ok)throw Error(msg)};
 assert(w.events===4&&w.settled===3&&w.pending===1,"settlement cutoff");
 assert(w.models.rolling_prior.predictions===2&&w.models.rolling_prior.evaluated===1,"no training on unsettled events");
 assert(w.models.external_fixed_blend.evaluated===3,"paired coverage");
 assert(w.models.rolling_prior.pending===1,"pending predictions");
 let duplicate=false;try{evaluateShadow([a,a],{asOf:"2026-12-01T12:00:00Z"})}catch{duplicate=true}
 assert(duplicate,"reject duplicate events");
 let future=false;try{evaluateShadow([{...a,external_observed_at:"2026-11-29T09:00:00Z"}],{asOf:"2026-12-01T12:00:00Z"})}catch{future=true}
 assert(future,"reject future external prediction");
 return {passed:6,synthetic:true};
}
