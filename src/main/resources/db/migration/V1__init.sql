-- ========== users ==========
CREATE TABLE users (
                       id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                       name        TEXT NOT NULL,
                       phone       TEXT NOT NULL UNIQUE,
                       email       TEXT NOT NULL,
                       kyc_status  TEXT NOT NULL DEFAULT 'PENDING',
                       created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

                       CONSTRAINT chk_users_kyc_status CHECK (kyc_status IN ('PENDING', 'VERIFIED', 'REJECTED'))
);
CREATE UNIQUE INDEX ux_users_email_lower ON users (lower(email));

-- ========== accounts ==========
CREATE TABLE accounts (
                          id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          user_id     BIGINT REFERENCES users(id),
                          kind        TEXT NOT NULL,
                          label       TEXT NOT NULL,
                          currency    TEXT NOT NULL DEFAULT 'INR',
                          balance     BIGINT NOT NULL DEFAULT 0,
                          created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

                          CONSTRAINT chk_accounts_kind CHECK (kind IN ('USER_WALLET', 'CASH_IN', 'CASH_OUT', 'FEE_REVENUE')),
                          CONSTRAINT chk_accounts_currency CHECK (currency = 'INR'),
                          CONSTRAINT chk_accounts_owner_matches_kind CHECK ((kind = 'USER_WALLET') = (user_id IS NOT NULL)),
                          CONSTRAINT chk_accounts_wallet_not_negative CHECK (kind <> 'USER_WALLET' OR balance >= 0)
);
CREATE UNIQUE INDEX ux_accounts_user_label  ON accounts (user_id, label);
CREATE UNIQUE INDEX ux_accounts_system_kind ON accounts (kind) WHERE user_id IS NULL;

-- ========== transfers ==========
CREATE TABLE transfers (
                           id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           type            TEXT NOT NULL,
                           status          TEXT NOT NULL,
                           amount          BIGINT NOT NULL,
                           reversal_of_id  BIGINT UNIQUE REFERENCES transfers(id),
                           note            TEXT,
                           created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

                           CONSTRAINT chk_transfers_type CHECK (type IN ('TOP_UP', 'PEER_TRANSFER', 'WITHDRAWAL', 'FEE', 'REVERSAL')),
                           CONSTRAINT chk_transfers_status CHECK (status IN ('COMPLETED', 'HELD', 'REJECTED', 'REVERSED')),
                           CONSTRAINT chk_transfers_amount_positive CHECK (amount > 0),
                           CONSTRAINT chk_transfers_reversal_link CHECK ((type = 'REVERSAL') = (reversal_of_id IS NOT NULL))
);

-- ========== ledger_entries ==========
CREATE TABLE ledger_entries (
                                id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                transfer_id  BIGINT NOT NULL REFERENCES transfers(id),
                                account_id   BIGINT NOT NULL REFERENCES accounts(id),
                                direction    TEXT NOT NULL,
                                amount       BIGINT NOT NULL,
                                created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

                                CONSTRAINT chk_ledger_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
                                CONSTRAINT chk_ledger_entries_amount_positive CHECK (amount > 0)
);
CREATE INDEX ix_ledger_entries_account_time ON ledger_entries (account_id, created_at DESC, id DESC);
CREATE INDEX ix_ledger_entries_transfer     ON ledger_entries (transfer_id);

-- ========== append-only guard ==========
CREATE FUNCTION forbid_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% is append-only: % is not allowed', TG_TABLE_NAME, TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_entries_append_only
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION forbid_change();