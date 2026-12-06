// ORION Combo v0.1.0, offline/simulated only. No account, writes or alerts.
const rules={HOME_X:({h,a})=>h>=a,AWAY_X:({h,a})=>a>=h,HOME:({h,a})=>h>a,AWAY:({h,a})=>a>h,OVER_15:({h,a})=>h+a>=2,OVER_25:({h,a})=>h+a>=3};
export const modelVersion='orion-combo-v0.1.0';
const stamp=x=>typeof x==='string'&&/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?Z$/.test(x)?Date.parse(x):NaN;
const validPrice=x=>Number.isFinite(x)&&x>1&&x<=300;
export function createCombo(legs, recordedUtc){
 const at=stamp(recordedUtc);
 if(!Number.isFinite(at)||!Array.isArray(legs)||legs.length<2||legs.length>4)throw Error('invalid ticket');
 const events=new Set(), sources=new Set();
 const normalized=legs.map(l=>{
  const kick=stamp(l.kickoffUtc), quote=stamp(l.quoteUtc), known=stamp(l.evidenceUtc);
  if(!Number.isSafeInteger(l.eventId)||l.eventId<=0||events.has(l.eventId)||!Object.hasOwn(rules,l.market)||!validPrice(l.price)||l.available!==true||!(kick>at)||!(quote<=at&&at-quote<=600000)||!(known<=at)||!Number.isFinite(l.modelProbability)||!(l.modelProbability>1/l.price&&l.modelProbability<=1)||typeof l.reason!=='string'||!l.reason.trim()||typeof l.priceSource!=='string'||!l.priceSource.trim())throw Error('invalid or duplicate leg');
  if(typeof l.evidenceSource!=='string'||!/^https:\/\//.test(l.evidenceSource))throw Error('missing source');
  events.add(l.eventId);sources.add(l.priceSource);
  return Object.freeze({...l});
 });
 if(sources.size!==1)throw Error('combined price needs a single source');
 return Object.freeze({simulationOnly:true,modelVersion,recordedUtc,virtualUnits:1,legs:Object.freeze(normalized),theoreticalPrice:normalized.reduce((p,l)=>p*l.price,1)});
}
export function gradeCombo(ticket, results){
 const grades=ticket.legs.map(l=>{
  const r=results.find(r=>r.eventId===l.eventId&&stamp(r.kickoffUtc)===stamp(l.kickoffUtc));
  if(!r||r.verified!==true||!(stamp(r.verifiedUtc)>=stamp(l.kickoffUtc)))return 'PENDING';
  if(r.state==='VOID'&&r.explicitVoid===true)return 'VOID';
  if(r.state!=='FIN_90'||![r.h,r.a].every(n=>Number.isSafeInteger(n)&&n>=0))return 'PENDING';
  return rules[l.market](r)?'WIN':'LOSS';
 });
 if(grades.includes('LOSS'))return {status:'LOSS',profit:-1,grades};
 if(grades.includes('PENDING'))return {status:'PENDING',profit:null,grades};
 if(grades.every(x=>x==='VOID'))return {status:'VOID',profit:0,grades};
 return {status:'WIN',profit:ticket.legs.reduce((p,l,i)=>p*(grades[i]==='VOID'?1:l.price),1)-1,grades};
}