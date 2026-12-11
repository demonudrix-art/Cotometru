-- Independent fixed-stake research ledger; no connection to real betting accounts.
CREATE TABLE IF NOT EXISTS external_paper_receipts (
 match_id TEXT PRIMARY KEY, operator_id INTEGER NOT NULL,
 first_hit INTEGER NOT NULL, created_at INTEGER NOT NULL, quote_at INTEGER NOT NULL,
 side TEXT NOT NULL CHECK(side IN ('HOME','AWAY')),
 odds REAL NOT NULL CHECK(odds>1),
 stake_lei INTEGER NOT NULL DEFAULT 50 CHECK(stake_lei=50),
 FOREIGN KEY(match_id) REFERENCES external_events(match_id)
);
CREATE INDEX IF NOT EXISTS external_paper_created ON external_paper_receipts(created_at);
