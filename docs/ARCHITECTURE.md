# Architecture

## Overview

The system is a three-tier web application:

- a **React single-page app** (TypeScript, Vite) that talks to the API over `/api`;
- a **Spring Boot REST API** that holds all business rules, authentication and authorization;
- a **MySQL 8 database** whose schema and reference data are managed by Flyway.

All validation and business rules live on the server. The frontend shows the same rules for a good user experience (for example the premium breakdown and the remaining nominee share), but it never decides anything on its own.

```mermaid
flowchart LR
    subgraph Browser
        UI["React 18 SPA<br/>React Router · Axios · Recharts"]
    end
    subgraph Backend["Spring Boot 3 (Java 17)"]
        SEC["Security filter chain<br/>JWT filter · role checks"]
        API["REST controllers<br/>/api/**"]
        SVC["Services<br/>premium · policy · nominee · claim · payment · dashboard · audit"]
        REPO["Spring Data JPA repositories<br/>+ specifications + SQL aggregation"]
        FLY["Flyway<br/>V1 schema · V2 seed · V3 demo"]
    end
    DB[("MySQL 8")]
    E2E["Playwright<br/>(e2e/)"]

    UI -- "HTTPS / JSON<br/>Bearer token" --> SEC --> API --> SVC --> REPO --> DB
    FLY --> DB
    E2E -. "drives the real UI" .-> UI
```

## Backend layers

| Package | Responsibility |
|---------|----------------|
| `controller` | HTTP mapping, bean validation (`@Valid`), method-level role checks (`@PreAuthorize`), status codes |
| `service` | Transactions and business rules: `PremiumCalculator`, `PolicyService`, `NomineeService`, `ClaimService`, `PaymentService`, `DashboardService`, `AuthService`, `PlanService`, `AuditService`, `AuditLogService` |
| `repository` | Spring Data JPA repositories, JPA Specifications for filtered lists, JPQL/native aggregate queries for the dashboard and reports |
| `entity` | JPA entities (`AppUser`, `InsurancePlan`, `Policy`, `Nominee`, `Claim`, `Payment`, `AuditLog`) and enums |
| `mapper` | Hand-written entity → DTO mapping (no reflection mappers) |
| `security` | `JwtAuthenticationFilter`, `JwtService`, `CurrentUserProvider`, `AuthUser` principal |
| `dto` | Immutable Java records for requests and responses |
| `exception` | Domain exceptions and `GlobalExceptionHandler` |

Supporting components:

- `ReferenceGenerator` creates readable references with `SecureRandom` (`POL-<year>-XXXXXX`, `CLM-<year>-XXXXXX`, `RCPT-<yyyyMMdd>-XXXXXX`); callers re-check uniqueness against the database.
- `SortParser` whitelists sortable fields for each list endpoint, so clients can only sort by known properties.
- `AppProperties` binds `app.jwt`, `app.cors`, `app.premium.tax-percent` and `app.dashboard.renewal-window-days`.
- `OpenApiConfig` publishes the OpenAPI document and Swagger UI.

## Request flow

1. The SPA sends `Authorization: Bearer <token>` with each request.
2. `JwtAuthenticationFilter` validates the token (HS256, subject = email, `uid` claim) and loads the active user. Invalid or missing tokens on protected routes return `401`.
3. Spring Security requires authentication for everything except `POST /api/auth/register`, `POST /api/auth/login`, the Swagger/OpenAPI paths and `OPTIONS` preflight requests.
4. `@PreAuthorize` on controller methods restricts actions such as plan changes (`ADMIN`), policy status changes and claim reviews (`AGENT`, `ADMIN`), and the dashboard, reports and audit log (`ADMIN`). A missing role returns `403`.
5. Services take the caller from `CurrentUserProvider` and scope data access: customers only ever read or modify their own policies, nominees, claims and payments; staff see all. Ownership is checked in the service, not just hidden in the UI.
6. `GlobalExceptionHandler` converts domain exceptions and validation errors into a single JSON shape:

```json
{
  "timestamp": "2026-12-23T06:21:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Nominee shares cannot exceed 100% in total. Current total is 90%; remaining share is 10%.",
  "path": "/api/policies/9/nominees",
  "fieldErrors": null
}
```

| Exception | HTTP status |
|-----------|-------------|
| `ResourceNotFoundException` | 404 |
| `BadRequestException` | 400 |
| `ConflictException`, data integrity violations | 409 |
| `UnauthorizedException`, authentication errors | 401 |
| `ForbiddenException`, `AccessDeniedException` | 403 |
| Bean validation (`MethodArgumentNotValidException`) | 400 with `fieldErrors` |
| Anything unexpected | 500 (generic message; details only in logs) |

## Security

- **Authentication:** email + password. Passwords are hashed with BCrypt. A successful login or registration returns a signed JWT access token and the user profile.
- **Token:** HS256, secret from `JWT_SECRET` (minimum 32 bytes), lifetime from `JWT_EXPIRATION_MS` (default 1 hour). There is no refresh token; the SPA signs out on `401`.
- **Authorization:** stateless sessions; method-level role checks plus ownership checks in services.
- **CORS:** explicit allow-list from `CORS_ALLOWED_ORIGINS`; credentials are not allowed because the token travels in the `Authorization` header.
- **Registration** always creates a `CUSTOMER`; staff accounts come from seed data (or manual database administration).
- **Transport:** TLS is expected to be terminated by a reverse proxy in a real deployment; the app itself serves plain HTTP.

## Domain model

```mermaid
erDiagram
    USERS ||--o{ POLICIES : "owns as customer"
    INSURANCE_PLANS ||--o{ POLICIES : "is sold as"
    POLICIES ||--o{ NOMINEES : "has"
    POLICIES ||--o{ CLAIMS : "is subject of"
    USERS ||--o{ CLAIMS : "submits"
    USERS ||--o{ CLAIMS : "reviews"
    POLICIES ||--o{ PAYMENTS : "receives"
    CLAIMS ||--o| PAYMENTS : "settled by"
    USERS ||--o{ PAYMENTS : "records"
    USERS ||--o{ AUDIT_LOGS : "acts"

    USERS { bigint id PK string email UK string role }
    INSURANCE_PLANS { bigint id PK string plan_code UK string category }
    POLICIES { bigint id PK string policy_number UK bigint customer_id FK bigint plan_id FK string status }
    NOMINEES { bigint id PK bigint policy_id FK decimal share_percent }
    CLAIMS { bigint id PK string claim_number UK bigint policy_id FK bigint customer_id FK string status }
    PAYMENTS { bigint id PK string payment_reference UK bigint policy_id FK bigint claim_id FK string payment_type }
    AUDIT_LOGS { bigint id PK bigint actor_id FK string action string entity_type }
```

Full column details are in [DATABASE.md](DATABASE.md).

## Business rules

### Premium calculation (`PremiumCalculator`)

```
grossPremium = basePremium × ageFactor × coverageFactor × termFactor × riskFactor
taxAmount    = grossPremium × taxPercent / 100
totalPremium = grossPremium + taxAmount
```

- `ageFactor` from the age band (18–30 → 1.00, 31–40 → 1.15, 41–50 → 1.45, 51–60 → 1.90, 61–70 → 2.40, 71+ → 3.00).
- `coverageFactor = coverageAmount / 500000`.
- `termFactor` from the term (1 → 1.00, 2–3 → 0.98, 4–5 → 0.95, 6+ → 0.92).
- `riskFactor` from the risk level (`LOW` 1.00, `MEDIUM` 1.15, `HIGH` 1.35).
- `grossPremium` and `taxAmount` are rounded to 2 decimals with `HALF_UP`; `totalPremium = grossPremium + taxAmount`.
- The engine checks the plan's limits: coverage between `minCoverage` and `maxCoverage`, age between `minAge` and `maxAge` (and at least 18), term between `minTermYears` and `maxTermYears`, and that the plan is active.
- The same calculator is used for quotes and for policy issuance. On issuance the factors, tax and annual premium are stored on the policy; `PolicyDetail` returns them as a `PremiumBreakdown`.

### Policy lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : policy issued
    ACTIVE --> LAPSED
    ACTIVE --> CANCELLED
    ACTIVE --> EXPIRED
    LAPSED --> ACTIVE : manual status change or premium payment
    LAPSED --> CANCELLED
    LAPSED --> EXPIRED
    CANCELLED --> [*]
    EXPIRED --> [*]
```

- Start date defaults to today and cannot be in the past.
- `endDate = startDate + termYears − 1 day`; `nextDueDate = startDate + 1 year`, capped at `endDate`.
- Customers buy for themselves (`customerId` is optional and must be their own id). Staff must pass `customerId` of an existing customer.
- Status transitions are validated by `PolicyStatus.canTransitionTo`. Expiry is not scheduled automatically.

### Nominee rules (`NomineeService`)

- Maximum 5 nominees per policy.
- Each share is greater than 0 and at most 100. Adding or updating is rejected when the new total would exceed 100%; the error states the remaining share.
- Shares may total less than 100% while the policy is active. A claim can be submitted only when they total exactly 100% (or when the policy has no nominees).
- Nominees cannot be modified on `CANCELLED` or `EXPIRED` policies. Removing a nominee is not blocked by the share total.
- `PolicyDetail` includes `nominees`, `nomineeTotalShare` and `nomineesComplete`.

### Claim workflow (`ClaimService`, `PaymentService`)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : customer submits on an ACTIVE policy
    SUBMITTED --> UNDER_REVIEW : agent/admin starts review
    UNDER_REVIEW --> APPROVED : agent/admin sets approved amount
    UNDER_REVIEW --> REJECTED : agent/admin with remarks
    APPROVED --> SETTLED : settlement payment recorded
    REJECTED --> [*]
    SETTLED --> [*]
```

- Submission (customer, own policy): policy must be `ACTIVE`, today must be within the cover period, incident date between the policy start date and today, claimed amount at most the coverage amount, nominee shares complete when nominees exist.
- Review (agent/admin): only from `SUBMITTED` to `UNDER_REVIEW`; approve or reject only from `UNDER_REVIEW`.
- Approval requires `approvedAmount` > 0 and ≤ claimed amount and ≤ coverage amount. Rejection requires remarks.
- `SETTLED` cannot be set through the status endpoint; it is set by `PaymentService` when a settlement payment is recorded.

### Payments (`PaymentService`)

- **PREMIUM:** policy must be `ACTIVE` or `LAPSED`, amount must equal the stored `annualPremium`. A customer can pay only their own policy; staff can pay for any. The policy becomes `ACTIVE` if it was `LAPSED`, and `nextDueDate = min(paymentDate + 1 year, endDate)`.
- **CLAIM_SETTLEMENT:** staff only. `claimId` is required, the claim must belong to the policy and be `APPROVED`, and the amount must equal `approvedAmount`. The claim becomes `SETTLED` and `settledAt` is set.
- Payment date cannot be in the future; it defaults to today. Every payment gets a unique receipt reference and status `SUCCESS`.

### Dashboard and reports (`DashboardService`)

All numbers come from database aggregation:

- policy counts by status: `COUNT` queries on `policies`;
- customer count: `COUNT` of users with role `CUSTOMER`;
- premium collected and claims settled: `COALESCE(SUM(amount), 0)` over `payments` grouped by `payment_type`;
- claims by status: `GROUP BY status` on `claims`, zero-filled for every enum value;
- policy mix: `GROUP BY` plan category with policy count and total annual premium;
- monthly report: sums per month for the last N months, with empty months filled with zero;
- claims report: total claimed, approved (`APPROVED` + `SETTLED`) and settled (`SETTLED`) amounts, claims ratio = settled ÷ claimed, approval rate = (approved + settled) ÷ decided claims where decided = approved + settled + rejected (0 when there are no decided claims);
- upcoming renewals: `ACTIVE` policies with `next_due_date` between today and today + `RENEWAL_WINDOW_DAYS` (default 30).

### Audit log (`AuditService`)

- `AuditService.record(...)` is called inside the same transaction as the change it describes, so a failed change leaves no audit entry.
- Stored actions: `USER_REGISTERED`, `POLICY_ISSUED`, `POLICY_STATUS_CHANGED`, `NOMINEE_ADDED`, `NOMINEE_UPDATED`, `NOMINEE_REMOVED`, `CLAIM_SUBMITTED`, `CLAIM_UNDER_REVIEW`, `CLAIM_APPROVED`, `CLAIM_REJECTED`, `CLAIM_SETTLED`, `PREMIUM_PAYMENT_RECORDED`, `CLAIM_SETTLEMENT_RECORDED`, `PLAN_CREATED`, `PLAN_UPDATED`.
- Each row stores the actor id, actor email snapshot, action, entity type and id, a short details string and the timestamp. Actor display names are resolved from `users` at read time; the foreign key is `ON DELETE SET NULL` so entries survive user removal.

## Frontend

| Route | Page | Roles |
|-------|------|-------|
| `/login`, `/register` | Sign in, customer registration | public |
| `/` | Redirect to `/dashboard` for admins, `/policies` otherwise | authenticated |
| `/plans` | Plan catalogue with quote form, breakdown card and "Buy this policy" | authenticated |
| `/policies` | Policy list with search, filters, sorting and pagination | authenticated (customers see their own) |
| `/policies/:id` | Summary, premium snapshot, record premium payment, status change (staff), nominees, claims on the policy, payments on the policy, claim form (customers), submit claim | authenticated (owner or staff) |
| `/claims` | Claims list with status filter; customers can submit a claim; staff can start review, approve, reject and settle | authenticated |
| `/payments` | Ledger with type filter; staff record payments | authenticated |
| `/dashboard` | Admin dashboard with charts and upcoming renewals | `ADMIN` |
| `/reports` | Monthly, claims and policy-mix reports with 6/12/24-month selector | `ADMIN` |
| `/audit-logs` | Paginated audit log | `ADMIN` |

- `AuthContext` keeps the token and user in `localStorage`, restores the session through `GET /api/auth/me`, and clears it on `401` (axios response interceptor).
- `ProtectedRoute` and `Layout` render role-aware navigation and an "Access denied" state when a user opens a page outside their role.
- Charts use Recharts (bar, pie and composed charts). Styling is plain CSS in `src/styles.css` with a small set of shared components in `src/components/ui.tsx`.
- `PremiumBreakdownCard` renders the quote or stored breakdown the same way everywhere.
- Status style maps in `src/utils/format.ts` keep colors and labels consistent across pages.

## Testing approach

| Layer | Tool | What it covers |
|-------|------|----------------|
| Unit | JUnit 5 + Mockito (`service/*Test`) | Premium rules and bands, auth registration/login rules, policy issuance and transitions, nominee share rules, claim workflow and validations, payment rules, dashboard and report calculations |
| Integration | JUnit 5 + MockMvc + MySQL (`integration/*IntegrationTest`) | Real HTTP requests through the security filter chain against a Flyway-migrated MySQL database: authentication and role enforcement, validation errors, ownership rules, end-to-end status flows, dashboard/report aggregates on seeded data |
| Build | `tsc --noEmit` + `vite build` | Frontend type safety and production bundle |
| Browser | Playwright (`e2e/tests/insurance-flow.spec.ts`) | Real UI journey for all three roles against the running backend and frontend, plus explicit screenshots into `docs/screenshots/` |

Integration tests reset the `insurance_test` schema with Flyway `clean` + `migrate` (allowed only in the test profile) before the context starts, and use `classpath:db/migration` only, so the demo data does not affect assertions.

## Trade-offs and possible next steps

- No refresh token, token revocation list or logout endpoint (stateless JWT only).
- No scheduled job for policy expiry or renewal reminders.
- Payment recording is a ledger only; a real gateway, refunds and reconciliation are out of scope.
- No separate "auditor" role; the audit log is admin-only and read-only.
- Staff policy issuance is available through the API only; the UI focuses on customer self-service.
- Plans are seeded and editable by admins through the API; there is no plan management screen in the UI.
