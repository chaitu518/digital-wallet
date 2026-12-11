# Schema design

## 1. Nouns from the requirements

| Noun | Became | Why |
|---|---|---|
| user | Table `users` | Has its own attributes (name, email, phone, KYC status) and accounts point to it |
| name, email, phone | Columns on `users` | Each describes exactly one user and has no attributes of its own |
| KYC status | Column on `users` + CHECK | Only the current value is needed; small fixed set (PENDING, VERIFIED, REJECTED) |
| wallet | Merged into `accounts` | Wallets and system accounts have the same attributes and behaviour (balance, ledger entries); the only difference is whether a user owns it |
| system account | Merged into `accounts` | Same as wallet. One table means ledger entries need a single `account_id` FK, all accounts share one ID sequence for lock ordering, and reconciliation queries need no joins or unions |
| cash-in, cash-out, fee revenue | Rows in `accounts` (`kind` column) | They are three specific accounts, not new kinds of thing; a partial unique index allows only one of each |
| wallet type (main, savings) | Column `label` on `accounts` | A display name chosen by the user; no rule depends on it, so it stays free text, unique per user |
| currency | Column on `accounts` + CHECK = 'INR' | Only one value today; a column keeps it explicit and easy to extend later |
| balance | Column on `accounts` | Describes one account; stored so a transfer can lock the row and the database can enforce "user wallet >= 0" |
| transfer | Table `transfers` | A business event with its own attributes (type, status, amount, time) that ledger entries point to |
| transfer type | Column on `transfers` + CHECK | Small fixed set: TOP_UP, PEER_TRANSFER, WITHDRAWAL, FEE, REVERSAL |
| transfer status | Column on `transfers` + CHECK | Small fixed set: COMPLETED, HELD, REJECTED, REVERSED |
| fee | A transfer type + the fee revenue account | A fee is its own transfer moving money into the fee revenue account; it needs no table of its own |
| reversal | A transfer type + `reversal_of_id` column | A reversal is a new transfer that points to the original (self-referencing FK, unique so each transfer is reversed at most once) |
| ledger entry | Table `ledger_entries` | One transfer has 2+ lines, each with its own account, direction and amount; too many facts for a column |
| debit / credit | Column `direction` on `ledger_entries` + CHECK | Amounts are stored positive and the direction separately, so a sign mistake cannot hide and `amount > 0` blocks zero lines |
| statement | A query on `ledger_entries` | Computed from rows already stored, newest first, using the `(account_id, created_at, id)` index |

### Nouns for later milestones

| Noun | Becomes | Milestone |
|---|---|---|
| idempotency key | Table `idempotency_keys` | M3 |
| audit log of status changes | Table `transfer_status_history` | M2/M3 |
| nightly report and its problems | Tables `reconciliation_runs`, `reconciliation_issues` | M4 |
| job lock | Table `job_locks` | M4 |
| fraud rule, flag | Tables `risk_rules`, `risk_flags` | M5 |
| statement question | Not stored; answered by querying `ledger_entries` | M5 |

## 2. Relationships and cardinality

| Pair | One side → other side | Other side → one side | FK on |
|---|---|---|---|
| users → accounts | One user has 0 or many accounts | One account belongs to 0 or 1 user (0 for system accounts) | `accounts.user_id` (nullable) |
| accounts → ledger_entries | One account has 0 or many entries | One entry belongs to exactly 1 account | `ledger_entries.account_id` (NOT NULL) |
| transfers → ledger_entries | One transfer has 2 or more entries | One entry belongs to exactly 1 transfer | `ledger_entries.transfer_id` (NOT NULL) |
| transfers → transfers (reversal) | One transfer is reversed at most once | One reversal undoes exactly 1 original | `transfers.reversal_of_id` (nullable, UNIQUE) |

### accounts ↔ transfers is many-to-many

One transfer touches many accounts (both sides of a payment), and one account takes part in many transfers.
This M:N relationship is resolved by `ledger_entries`, which acts as the mapping table and also carries
its own facts: `direction` and `amount`.

```
accounts  1 ──── M  ledger_entries  M ──── 1  transfers
```

### Rules the database cannot enforce

These involve more than one row, so a CHECK constraint cannot see them. They are enforced by the transfer
code (inside one transaction) and verified by the nightly reconciliation job:

- A transfer has at least 2 entries, and its debits equal its credits
- A transfer's `amount` equals the sum of its debits
- A reversal has the same amount as its original, and the original's status becomes REVERSED
- `accounts.balance` equals the balance computed from that account's entries

## 3. ER diagram

```mermaid
erDiagram
    users |o--o{ accounts : "owns"
    accounts ||--o{ ledger_entries : "has"
    transfers ||--|{ ledger_entries : "is made of"
    transfers |o--o| transfers : "reversal_of"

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
```
