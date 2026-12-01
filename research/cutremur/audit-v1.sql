-- CUTREMUR V1: retrospective research, read-only.
-- Bind inclusive start and exclusive end in YYYY-MM-DD format.
-- One candidate per event. Use bounded weekly intervals; do not schedule full-month scans.
WITH raw AS (
 SELECT q.event_id,q.captured_utc,q.p1,q.px,q.p2,
  (1.0/q.p1)/(1.0/q.p1+1.0/q.px+1.0/q.p2) AS h,
  (1.0/q.p2)/(1.0/q.p1+1.0/q.px+1.0/q.p2) AS a
 FROM quote_snapshots q JOIN event_catalog e ON e.event_id=q.event_id
 WHERE q.kickoff_utc>=? AND q.kickoff_utc<?
 AND e.sport_id=5 AND q.captured_utc<q.kickoff_utc
 AND q.p1>1 AND q.px>1 AND q.p2>1
), b AS (
 SELECT *, FIRST_VALUE(p1) OVER w AS b1,FIRST_VALUE(p2) OVER w AS b2,
 FIRST_VALUE(h) OVER w AS bh,FIRST_VALUE(a) OVER w AS ba
 FROM raw WINDOW w AS (PARTITION BY event_id ORDER BY captured_utc)
), candidates AS (
 SELECT event_id,captured_utc,
 CASE WHEN b1>=2.5 AND b1>b2 AND p1<p2 AND p1<=0.7*b1 AND h-bh>=0.15 THEN 'HOME'
 WHEN b2>=2.5 AND b2>b1 AND p2<p1 AND p2<=0.7*b2 AND a-ba>=0.15 THEN 'AWAY' END AS side
 FROM b
), firsts AS (
 SELECT *,row_number() OVER (PARTITION BY event_id ORDER BY captured_utc) AS rn
 FROM candidates WHERE side IS NOT NULL
)
SELECT count(*) AS signals,
 sum(CASE WHEN r.event_status='FINISHED' AND r.verified=1 AND r.period_status='FIN'
 AND r.home_score IS NOT NULL AND r.away_score IS NOT NULL THEN 1 ELSE 0 END) AS verified_fin,
 sum(CASE WHEN r.event_status='FINISHED' AND r.verified=1 AND r.period_status='FIN'
 AND ((f.side='HOME' AND r.home_score>r.away_score) OR (f.side='AWAY' AND r.away_score>r.home_score))
 THEN 1 ELSE 0 END) AS side_wins,
 sum(CASE WHEN r.event_status='FINISHED' AND r.verified=1 AND r.period_status='FIN'
 AND r.home_score=r.away_score THEN 1 ELSE 0 END) AS draws
FROM firsts f LEFT JOIN match_results r ON r.event_id=f.event_id WHERE rn=1;
