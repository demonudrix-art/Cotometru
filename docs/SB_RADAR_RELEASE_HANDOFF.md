# SB Radar — release handoff and recovery protocol

Last verified checkpoint: 2026-12-16.

## Latest verified Android release

- Version: 3.0.0-rc107-direct-rest-pipeline / RC107 / build 417.
- Application ID: ro.drix.pulse.
- Android source branch: feature/sb-radar-direct-feed-v1.
- Build commit: 523df5c1f193bf1163b79c6cbff66dca11195dcb.
- Project: android/sb-radar/.
- Version file: android/sb-radar/app/build.gradle.
- Workflow: .github/workflows/build-sb-radar.yml.
- Successful workflow run: https://github.com/demonudrix-art/Cotometru/actions/runs/49762056308.
- Unsigned artifact ID: 16981547681.
- Public apksigner tool artifact ID: 16981113715.
- Signed release filename: SB-Radar-RC107-build417-Direct-REST-Pipeline-SIGNED.apk.
- Signed file SHA-256: fd489fda29c1539a310adcfa90b7d6c88bec14ec7af36086091be686856343be.
- Release certificate SHA-256: 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1.
- Verification: apksigner verify succeeded for RC106 and RC107, certificates match, and all 186 non-META-INF ZIP entries match the CI unsigned APK.
- Signed APK was recovered from the owner's ChatGPT file library. This public repository does not store the private signing key or its password.
- RC107 implements the direct REST pipeline. Production PUSH and physical-device alert delivery are not yet validated.

## Required recovery sequence before declaring BLOCKED

1. Read this checkpoint and the recent conversation context.
2. Enumerate recent Actions runs across ALL branches (not only main), including successful runs, head SHA, head branch, and artifact IDs. Inspect .github/build-info/sb-radar.json on the relevant branch if present.
3. Enumerate repository branches with pagination. Do not assume a branch is named after the RC number. Inspect the repository tree on the actual build commit.
4. Inspect android/sb-radar/app/build.gradle for versionCode and versionName. Do not roll back to an older branch solely because the latest version is not in its name.
5. Inventory the owner's file library by filename and pagination (not semantic search alone) for the exact signed APK. Prefer an already verified signed file over rebuilding or re-signing.
6. If changes are genuinely missing, edit the correct source branch and trigger the existing GitHub Actions build through its configured push trigger. Lack of a local Android SDK is not a reason to stop.
7. Download the CI artifact. If a signed copy already exists, verify it with apksigner and compare its non-signature ZIP contents to the CI APK. Otherwise sign only in the authorized secure environment with the original private key; never put key material or passwords in Git, logs, or public storage. Verify application ID, incremented build, certificate, and APK integrity.
8. Save the verified signed APK in persistent owner-accessible storage, update this checkpoint, and deliver an actual verified download link. Do not call a build delivered until the file exists and the link is available.
9. Distinguish source implementation, successful CI, verified signing, deployment, and actual device/runtime validation. Do not claim PUSH or notification delivery solely from CI success.
10. If still blocked, report the exact missing prerequisite and evidence of the preceding checks. Do not request the owner repeat project details or upload files that are already available.

## Update after each release

Update the version, branch, build SHA, workflow run, artifact IDs, signed filename, file digest, certificate fingerprint, storage location (without private links or credentials), and runtime validation status. Preserve the previous working build and never overwrite it with an unverified artifact. Keep this handoff accessible on main even when development takes place on a feature branch.


## RC108 progress checkpoint — 2026-12-16

- Latest signed verified release remains RC107 / build 417 until RC108 is signed and verified.
- RC108 build 418: branch feature/sb-radar-rc108-operator-parity; Android build commit a58ad217c9bc8f0a358de08afda8a4be0a85d83c; workflow run https://github.com/demonudrix-art/Cotometru/actions/runs/49769165926 (completed/success); unsigned artifact 16983458494, signer tool 16984781437.
- Unsigned APK SHA-256: 034a76f2174cfe372759ad16eefc403672f128f6bd859e2a5bd71e87b295a07a; APK archive integrity OK. Not installable as a signed update. Original private signing key unavailable in this session; do not generate a replacement or claim signed delivery.
- Android: operator-specific 2D/3D radar and sweep, native match pages, Home deduplication, Now Bar removal, stronger navigation transitions, separate operator widget counts, matched live and final score display, notification receipt outbox and Android heartbeat.
- Cloudflare sb-radar-system-pulse-v1 production version 45dee21f-5731-4c95-9886-e4cc8c1a10ee; rollback d1a41408-488a-4963-b0cd-53d913a1b586. Exact deployed modules backed up in branch commit fc74c9cf2a547f287d27db97b39ee185f05a50e7 under workers/sb-radar-system-pulse/src/. Direct D1 tables direct_mobile_heartbeat_v1 and direct_rest_receipts_v1 created. Per-source guardians now report actual collection and REST detector age, coverage, overdue settlement, app heartbeat, posted receipts and PUSH separately. Live score is reconciled from exact matching Superbet ID and kickoff; no false score/settlement. Original extreme threshold preserved.
- Production checked: both direct REST detectors active; identity coverage incomplete; no confirmed extreme hits or Android receipt yet; PUSH not validated. Superbet checked 220/220 valid quotes propagated, no equal-increment SSE/REST price mismatch, two identity conflicts isolated; guardian still DEGRADED. No physical-device RC108 test yet. Do not mark full end-to-end OK.


## RC108 signed release — 2026-12-16

- RC108 build 418 successfully signed with the original SB Radar release key. Signed file: SB-Radar-RC108-build418-SIGNED.apk.
- SHA-256: 424d0fbdd5946792a30a3214928f67fd92016e2de41f09096963fe2d594ed45f. Size: 8615315 bytes.
- Certificate SHA-256: 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; matches RC107. APK Signature Scheme v2 and v3 verified; all 186 non-META-INF archive entries match the CI unsigned artifact.
- Original signing materials recovered from owner's private file library (2026-11-01). Never publish private signing material or credentials. Temporary signing copies removed.
- Physical-device installation, visual inspection, heartbeat and real detection/notification delivery remain unverified. RC107 retained for rollback.


## RC108 follow-up end-to-end audit — 2026-12-16

- RC108 installed: both direct operator Android heartbeats received, notifications_allowed=1; this is not evidence of actual detection notification delivery. No direct hits or posted receipts exist yet.
- Direct REST at 10:06 UTC: Nesine 58/153 verified; ElitBet 9/48 verified. Do not equate transport health with coverage.
- Legacy OddsPlot row removed from deployed ghost-equal-alert-v1 health endpoint (deployment 8e6ffd04a3874111b24ab97253945574; rollback version a12b1137-dadf-4342-b75f-8834f034ba8c). Pulse scheduled execution now processes direct REST before evaluating health (deployment f9cdb09c80da425c94c6a49dd0b8f85e; rollback 45dee21f-5731-4c95-9886-e4cc8c1a10ee).
- ElitBet observed catalog 932 soccer fixtures, 48 details per 5 min, including January fixtures. Deployed 48h priority-window filter with 14h conservative margin for timezone-unspecified timestamps, unchanged identity verification and request cap; deployment c3059180b50e40a598232fab8825f765, rollback d75753da-1c81-4168-bd87-50dde4aaf6a1. Post-deployment cycle size and measured coverage not yet verified.
- Remaining release gates: independent per-provider processing/error isolation; measure full refresh and reject reasons; distinguish provider PUSH vs mobile notification transport; verify durable alert delivery under process death/offline/Doze and late polling (currently 6-min hit eligibility); verify identity-safe notification deep links (source+event+kickoff); validate live/final/void and postponed/abandoned fixtures; widget freshness/settlement removal and actual visual inspection; verify SSE quarantines and guardian warnings. Use isolated synthetic fixtures for test assertions, never insert fabricated production hits or alerts. No full end-to-end certification until gates have evidence.


## RC109 — pipeline reliability release, 2026-12-16

- Latest signed release: RC109 build 419, version 3.0.0-rc109-pipeline-reliability. Android branch feature/sb-radar-rc109-pipeline-reliability; build commit e3184e0cac4cb47b178ce7a3a1c0eda08ee59e79; successful Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49773731669, unsigned artifact 16985469892, signer artifact 16987031562. Signed filename SB-Radar-RC109-build419-SIGNED.apk, 8,927,244 bytes, SHA-256 47dc45a3d462962732f409884ad8ccbdd7c82d739703ee3aef4808ed4e56da92. Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; v2/v3 verified; 186 non-META-INF entries equal CI unsigned APK. Signing material recovered privately and temporary copies removed. Delivered in conversation. RC108 retained for rollback.
- Deployed exact source snapshots archived on RC109 branch at b7fc30a4de2ad79f6ebe6c01513116d0d680783f under docs/deployed/rc109/. Do not overwrite with stale RC108 source.
- System Pulse production version c5c6a87d-852b-49c0-a027-25354022da6e, previous abfc0cdd-c3d3-49a0-bc62-6c804ae0cbfa; earlier before this work f9cdb09c-80da-425c-94c6-a49dd0b8f85e. New D1 run-health and settlement-review tables, per-source try/catch, observation snapshot guard, reject reason counts, exact match endpoint, strict Superbet comparison freshness, eligible pre-kickoff alert recovery. Direct fixture aliases: 74 approved exact fixture-specific pairs, verified by matching Betradar ID, kickoff, ordered original names and exact SB fixture; no fuzzy matching or thresholds changed. Do not blanket approve remaining mismatches.
- Direct diagnostics version 36a99b34-a2cb-4c99-bbf4-eeb1555cc77b, previous ef24311e-b016-4465-bfd6-09af000e1028; original before this work c3059180-b50e-40a5-9823-2fab8825f765. ElitBet 48h priority, 32 known oldest-first plus exploration within accepted time window, no increase per-batch cap, preserve 403/429 guards. Cron configured */2 vs */5; pulse * vs */2. At 10:26 UTC still measured old cadence; configuration alone does not establish effective frequency. Recheck actual receipt timestamps, backoffs and coverage.
- FCM worker sb-radar-push-v1 production version 6da197c8-65b5-4d19-8122-4d80107dafd2, rollback 71c39569-72a0-4baa-aa4e-b5c8748b725d. Added independent direct outbox dispatcher using existing owner auth and existing cutremur notification config; data-only wake triggers RC109 WorkManager and authenticated API refresh, not an injected synthetic detection. Enqueue only for RC109+ registered devices. Server acceptance and app posted receipt distinct; no real alert delivery certified. Exact source+event+kickoff notification links, separate hit and settlement IDs, delayed alert recovery before kickoff, terminal results review for ambiguous/abandoned/rescheduled cases rather than fabricated VOID.
- Real post-deploy D1 at 10:26:26 UTC: Nesine 132/153 accepted vs 58/153 before, including 74 aliases; remaining 21 rejected (12 ordered team mismatch, 5 no Betradar match, 4 no SB at kickoff). ElitBet 36/48 accepted; 6 outside 48h and 6 ordered mismatch. Latest exploration filter not yet observed on real new cycle. FCM direct dispatcher executing OK, eligible 0, sent 0, posted 0; no direct real hits yet. Provider PUSH still unverified, distinct from mobile FCM transport. RC109 physical-device installation, visual inspection, FCM receipt, live/final/void and Doze test pending. Superbet protection not changed; guardian remains warn on quarantined identity issues. No full end-to-end certification.


## RC110 — Top 3 and Sneak Peek parity, 2026-12-16

- Latest signed APK RC110 / build 420 / 3.0.0-rc110-top3-sneak-parity. Branch feature/sb-radar-rc110-top3-sneak-parity; build commit 023a486d3a864d111c34e2bda654a1b2ddcdd3e0; Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49775872757 succeeded; unsigned artifact 16987098142, signer artifact 16987043252. Signed filename SB-Radar-RC110-build420-SIGNED.apk, 8,922,949 bytes, SHA-256 e8521f2c67c7b7a03498d884221fe1c838ebe6cd141fba9755ee0e5cffa04437. Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; v2/v3 and all 186 non-META-INF CI entries verified. Temporary private signing material removed. RC109 retained.
- Direct Top 3 now uses native HorizontalPager with provider colors, page position, clickable dots and exact operator match details; full list remains expandable. Sneak Peek shows kickoff, operator-specific detail navigation and expandable comparisons. Physical UI not yet tested on RC110.
- System Pulse deployed version 8ca7b592-b6d3-4d12-8cbb-d81323759632; rollback c5c6a87d-852b-49c0-a027-25354022da6e. Exact deployed modules archived at d782b8b0833f62792be19086833992368b27517f in docs/deployed/rc110/sb-radar-system-pulse-v1/. Sneak Peek uses real Superbet current ranking order and feed availability, source-specific rank with exact event+kickoff, catalog uniqueness and quarantine exclusions, fresh valid 1X2 odds, operator IDs and distinct observation times. No detector thresholds changed. Do not equate operator progress metrics before/after inversion. At 10:34 UTC independent D1 reconstruction yielded 8 matching fixtures, 1 common Top 3 (Pharco–Tanta, Nesine #1 / ElitBet #1) and 5 fixtures with all three operators. This is data-layer verification, not a physical-device/API-response test.
- RC109 mobile heartbeats confirmed for both sources with permissions; at 10:32 UTC Nesine 130/151 accepted and ElitBet 36/48; direct FCM dispatcher OK with zero eligible events and zero posted receipts. Collector new two-minute cadence observed 10:30:16 and 10:32:16; no direct provider PUSH or real alert delivery certification. Superbet latest SSE crosscheck 217 same-increment matches, zero price mismatches, one identity conflict; guardian remains degraded for integrity/coverage warnings. Preserve exclusion controls.


## RC111 — visual parity, 2026-12-16

- Source committed: feature/sb-radar-rc111-visual-parity, commit 4d234d6f4b3915ceb7081d9893fa73e62ef349d9, version 3.0.0-rc111-visual-parity / build 421. GitHub Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49778291020; last checked in progress. Do not mark signed or installable until artifact verification and original certificate signing. RC110 build 420 remains last verified signed release.
- RC110 installation confirmed by owner screenshots at 12:40–12:41 RO: Nesine and ElitBet horizontal carousels and provider colors visible.
- RC111 uses shared Top 3 current card for all three operators, compact expandable technical panel, separate receipt/confirmation and last quote change, separate 1X2 deltas. Preserves native detail navigation and Superbet graph/news/praguri. No backend/detector changes. Physical device test pending.


### RC111 signed release verification
- Build 421, version 3.0.0-rc111-visual-parity, CI run 49778291020 completed successfully. Unsigned artifact 16987453434; apksigner artifact 16987363721.
- Signed APK: SB-Radar-RC111-build421-SIGNED.apk; 8,922,949 bytes; SHA-256 c748030bc176b5a7d4bfe247909bc4d04a0430c7776af8d60923f978e3a5148a.
- Verified original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; RSA 4096, v2/v3 signatures; all 186 non-META-INF entries exactly match unsigned CI APK. Temporary private signing material removed. RC110 retained for rollback. RC111 now latest verified signed release; physical-device visual inspection pending.


## RC112 — compact Sneak Peek, 2026-12-16
- Source branch feature/sb-radar-rc112-sneak-cards, commit d78916221d4a443648a02d5bcb3d2a077cf16567, build 422. Replaces long expanded Home comparison list with single-match horizontal pager, aligned operator/1/X/2 columns, true Top 3 rank badges, navigation, expandable timestamps. Recomputes common Top 3 only from fresh valid unique operator rows, with existing per-source freshness limits. No backend changes. RC111 remains latest signed release until CI, original signing and verification complete. Physical-device review pending.


### RC112 signed release verification
- Build 422, version 3.0.0-rc112-sneak-cards; CI run 49779658160 successful. Unsigned artifact 16989811169; signer artifact 16991085093.
- Signed APK SB-Radar-RC112-build422-SIGNED.apk; 8,960,012 bytes; SHA-256 e9c235502837f4bd46098d56597d6a64a813563ba711c8a544b543f8b682d330.
- Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; RSA 4096, v2/v3 verified; all 186 non-META-INF entries match CI unsigned APK. Temporary private signing material removed. RC111 retained for rollback. RC112 latest verified signed release; physical-device visual inspection pending.


## RC113 — premium visual system, 2026-12-16
- Owner approved RC112 Sneak Peek screenshot at 12:57 RO. Preserve its exact source; RC113 source comparison verified byte-identical Sneak Peek implementation.
- RC113 / build 423 / 3.0.0-rc113-premium-system; branch feature/sb-radar-rc113-premium-system, commit b1577aba57306fb47d638ada4ca3367d2b69ed14, Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49781592503. Build in progress at last check; RC112 remains latest signed installable release until CI and signing verified.
- Full source-level visual audit and design rules: docs/SB_RADAR_PREMIUM_VISUAL_AUDIT.md on RC113 branch. Uniform provider radar entries, warning-first health display, compact direct ranking list without duplicate top cards, shared direct/SB match hero, odds chart axis and labels, local scoped Wallet/Profile WebView CSS, compact bottom navigation and restrained motion, widget operator accent. No backend or detector changes. Wallet/Profile remain WebView; compatibility and notification visuals not fully device-certified. Device screenshots and accessibility/keyboard/reduced-motion tests pending.


### RC113 signed release verification
- Build 423, version 3.0.0-rc113-premium-system; CI run 49781592503 successful. Unsigned artifact 16991556533; signer artifact 16991761352.
- Signed APK SB-Radar-RC113-build423-SIGNED.apk; 8,960,012 bytes; SHA-256 79b6504e84f1880a7e7943434d28b767b37ee393e969a568fe6d3626e0c178ea.
- Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; RSA 4096, v2/v3 verified; all 186 non-META-INF entries match CI unsigned APK. Temporary private signing material removed. RC112 retained for rollback. RC113 latest verified signed release; physical-device visual inspection pending.


## ElitBet PUSH shadow deployment — 2026-12-16
- Actual public OddsTech SignalR transport verified via browser: negotiation HTTP 200, SSE connected, handshake and both prematch subscriptions acknowledged. 14-second second test: 3 updateEvents and 2 updateOdds frames; 0 errors. Numeric field schema verified in public client, but matched 1X2 selections and provider revision/sequence proof not yet demonstrated.
- New isolated Worker sb-radar-elitbet-sse-shadow-v1 deployed (deployment 6c30408e2cfe47cc929cb980da0892b7), cron * * * * *, bounded 35-second captures. D1 direct_elitbet_push_health_v1 and direct_elitbet_push_samples_v1. At 11:39:15 UTC health NOT_STARTED, zero samples. Preserve backoff and separation from production. Existing REST remains source for operational detector and all Android surfaces. No new APK. Code and diagnostics: branch feature/direct-push-validation-v1, commit 50437c2e187983a79b6510a5b11cfc92d89c7f9b, docs/DIRECT_PUSH_VALIDATION.md. No claim of continuous capture or production PUSH validation.


## ElitBet hybrid SSE / REST priority deployment — 2026-12-16
- Old bounded server shadow probe completed at 11:45 UTC with HTTP 200, both subscriptions ACK, 5 updateEvents, 1 updateOdds, 3 numeric patches, zero linked 1X2 seeds; no false promotion.
- Upgraded existing sb-radar-elitbet-sse-shadow-v1 Worker in place (legacy script name only), version f24094cc-f027-4cd4-93d0-abea2d00574d, prior 6c30408e-2cfe-47cc-929c-b980da0892b7. Durable Object STREAM / ElitbetStream, one named instance, 8-minute SSE sessions with automatic reconnect and minute watchdog, D1 heartbeat every 15s, access guard and 401/403 stop, 429 backoff. At 11:46:59 UTC D1 confirmed HYBRID_CONNECTED, HTTP 200, two ACK, 12 frames, 5 updateEvents, zero numeric patches in new session at that instant. Reconnect and uninterrupted 24h coverage not yet proven. Source branch feature/direct-push-validation-v1 commit cddea891277122f6492a495f3d2ba49ba10a43bf.
- D1 direct_elitbet_push_signal_v1: only currently verified fresh prematch event/market identities are queued; SSE values never directly become odds or detector hits. REST diagnostics Worker sb-radar-direct-diagnostics-v1 version 54a7e5ce-1edf-4a4c-91c0-0e3d458e8460, rollback 36a99b34-a2cb-4c99-bbf4-eeb1555cc77b. Existing 48 detail checks / 2-minute lot; up to 16 of 32 known-event slots now prioritized by unconsumed fresh SSE signals. Preserve exploration and oldest-first fallback. Signal consumed only after exact REST selection/fixture match and post-signal observation; production detector still uses unchanged verified REST pipeline. No immediate triggered REST calls added; first priority lot and actual queued signal consumption pending. Archived code commit fe592e2c9cc15fef715ab037bd548d8cd78df613. No APK, Superbet or Nesine behavior changes. Direct PUSH price promotion remains disabled because comparable provider revisions and complete 1X2 evidence remain unverified.


## ElitBet minute cadence — 2026-12-16
- Diagnostics Worker version a8798723-e979-4386-b39e-39d818538a96, rollback 54a7e5ce-1edf-4a4c-91c0-0e3d458e8460. Cron replaced with * * * * * at 11:52:44 UTC. ElitBet scheduled each minute; NESINE/BWIN only even UTC minutes, original cadence retained. New D1 minute-slot lease prevents duplicate/overlap; 10-minute expiry, skips delayed events >90s, finally release. Existing access guards and 48-detail-check budget retained, maximum 16 SSE-priority slots, 16 exploration slots when available, oldest-known fallback. Theoretical 2880 detail checks/hour, 69120/day; up to 9 REST HTTP requests/minute including catalog, 12960/day, excludes SSE negotiation/keepalive. Detector already runs each minute independently, so no change to detector, thresholds, or Superbet. All matches are not guaranteed sampled every minute. Source archived commit 7742e8010af6cccada939a4f5638f1b03401e81e. Rollback must restore both previous Worker version and */2 cron.
- At 11:52:54 UTC: SSE HYBRID_CONNECTED, 173 frames, 30 numeric patches, 4 queue writes, 2 distinct queued keys, no pending; latest REST batch 48 checks, 1 SSE priority confirmed at 11:52:20, detector REST_VERIFIED_SUBSET at 11:52:37. New minute lease not claimed yet; odd-minute execution and stable cadence pending verification. No APK update required. Direct PUSH prices remain unpromoted.


## Nesine hybrid WebSocket and reconnect fix — 2026-12-16
- Nesine Worker sb-radar-nesine-ws-hybrid-v1 installed, cron every minute (11:58:20 UTC); diagnostics version 69642cd7-410e-4944-bb87-c31f81e8f8e4 confirms REST every minute, full catalog, WS hint identity reconciliation. At 12:29:40 UTC: 45 MT22 observations from 11 events, 10 distinct queued identities all consumed. REST remains verified; direct PUSH price promotion disabled.
- At 12:30:34 UTC old session closed HTTP 101 / namespace handshake accepted, WS_CLOSE_1006 after 12.14s; code used AbortSignal.timeout(12000) on WebSocket upgrade, likely aborting the upgraded stream. Fixed by clearing upgrade-only timeout immediately after response; added immediate subscription-sent heartbeat, session log (24h retention), slower retry before subscription proof and draining already received frames on close. New Worker version 330957bc-29dc-4a40-a41e-f412d8bbc1f8, prior b10a2961-b0d1-43b2-9e0a-5001f043ed90. Code archived e4157825c4ff92b06cb2160a79b64bc7d4f98a95. Existing Durable Object may be completing old invocations while deployment propagates; new-session runtime proof pending. Do not mark reconnect fixed until a session exceeds old timeout and actual market frames arrive. No detector, Superbet, ElitBet or APK changes.


## Direct fast pipeline — 2026-12-16
- Push Worker 5e6aff05-c55c-40ff-854b-97d09706e57d (rollback 6da197c8-65b5-4d19-8122-4d80107dafd2) adds internal RadarFcmInternal.deliverDirect, existing authorization/outbox claims unchanged. Pulse Worker b6ec8389-efef-4b18-9ef0-95b221006eae (rollback 8ca7b592-b6d3-4d12-8cbb-d81323759632) adds DirectFastInternal.process, FAST_FCM service binding, shared D1 lease across scheduled and RPC runs, actual completion timestamp and 24h telemetry. Diagnostics Worker 2b313cb8-2aa4-4172-8293-bd06877ffb14 (rollback 69642cd7-410e-4944-bb87-c31f81e8f8e4) FAST_DETECTOR binding and post-collection RPC after both minute collectors settle. All three deployed versions and bindings checked; first end-to-end fast invocation not yet recorded at 12:46:30 UTC. Existing minute fallback remains. No immediate provider REST triggering added, no direct PUSH price promotion or detector threshold change. Archived pulse and diagnostics source under integrations/direct-feed/fast-pipeline on feature/direct-push-validation-v1. No APK change.
- Nesine reconnect repair now has runtime evidence: at 12:46:26 UTC HYBRID_CONNECTED, HTTP 101, handshake and subscription confirmed, 3 linked samples, current session started at 12:44:55 UTC, beyond former 12-second failure. Continuous 24h stability not yet certified.


### RC114 signed release verification
- Build 424, version 3.0.0-rc114-adaptive-widget; branch feature/sb-radar-rc114-adaptive-widget; build commit 8125b15494bb5549eee6629e59b3d69d981b5880; Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49820092141 completed successfully. Unsigned artifact 17012145227; signer artifact 17012160161.
- Signed APK SB-Radar-RC114-build424-SIGNED.apk; 8,943,541 bytes; SHA-256 1e7bc9405b6603f52ae1b3d4fc1efbb36e8c3e543b54d6192ccd2ee10bc0e250. Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; RSA 4096; v2/v3 verified; all 188 non-META-INF entries identical to CI unsigned APK. Temporary signing materials removed. Delivered via conversation download. RC113 retained for rollback.
- Native adaptive widget, no manual pages or style switch, compact ranks, active virtual tickets first, stale score labeling. Physical Samsung rendering, scrolling and actual live/settlement end-to-end verification pending. No detector thresholds changed.


## RC115 — Sneak Peek Research Lab, 2026-12-16
- Build 425 / 3.0.0-rc115-sneak-research; branch feature/sb-radar-rc115-sneak-research; build commit e07dc3b8aa2ac11c0cca0a3eb367beba7c1ee84b; Actions run https://github.com/demonudrix-art/Cotometru/actions/runs/49862950915 completed successfully. Unsigned artifact 17030735520; signer artifact 17030686183.
- Signed APK SB-Radar-RC115-build425-Sneak-Research-SIGNED.apk, 8,959,925 bytes, SHA-256 60437301f4c68f00caa411fcc3cebb8a25b569c7aebae374ade6b931bcd6facc. Original certificate SHA-256 774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1; RSA 4096; v2/v3 verified; all 188 non-META-INF entries identical to CI unsigned APK. Manifest package ro.drix.pulse, build 425 and version name independently verified. Original private signing copies removed. Delivered through conversation download; RC114 retained for rollback.
- New isolated Worker sb-radar-sneak-research-v1 deployed (deployment fe31ff909c4d4b2e8844a52e328a880e), cron every minute verified in configuration; source main commit 8a5788021c548aa845b83f7b8fe0c242aa8ac761. Dedicated direct D1 tables sneak_research_samples_v1, sneak_research_matches_v1, sneak_research_results_v1 and sneak_research_state_v1. Verified existing rank and identity subset, minute snapshots, retrospective completed-match summaries, 1X2 normalized probabilities, 5/15/30-minute windows, Top 3 cohorts, missing/ambiguous samples separated. No provider calls, live signals, automated betting, or detector changes. System Pulse adds fail-isolated research summary read to existing owner-authorized /v1/direct/pipeline GET; deployed version efa85772-9b72-4d84-8901-9eecb977281b, rollback b6ec8389-efef-4b18-9ef0-95b221006eae, all three bindings preserved.
- At 17:45:40 UTC independent read-only data check found 85 common eligible identities (not archived samples). At 17:48 UTC new scheduled Worker had not yet written a sample or summary; first actual cron run, device screen, and authenticated end-to-end rendering remain unverified. Do not equate cron configuration or signed APK with successful research data collection. Previous ChatGPT Audit Sneak Peek automation disabled; collection belongs to server only.
