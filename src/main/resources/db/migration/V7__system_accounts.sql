INSERT INTO accounts (user_id, kind, label) VALUES
  (NULL, 'CASH_IN',     'Cash in'),
  (NULL, 'CASH_OUT',    'Cash out'),
  (NULL, 'FEE_REVENUE', 'Fee revenue')
ON CONFLICT (kind) WHERE user_id IS NULL DO NOTHING;