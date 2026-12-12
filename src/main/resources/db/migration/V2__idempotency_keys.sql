CREATE TABLE idempotency_keys (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id          BIGINT NOT NULL REFERENCES users(id),
    idempotency_key  UUID NOT NULL,
    request_hash     TEXT NOT NULL,
    status           TEXT NOT NULL,
    response_code    INT,
    response_body    TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_idempotency_keys_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ux_idempotency_keys_user_key UNIQUE (user_id, idempotency_key)
);