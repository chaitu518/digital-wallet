# Isolation levels lab

Two psql sessions (A and B) against PostgreSQL 16, on Asha's main wallet (`accounts.id = 4`).
Before each case the balance was reset:

```sql
UPDATE accounts SET balance = 100000 WHERE id = 4;
```

Statements in B run without `BEGIN`, so each one commits immediately unless stated otherwise.

## Case 1: Read Committed (Postgres default)

| Step | Session | Command | Result |
|---|---|---|---|
| 1 | A | `BEGIN;` | |
| 2 | A | `SELECT balance FROM accounts WHERE id = 4;` | 100000 |
| 3 | B | `UPDATE accounts SET balance = 50000 WHERE id = 4;` | UPDATE 1 |
| 4 | A | `SELECT balance FROM accounts WHERE id = 4;` | **50000** |
| 5 | A | `COMMIT;` | |

**Observation:** A read the same row twice inside one transaction and got two different values.
Each statement sees the data committed before that statement started. This is a **non-repeatable read**.

**Why it matters:** code that reads a balance, checks it, then writes can act on a value that has
already changed underneath it.

## Case 2: Repeatable Read

| Step | Session | Command | Result |
|---|---|---|---|
| 1 | A | `BEGIN ISOLATION LEVEL REPEATABLE READ;` | |
| 2 | A | `SELECT balance FROM accounts WHERE id = 4;` | 100000 |
| 3 | B | `UPDATE accounts SET balance = 50000 WHERE id = 4;` | UPDATE 1 |
| 4 | A | `SELECT balance FROM accounts WHERE id = 4;` | **100000** |
| 5 | A | `COMMIT;` | |
| 6 | A | `SELECT balance FROM accounts WHERE id = 4;` | 50000 |

**Observation:** A takes a snapshot at its first query and sees that snapshot for the whole
transaction, even after B commits. After `COMMIT`, a new statement sees the latest value.

**Why it matters:** reads are now consistent, but they can be stale. A believed the balance was
100000 while it was really 50000.

## Case 3: Serializable, both sessions read then write

| Step | Session | Command | Result |
|---|---|---|---|
| 1 | A | `BEGIN ISOLATION LEVEL SERIALIZABLE;` | |
| 2 | B | `BEGIN ISOLATION LEVEL SERIALIZABLE;` | |
| 3 | A | `SELECT balance FROM accounts WHERE id = 4;` | 100000 |
| 4 | B | `SELECT balance FROM accounts WHERE id = 4;` | 100000 |
| 5 | A | `UPDATE accounts SET balance = 100000 - 30000 WHERE id = 4;` | UPDATE 1 |
| 6 | B | `UPDATE accounts SET balance = 100000 - 20000 WHERE id = 4;` | blocks, waiting for A's row lock |
| 7 | A | `COMMIT;` | |
| 8 | B | (wakes up) | `ERROR: could not serialize access due to concurrent update` |
| 9 | B | `ROLLBACK;` | |
| 10 | A | `SELECT balance FROM accounts WHERE id = 4;` | **70000** |

**Observation:** B's write was based on a balance (100000) that was no longer true once A committed.
Postgres rejected B instead of letting it overwrite. The final balance is correct: 100000 − 30000.

**Without it:** at Read Committed, B would wait for the lock, then write 80000, and A's 30000 spend
would be lost (a **lost update**).

**Cost:** under contention, transactions fail with serialization errors, and the application must
catch them and retry the whole transaction.

## Case 4: Repeatable Read with a join

| Step | Session | Command | Result |
|---|---|---|---|
| 1 | A | `BEGIN ISOLATION LEVEL REPEATABLE READ;` | |
| 2 | A | `SELECT u.name, a.balance FROM accounts a JOIN users u ON u.id = a.user_id WHERE a.id = 4;` | Asha, 100000 |
| 3 | B | `UPDATE users SET name = 'Asha K' WHERE id = 1;` | UPDATE 1 |
| 4 | B | `UPDATE accounts SET balance = 50000 WHERE id = 4;` | UPDATE 1 |
| 5 | A | same SELECT as step 2 | **Asha, 100000** |
| 6 | A | `COMMIT;` | |
| 7 | A | same SELECT as step 2 | Asha K, 50000 |

**Observation:** the guarantee holds across the join. The snapshot covers the whole database, not one
table, so A never sees a mix of old and new rows.

## Summary

| Level | Same read twice in one transaction | Two writers racing on one row |
|---|---|---|
| Read Committed | Can differ | Second writer overwrites (lost update) |
| Repeatable Read | Same snapshot (can be stale) | Second writer gets a serialization error |
| Serializable | Same snapshot (can be stale) | Second writer gets a serialization error; also catches conflicts across different rows |