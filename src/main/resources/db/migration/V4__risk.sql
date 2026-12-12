CREATE TABLE risk_rules (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code              TEXT NOT NULL,
    action            TEXT NOT NULL,
    amount_threshold  BIGINT,     -- paise; for LARGE_AMOUNT and DAILY_LIMIT
    count_threshold   INT,        -- for VELOCITY
    window_minutes    INT,        -- for DAILY_LIMIT and VELOCITY
    enabled           BOOLEAN NOT NULL DEFAULT true,

    CONSTRAINT ux_risk_rules_code UNIQUE (code),
    CONSTRAINT chk_risk_rules_action CHECK (action IN ('HOLD', 'FLAG'))
);

INSERT INTO risk_rules (code, action, amount_threshold, count_threshold, window_minutes) VALUES
  ('LARGE_AMOUNT', 'HOLD',  5000000, NULL, NULL),   -- one transfer of ₹50,000 or more
  ('DAILY_LIMIT',  'HOLD', 10000000, NULL, 1440),   -- over ₹1,00,000 sent in 24 hours
  ('VELOCITY',     'FLAG',     NULL,    5,   10);   -- more than 5 transfers in 10 minutes

CREATE TABLE risk_flags (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transfer_id      BIGINT NOT NULL REFERENCES transfers(id),
    rule_code        TEXT NOT NULL,
    action           TEXT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    llm_label        TEXT,        -- filled later by the nightly LLM step
    llm_explanation  TEXT,

    CONSTRAINT chk_risk_flags_action CHECK (action IN ('HOLD', 'FLAG')),
    CONSTRAINT chk_risk_flags_llm_label CHECK (llm_label IN ('likely_ok', 'review', 'likely_fraud'))
);

CREATE INDEX ix_risk_flags_transfer ON risk_flags (transfer_id);