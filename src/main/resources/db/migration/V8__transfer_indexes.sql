CREATE INDEX ix_transfers_from_time ON transfers (from_account_id, created_at);
CREATE INDEX ix_transfers_to_time   ON transfers (to_account_id, created_at);