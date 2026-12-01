# CUTREMUR — Seismic Odds Reversal / research V1

## Master prompt / execution contract
Investigate historical pre-match odds changes using archived observations and verified regulation-time outcomes. Keep descriptive market observations separate from forecasts. Never treat a falling quote as evidence of insider information or a guaranteed result. Do not emit wagering prompts or populate a betting slip.

1. Reproduce the frozen V1 definition in audit-v1.sql on bounded date windows. Deduplicate by event; record coverage and missing results.
2. Keep the first observed quote distinct from the actual market opening quote. Use UTC for storage and Europe/Bucharest for display. Exclude invalid prices and observations at or after kickoff.
3. Validate timestamps, source identity, 1X2 market status and result scope. Avoid leakage from future snapshots. Distinguish an observed reversal from a forecast.
4. Use held-out chronological periods and report uncertainty; do not promote a retrospective finding into a prospective claim.
5. Present a separate read-only CUTREMUR research panel, with observation counts, verified results, missing results, and historical price curves. A compact Sneak Peek entry may describe archive coverage and data quality; no urgency or wager recommendation.
6. Reuse existing collection and settlement processes rather than add independent high-volume collectors. Technical watchdog A checks collector freshness, B checks duplicate/out-of-order observations and invalid quotes, C checks result reconciliation and read budget. These are service-health checks, not wagering alerts.
7. For future deployment, inspect the real UI and worker routing, test on staging, confirm a bounded D1 read budget, and preserve rollback. Do not schedule broad repeated scans; audit bounded partitions on demand and cache historical aggregates.
8. Stop promotion when coverage is insufficient, temporal stability fails, or a source is degraded.

## Status
Audit query executed on four chronological windows for November 2026. A descriptive research result is not proof of predictive power or profitability. No production feature, cron, push notification, or slip integration is activated by this branch.
