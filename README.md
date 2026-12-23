# Enterprise Insurance Management System

A full-stack insurance management application for life, health and motor policies. Customers buy policies and file claims online; agents review claims and record settlements; admins monitor the business with a live dashboard, SQL reports and an audit log.

- **Backend:** Java 17, Spring Boot 3.3, Spring Security (JWT), Spring Data JPA, Flyway, MySQL 8, springdoc-openapi
- **Frontend:** React 18, TypeScript, Vite 5, React Router 6, Recharts, plain CSS
- **Tests:** JUnit 5 + Mockito + MockMvc (108 backend tests) and Playwright browser tests against the real stack

## Screenshots

All screenshots in [`docs/screenshots/`](docs/screenshots) are produced by the Playwright journey in [`e2e/tests/insurance-flow.spec.ts`](e2e/tests/insurance-flow.spec.ts) running against the real backend and a freshly seeded database.

### Login

![Login page](docs/screenshots/login.png)

### Plans and premium breakdown

![Plans page with premium breakdown](docs/screenshots/premium-breakdown.png)

### Customer policies

![Customer policies list](docs/screenshots/customer-policies.png)

### Policy detail: nominees, premium payment, claims

![Policy detail page](docs/screenshots/policy-detail.png)

### Claims review (agent)

![Claims review page](docs/screenshots/claims-review.png)

### Admin dashboard

![Admin dashboard](docs/screenshots/admin-dashboard.png)

### Reports and analytics

![Reports page](docs/screenshots/reports.png)

### Payments ledger

![Payments page](docs/screenshots/payments.png)

### Audit logs

![Audit logs](docs/screenshots/audit-logs.png)

More: [customer claims](docs/screenshots/claims-customer.png).

## Features

### Roles

| Role | What they can do |
|------|------------------|
| `CUSTOMER` | Register and sign in, browse plans, calculate premiums, buy policies for themselves, manage nominees on their own policies, pay premiums, submit claims, view their own claims and payments |
| `AGENT` | Everything a customer can do on their own behalf plus view all policies, issue a policy for a customer, change policy status, review claims (start review, approve, reject), record premium payments and claim settlements, view all claims and payments |
| `ADMIN` | Everything an agent can do plus create and update plans, the admin dashboard, reports and the audit log |

### Insurance plans and premium engine

Plans have a category (`LIFE`, `HEALTH`, `MOTOR`), coverage limits, age limits, term limits and a base premium. Six plans are seeded in `V2__seed_data.sql`. The premium is calculated by a deterministic, rule-based engine (`PremiumCalculator`):

```
gross premium = base premium × age factor × coverage factor × term factor × risk factor
total premium = gross premium + tax (18% by default, configurable with PREMIUM_TAX_PERCENT)
```

| Factor | Rule |
|--------|------|
| Age band | 18–30 ×1.00, 31–40 ×1.15, 41–50 ×1.45, 51–60 ×1.90, 61–70 ×2.40, 71+ ×3.00 |
| Coverage | coverage amount ÷ 500,000 |
| Term | 1 year ×1.00, 2–3 years ×0.98, 4–5 years ×0.95, 6+ years ×0.92 |
| Risk level | `LOW` ×1.00, `MEDIUM` ×1.15, `HIGH` ×1.35 |
| Tax | 18% of gross premium (`PREMIUM_TAX_PERCENT`) |

Every step is returned by `POST /api/premium/quote` and shown in the UI breakdown card. When a policy is issued, the breakdown is stored with the policy as a snapshot, so later plan changes do not alter existing policies.

### Policies

- Issuing a policy validates the plan's coverage, age and term limits and calculates the premium server-side. The customer's age is taken from their date of birth on the start date.
- Status lifecycle: `ACTIVE → LAPSED | CANCELLED | EXPIRED`; `LAPSED → ACTIVE | CANCELLED | EXPIRED`; `CANCELLED` and `EXPIRED` are final. Agents and admins change status with `PATCH /api/policies/{id}/status`.
- The policy list supports pagination, sorting and filters for status, category, customer and a free-text search (policy number, customer name/email, plan name).
- Customers only ever see their own policies; the server scopes every query by the authenticated user.

### Nominees

- Up to 5 nominees per policy; share must be greater than 0 and the total of all shares may never exceed 100%.
- A claim can be submitted on a policy with nominees only when the shares total **exactly 100%**. Policy detail exposes `nomineeTotalShare` and `nomineesComplete` so the UI shows the remaining share.
- Nominees cannot be changed on `CANCELLED` or `EXPIRED` policies. Removing a nominee is not blocked by the share total.

### Claims

- A customer submits a claim on their own `ACTIVE` policy: incident date between the cover start and today, claimed amount up to the coverage amount.
- Workflow: `SUBMITTED → UNDER_REVIEW → APPROVED | REJECTED`; `APPROVED → SETTLED` (only by recording a settlement payment). Rejection requires remarks; approval requires an approved amount that is not more than the claimed amount or the coverage amount.
- Agents and admins see all claims and can filter by status and policy; customers see only their own claims.

### Payments

- No payment gateway: payments are recorded with a generated receipt reference (`RCPT-yyyyMMdd-XXXXXX`), method (`UPI`, `NET_BANKING`, `CARD`, `CASH`, `CHEQUE`), date and notes.
- **Premium payment:** customers (own policy) and staff. Allowed on `ACTIVE` or `LAPSED` policies; the amount must equal the annual premium. A `LAPSED` policy becomes `ACTIVE` again, and the next due date becomes `paymentDate + 1 year`, capped at the policy end date.
- **Claim settlement:** staff only. The claim must be `APPROVED` and the amount must equal the approved amount. The claim becomes `SETTLED`.

### Dashboard, reports and audit log

- Admin dashboard: policy counts by status, customer count, premium collected, claims settled, pending claims, portal mix, claims by status and upcoming renewals in the next 30 days. All values come from SQL aggregation (`SUM`, `COUNT`, `GROUP BY`) in the repositories.
- Reports: monthly premium collection vs claim settlements for 6/12/24 months (including empty months), claims report (claimed / approved / settled, claims ratio, approval rate) and policy mix.
- Audit log: every write action records actor, action, entity and details in the same transaction (registration, policy issued, status changes, nominee changes, claim transitions, payments, plan changes). The admin sees the newest entries first.

## Repository structure

```
backend/                 Spring Boot 3 application
  src/main/java/com/insurance/
    config/              security, OpenAPI, CORS, AppProperties
    controller/          REST controllers
    dto/                 request and response records
    entity/              JPA entities and enums
    exception/           domain exceptions and global error handler
    mapper/              entity -> DTO mapping
    repository/          Spring Data repositories, projections, specifications
    security/            JWT filter, token service, current user provider
    service/             business logic (premium engine, policies, nominees, claims, payments, dashboard, audit)
  src/main/resources/
    application.yml
    db/migration/        V1 schema, V2 seed users and plans
    db/demo/             V3 demo transactions (local exploration, loaded by default)
  src/test/java/         unit tests and MockMvc integration tests
  Dockerfile
frontend/                React + TypeScript application
  src/api/               axios client, typed services, types
  src/components/        layout, route guard, shared UI, premium breakdown card
  src/pages/             login, register, plans, policies, policy detail, claims, payments, dashboard, reports, audit logs
  Dockerfile, nginx.conf
e2e/                     Playwright browser journey and screenshots
docs/
  ARCHITECTURE.md        design, request flow, rules, testing strategy
  API.md                 every endpoint with request/response details
  DATABASE.md            schema, relationships, migrations
  screenshots/           UI screenshots referenced above
docker-compose.yml       MySQL + backend + frontend
.github/workflows/ci.yml CI: backend tests (with MySQL service) and frontend build
.env.example             every supported environment variable
```

## Quick start

### Option A: Docker Compose

Requires Docker with the Compose plugin.

```bash
cp .env.example .env          # optional: change passwords and JWT_SECRET
docker compose up --build
```

- UI: <http://localhost:3000>
- API: <http://localhost:8080>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- MySQL: `localhost:3306` (database `insurance`)

Flyway runs on backend startup and loads the schema, seed users/plans and demo transactions. To skip the demo transactions, set `FLYWAY_LOCATIONS=classpath:db/migration` in `.env`.

### Option B: Run locally

Requires JDK 17, Maven 3.9+, MySQL 8 and Node 20+.

1. Create the database and user:

   ```sql
   CREATE DATABASE insurance CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'insurance'@'localhost' IDENTIFIED BY 'insurance';
   GRANT ALL PRIVILEGES ON insurance.* TO 'insurance'@'localhost';
   FLUSH PRIVILEGES;
   ```

2. Start the backend (port 8080):

   ```bash
   cd backend
   export DB_URL='jdbc:mysql://localhost:3306/insurance?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
   export DB_USERNAME=insurance
   export DB_PASSWORD=insurance
   export JWT_SECRET='replace-with-a-random-secret-of-at-least-32-characters'
   mvn spring-boot:run
   # or: mvn -DskipTests package && java -jar target/insurance-management-backend-1.0.0.jar
   ```

3. Start the frontend (port 5173, proxies `/api` to `localhost:8080`):

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

4. Open <http://localhost:5173>.

## Demo accounts

Seeded by `V2__seed_data.sql` (BCrypt hashed, local use only). The login page has one-click buttons to fill these accounts.

| Role | Email | Password |
|------|-------|----------|
| Admin | `admin@insurance.local` | `Admin@123` |
| Agent | `agent@insurance.local` | `Agent@123` |
| Customer | `customer@insurance.local` | `Customer@123` |
| Customer | `priya@insurance.local` | `Customer@123` |

`V3__demo_data.sql` adds 8 policies, 6 nominees, 5 claims and 9 payments (with dates relative to `CURDATE()`) so the dashboard and reports are populated right away.

## Configuration

All settings are environment variables with local defaults in `backend/src/main/resources/application.yml`. See [`.env.example`](.env.example).

| Variable | Default | Purpose |
|----------|---------|---------|
| `DB_URL` | `jdbc:mysql://localhost:3306/insurance?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `insurance` / `insurance` | Database credentials |
| `JWT_SECRET` | local dev secret | HS256 signing key, minimum 32 bytes — **change in production** |
| `JWT_EXPIRATION_MS` | `3600000` | Access token lifetime |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Comma-separated allowed origins |
| `PREMIUM_TAX_PERCENT` | `18` | Tax percentage on gross premium |
| `RENEWAL_WINDOW_DAYS` | `30` | Upcoming renewal window on the dashboard |
| `FLYWAY_LOCATIONS` | `classpath:db/migration,classpath:db/demo` | Remove `db/demo` to skip demo transactions |
| `VITE_API_BASE_URL` | `/api` | API base path used by the frontend |
| `VITE_PROXY_TARGET` | `http://localhost:8080` | Backend target for the Vite dev proxy |

Do not commit a real `.env`; it is ignored by git.

## Testing

All results below are from actual runs of the commands shown, on the committed code.

### Backend: `cd backend && mvn -B test`

Result: **108 tests, 0 failures, 0 errors, 0 skipped**. The tests need a MySQL 8 database `insurance_test`; `application-test.yml` defaults to `jdbc:mysql://localhost:3306/insurance_test` with user/password `insurance`/`insurance`. `TestDatabaseConfig` runs Flyway `clean` + `migrate` on `classpath:db/migration` (no demo data). Unit tests mock the repositories with Mockito; integration tests call the REST API through MockMvc against the real database.

| Test class | Tests |
|------------|------:|
| `PremiumCalculatorTest` | 11 |
| `AuthServiceTest` | 7 |
| `PolicyServiceTest` | 14 |
| `NomineeServiceTest` | 8 |
| `ClaimServiceTest` | 19 |
| `PaymentServiceTest` | 12 |
| `DashboardServiceTest` | 6 |
| `AuthIntegrationTest` | 8 |
| `PolicyIntegrationTest` | 11 |
| `ClaimIntegrationTest` | 5 |
| `PaymentIntegrationTest` | 4 |
| `DashboardIntegrationTest` | 3 |
| **Total** | **108** |

### Frontend: `cd frontend && npm run build`

Runs `tsc --noEmit` and `vite build`. Result: build succeeds (3.4 s; Vite warns that the main chunk is over 500 kB because Recharts is bundled with the app).

### Browser tests: `cd e2e && npm test`

Playwright drives Chromium against the real backend (port 8080) and the Vite dev server (port 5173) with the default demo data loaded.

Result: **2 passed** (15.8 s), Playwright 1.66.1, Chromium headless shell, 2026-12-23.

1. `customer registers, buys a policy, adds nominees, pays premium and submits a claim` — a new customer registers, gets a premium quote and checks the breakdown (₹11,534.50), buys the Health Family Care policy, adds two nominees (60% + 40%), verifies that a share over 100% is rejected, pays the premium, submits a claim, filters policies and claims; then the agent signs in, starts review, approves the claim, records the settlement and sees the claim move to Settled; the admin signs in and checks the dashboard, reports and audit log. It also writes every screenshot in `docs/screenshots/`.
2. `rejects a wrong password on the login page` — the login error message is shown for a wrong password.

To run the browser tests yourself, start MySQL with the `insurance` database, start the backend and the frontend (see Quick start, Option B), then:

```bash
cd e2e
npm install
npx playwright install chromium
npm test
```

Set `E2E_BASE_URL` to point the tests at another frontend URL (for example `http://localhost:3000` with Docker Compose). Tracing is turned off in `e2e/playwright.config.ts`; screenshots are taken explicitly.

### CI

`.github/workflows/ci.yml` runs both jobs on push and pull requests to `main`: backend `mvn -B verify` against a MySQL 8 service container (`insurance_test`), and the frontend type check and build with Node 20.

## API documentation

- Full endpoint reference: [`docs/API.md`](docs/API.md)
- Interactive Swagger UI when the backend runs: <http://localhost:8080/swagger-ui.html> (`/v3/api-docs` for the OpenAPI JSON)

Authentication uses `Authorization: Bearer <accessToken>` from `POST /api/auth/login` or `POST /api/auth/register`. Passwords are stored as BCrypt hashes. Access is denied with `401` for a missing/invalid token and `403` for an authenticated user without the required role. Errors use a consistent JSON body with `timestamp`, `status`, `error`, `message`, `path` and optional `fieldErrors`.

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — components, request flow, security, business rules, testing approach
- [docs/API.md](docs/API.md) — endpoints, request and response shapes, role rules
- [docs/DATABASE.md](docs/DATABASE.md) — tables, relationships, constraints, migrations

## Design notes and limitations

- **No payment gateway.** Payments are internal ledger entries with a receipt reference; nothing is charged or refunded online. Refunds and payouts to nominees are not modelled.
- **Staff policy issuance is API-only.** The UI lets customers buy policies for themselves. An agent or admin issues a policy for a customer with `POST /api/policies` and a `customerId`; there is no staff form for this in the UI.
- **Nominee share rule.** Adding or editing a nominee is rejected if the total would exceed 100%; a claim submission on a policy with nominees requires the shares to total exactly 100%. Removing a nominee is not blocked by the share total, but nominees cannot be changed on `CANCELLED` or `EXPIRED` policies.
- **Policy expiry is not scheduled.** Policies do not automatically become `EXPIRED` when the end date passes; agents and admins set status manually. Claim eligibility checks the cover period on submission.
- **Single short-lived access token.** There is no refresh token; the frontend stores the JWT in `localStorage` and signs the user out when the API returns `401`.
- **Audit log scope.** The log covers key write actions with actor, action, entity and a short summary. It is append-only from the application, with no UI to search or export it.
- **Demo data by default.** `FLYWAY_LOCATIONS` includes `classpath:db/demo` so the app is populated on first start. Remove it for a clean database. Demo users and password hashes in `V2__seed_data.sql` are for local demonstration only.
