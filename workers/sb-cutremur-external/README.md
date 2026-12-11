# Cutremur Extrem Extern V1

Independent research service for OddsPlot pre-match 1X2 data. No Superbet service, tables, notifications or bets are accessed.

## Deployment
- Worker: sb-cutremur-external-v1
- Database: sb-cutremur-external (separate D1)
- Source approval: supplied by the project owner on 2026-12-11.
- Cron: every five minutes; Top Movers checked at most every thirty minutes per verified source.
- Apply schema.sql, 002-queue.sql, 003-candidates.sql and 004-current.sql before deploying.
- Runtime bindings: EXTERNAL_DB, SOURCE_APPROVED; RESEARCH_TOKEN is an optional secret required for all research endpoints. Never commit it.
- Public endpoint: /health (minimal service status only).
- Private endpoints: /research/events, /research/operators, /research/graph, /research/status and POST /research/run. Closed when the secret is not configured.

## Integrity
Each operator's opening is locked separately using the provider summary; its complete history must agree with the opening timestamp and prices. Reject wrong match or operator identifiers, conflicting history timestamps, revised captures, and in-play odds. Fixture identity changes and very large discontinuous inversions require review. The source's reported first qualifying capture and local discovery time are recorded separately. ECHO/VECTOR classifications are retrospective until sufficient closing data are available. Operator chronology measures observed source timestamps, not verified causal market leadership. Final scores are provider-reported and regulation-time status is not independently verified.

## Operations
Discovery uses bounded catalog pagination and verified Top Movers lists. Current catalog observations are separate from full history. Work is queued by match/operator; five-minute scheduling is not a five-minute freshness guarantee for every event. Respect source Retry-After/cooldown and assess queue lag and coverage before increasing collection frequency. No production notifications, betting actions or Superbet dependencies.

## Tests
Run node --check worker.mjs and node worker.test.mjs with Node 22+ (node:sqlite). The test exercises independent operator histories, opening lock, ECHO, earliest observed operator, source approval, authentication, fixture quarantine and pre-match filtering. Live Cron execution and actual source availability must be checked separately.
