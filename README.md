# Digital Wallet Backend

A double-entry wallet backend built with Java, Spring Boot and PostgreSQL. Every rupee is recorded twice, as a debit and a matching credit, so the books always balance.

## Run it

```bash
docker compose up -d      # starts PostgreSQL 16
./mvnw spring-boot:run    # starts the app; Flyway builds the schema on startup
```

Optional test data: `db/seed.sql`.

Schema design (nouns, cardinality, ER diagram): [docs/schema.md](docs/schema.md)

## Design decisions

### 1. Stored balance, computed balance, or both?

**Both.** Each account stores its balance, and the ledger entries remain the source of truth it can be recomputed from.

| Option | Benefit | Cost |
|---|---|---|
| Store only | Reading a balance is O(1) | If code ever skips an update, nothing reveals the drift |
| Compute only | Always correct by definition | Every read sums all entries; there is no single row to lock or to hold a `balance >= 0` CHECK |
| **Both (chosen)** | O(1) reads, a row to lock with `SELECT ... FOR UPDATE`, and a database CHECK that keeps user wallets from going negative | The stored value can drift from the entries, so the nightly reconciliation job compares the two and reports any mismatch |

### 2. Why user wallets and system accounts share one table

Wallets and system accounts (cash-in, cash-out, fee revenue) have the same attributes and behaviour: both hold a balance and both appear in ledger entries. The only difference is whether a user owns the account.

Keeping them in one `accounts` table means:

- A ledger entry needs one `account_id NOT NULL` foreign key, instead of two nullable columns with a rule that exactly one is set
- All accounts share one ID sequence, so a transfer can always lock its accounts in ascending ID order, which prevents deadlocks
- Reconciliation queries ("sum of all debits equals sum of all credits") run over one table, with no joins or unions

The cost: `user_id` is nullable, so a CHECK ties it to `kind` (a user wallet must have an owner, a system account must not), and the "balance never negative" rule becomes a conditional CHECK that applies only to user wallets.

### 3. Columns that hold data we don't control

`users.name`, `users.email` and `users.phone` come from users, not from the system. None of them is a primary key, because:

- **They change.** People switch phone numbers and email addresses. A primary key change would cascade into every foreign key that references it.
- **Phone numbers are recycled.** A carrier can reassign a number to a different person.
- **Their format varies.** Country codes, upper and lower case in email, typos fixed later.
- **They are personal data.** Copying them into every foreign key would spread personal data across the database.

Every table therefore uses a system-generated `BIGINT` identity key. Uniqueness that the business needs is enforced separately: `UNIQUE (phone)` and a unique index on `lower(email)`.

## Assumptions

- Currency is INR only, enforced by a CHECK; supporting another currency would mean relaxing that CHECK.
- Money is stored as whole paise in `BIGINT`. Display code converts to rupees.
- Wallet labels are free text chosen by the user; a user cannot have two wallets with the same label.
- A fee is its own transfer (type `FEE`) into the fee revenue account, not an extra line on another transfer.
- A transfer's `amount` equals the sum of its debits (and of its credits).
- A held transfer moves no money until an admin releases it.
- The application runs in UTC; timestamps are stored as `TIMESTAMPTZ`.

## Known trade-offs

- **System accounts are hot rows.** Every top-up updates the cash-in row and every withdrawal updates the cash-out row, so under heavy load these transactions queue on one row each. Options with more load: skip stored balances for system accounts (they have no `>= 0` rule to enforce), split each into several sub-accounts, or batch their balance updates.

### Isolation level for transfers

Transfers run at **Read Committed** (the Postgres default) with **pessimistic row locks**.

Each transfer locks both account rows with `SELECT ... FOR UPDATE`, in ascending `account_id` order,
before reading balances. Any other transfer touching the same account waits until the first commits,
then reads the fresh balance. Because every balance used in a decision is read while holding its row
lock, Read Committed is enough: no other transaction can change those rows until we commit.
Locking in a fixed order prevents deadlocks.

**Why not Serializable?** Serializable is optimistic: it lets concurrent transactions run, then aborts
one with a serialization error when they conflict (`could not serialize access due to concurrent update`).
On a hot wallet, like the 100-request stampede, many transfers would abort and need retry logic, which
costs throughput and adds code. Row locks make conflicting transfers wait instead of fail, and transfers
on unrelated accounts still run in parallel.

Only successful requests are stored against their idempotency key. A request that fails (e.g. insufficient funds) rolls back completely, including its key, so retrying it re-runs the checks.

- Only successful requests are stored against their idempotency key. A request that fails
  (for example, insufficient funds) rolls back completely, including its key, so retrying
  it with the same key re-runs the checks.

- **The append-only trigger can be disabled by the table owner.** The acceptance test does exactly
  that to plant corruptions. In production the application should connect as a role that does not
  own the tables and has UPDATE and DELETE revoked on `ledger_entries`.

This check has to read every entry. Its job is to verify every transfer, so no index can avoid reading the whole table. The index only saved a sort step. At 0.4 s for a million rows, running once a night, a full read is perfectly fine here.

(You'll also see cost=… next to actual time=…. Cost is Postgres's estimate before running, in its own units, not milliseconds. Compare rows=490706 estimated with rows=0 actual. The estimate was far off because Postgres can't predict how many transfers will be unbalanced. That's normal for a HAVING filter.)

### Reconciliation performance (1,006,308 ledger entries)

| Check | Plan | Time |
|---|---|---|
| Total debits = credits | Parallel seq scan | 50 ms |
| Each transfer balances | Index scan on transfer_id (used for ordering) | 421 ms |
| Stored balance = ledger balance | Seq scan + hash join | 300 ms |
| No user wallet below zero | Parallel seq scan + hash join | 105 ms |
| Every transfer has entries | Hash anti join | 152 ms |

Every check verifies the whole ledger, so every check must read every row; full table scans are the
correct plan and the whole job takes about one second per million entries. No extra indexes were
added for reconciliation: each index on `ledger_entries` is maintained on every transfer, so speeding
up a nightly job would slow down the daytime write path. At much larger scale, the next step would be
incremental reconciliation (checking only entries written since the last successful run).

### Statement pagination: OFFSET vs cursor

Measured on one wallet with 200,000 ledger entries, using the index
`(account_id, created_at DESC, id DESC)`:

| Query | Rows read | Time |
|---|---|---|
| `LIMIT 20 OFFSET 0` | 20 | 0.04 ms |
| `LIMIT 20 OFFSET 100000` | 100,020 | 15.6 ms |

OFFSET cannot jump: the database walks and discards every skipped row, so cost grows linearly with
the page number. Cursor (keyset) pagination, `WHERE (created_at, id) < (last_created_at, last_id)`,
lets the index seek directly to the next page, so every page costs about the same. The API currently
uses OFFSET; cursor pagination is the next improvement for deep statements.

| `WHERE (created_at, id) < (cursor) LIMIT 20` | 20 | 0.04 ms |