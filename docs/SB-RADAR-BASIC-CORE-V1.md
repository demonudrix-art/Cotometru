# SB Radar — BASIC CORE V1
Normative technical contract, 2026-12-17. Production acceptance: PARTIAL, not a declaration of full migration.

## Active scope
Football, full-time 1X2, Superbet SSE+REST, Nesine WebSocket+REST, ElitBet SSE+REST. Independent identity: operator, native event ID, native kickoff, market and ordered selections. Persist the first valid observed quote, not an asserted opening quote; archive all validated changes. No real wagers or transactions.

## Required common behavior
1. Streaming observations are saved immediately. REST initializes and reconciles; preserve source and receipt times separately.
2. Extreme: original underdog odds decrease at least 50%, original favorite odds increase at least 100%, favorite inversion, before kickoff. Once per verified native identity. No predictive filter or editorial dependency.
3. Top 3: INVERSION V4, peak normalized probability inversion in last 6h, first occurrence of continuous peak and deterministic tie-break. Separate current odds/progress from peak. Archive every 5 minutes, including fewer than three eligible events.
4. Informational PUSH: unconfirmed, separate notification and deduplication, no official statistics or virtual ticket. Official REST: verified same native identity and qualifying 1X2; store confirmation and exact quote, never rewrite historical observations.
5. Official virtual ticket: 50 lei, immutable detection quote and identity, unique, PENDING before kickoff. Record Android notification receipt separately. Legacy SB receipt-gated tickets remain historical; migration must explicitly preserve their semantics.
6. Widget: countdown from verified scheduled kickoff; live score/minute only from verified native data, never inferred from kickoff or another bookmaker; retain PENDING until verified final. Notify actual start only on confirmed live status; WIN/LOSS/VOID only on verified final full-time market; remove terminal tickets from active widget, preserve history.
7. Keep identity quarantine, Origin Shield, blackout/clearMarkets, access limits, deduplication, retries, Feed Guardian, clock evidence, backup and results. No reactivation of OddsPlot, Betano, Bwin, News Intelligence, Sneak Peek, prospective research or retired modules. No deleting history.
8. Maintenance: SB_RADAR_MUTATION cooperative lease, ChatGPT :10, ORION :40. Compare deployments before publish, verify after, preserve rollback. FCM accepted is not Android posted or user seen.

## Production changes this round
- Native detection runs before legacy association; archives preserved first. Legacy still runs after native, for compatibility. Separate native and legacy elapsed timings.
- Superbet alert no longer performs editorial lookup.
- Bwin periodic diagnostics retired; historical data retained.
- Read-only Superbet REST proof view: `sb_basic_rest_confirmation_v1`. All 19 historical detections have exact qualifying REST triplets, including one initially SSE. View is not yet a dispatch gate.
- No new APK. RC132/442 remains the installed version.

## Acceptance blockers
- Superbet informational SSE notification requires separate Android handler and deduplication; switch official dispatch to REST evidence only when compatible and tested.
- Unify official ticket and Android receipt semantics without rewriting prior tickets.
- Native live-score endpoint/identity/minute proof missing for both providers; never use fabricated live data. Result probes exist, but actual native ticket lifecycle and settlement notification are unproven because no native official hits were observed.
- ElitBet catalog rotation covers 48 per lot; global clearMarkets requires genuine reconfirmation; do not bypass.
- Top 3 native first continuous peak timestamp and tie-break still need parity test.
- Legacy association removal only after end-to-end parity and no active consumers; integrity audit under Sneak Research still required.
- No real alert or physical Android delivery test performed. Do not mark OK solely from empty queues.

## Manifest
```json
{
  "contract": "SB_RADAR_BASIC_CORE_V1",
  "status": "PARTIAL",
  "workers": [
    {
      "worker": "sb-radar-push-v1",
      "previous": "3de389e2-5edd-4b11-a600-9222377c2280",
      "active": "5edeef20-37d7-484d-812d-2906e2a7a467",
      "deployment": "3a2684c8-c9e8-4233-9898-81e1f4825a1f",
      "created": "2026-12-17T12:42:13.021478Z"
    },
    {
      "worker": "sb-radar-direct-diagnostics-v1",
      "previous": "42aaebda-3664-4c9c-9b36-d08298eb2d62",
      "active": "321073b7-b03f-46ae-9159-60fda0b23733",
      "deployment": "b7d2284d-af49-4187-9f2d-b000eab97f6c",
      "created": "2026-12-17T12:42:23.9076Z"
    },
    {
      "worker": "sb-radar-system-pulse-v1",
      "previous": "7f9a8fe8-097d-4bce-a3c3-91c1047e60af",
      "active": "e3b19406-003e-480e-be04-77b731dadcfd",
      "deployment": "71844911-7ff6-49a4-af34-33317ca9dcd3",
      "created": "2026-12-17T12:44:49.01438Z"
    }
  ],
  "apk": "RC132/442; no new APK built in this round",
  "evidence": {
    "proof": [
      {
        "detected_transport": "REST",
        "rest_proof_status": "REST_EXACT_TRIPLET",
        "n": 18
      },
      {
        "detected_transport": "SSE",
        "rest_proof_status": "REST_EXACT_TRIPLET",
        "n": 1
      }
    ],
    "logs": [
      {
        "trigger": "collector",
        "started_ms": 1797511898508,
        "status": "OK",
        "native_ms": 12147,
        "legacy_ms": 4773,
        "legacy_error": null
      },
      {
        "trigger": "collector",
        "started_ms": 1797511867059,
        "status": "OK",
        "native_ms": 11880,
        "legacy_ms": 12995,
        "legacy_error": null
      },
      {
        "trigger": "cron",
        "started_ms": 1797511837404,
        "status": "OK",
        "native_ms": 2788,
        "legacy_ms": 2822,
        "legacy_error": null
      },
      {
        "trigger": "collector",
        "started_ms": 1797511822888,
        "status": "OK",
        "native_ms": 2147,
        "legacy_ms": 2279,
        "legacy_error": null
      },
      {
        "trigger": "collector",
        "started_ms": 1797511803122,
        "status": "OK",
        "native_ms": 7526,
        "legacy_ms": 9459,
        "legacy_error": null
      },
      {
        "trigger": "collector",
        "started_ms": 1797511772274,
        "status": "OK",
        "native_ms": 9845,
        "legacy_ms": 3074,
        "legacy_error": null
      },
      {
        "trigger": "collector",
        "started_ms": 1797511746618,
        "status": "OK",
        "native_ms": 9647,
        "legacy_ms": 12068,
        "legacy_error": null
      },
      {
        "trigger": "cron",
        "started_ms": 1797511717392,
        "status": "OK",
        "native_ms": 535,
        "legacy_ms": 553,
        "legacy_error": null
      }
    ],
    "rank": [
      {
        "source": "NESINE",
        "checked_ms": 1797511908834,
        "detail_json": "{\"mode\":\"NATIVE_LOCAL_REST\",\"ranking_version\":\"INVERSION_V4_NATIVE\",\"selected\":210,\"retained\":0,\"ranked\":210}"
      },
      {
        "source": "ELITBET",
        "checked_ms": 1797511807054,
        "detail_json": "{\"mode\":\"NATIVE_LOCAL_REST\",\"ranking_version\":\"INVERSION_V4_NATIVE\",\"selected\":48,\"retained\":48,\"ranked\":96}"
      }
    ],
    "archive": [
      {
        "source": "NESINE",
        "slot_ms": 1797511800000,
        "ranked_count": 3
      },
      {
        "source": "ELITBET",
        "slot_ms": 1797511800000,
        "ranked_count": 2
      },
      {
        "source": "NESINE",
        "slot_ms": 1797511500000,
        "ranked_count": 3
      },
      {
        "source": "ELITBET",
        "slot_ms": 1797511500000,
        "ranked_count": 3
      }
    ],
    "catalog": [
      {
        "catalog": 284,
        "checked": 284,
        "fresh_exact": 238,
        "post_clear_exact": 143
      }
    ]
  },
  "not_certified": [
    "Superbet separate SSE informational notification and REST-only official delivery gate",
    "Common virtual ticket receipt semantics",
    "Native live score/minute and actual start notifications for Nesine/ElitBet",
    "Real event Android delivery and settlement on both native providers",
    "Removal of legacy association after parity"
  ],
  "retired": [
    "BWIN scheduled diagnostics",
    "editorial lookup in Superbet notification path"
  ],
  "unchanged": [
    "Thresholds",
    "Origin Shield",
    "Feed Guardian",
    "provider request cadence",
    "historical data",
    "permissions",
    "schedule"
  ]
}
```
