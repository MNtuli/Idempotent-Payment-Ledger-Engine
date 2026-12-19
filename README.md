# Idempotent Payment & Ledger Engine

A backend payment ledger service built with **Java 21**, **Spring Boot 3.4**, and **PostgreSQL 16** that models how real fintech systems prevent double-charges, race conditions, deadlocks, and lost money.

> **Status:** Active build (Sprints 1–2 complete & verified; Sprints 3–5 in progress).

---

## Why This Project Exists (Failure Modes Prevented)

Simple CRUD balance updates break quickly in production. This engine is designed to prevent five common payment failures:

| Failure Mode | How This System Prevents It | Status |
|---|---|---|
| **Floating-point rounding drift** | All amounts and balances are stored as integer cents (`BIGINT`), never `float`/`double`. | Built |
| **Broken financial audit trail** | Append-only double-entry `ledger_entries` (`DEBIT` + `CREDIT`, `CHECK (amount_cents > 0)`, `ON DELETE RESTRICT`). | Built |
| **Concurrent double-spends (race conditions)** | Pessimistic row-level locking (`SELECT ... FOR UPDATE`) inside `@Transactional` transfers. | Built |
| **Deadlocks on opposite transfers (`A→B` & `B→A`)** | Deterministic lock ordering—accounts are always locked in ascending `UUID` order. | Built |
| **Duplicate charges on network retries** | `Idempotency-Key` header storage + request payload hash verification (`409`/`422` on mismatch). | Planned (Sprint 3) |

---

## Architecture & Transfer Flow

Built as a **modular monolith** so `accounts`, `transactions`, and `ledger_entries` share a single PostgreSQL ACID transaction boundary.

```mermaid
flowchart LR
    Client["Client / Swagger UI"] -->|"POST /api/transfers"| Controller["TransferController"]
    Controller -->|"@Valid TransferRequest"| Service["TransferService (@Transactional)"]
    Service -->|"1. Lock accounts in sorted UUID order (FOR UPDATE)"| AccountRepo["AccountRepository"]
    Service -->|"2. Record COMPLETED transaction"| TxRepo["TransactionRepository"]
    Service -->|"3. Append immutable DEBIT & CREDIT rows"| LedgerRepo["LedgerEntryRepository"]
    AccountRepo --> DB[("PostgreSQL 16 + Flyway")]
    TxRepo --> DB
    LedgerRepo --> DB
```

### Package Layout
```text
src/main/java/com/system/ledger/
├── LedgerApplication.java       # Spring Boot entry point
├── account/
│   ├── Account.java             # JPA entity mapped to accounts
│   └── AccountRepository.java   # Derived lookups + findByIdForUpdate (PESSIMISTIC_WRITE)
├── ledger/
│   ├── Transaction.java         # JPA entity mapped to transactions
│   ├── TransactionStatus.java   # PENDING | COMPLETED | FAILED
│   ├── TransactionRepository.java
│   ├── LedgerEntry.java         # Immutable append-only entity (no setters)
│   ├── EntryType.java           # DEBIT | CREDIT
│   └── LedgerEntryRepository.java
└── transfer/
    ├── TransferController.java  # POST /api/transfers
    ├── TransferService.java     # @Transactional transfer + deadlock-safe locking
    ├── TransferRequest.java     # Validated request record
    └── TransferResponse.java    # Response record
```

---

## Tech Stack

- **Language & Framework:** Java 21, Spring Boot 3.4.1 (Web, Data JPA, Validation)
- **Database & Migrations:** PostgreSQL 16 (`postgres:16-alpine`), Flyway (`ddl-auto: validate`)
- **API Docs:** OpenAPI 3 / Swagger UI (`springdoc-openapi`)
- **Tooling:** Maven, Docker Compose, Lombok
- **Planned Testing & CI:** Testcontainers (PostgreSQL), multi-threaded race-condition tests, GitHub Actions

---

## Database Schema (`V1__init_ledger.sql`)

- **`accounts`**: `id` (`UUID` PK), `name`, `account_number` (unique), `balance_cents` (`BIGINT CHECK >= 0`), `created_at`
- **`transactions`**: `id` (`UUID` PK), `reference` (unique), `status` (`CHECK IN ('PENDING','COMPLETED','FAILED')`), `created_at`
- **`ledger_entries`**: `id` (`UUID` PK), `transaction_id` (FK, `ON DELETE RESTRICT`), `account_id` (FK, `ON DELETE RESTRICT`), `entry_type` (`CHECK IN ('DEBIT','CREDIT')`), `amount_cents` (`BIGINT CHECK > 0`), `created_at` — indexed on both foreign keys.

---

## Run Locally

### Prerequisites
- Java 21, Maven, Docker Desktop

### 1. Start PostgreSQL
```bash
docker compose up -d
```
*(Docker Postgres is mapped to host port `5433` to avoid colliding with any local PostgreSQL service on `5432`.)*

### 2. Start the API
```bash
mvn spring-boot:run
```
Flyway automatically applies `V1__init_ledger.sql`, and Hibernate validates every entity against the schema at startup.

### 3. Open Swagger UI
Visit **`http://localhost:8080/swagger-ui.html`** to explore and invoke `POST /api/transfers`.

---

## Quick Verification Example

### Seed two test accounts
```bash
docker compose exec -T db psql -U app_user -d app_db -c "INSERT INTO accounts (id, name, account_number, balance_cents) VALUES ('11111111-1111-1111-1111-111111111111', 'Alice', 'ACC-001', 10000), ('22222222-2222-2222-2222-222222222222', 'Bob', 'ACC-002', 0) ON CONFLICT DO NOTHING;"
```

### Transfer R25.00 (`2500` cents) from Alice to Bob
```json
POST /api/transfers
{
  "fromAccountId": "11111111-1111-1111-1111-111111111111",
  "toAccountId": "22222222-2222-2222-2222-222222222222",
  "amountCents": 2500,
  "reference": "TX-TEST-001"
}
```
**Expected response (`201 Created`):**
- `transactionId`, `reference`, `status: "COMPLETED"`, `createdAt`

### Verify double-entry state in Postgres
```bash
docker compose exec -T db psql -U app_user -d app_db -c "SELECT name, balance_cents FROM accounts; SELECT entry_type, amount_cents, account_id FROM ledger_entries;"
```
```text
 name  | balance_cents
-------+---------------
 Alice |          7500
 Bob   |          2500

 entry_type | amount_cents |              account_id
------------+--------------+--------------------------------------
 DEBIT      |         2500 | 11111111-1111-1111-1111-111111111111
 CREDIT     |         2500 | 22222222-2222-2222-2222-222222222222
```