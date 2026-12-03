// Feed this only verified, complete official match sheets, keyed by stable federation player IDs.
const trim=v=>typeof v==='string'?v.trim():'';
function roster(list,expected){
 if(!Array.isArray(list)||(expected!==undefined&&list.length!==expected)||list.length>32)return null;
 const ids=new Map();
 for(const r of list){const id=trim(r?.id),name=trim(r?.name);if(!id||!name||ids.has(id))return null;ids.set(id,{...r,id,name});}
 return ids;
}
function under21(dob,at){
 if(!/^\d{4}-\d{2}-\d{2}$/.test(dob||''))return false;
 const birth=new Date(dob+'T00:00:00.000Z');if(!Number.isFinite(birth.getTime())||birth.toISOString().slice(0,10)!==dob)return false;
 const now=new Date(at),years=now.getUTCFullYear()-birth.getUTCFullYear()-(now.toISOString().slice(5,10)<dob.slice(5)?1:0);
 return years>=13&&years<21;
}
function source(s){try{const u=new URL(s);return u.protocol==='https:'&&!u.username&&!u.password?u.href:null;}catch{return null;}}
const goalkeeper=map=>{const g=[...map.values()].filter(x=>x?.position==='GK');return g.length===1?g[0]:null;};
export function compareOfficialXi(today,prior){
 const at=Date.parse(today?.kickoff_utc),team=trim(today?.team_id),event=trim(today?.event_id),current=roster(today?.starters,11),url=source(today?.url);
 if(!Number.isFinite(at)||!event||!team||!current||!url||today.official!==true||!Array.isArray(prior)||prior.length!==3)return {status:'XI_PARTIAL'};
 const ids=new Set([event]), common=new Map(), samples=[];
 for(const p of prior.slice().sort((a,b)=>Date.parse(b?.kickoff_utc)-Date.parse(a?.kickoff_utc))){
  const k=Date.parse(p?.kickoff_utc),key=trim(p?.event_id),former=roster(p?.starters,11),src=source(p?.url);
  if(!Number.isFinite(k)||k>=at||!key||ids.has(key)||trim(p?.team_id)!==team||p.official!==true||!former||!src)return {status:'XI_PARTIAL'};
  ids.add(key);for(const r of former.values()){const q=common.get(r.id)||{id:r.id,name:r.name,starts:0};q.starts++;common.set(r.id,q);}
  const leaving=[...former.values()].filter(r=>!current.has(r.id));const before=goalkeeper(former),now=goalkeeper(current);
  samples.push({event_id:key,kickoff_utc:p.kickoff_utc,source:src,changes:leaving.length,goalkeeper_change:before&&now?before.id!==now.id:null});
 }
 const bench=roster(today.bench), completeBench=today.bench_complete===true&&bench!==null&&![...bench.keys()].some(id=>current.has(id));
 const customary=[...common.values()].filter(r=>r.starts>=2&&!current.has(r.id)).map(r=>({name:r.name,starts:r.starts,status:!completeBench?'BENCH_NOT_VERIFIED':bench.has(r.id)?'ON_BENCH':'NOT_ON_OFFICIAL_MATCH_SHEET'}));
 return {status:'XI_COMPARED',source:url,samples,customary_not_starting:customary,u21_starters:[...current.values()].filter(r=>r.dob_official===true&&under21(r.dob,at)).map(r=>r.name),u21_coverage:[...current.values()].filter(r=>r.dob_official===true&&/^\d{4}-\d{2}-\d{2}$/.test(r.dob||'')).length};
}