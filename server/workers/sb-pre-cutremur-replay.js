// Historical research only. No live alerts, betting instructions or writes.
export function analyzeReplay({match,quotes,news=[],cause=null,extreme=null}) {
  if(match?.event_status!=="FINISHED"||Number(match.verified)!==1) throw Error("FINISHED_VERIFIED_ONLY");
  const time=x=>typeof x==="string"&&x.length>0?Date.parse(x):NaN;
  const kickoff=time(match.kickoff_utc);
  const pts=quotes.filter(q=>Number.isFinite(time(q.captured_utc))&&time(q.captured_utc)<kickoff&&[q.p1,q.px,q.p2].every(x=>Number.isFinite(x)&&x>1)).sort((a,b)=>time(a.captured_utc)-time(b.captured_utc));
  const first=pts[0];
  if(!first||first.p1===first.p2)return {event_id:match.event_id,fixture:match.fixture,status:"INSUFFICIENT_BASELINE",timeline:[],news:[]};
  const side=first.p1>first.p2?"HOME":"AWAY", target=side==="HOME"?"p1":"p2", other=side==="HOME"?"p2":"p1";
  const opening=first[target], opposite=first[other], timeline=[];
  for(let i=0;i<pts.length;i++){
    const p=pts[i], t=time(p.captured_utc), drop=100*(1-p[target]/opening);
    const prev=pts[i-1], persistent=!!prev&&prev[target]<opening&&p[target]<=prev[target];
    const recent=pts.slice(0,i).filter(q=>t-time(q.captured_utc)<=15*60000);
    const earlier=recent[0], velocity=earlier?100*(earlier[target]-p[target])/opening:null;
    const divergence=p[other]>opposite;
    let zone=1;
    if(drop>=15&&divergence)zone=2;
    if(drop>=25&&divergence&&persistent)zone=3;
    if(drop>=40&&divergence&&persistent&&velocity!==null&&velocity>=3)zone=4;
    if(extreme&&time(extreme.detected_utc)<=t)zone=5;
    timeline.push({at:p.captured_utc,zone,p1:p.p1,px:p.px,p2:p.p2,drop_pct:Number(drop.toFixed(2)),velocity_15m_pp:velocity===null?null:Number(velocity.toFixed(2)),divergence});
  }
  const anomaly=timeline.find(p=>p.zone>=2)?.at??null;
  const cutoff=extreme?.detected_utc??anomaly;
  const associated=news.filter(n=>Number(n.event_id)===Number(match.event_id)&&typeof n.url==="string"&&/^https?:\/\//i.test(n.url)).map(n=>{
    const published=time(n.published_utc), seen=time(n.first_seen_utc), ref=time(cutoff);
    return {title:n.title,source:n.source,url:n.url,categories:n.categories,match_status:n.match_status,published_utc:n.published_utc,first_seen_utc:n.first_seen_utc,publication_relation:!Number.isFinite(published)||!Number.isFinite(ref)?"UNKNOWN":published<=ref?"BEFORE_OR_AT":"AFTER",known_at_reference:Number.isFinite(seen)&&Number.isFinite(published)&&Number.isFinite(ref)&&seen<=ref&&published<=ref,classification:["MANUAL_VERIFIED","RETROSPECTIVE_VERIFIED"].includes(n.match_status)?"VERIFIED_ASSOCIATION":"CANDIDATE_UNVERIFIED"};
  });
  const verifiedCause=cause&&cause.proof_kind==="OPERATOR_EXPLICIT"&&!cause.revoked_utc&&Number(cause.event_id)===Number(match.event_id)&&extreme&&time(cause.kickoff_utc)===kickoff&&time(cause.detected_utc)===time(extreme.detected_utc)&&time(cause.verified_utc)<kickoff&&typeof cause.source_url==="string"&&/^https?:\/\//i.test(cause.source_url)?{summary_ro:cause.summary_ro,source_url:cause.source_url}:null;
  return {event_id:match.event_id,fixture:match.fixture,status:"RETROSPECTIVE_ONLY",kickoff_utc:match.kickoff_utc,thresholds:"EXPERIMENTAL_V1",timeline,reference_utc:cutoff,news:associated,cause:verifiedCause??{summary_ro:"Motiv neconfirmat"},actual_extreme_utc:extreme?.detected_utc??null,news_limit:50};
}

export async function loadReplay(db,eventId){
 const id=Number(eventId);if(!Number.isSafeInteger(id)||id<=0)throw Error("INVALID_EVENT_ID");
 const match=await db.prepare("SELECT event_id,fixture,kickoff_utc,event_status,verified FROM match_results WHERE event_id=? AND event_status='FINISHED' AND verified=1").bind(id).first();
 if(!match)throw Error("FINISHED_VERIFIED_ONLY");
 const [quotes,news,cause,extreme]=await Promise.all([
 db.prepare("SELECT captured_utc,p1,px,p2 FROM quote_snapshots WHERE event_id=? AND captured_utc<? ORDER BY captured_utc LIMIT 1001").bind(id,match.kickoff_utc).all(),
 db.prepare("SELECT event_id,title,source,url,categories,match_status,published_utc,first_seen_utc FROM sb_news_items_v1 WHERE event_id=? ORDER BY first_seen_utc DESC LIMIT 50").bind(id).all(),
 db.prepare("SELECT event_id,proof_kind,verified_utc,revoked_utc,source_url,summary_ro,kickoff_utc,detected_utc FROM sb_cutremur_cause_proof_v1 WHERE event_id=?").bind(id).first(),
 db.prepare("SELECT detected_utc FROM sb_cutremur_extreme_v2 WHERE event_id=?").bind(id).first()
 ]);
 if(quotes.results.length>1000)throw Error("REPLAY_LIMIT_EXCEEDED");
 return analyzeReplay({match,quotes:quotes.results,news:news.results,cause,extreme});
}

export async function listReplays(db){
 const [extreme,recent]=await Promise.all([
 db.prepare("SELECT e.event_id,e.fixture,e.kickoff_utc,1 AS extreme FROM sb_cutremur_extreme_v2 e JOIN match_results r USING(event_id) WHERE r.verified=1 AND r.event_status='FINISHED' ORDER BY e.kickoff_utc DESC LIMIT 20").all(),
 db.prepare("SELECT r.event_id,r.fixture,r.kickoff_utc,0 AS extreme FROM (SELECT event_id,fixture,kickoff_utc FROM match_results WHERE event_status='FINISHED' AND verified=1 ORDER BY kickoff_utc DESC LIMIT 120) r JOIN event_catalog c ON c.event_id=r.event_id AND c.sport_id=5 WHERE EXISTS(SELECT 1 FROM quote_snapshots q WHERE q.event_id=r.event_id AND q.captured_utc<r.kickoff_utc) AND NOT EXISTS(SELECT 1 FROM sb_cutremur_extreme_v2 e WHERE e.event_id=r.event_id) ORDER BY r.kickoff_utc DESC LIMIT 20").all()
 ]);
 return {extreme:extreme.results||[],comparison:recent.results||[],scope:"FINISHED_VERIFIED_ONLY",sample:"Recent archive selection; not a statistical validation cohort"};
}
