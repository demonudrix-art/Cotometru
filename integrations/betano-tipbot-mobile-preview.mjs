// Read-only Betano CZ diagnostic preview; no production alerts or wagers.
export async function tipbotPreview(req,env,auth){
 const reply=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
 const db=env.DB;
 const poll=await db.prepare("SELECT * FROM betano_tipbot_shadow_poll_v2 WHERE id=1").first();
 const active=poll?.status==="OK"&&Date.now()-Date.parse(poll.last_success_utc)>=0&&Date.now()-Date.parse(poll.last_success_utc)<=180000;
 const rows=active?(await db.prepare("SELECT * FROM betano_tipbot_detector_v1 WHERE observation_status='SEEN_RECENTLY' ORDER BY threshold_progress DESC,progress DESC,event_id LIMIT 3").all()).results:[];
 const top=rows.map((r,i)=>({event_id:r.event_id,fixture:r.home+" · "+r.away,home:r.home,away:r.away,kickoff_utc:r.kickoff_utc,league:r.league,rank:i+1,o1:r.opening1,ox:r.openingx,o2:r.opening2,current1:r.p1,currentx:r.px,current2:r.p2,origin_utc:r.origin_utc,current_utc:r.source_utc,observed_utc:r.last_seen_utc,last_received:r.last_seen_utc,last_change_observed_utc:r.last_change_observed_utc,threshold_progress:r.threshold_progress,progress:r.progress,reversed:!!r.reversed,drop_pct:r.drop_pct,rise_pct:r.rise_pct,extreme_shadow:!!r.extreme_shadow,operator:"Betano",region:"CZ",source:"TIPBOT",alert_eligible:false}));
 const meta={source:"TIPBOT",operator:"Betano",region:"CZ",mode:"SHADOW_DIAGNOSTIC",alerts_enabled:false,active,last_success_utc:poll?.last_success_utc||null,coverage:poll?.events_count||0,rows:top,top3:top};
 if(new URL(req.url).searchParams.get("compare")!=="1")return reply(meta);
 const s=await env.AUTH.fetch("https://ghost-equal-alert-v1.drix-beast-xray.workers.dev/api/mobile/cutremur-ranking?hours=6&mode=current",{headers:{Authorization:auth,Accept:"application/json"},redirect:"manual"});
 if(s.status!==200)return reply({...meta,compare_state:"SUPERBET_UNAVAILABLE",pairs:[]});
 const sb=await s.json();
 if(!Array.isArray(sb.rows))return reply({...meta,compare_state:"SUPERBET_UNAVAILABLE",pairs:[]});
 const norm=v=>String(v||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[^a-z0-9]+/g," ").trim();
 const split=v=>String(v||"").split(/\s*[·–—]\s*|\s+-\s+/);
 const sbTop=sb.rows.slice(0,3),pairs=[];
 for(const b of top){
  const matches=sbTop.filter(a=>{const n=split(a.fixture);return Date.parse(a.kickoff_utc)===Date.parse(b.kickoff_utc)&&n.length===2&&norm(n[0])===norm(b.home)&&norm(n[1])===norm(b.away);});
  if(matches.length!==1)continue;
  const a=matches[0];
  const sbTime=a.observed_utc||a.confirmed_utc;
  const age=Date.now()-Date.parse(sbTime);
  const aOdds=[a.current1,a.currentx,a.current2],bOdds=[b.current1,b.currentx,b.current2];
  if(![...aOdds,...bOdds].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1))continue;
  const sbFresh=age>=0&&age<=180000;
  // Comparison reflects last observed values, not verified live prices on Betano.
  const comparisons=["1","X","2"].map((selection,i)=>({selection,superbet:aOdds[i],betano:bOdds[i],higher_observed:aOdds[i]===bOdds[i]?"EQUAL":aOdds[i]>bOdds[i]?"SUPERBET":"BETANO_CZ"}));
  pairs.push({fixture:b.fixture,kickoff_utc:b.kickoff_utc,sb_event_id:String(a.sb_event_id??a.event_id),betano_event_id:b.event_id,sb_rank:sbTop.indexOf(a)+1,betano_rank:b.rank,sb:{o1:aOdds[0],ox:aOdds[1],o2:aOdds[2],confirmed_utc:sbTime,fresh:sbFresh},betano:{o1:bOdds[0],ox:bOdds[1],o2:bOdds[2],source_utc:b.current_utc,confirmed_utc:b.observed_utc,region:"CZ",provider_live_verified:false},comparisons,comparison_state:"OBSERVED_VALUES_ONLY",both_fresh:false});
 }
 return reply({...meta,pairs,compare_state:pairs.length?"MATCHED_OBSERVED_VALUES":"NO_COMMON_TOP3",sb_top_count:sbTop.length,betano_top_count:top.length});
}
