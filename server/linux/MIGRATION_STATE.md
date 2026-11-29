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
