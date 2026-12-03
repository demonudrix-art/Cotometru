import test from 'node:test';
import {runMarketShadow,shadowForecast} from './market-shadow.mjs';
test('paired forecast, cutoff, provenance and shadow-only capture', async () => {
const M=60000, DAY=86400000, utc=t=>new Date(t).toISOString();
const ok=(x,m)=>{if(!x)throw Error(m)};
const ko=Date.parse('2026-12-04T16:30:00Z'),at=ko-29*M,slot=ko-30*M;
const make=(ago,odds=[2.5,3.8,2.7],st='ACTIVE')=>({kickoff_utc:utc(ko),captured_utc:utc(ko-ago*M),event_offer_status:st,p1:odds[0],px:odds[1],p2:odds[2]});
const a=make(60,[2.5,3.8,2.7]),b=make(31,[2,3.5,4]);
const v=shadowForecast(a,b,ko,at);
ok(v.state==='ELIGIBLE'&&v.continuation[0]>v.market[0]&&v.reversal[0]<v.market[0],'paired movements');
ok(Math.abs(v.reversal.reduce((x,y)=>x+y,0)-1)<1e-10,'normalized');
ok(shadowForecast(a,make(29),ko,at).state==='PAIR_MISSING','future quote excluded');
ok(shadowForecast(make(76),b,ko,at).state==='PAIR_MISSING','old snapshot excluded');
ok(shadowForecast(a,make(31,[1,3,4]),ko,at).state==='PAIR_MISSING','placeholder excluded');
ok(shadowForecast(a,{...b,event_offer_status:'SUSPENDED'},ko,at).state==='OFFER_MISMATCH','state mismatch');
ok(shadowForecast(a,b,ko,ko-20*M)===null,'late write excluded');
ok(shadowForecast(a,b,ko,ko-31*M)===null,'early schedule excluded');

let inserts=0;
function mk(kind,active=true){
 return {
  prepare(sql){
   return {bind(...params){
    return {
     async first(){
      if(sql.includes('control'))return {starts_utc:active?utc(slot-5*M):null,capture_ends_utc:utc(slot+DAY),end_grace_utc:utc(slot+2*DAY)};
      if(sql.includes('count(*)'))return {n:0};
      if(sql.includes('quote_snapshots'))return params[1]===utc(ko-60*M)?a:b;
      throw Error('unexpected '+sql);
     },
     async all(){
      if(sql.includes('event_catalog'))return {results:[{event_id:1,kickoff_utc:utc(ko),first_seen_utc:utc(ko-2*DAY)}]};
      if(sql.includes('LEFT JOIN'))return {results:[]};
      throw Error('unexpected '+sql);
     }
    };
   }};
  },
  async batch(ps){inserts+=ps.length;return ps.map(()=>({meta:{changes:1}}));}
 };
}
const x=await runMarketShadow({ORION_DB:mk('l'),RADAR_DB:mk('d')},at,slot);
ok(x.state==='RUNNING'&&x.captured===1&&inserts===1,'capture one shadow forecast');
const y=await runMarketShadow({ORION_DB:mk('l',false),RADAR_DB:mk('d')},at,slot);ok(y.state==='OFF'&&inserts===1,'disabled offline gate');

});
