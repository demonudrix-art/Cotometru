# SB Radar V8 — Linux migration checkpoint

Status: partial implementation, not deployed. Original main branch untouched.
Budget: no new paid resources or hosted CI jobs authorized. Cloudflare must remain off.

- D1-compatible local SQLite adapter implemented (Node 22.16); local fixture tests passed for bind, first, all, changes, batch, rollback, persistence and read-only protection. This is a subset of D1, not universal compatibility.
- Archive-only API prepared using existing X57 endpoint. Syntax checked locally; integration against the actual restored database not tested.
- No live data, FCM, betting operations, or external network calls enabled by this implementation.
- No secret values, database records, tokens, or private keys committed.
- No verified Oracle VM or authenticated deployment access.
- D1 export and restoration pending: confirm billing implications before export; do not run large SQL scans.
- Remaining: retrieve and audit actual deployed Workers and configuration, recover source and schemas, restore and validate DB backup, port ingestion and settlement, reconcile X57 and HT definitions against deployed version, implement notifications, test latency and freshness, migrate existing API authentication/UI, validate on Oracle before cutover.
- Do not activate other experimental modules, Lotto, Golden, GAP or unattended jobs.
- Server binds only to localhost; requires restored DB and private token. No public deployment until security and full compatibility are tested.

## Checkpoint 2 — live observation module
- Ported original active-live discovery request and market 547 parser to native Node/SQLite. Only source-code metadata was read from the disabled Cloudflare worker; no D1 queries or worker executions.
- Added separate live observation schema, validation, HTTP freshness check, deduplication, atomic current-view replacement, failure state, and explicit one-shot opt-in. No timer, external request or notifications were started.
- Local Node 22.16 fixture tests passed, including a regression for an empty response after a previously non-empty response. This is not a real provider connectivity test. HTTP receipt freshness does not establish exact source quote age.
- Not connected to archive API or original Android UI. No production service, SSE stream, settlement, FCM or Oracle deployment. Before enabling permanent collection, verify live provider schema and access, bounded storage/retention, polling/SSE limits, latest deployed filter definitions and hosting with verified zero extra cost.
