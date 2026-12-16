# Direct PUSH validation: 2026-12-16
Status: offline validation utility only, not a connected transport or production integration.
- ElitBet: prior conversation reported SSE/SignalR handshake, two prematch subscriptions and updateEvents; exact URL, subscription schema and numerical 1X2 payload not recovered. D1 source validation label SSE_SUBSCRIPTIONS_REST_1X2_VERIFIED confirms recorded stage only, not live transport.
- Nesine: D1 source label REST_1X2_DELTA_PRICE_VERIFIED; current snapshots expose version counters. No verified streaming endpoint.
- D1 direct_transport_state_v1 has no rows for these two operators as of 11:13 UTC. Existing REST remains unchanged.
- Need operator-authorized endpoint, credential/scope and actual capture with documented revision/sequence semantics. An internal APPROVED flag does not by itself establish the permission scope of a new transport.
- Validator consumes only normalized, complete 1X2 captures with verified identity and genuinely comparable revisions. It assumes contiguous sequence semantics per fixture; do not manufacture sequences or apply it to a global sequence stream without adapting the contract. Disconnect requires new REST seed. Tests are synthetic and not proof of live PUSH.
- No production deployments, no APK change, no production alert or detector activation.
