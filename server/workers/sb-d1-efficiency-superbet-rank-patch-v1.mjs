// Current ranking returns the complete universe: reuse rows for exact coverage instead of scanning twice.
export function patchSuperbet(s){
 const a=`const result=await db.batch([db.prepare('SELECT count(*) eligible,coalesce(sum(reversed),0) reversed,coalesce(sum(extreme_math),0) extreme_math FROM sb_market_universe_current_v1'),mode==='current'?db.prepare("SELECT *,event_id sb_event_id,current1 p1,currentx px,current2 p2,current_utc ts,current_progress progress,confirmed_utc observed_utc FROM sb_market_universe_current_v1 ORDER BY current_progress DESC,event_id"):db.prepare('SELECT * FROM '+source+' WHERE hours=? ORDER BY rank').bind(hours)]);
 const coverage=result[0].results?.[0]||{},raw=result[1].results||[];`;
 const b=`let coverage,raw;
 if(mode==='current'){
  raw=(await db.prepare("SELECT *,event_id sb_event_id,current1 p1,currentx px,current2 p2,current_utc ts,current_progress progress,confirmed_utc observed_utc FROM sb_market_universe_current_v1 ORDER BY current_progress DESC,event_id").all()).results||[];
  coverage={eligible:raw.length,reversed:raw.reduce((n,r)=>n+Number(r.reversed||0),0),extreme_math:raw.reduce((n,r)=>n+Number(r.extreme_math||0),0)};
 }else{
  const result=await db.batch([db.prepare('SELECT count(*) eligible,coalesce(sum(reversed),0) reversed,coalesce(sum(extreme_math),0) extreme_math FROM sb_market_universe_current_v1'),db.prepare('SELECT * FROM '+source+' WHERE hours=? ORDER BY rank').bind(hours)]);
  coverage=result[0].results?.[0]||{};raw=result[1].results||[];
 }`;
 if(s.split(a).length!==2)throw Error('Superbet ranking anchor mismatch');return s.replace(a,b)
}
