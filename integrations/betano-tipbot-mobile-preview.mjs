// Read-only Betano CZ diagnostic preview; no production alerts or wagers.
export async function tipbotPreview(req,env,auth){
 const reply=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
 const db=env.DB;
 const params=new URL(req.url).searchParams;
 const rawTime=v=>String(v||"").slice(0,19).replace("T"," ");
 const pref=id=>"cz-"+id;
 if(params.get("view")==="history"){
  const id=params.get("event_id")||"";if(!/^cz-\\d{1,15}$/.test(id))return reply({error:"INVALID_EVENT"},400);
  const rows=(await db.prepare("SELECT * FROM betano_tipbot_shadow_quotes_v1 WHERE event_id=? ORDER BY received_utc,source_utc LIMIT 2000").bind(id.slice(3)).all()).results;
  if(!rows.length||new Set(rows.map(x=>x.kickoff_utc)).size!==1)return reply({error:"NOT_FOUND_OR_AMBIGUOUS"},404);
  const f=rows[0];return reply({source:"TIPBOT",operator:"Betano",region:"CZ",fixture:{event_id:id,home:f.home,away:f.away,league:f.league,kickoff_raw:rawTime(f.kickoff_utc)},rows:rows.map(x=>({source_time_raw:rawTime(x.source_utc),received_utc:x.received_utc,closed:0,o1:x.p1,ox:x.px,o2:x.p2})),provider_live_verified:false});
 }
 const poll=await db.prepare("SELECT * FROM betano_tipbot_shadow_poll_v2 WHERE id=1").first();
 const active=poll?.status==="OK"&&Date.now()-Date.parse(poll.last_success_utc)>=0&&Date.now()-Date.parse(poll.last_success_utc)<=180000;
 const rows=active?(await db.prepare("SELECT * FROM betano_tipbot_detector_v1 WHERE observation_status='SEEN_RECENTLY' ORDER BY threshold_progress DESC,progress DESC,event_id LIMIT 300").all()).results:[];
 const ranked=rows.map((r,i)=>({event_id:pref(r.event_id),fixture:r.home+" · "+r.away,home:r.home,away:r.away,kickoff_utc:r.kickoff_utc,league:r.league,rank:i+1,o1:r.opening1,ox:r.openingx,o2:r.opening2,current1:r.p1,currentx:r.px,current2:r.p2,p1:r.p1,px:r.px,p2:r.p2,ranking_metric:"CURRENT_EXTREME_PROGRESS",origin_utc:r.origin_utc,current_utc:r.source_utc,observed_utc:r.last_seen_utc,last_received:r.last_seen_utc,last_change_observed_utc:r.last_change_observed_utc,threshold_progress:r.threshold_progress,progress:r.progress,reversed:!!r.reversed,drop_pct:r.drop_pct,rise_pct:r.rise_pct,extreme_shadow:!!r.extreme_shadow,operator:"Betano",region:"CZ",source:"TIPBOT",alert_eligible:false}));
 const top=ranked.slice(0,3);
 const scopes=await db.prepare("SELECT count(*) total,coalesce(sum(CASE WHEN last_success_utc IS NOT NULL THEN 1 ELSE 0 END),0) scanned FROM betano_tipbot_scope_v3 WHERE enabled=1").first();
 const meta={source:"TIPBOT",operator:"Betano",region:"CZ",mode:"current",feed_mode:"SHADOW_DIAGNOSTIC",alerts_enabled:false,production_active:false,trial_active:false,active,last_success_utc:poll?.last_success_utc||null,last_received:poll?.last_success_utc||null,coverage:{eligible:ranked.length,ranked:ranked.length,reversed:ranked.filter(x=>x.reversed).length,competitions:scopes?.total||0,competitions_scanned:scopes?.scanned||0},rows:ranked,top3:top};
 if(params.get("view")==="overview"){
  const hits=(await db.prepare("SELECT * FROM betano_tipbot_paper_v1 ORDER BY detected_utc DESC LIMIT 200").all()).results;
  const now=Date.now();
  const points=hits.map(h=>{const hit=Date.parse(h.detected_utc),src=Date.parse(h.source_utc),ko=Date.parse(h.kickoff_utc),upcoming=ko>now;
   const notice=active&&upcoming&&now-hit>=0&&now-hit<=300000&&hit-src>=0&&hit-src<=300000;
   return {event_id:pref(h.event_id),fixture:h.home+" · "+h.away,kickoff_utc:h.kickoff_utc,detected_utc:h.detected_utc,received_utc:h.detected_utc,source_utc:h.source_utc,drop:h.drop_pct,rise:h.rise_pct,opening_1:h.opening1,opening_x:h.openingx,opening_2:h.opening2,p1:h.p1,px:h.px,p2:h.p2,status:"OBSERVAT",archive_only:!upcoming,alert_eligible:false,diagnostic_notice_eligible:notice,source:"TIPBOT",region:"CZ",paper_only:true,selection:h.selection,odds:h.odds,stake_lei:h.stake_lei,result_status:upcoming?"PENDING":"UNVERIFIED"};});
  return reply({...meta,mode:"SHADOW_DIAGNOSTIC",diagnostic_notifications_enabled:true,points,paperTickets:points.map(p=>({...p,virtual_return_lei:Math.round(p.stake_lei*p.odds*100)/100,no_auto_bet:true})),performance:null,total:points.length});
 }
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
  pairs.push({fixture:b.fixture,kickoff_utc:b.kickoff_utc,sb_event_id:String(a.sb_event_id??a.event_id),betano_event_id:b.event_id,sb_rank:sbTop.indexOf(a)+1,betano_rank:b.rank,sb:{o1:aOdds[0],ox:aOdds[1],o2:aOdds[2],confirmed_utc:sbTime,captured_utc:a.current_utc,fresh:sbFresh},betano:{o1:bOdds[0],ox:bOdds[1],o2:bOdds[2],source_utc:b.current_utc,captured_utc:b.current_utc,confirmed_utc:b.observed_utc,region:"CZ",provider_live_verified:false},comparisons,comparison_state:"OBSERVED_VALUES_ONLY",both_fresh:false});
 }
 return reply({...meta,pairs,compare_state:pairs.length?"MATCHED_OBSERVED_VALUES":"NO_COMMON_TOP3",sb_top_count:sbTop.length,betano_top_count:top.length});
}
