# Betano RO Radar — isolated implementation plan

Status: preparation only; no production deployment or active feed.

## Invariants
- Separate operator namespace `betano-ro`; never alias an international Betano or OddsPlot feed.
- Football, full-time 1X2, pre-match. Track live availability separately.
- Separate fixture IDs, first-observed odds, source timestamps, snapshots and alert deduplication. Never use Superbet's opening odds for Betano.
- Preserve the existing Superbet implementation and external radar.
- Reuse the production detector rule implementation, after auditing it, rather than independently changing thresholds.
- Do not infer opening odds from the first observed snapshot.
- Reject ambiguous team ordering, missing draw, unverified country, stale or out-of-order data.
- No production alerts, simulated tickets or UI activation until provider identity and end-to-end data correctness are demonstrated.

## Candidate sources
1. Odds-API.io explicitly lists Betano RO: https://odds-api.io/sportsbooks/betano-ro
2. Sportal24 documents bookmaker id betano-ro and country_code RO: https://sportal24.com/docs/odds
3. OddsPapi documents its Betano shared feed with links to ro.betano.com: https://oddspapi.io/blog/betano-api-odds-access/ (validate regional identity).

## Rollout
1. Verify provider access, permission, prices, fixture coverage and actual payload; do not purchase a plan automatically.
2. Compare at least 20 fixtures across diverse leagues with the Romanian sportsbook itself; capture timestamps, 1X2 prices, event IDs and team ordering. Test suspension and reopening, and distinguish timestamps from receipt time.
3. Build isolated Cloudflare ingestion, storage and health tracking; monitor stale data, failures, coverage and latency. Start with read-only shadow collection.
4. Bind the audited detector and replay known cases, including nonqualifying cases and duplicate events.
5. Expose read-only history, graphs, health, and per-operator statistics in the existing application; maintain independent alert identity.
6. Verify backend and Android end-to-end. Enable only after evidence of correctness; keep a rollback flag.

No credentials belong in this repository. No existing production resource should be overwritten by this branch.
