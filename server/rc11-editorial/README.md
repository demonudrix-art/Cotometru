# RC11 editorial remediation — staging only

Base: feature/sb-radar-rc11-smart-live. No deploy, no D1 mutation, no notification / detector / collector / simulation changes.

## Contents
- NativeSports.kt: use header.editorial inside existing Summary; no parallel screen, no chart change.
- sb-editorial-data.mjs: shared projection for both existing APIs.
- apply-worker-patch.mjs: guarded patch functions for the **deployed** index.js and sb-intelligence8.mjs extracted from the Worker bundle; not a deployment command. Supply the new module alongside the two patched modules. Stop on anchor mismatch. Preserve existing authentication and no-store.
- staged-backfill.json: structured rows derived from already saved editorial dossiers, with exact event_id/kickoff/checked_utc guards. Not applied. Do not overwrite newer dossiers. Merge only validated fields, not the entire document. The Strongest record is an editorial case, not an XI.
- editorial-regression.test.mjs: run with node server/rc11-editorial/editorial-regression.test.mjs.

## Validation before approval
Read-only projection with staged fields on live D1: Rodez–Reims 11+11, 3/4/3 vs 5/2/8; Sevilla–Málaga 11+11, 10/1/1 vs 10/2/4; Alverca–Moreirense 11+11, 2/3/4 vs 1/2/2, two H2H; Independiente–The Strongest no XI, preserve travel-squad distinction. All four expected dossier timestamps matched in the read-only run. Raw XI reference counts were taken from existing dossiers, not independently recomputed from all 18 prior sheets.
Patch anchors tested against production Worker source in memory; no upload. No authenticated HTTP or real-device build/render verified yet. Verify Kotlin build, signed test build, response for each exact fixture, one-sided XI, missing H2H, stale cache refresh, wrong kickoff 409, unauthenticated 401 / non-owner 403, then screenshots on RC11 device. Do not mark complete before these.
For ongoing editorial ingestion, write the structured comparison and H2H to the exact dossier keyed by event_id + kickoff; keep source URLs and verification timestamp. Never infer zero from missing data or parse prose into an official lineup.

## Editorial operating contract (proposal, pending approval)
Keep requested :10 and :40 rounds, coordinate with :20 News Intelligence. Check actual scheduler settings first, do not silently create overlapping jobs. Use calendar next 48h, upcoming 45 minutes first, plus TOP 3 and Cutremur Extrem, regardless of movement. Search both teams independently; preserve league/team age category. Source priority: official team/league, regional and national journalists, coach pressers, original accounts. Search locally (ES: juveniles, equipo alternativo, suplentes, no viajan, huelga, salarios; PT: sub-20, equipa alternativa, poupar titulares, convocados, greve; TR: gençler, yedek ağırlıklı, kadro, rotasyon; FR: jeunes, équipe remaniée, groupe, forfaits; IT: primavera, turnover, convocati; adapt locally). Distinguish coach intention, called squad, travelling squad, verified XI. Compare prior 14–30 days; HIGH/CRITICAL only new well-supported major changes; WATCH for incomplete evidence; do not republish reconfirmations. Store original URL, publication time (unknown if unavailable), discovery time, last verified time separately. Recheck open dossiers until kickoff; update same fixture, never duplicate, report coverage and inaccessible sources. Zero new verified items is valid. No causal inference from odds.

## Rollback and release
Before any approved deploy, record current Worker deployment ID and exact bundle, and snapshot only affected D1 dossiers with original checked_utc and JSON. Build staging Worker and test APK without modifying production routes or crons. On failed acceptance, discard staging. On approved production regression, restore prior Worker version and APK release; restore only rows changed by this migration if their version still matches the migrated version (never overwrite subsequent editorial research). Do not roll back whole D1. No release without Drix approval.
