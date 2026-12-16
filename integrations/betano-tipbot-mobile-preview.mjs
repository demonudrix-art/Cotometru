// Authenticated operational Betano CZ observations. Independent virtual alerts; no verified direct RO feed or wagers.
export async function tipbotPreview(req,env,auth){
 const reply=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
 const db=env.DB;
 const params=new URL(req.url).searchParams;
 const rawTime=v=>String(v||"").slice(0,19).replace("T"," ");
 const pref=id=>"cz-"+id;
 const scoreFields=s=>{if(!s)return {score_status:"UNVERIFIED",score_source:null};const now=Date.now();if(s.score_status==="LIVE"&&(!(now-Date.parse(s.score_utc)>=0)||now-Date.parse(s.score_utc)>120000))return {score_status:"UNVERIFIED",score_source:null};return {score_status:s.score_status,score_source:s.result_source,home_score:s.home_score,away_score:s.away_score,minute:s.minute,period:s.period,live_utc:s.score_utc,verified_winner:s.verified_winner,score_verified:s.score_status==="FINISHED"&&["1","X","2"].includes(s.verified_winner)};};
 const scoreByKey=new Map((await db.prepare("SELECT * FROM betano_tipbot_score_v1").all()).results.map(x=>[x.event_id+"|"+x.kickoff_utc,x]));
 const getScore=(id,kick)=>scoreFields(scoreByKey.get(String(id)+"|"+kick));
 if(params.get("view")==="history"){
  const id=params.get("event_id")||"";if(!/^cz-[0-9]{1,15}$/.test(id))return reply({error:"INVALID_EVENT"},400);
  const rows=(await db.prepare("SELECT * FROM betano_tipbot_shadow_quotes_v1 WHERE event_id=? ORDER BY received_utc,source_utc LIMIT 2000").bind(id.slice(3)).all()).results;
  if(!rows.length||new Set(rows.map(x=>x.kickoff_utc)).size!==1)return reply({error:"NOT_FOUND_OR_AMBIGUOUS"},404);
  const f=rows[0];
  const state=await db.prepare("SELECT last_seen_utc,source_utc,observations FROM betano_tipbot_shadow_state_v2 WHERE event_id=? AND kickoff_utc=?").bind(f.event_id,f.kickoff_utc).first();
  const checks=(await db.prepare("SELECT received_utc,source_utc,p1,px,p2 FROM betano_tipbot_observations_v5 WHERE event_id=? AND kickoff_utc=? ORDER BY received_utc LIMIT 3000").bind(f.event_id,f.kickoff_utc).all()).results;
  const changes=rows.map(x=>({source_time_raw:rawTime(x.source_utc),source_utc:x.source_utc,received_utc:x.received_utc,closed:0,o1:x.p1,ox:x.px,o2:x.p2,kind:"SOURCE_CAPTURE"}));
  const points=new Map();
  for(const x of checks)points.set(x.received_utc,{captured_utc:x.received_utc,source_utc:x.source_utc,p1:x.p1,px:x.px,p2:x.p2,kind:"RECONFIRMED"});
  for(const x of rows)points.set(x.received_utc,{captured_utc:x.received_utc,source_utc:x.source_utc,p1:x.p1,px:x.px,p2:x.p2,kind:"SOURCE_CAPTURE"});
  return reply({source:"TIPBOT",operator:"Betano",region:"CZ",fixture:{event_id:id,home:f.home,away:f.away,league:f.league,kickoff_raw:rawTime(f.kickoff_utc),kickoff_utc:f.kickoff_utc,...getScore(f.event_id,f.kickoff_utc)},rows:changes,snapshots:[...points.values()].sort((a,b)=>a.captured_utc.localeCompare(b.captured_utc)),observation_history:{source_captures:rows.length,reconfirmations:checks.length,total_accepted:state?.observations||0,last_seen_utc:state?.last_seen_utc||null,source_utc:state?.source_utc||null,axis:"RECEIVED_UTC",reconfirmation_interval_sec:60},provider_live_verified:false});
 }
 const poll=await db.prepare("SELECT * FROM betano_tipbot_shadow_poll_v2 WHERE id=1").first();
 const control=await db.prepare("SELECT enabled,activated_utc FROM betano_tipbot_operational_v1 WHERE id=1").first();
 const operational=control?.enabled===1;
 const active=poll?.status==="OK"&&Date.now()-Date.parse(poll.last_success_utc)>=0&&Date.now()-Date.parse(poll.last_success_utc)<=180000;
 const rows=active?(await db.prepare("SELECT * FROM betano_tipbot_detector_v1 WHERE observation_status='SEEN_RECENTLY' ORDER BY threshold_progress DESC,progress DESC,event_id LIMIT 300").all()).results:[];
 const ranked=rows.map((r,i)=>({event_id:pref(r.event_id),fixture:r.home+" · "+r.away,home:r.home,away:r.away,kickoff_utc:r.kickoff_utc,league:r.league,rank:i+1,o1:r.opening1,ox:r.openingx,o2:r.opening2,current1:r.p1,currentx:r.px,current2:r.p2,p1:r.p1,px:r.px,p2:r.p2,ranking_metric:"CURRENT_EXTREME_PROGRESS",origin_utc:r.origin_utc,current_utc:r.source_utc,observed_utc:r.last_seen_utc,last_received:r.last_seen_utc,last_change_observed_utc:r.last_change_observed_utc,threshold_progress:r.threshold_progress,progress:r.progress,reversed:!!r.reversed,drop_pct:r.drop_pct,rise_pct:r.rise_pct,extreme_shadow:!!r.extreme_shadow,operator:"Betano",region:"CZ",source:"TIPBOT",alert_eligible:false}));
 const top=ranked.slice(0,3);
 const scopes=await db.prepare("SELECT count(*) total,coalesce(sum(CASE WHEN last_success_utc IS NOT NULL THEN 1 ELSE 0 END),0) scanned FROM betano_tipbot_scope_v3 WHERE enabled=1").first();
 const meta={source:"TIPBOT",operator:"Betano",region:"CZ",mode:"current",feed_mode:operational?"OPERATIONAL_CZ":"SHADOW_DIAGNOSTIC",operational_active:operational&&active,operational_enabled:operational,activated_utc:control?.activated_utc||null,alerts_enabled:operational&&active,production_active:false,provider_live_verified:false,trial_active:false,active,last_success_utc:poll?.last_success_utc||null,last_received:poll?.last_success_utc||null,coverage:{eligible:ranked.length,ranked:ranked.length,reversed:ranked.filter(x=>x.reversed).length,competitions:scopes?.total||0,competitions_scanned:scopes?.scanned||0},rows:ranked,top3:top};
 if(params.get("view")==="overview"){
  const hits=(await db.prepare("SELECT * FROM betano_tipbot_paper_v1 ORDER BY detected_utc DESC LIMIT 200").all()).results;
  const now=Date.now();
  const points=hits.map(h=>{const hit=Date.parse(h.detected_utc),src=Date.parse(h.source_utc),ko=Date.parse(h.kickoff_utc),upcoming=ko>now;
   const score=getScore(h.event_id,h.kickoff_utc);const settled=score.score_verified===true;const result=settled?(score.verified_winner===h.selection?"WIN":"LOSS"):upcoming||score.score_status==="LIVE"||now-ko<=4*3600000?"PENDING":"UNVERIFIED";
   const notice=active&&upcoming&&now-hit>=0&&now-hit<=300000&&hit-src>=0&&hit-src<=300000&&(!operational||hit>=Date.parse(control.activated_utc));
   return {event_id:pref(h.event_id),fixture:h.home+" · "+h.away,kickoff_utc:h.kickoff_utc,detected_utc:h.detected_utc,received_utc:h.detected_utc,source_utc:h.source_utc,drop:h.drop_pct,rise:h.rise_pct,opening_1:h.opening1,opening_x:h.openingx,opening_2:h.opening2,p1:h.p1,px:h.px,p2:h.p2,status:settled?"VERIFICAT":score.score_status==="LIVE"?"ACTIV":"OBSERVAT",archive_only:settled||(!upcoming&&now-ko>4*3600000),alert_eligible:false,operational_notice_eligible:operational&&notice,diagnostic_notice_eligible:notice,source:"TIPBOT",region:"CZ",paper_only:true,selection:h.selection,odds:h.odds,stake_lei:h.stake_lei,...score,result_status:result,settled_virtual_return_lei:settled?(result==="WIN"?Math.round(h.stake_lei*h.odds*100)/100:0):null};});
  return reply({...meta,mode:operational?"OPERATIONAL_CZ":"SHADOW_DIAGNOSTIC",diagnostic_notifications_enabled:true,notification_channel:"BETANO_CZ_DEDICATED",virtual_stake_lei:40,points,paperTickets:points.map(p=>({...p,virtual_return_lei:Math.round(p.stake_lei*p.odds*100)/100,no_auto_bet:true})),performance:{total:points.length,wins:points.filter(p=>p.result_status==="WIN").length,losses:points.filter(p=>p.result_status==="LOSS").length,pending:points.filter(p=>p.result_status==="PENDING").length,verified:points.filter(p=>["WIN","LOSS"].includes(p.result_status)).length,unverified:points.filter(p=>p.result_status==="UNVERIFIED").length},total:points.length});
 }
 if(new URL(req.url).searchParams.get("compare")!=="1")return reply(meta);
 const s=await env.AUTH.fetch("https://ghost-equal-alert-v1.drix-beast-xray.workers.dev/api/mobile/cutremur-ranking?hours=6&mode=current",{headers:{Authorization:auth,Accept:"application/json"},redirect:"manual"});
 if(s.status!==200)return reply({...meta,compare_state:"SUPERBET_UNAVAILABLE",pairs:[]});
 const sb=await s.json();
 if(!Array.isArray(sb.rows))return reply({...meta,compare_state:"SUPERBET_UNAVAILABLE",pairs:[]});
 const norm=v=>String(v||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[^a-z0-9]+/g," ").trim();
 const split=v=>String(v||"").split(/\s*[·–—]\s*|\s+-\s+/);
 const sbTop=sb.rows.slice(0,3);
 const now=Date.now();
 const times=[...new Set([...top,...sbTop].map(r=>Date.parse(r.kickoff_utc)).filter(t=>Number.isFinite(t)&&t>now&&t<=now+172800000))];
 if(!active||!times.length)return reply({...meta,compare_state:active?"NO_COMMON_TOP3":"BETANO_OFFLINE",pairs:[],sb_top_count:sbTop.length,betano_top_count:top.length,common_top_count:0,comparison_count:0});
 // Exact normalized teams in the original order; verified fixture-specific alias only.
 const verifiedAliases={"93361:16263537":{home:"zaragoza",away:"fc barcelona",sbHome:"zaragoza",sbAway:"barcelona",homeId:"2105",awayId:"744",kickoff:"2026-12-15T20:00:00.000Z"}};
 const inTimes=times.map(()=>"?").join(",");
 const seconds=times.map(t=>new Date(t).toISOString().replace(".000Z","Z"));
 const iso=times.map(t=>new Date(t).toISOString());
 const marks=[...seconds,...iso].map(()=>"?").join(",");
 const catalog=(await env.SB_READ.prepare("SELECT event_id,fixture,kickoff_utc,home_team_id,away_team_id FROM event_catalog WHERE sport_id=5 AND kickoff_utc IN ("+marks+")").bind(...seconds,...iso).all()).results;
 const allSb=(await env.SB_READ.prepare("SELECT event_id,fixture,kickoff_utc,current1,currentx,current2,current_utc,confirmed_utc FROM sb_cutremur_rank_base_v3 WHERE kickoff_utc IN ("+marks+") AND julianday(kickoff_utc)>julianday('now')").bind(...seconds,...iso).all()).results;
 const allBt=(await db.prepare("SELECT * FROM betano_tipbot_detector_v1 WHERE observation_status='SEEN_RECENTLY' AND kickoff_utc IN ("+marks+")").bind(...seconds,...iso).all()).results;
 const allBtIdentity=(await db.prepare("SELECT event_id,home,away,kickoff_utc FROM betano_tipbot_shadow_state_v2 WHERE kickoff_utc IN ("+marks+")").bind(...seconds,...iso).all()).results;
 const sbRanks=new Map(sbTop.map((a,i)=>[String(a.sb_event_id??a.event_id),i+1]));
 const btRanks=new Map(top.map((b,i)=>[String(b.event_id).replace(/^cz-/,""),i+1]));
 const match=(b,a)=>{
  if(Date.parse(a.kickoff_utc)!==Date.parse(b.kickoff_utc))return false;
  const n=split(a.fixture);if(n.length!==2)return false;
  if(norm(n[0])===norm(b.home)&&norm(n[1])===norm(b.away))return true;
  const alias=verifiedAliases[String(b.event_id).replace(/^cz-/,"")+":"+String(a.event_id)];
  return !!alias&&Date.parse(alias.kickoff)===Date.parse(b.kickoff_utc)&&norm(b.home)===alias.home&&norm(b.away)===alias.away&&norm(n[0])===alias.sbHome&&norm(n[1])===alias.sbAway&&String(a.home_team_id)===alias.homeId&&String(a.away_team_id)===alias.awayId;
 };
 const pairs=[],seen=new Set();let ambiguous=0;
 for(const b of allBt){
  const bid=String(b.event_id),candidates=catalog.filter(a=>match(b,a));
  if(candidates.length!==1){if(candidates.length>1)ambiguous++;continue;}
  const identity=candidates[0],sid=String(identity.event_id),sr=sbRanks.get(sid)||0,br=btRanks.get(bid)||0;
  if(!sr&&!br)continue;
  const reverse=allBtIdentity.filter(x=>match(x,identity));
  if(reverse.length!==1){ambiguous++;continue;}
  const offers=allSb.filter(a=>String(a.event_id)===sid&&Date.parse(a.kickoff_utc)===Date.parse(b.kickoff_utc));
  if(offers.length!==1){if(offers.length>1)ambiguous++;continue;}
  const a=offers[0],sbTime=a.confirmed_utc,sbAge=now-Date.parse(sbTime),btAge=now-Date.parse(b.last_seen_utc);
  const aOdds=[a.current1,a.currentx,a.current2],bOdds=[b.p1,b.px,b.p2];
  if(![...aOdds,...bOdds].every(v=>typeof v==="number"&&Number.isFinite(v)&&v>1)||!(sbAge>=0&&sbAge<=180000&&btAge>=0&&btAge<=180000))continue;
  const key=sid+"|"+bid+"|"+Date.parse(b.kickoff_utc);if(seen.has(key))continue;seen.add(key);
  const both=!!sr&&!!br;
  pairs.push({fixture:b.home+" · "+b.away,kickoff_utc:b.kickoff_utc,sb_event_id:sid,betano_event_id:pref(bid),sb_rank:sr,betano_rank:br,common_top3:both,association_method:verifiedAliases[bid+":"+sid]?"VERIFIED_FIXTURE_ALIAS":"EXACT_ORDERED_TEAMS_AND_KICKOFF",match_scope:both?"BOTH_TOP3":sr?"SUPERBET_TOP3":"BETANO_TOP3",sb:{o1:aOdds[0],ox:aOdds[1],o2:aOdds[2],confirmed_utc:sbTime,captured_utc:a.current_utc,fresh:true},betano:{o1:bOdds[0],ox:bOdds[1],o2:bOdds[2],source_utc:b.source_utc,captured_utc:b.source_utc,confirmed_utc:b.last_seen_utc,region:"CZ",provider_live_verified:false},comparisons:["1","X","2"].map((selection,i)=>({selection,superbet:aOdds[i],betano:bOdds[i],higher_observed:aOdds[i]===bOdds[i]?"EQUAL":aOdds[i]>bOdds[i]?"SUPERBET":"BETANO_CZ"})),comparison_state:"OBSERVED_VALUES_ONLY",both_fresh:false});
 }
 pairs.sort((a,b)=>Number(b.common_top3)-Number(a.common_top3)||(a.betano_rank||99)-(b.betano_rank||99)||(a.sb_rank||99)-(b.sb_rank||99));
 return reply({...meta,pairs,comparison_mode:"BIDIRECTIONAL_TOP3_CATALOG",compare_state:pairs.length?"MATCHED_OBSERVED_VALUES":"NO_COMMON_TOP3",sb_top_count:sbTop.length,betano_top_count:top.length,common_top_count:pairs.filter(x=>x.common_top3).length,comparison_count:pairs.length,ambiguous_rejected:ambiguous});
}
