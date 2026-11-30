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

## Checkpoint 3 — Railway migration, 2026-11-30
- User approved necessary migration costs, excludes Lotto from active product. No Cloudflare Workers reactivated. Original D1 data retained; official export API used.
- Railway project SB Radar V8: 22d06ab4-81c0-4b41-88c1-d0a9d3eb834d, production environment 6fe23712-e13c-43f7-8ed6-ee727e29ca3f. Public observation-only backend https://sb-radar-v8-production.up.railway.app. Deployment SUCCESS, logs show repeated successful real Superbet REST scans at 20s intervals, data stored on persistent /data. Original UI/routes, SSE upstream, filters, settlements, auth and FCM are not integrated. No claims of full restoration.
- Three 500 MB Trial volumes provisioned: live data, archive 1, archive 2. Archive services private. All four D1 exports transferred as gzip SQL with matching SHA-256 on readback. Main beast-xray-history 825820161 SQL bytes, 105954577 gzip bytes, SHA-256 13c09c033dbf70cc54c5de0648970ab21582b58132cf85d43a2ea849bd818d37, SQLite restore not tested due 500 MB volume limit (original D1 over 1 GB). Attacking Momentum 103379474 SQL bytes, 11808636 gzip bytes, SHA-256 2bac7793e354a5b7d91e306674b8d6459eb5d752c61a3b8d4eba7cc868903c8f, restored SQLite 117874688 bytes, integrity ok, 5 tables/957689 rows. Golden Call Log SQLite restored, integrity ok, 5 tables/128 rows. Lotto backup retained only, small restore integrity ok; excluded from runtime.
- Original source backup from user Library inspected and SHA256SUMS verification passed. Original release APK 2.3.57 and original PKCS#12 signing material recovered from Library, certificate SHA-256 matched prior signed APK (77:4F:43:D3:E9:70:ED:97:3F:E8:BC:EB:82:C7:45:99:28:83:1A:12:7C:12:55:B1:A1:5C:21:2F:40:14:30:C1). No secret material in GitHub or Railway variables. APK workflow currently produces unsigned release; new APK not built/signed because original mobile API compatibility is not ready. Existing Android uses separate main/push/system-pulse Cloudflare hosts.
- Railway Agent failed GitHub authorization/push; do not confuse ChatGPT's GitHub connection with Railway's own repo authorization. Railway OAuth does not expose billing upgrade or volume resize operations. User must upgrade from Trial if full unsharded DB is required; alternatively implement and test proper partitioning before declaring complete. Never replace the active original app with an incomplete build presented as full.

## Checkpoint 4 — original worker Railway
- Main database restored to 3 GB volume, integrity OK: 247 tables, 2423812 rows. Original gzip backup retained.
- Original main Worker (21 modules) transferred directly to Railway private service, initial read-only smoke tests passed. Added 6 original modules: discovery, collector, results, push and both Coreas. Live pipeline activated, automatic slip reconciliation disabled on dashboard, Twilio disabled; FCM scoped to Coreas only. OAuth and FCM validate_only for an authorized device returned HTTP 200; no actual delivery test claimed.
- Private core API deployment 25bcc474-aa08-41f9-9c72-6a7ceed959e5 SUCCESS. X57 and HT configured enabled; zero eligible frames on initial scan. Results scan examined 112, finished 95, 79 new settlements. Public gateway deployment 09852942-ef37-4926-959a-9468287e736f SUCCESS with original app HTTP 200, version HTTP 200, unauthorized X57 HTTP 401, Firebase config HTTP 200. Public origin https://sb-radar-v8-production.up.railway.app. Original data protected by device authentication; no Cloudflare worker reactivation.
- Android source updated to Railway origin in MainActivity, AdminConsoleActivity, FirebaseBootstrap and SystemPulse. Package ID retained, versionCode 288/versionName 2.3.58. Build/signature and device install pending. Upstream SSE, independent fallback and authenticated UI end-to-end testing remain unverified; not a full migration claim.

## Checkpoint 5 — signed Android delivery
- GitHub Actions run 46360301525 build completed successfully, unsigned artifact 15349889099 and apksigner tool 15349654518. Local signing with original recovered key; original and new certificate SHA-256 both 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; APK v2/v3 signatures valid. Binary manifest verified package ro.drix.pulse versionName 2.3.58 versionCode 288; DEX contains Railway host and none of the three old Cloudflare hosts. APK SHA-256 8283be5f4e7bb17039c852f33d3cf501e975a505da7115e710724842d701ecd3; 2917815 bytes. No private signing key in repository.
- Both Railway deployments SUCCESS; repeat discovery, X57 and HT ticks OK through 05:35 UTC with provider_total=0 (no live eligible events returned). No claim of live signal delivery, actual device UI or upstream SSE/fallback verification. Existing signed update delivered to user. Full parity remains incomplete; see checklist.
