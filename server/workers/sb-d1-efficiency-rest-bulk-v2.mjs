// Bulk SQL with unchanged update conditions, ordering and per-row freshness evidence.
export function patchRestBulk(s){
 const a=`const reviewWrites=reviews.map(({row,why,candidates})=>db.prepare("INSERT INTO direct_identity_review_queue_v1 VALUES(?,?,?,?,?,?,?,?,?,?,'REVIEW_REQUIRED') ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET home=excluded.home,away=excluded.away,reason=excluded.reason,candidates_json=excluded.candidates_json,last_seen_ms=excluded.last_seen_ms,status='REVIEW_REQUIRED' WHERE excluded.last_seen_ms>=direct_identity_review_queue_v1.last_seen_ms").bind(source,row.event_id,row.market_id,row.kickoff_raw,row.home,row.away,why,JSON.stringify(candidates),observed,observed));
   for(const {row,link} of unique)reviewWrites.push(db.prepare("UPDATE direct_identity_review_queue_v1 SET status='RESOLVED',last_seen_ms=? WHERE source=? AND event_id=? AND market_id=? AND kickoff_raw=? AND last_seen_ms<=? AND EXISTS(SELECT 1 FROM direct_rest_current_v1 r WHERE r.source=? AND r.event_id=? AND r.market_id=? AND r.kickoff_ms=? AND r.sb_event_id=? AND r.observed_ms=?)").bind(observed,source,row.event_id,row.market_id,row.kickoff_raw,observed,source,row.event_id,row.market_id,link.kickoff,link.id,observed));
   for(let i=0;i<reviewWrites.length;i+=40)await db.batch(reviewWrites.slice(i,i+40));`;
 const b=`const reviewRows=reviews.map(({row,why,candidates})=>[source,row.event_id,row.market_id,row.kickoff_raw,row.home,row.away,why,JSON.stringify(candidates),observed,observed]);
   const reviewSql="INSERT INTO direct_identity_review_queue_v1 SELECT "+Array.from({length:10},(_,i)=>"json_extract(value,'$["+i+"]')").join(",")+",'REVIEW_REQUIRED' FROM json_each(?) WHERE 1 ORDER BY CAST(key AS INTEGER) ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET home=excluded.home,away=excluded.away,reason=excluded.reason,candidates_json=excluded.candidates_json,last_seen_ms=excluded.last_seen_ms,status='REVIEW_REQUIRED' WHERE excluded.last_seen_ms>=direct_identity_review_queue_v1.last_seen_ms";
   for(let i=0;i<reviewRows.length;i+=40){const part=reviewRows.slice(i,i+40),body=JSON.stringify(part);if(new TextEncoder().encode(body).length<=90000)await db.prepare(reviewSql).bind(body).run();else await db.batch(part.map(v=>db.prepare("INSERT INTO direct_identity_review_queue_v1 VALUES(?,?,?,?,?,?,?,?,?,?,'REVIEW_REQUIRED') ON CONFLICT(source,event_id,market_id,kickoff_raw) DO UPDATE SET home=excluded.home,away=excluded.away,reason=excluded.reason,candidates_json=excluded.candidates_json,last_seen_ms=excluded.last_seen_ms,status='REVIEW_REQUIRED' WHERE excluded.last_seen_ms>=direct_identity_review_queue_v1.last_seen_ms").bind(...v)));}
   const resolved=unique.map(({row,link})=>[row.event_id,row.market_id,row.kickoff_raw,link.kickoff,link.id]);
   for(let i=0;i<resolved.length;i+=40)await db.prepare("WITH wanted AS MATERIALIZED(SELECT json_extract(value,'$[0]') e,json_extract(value,'$[1]') m,json_extract(value,'$[2]') k,json_extract(value,'$[3]') ko,json_extract(value,'$[4]') sb FROM json_each(?)) UPDATE direct_identity_review_queue_v1 SET status='RESOLVED',last_seen_ms=? WHERE source=? AND last_seen_ms<=? AND (event_id,market_id,kickoff_raw) IN (SELECT w.e,w.m,w.k FROM wanted w JOIN direct_rest_current_v1 r ON r.source=? AND r.event_id=w.e AND r.market_id=w.m AND r.kickoff_ms=w.ko AND r.sb_event_id=w.sb AND r.observed_ms=?)").bind(JSON.stringify(resolved.slice(i,i+40)),observed,source,observed,source,observed).run();`;
 if(s.split(a).length!==2)throw Error('review anchor mismatch');
 return s.replace(a,b);
}
export function patchRestCurrent(s){
 const start='    statements.push(db.prepare("INSERT INTO direct_rest_current_v1 VALUES(?,?,?,?,?,?,?,?,?,?,?) ';
 const at=s.indexOf(start);if(at<0||s.indexOf(start,at+1)>=0)throw Error('current anchor');
 const end=s.indexOf('\n',at);const line=s.slice(at,end);
 const m=line.match(/db\.prepare\("([^"]+)"\)\.bind\((.*)\)\);$/);if(!m)throw Error('current extraction');
 const sql=m[1].replace('VALUES(?,?,?,?,?,?,?,?,?,?,?)','SELECT '+Array.from({length:11},(_,i)=>"json_extract(value,'$["+i+"]')").join(',')+' FROM json_each(?) WHERE 1 ORDER BY CAST(key AS INTEGER)');
 s=s.slice(0,at)+'    currentRows.push(['+m[2]+']);'+s.slice(end);
 const a='   const statements=[];\n   for(const {row,link,series,p} of unique.slice(i,i+20))';
 const b='   const statements=[],currentRows=[];\n   for(const {row,link,series,p} of unique.slice(i,i+20))';
 if(s.split(a).length!==2)throw Error('current array anchor');s=s.replace(a,b);
 const c='   if(statements.length){const res=await db.batch(statements);writes+=res.reduce((n,x)=>n+(x.meta?.changes||0),0);}';
 const d='   if(currentRows.length){const body=JSON.stringify(currentRows);if(new TextEncoder().encode(body).length<=90000)statements.unshift(db.prepare('+JSON.stringify(sql)+').bind(body));else statements.unshift(...currentRows.map(v=>db.prepare('+JSON.stringify(m[1])+').bind(...v)));}\n'+c;
 if(s.split(c).length!==2)throw Error('current batch anchor');return s.replace(c,d);
}
