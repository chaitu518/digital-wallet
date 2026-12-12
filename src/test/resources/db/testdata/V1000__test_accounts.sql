INSERT INTO users (name, phone, email) VALUES
  ('Asha',  '+919800000001', 'asha@example.com'),
  ('Rahul', '+919800000002', 'rahul@example.com');

INSERT INTO accounts (user_id, kind, label) VALUES
  (NULL, 'CASH_IN',     'Cash in'),
  (NULL, 'CASH_OUT',    'Cash out'),
  (NULL, 'FEE_REVENUE', 'Fee revenue'),
  (1,    'USER_WALLET', 'Main'),
  (1,    'USER_WALLET', 'Savings'),
  (2,    'USER_WALLET', 'Main');