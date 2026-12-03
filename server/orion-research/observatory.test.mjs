import test from 'node:test';
import assert from 'node:assert/strict';
import {maybeOrionResearch,observatorySections} from './route.mjs';
test('observatory heartbeat and protected market benchmark', async () => {

const wall=Date.parse('2026-12-03T05:40:00Z');
const p=(status,seconds=0,info={recent:8,candidates:0,registered:0})=>({status,checked_utc:new Date(wall+seconds*1000).toISOString(),summary_json:JSON.stringify(info)});
const check=(condition,label)=>{if(!condition)throw Error(label);return label};
const a=observatorySections(p('OK'),wall);
const stale=observatorySections(p('FEED_STALE'),wall);
const records=[{fixture:'Ispe – Shan',status:'PENDING',phase:'PREMATCH',choice:'2',odds_bp:12300,kickoff_utc:'2026-12-03T09:00:00Z'}];
const makeDb=(bad=false)=>({async batch(){return [{success:true,results:[{win:0,loss:0,void:0,pending:1,profit_bp:0,updated_at:'2026-12-03T05:13:00Z'}]},{success:true,results:records},{success:true,results:[]}]},prepare(sql){return {bind(){return this},async first(){if(bad)throw Error('optional');return {status:'FEED_PARTIAL',checked_utc:new Date().toISOString(),summary_json:'{"recent":8,"candidates":0,"registered":0}'}}}}});
const authorized=new Request('https://worker.example/api/orion/research',{headers:{authorization:'Bearer '+'a'.repeat(60)}});
const get=(db,req=authorized,gate=async()=>'owner')=>maybeOrionResearch(req,{ORION_RESEARCH_ENABLED:'1',ORION_DB:db},gate);
const normal=await get(makeDb()), data=await normal.json();
const optional=await get(makeDb(true)), fallback=await optional.json();
const anon=await get(makeDb(),new Request(authorized.url),async()=>{throw Error('unexpected auth call')});
const wrong=await get(makeDb(),authorized,async()=>'forbidden');
const post=await get(makeDb(),new Request(authorized,{method:'POST'}));
const tests = [
check(a[0].rows[1]?.status==='ABȚINERE','abstain'),
check(stale[0].rows.length===1&&stale[0].rows[0].status==='PAUZĂ DATE','old-feed gate'),
check(observatorySections(p('OK',-961),wall)[0].rows[0].status==='NECONFIRMAT','old heartbeat'),
check(observatorySections(p('OK',200),wall)[0].rows[0].status==='NECONFIRMAT','future heartbeat'),
check(observatorySections(p('FEED_PARTIAL',0,{recent:8,candidates:1,registered:1}),wall)[0].rows[1].status==='SIMULĂRI NOI','new paper record'),
check(observatorySections({...p('OK'),summary_json:'?bad'},wall)[0].rows.length===1,'corrupt summary'),
check(normal.status===200&&data.pending.length===1&&data.metrics.roi===null&&data.sections[0].rows[0].status==='DATE PARȚIALE','Android contract'),
check(optional.status===200&&fallback.pending.length===1&&fallback.sections[0].rows[0].status==='NECONFIRMAT','optional read fallback'),
check(anon.status===401&&wrong.status===403&&post.status===405&&normal.headers.get('cache-control')==='private, no-store','auth + privacy')
];
assert.equal(tests.length,9);
assert.equal(data.sections.filter(s=>s.id==='market-benchmark-v1').length,1);
});
