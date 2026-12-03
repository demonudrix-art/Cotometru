# Android ORION paper notifications
Only new entries in the production ORION paper ledger, a licensed owner device with explicit device opt-in, no website links/actions, no bets or payment, no broadcast. No new Cloudflare schedules or Firebase service credentials. This branch is integration source only, not a deployment.

## Verified host patch points

1. Apply `notification-schema.sql` only in ORION production D1. Config creates a disabled singleton with null activation timestamp. Keep the primary SB Radar schema untouched.
2. On the existing Android-origin Worker, import `makeOrionPreferenceHandler` and construct it once using its native `mobileWho` and existing `hasPrivateAnalytics` functions. Before the generic /api fallback, route the exact parsed path `/api/orion/notification-preference` to that handler. Use existing ORION_DB binding (not Firebase). Keep the existing research route and other paths unchanged. Authenticated defaults off; GET only reads, POST accepts exactly one boolean value in JSON. No device ID from request body. Response `{source:"ORION_AI",enabled,enabled_at,quiet_hours}`. Invalid auth is 401/403; unavailable is 503. Leave the feature disabled until compatible client rollout.
3. On `sb-radar-push-v1`, import `dispatchOrion` and `makeOrionFcmTransport`; add only a no-argument method to the existing internal `RadarFcmInternal` class. Do not edit the existing `deliver()`, `tick()` or public fetch handlers.

```js
async deliverOrion() {
  const env = this.env;
  return dispatchOrion(env, makeOrionFcmTransport(env, {parseServiceAccount, getAccessToken}));
}
```

Preserve all original bindings and reuse existing Firebase credential only inside its current Worker. Add a binding named ORION_NOTIFY_PROD_DB pointing to production ORION D1, not staging. ORION_FCM_ENV must be production, ORION_FCM_MIN_VERSION must match released client (2.3.70), ORION_FCM_ENABLED must remain unset/0 while staging or until root confirms compatible signed client and opt-in. Honor master config `enabled=0`. Current upstream `FCM_COREA_ONLY` pause blocks ORION by default. Keep pause row unchanged. Optional ORION-only environment exception ORION_FCM_ALLOW_DURING_COREA_ONLY=1 needs an explicit rollout decision; it cannot bypass an arbitrary global pause.
4. Bind the existing private `RadarFcmInternal` service entrypoint to a new name (ORION_FCM) on the already-scheduled ORION runner only. After ledger operations, call `await env.ORION_FCM?.deliverOrion()` in its existing scheduled path; catch errors separately so notification failures never affect writing or settlement. No new public route, test send, cron, or invocation of ordinary .deliver(). Preserve runner settings and schedule.

## Delivery invariants
10-minute maximum age and transport TTL never extending beyond remaining freshness or prematch kickoff; no tickets created during quiet hours are replayed. Full suppression between 22:00 and 05:00 Europe/Bucharest with DST. Conditional claim protects both clocks, active switch and atomic rolling caps 2/hour and 4/24h/device; at-most-once after uncertainty, no silent replay. Device recipient must still be authorized/active/nonblocked/on compatible version. Push uses NORMAL and sends data only: stage ORION_NEW_SIM_TICKET, source ORION_AI, simulation_only=true, paper_only=true, safe ticket_id/fixture/created_at; no odds, private notes, credential, or URLs. A provider 2xx is recorded as ACCEPTED, not device receipt.
Rollback: turn ORION_FCM_ENABLED off or set ORION config enabled=0 with activated_at=NULL, retain claim evidence, revert only versioned integration if needed. No polling of old or staging tickets. Future activation uses fresh server timestamp; current paper tickets pre-dating that are never resent.

Run `node --test server/orion-research/orion-notifications.test.mjs` (Node 24; in-memory SQLite, mocked FCM, no live push). Device proof remains a later explicitly authorized integration check after use of signed Android update.
