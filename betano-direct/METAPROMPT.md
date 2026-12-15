# SB RADAR — BETANO DIRECT MIRROR V1 (metaprompt / acceptance gates)

Purpose: add an independent, research-only Betano RO football data source without contaminating Superbet or OddsPlot. No real-money ticket placement or account access. User authorized the integration; stay within the licensed data endpoints and source rate limits. Do not circumvent challenges, 401/403 or rate limits.

## Source and storage
- Source enum: SUPERBET_DIRECT, BETANO_RO_DIRECT, ODDSPLOT_EXTERNAL. An OddsPlot record attributed to Betano must never be treated as BETANO_RO_DIRECT.
- Direct Betano observed public football calendar: https://ro.betano.com/api/sports/upcoming/calendar/FOOT/?timeZoneId=UTC&day=<UTC midnight ms>&sort=Leagues. Validate exact source, MRES typeId 1, no handicap, 1/X/2, stable market and selection IDs, participant IDs, kickoff, and prematch status. Ignore promotions and two-way markets. Do not infer missing market means suspension.
- Cloudflare Browser Rendering verified the calendar and its next-day route. Use Vercel Chromium only as a separate approved diagnostic, never to circumvent a denial. Locate the native incremental stream through observed normal browser traffic or licensed provider documentation before enabling subminute collection.
- D1 sb-betano-ro-direct-v1 is physically separate. Source and receipt time are distinct; HTTP age or cache data is not provider event time. Missing source timestamp remains unknown. Preserve first observed opening immutably, append only changes, track market availability and freshness separately, quarantine identity changes. Store only verified prematch MRES rows.
- Exact detector: former underdog drops >=50%, former favorite rises >=100%, strict reversal, same valid triple. First detection per event and kickoff, no threshold changes, separate source key. Shadow only until quality gates pass. No automatic claims about predictive value.
- Match crosswalk: exact Sportradar ID and kickoff within 120s, verify orientation and team names, reject ambiguous associations. Keep aliases under review, never modify Superbet or OddsPlot raw rows. For each source record first observed threshold time and source timestamp if provided; unknown ordering must remain unknown. Compare at same timestamp, and separate own-detector-time recoil from common-clock recoil.

## Low latency and observability
- Staged minute cron, one successful complete 48h calendar (up to three UTC date pages) at a time; bounded lease, stop on auth errors, backoff Retry-After on 429/503. Do not increase request rate without verified provider limits and timestamp/age measurement.
- Native stream if documented/observed and licensed; reconcile with REST; record event/provider/receipt/store/detection/notification times, p50/p95/p99, disconnects, age, coverage, duplicate and identity errors. Distinguish stale repeats, unavailable markets and capture gaps. Never label the poll cadence as actual source latency.
- Minimum release gate: repeat successful direct collector runs, verify source freshness, compare source UI sample across small leagues, test reconnect and suspension/reopen, ensure no writes to existing D1. No production notifications while SHADOW or alerts disabled.

## Independent ledger and score
- Virtual 50 RON per detection, unique source/event/kickoff key; no real bets or account credentials. Independent settlement and financial reports. Verified 90-min score only; draw is LOSS for simulated team-win ticket but report DRAW separately for outcome statistics. Postponement/abandonment reviewed or voided with evidence; corrected results enter REVIEW. Do not settle on an unverified score, extra time, or penalties. Hold outbox until full end-to-end testing.
- Integrate live score/minute from existing authorized ScoreAlarm/Sportradar integration after identity verification; keep live and verified final separate. Betano-only fixtures must have independent validated score source or remain pending.

## Android (RC94 baseline, verify installed build first)
- Preserve package ro.drix.pulse, original signing key, Compose/Apple Sports design, existing sections and navigation. Never build from old main or change original signing identity.
- Unified native provider tabs/cards: Superbet / Betano / OddsPlot. Add Betano Top 3 using identical documented SB rank definition (not invented), radar, detail screen, full 1X2 graph with timestamp and gaps, archive, separate virtual ledger and financial report. Keep OddsPlot Top Movers independent. Distinguish no offer, suspended, delayed and stale. Do not resurrect removed features.
- Single reusable native card/graph layout, source badge and provider-specific IDs. Preserve source-specific navigation and correct back behavior. Three-source comparison shows exact times and source coverage, not merged quotes.
- Notifications and widget/Now Bar: unique source/event/kickoff/kind/version key, source label, detection timestamp and live/settlement context; dedup independently, no duplicated notification on refresh. Use existing authorized transport and vibration after validation. Historical imports never send live alerts.
- Test native navigation, no empty screens, offline/recovery, notification permissions, widget, scores, duplicate handling, settlement corrections, original key verification. One release APK only after backend and Android end-to-end tests, signed by original key. Do not generate intermediate user APKs.

## Executed state, 15 Dec 2026
- D1 and Worker created independently, real initial Browser Rendering import: 206 valid football fixtures / 210 observed; 3 no standard 1X2, 1 explicitly suspended. Cron registered every minute; autonomous execution and source latency not yet verified.
- Exact threshold synthetic tests HOME/AWAY, single-condition exclusions, dedup and virtual 50 RON settlement test passed; QA rows removed. Production alerts and real score settlement disabled.
- Initial crosswalk: 169 exact ID/time candidates, 40 strict names/orientation verified, 129 held for alias review. No raw writes to Superbet/OddsPlot.
- Android baseline inspected: feature/sb-radar-rc94-match-polish, versionCode 404. APK work, direct incremental stream, autonomous runtime verification, Vercel probe, live score and notification/widget integration are open release gates.
