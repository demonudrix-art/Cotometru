WITH sample AS MATERIALIZED (
 SELECT m.event_id,e.kickoff_utc,m.winner_1x2 winner
 FROM match_results m INDEXED BY idx_result_ko
 JOIN event_catalog e ON e.event_id=m.event_id
 JOIN settlements s ON s.event_id=m.event_id AND s.winner=m.winner_1x2
 WHERE m.kickoff_utc>=? AND m.kickoff_utc<? AND m.verified=1
 AND m.event_status='FINISHED' AND m.period_status='FIN' AND e.sport_id=5
 AND m.winner_1x2 IN ('1','X','2') AND m.kickoff_utc=e.kickoff_utc
 ORDER BY m.kickoff_utc DESC,m.event_id DESC LIMIT 256
), links AS MATERIALIZED (
 SELECT t.*,
 (SELECT q.id FROM quote_snapshots q INDEXED BY idx_quotes_event_time WHERE q.event_id=t.event_id AND q.captured_utc<=strftime('%Y-%m-%dT%H:%M:%fZ',t.kickoff_utc,'-60 minutes') ORDER BY q.captured_utc DESC LIMIT 1) older_id,
 (SELECT q.id FROM quote_snapshots q INDEXED BY idx_quotes_event_time WHERE q.event_id=t.event_id AND q.captured_utc<=strftime('%Y-%m-%dT%H:%M:%fZ',t.kickoff_utc,'-30 minutes') ORDER BY q.captured_utc DESC LIMIT 1) entry_id,
 (SELECT q.id FROM quote_snapshots q INDEXED BY idx_quotes_event_time WHERE q.event_id=t.event_id AND q.captured_utc<=strftime('%Y-%m-%dT%H:%M:%fZ',t.kickoff_utc,'-2 minutes') ORDER BY q.captured_utc DESC LIMIT 1) close_id
 FROM sample t
) SELECT x.event_id,x.kickoff_utc,x.winner,
 a.captured_utc a_at,a.kickoff_utc a_ko,a.event_offer_status a_st,a.p1 a1,a.px ax,a.p2 a2,
 b.captured_utc b_at,b.kickoff_utc b_ko,b.event_offer_status b_st,b.p1 b1,b.px bx,b.p2 b2,
 c.captured_utc c_at,c.kickoff_utc c_ko,c.event_offer_status c_st,c.p1 c1,c.px cx,c.p2 c2
 FROM links x LEFT JOIN quote_snapshots a ON a.id=x.older_id
 LEFT JOIN quote_snapshots b ON b.id=x.entry_id LEFT JOIN quote_snapshots c ON c.id=x.close_id
 ORDER BY x.kickoff_utc DESC,x.event_id DESC;
