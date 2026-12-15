// TotalCorner documented odds_list row adapter; country is not supplied. No production alerts.
export function normalize(rows,kickoff) {
 const ko=Date.parse(kickoff);if(!Number.isFinite(ko)||!Array.isArray(rows))throw Error("INVALID_INPUT");
 const out=[];for(const row of rows){if(!Array.isArray(row)||row.length!==8||row[0]!==null)continue;const raw=row[4];const t=typeof raw==="number"?(raw<1e12?raw*1000:raw):typeof raw==="string"&&/^\d{10,13}$/.test(raw)?Number(raw)*(raw.length===10?1000:1):typeof raw==="string"&&/(Z|[+-]\d\d:\d\d)$/.test(raw)?Date.parse(raw):NaN;if(!Number.isFinite(t)||t>=ko)continue;const closed=Number(row[7])===1;if(!closed&&!([row[1],row[2],row[3]].every(v=>v!==null&&Number.isFinite(Number(v))&&Number(v)>1)))continue;out.push({operatorKey:"totalcorner:betano",region:"UNSPECIFIED",sourceUtc:new Date(t).toISOString(),closed,odds:closed?null:[Number(row[1]),Number(row[2]),Number(row[3])]});}
 out.sort((a,b)=>a.sourceUtc.localeCompare(b.sourceUtc));const counts=new Map();for(const r of out)counts.set(r.sourceUtc,(counts.get(r.sourceUtc)||0)+1);return out.filter(r=>counts.get(r.sourceUtc)===1);
}
