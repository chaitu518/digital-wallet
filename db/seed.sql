BEGIN;

-- 1,000 users
INSERT INTO users (name, phone, email)
SELECT 'User ' || g, '+91' || (9000000000 + g), 'user' || g || '@example.com'
FROM generate_series(1, 1000) AS g;

-- 2,000 wallets: a Main and a Savings wallet per user
INSERT INTO accounts (user_id, kind, label)
SELECT u.id, 'USER_WALLET', v.label
FROM users u
CROSS JOIN (VALUES (1, 'Main'), (2, 'Savings')) AS v(ord, label)
ORDER BY u.id, v.ord;

-- Main wallets numbered 0..999, to pick senders and receivers by arithmetic
CREATE TEMP TABLE mains AS
SELECT row_number() OVER (ORDER BY id) - 1 AS idx, id
FROM accounts WHERE kind = 'USER_WALLET' AND label = 'Main';

-- 1,000 top-ups: ₹10,000 into every Main wallet, 31 days ago
WITH t AS (
    INSERT INTO transfers (type, status, amount, from_account_id, to_account_id, created_at)
    SELECT 'TOP_UP', 'COMPLETED', 1000000,
           (SELECT id FROM accounts WHERE kind = 'CASH_IN' AND user_id IS NULL),
           m.id, now() - interval '31 days'
    FROM mains m
    RETURNING id, from_account_id, to_account_id, amount, created_at
)
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, created_at)
SELECT id, from_account_id, 'DEBIT',  amount, created_at FROM t
UNION ALL
SELECT id, to_account_id,   'CREDIT', amount, created_at FROM t;

-- 99,000 peer transfers of ₹1, spread over the last 30 days
WITH t AS (
    INSERT INTO transfers (type, status, amount, from_account_id, to_account_id, created_at)
    SELECT 'PEER_TRANSFER', 'COMPLETED', 100, s.id, r.id,
           now() - interval '30 days' + g * interval '26 seconds'
    FROM generate_series(1, 99000) AS g
    JOIN mains s ON s.idx = g % 1000
    JOIN mains r ON r.idx = (g % 1000 + 1 + (g / 1000) % 999) % 1000   -- never the same wallet
    RETURNING id, from_account_id, to_account_id, amount, created_at
)
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, created_at)
SELECT id, from_account_id, 'DEBIT',  amount, created_at FROM t
UNION ALL
SELECT id, to_account_id,   'CREDIT', amount, created_at FROM t;

-- Audit history for every transfer
INSERT INTO transfer_status_history (transfer_id, old_status, new_status, changed_by, changed_at)
SELECT id, NULL, status, 'seed', created_at FROM transfers;

-- Stored balances computed from the ledger, so everything reconciles
UPDATE accounts a SET balance = COALESCE((
    SELECT SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE -e.amount END)
    FROM ledger_entries e WHERE e.account_id = a.id), 0);

COMMIT;