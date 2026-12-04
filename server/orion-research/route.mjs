const PATH = '/api/orion/research';
const PAGE = 50;
const MINUTE=60000;
const stageLabels={
  OK:['DATE VERIFICATE','Runnerul a avut date utilizabile pentru evaluare.'],
  FEED_PARTIAL:['DATE PARȚIALE','Sunt evaluate numai meciurile cu capturi complete și proaspete.'],
  FEED_STALE:['PAUZĂ DATE','Nu au fost emise simulări live din această rulare. Starea fluxului nu a trecut verificarea.'],
  DAILY_CAP:['LIMITĂ ATINSĂ','Bugetul zilnic de simulări a fost atins.'],
  ERROR:['VERIFICARE EȘUATĂ','Rularea nu a putut fi confirmată.']
};
const natural=n=>Number.isSafeInteger(n)&&n>=0?n:null;
export function observatorySections(pulse, now=Date.now(), benchmark=null) {
  const stamp=Date.parse(pulse?.checked_utc);
  const recent=Number.isFinite(stamp)&&stamp>=now-MINUTE*16&&stamp<=now+MINUTE;
  const [status,detail]=recent&&Object.hasOwn(stageLabels,pulse.status)
    ? stageLabels[pulse.status] : ['NECONFIRMAT','Nu există o rulare recentă confirmată.'];
  const date=Number.isFinite(stamp)?new Date(stamp).toISOString():undefined;
  const rows=[{label:'Ultima rulare automată',status,date,detail}];
  let info;
  try {info=JSON.parse(pulse?.summary_json??'null');} catch {info=null;}
  const activity=['OK','FEED_PARTIAL'].includes(pulse?.status)&&recent;
  const samples=natural(info?.recent), candidates=natural(info?.candidates), writes=natural(info?.registered);
  if(activity&&samples!==null&&candidates!==null&&writes!==null) {
    rows.push({label:'Decizia LIVE',status:writes?'SIMULĂRI NOI':candidates?'FĂRĂ ÎNREGISTRĂRI NOI':'ABȚINERE',
      detail:samples+' capturi consultate · '+candidates+' candidați · '+writes+' simulări noi. Doar ultima rulare.'});
  }
  const marketProgress=[];
  const from=Date.parse(benchmark?.starts_utc), stop=Date.parse(benchmark?.capture_ends_utc);
  const observed=natural(benchmark?.observed), eligible=natural(benchmark?.eligible), final=natural(benchmark?.final);
  if(Number.isFinite(from)&&Number.isFinite(stop)&&now>=from&&observed!==null&&eligible!==null&&final!==null&&observed>=eligible&&eligible>=final){
    marketProgress.push({label:'Test pe meciuri viitoare',status:now<stop?'ÎN RULARE':'COLECTARE ÎNCHEIATĂ',
      detail:observed+' meciuri verificate · '+eligible+' prognoze înregistrate înainte de start · '+final+' cu rezultat confirmat. Fără bilete sau alerte din acest test.'});
    if(final>=500&&now>=from+30*1440*MINUTE&&['market','continuation','reversal'].every(k=>Number.isFinite(benchmark[k]))){
      const fmt=k=>new Intl.NumberFormat('ro-RO',{minimumFractionDigits:4,maximumFractionDigits:4}).format(benchmark[k]/final);
      marketProgress.push({label:'Rezultate prospective brute',status:'DE AUDITAT',detail:'Brier: piață '+fmt('market')+' · continuare '+fmt('continuation')+' · revenire '+fmt('reversal')+'. Scor mai mic e mai bun. Nu este ROI.'});
    }
  }
  return [
    {id:'data-pulse',title:'Pulsul datelor',rows},
    {id:'market-benchmark-v1',title:'Reperul pieței',rows:[...marketProgress,...[{"label":"Acoperirea arhivei","status":"PILOT ISTORIC","detail":"57 din 256 de meciuri au avut ambele capturi în ferestrele cerute. Restul nu au fost completate cu date ulterioare."},{"label":"Piață versus mișcarea cotelor","status":"PILOT ISTORIC","detail":"Brier (mai mic e mai bine): piață 0,5440 · continuare 0,5471 · revenire 0,5416. Aceleași 57 de meciuri. Nu e dovadă de profit."},{"label":"Regula de promovare","status":"ÎN CERCETARE","detail":"Comparație prospectivă pe date înregistrate înainte de meci, fără schimbarea regulilor pe lotul de test. Niciun bilet nou din acest pilot."}]]},
    {id:'lab',title:'Laborator ORION',rows:[
      {label:'Mișcarea cotelor LIVE',status:'EXPERIMENT',detail:'Compară capturi din aceeași repriză și la același scor. Cotele incomplete sau vechi nu pot genera o simulare.'},
      {label:'Mișcarea cotelor înainte de start',status:'EXPERIMENT',detail:'Compară două capturi dinaintea meciului. Se verifică o dată pe oră, fără obligația de a produce o selecție.'}
    ]},
    {id:'measurement',title:'Cum măsurăm',rows:[
      {label:'ROI din registru',status:'SIMULARE',detail:'Profitul virtual net împărțit la unitățile din WIN și LOSS. PENDING și VOID nu intră în calcul; fără decontări, ROI rămâne neafișat.'},
      {label:'Rezultate prospective',status:'SIMULARE',detail:'Selecțiile rămân în istoric, inclusiv pierderile. Un eșantion mic nu dovedește profitabilitate.'}
    ]}
  ];
}

const HEADERS = {
  'Cache-Control': 'private, no-store',
  'Vary': 'Authorization',
  'X-Content-Type-Options': 'nosniff'
};
const response = (body, status = 200, extra = {}) => Response.json(body, {
  status, headers: { ...HEADERS, ...extra }
});
const ROWS = `SELECT p.id,p.event_id,p.fixture,p.model_version,p.phase,p.choice,p.odds_bp,p.kickoff_utc,p.registered_utc,p.cutoff_utc,p.rationale,p.evidence_json,x.status,x.settled_utc
  FROM orion_projection_v1 x JOIN orion_predictions_v1 p ON p.id=x.prediction_id`;
const row = x => ({
  label: x.fixture, status: x.status, date: x.settled_utc || x.kickoff_utc,
  detail: `Simulare${x.phase==='LIVE'?' LIVE':''} ${x.choice} · cotă arhivată ${new Intl.NumberFormat('ro-RO', {minimumFractionDigits: 2, maximumFractionDigits: 4}).format(x.odds_bp / 10000)} · 1 u virtuală · ${x.model_version}`,
  phase: x.phase, selection: x.choice, archived_odds: x.odds_bp / 10000, virtual_units: 1,
  registered_at: x.registered_utc, event_id:x.event_id, kickoff_utc:x.kickoff_utc,
  rationale:explainTicket(x)
});
const DECIMAL = new Intl.NumberFormat('ro-RO',{minimumFractionDigits:2,maximumFractionDigits:2});
const PERCENT = new Intl.NumberFormat('ro-RO',{style:'percent',maximumFractionDigits:1});
const isScore = n => Number.isInteger(n) && n>=0 && n<=50;
const time = Date.parse;
const choices = ['1','X','2'];
export function explainTicket(x) {
 const fallback=typeof x.rationale==='string'?x.rationale.slice(0,320):null;
 const i=choices.indexOf(x.choice);
 if(i<0||!/^((live|prematch)-persistence)-v0[.]1[.]0$/.test(x.model_version??''))return fallback;
 let e;try{e=JSON.parse(x.evidence_json);}catch{return fallback;}
 if(e?.captures?.length!==2)return fallback;
 const [a,b]=e.captures, aAt=time(a?.captured_utc), bAt=time(b?.captured_utc), cutoff=time(x.cutoff_utc), registered=time(x.registered_utc);
 const key=['p1','px','p2'][i], before=a?.[key], after=b?.[key];
 if(!(Number.isFinite(before)&&before>1&&Number.isFinite(after)&&after>1
     &&Math.round(after*10000)===x.odds_bp&&aAt<bAt&&bAt<=cutoff&&cutoff<=registered))return fallback;
 if([a,b].some(r=>r?.event_id!==undefined&&r.event_id!==x.event_id))return fallback;
 const baseline=e?.baseline_1X2?.[i], model=e?.model_1X2?.[i];
 const movement='Cota '+x.choice+' a trecut de la '+DECIMAL.format(before)+' la '+DECIMAL.format(after)+' în două capturi arhivate';
 const probabilities=Number.isFinite(baseline)&&Number.isFinite(model)&&baseline>=0&&model<=1&&model>baseline
   ? ' Modelul a estimat '+PERCENT.format(model)+', față de '+PERCENT.format(baseline)+' pentru piața fără marjă.' : '';
 if(x.phase==='LIVE'){
  if(!['R1','R2'].includes(a?.period)||a.period!==b?.period||!isScore(a.home_score)||!isScore(a.away_score)
     ||a.home_score!==b.home_score||a.away_score!==b.away_score||!Number.isInteger(b.minute)||b.minute<1||b.minute>130)return fallback;
  return movement+', la același scor ('+b.home_score+'–'+b.away_score+') și în aceeași repriză. Înregistrat în minutul '+b.minute+'.'+probabilities;
 }
 if(x.phase==='PREMATCH'&&bAt<time(x.kickoff_utc))return movement+' de dinaintea meciului.'+probabilities;
 return fallback;
}
const currentScore = `SELECT kickoff_utc,captured_utc,period,minute,home_score,away_score FROM live_snapshots
 WHERE event_id=? AND captured_utc>=? ORDER BY captured_utc DESC LIMIT 1`;
const finalScore = `SELECT kickoff_utc,checked_utc,event_status,period_status,home_score,away_score,winner_1x2,verified
 FROM match_results WHERE event_id=? LIMIT 1`;
const unknown = status => ({status,minute:null,home_score:null,away_score:null,updated_at:null,period:null});
export function projectScore(ticket, live, final, now) {
 const kick=time(ticket.kickoff_utc);
 if(!Number.isFinite(kick))return unknown('UNKNOWN');
 if(kick>now)return unknown('SCHEDULED');
 const same=row=>time(row?.kickoff_utc)===kick;
 const scoreValid=row=>isScore(row?.home_score)&&isScore(row?.away_score);
 const checked=time(final?.checked_utc);
 const h=final?.home_score,a=final?.away_score;
 if(same(final)&&final.verified===1&&final.event_status==='FINISHED'&&final.period_status==='FIN'&&scoreValid(final)
    &&checked>=kick&&checked<=now+5000&&final.winner_1x2===(h===a?'X':h>a?'1':'2'))
  return {...unknown('FINISHED'),home_score:h,away_score:a,updated_at:final.checked_utc};
 const observed=time(live?.captured_utc);
 if(!same(live)||!scoreValid(live)||!['R1','HT','R2'].includes(live.period)||!(observed>=kick&&observed>=now-150000&&observed<=now+5000))
  return unknown('UNKNOWN');
 return {status:'LIVE',minute:Number.isInteger(live.minute)&&live.minute>=0&&live.minute<=130?live.minute:null,
   home_score:live.home_score,away_score:live.away_score,updated_at:live.captured_utc,period:live.period};
}
async function scoreCards(radar, rows, cards, now) {
 const selected=new Map();
 for(const x of rows.slice(0,cards.length)){
   const t=time(x.kickoff_utc);
   if(Number.isSafeInteger(x.event_id)&&t<=now&&t>=now-8*60*MINUTE&&!selected.has(x.event_id)&&selected.size<12)selected.set(x.event_id,x);
 }
 let results=[];
 if(radar&&selected.size)try{
   results=await radar.batch([...selected.keys()].flatMap(id=>[
    radar.prepare(currentScore).bind(id,new Date(now-150000).toISOString()),radar.prepare(finalScore).bind(id)
   ]));
 }catch { /* Score is optional; the ledger remains available. */ }
 const snapshots=new Map([...selected.keys()].map((id,i)=>[id,[results?.[2*i]?.results?.[0],results?.[2*i+1]?.results?.[0]]]));
 return cards.map((card,i)=>{
  const x=rows[i], [live,final]=snapshots.get(x.event_id)??[];
  return {...card,live:projectScore(x,live,final,now)};
 });
}
const contextFields=[
 ['form_home','Formă gazde'],['form_away','Formă oaspeți'],['h2h','H2H'],
 ['lineups','Echipe'],['news','Golden News'],['conditions','Stadion, vreme, arbitru']
];
function renderDossier(row,prediction){
 if(!row||row.event_id!==prediction.event_id||!Number.isFinite(Date.parse(row.checked_utc))||
    Date.parse(row.kickoff_utc)!==Date.parse(prediction.kickoff_utc))return null;
 let fields;try{fields=JSON.parse(row.dossier_json);}catch{return null;}
 const detail=contextFields.filter(([k])=>typeof fields?.[k]==='string'&&fields[k].trim()).map(([k,label])=>label+': '+fields[k].trim().slice(0,320)).join('\n');
 if(!detail)return null;
 const timing=Date.parse(row.checked_utc)<=Date.parse(prediction.registered_utc)?'VERIFICAT ÎNAINTE DE SIMULARE':'ACTUALIZAT DUPĂ ÎNREGISTRARE';
 return {label:prediction.fixture,status:timing,date:row.checked_utc,detail};
}
async function matchContext(db,items) {
 const selected=[...new Map(items.filter(x=>Number.isSafeInteger(x.event_id)&&x.event_id>0).map(x=>[x.event_id,x])).values()].slice(0,3);
 if(!selected.length)return [];
 const res=await db.prepare('SELECT event_id,kickoff_utc,checked_utc,dossier_json FROM orion_match_context_v1 WHERE event_id IN ('+selected.map(()=>'?').join(',')+')').bind(...selected.map(x=>x.event_id)).all();
 const byEvent=new Map((res.results??[]).map(x=>[x.event_id,x]));
 const rows=selected.map(x=>renderDossier(byEvent.get(x.event_id),x)).filter(Boolean);
 return rows.length?[{id:'match-context-v1',title:'Dosarul meciurilor ORION',rows}]:[];
}
function cursor(params, name) {
  const values = params.getAll(name);
  if (!values.length) return Number.MAX_SAFE_INTEGER;
  if (values.length !== 1 || !/^[1-9][0-9]{0,15}$/.test(values[0])) return null;
  const n = Number(values[0]);
  return Number.isSafeInteger(n) ? n : null;
}
function page(items) {
  return { data: items.slice(0, PAGE).map(row), next: items.length > PAGE ? items[PAGE - 1].id : null };
}

/**
 * Insert before the host's generic /api/ fallback. Only a licensed owner device
 * may read the private ledger. The existing Worker injects its real verifier;
 * this module deliberately has no alternate credential or permissive fallback.
 */
export async function maybeOrionResearch(request, env, verifyOwnerDevice) {
  const url = new URL(request.url);
  if (url.pathname !== PATH) return null;
  if (env.ORION_RESEARCH_ENABLED !== '1') return response({ error: 'ORION indisponibil' }, 503);
  if (request.method !== 'GET') return response({ error: 'Metodă neacceptată' }, 405, { Allow: 'GET' });
  if (!/^Bearer [A-Za-z0-9_-]{40,128}$/i.test(request.headers.get('Authorization') ?? '')) {
    return response({ error: 'Dispozitiv neautorizat' }, 401);
  }
  if (typeof verifyOwnerDevice !== 'function' || !env.ORION_DB) {
    return response({ error: 'ORION indisponibil' }, 503);
  }
  try {
    const access = await verifyOwnerDevice(request, env);
    if (access === 'unauthenticated') return response({ error: 'Dispozitiv neautorizat' }, 401);
    if (access !== 'owner') return response({ error: 'Acces rezervat proprietarului' }, 403);
    const historyCursor = cursor(url.searchParams, 'before');
    const pendingCursor = cursor(url.searchParams, 'pending_before');
    if (historyCursor === null || pendingCursor === null) return response({ error: 'Cursor invalid' }, 400);
    const db = env.ORION_DB;
    const [summary, pending, history] = await db.batch([
      db.prepare('SELECT win,loss,void,pending,profit_bp,updated_at FROM orion_summary_v1 WHERE singleton=1'),
      db.prepare(ROWS + " WHERE x.status='PENDING' AND x.prediction_id<? ORDER BY x.prediction_id DESC LIMIT ?")
        .bind(pendingCursor, PAGE + 1),
      db.prepare(ROWS + " WHERE x.status<>'PENDING' AND x.prediction_id<? ORDER BY x.prediction_id DESC LIMIT ?")
        .bind(historyCursor, PAGE + 1),
    ]);
    const metrics = summary?.results?.[0];
    if (![summary, pending, history].every(r => r?.success && Array.isArray(r.results))
        || !metrics || !['win','loss','void','pending','profit_bp'].every(k => Number.isSafeInteger(metrics[k]))
        || !Number.isFinite(Date.parse(metrics.updated_at))) {
      return response({ error: 'Registrul ORION indisponibil' }, 503);
    }
    const { win, loss, void: voidCount, pending: pendingCount, profit_bp, updated_at } = metrics;
    const p = page(pending.results), h = page(history.results);
    let pulse;
    try {
      pulse = await db.prepare('SELECT checked_utc,status,summary_json FROM orion_runner_state_v1 WHERE id=1').first();
    } catch { /* Optional display: a failed pulse read must not hide the ledger. */ }
    const exposed = win + loss;
    const total = exposed + voidCount + pendingCount;
    const roi = exposed ? profit_bp / (10000 * exposed) : null;
    let benchmark;
    try {
      benchmark=await db.prepare('SELECT c.starts_utc,c.capture_ends_utc,t.observed,t.eligible,t.final,t.market,t.continuation,t.reversal FROM orion_market_shadow_control_v1 c JOIN orion_market_shadow_totals_v1 t ON t.id=c.id WHERE c.id=1').first();
    } catch { /* Optional display: safe fallback to historical pilot only. */ }
    let matchSections=[];
    try {matchSections=await matchContext(db,pending.results);}catch{ /* Optional context must not hide the ledger. */ }
    return response({
      source: 'ORION_AI', simulation_only: true, updated_at,
      state: total ? 'ready' : 'empty',
      summary: total ? 'Registru prospectiv, exclusiv simulat.' : 'Nu există încă observații în registru.',
      metrics: { win, loss, void: voidCount, pending: pendingCount, roi,
        roi_display: roi === null ? '—' : new Intl.NumberFormat('ro-RO', {
          style: 'percent', maximumFractionDigits: 2
        }).format(roi) },
      pending: await scoreCards(env.RADAR_DB ?? env.DB,pending.results,p.data,Date.now()), history: h.data,
      next_history_before: h.next, next_pending_before: p.next,
      observatory_version: 1, sections: [...observatorySections(pulse,Date.now(),benchmark),...matchSections]
    });
  } catch {
    // Don't include SQL, exception messages or device headers in client replies.
    return response({ error: 'Registrul ORION indisponibil' }, 503);
  }
}
