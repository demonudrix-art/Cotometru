# Betano licensed server-to-server activation

Current state: SHADOW, collection disabled. The public website calendar returned HTTP 403 from the Worker; do not retry it by default. No browser cookies or anti-bot clearance tokens are used.

## REST configuration
Only configure values actually issued or explicitly authorized by the provider for the server-to-server integration:
- BETANO_REST_URL: approved HTTPS calendar endpoint without credentials or query parameters.
- BETANO_REST_SCHEMA: CALENDAR_V1 only if provider confirms the observed calendar data.blocks[].events[] contract and UTC day/timeZoneId/sort parameters. Other schemas require an adapter and validation first.
- BETANO_REST_AUTH_MODE: none only for explicitly approved no-header access; authorization for provider-issued Authorization header; api-key for provider-issued named header.
- BETANO_REST_API_KEY_HEADER: provider-documented header name in api-key mode.
- BETANO_REST_CREDENTIAL: secret binding, never commit or log.
- Confirm permitted request cadence and day coverage before enabling collection. Current pilot schedule: one minute, at most three calendar requests each run. Honor provider limits and stop on 401/403. No redirects.

## Prematch stream
The browser recordings demonstrate SignalR WebSocket and compressed LIVE updates; they are not evidence of the PREMATCH contract. Require provider-issued stream URL, authorization scheme, documented subscription and snapshot/delta schema, sequence semantics, rate limits, reconnect/resume behavior. Do not infer the prematch method from live method names. Keep raw source timestamps and receipt timestamps separate; reject gaps until reconciliation; never run detector from incomplete market triples.

## Release gates
1. Confirm real authorized REST success and multiple fresh collector runs.
2. Validate real football, standard MRES/1X2, selection mapping, suspension, sequence, and stream reconciliation using the licensed feed.
3. Validate scores and verified 90-minute settlement, source-specific alerts, widget and Android native UI.
4. Sign one final release with the existing key only after end-to-end testing. Do not change Superbet or OddsPlot pipelines.

HTTP diagnostics: betano_http_diagnostics_v1 stores status and selected response headers (cf-ray, cf-mitigated, content-type, retry-after, age, date, cf-cache-status); no cookies, credentials, request URL or raw error body.
