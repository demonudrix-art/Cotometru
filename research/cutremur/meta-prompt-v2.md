# CUTREMUR V2 — master research and integration contract

## Mission
Maintain a descriptive, retrospective archive of observed pre-match 1X2 price reversals; distinguish observed bookmaker prices from actual double-chance quotes. Do not convert a retrospective hit rate into an immediate wagering instruction or treat a historical sample as a guarantee.

## Reconciled baseline (1–30 November 2026)
55 observed events, 54 resolved in regulation time, 40 WIN, 14 LOSS, 1 postponed.
The archived V1 threshold remains frozen. The first observed quote is not necessarily the actual opening quote. The timing strata are:
- 0–30 minutes: 8/11
- 30–120 minutes: 15/20
- 2–6 hours: 8/11
- 6+ hours: 9/12
These are descriptive strata at first detection, not a comparison of alternative entry times. No time interval has established a prospective advantage. Prices on 1X/X2 at detection are missing. ROI is not computable from hit rate.

## Pipeline
1. Keep the existing primary D1 collector and event catalog. No additional high-volume scanning.
2. Enforce unique event IDs, timestamp ordering, positive finite prices, market status and correct kickoff.
3. Reconcile regulation-time scores separately from penalty shootout and extra-time scores. Postponements remain unresolved/excluded until confirmed; retain source links.
4. Save an immutable audit record for each event, including source, timestamp, observed 1X2 prices, result scope and outcome. Leave missing actual double-chance quotes null.
5. On a separate chronological holdout, measure calibration and coverage with thresholds frozen before results are known. Compare with a baseline; never select the best-looking historical subgroup as a proven rule.
6. Display a read-only archive section and a compact summary for Sneak Peek. Include counters, missing data, source status, accessible motion and clear retrospective-only status. Do not present an action prompt, wager, or urgent gambling notification.
7. Technical watchdog A checks collector freshness, B checks invalid/duplicate/out-of-order observations and C checks reconciliation and read budget. Use existing infrastructure; fail closed and keep health events distinct from sports observations.
8. For production integration, identify the exact active worker/UI source and route, run syntax and regression tests in staging, obtain a reversible rollout and verify the actual mobile UI. Never delete existing historical records to hide a tab.
9. Verify GAP/Golden disablement separately for archive visibility, FCM, Twilio, and Slip. Current D1 observations: GAP live enabled=0, phone_enabled=0, auto_slip_enabled=0; GAP prospective enabled=0; shared notification pause scope FCM_COREA_ONLY; triple Twilio enabled=0; auto mode enabled=0. Do not affect X57/Corea. Archive visibility has not been changed.
10. Android CI currently assembles an unsigned APK. An installable update requires the same authorized release signing certificate as the installed app and successful build/test verification. Do not claim a signed APK from unsigned output.

## Actual state
- D1 audit rerun and external results reconciliation completed.
- november-archive.json records 55 observations and public sources for seven exceptions.
- index.html displays the historical archive with computed counters, filters, and motion respecting reduced-motion preference.
- No production deployment, scheduled watchdog, FCM change, or signed APK in this branch.
