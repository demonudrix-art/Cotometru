// Source-isolated archival only. All native identity and evidence rules unchanged.
export function patchSource(s,src){
 const name=src.toLowerCase();
 const a="FROM direct_hybrid_quote_state_v2 WHERE source=? RETURNING received_ms";
 const b="FROM direct_hybrid_intermediate_state_v2 WHERE source=? RETURNING received_ms,extreme";
 if(s.split(a).length!==2||s.split(b).length!==2)throw Error('archive SQL anchor mismatch '+src);
 return s.replace(a,"FROM direct_"+name+"_archive_state_v1 WHERE source=? RETURNING received_ms").replace(b,"FROM direct_"+name+"_archive_audit_v1 WHERE source=? RETURNING received_ms,extreme");
}
