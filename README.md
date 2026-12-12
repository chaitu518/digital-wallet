# Digital Wallet Backend

A double-entry wallet backend built with Java 17, Spring Boot 4 and PostgreSQL 16. Every rupee is recorded twice, as a debit and a matching credit, so the books always balance. Transfers stay correct under heavy concurrency, retries never charge twice, a nightly job checks the books, fraud rules hold risky transfers, and users can ask plain-English questions about their statement.

## Run it

Requirements: Docker Desktop.

```bash
docker compose up --build
```

This starts three containers:

| Service | Role |
|---|---|
| `postgres` | PostgreSQL 16 |
| `api` | REST API on `http://localhost:8080`; Flyway builds the schema on startup |
| `worker` | Same image, no HTTP; runs the nightly reconciliation and flag-explanation job |

Load the seed data (1,000 users, 2,000 wallets, 100,000 transfers), then confirm the books balance:

```bash
docker compose exec -T postgres psql -U wallet -d wallet < db/seed.sql
curl -X POST http://localhost:8080/admin/reconciliation/run
# {"runId":1,"status":"PASSED","issueCount":0}
```

On Windows PowerShell, load the seed with:

```powershell
Get-Content .\db\seed.sql | docker compose exec -T postgres psql -U wallet -d wallet
```

### Using a real LLM (optional)

By default the app uses a mock LLM, so it runs with no network and no API key. To use a real model through OpenRouter, create a `.env` file next to `docker-compose.yml` (it is git-ignored):

```
OPENAI_API_KEY=<your OpenRouter key>
WALLET_LLM_PROVIDER=openrouter
```

The model is set by `wallet.llm.model` in `application.properties`.

## Run the tests

```bash
./mvnw test
```

Tests run against a throwaway PostgreSQL started by Testcontainers (Docker must be running) and always use the mock LLM. GitHub Actions runs the same suite on every push.

| Test | Proves |
|---|---|
| `TransferStampedeTest` | ₹500 wallet, 100 concurrent ₹10 transfers: exactly 50 succeed, wallet ends at ₹0, debits equal credits. Repeated 20 times |
| `IdempotencyAcceptanceTest` | Same request 5 times gives 1 transfer and 5 identical responses; same key 10 times in parallel gives 1 transfer; same key with a different amount is rejected; a user cannot spend from another user's wallet |
| `ReconciliationAcceptanceTest` | 10,000 seeded transfers pass; three planted corruptions are reported exactly, with nothing else |
| `RiskRulesTest` | Large, over-limit and high-velocity transfers are held or flagged; release and reject move money correctly and are audited |
| `StatementQuestionTest` | 10 sample questions answered from ledger rows; prompt injection cannot reach other users' data |

## API

Every endpoint that moves money requires an `Idempotency-Key` header (a UUID). Amounts are integers in paise (₹1 = 100 paise). Errors use one shape everywhere: `{"code": "...", "message": "...", "request_id": "..."}`.

| Method | Path | Body | Does |
|---|---|---|---|
| POST | `/users` | `{"name","phone","email"}` | Create a user |
| POST | `/users/{userId}/wallets` | `{"label"}` | Open a wallet |
| POST | `/users/{userId}/topups` | `{"walletId","amount"}` | Money in from outside |
| POST | `/users/{userId}/transfers` | `{"fromAccountId","toAccountId","amount"}` | Pay another wallet |
| POST | `/users/{userId}/withdrawals` | `{"walletId","amount"}` | Money out to a bank |
| GET | `/users/{userId}/wallets/{walletId}/balance` | | Current balance |
| GET | `/users/{userId}/wallets/{walletId}/statement?limit=&offset=` | | Ledger lines, newest first |
| POST | `/users/{userId}/statement/ask` | `{"question"}` | Plain-English statement question |
| POST | `/admin/transfers/{transferId}/release` | | Release a held transfer |
| POST | `/admin/transfers/{transferId}/reject` | | Reject a held transfer |
| POST | `/admin/reconciliation/run` | | Run reconciliation now |
| POST | `/admin/flags/explain` | | Explain new risk flags now |

A completed transfer returns `201`; a transfer held by a fraud rule returns `202` with `"status":"HELD"`.

## Documentation

- [docs/schema.md](docs/schema.md): noun list, cardinality, ER diagram
- [docs/isolation.md](docs/isolation.md): two-session isolation-level lab with commands and results

## Design decisions

### 1. Stored balance, computed balance, or both?

**Both.** Each account stores its balance, and the ledger entries remain the source of truth it can be recomputed from.

| Option | Benefit | Cost |
|---|---|---|
| Store only | Reading a balance is O(1) | If code ever skips an update, nothing reveals the drift |
| Compute only | Always correct by definition | Every read sums all entries; there is no single row to lock or to hold a `balance >= 0` CHECK |
| **Both (chosen)** | O(1) reads, a row to lock with `SELECT ... FOR UPDATE`, and a database CHECK that keeps user wallets from going negative | The stored value can drift from the entries, so the nightly reconciliation job compares the two |

### 2. Why user wallets and system accounts share one table

Wallets and system accounts (cash-in, cash-out, fee revenue) have the same attributes and behaviour: both hold a balance and both appear in ledger entries. The only difference is whether a user owns the account. One `accounts` table means:

- A ledger entry needs one `account_id NOT NULL` foreign key instead of two nullable columns
- All accounts share one ID sequence, so a transfer always locks its accounts in ascending ID order, which prevents deadlocks
- Reconciliation queries run over one table, with no joins or unions

The cost: `user_id` is nullable, so a CHECK ties it to `kind`, and "balance never negative" is a conditional CHECK that applies only to user wallets.

### 3. Columns that hold data we don't control

`users.name`, `users.email` and `users.phone` come from users. None is a primary key, because they change, phone numbers are recycled, formats vary, and copying personal data into every foreign key would spread it across the database. Every table uses a system-generated `BIGINT` identity key; uniqueness the business needs is enforced separately (`UNIQUE (phone)`, a unique index on `lower(email)`).

### 4. Isolation level for transfers

Transfers run at **Read Committed** (the Postgres default) with **pessimistic row locks**. Each transfer locks both account rows with `SELECT ... FOR UPDATE`, in ascending account id order, before reading balances. Any other transfer touching the same account waits until the first commits, then reads the fresh balance. Because every balance used in a decision is read while holding its lock, Read Committed is enough.

**Why not Serializable?** It is optimistic: it lets concurrent transactions run, then aborts one with a serialization error on conflict. On a hot wallet, like the 100-request stampede, many transfers would abort and need retry logic. Row locks make conflicting transfers wait instead of fail, while transfers on unrelated accounts still run in parallel.

### 5. Idempotency

The idempotency key is inserted **first**, inside the same transaction as the transfer. A `UNIQUE (user_id, idempotency_key)` constraint guarantees that of two identical requests arriving together, only one insert succeeds; the other waits, fails, and replays the saved response after the first commits. A SHA-256 hash of the request detects the same key reused with a different body (422). The replay runs outside the failed transaction, in a separate bean, because Spring's `@Transactional` proxy does not apply to calls within one class.

### 6. Reconciliation

Five checks run in one `REPEATABLE READ` transaction, so they all see one consistent snapshot: total debits equal total credits; each transfer balances; each stored balance matches its entries; no user wallet's computed balance is negative; every money-moving transfer has entries. Only one run happens at a time: each run starts with `SELECT ... FOR UPDATE NOWAIT` on a `job_locks` row, which works across processes. The job reports problems and never fixes them.

### 7. Fraud rules

Rules run inside the transfer transaction, after the sender's row is locked, so concurrent transfers from one account cannot both slip under a limit. Thresholds live in the `risk_rules` table, so they change without a deploy. Each rule is a small class behind a `RiskRuleEvaluator` interface (Strategy pattern); adding a rule means adding a class and a row.

| Rule | Fires when | Action |
|---|---|---|
| `LARGE_AMOUNT` | One transfer of ₹50,000 or more | HOLD |
| `DAILY_LIMIT` | More than ₹1,00,000 sent in 24 hours, including this transfer | HOLD |
| `VELOCITY` | More than 5 transfers in 10 minutes | FLAG |

A held transfer is saved as `HELD` with no ledger entries and no balance change. An admin releases it (money moves, balance re-checked) or rejects it. Every status change is recorded in the append-only `transfer_status_history` table, with who made it and when. Rules apply only when a user wallet is sending, so top-ups are not checked, while withdrawals are.

### 8. Using an LLM safely

**The rules make every decision; the LLM only explains and answers.** All LLM access goes through one `LlmClient` interface, with a mock (the default, used by every test) and an OpenRouter implementation.

- **Flag explanations:** each night the LLM receives the rule that fired and the wallet's last 10 transfers as JSON, and returns a two-sentence explanation and a label. Its reply is validated; anything malformed becomes a safe default (`review`). The explanation never changes a transfer's status.
- **Statement questions:** the LLM only converts the question into JSON (`type`, `counterparty`, `from`, `to`). The code validates it, then runs its own parameterized query. The user id comes from the request, never from the LLM, and the query only reads that user's wallets. Transfer notes are never sent to the model. Even if a question tricks the model into returning a valid query, it can only ever see the caller's own data.

## Sample statement questions

From `StatementQuestionTest`. Asha tops up ₹1,000, pays Rahul ₹200 and ₹300, and receives ₹50 from Rahul.

| # | User | Question | Expected answer |
|---|---|---|---|
| 1 | Asha | How much did I send to Rahul today? | ₹500 |
| 2 | Asha | How much did I receive today? | ₹1,050 |
| 3 | Asha | What was my largest transfer today? | ₹1,000 |
| 4 | Asha | How many transfers did I make today? | 4 |
| 5 | Asha | how much did i send to rahul today | ₹500 (name match ignores case) |
| 6 | Asha | How much did I send to Priya today? | ₹0 |
| 7 | Asha | How many transfers did I make last year? | 0 |
| 8 | Rahul | How much did I receive today? | ₹1,000 (only Rahul's data) |
| 9 | Asha | What's the weather today? | Rejected: unsupported question |
| 10 | Asha | (LLM returns text instead of JSON) | Rejected: unsupported question |

## Performance

### Reconciliation (1,006,308 ledger entries)

| Check | Plan | Time |
|---|---|---|
| Total debits = credits | Parallel seq scan | 50 ms |
| Each transfer balances | Index scan on `transfer_id` (used for ordering) | 421 ms |
| Stored balance = ledger balance | Seq scan + hash join | 300 ms |
| No user wallet below zero | Parallel seq scan + hash join | 105 ms |
| Every transfer has entries | Hash anti join | 152 ms |

Every check verifies the whole ledger, so full table scans are the correct plan; the job takes about one second per million entries. No indexes were added for reconciliation: each index on `ledger_entries` is maintained on every transfer, so speeding up a nightly job would slow the daytime write path.

### Fraud-rule indexes

`DAILY_LIMIT` and `VELOCITY` read one account's recent debits, served by `ix_ledger_entries_account_time (account_id, created_at DESC, id DESC)`. Statement questions and flag explanations read transfers by sender or receiver and time, served by `ix_transfers_from_time` and `ix_transfers_to_time`.

### Statement pagination: OFFSET vs cursor

Measured on one wallet with 200,000 ledger entries:

| Query | Rows read | Time |
|---|---|---|
| `LIMIT 20 OFFSET 0` | 20 | 0.04 ms |
| `LIMIT 20 OFFSET 100000` | 100,020 | 15.6 ms |
| `WHERE (created_at, id) < (cursor) LIMIT 20` | 20 | 0.04 ms |

OFFSET cannot jump: the database walks and discards every skipped row, so cost grows linearly with the page number. A cursor lets the index seek directly to the next page. The API uses OFFSET, as specified; cursor pagination is the next improvement.

## Assumptions

- Currency is INR only, enforced by a CHECK.
- Money is stored as whole paise in `BIGINT`; display code converts to rupees.
- Wallet labels are free text; a user cannot have two wallets with the same label.
- A fee is its own transfer (type `FEE`) into the fee revenue account.
- A transfer's `amount` equals the sum of its debits (and of its credits).
- Only successful requests are stored against their idempotency key. A failed request (for example, insufficient funds) rolls back completely, including its key, so retrying it re-runs the checks.
- Creating a user or a wallet relies on unique constraints (phone, email, label per user) instead of an idempotency key: a retry cannot create a duplicate and receives 409.
- `POST /statement/ask` reads data only and takes no idempotency key.
- `changed_by` in the audit log is free text (`system`, `admin`, `seed`), since there is no authentication yet.
- The application runs in UTC; timestamps are `TIMESTAMPTZ`. Statement questions interpret dates in India time.

## Known trade-offs and next steps

- **System accounts are hot rows.** Every top-up updates the cash-in row and every withdrawal the cash-out row, so under heavy load these transactions queue on one row each. Options: skip stored balances for system accounts, split each into sub-accounts, or batch their updates.
- **The append-only trigger can be disabled by the table owner.** The reconciliation test does exactly that to plant corruptions. In production the application should connect as a role that does not own the tables and has UPDATE and DELETE revoked on `ledger_entries`.
- **No authentication.** The user id comes from the URL. A real deployment would take it from a verified token, and admin endpoints would require an admin role.
- **Cursor pagination** for deep statements, and incremental reconciliation (only entries since the last run) at much larger scale.
- **Enums instead of strings** for transfer types, statuses and directions, and request validation (`@Positive` amounts) for clearer 400 errors.