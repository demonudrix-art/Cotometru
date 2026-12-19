CREATE VIEW IF NOT EXISTS direct_unarchived_push_reference_v1 AS WITH p AS MATERIALIZED (SELECT r.*,max(r.seed_ms,coalesce((SELECT max(a.observed_ms) FROM direct_provider_observation_archive_v2 a WHERE a.source=r.source AND a.observed_ms BETWEEN max(r.seed_ms,r.received_ms-360000) AND r.received_ms AND EXISTS(SELECT 1 FROM json_each(a.observed_keys_json) k WHERE json_extract(k.value,'$[0]')=r.event_id AND json_extract(k.value,'$[1]')=r.market_id AND json_extract(k.value,'$[2]')=r.kickoff_raw) AND (SELECT count(*) FROM json_each(a.observed_keys_json) k WHERE json_extract(k.value,'$[0]')=r.event_id)=1),r.seed_ms)) reference_observed_ms FROM direct_provider_push_reference_v4 r WHERE NOT EXISTS(SELECT 1 FROM direct_provider_local_push_archive_v2 a WHERE a.source=r.source AND a.run_id=r.run_id AND a.frame_no=r.frame_no AND a.event_id=r.event_id AND a.market_id=r.market_id)) SELECT *,CASE WHEN local_reference_state NOT IN('FRESH_LOCAL_REFERENCE','LOCAL_REFERENCE_OLDER_THAN_6M','REST_REQUIRED_AFTER_CLEAR') THEN local_reference_state WHEN source='ELITBET' AND EXISTS(SELECT 1 FROM direct_market_clear_history_v1 b WHERE b.source=p.source AND b.received_ms BETWEEN reference_observed_ms AND p.received_ms) THEN 'REST_REQUIRED_AFTER_CLEAR' WHEN received_ms-reference_observed_ms>360000 THEN 'LOCAL_REFERENCE_OLDER_THAN_6M' ELSE 'FRESH_LOCAL_REFERENCE' END local_reference_state_v3 FROM p;

CREATE VIEW IF NOT EXISTS direct_unarchived_complete_push_v1 AS WITH f AS(SELECT source,run_id,frame_no,event_id,market_id,received_ms,kickoff_raw,seed_ms,home,away,candidate_utc_ms,time_proof,count(*) n,count(DISTINCT local_outcome) outcomes,count(DISTINCT provider_version) versions,min(kind) kind_min,max(kind) kind_max,max(CASE WHEN local_outcome=1 THEN price END) n1,max(CASE WHEN local_outcome=2 THEN price END) nx,max(CASE WHEN local_outcome=3 THEN price END) n2,max(CASE WHEN local_outcome=1 THEN old_price END) old1,max(CASE WHEN local_outcome=2 THEN old_price END) oldx,max(CASE WHEN local_outcome=3 THEN old_price END) old2,max(CASE WHEN kind=24 AND local_outcome=0 THEN json_extract(payload_json,'$.odds[0]') END) f1,max(CASE WHEN kind=24 AND local_outcome=0 THEN json_extract(payload_json,'$.odds[1]') END) fx,max(CASE WHEN kind=24 AND local_outcome=0 THEN json_extract(payload_json,'$.odds[2]') END) f2,min(seed1) seed1,min(seedx) seedx,min(seed2) seed2 FROM direct_unarchived_push_reference_v1 WHERE local_reference_state_v3='FRESH_LOCAL_REFERENCE' AND frame_no IS NOT NULL GROUP BY source,run_id,frame_no,event_id,market_id,received_ms,kickoff_raw,seed_ms,home,away,candidate_utc_ms,time_proof HAVING (source='NESINE' AND kind_min=24 AND kind_max=24 AND n=1 AND outcomes=1 AND max(local_outcome)=0) OR (source='NESINE' AND kind_min=22 AND kind_max=22 AND n=3 AND outcomes=3 AND versions=3 AND old1=seed1 AND oldx=seedx AND old2=seed2) OR (source='ELITBET' AND n=3 AND outcomes=3)), g AS(SELECT *,CASE WHEN kind_min=24 THEN f1 ELSE n1 END p1,CASE WHEN kind_min=24 THEN fx ELSE nx END px,CASE WHEN kind_min=24 THEN f2 ELSE n2 END p2 FROM f) SELECT source,run_id,frame_no,event_id,market_id,received_ms,kickoff_raw,seed_ms,home,away,candidate_utc_ms,time_proof,p1,px,p2,CASE WHEN source='ELITBET' THEN 'LOCAL_SSE_COMPLETE_FRAME' WHEN kind_min=24 THEN 'LOCAL_WS_FULL_SNAPSHOT' ELSE 'LOCAL_WS_DELTA_WITH_EXACT_OLD_VALUES' END evidence,0 alert_eligible FROM g WHERE typeof(p1) IN('integer','real') AND typeof(px) IN('integer','real') AND typeof(p2) IN('integer','real') AND min(p1,px,p2)>1 AND max(p1,px,p2)<=1000 AND n=(SELECT count(*) FROM (SELECT z.ordinal FROM direct_nesine_ws_raw_v1 z WHERE g.source='NESINE' AND z.run_id=g.run_id AND z.frame_no=g.frame_no AND z.event_id=g.event_id AND z.market_id=g.market_id UNION ALL SELECT z.ordinal FROM direct_elitbet_sse_raw_v2 z WHERE g.source='ELITBET' AND z.run_id=g.run_id AND z.frame_no=g.frame_no AND z.event_id=g.event_id AND z.market_id=g.market_id));

CREATE VIEW IF NOT EXISTS direct_unarchived_frame_audit_v1 AS WITH clock AS MATERIALIZED(SELECT unixepoch()*1000 now_ms),
 health AS MATERIALIZED(
 SELECT 'NESINE' source,run_id,checked_ms,status,detail_json FROM direct_nesine_push_health_v1
 UNION ALL SELECT 'ELITBET',run_id,checked_ms,status,detail_json FROM direct_elitbet_push_health_v1
 ),
 seeds AS MATERIALIZED(
 SELECT r.source,r.event_id,r.market_id,r.kickoff_ms,r.sb_event_id,r.home,r.away,r.baseline_ms,r.observed_ms,r.changed_ms,r.payload_json,h.run_id,
 json_extract(r.payload_json,'$.odds[0]') s1,json_extract(r.payload_json,'$.odds[1]') sx,json_extract(r.payload_json,'$.odds[2]') s2,
 json_extract(r.payload_json,'$.first_odds[0]') first1,json_extract(r.payload_json,'$.first_odds[1]') firstx,json_extract(r.payload_json,'$.first_odds[2]') first2
 FROM direct_rest_current_v1 r JOIN health h USING(source) JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_access_guard_v1 g USING(source) CROSS JOIN clock t
 WHERE r.kickoff_ms>t.now_ms AND r.kickoff_ms<=t.now_ms+172800000 AND r.observed_ms BETWEEN t.now_ms-360000 AND t.now_ms+5000 AND h.status='HYBRID_CONNECTED' AND h.checked_ms BETWEEN t.now_ms-45000 AND t.now_ms+5000 AND r.observed_ms>=json_extract(h.detail_json,'$.sessionStartMs') AND json_extract(h.detail_json,'$.lastFrameMs')>=t.now_ms-45000 AND json_extract(h.detail_json,'$.handshake')=1 AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND c.requested=1 AND g.status='OPEN'
 AND (r.source<>'ELITBET' OR NOT EXISTS(SELECT 1 FROM direct_market_clear_guard_v1 b WHERE b.source=r.source AND b.received_ms>=r.observed_ms))
 AND ((r.source='NESINE' AND json_extract(h.detail_json,'$.subscribed')=1 AND json_extract(h.detail_json,'$.versionConflicts')=0) OR (r.source='ELITBET' AND json_extract(h.detail_json,'$.subscriptions."1"')='ACK' AND json_extract(h.detail_json,'$.subscriptions."2"')='ACK' AND json_extract(h.detail_json,'$.auditVersion')>=3 AND json_extract(h.detail_json,'$.auditErrors')=0 AND json_extract(h.detail_json,'$.auditDropped')=0))
 ),

 ntarget AS MATERIALIZED(
 SELECT DISTINCT a.event_id,a.market_id,a.kickoff_ms,p.received_ms target_ms
 FROM seeds a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms WHERE a.source='NESINE' AND NOT EXISTS(SELECT 1 FROM direct_seismic_frame_audit_v1 z WHERE z.source=a.source AND z.event_id=a.event_id AND z.market_id=a.market_id AND z.kickoff_ms=a.kickoff_ms AND z.frame_key='WS:'||p.received_ms)
 ),
 na AS MATERIALIZED(
 SELECT a.*,t.target_ms,p.received_ms full_ms,
 coalesce(json_extract(p.payload_json,'$.odds[0]'),a.s1) b1,coalesce(json_extract(p.payload_json,'$.odds[1]'),a.sx) bx,coalesce(json_extract(p.payload_json,'$.odds[2]'),a.s2) b2,
 coalesce(p.received_ms,a.observed_ms) anchor_ms
 FROM seeds a JOIN ntarget t USING(event_id,market_id,kickoff_ms)
 LEFT JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=24 AND p.outcome=0 AND p.provider_version=(SELECT z.provider_version FROM direct_nesine_push_samples_v1 z WHERE z.event_id=a.event_id AND z.market_id=a.market_id AND z.kickoff_ms=a.kickoff_ms AND z.kind=24 AND z.outcome=0 AND z.received_ms>a.observed_ms AND z.received_ms<=t.target_ms ORDER BY z.received_ms DESC,z.provider_version DESC LIMIT 1)
 WHERE a.source='NESINE'
 ),
 nd AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,a.target_ms,p.outcome,p.received_ms,p.provider_version,
 json_extract(p.payload_json,'$.price') price,json_extract(p.payload_json,'$.old') old,
 coalesce(lag(json_extract(p.payload_json,'$.price')) OVER w,CASE p.outcome WHEN 1 THEN a.b1 WHEN 2 THEN a.bx ELSE a.b2 END) expected,
 lag(p.provider_version) OVER w prev_version,
 row_number() OVER(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms DESC,p.provider_version DESC) last_rank
 FROM na a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=22 AND p.outcome BETWEEN 1 AND 3 AND p.received_ms>a.anchor_ms AND p.received_ms<=a.target_ms
 WINDOW w AS(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms,p.provider_version)
 ),
 nr AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.price END),a.b1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.price END),a.bx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.price END),a.b2) p2,
 a.target_ms received_ms,'WS:'||a.target_ms frame_key,
 CASE WHEN a.target_ms=a.full_ms THEN 'WS_FULL_SNAPSHOT' ELSE 'WS_TIMESTAMP_PREFIX' END evidence,
 count(d.outcome) patch_count,
 coalesce(sum(CASE WHEN d.outcome IS NOT NULL AND (d.expected IS NULL OR d.old IS NULL OR abs(d.old-d.expected)>0.000001 OR (d.prev_version IS NOT NULL AND d.provider_version<=d.prev_version)) THEN 1 ELSE 0 END),0) conflicts
 FROM na a LEFT JOIN nd d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms AND d.target_ms=a.target_ms
 WHERE a.full_ms IS NULL OR NOT EXISTS(SELECT 1 FROM direct_nesine_push_samples_v1 x WHERE x.event_id=a.event_id AND x.market_id=a.market_id AND x.kickoff_ms=a.kickoff_ms AND x.kind=22 AND x.received_ms=a.full_ms)
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,a.target_ms HAVING count(d.outcome)>0 OR a.full_ms IS NOT NULL
 ),
 em AS MATERIALIZED(
 SELECT s.*,json_extract(c.payload_json,'$.selectionIds."1"') id1,json_extract(c.payload_json,'$.selectionIds.X') idx,json_extract(c.payload_json,'$.selectionIds."2"') id2
 FROM seeds s JOIN direct_collection_changes_v1 c ON c.source=s.source AND c.event_id=s.event_id AND c.market_id=s.market_id AND c.kickoff_raw=json_extract(s.payload_json,'$.kickoff_raw') AND c.received_ms=s.changed_ms
 WHERE s.source='ELITBET' AND json_extract(c.payload_json,'$.status')='CANDIDATE' AND json_extract(c.payload_json,'$.marketKind')='FT_1X2' AND json_extract(c.payload_json,'$.home')=s.home AND json_extract(c.payload_json,'$.away')=s.away AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds.X') AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds."2"') AND json_extract(c.payload_json,'$.selectionIds.X')<>json_extract(c.payload_json,'$.selectionIds."2"')
 AND (SELECT count(*) FROM direct_rest_current_v1 z WHERE z.source=s.source AND z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms>s.observed_ms)=1
 ),
 et AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms target_ms,max(p.ordinal) last_ordinal
 FROM em a JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms
 WHERE NOT EXISTS(SELECT 1 FROM direct_seismic_frame_audit_v1 z WHERE z.source=a.source AND z.event_id=a.event_id AND z.market_id=a.market_id AND z.kickoff_ms=a.kickoff_ms AND z.frame_key='SSE:'||a.run_id||':'||p.frame_no)
 GROUP BY a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms
 ),
 ed AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,t.frame_no target_frame,t.target_ms,p.selection_id,p.push_price,
 CASE p.selection_id WHEN a.id1 THEN 1 WHEN a.idx THEN 2 WHEN a.id2 THEN 3 ELSE 0 END outcome,
 row_number() OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.selection_id ORDER BY p.ordinal DESC) last_rank,
 count(*) OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.frame_no,p.selection_id) same_frame_count
 FROM em a JOIN et t ON t.event_id=a.event_id AND t.market_id=a.market_id AND t.kickoff_ms=a.kickoff_ms AND t.run_id=a.run_id
 JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<=t.target_ms AND p.ordinal<=t.last_ordinal
 ),
 er AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.push_price END),a.s1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.push_price END),a.sx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.push_price END),a.s2) p2,
 d.target_ms received_ms,'SSE:'||a.run_id||':'||d.target_frame frame_key,'SSE_FRAME_PREFIX' evidence,count(*) patch_count,
 sum(CASE WHEN d.outcome=0 OR d.same_frame_count<>1 THEN 1 ELSE 0 END) conflicts
 FROM em a JOIN ed d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,d.target_frame,d.target_ms
 ),
 allrows AS MATERIALIZED(SELECT * FROM nr UNION ALL SELECT * FROM er),
 metrics AS MATERIALIZED(
 SELECT *,CASE WHEN first1>first2 THEN 'HOME' WHEN first2>first1 THEN 'AWAY' END side,
 CASE WHEN first1>first2 THEN 100.0*(1-p1/first1) WHEN first2>first1 THEN 100.0*(1-p2/first2) ELSE 0 END drop_pct,
 CASE WHEN first1>first2 THEN 100.0*(p2/first2-1) WHEN first2>first1 THEN 100.0*(p1/first1-1) ELSE 0 END rise_pct,
 CASE WHEN first1>first2 AND p1<p2 OR first2>first1 AND p2<p1 THEN 1 ELSE 0 END inverted
 FROM allrows CROSS JOIN clock WHERE conflicts=0 AND received_ms BETWEEN seed_ms AND now_ms+5000 AND received_ms<kickoff_ms AND p1>1 AND p1<=1000 AND px>1 AND px<=1000 AND p2>1 AND p2<=1000 AND first1>1 AND first1<=1000 AND firstx>1 AND firstx<=1000 AND first2>1 AND first2<=1000
 )
 SELECT source,event_id,market_id,kickoff_ms,sb_event_id,home,away,baseline_ms,seed_ms,received_ms,frame_key,evidence,patch_count,json_array(first1,firstx,first2) first_odds_json,json_array(p1,px,p2) odds_json,side,drop_pct,rise_pct,inverted,CASE WHEN inverted=1 AND ((side='HOME' AND p1<=first1*0.5 AND p2>=first2*2) OR (side='AWAY' AND p2<=first2*0.5 AND p1>=first1*2)) THEN 1 ELSE 0 END extreme FROM metrics;

CREATE VIEW IF NOT EXISTS direct_nesine_archive_state_v1 AS
WITH clock AS MATERIALIZED(SELECT unixepoch()*1000 now_ms),
 health AS MATERIALIZED(
 SELECT 'NESINE' source,run_id,checked_ms,status,detail_json FROM direct_nesine_push_health_v1
 UNION ALL SELECT 'ELITBET',run_id,checked_ms,status,detail_json FROM direct_elitbet_push_health_v1
 ),
 seeds AS MATERIALIZED(
 SELECT r.source,r.event_id,r.market_id,r.kickoff_ms,r.sb_event_id,r.home,r.away,r.baseline_ms,r.observed_ms,r.changed_ms,r.payload_json,h.run_id,
 json_extract(r.payload_json,'$.odds[0]') s1,json_extract(r.payload_json,'$.odds[1]') sx,json_extract(r.payload_json,'$.odds[2]') s2,
 json_extract(r.payload_json,'$.first_odds[0]') first1,json_extract(r.payload_json,'$.first_odds[1]') firstx,json_extract(r.payload_json,'$.first_odds[2]') first2
 FROM direct_rest_current_v1 r JOIN health h USING(source) JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_access_guard_v1 g USING(source) CROSS JOIN clock t
 WHERE r.source='NESINE' AND r.kickoff_ms>t.now_ms AND r.kickoff_ms<=t.now_ms+172800000 AND r.observed_ms BETWEEN t.now_ms-360000 AND t.now_ms+5000 AND h.status='HYBRID_CONNECTED' AND h.checked_ms BETWEEN t.now_ms-45000 AND t.now_ms+5000 AND r.observed_ms>=json_extract(h.detail_json,'$.sessionStartMs') AND json_extract(h.detail_json,'$.lastFrameMs')>=t.now_ms-45000 AND json_extract(h.detail_json,'$.handshake')=1 AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND c.requested=1 AND g.status='OPEN'
 AND (r.source<>'ELITBET' OR NOT EXISTS(SELECT 1 FROM direct_market_clear_guard_v1 b WHERE b.source=r.source AND b.received_ms>=r.observed_ms))
 AND ((r.source='NESINE' AND json_extract(h.detail_json,'$.subscribed')=1 AND json_extract(h.detail_json,'$.versionConflicts')=0) OR (r.source='ELITBET' AND json_extract(h.detail_json,'$.subscriptions."1"')='ACK' AND json_extract(h.detail_json,'$.subscriptions."2"')='ACK' AND json_extract(h.detail_json,'$.auditVersion')>=3 AND json_extract(h.detail_json,'$.auditErrors')=0 AND json_extract(h.detail_json,'$.auditDropped')=0))
 ),
 nanchor AS MATERIALIZED(
 SELECT s.*,p.received_ms full_ms,
 coalesce(json_extract(p.payload_json,'$.odds[0]'),s.s1) b1,coalesce(json_extract(p.payload_json,'$.odds[1]'),s.sx) bx,coalesce(json_extract(p.payload_json,'$.odds[2]'),s.s2) b2,
 coalesce(p.received_ms,s.observed_ms) anchor_ms
 FROM seeds s LEFT JOIN direct_nesine_push_samples_v1 p ON p.event_id=s.event_id AND p.market_id=s.market_id AND p.kickoff_ms=s.kickoff_ms AND p.kind=24 AND p.outcome=0 AND p.received_ms>s.observed_ms AND p.received_ms<s.kickoff_ms AND p.provider_version=(SELECT z.provider_version FROM direct_nesine_push_samples_v1 z WHERE z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms=s.kickoff_ms AND z.kind=24 AND z.outcome=0 AND z.received_ms>s.observed_ms AND z.received_ms<s.kickoff_ms ORDER BY z.received_ms DESC,z.provider_version DESC LIMIT 1)
 WHERE s.source='NESINE'
 ),
 ndelta AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.outcome,p.received_ms,p.provider_version,
 json_extract(p.payload_json,'$.price') price,json_extract(p.payload_json,'$.old') old,
 coalesce(lag(json_extract(p.payload_json,'$.price')) OVER w,CASE p.outcome WHEN 1 THEN a.b1 WHEN 2 THEN a.bx ELSE a.b2 END) expected,
 lag(p.provider_version) OVER w prev_version,
 row_number() OVER(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,p.outcome ORDER BY p.received_ms DESC,p.provider_version DESC) last_rank
 FROM nanchor a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=22 AND p.outcome BETWEEN 1 AND 3 AND p.received_ms>a.anchor_ms AND p.received_ms<a.kickoff_ms
 WINDOW w AS(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,p.outcome ORDER BY p.received_ms,p.provider_version)
 ),
 nresolved AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.price END),a.b1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.price END),a.bx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.price END),a.b2) p2,
 max(a.anchor_ms,coalesce(max(d.received_ms),0)) received_ms,count(d.outcome) patch_count,
 'WS_STATEFUL' transport,coalesce(sum(CASE WHEN d.outcome IS NOT NULL AND (d.expected IS NULL OR d.old IS NULL OR abs(d.old-d.expected)>0.000001 OR (d.prev_version IS NOT NULL AND d.provider_version<=d.prev_version)) THEN 1 ELSE 0 END),0) conflicts
 FROM nanchor a LEFT JOIN ndelta d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 WHERE a.full_ms IS NULL OR NOT EXISTS(SELECT 1 FROM direct_nesine_push_samples_v1 x WHERE x.event_id=a.event_id AND x.market_id=a.market_id AND x.kickoff_ms=a.kickoff_ms AND x.kind=22 AND x.received_ms=a.full_ms)
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms
 HAVING (count(d.outcome)>0 OR a.full_ms IS NOT NULL)
 ),
 emap AS MATERIALIZED(
 SELECT s.*,json_extract(c.payload_json,'$.selectionIds."1"') id1,json_extract(c.payload_json,'$.selectionIds.X') idx,json_extract(c.payload_json,'$.selectionIds."2"') id2
 FROM seeds s JOIN direct_collection_changes_v1 c ON c.source=s.source AND c.event_id=s.event_id AND c.market_id=s.market_id AND c.kickoff_raw=json_extract(s.payload_json,'$.kickoff_raw') AND c.received_ms=s.changed_ms
 WHERE s.source='ELITBET' AND json_extract(c.payload_json,'$.status')='CANDIDATE' AND json_extract(c.payload_json,'$.marketKind')='FT_1X2' AND json_extract(c.payload_json,'$.home')=s.home AND json_extract(c.payload_json,'$.away')=s.away AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds.X') AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds."2"') AND json_extract(c.payload_json,'$.selectionIds.X')<>json_extract(c.payload_json,'$.selectionIds."2"')
 AND (SELECT count(*) FROM direct_rest_current_v1 z WHERE z.source=s.source AND z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms>s.observed_ms)=1
 ),
 edelta AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.received_ms,p.ordinal,p.frame_no,p.selection_id,p.push_price,
 CASE p.selection_id WHEN a.id1 THEN 1 WHEN a.idx THEN 2 WHEN a.id2 THEN 3 ELSE 0 END outcome,
 row_number() OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,p.selection_id ORDER BY p.ordinal DESC) last_rank,
 count(*) OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,p.frame_no,p.selection_id) same_frame_count
 FROM emap a JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms
 ),
 eresolved AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.push_price END),a.s1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.push_price END),a.sx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.push_price END),a.s2) p2,
 max(d.received_ms) received_ms,count(*) patch_count,'SSE_STATEFUL' transport,
 sum(CASE WHEN d.outcome=0 OR d.same_frame_count<>1 THEN 1 ELSE 0 END) conflicts
 FROM emap a JOIN edelta d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms
 ),
 valid AS MATERIALIZED(
 SELECT * FROM nresolved UNION ALL SELECT * FROM eresolved
 ),
 metrics AS MATERIALIZED(
 SELECT v.*,CASE WHEN first1>first2 THEN 'HOME' WHEN first2>first1 THEN 'AWAY' END side,
 CASE WHEN first1>first2 THEN 100.0*(1-p1/first1) WHEN first2>first1 THEN 100.0*(1-p2/first2) ELSE 0 END drop_pct,
 CASE WHEN first1>first2 THEN 100.0*(p2/first2-1) WHEN first2>first1 THEN 100.0*(p1/first1-1) ELSE 0 END rise_pct,
 CASE WHEN first1>first2 AND p1<p2 OR first2>first1 AND p2<p1 THEN 1 ELSE 0 END inverted
 FROM valid v CROSS JOIN clock t WHERE conflicts=0 AND received_ms BETWEEN observed_ms AND t.now_ms+5000 AND received_ms<kickoff_ms AND p1 BETWEEN 1.000001 AND 1000 AND px BETWEEN 1.000001 AND 1000 AND p2 BETWEEN 1.000001 AND 1000 AND first1>1 AND firstx>1 AND first2>1
 )
 SELECT *,max(0,min(100,drop_pct*2,rise_pct)) progress,CASE WHEN drop_pct>=50 AND rise_pct>=100 AND inverted=1 THEN 1 ELSE 0 END extreme_candidate,'PUSH_PROVISIONAL' validation_state,0 notification_eligible FROM metrics;

CREATE VIEW IF NOT EXISTS direct_elitbet_archive_state_v1 AS
WITH clock AS MATERIALIZED(SELECT unixepoch()*1000 now_ms),
 health AS MATERIALIZED(
 SELECT 'NESINE' source,run_id,checked_ms,status,detail_json FROM direct_nesine_push_health_v1
 UNION ALL SELECT 'ELITBET',run_id,checked_ms,status,detail_json FROM direct_elitbet_push_health_v1
 ),
 seeds AS MATERIALIZED(
 SELECT r.source,r.event_id,r.market_id,r.kickoff_ms,r.sb_event_id,r.home,r.away,r.baseline_ms,r.observed_ms,r.changed_ms,r.payload_json,h.run_id,
 json_extract(r.payload_json,'$.odds[0]') s1,json_extract(r.payload_json,'$.odds[1]') sx,json_extract(r.payload_json,'$.odds[2]') s2,
 json_extract(r.payload_json,'$.first_odds[0]') first1,json_extract(r.payload_json,'$.first_odds[1]') firstx,json_extract(r.payload_json,'$.first_odds[2]') first2
 FROM direct_rest_current_v1 r JOIN health h USING(source) JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_access_guard_v1 g USING(source) CROSS JOIN clock t
 WHERE r.source='ELITBET' AND r.kickoff_ms>t.now_ms AND r.kickoff_ms<=t.now_ms+172800000 AND r.observed_ms BETWEEN t.now_ms-360000 AND t.now_ms+5000 AND h.status='HYBRID_CONNECTED' AND h.checked_ms BETWEEN t.now_ms-45000 AND t.now_ms+5000 AND r.observed_ms>=json_extract(h.detail_json,'$.sessionStartMs') AND json_extract(h.detail_json,'$.lastFrameMs')>=t.now_ms-45000 AND json_extract(h.detail_json,'$.handshake')=1 AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND c.requested=1 AND g.status='OPEN'
 AND (r.source<>'ELITBET' OR NOT EXISTS(SELECT 1 FROM direct_market_clear_guard_v1 b WHERE b.source=r.source AND b.received_ms>=r.observed_ms))
 AND ((r.source='NESINE' AND json_extract(h.detail_json,'$.subscribed')=1 AND json_extract(h.detail_json,'$.versionConflicts')=0) OR (r.source='ELITBET' AND json_extract(h.detail_json,'$.subscriptions."1"')='ACK' AND json_extract(h.detail_json,'$.subscriptions."2"')='ACK' AND json_extract(h.detail_json,'$.auditVersion')>=3 AND json_extract(h.detail_json,'$.auditErrors')=0 AND json_extract(h.detail_json,'$.auditDropped')=0))
 ),
 nanchor AS MATERIALIZED(
 SELECT s.*,p.received_ms full_ms,
 coalesce(json_extract(p.payload_json,'$.odds[0]'),s.s1) b1,coalesce(json_extract(p.payload_json,'$.odds[1]'),s.sx) bx,coalesce(json_extract(p.payload_json,'$.odds[2]'),s.s2) b2,
 coalesce(p.received_ms,s.observed_ms) anchor_ms
 FROM seeds s LEFT JOIN direct_nesine_push_samples_v1 p ON p.event_id=s.event_id AND p.market_id=s.market_id AND p.kickoff_ms=s.kickoff_ms AND p.kind=24 AND p.outcome=0 AND p.received_ms>s.observed_ms AND p.received_ms<s.kickoff_ms AND p.provider_version=(SELECT z.provider_version FROM direct_nesine_push_samples_v1 z WHERE z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms=s.kickoff_ms AND z.kind=24 AND z.outcome=0 AND z.received_ms>s.observed_ms AND z.received_ms<s.kickoff_ms ORDER BY z.received_ms DESC,z.provider_version DESC LIMIT 1)
 WHERE s.source='NESINE'
 ),
 ndelta AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.outcome,p.received_ms,p.provider_version,
 json_extract(p.payload_json,'$.price') price,json_extract(p.payload_json,'$.old') old,
 coalesce(lag(json_extract(p.payload_json,'$.price')) OVER w,CASE p.outcome WHEN 1 THEN a.b1 WHEN 2 THEN a.bx ELSE a.b2 END) expected,
 lag(p.provider_version) OVER w prev_version,
 row_number() OVER(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,p.outcome ORDER BY p.received_ms DESC,p.provider_version DESC) last_rank
 FROM nanchor a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=22 AND p.outcome BETWEEN 1 AND 3 AND p.received_ms>a.anchor_ms AND p.received_ms<a.kickoff_ms
 WINDOW w AS(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,p.outcome ORDER BY p.received_ms,p.provider_version)
 ),
 nresolved AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.price END),a.b1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.price END),a.bx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.price END),a.b2) p2,
 max(a.anchor_ms,coalesce(max(d.received_ms),0)) received_ms,count(d.outcome) patch_count,
 'WS_STATEFUL' transport,coalesce(sum(CASE WHEN d.outcome IS NOT NULL AND (d.expected IS NULL OR d.old IS NULL OR abs(d.old-d.expected)>0.000001 OR (d.prev_version IS NOT NULL AND d.provider_version<=d.prev_version)) THEN 1 ELSE 0 END),0) conflicts
 FROM nanchor a LEFT JOIN ndelta d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 WHERE a.full_ms IS NULL OR NOT EXISTS(SELECT 1 FROM direct_nesine_push_samples_v1 x WHERE x.event_id=a.event_id AND x.market_id=a.market_id AND x.kickoff_ms=a.kickoff_ms AND x.kind=22 AND x.received_ms=a.full_ms)
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms
 HAVING (count(d.outcome)>0 OR a.full_ms IS NOT NULL)
 ),
 emap AS MATERIALIZED(
 SELECT s.*,json_extract(c.payload_json,'$.selectionIds."1"') id1,json_extract(c.payload_json,'$.selectionIds.X') idx,json_extract(c.payload_json,'$.selectionIds."2"') id2
 FROM seeds s JOIN direct_collection_changes_v1 c ON c.source=s.source AND c.event_id=s.event_id AND c.market_id=s.market_id AND c.kickoff_raw=json_extract(s.payload_json,'$.kickoff_raw') AND c.received_ms=s.changed_ms
 WHERE s.source='ELITBET' AND json_extract(c.payload_json,'$.status')='CANDIDATE' AND json_extract(c.payload_json,'$.marketKind')='FT_1X2' AND json_extract(c.payload_json,'$.home')=s.home AND json_extract(c.payload_json,'$.away')=s.away AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds.X') AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds."2"') AND json_extract(c.payload_json,'$.selectionIds.X')<>json_extract(c.payload_json,'$.selectionIds."2"')
 AND (SELECT count(*) FROM direct_rest_current_v1 z WHERE z.source=s.source AND z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms>s.observed_ms)=1
 ),
 edelta AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.received_ms,p.ordinal,p.frame_no,p.selection_id,p.push_price,
 CASE p.selection_id WHEN a.id1 THEN 1 WHEN a.idx THEN 2 WHEN a.id2 THEN 3 ELSE 0 END outcome,
 row_number() OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,p.selection_id ORDER BY p.ordinal DESC) last_rank,
 count(*) OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,p.frame_no,p.selection_id) same_frame_count
 FROM emap a JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms
 ),
 eresolved AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.push_price END),a.s1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.push_price END),a.sx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.push_price END),a.s2) p2,
 max(d.received_ms) received_ms,count(*) patch_count,'SSE_STATEFUL' transport,
 sum(CASE WHEN d.outcome=0 OR d.same_frame_count<>1 THEN 1 ELSE 0 END) conflicts
 FROM emap a JOIN edelta d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms
 ),
 valid AS MATERIALIZED(
 SELECT * FROM nresolved UNION ALL SELECT * FROM eresolved
 ),
 metrics AS MATERIALIZED(
 SELECT v.*,CASE WHEN first1>first2 THEN 'HOME' WHEN first2>first1 THEN 'AWAY' END side,
 CASE WHEN first1>first2 THEN 100.0*(1-p1/first1) WHEN first2>first1 THEN 100.0*(1-p2/first2) ELSE 0 END drop_pct,
 CASE WHEN first1>first2 THEN 100.0*(p2/first2-1) WHEN first2>first1 THEN 100.0*(p1/first1-1) ELSE 0 END rise_pct,
 CASE WHEN first1>first2 AND p1<p2 OR first2>first1 AND p2<p1 THEN 1 ELSE 0 END inverted
 FROM valid v CROSS JOIN clock t WHERE conflicts=0 AND received_ms BETWEEN observed_ms AND t.now_ms+5000 AND received_ms<kickoff_ms AND p1 BETWEEN 1.000001 AND 1000 AND px BETWEEN 1.000001 AND 1000 AND p2 BETWEEN 1.000001 AND 1000 AND first1>1 AND firstx>1 AND first2>1
 )
 SELECT *,max(0,min(100,drop_pct*2,rise_pct)) progress,CASE WHEN drop_pct>=50 AND rise_pct>=100 AND inverted=1 THEN 1 ELSE 0 END extreme_candidate,'PUSH_PROVISIONAL' validation_state,0 notification_eligible FROM metrics;

CREATE VIEW IF NOT EXISTS direct_nesine_archive_audit_v1 AS WITH clock AS MATERIALIZED(SELECT unixepoch()*1000 now_ms),
 health AS MATERIALIZED(
 SELECT 'NESINE' source,run_id,checked_ms,status,detail_json FROM direct_nesine_push_health_v1
 UNION ALL SELECT 'ELITBET',run_id,checked_ms,status,detail_json FROM direct_elitbet_push_health_v1
 ),
 seeds AS MATERIALIZED(
 SELECT r.source,r.event_id,r.market_id,r.kickoff_ms,r.sb_event_id,r.home,r.away,r.baseline_ms,r.observed_ms,r.changed_ms,r.payload_json,h.run_id,
 json_extract(r.payload_json,'$.odds[0]') s1,json_extract(r.payload_json,'$.odds[1]') sx,json_extract(r.payload_json,'$.odds[2]') s2,
 json_extract(r.payload_json,'$.first_odds[0]') first1,json_extract(r.payload_json,'$.first_odds[1]') firstx,json_extract(r.payload_json,'$.first_odds[2]') first2
 FROM direct_rest_current_v1 r JOIN health h USING(source) JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_access_guard_v1 g USING(source) CROSS JOIN clock t
 WHERE r.source='NESINE' AND r.kickoff_ms>t.now_ms AND r.kickoff_ms<=t.now_ms+172800000 AND r.observed_ms BETWEEN t.now_ms-360000 AND t.now_ms+5000 AND h.status='HYBRID_CONNECTED' AND h.checked_ms BETWEEN t.now_ms-45000 AND t.now_ms+5000 AND r.observed_ms>=json_extract(h.detail_json,'$.sessionStartMs') AND json_extract(h.detail_json,'$.lastFrameMs')>=t.now_ms-45000 AND json_extract(h.detail_json,'$.handshake')=1 AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND c.requested=1 AND g.status='OPEN'
 AND (r.source<>'ELITBET' OR NOT EXISTS(SELECT 1 FROM direct_market_clear_guard_v1 b WHERE b.source=r.source AND b.received_ms>=r.observed_ms))
 AND ((r.source='NESINE' AND json_extract(h.detail_json,'$.subscribed')=1 AND json_extract(h.detail_json,'$.versionConflicts')=0) OR (r.source='ELITBET' AND json_extract(h.detail_json,'$.subscriptions."1"')='ACK' AND json_extract(h.detail_json,'$.subscriptions."2"')='ACK' AND json_extract(h.detail_json,'$.auditVersion')>=3 AND json_extract(h.detail_json,'$.auditErrors')=0 AND json_extract(h.detail_json,'$.auditDropped')=0))
 ),

 ntarget AS MATERIALIZED(
 SELECT DISTINCT a.event_id,a.market_id,a.kickoff_ms,p.received_ms target_ms
 FROM seeds a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms WHERE a.source='NESINE'
 ),
 na AS MATERIALIZED(
 SELECT a.*,t.target_ms,p.received_ms full_ms,
 coalesce(json_extract(p.payload_json,'$.odds[0]'),a.s1) b1,coalesce(json_extract(p.payload_json,'$.odds[1]'),a.sx) bx,coalesce(json_extract(p.payload_json,'$.odds[2]'),a.s2) b2,
 coalesce(p.received_ms,a.observed_ms) anchor_ms
 FROM seeds a JOIN ntarget t USING(event_id,market_id,kickoff_ms)
 LEFT JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=24 AND p.outcome=0 AND p.provider_version=(SELECT z.provider_version FROM direct_nesine_push_samples_v1 z WHERE z.event_id=a.event_id AND z.market_id=a.market_id AND z.kickoff_ms=a.kickoff_ms AND z.kind=24 AND z.outcome=0 AND z.received_ms>a.observed_ms AND z.received_ms<=t.target_ms ORDER BY z.received_ms DESC,z.provider_version DESC LIMIT 1)
 WHERE a.source='NESINE'
 ),
 nd AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,a.target_ms,p.outcome,p.received_ms,p.provider_version,
 json_extract(p.payload_json,'$.price') price,json_extract(p.payload_json,'$.old') old,
 coalesce(lag(json_extract(p.payload_json,'$.price')) OVER w,CASE p.outcome WHEN 1 THEN a.b1 WHEN 2 THEN a.bx ELSE a.b2 END) expected,
 lag(p.provider_version) OVER w prev_version,
 row_number() OVER(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms DESC,p.provider_version DESC) last_rank
 FROM na a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=22 AND p.outcome BETWEEN 1 AND 3 AND p.received_ms>a.anchor_ms AND p.received_ms<=a.target_ms
 WINDOW w AS(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms,p.provider_version)
 ),
 nr AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.price END),a.b1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.price END),a.bx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.price END),a.b2) p2,
 a.target_ms received_ms,'WS:'||a.target_ms frame_key,
 CASE WHEN a.target_ms=a.full_ms THEN 'WS_FULL_SNAPSHOT' ELSE 'WS_TIMESTAMP_PREFIX' END evidence,
 count(d.outcome) patch_count,
 coalesce(sum(CASE WHEN d.outcome IS NOT NULL AND (d.expected IS NULL OR d.old IS NULL OR abs(d.old-d.expected)>0.000001 OR (d.prev_version IS NOT NULL AND d.provider_version<=d.prev_version)) THEN 1 ELSE 0 END),0) conflicts
 FROM na a LEFT JOIN nd d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms AND d.target_ms=a.target_ms
 WHERE a.full_ms IS NULL OR NOT EXISTS(SELECT 1 FROM direct_nesine_push_samples_v1 x WHERE x.event_id=a.event_id AND x.market_id=a.market_id AND x.kickoff_ms=a.kickoff_ms AND x.kind=22 AND x.received_ms=a.full_ms)
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,a.target_ms HAVING count(d.outcome)>0 OR a.full_ms IS NOT NULL
 ),
 em AS MATERIALIZED(
 SELECT s.*,json_extract(c.payload_json,'$.selectionIds."1"') id1,json_extract(c.payload_json,'$.selectionIds.X') idx,json_extract(c.payload_json,'$.selectionIds."2"') id2
 FROM seeds s JOIN direct_collection_changes_v1 c ON c.source=s.source AND c.event_id=s.event_id AND c.market_id=s.market_id AND c.kickoff_raw=json_extract(s.payload_json,'$.kickoff_raw') AND c.received_ms=s.changed_ms
 WHERE s.source='ELITBET' AND json_extract(c.payload_json,'$.status')='CANDIDATE' AND json_extract(c.payload_json,'$.marketKind')='FT_1X2' AND json_extract(c.payload_json,'$.home')=s.home AND json_extract(c.payload_json,'$.away')=s.away AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds.X') AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds."2"') AND json_extract(c.payload_json,'$.selectionIds.X')<>json_extract(c.payload_json,'$.selectionIds."2"')
 AND (SELECT count(*) FROM direct_rest_current_v1 z WHERE z.source=s.source AND z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms>s.observed_ms)=1
 ),
 et AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms target_ms,max(p.ordinal) last_ordinal
 FROM em a JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms
 GROUP BY a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms
 ),
 ed AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,t.frame_no target_frame,t.target_ms,p.selection_id,p.push_price,
 CASE p.selection_id WHEN a.id1 THEN 1 WHEN a.idx THEN 2 WHEN a.id2 THEN 3 ELSE 0 END outcome,
 row_number() OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.selection_id ORDER BY p.ordinal DESC) last_rank,
 count(*) OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.frame_no,p.selection_id) same_frame_count
 FROM em a JOIN et t ON t.event_id=a.event_id AND t.market_id=a.market_id AND t.kickoff_ms=a.kickoff_ms AND t.run_id=a.run_id
 JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<=t.target_ms AND p.ordinal<=t.last_ordinal
 ),
 er AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.push_price END),a.s1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.push_price END),a.sx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.push_price END),a.s2) p2,
 d.target_ms received_ms,'SSE:'||a.run_id||':'||d.target_frame frame_key,'SSE_FRAME_PREFIX' evidence,count(*) patch_count,
 sum(CASE WHEN d.outcome=0 OR d.same_frame_count<>1 THEN 1 ELSE 0 END) conflicts
 FROM em a JOIN ed d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,d.target_frame,d.target_ms
 ),
 allrows AS MATERIALIZED(SELECT * FROM nr UNION ALL SELECT * FROM er),
 metrics AS MATERIALIZED(
 SELECT *,CASE WHEN first1>first2 THEN 'HOME' WHEN first2>first1 THEN 'AWAY' END side,
 CASE WHEN first1>first2 THEN 100.0*(1-p1/first1) WHEN first2>first1 THEN 100.0*(1-p2/first2) ELSE 0 END drop_pct,
 CASE WHEN first1>first2 THEN 100.0*(p2/first2-1) WHEN first2>first1 THEN 100.0*(p1/first1-1) ELSE 0 END rise_pct,
 CASE WHEN first1>first2 AND p1<p2 OR first2>first1 AND p2<p1 THEN 1 ELSE 0 END inverted
 FROM allrows CROSS JOIN clock WHERE conflicts=0 AND received_ms BETWEEN seed_ms AND now_ms+5000 AND received_ms<kickoff_ms AND p1>1 AND p1<=1000 AND px>1 AND px<=1000 AND p2>1 AND p2<=1000 AND first1>1 AND first1<=1000 AND firstx>1 AND firstx<=1000 AND first2>1 AND first2<=1000
 )
 SELECT source,event_id,market_id,kickoff_ms,sb_event_id,home,away,baseline_ms,seed_ms,received_ms,frame_key,evidence,patch_count,json_array(first1,firstx,first2) first_odds_json,json_array(p1,px,p2) odds_json,side,drop_pct,rise_pct,inverted,CASE WHEN inverted=1 AND ((side='HOME' AND p1<=first1*0.5 AND p2>=first2*2) OR (side='AWAY' AND p2<=first2*0.5 AND p1>=first1*2)) THEN 1 ELSE 0 END extreme FROM metrics;

CREATE VIEW IF NOT EXISTS direct_elitbet_archive_audit_v1 AS WITH clock AS MATERIALIZED(SELECT unixepoch()*1000 now_ms),
 health AS MATERIALIZED(
 SELECT 'NESINE' source,run_id,checked_ms,status,detail_json FROM direct_nesine_push_health_v1
 UNION ALL SELECT 'ELITBET',run_id,checked_ms,status,detail_json FROM direct_elitbet_push_health_v1
 ),
 seeds AS MATERIALIZED(
 SELECT r.source,r.event_id,r.market_id,r.kickoff_ms,r.sb_event_id,r.home,r.away,r.baseline_ms,r.observed_ms,r.changed_ms,r.payload_json,h.run_id,
 json_extract(r.payload_json,'$.odds[0]') s1,json_extract(r.payload_json,'$.odds[1]') sx,json_extract(r.payload_json,'$.odds[2]') s2,
 json_extract(r.payload_json,'$.first_odds[0]') first1,json_extract(r.payload_json,'$.first_odds[1]') firstx,json_extract(r.payload_json,'$.first_odds[2]') first2
 FROM direct_rest_current_v1 r JOIN health h USING(source) JOIN direct_sources_v1 s USING(source) JOIN direct_collection_control_v1 c USING(source) JOIN direct_access_guard_v1 g USING(source) CROSS JOIN clock t
 WHERE r.source='ELITBET' AND r.kickoff_ms>t.now_ms AND r.kickoff_ms<=t.now_ms+172800000 AND r.observed_ms BETWEEN t.now_ms-360000 AND t.now_ms+5000 AND h.status='HYBRID_CONNECTED' AND h.checked_ms BETWEEN t.now_ms-45000 AND t.now_ms+5000 AND r.observed_ms>=json_extract(h.detail_json,'$.sessionStartMs') AND json_extract(h.detail_json,'$.lastFrameMs')>=t.now_ms-45000 AND json_extract(h.detail_json,'$.handshake')=1 AND s.permission_state='APPROVED' AND c.collector_enabled=1 AND c.requested=1 AND g.status='OPEN'
 AND (r.source<>'ELITBET' OR NOT EXISTS(SELECT 1 FROM direct_market_clear_guard_v1 b WHERE b.source=r.source AND b.received_ms>=r.observed_ms))
 AND ((r.source='NESINE' AND json_extract(h.detail_json,'$.subscribed')=1 AND json_extract(h.detail_json,'$.versionConflicts')=0) OR (r.source='ELITBET' AND json_extract(h.detail_json,'$.subscriptions."1"')='ACK' AND json_extract(h.detail_json,'$.subscriptions."2"')='ACK' AND json_extract(h.detail_json,'$.auditVersion')>=3 AND json_extract(h.detail_json,'$.auditErrors')=0 AND json_extract(h.detail_json,'$.auditDropped')=0))
 ),

 ntarget AS MATERIALIZED(
 SELECT DISTINCT a.event_id,a.market_id,a.kickoff_ms,p.received_ms target_ms
 FROM seeds a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms WHERE a.source='NESINE'
 ),
 na AS MATERIALIZED(
 SELECT a.*,t.target_ms,p.received_ms full_ms,
 coalesce(json_extract(p.payload_json,'$.odds[0]'),a.s1) b1,coalesce(json_extract(p.payload_json,'$.odds[1]'),a.sx) bx,coalesce(json_extract(p.payload_json,'$.odds[2]'),a.s2) b2,
 coalesce(p.received_ms,a.observed_ms) anchor_ms
 FROM seeds a JOIN ntarget t USING(event_id,market_id,kickoff_ms)
 LEFT JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=24 AND p.outcome=0 AND p.provider_version=(SELECT z.provider_version FROM direct_nesine_push_samples_v1 z WHERE z.event_id=a.event_id AND z.market_id=a.market_id AND z.kickoff_ms=a.kickoff_ms AND z.kind=24 AND z.outcome=0 AND z.received_ms>a.observed_ms AND z.received_ms<=t.target_ms ORDER BY z.received_ms DESC,z.provider_version DESC LIMIT 1)
 WHERE a.source='NESINE'
 ),
 nd AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,a.target_ms,p.outcome,p.received_ms,p.provider_version,
 json_extract(p.payload_json,'$.price') price,json_extract(p.payload_json,'$.old') old,
 coalesce(lag(json_extract(p.payload_json,'$.price')) OVER w,CASE p.outcome WHEN 1 THEN a.b1 WHEN 2 THEN a.bx ELSE a.b2 END) expected,
 lag(p.provider_version) OVER w prev_version,
 row_number() OVER(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms DESC,p.provider_version DESC) last_rank
 FROM na a JOIN direct_nesine_push_samples_v1 p ON p.event_id=a.event_id AND p.market_id=a.market_id AND p.kickoff_ms=a.kickoff_ms AND p.kind=22 AND p.outcome BETWEEN 1 AND 3 AND p.received_ms>a.anchor_ms AND p.received_ms<=a.target_ms
 WINDOW w AS(PARTITION BY p.event_id,p.market_id,p.kickoff_ms,a.target_ms,p.outcome ORDER BY p.received_ms,p.provider_version)
 ),
 nr AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.price END),a.b1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.price END),a.bx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.price END),a.b2) p2,
 a.target_ms received_ms,'WS:'||a.target_ms frame_key,
 CASE WHEN a.target_ms=a.full_ms THEN 'WS_FULL_SNAPSHOT' ELSE 'WS_TIMESTAMP_PREFIX' END evidence,
 count(d.outcome) patch_count,
 coalesce(sum(CASE WHEN d.outcome IS NOT NULL AND (d.expected IS NULL OR d.old IS NULL OR abs(d.old-d.expected)>0.000001 OR (d.prev_version IS NOT NULL AND d.provider_version<=d.prev_version)) THEN 1 ELSE 0 END),0) conflicts
 FROM na a LEFT JOIN nd d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms AND d.target_ms=a.target_ms
 WHERE a.full_ms IS NULL OR NOT EXISTS(SELECT 1 FROM direct_nesine_push_samples_v1 x WHERE x.event_id=a.event_id AND x.market_id=a.market_id AND x.kickoff_ms=a.kickoff_ms AND x.kind=22 AND x.received_ms=a.full_ms)
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,a.target_ms HAVING count(d.outcome)>0 OR a.full_ms IS NOT NULL
 ),
 em AS MATERIALIZED(
 SELECT s.*,json_extract(c.payload_json,'$.selectionIds."1"') id1,json_extract(c.payload_json,'$.selectionIds.X') idx,json_extract(c.payload_json,'$.selectionIds."2"') id2
 FROM seeds s JOIN direct_collection_changes_v1 c ON c.source=s.source AND c.event_id=s.event_id AND c.market_id=s.market_id AND c.kickoff_raw=json_extract(s.payload_json,'$.kickoff_raw') AND c.received_ms=s.changed_ms
 WHERE s.source='ELITBET' AND json_extract(c.payload_json,'$.status')='CANDIDATE' AND json_extract(c.payload_json,'$.marketKind')='FT_1X2' AND json_extract(c.payload_json,'$.home')=s.home AND json_extract(c.payload_json,'$.away')=s.away AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds.X') AND json_extract(c.payload_json,'$.selectionIds."1"')<>json_extract(c.payload_json,'$.selectionIds."2"') AND json_extract(c.payload_json,'$.selectionIds.X')<>json_extract(c.payload_json,'$.selectionIds."2"')
 AND (SELECT count(*) FROM direct_rest_current_v1 z WHERE z.source=s.source AND z.event_id=s.event_id AND z.market_id=s.market_id AND z.kickoff_ms>s.observed_ms)=1
 ),
 et AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms target_ms,max(p.ordinal) last_ordinal
 FROM em a JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<a.kickoff_ms
 GROUP BY a.event_id,a.market_id,a.kickoff_ms,p.run_id,p.frame_no,p.received_ms
 ),
 ed AS MATERIALIZED(
 SELECT a.event_id,a.market_id,a.kickoff_ms,t.frame_no target_frame,t.target_ms,p.selection_id,p.push_price,
 CASE p.selection_id WHEN a.id1 THEN 1 WHEN a.idx THEN 2 WHEN a.id2 THEN 3 ELSE 0 END outcome,
 row_number() OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.selection_id ORDER BY p.ordinal DESC) last_rank,
 count(*) OVER(PARTITION BY a.event_id,a.market_id,a.kickoff_ms,t.frame_no,t.target_ms,p.frame_no,p.selection_id) same_frame_count
 FROM em a JOIN et t ON t.event_id=a.event_id AND t.market_id=a.market_id AND t.kickoff_ms=a.kickoff_ms AND t.run_id=a.run_id
 JOIN direct_elitbet_sse_raw_v2 p ON p.run_id=a.run_id AND p.event_id=a.event_id AND p.market_id=a.market_id AND p.frame_no IS NOT NULL AND p.received_ms>a.observed_ms AND p.received_ms<=t.target_ms AND p.ordinal<=t.last_ordinal
 ),
 er AS MATERIALIZED(
 SELECT a.source,a.event_id,a.market_id,a.kickoff_ms,a.sb_event_id,a.home,a.away,a.baseline_ms,a.observed_ms seed_ms,a.first1,a.firstx,a.first2,
 coalesce(max(CASE WHEN d.outcome=1 AND d.last_rank=1 THEN d.push_price END),a.s1) p1,
 coalesce(max(CASE WHEN d.outcome=2 AND d.last_rank=1 THEN d.push_price END),a.sx) px,
 coalesce(max(CASE WHEN d.outcome=3 AND d.last_rank=1 THEN d.push_price END),a.s2) p2,
 d.target_ms received_ms,'SSE:'||a.run_id||':'||d.target_frame frame_key,'SSE_FRAME_PREFIX' evidence,count(*) patch_count,
 sum(CASE WHEN d.outcome=0 OR d.same_frame_count<>1 THEN 1 ELSE 0 END) conflicts
 FROM em a JOIN ed d ON d.event_id=a.event_id AND d.market_id=a.market_id AND d.kickoff_ms=a.kickoff_ms
 GROUP BY a.source,a.event_id,a.market_id,a.kickoff_ms,d.target_frame,d.target_ms
 ),
 allrows AS MATERIALIZED(SELECT * FROM nr UNION ALL SELECT * FROM er),
 metrics AS MATERIALIZED(
 SELECT *,CASE WHEN first1>first2 THEN 'HOME' WHEN first2>first1 THEN 'AWAY' END side,
 CASE WHEN first1>first2 THEN 100.0*(1-p1/first1) WHEN first2>first1 THEN 100.0*(1-p2/first2) ELSE 0 END drop_pct,
 CASE WHEN first1>first2 THEN 100.0*(p2/first2-1) WHEN first2>first1 THEN 100.0*(p1/first1-1) ELSE 0 END rise_pct,
 CASE WHEN first1>first2 AND p1<p2 OR first2>first1 AND p2<p1 THEN 1 ELSE 0 END inverted
 FROM allrows CROSS JOIN clock WHERE conflicts=0 AND received_ms BETWEEN seed_ms AND now_ms+5000 AND received_ms<kickoff_ms AND p1>1 AND p1<=1000 AND px>1 AND px<=1000 AND p2>1 AND p2<=1000 AND first1>1 AND first1<=1000 AND firstx>1 AND firstx<=1000 AND first2>1 AND first2<=1000
 )
 SELECT source,event_id,market_id,kickoff_ms,sb_event_id,home,away,baseline_ms,seed_ms,received_ms,frame_key,evidence,patch_count,json_array(first1,firstx,first2) first_odds_json,json_array(p1,px,p2) odds_json,side,drop_pct,rise_pct,inverted,CASE WHEN inverted=1 AND ((side='HOME' AND p1<=first1*0.5 AND p2>=first2*2) OR (side='AWAY' AND p2<=first2*0.5 AND p1>=first1*2)) THEN 1 ELSE 0 END extreme FROM metrics;