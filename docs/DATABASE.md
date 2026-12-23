# Database

MySQL 8, InnoDB, `utf8mb4` / `utf8mb4_unicode_ci`. The schema is versioned with Flyway and validated by Hibernate on startup (`spring.jpa.hibernate.ddl-auto=validate`), so the entities must match the migrations exactly.

## Entity relationship diagram

```mermaid
erDiagram
    USERS ||--o{ POLICIES : "customer_id"
    INSURANCE_PLANS ||--o{ POLICIES : "plan_id"
    POLICIES ||--o{ NOMINEES : "policy_id"
    POLICIES ||--o{ CLAIMS : "policy_id"
    USERS ||--o{ CLAIMS : "customer_id / reviewer_id"
    POLICIES ||--o{ PAYMENTS : "policy_id"
    CLAIMS ||--o{ PAYMENTS : "claim_id"
    USERS ||--o{ PAYMENTS : "recorded_by"
    USERS ||--o{ AUDIT_LOGS : "actor_id"

    USERS {
        bigint id PK
        varchar full_name
        varchar email UK
        varchar password_hash
        varchar role
        varchar phone
        date date_of_birth
        boolean active
        timestamp created_at
    }
    INSURANCE_PLANS {
        bigint id PK
        varchar plan_code UK
        varchar name
        varchar category
        varchar description
        decimal base_premium
        decimal min_coverage
        decimal max_coverage
        int min_age
        int max_age
        int min_term_years
        int max_term_years
        boolean active
        timestamp created_at
    }
    POLICIES {
        bigint id PK
        varchar policy_number UK
        bigint customer_id FK
        bigint plan_id FK
        varchar status
        decimal coverage_amount
        int term_years
        varchar risk_level
        int age_at_issue
        decimal annual_premium
        date start_date
        date end_date
        date next_due_date
    }
    NOMINEES {
        bigint id PK
        bigint policy_id FK
        varchar name
        varchar relationship
        date date_of_birth
        decimal share_percent
    }
    CLAIMS {
        bigint id PK
        varchar claim_number UK
        bigint policy_id FK
        bigint customer_id FK
        varchar claim_type
        date incident_date
        varchar description
        decimal claimed_amount
        decimal approved_amount
        varchar status
        bigint reviewer_id FK
        varchar review_remarks
        timestamp submitted_at
        timestamp reviewed_at
        timestamp settled_at
    }
    PAYMENTS {
        bigint id PK
        varchar payment_reference UK
        bigint policy_id FK
        bigint claim_id FK
        varchar payment_type
        decimal amount
        varchar method
        varchar status
        varchar notes
        date payment_date
        bigint recorded_by FK
        timestamp created_at
    }
    AUDIT_LOGS {
        bigint id PK
        bigint actor_id FK
        varchar actor_email
        varchar action
        varchar entity_type
        bigint entity_id
        varchar details
        timestamp created_at
    }
```

## Migrations

| Location | File | Content |
|----------|------|---------|
| `classpath:db/migration` | `V1__init_schema.sql` | All seven tables, constraints and indexes |
| `classpath:db/migration` | `V2__seed_data.sql` | Four demo users (BCrypt hashes) and six insurance plans |
| `classpath:db/demo` | `V3__demo_data.sql` | Demo transactions: 8 policies, 6 nominees, 5 claims, 9 payments with `CURDATE()`-relative dates |

- Default `FLYWAY_LOCATIONS` is `classpath:db/migration,classpath:db/demo`, so a local start is populated. Set `FLYWAY_LOCATIONS=classpath:db/migration` to load only the schema and reference data.
- The demo migration lives outside `db/migration` so tests (which use only `classpath:db/migration`) never load the demo transactions.
- `V3__demo_data.sql` inserts fixed policy/claim/payment ids implicitly through the foreign keys (`policy_id` 1–8, `claim_id` 1–2) and fixed references (`POL-2026-1001`…, `CLM-2026-2001`…, `RCPT-2026-3001`…). It is intended for a fresh database only.
- Hibernate never changes the schema (`ddl-auto: validate`).

## Tables

### `users`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `full_name` | `VARCHAR(100)` NOT NULL | |
| `email` | `VARCHAR(150)` NOT NULL | unique (`uk_users_email`), stored and compared lower-case |
| `password_hash` | `VARCHAR(255)` NOT NULL | BCrypt |
| `role` | `VARCHAR(20)` NOT NULL | `ADMIN`, `AGENT`, `CUSTOMER` |
| `phone` | `VARCHAR(20)` NULL | |
| `date_of_birth` | `DATE` NULL | needed to issue a policy and to compute age |
| `active` | `BOOLEAN` NOT NULL default `TRUE` | inactive users cannot log in |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |

Index: `idx_users_role (role)`.

### `insurance_plans`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `plan_code` | `VARCHAR(30)` NOT NULL | unique (`uk_plans_code`), uppercase letters, digits, hyphens |
| `name` | `VARCHAR(120)` NOT NULL | |
| `category` | `VARCHAR(20)` NOT NULL | `LIFE`, `HEALTH`, `MOTOR` |
| `description` | `VARCHAR(500)` NULL | |
| `base_premium` | `DECIMAL(12,2)` NOT NULL | base for 5,00,000 cover, 1 year, age 18–30, low risk |
| `min_coverage` / `max_coverage` | `DECIMAL(14,2)` NOT NULL | allowed coverage range |
| `min_age` / `max_age` | `INT` NOT NULL | allowed age range |
| `min_term_years` / `max_term_years` | `INT` NOT NULL | allowed term range |
| `active` | `BOOLEAN` NOT NULL default `TRUE` | inactive plans cannot be quoted or sold |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |

Indexes: `idx_plans_category (category)`, `idx_plans_active (active)`.

Seeded plans:

| Code | Name | Category | Base premium | Coverage range | Age | Term |
|------|------|----------|-------------:|----------------|-----|------|
| `LIFE-SHIELD-TERM` | Life Shield Term Plan | LIFE | 12,000.00 | 5,00,000 – 1,00,00,000 | 18–60 | 5–30 |
| `LIFE-WEALTH-ENDOW` | Life Wealth Endowment Plan | LIFE | 24,000.00 | 2,00,000 – 50,00,000 | 18–55 | 10–25 |
| `HEALTH-FAMILY-CARE` | Health Family Care | HEALTH | 8,500.00 | 2,00,000 – 20,00,000 | 18–65 | 1–5 |
| `HEALTH-CRITICAL` | Health Critical Illness Cover | HEALTH | 6,000.00 | 3,00,000 – 30,00,000 | 18–60 | 1–3 |
| `MOTOR-COMPREHENSIVE` | Motor Comprehensive Cover | MOTOR | 9,500.00 | 1,00,000 – 30,00,000 | 18–70 | 1–3 |
| `MOTOR-THIRD-PARTY` | Motor Third Party Liability | MOTOR | 3,400.00 | 50,000 – 5,00,000 | 18–75 | 1–3 |

### `policies`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `policy_number` | `VARCHAR(30)` NOT NULL | unique (`uk_policies_number`), format `POL-<year>-XXXXXX` |
| `customer_id` | `BIGINT` NOT NULL | FK → `users.id` |
| `plan_id` | `BIGINT` NOT NULL | FK → `insurance_plans.id` |
| `status` | `VARCHAR(20)` NOT NULL | `ACTIVE`, `LAPSED`, `CANCELLED`, `EXPIRED` |
| `coverage_amount` | `DECIMAL(14,2)` NOT NULL | |
| `term_years` | `INT` NOT NULL | |
| `risk_level` | `VARCHAR(10)` NOT NULL | `LOW`, `MEDIUM`, `HIGH` |
| `age_at_issue` | `INT` NOT NULL | age of the customer on the start date |
| `base_premium` | `DECIMAL(12,2)` NOT NULL | premium snapshot: plan base at issuance |
| `age_factor` | `DECIMAL(6,3)` NOT NULL | |
| `coverage_factor` | `DECIMAL(8,4)` NOT NULL | |
| `term_factor` | `DECIMAL(6,3)` NOT NULL | |
| `risk_factor` | `DECIMAL(6,3)` NOT NULL | |
| `gross_premium` | `DECIMAL(12,2)` NOT NULL | |
| `tax_percent` | `DECIMAL(5,2)` NOT NULL | tax rate applied |
| `tax_amount` | `DECIMAL(12,2)` NOT NULL | |
| `annual_premium` | `DECIMAL(12,2)` NOT NULL | total payable per year (gross + tax) |
| `start_date` | `DATE` NOT NULL | |
| `end_date` | `DATE` NOT NULL | `start_date + term_years − 1 day` |
| `next_due_date` | `DATE` NOT NULL | next premium due date |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |
| `updated_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | |

Indexes: `idx_policies_customer`, `idx_policies_plan`, `idx_policies_status`, `idx_policies_next_due`, `idx_policies_created`. The `idx_policies_next_due` index supports the dashboard's upcoming-renewal query.

The factor and premium columns are a snapshot of the calculation at issuance. They are returned in `PolicyDetail.premiumBreakdown` and are never recalculated.

### `nominees`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `policy_id` | `BIGINT` NOT NULL | FK → `policies.id` `ON DELETE CASCADE` |
| `name` | `VARCHAR(100)` NOT NULL | |
| `relationship` | `VARCHAR(50)` NOT NULL | free text, e.g. Spouse, Mother |
| `date_of_birth` | `DATE` NULL | |
| `share_percent` | `DECIMAL(5,2)` NOT NULL | > 0 and ≤ 100 per nominee; total ≤ 100 enforced by the service |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |
| `updated_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | |

Index: `idx_nominees_policy (policy_id)`.

### `claims`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `claim_number` | `VARCHAR(30)` NOT NULL | unique (`uk_claims_number`), format `CLM-<year>-XXXXXX` |
| `policy_id` | `BIGINT` NOT NULL | FK → `policies.id` |
| `customer_id` | `BIGINT` NOT NULL | FK → `users.id` (owner of the policy) |
| `claim_type` | `VARCHAR(30)` NOT NULL | `DEATH`, `HOSPITALIZATION`, `CRITICAL_ILLNESS`, `ACCIDENT`, `MOTOR_DAMAGE`, `MATURITY`, `OTHER` |
| `incident_date` | `DATE` NOT NULL | between policy start and submission date |
| `description` | `VARCHAR(1000)` NOT NULL | |
| `claimed_amount` | `DECIMAL(14,2)` NOT NULL | ≤ policy coverage |
| `approved_amount` | `DECIMAL(14,2)` NULL | set on approval, ≤ claimed and ≤ coverage |
| `status` | `VARCHAR(20)` NOT NULL | `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `SETTLED` |
| `reviewer_id` | `BIGINT` NULL | FK → `users.id`, set when review starts |
| `review_remarks` | `VARCHAR(500)` NULL | required when rejecting |
| `submitted_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |
| `reviewed_at` | `TIMESTAMP` NULL | set on approval or rejection |
| `settled_at` | `TIMESTAMP` NULL | set when the settlement payment is recorded |

Indexes: `idx_claims_policy`, `idx_claims_customer`, `idx_claims_status`, `idx_claims_submitted`.

### `payments`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `payment_reference` | `VARCHAR(40)` NOT NULL | unique (`uk_payments_reference`), receipt format `RCPT-<yyyyMMdd>-XXXXXX` |
| `policy_id` | `BIGINT` NOT NULL | FK → `policies.id` |
| `claim_id` | `BIGINT` NULL | FK → `claims.id`; required for `CLAIM_SETTLEMENT`, null for `PREMIUM` |
| `payment_type` | `VARCHAR(20)` NOT NULL | `PREMIUM`, `CLAIM_SETTLEMENT` |
| `amount` | `DECIMAL(14,2)` NOT NULL | equals annual premium or approved claim amount |
| `method` | `VARCHAR(20)` NOT NULL | `UPI`, `NET_BANKING`, `CARD`, `CASH`, `CHEQUE` |
| `status` | `VARCHAR(20)` NOT NULL default `SUCCESS` | only `SUCCESS` is used; there is no payment gateway |
| `notes` | `VARCHAR(255)` NULL | |
| `payment_date` | `DATE` NOT NULL | not in the future |
| `recorded_by` | `BIGINT` NOT NULL | FK → `users.id` |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |

Indexes: `idx_payments_policy`, `idx_payments_claim`, `idx_payments_type`, `idx_payments_date`.

### `audit_logs`

| Column | Type | Notes |
|--------|------|-------|
| `id` | `BIGINT` PK auto-increment | |
| `actor_id` | `BIGINT` NULL | FK → `users.id` `ON DELETE SET NULL` |
| `actor_email` | `VARCHAR(150)` NULL | snapshot of the actor's email |
| `action` | `VARCHAR(60)` NOT NULL | e.g. `POLICY_ISSUED`, `CLAIM_APPROVED` |
| `entity_type` | `VARCHAR(40)` NOT NULL | `USER`, `POLICY`, `NOMINEE`, `CLAIM`, `PAYMENT`, `INSURANCE_PLAN` |
| `entity_id` | `BIGINT` NULL | primary key of the affected row (no FK: the log keeps rows for deleted entities) |
| `details` | `VARCHAR(500)` NULL | human-readable summary |
| `created_at` | `TIMESTAMP` NOT NULL default `CURRENT_TIMESTAMP` | |

Indexes: `idx_audit_created (created_at)`, `idx_audit_entity (entity_type, entity_id)`, `idx_audit_actor (actor_id)`.

## Where the rules live

The schema stores the data; the services enforce the cross-row rules inside transactions:

| Rule | Enforced by |
|------|-------------|
| Email unique, plan code unique, references unique | unique constraints + pre-checks with `ConflictException` (409) |
| Nominee total ≤ 100%, at most 5 nominees, no edits on cancelled/expired policies | `NomineeService` |
| Claim only on active policies, within cover period, amount ≤ coverage, nominee shares = 100% | `ClaimService` |
| Approval amount ≤ claimed amount and ≤ coverage; rejection needs remarks | `ClaimService` |
| Premium amount = annual premium; settlement amount = approved amount; LAPSED→ACTIVE; next due date update; claim SETTLED | `PaymentService` |
| Policy status transitions | `PolicyStatus.canTransitionTo` used by `PolicyService` |
| Every write action audited in the same transaction | `AuditService` called from services |

Aggregations used by the dashboard and reports (`SUM`, `COUNT`, `GROUP BY`) are defined on the repositories (`PaymentRepository`, `ClaimRepository`, `PolicyRepository`) and covered by `DashboardServiceTest` and `DashboardIntegrationTest`.

## Timestamps and time zones

- JDBC and Hibernate use UTC (`serverTimezone=UTC`, `hibernate.jdbc.time_zone: UTC`).
- `LocalDate` is used for business dates (start, end, due, incident, payment) and `LocalDateTime` for timestamps (created, submitted, reviewed, settled, audit).
- Demo data uses `CURDATE()` so demo dates stay relative to the day the migration runs.

## Backup and reset

- Reset a local database: drop and recreate the `insurance` schema and restart the backend; Flyway recreates schema and data from scratch.
- The `insurance_test` schema used by the integration tests is cleaned and migrated by `TestDatabaseConfig` (test profile only), which enables Flyway `clean` before `migrate`.
