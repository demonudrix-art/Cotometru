# AISI research preview RC136

Read-only Android research module. Uses verified prematch first-observed / latest odds from existing shared ranking cache. Match detail reuses existing history endpoints only when opened. No new provider polling, no changes to official extreme detector, push, widgets or settlement.

AISI = absolute 50 log2((current home/away)/(baseline home/away)); TV = half L1 distance between normalized implied probability vectors in percentage points. ΔX = change of pX - sqrt(p1*p2). Archive points are anonymized derived coordinates from 24 cases labeled FixedMatch=1; model-to-market baseline differs from live observation-to-observation. Standardized two-feature neighbors are descriptive only, no match-fixing probability or financial-volume inference. Coverage limited to rows already served by existing ranking endpoints. No full-catalog detection or server-side AISI archive in this preview.

Acceptance checks: Al Duhail Nesine 1.29/3.98/4.47 -> 2.58/3.01/1.90 yields AISI 111.71 and TV 30.90 pp; identical quote yields zero; invalid odds and post-kickoff quote unavailable; source-specific native identity required; stale ranking rows hidden; 24 archive points; archive reference caveat shown.
