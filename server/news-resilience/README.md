# Breaking News: isolated GDELT cooldown

Production audit 2026-12-03: eight successive 15-minute slots were PARTIAL. The GDELT branch logged five timeouts and three HTTP 429 responses. Four other feeds delivered 110 articles per run but none matched. These are separate problems; a cooldown does not, by itself, improve the match rate.

`news.mjs` is based on the live Worker version `e3a7c447-6603-482e-8ba3-4dad2eff192c`. It imports `gdelt-cooldown.mjs`. It persists policy state in the existing `sb_news_runs_v1.report_json` and reads at most eight previous 15-minute slots. No D1 migrations, extra retries, cron changes, or new paid providers. The other four RSS feeds continue to run on cooldown, and cooldown is reported as PARTIAL when they succeed. No GDELT request when there are no eligible team names.

The policy uses the stronger of local exponential backoff and a valid Retry-After (capped to seven days). The maximum number of fetches and new articles remain five and eight. Association decisions are unchanged; counts identify missing metadata, lack of concrete topic, invalid time window, no mention, out-of-window fixture, ambiguity, duplicate, retained match types and capped writes. No source and no match is promoted to the manually verified status. GDELT indexing time remains distinct from publication time.

`node --test server/news-resilience/*.test.mjs`

Controlled deployment only: upload both modules as a new Worker version, preserve existing DB binding, compatibility flags and triggers; do not make a new production Cron. Read back `/health` and verify the next scheduled run records `gdelt` and `association`, confirms four unaffected RSS feeds, and leaves `/api/news` schema intact. A 429 should have a persisted `next_at` followed by cooldown runs with no GDELT request; avoid force-triggering the live provider just to generate a 429. If regressions appear, switch back to version `e3a7c447-6603-482e-8ba3-4dad2eff192c` without removing the retained news records.
