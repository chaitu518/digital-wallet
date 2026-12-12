ALTER TABLE transfers
    ADD COLUMN from_account_id BIGINT REFERENCES accounts(id),
    ADD COLUMN to_account_id   BIGINT REFERENCES accounts(id);