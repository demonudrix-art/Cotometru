import assert from 'node:assert/strict';
import {projectEditorial,verifyExpectedKickoff} from './sb-editorial-data.mjs';
const kickoff='2026-12-07T20:00:00Z', source='https://example.org/fixture';
const xi=Array.from({length:11},(_,i)=>'Player '+(i+1));
const row=(l,d={})=>({sports_lineups_json:JSON.stringify(l),sports_lineups_checked_utc:'2026-12-07T19:00:00Z',editorial_json:JSON.stringify(d)});
const project=(r)=>projectEditorial(r,1,kickoff);
export function run(){
 const checks=[];
 const check=(name,fn)=>{fn();checks.push(name)};
 check('single XI without H2H or rotation',()=>{const p=project(row({evidence:'XI_CONFIRMED',source_urls:[source],home:{starting_xi:xi}}));assert.equal(p.lineups.home.starting_xi.length,11);assert.equal(p.lineups.away,null);assert.equal(p.h2h.length,0);assert.equal(p.lineups.home.checked_utc,'2026-12-07T19:00:00Z')});
 check('probable / travel squad is not official XI',()=>{for(const evidence of ['XI_PROBABLE','TRAVEL_SQUAD','SQUAD_CALLED'])assert.equal(project(row({evidence,source_urls:[source],home:{starting_xi:xi}})).lineups,null)});
 check('partial 2 of 3; friendlies excluded',()=>{const x=(date,competitive,changed)=>({date,competitive,changed,opponent:'Reference',competition:'Cup',source_url:source});const p=project(row(null,{comparison:{home:[x('2026-12-03',true,10),x('2026-11-28',true,1),x('2026-11-23',false,7)]}}));assert.deepEqual(p.comparison.home.map(v=>v.changed),[10,1]);assert.equal(p.comparison.away.length,0)});
 check('duplicate and future reference rejected',()=>{const x={date:'2026-12-03',competitive:true,changed:3,opponent:'Reference',competition:'Cup',source_url:source};assert.equal(project(row(null,{comparison:{home:[x,x,{...x,date:'2026-12-08'}]}})).comparison.home.length,1)});
 check('wrong kickoff rejected',()=>{assert.equal(verifyExpectedKickoff('2026-12-07T21:00:00Z',kickoff),false);assert.equal(verifyExpectedKickoff('2026-12-07T20:00:00.000Z',kickoff),true)});
 check('invalid / duplicate names not XI',()=>{assert.equal(project(row({evidence:'XI_CONFIRMED',source_urls:[source],home:{starting_xi:Array(11).fill('Same')}})).lineups,null)});
 check('H2H independently visible',()=>{const p=project(row(null,{h2h:[{date:'2026-01-17',competition:'League',home:'A',away:'B',score:'2–1',source_url:source}]}));assert.equal(p.lineups,null);assert.equal(p.h2h.length,1)});
 check('invalid input does not create fictitious data',()=>{const p=project({editorial_json:'broken',sports_lineups_json:'broken'});assert.equal(p.lineups,null);assert.equal(p.h2h.length,0);assert.equal(p.comparison.home.length,0)});
 return checks;
}
console.log(run());
