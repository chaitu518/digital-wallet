-- users
INSERT INTO users (name, phone, email) VALUES
  ('Asha',  '+919800000001', 'asha@example.com'),
  ('Rahul', '+919800000002', 'rahul@example.com');

-- accounts: 3 system + 3 wallets
INSERT INTO accounts (user_id, kind, label) VALUES
  (NULL, 'CASH_IN',     'Cash in'),
  (NULL, 'CASH_OUT',    'Cash out'),
  (NULL, 'FEE_REVENUE', 'Fee revenue'),
  (1,    'USER_WALLET', 'Main'),
  (1,    'USER_WALLET', 'Savings'),
  (2,    'USER_WALLET', 'Main');

-- transfers: a payment, its reversal, and a top-up
INSERT INTO transfers (type, status, amount, note) VALUES ('PEER_TRANSFER', 'REVERSED', 50000, 'Dinner');
INSERT INTO transfers (type, status, amount, reversal_of_id) VALUES ('REVERSAL', 'COMPLETED', 50000, 1);
INSERT INTO transfers (type, status, amount) VALUES ('TOP_UP', 'COMPLETED', 100000);

SELECT id, name FROM users;
SELECT id, user_id, kind, label FROM accounts;
SELECT id, type, status, amount, reversal_of_id FROM transfers;