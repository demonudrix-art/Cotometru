# ORION AI — Operational audit 001
2026-12-03, 04:26–04:29 UTC. Read-only Cloudflare audit; no production changes.
## Confirmed observations
- GitHub Cotometru accessible; release/orion-2.3.68 has native ORION UI and documented GET /api/orion/research contract. Endpoint deployment not established. No ORION-named Worker or D1 table found. Dots connectivity itself not verified.
- 36 Workers, 4 D1 databases, main D1 1,160,593,408 bytes.
- System Pulse at 04:26:27 UTC: all eight reported OK, feed age 19 seconds, Android heartbeat age 15 seconds. Scanner 1 candidate/0 skipped. Not an independent end-to-end availability test.
- Cutremur configuration enabled, notifications enabled, mode EXTREME_RESEARCH_V2.
- FCM health 04:27:43 UTC OK with zero events, sent, failed and devices; does not establish delivery.
- Most recent 12 Breaking News runs PARTIAL; 1,320 article observations (not necessarily unique), 0 matches, 0 inserts. Last three runs show GDELT timeout or HTTP 429. Eleven news rows first seen in trailing 24 hours.
## Source inspection
GitHub main server/workers/sb-radar-breaking-news-v1.mjs: four RSS feeds, small static alias map, GDELT rotating eight team names per 15-minute slot; query terms are English. One-team articles with multiple possible fixtures are dropped. No rejection-reason funnel in report. GitHub source not verified byte-for-byte against deployed Worker.
At 04:28:45 UTC query returned 200 upcoming fixtures, with 377 distinct team name strings satisfying basic length filter, implying 48 groups / 12 hours for a complete fixed rotation for that sample, excluding failures and list changes. This is a sample estimate, not guaranteed full coverage.
## Priority work
1. ORION read-only authenticated dashboard endpoint and independent research registry; validate schema, access control, empty states, timestamps, distinct metrics and backward compatibility. Keep production off until approval.
2. News pipeline observability: record rejection counts by reason, unique articles, source failures and matching coverage; test with synthetic fixtures and archived articles; enforce rate limits/backoff; improve alias mapping and language coverage. No additional polling by default.
3. Data quality prospective experiment ORION-DQ-001: measure source freshness, missing/duplicate observations, timestamp consistency, final-result reconciliation and news matching quality over a fixed 24-hour window. Freeze definitions before collecting; use bounded indexed queries, compare against this audit, report coverage and errors. Not scheduled or started beyond this initial baseline.
4. Verify FCM end-to-end with a non-betting test message on a consented test device; distinguish acceptance and receipt.
5. Verify independent upstream availability, actual Cron dependencies and cost impact before introducing anything.
## Guardrails
Research only. No real-money transactions, live betting recommendations, credentials disclosure, new paid services, changes to active filters or deployments. Report uncertainty. No automatic task scheduled by this audit.
