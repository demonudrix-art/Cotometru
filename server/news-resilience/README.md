# Breaking News: isolated GDELT cooldown candidate

Production audit 2026-12-03: eight successive 15-minute slots were PARTIAL. The GDELT branch logged five timeouts and three HTTP 429 responses. Four other feeds delivered 110 articles per run but none matched. These are two separate problems; a cooldown does not improve the match rate by itself.

Tested standalone policy: preserve the last GDELT state in the existing run report, respect Retry-After, back off on 429/timeouts, and do not retry in-slot. A cooldown skip is deliberate, not a successful GDELT fetch. Keep all other feeds and editorial confidence gates unchanged. Add counters for relevance, fixture alias matches, publication window, excluded duplicate sources, and verified associations. Calibrate on manually labeled samples, including similarly named teams and reports without explicit competitor details. Do not equate GDELT indexing time with publication time. No production integration or new provider in this branch.

`node --test server/news-resilience/gdelt-cooldown.test.mjs`
