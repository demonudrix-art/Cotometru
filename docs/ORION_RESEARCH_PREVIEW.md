# ORION AI — research preview

Native Android tab, separate from existing Radar and Slip. This branch is a preview, not production deployment.

## Backend contract (not yet implemented)
GET /api/orion/research on the existing authenticated SB Radar origin. Reuse existing device/session authentication, deny unauthenticated access, never expose private tokens. Response must be JSON with source=ORION_AI, simulation_only=true, updated_at, summary, metrics {roi_display,win,loss,void,pending}, pending[], history[]; each entry has label,status,date,detail. Return only the authenticated user's authorized research ledger. No real-money actions. Missing endpoint shows explicit unavailable state.

## Follow-up acceptance criteria
- Immutable prospective simulation ledger, ORION_AI tag, separate ROI denominator, no retrospective edits, voids accounted for, no real-money operations.
- Dots supplies research reports using an approved authenticated integration; no assumption of a programmable Dots API.
- Explicit opt-in informational notifications, deduplication, quiet hours; no encouragement to place bets.
- Separate pending/history, verified settlements, reconciliation; no automatic activation of old filters.
- Test navigation, sign APK with original signing identity and verify update compatibility before production release. Existing CI generates unsigned APK only.
