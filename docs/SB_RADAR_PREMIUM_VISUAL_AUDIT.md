# SB Radar — Premium visual system (RC112 audit / RC113)
Date: 2026-12-16. Baseline: RC112 build 422; owner screenshot confirms Sneak Peek layout. Source audit, not a physical-device certification. No backend, odds, thresholds, auth, settlement, notification or collection changes.

## Shared rules
- Preserve the approved Sneak Peek source exactly. Native system font / Roboto fallback in WebView; page titles 26sp, team names 17–21sp, section headings 16–18sp, primary values 20–32sp, secondary text 11–12sp. Avoid tiny primary labels.
- Background #0B1018, cards #192331 to #111A26, inner surfaces #101A27, text #F6F8FC, muted #B7C4D4. Operator accents Superbet #FF3449, Nesine #FFD000, ElitBet #A0C040; original logos retained. Green/amber/red convey actual status, not probability.
- Rounded 20dp cards, 12dp inner surfaces, 8–12dp gaps, 12–14dp edge/card padding. Compact details on demand. Preserve text scaling and meaningful empty/error/stale states.
- Motion: 340ms single-route enter; gentle 0.98 press response; no decorative full-screen animation loops; respect system animator settings. Radar sweep remains functional visualization.

## Audited active paths and decisions
| Surface | Finding | RC113 treatment |
|---|---|---|
| Home | Provider cards unlike each other, verbose technical subtitle | shared provider radar entries, consistent order, actual active count where available |
| System Pulse | Long errors cramped in half-width cells | full-width warnings first; operational rows compact; no hidden errors |
| Top 3 | Direct operator expanded list repeats top cards | compact remainder after carousel; provider-tinted page; clarify source header |
| Sneak Peek | Owner-approved compact comparison | byte-identical function retained |
| Extreme radars | Shared radar exists; inconsistent entry design and direct headers | shared access cards and tint; geometry and detector unaffected |
| Direct match | Stacked text header unlike Superbet | shared SportsMatchHero; verified live/final/unknown states and provenance, initials if no club crests |
| Direct chart | 132dp graph with no vertical value labels | taller chart, odds axis and actual time range; do not substitute detection time for quote change |
| Superbet match | Native shared hero, four main tabs, nested chart/replay and news/timeline | shared header improvements; preserve functionality |
| Tickets / results | Real ROI and paper results already separate but different UI | keep explicit virtual labels, retain real ledger and all existing controls |
| Wallet | WebView ROI/history typography differs | scoped local CSS palette/spacing/typography; no ledger or DOM changes |
| Profile | WebView account/device/admin/settings forms | scoped CSS and responsive inputs; no auth or form changes; native migration not done |
| Bottom nav | 70dp bar, tiny 9sp labels, excessive bounce | 62dp bar, 10sp labels, subtle selection, reduced-motion gate |
| Widget | Transparent root and existing styles; inconsistent Top 3 value tint | provider-specific tint; no change to layout capacity or state logic |
| Notifications | Existing FCM/receipt and full-screen compatibility code | inspect only; no alert changes, no claim of actual delivery |
| Legacy / admin | Compatibility screens exist, retired features excluded from current primary tabs | do not reactivate or delete; not fully visually certified |

## Validation gates
Build and original signing; inspect actual Samsung screenshots at normal and increased font size; all 3 Top 3 tabs + expanded list; all 3 radars; exact match links; live, final, unknown and no-data states; chart axis + missing timestamp; wallet/profile forms and keyboard; reduced motion; widget sizes and update; confirm no regression to Sneak Peek. Pending device tests. Do not equate compilation with visual validation.
