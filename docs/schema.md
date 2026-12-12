# Schema design

The schema is built by Flyway migrations in `src/main/resources/db/migration`:

| Migration | Adds |
|---|---|
| `V1__init.sql` | `users`, `accounts`, `transfers`, `ledger_entries`, append-only trigger function |
| `V2__idempotency_keys.sql` | `idempotency_keys` |
| `V3__reconciliation.sql` | `reconciliation_runs`, `reconciliation_issues`, `job_locks` |
| `V4__risk.sql` | `risk_rules` (with the three rules), `risk_flags` |
| `V5__transfer_accounts.sql` | `transfers.from_account_id`, `transfers.to_account_id` |
| `V6__transfer_status_history.sql` | `transfer_status_history` (append-only) |
| `V7__system_accounts.sql` | The cash-in, cash-out and fee revenue accounts |
| `V8__transfer_indexes.sql` | Indexes on transfers by sender and receiver over time |

## 1. Nouns from the requirements

| Noun | Became | Why |
|---|---|---|
| user | Table `users` | Has its own attributes (name, email, phone, KYC status) and accounts point to it |
| name, email, phone | Columns on `users` | Each describes exactly one user and has no attributes of its own |
| KYC status | Column on `users` + CHECK | Only the current value is needed; small fixed set (PENDING, VERIFIED, REJECTED) |
| wallet | Merged into `accounts` | Wallets and system accounts have the same attributes and behaviour (balance, ledger entries); the only difference is whether a user owns it |
| system account | Merged into `accounts` | One table means ledger entries need a single `account_id` FK, all accounts share one ID sequence for lock ordering, and reconciliation queries need no joins or unions |
| cash-in, cash-out, fee revenue | Rows in `accounts` (`kind` column), created by V7 | Three specific accounts, not new kinds of thing; a partial unique index allows only one of each |
| wallet type (main, savings) | Column `label` on `accounts` | A display name chosen by the user; no rule depends on it, so it stays free text, unique per user |
| currency | Column on `accounts` + CHECK = 'INR' | Only one value today; a column keeps it explicit and easy to extend later |
| balance | Column on `accounts` | Stored so a transfer can lock the row and the database can enforce "user wallet balance is never negative" |
| transfer | Table `transfers` | A business event with its own attributes (type, status, amount, time) that ledger entries point to |
| transfer type | Column on `transfers` + CHECK | Small fixed set: TOP_UP, PEER_TRANSFER, WITHDRAWAL, FEE, REVERSAL |
| transfer status | Column on `transfers` + CHECK | Small fixed set: COMPLETED, HELD, REJECTED, REVERSED |
| sender and receiver | Columns `from_account_id`, `to_account_id` on `transfers` | A held transfer has no ledger entries yet, so the transfer itself must record who pays whom |
| fee | A transfer type + the fee revenue account | A fee is its own transfer into the fee revenue account; it needs no table of its own |
| reversal | A transfer type + `reversal_of_id` column | A new transfer that points to the original (self-referencing FK, unique so each transfer is reversed at most once) |
| note | Column `note` on `transfers` | Optional user text; treated as data, never sent to the statement Q&A model |
| ledger entry | Table `ledger_entries` | One transfer has 2+ lines, each with its own account, direction and amount |
| debit / credit | Column `direction` on `ledger_entries` + CHECK | Amounts are stored positive and the direction separately, so a sign mistake cannot hide and `amount > 0` blocks zero lines |
| statement | A query on `ledger_entries` | Computed from rows already stored, newest first, using the `(account_id, created_at, id)` index |
| idempotency key | Table `idempotency_keys` | Each client key needs its request hash, status and saved response |
| audit log of status changes | Table `transfer_status_history` | `transfers.status` holds only the current value; each change needs its own row with who and when |
| nightly report | Table `reconciliation_runs` | One row per run: start, finish, status, issue count |
| problem found | Table `reconciliation_issues` | One row per problem: check, entity, expected, actual |
| job lock | Table `job_locks` | One row per job, locked with `FOR UPDATE NOWAIT` so only one run happens at a time |
| fraud rule | Table `risk_rules` | Thresholds and actions must change without a code deploy |
| flag | Table `risk_flags` | One row each time a rule fires on a transfer, plus the LLM's label and explanation |
| statement question | Not stored | Answered by querying transfers for the caller's wallets |

## 2. Relationships and cardinality

| Pair | One side → other side | Other side → one side | FK on |
|---|---|---|---|
| users → accounts | One user has 0 or many accounts | One account belongs to 0 or 1 user (0 for system accounts) | `accounts.user_id` (nullable) |
| accounts → ledger_entries | One account has 0 or many entries | One entry belongs to exactly 1 account | `ledger_entries.account_id` (NOT NULL) |
| transfers → ledger_entries | One transfer has 0 (held) or 2+ entries | One entry belongs to exactly 1 transfer | `ledger_entries.transfer_id` (NOT NULL) |
| accounts → transfers (sender) | One account sends 0 or many transfers | One transfer has 0 or 1 sender account | `transfers.from_account_id` (nullable for rows created before V5) |
| accounts → transfers (receiver) | One account receives 0 or many transfers | One transfer has 0 or 1 receiver account | `transfers.to_account_id` (nullable for rows created before V5) |
| transfers → transfers (reversal) | One transfer is reversed at most once | One reversal undoes exactly 1 original | `transfers.reversal_of_id` (nullable, UNIQUE) |
| transfers → transfer_status_history | One transfer has 1 or more status rows | One row belongs to exactly 1 transfer | `transfer_status_history.transfer_id` (NOT NULL) |
| transfers → risk_flags | One transfer has 0 or many flags | One flag belongs to exactly 1 transfer | `risk_flags.transfer_id` (NOT NULL) |
| users → idempotency_keys | One user has 0 or many keys | One key belongs to exactly 1 user | `idempotency_keys.user_id` (NOT NULL) |
| reconciliation_runs → reconciliation_issues | One run has 0 or many issues | One issue belongs to exactly 1 run | `reconciliation_issues.run_id` (NOT NULL) |

`risk_rules` and `job_locks` stand alone: they hold configuration and locks, and nothing references them by foreign key.

### Intent and effect

A transfer records the **intent** (`from_account_id`, `to_account_id`, `amount`). Its ledger entries record the **effect**: which accounts actually changed, and by how much. A completed transfer has both. A held transfer has only the intent until an admin releases it.

Accounts and ledger entries also form a many-to-many relationship between accounts and transfers: one transfer touches many accounts, and one account takes part in many transfers. `ledger_entries` resolves it as the mapping table, carrying its own facts (`direction`, `amount`).

```
accounts  1 ──── M  ledger_entries  M ──── 1  transfers
```

### Rules enforced by the database

| Rule | How |
|---|---|
| A user wallet's balance is never negative | `CHECK (kind <> 'USER_WALLET' OR balance >= 0)` |
| A user wallet has an owner; a system account has none | `CHECK ((kind = 'USER_WALLET') = (user_id IS NOT NULL))` |
| Only one of each system account | Partial unique index on `accounts (kind) WHERE user_id IS NULL` |
| Amounts are positive | `CHECK (amount > 0)` on transfers and ledger entries |
| A reversal points to its original, and nothing else does | `CHECK ((type = 'REVERSAL') = (reversal_of_id IS NOT NULL))` + UNIQUE |
| Ledger entries and status history are never changed | `BEFORE UPDATE OR DELETE` triggers calling `forbid_change()` |
| An idempotency key is unique per user | `UNIQUE (user_id, idempotency_key)` |

### Rules the database cannot enforce

These involve more than one row, so a CHECK constraint cannot see them. They are enforced by the transfer code (inside one transaction) and verified by the nightly reconciliation job:

- A completed transfer has at least 2 entries, and its debits equal its credits
- A transfer's `amount` equals the sum of its debits
- A held transfer has no entries until it is released
- A reversal has the same amount as its original, and the original's status becomes REVERSED
- `accounts.balance` equals the balance computed from that account's entries

## 3. ER diagram

```mermaid
erDiagram
    users |o--o{ accounts : "owns"
    users ||--o{ idempotency_keys : "sends"
    accounts ||--o{ ledger_entries : "has"
    accounts |o--o{ transfers : "sends"
    accounts |o--o{ transfers : "receives"
    transfers ||--o{ ledger_entries : "is made of"
    transfers |o--o| transfers : "reversal_of"
    transfers ||--|{ transfer_status_history : "status changes"
    transfers ||--o{ risk_flags : "flagged by"
    reconciliation_runs ||--o{ reconciliation_issues : "finds"

    users {
        bigint id PK
        text name
        text phone UK
        text email UK "unique on lower(email)"
        text kyc_status "PENDING, VERIFIED, REJECTED"
        timestamptz created_at
    }

    accounts {
        bigint id PK
        bigint user_id FK "NULL for system accounts"
        text kind "USER_WALLET, CASH_IN, CASH_OUT, FEE_REVENUE"
        text label "unique per user"
        text currency "INR only"
        bigint balance "paise, never negative for user wallets"
        timestamptz created_at
    }

    transfers {
        bigint id PK
        text type "TOP_UP, PEER_TRANSFER, WITHDRAWAL, FEE, REVERSAL"
        text status "COMPLETED, HELD, REJECTED, REVERSED"
        bigint amount "paise, greater than 0"
        bigint from_account_id FK
        bigint to_account_id FK
        bigint reversal_of_id FK "set only for REVERSAL, unique"
        text note
        timestamptz created_at
    }

    ledger_entries {
        bigint id PK
        bigint transfer_id FK
        bigint account_id FK
        text direction "DEBIT, CREDIT"
        bigint amount "paise, greater than 0"
        timestamptz created_at
    }

    transfer_status_history {
        bigint id PK
        bigint transfer_id FK
        text old_status "NULL when created"
        text new_status
        text changed_by "system, admin, seed"
        timestamptz changed_at
    }

    idempotency_keys {
        bigint id PK
        bigint user_id FK
        uuid idempotency_key "unique per user"
        text request_hash "SHA-256"
        text status "IN_PROGRESS, COMPLETED"
        int response_code
        text response_body
        timestamptz created_at
    }

    risk_rules {
        bigint id PK
        text code UK "LARGE_AMOUNT, DAILY_LIMIT, VELOCITY"
        text action "HOLD, FLAG"
        bigint amount_threshold "paise"
        int count_threshold
        int window_minutes
        boolean enabled
    }

    risk_flags {
        bigint id PK
        bigint transfer_id FK
        text rule_code
        text action "HOLD, FLAG"
        timestamptz created_at
        text llm_label "likely_ok, review, likely_fraud"
        text llm_explanation
    }

    reconciliation_runs {
        bigint id PK
        timestamptz started_at
        timestamptz finished_at
        text status "RUNNING, PASSED, FAILED"
        int issue_count
    }

    reconciliation_issues {
        bigint id PK
        bigint run_id FK
        text check_name
        bigint entity_id "transfer or account id"
        bigint expected
        bigint actual
    }

    job_locks {
        bigint id PK
        text job_name UK
    }
```

## 4. Indexes

| Index | Serves |
|---|---|
| `ix_ledger_entries_account_time (account_id, created_at DESC, id DESC)` | Statements, newest first; `DAILY_LIMIT` and `VELOCITY` rules |
| `ix_ledger_entries_transfer (transfer_id)` | All lines of one transfer; reconciliation |
| `ix_transfers_from_time (from_account_id, created_at)` | Statement questions and flag explanations (transfers sent) |
| `ix_transfers_to_time (to_account_id, created_at)` | Statement questions and flag explanations (transfers received) |
| `ux_accounts_user_label (user_id, label)` | One label per user; finding a user's wallets |
| `ux_accounts_system_kind (kind) WHERE user_id IS NULL` | One of each system account |
| `ux_users_email_lower (lower(email))` | Case-insensitive unique email |
| `ix_risk_flags_transfer (transfer_id)` | Flags for a transfer |
| `ix_transfer_status_history_transfer (transfer_id)` | History of a transfer |
| `ix_reconciliation_issues_run (run_id)` | Issues found in one run |

Every index on `ledger_entries` and `transfers` is maintained on every transfer, so indexes were added only for queries the application runs often. The nightly reconciliation reads whole tables and uses none of them by design.