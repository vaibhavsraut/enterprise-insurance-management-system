# API Reference

Base URL (local): `http://localhost:8080`. All endpoints are under `/api` and exchange JSON.

Interactive documentation is available at `/swagger-ui.html` when the backend runs; the OpenAPI document is at `/v3/api-docs`.

## Authentication and errors

- Public endpoints: `POST /api/auth/register`, `POST /api/auth/login`, `/swagger-ui/**`, `/v3/api-docs/**`, `OPTIONS /**`.
- Every other endpoint requires `Authorization: Bearer <accessToken>`.
- `401` — missing, invalid or expired token, or wrong email/password on login.
- `403` — authenticated but not allowed (wrong role, or customer accessing another customer's data).
- `404` — resource does not exist.
- `409` — conflict with existing data (for example a duplicate plan code).
- `400` — validation or business-rule violation.

Error body:

```json
{
  "timestamp": "2026-12-23T06:21:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed for one or more fields",
  "path": "/api/auth/register",
  "fieldErrors": { "password": "Password must be 8 to 72 characters long" }
}
```

`fieldErrors` is present only for bean-validation failures. `message` is `null` when not applicable.

## Enumerations

| Enum | Values |
|------|--------|
| `Role` | `ADMIN`, `AGENT`, `CUSTOMER` |
| `PolicyCategory` | `LIFE`, `HEALTH`, `MOTOR` |
| `PolicyStatus` | `ACTIVE`, `LAPSED`, `CANCELLED`, `EXPIRED` |
| `RiskLevel` | `LOW`, `MEDIUM`, `HIGH` |
| `ClaimType` | `DEATH`, `HOSPITALIZATION`, `CRITICAL_ILLNESS`, `ACCIDENT`, `MOTOR_DAMAGE`, `MATURITY`, `OTHER` |
| `ClaimStatus` | `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `SETTLED` |
| `PaymentType` | `PREMIUM`, `CLAIM_SETTLEMENT` |
| `PaymentMethod` | `UPI`, `NET_BANKING`, `CARD`, `CASH`, `CHEQUE` |
| `PaymentStatus` | `SUCCESS` |

## Pagination, sorting and filters

List endpoints marked *paged* return:

```json
{
  "content": [ ... ],
  "page": 0,
  "size": 10,
  "totalElements": 9,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

- `page` starts at 0. `size` must be between 1 and 100 (default 10, audit logs default 20).
- `sort=field,direction` with `direction` `asc` or `desc` (default shown per endpoint). Unknown sort fields return `400`. Nested fields are not accepted.

| Endpoint | Sortable fields | Default |
|----------|-----------------|---------|
| `GET /api/policies` | `policyNumber`, `annualPremium`, `coverageAmount`, `startDate`, `endDate`, `nextDueDate`, `status`, `createdAt`, `customerName`, `planName`, `category` | `createdAt,desc` |
| `GET /api/claims` | `claimNumber`, `claimedAmount`, `approvedAmount`, `status`, `incidentDate`, `submittedAt` | `submittedAt,desc` |
| `GET /api/payments` | `paymentDate`, `amount`, `createdAt`, `paymentReference` | `paymentDate,desc` |

## Auth

### `POST /api/auth/register` — public

Creates a `CUSTOMER` account and returns a token (201).

```json
{
  "fullName": "Kavya Deshmukh",
  "email": "kavya@example.com",
  "password": "Secret@123",
  "phone": "+91-9876543210",
  "dateOfBirth": "1996-04-12"
}
```

| Field | Rules |
|-------|-------|
| `fullName` | required, max 100 |
| `email` | required, valid email, max 150, unique |
| `password` | required, 8–72 characters, at least one letter and one digit |
| `phone` | optional, 7–20 characters of digits, `+`, `-` or spaces |
| `dateOfBirth` | optional, must be in the past (needed to buy a policy) |

Response `AuthResponse` (also returned by login):

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresInMs": 3600000,
  "user": {
    "id": 5,
    "fullName": "Kavya Deshmukh",
    "email": "kavya@example.com",
    "role": "CUSTOMER",
    "phone": "+91-9876543210",
    "dateOfBirth": "1996-04-12",
    "active": true,
    "createdAt": "2026-12-23T06:21:00"
  }
}
```

Duplicate email returns `409`.

### `POST /api/auth/login` — public

```json
{ "email": "customer@insurance.local", "password": "Customer@123" }
```

Returns `200` with `AuthResponse`; wrong credentials or a deactivated account return `401` with `Invalid email or password`.

### `GET /api/auth/me` — any authenticated user

Returns `UserResponse` for the token owner.

## Plans

| Method and path | Role | Description |
|-----------------|------|-------------|
| `GET /api/plans?includeInactive=false` | any authenticated | Active plans, ordered by category then name. `includeInactive=true` returns inactive plans as well, but only for `ADMIN`; other roles still get active plans only |
| `GET /api/plans/{id}` | any authenticated | One plan |
| `POST /api/plans` | `ADMIN` | Create a plan (201) |
| `PUT /api/plans/{id}` | `ADMIN` | Update a plan (200) |

`PlanRequest` (create and update):

```json
{
  "planCode": "HEALTH-SENIOR",
  "name": "Health Senior Care",
  "category": "HEALTH",
  "description": "Hospital cover for senior citizens",
  "basePremium": 14000.00,
  "minCoverage": 300000.00,
  "maxCoverage": 1500000.00,
  "minAge": 60,
  "maxAge": 75,
  "minTermYears": 1,
  "maxTermYears": 3
}
```

Rules: `planCode` matches `^[A-Z0-9-]+$`, max 30, unique, stored upper-case; all amounts > 0; age limits 18–100; term limits 1–40; `maxCoverage > minCoverage`, `maxAge > minAge`, `maxTermYears >= minTermYears`. A created plan is active; there is no field to deactivate a plan through the API.

`PlanResponse`: `id`, `planCode`, `name`, `category`, `description`, `basePremium`, `minCoverage`, `maxCoverage`, `minAge`, `maxAge`, `minTermYears`, `maxTermYears`, `active`, `createdAt`.

## Premium

### `POST /api/premium/quote` — any authenticated user

No policy is created; the quote is only calculated.

```json
{ "planId": 3, "age": 32, "coverageAmount": 500000, "termYears": 1, "riskLevel": "LOW" }
```

- `age` 18–100, `coverageAmount` ≥ 1000, `termYears` 1–40, plus the selected plan's own limits. Violations return `400` with a message such as `Coverage amount must be between 200000 and 2000000 for plan HEALTH-FAMILY-CARE`.

`PremiumBreakdown`:

```json
{
  "planId": 3,
  "planCode": "HEALTH-FAMILY-CARE",
  "planName": "Health Family Care",
  "category": "HEALTH",
  "age": 32,
  "ageBand": "31-40",
  "coverageAmount": 500000.00,
  "termYears": 1,
  "riskLevel": "LOW",
  "basePremium": 8500.00,
  "ageFactor": 1.150,
  "coverageFactor": 1.0000,
  "termFactor": 1.000,
  "riskFactor": 1.00,
  "grossPremium": 9775.00,
  "taxPercent": 18.00,
  "taxAmount": 1759.50,
  "totalPremium": 11534.50,
  "currency": "INR"
}
```

Rule reference: [ARCHITECTURE.md](ARCHITECTURE.md#premium-calculation-premiumcalculator).

## Policies

### `POST /api/policies` — any authenticated user (201)

| Field | Rules |
|-------|-------|
| `planId` | required, active plan |
| `coverageAmount` | required, ≥ 1000, within the plan limits |
| `termYears` | required, 1–40, within the plan limits |
| `riskLevel` | required |
| `startDate` | optional, defaults to today, must not be in the past |
| `customerId` | required for `AGENT`/`ADMIN` (the customer to issue for); optional for `CUSTOMER` and must be their own id |

The premium is calculated on the server and stored on the policy. The customer must have `dateOfBirth` on record.

Response: `PolicyDetail` (see below). The policy starts as `ACTIVE` with `endDate = startDate + termYears − 1 day` and `nextDueDate = min(startDate + 1 year, endDate)`.

### `GET /api/policies` — any authenticated user, *paged*

Filters (all optional): `status`, `category`, `search` (matches policy number, customer name/email or plan name, case-insensitive), `customerId` (staff only; ignored for customers). Customers always see only their own policies.

Items are `PolicySummary`: `id`, `policyNumber`, `customerId`, `customerName`, `planId`, `planName`, `category`, `status`, `coverageAmount`, `termYears`, `riskLevel`, `annualPremium`, `startDate`, `endDate`, `nextDueDate`, `createdAt`.

### `GET /api/policies/{id}` — owner or staff

Returns `PolicyDetail`:

```json
{
  "id": 9,
  "policyNumber": "POL-2026-JDRR53",
  "customerId": 5,
  "customerName": "Rohan Customer",
  "customerEmail": "customer@insurance.local",
  "planId": 3,
  "planName": "Health Family Care",
  "category": "HEALTH",
  "status": "ACTIVE",
  "ageAtIssue": 32,
  "coverageAmount": 500000.00,
  "termYears": 1,
  "riskLevel": "LOW",
  "annualPremium": 11534.50,
  "startDate": "2026-12-23",
  "endDate": "2027-12-22",
  "nextDueDate": "2027-12-22",
  "createdAt": "2026-12-23T06:21:50",
  "premiumBreakdown": { "...": "same shape as the quote response, with the factors stored at issuance" },
  "nominees": [
    { "id": 7, "policyId": 9, "name": "Meera Raut", "relationship": "Mother", "dateOfBirth": "1962-02-01", "sharePercent": 60.00 }
  ],
  "nomineeTotalShare": 100.00,
  "nomineesComplete": true
}
```

### `PATCH /api/policies/{id}/status` — `AGENT`, `ADMIN`

```json
{ "status": "LAPSED" }
```

Allowed transitions: `ACTIVE → LAPSED | CANCELLED | EXPIRED`; `LAPSED → ACTIVE | CANCELLED | EXPIRED`. `CANCELLED` and `EXPIRED` are final; any other change returns `400`. Returns the updated `PolicyDetail`.

## Nominees

Base path `/api/policies/{policyId}/nominees`. The caller must own the policy or be staff.

| Method and path | Description |
|-----------------|-------------|
| `GET` | List nominees (`NomineeResponse[]`), ordered by id |
| `POST` | Add a nominee (201) |
| `PUT /{nomineeId}` | Replace a nominee (200) |
| `DELETE /{nomineeId}` | Remove a nominee (204, empty body) |

Body for `POST` and `PUT`:

```json
{ "name": "Meera Raut", "relationship": "Mother", "dateOfBirth": "1962-02-01", "sharePercent": 60 }
```

Rules: `name` required ≤ 100; `relationship` required ≤ 50; `dateOfBirth` optional and in the past; `sharePercent` > 0 and ≤ 100; at most 5 nominees per policy; the total of all shares may not exceed 100% (adding or updating beyond 100% returns `400` with the remaining share). Nominees cannot be changed on `CANCELLED` or `EXPIRED` policies.

`NomineeResponse`: `id`, `policyId`, `name`, `relationship`, `dateOfBirth`, `sharePercent`.

## Claims

### `POST /api/claims` — `CUSTOMER` (201)

```json
{
  "policyId": 9,
  "claimType": "HOSPITALIZATION",
  "incidentDate": "2026-12-22",
  "description": "Two-day hospital stay for observation",
  "claimedAmount": 20000.00
}
```

Rules: own policy; policy `ACTIVE`; today within the cover period; `incidentDate` not in the future and not before `startDate`; `claimedAmount` ≥ 1 and ≤ coverage amount; if the policy has nominees, their shares must total exactly 100%. `description` required, ≤ 1000 characters. The claim starts as `SUBMITTED` with a generated `claimNumber`.

### `GET /api/claims` — any authenticated user, *paged*

Filters: `status`, `policyId`. Customers see only their own claims; staff see all.

`ClaimResponse`: `id`, `claimNumber`, `policyId`, `policyNumber`, `planName`, `category`, `customerId`, `customerName`, `claimType`, `incidentDate`, `description`, `claimedAmount`, `approvedAmount` (null until approved), `status`, `reviewerId`, `reviewerName`, `reviewRemarks`, `submittedAt`, `reviewedAt`, `settledAt`.

### `GET /api/claims/{id}` — owner or staff

Returns `ClaimResponse`.

### `PATCH /api/claims/{id}/status` — `AGENT`, `ADMIN`

```json
{ "status": "APPROVED", "approvedAmount": 18000.00, "remarks": "Approved after bills" }
```

| Target | From | Extra rules |
|--------|------|-------------|
| `UNDER_REVIEW` | `SUBMITTED` | — |
| `APPROVED` | `UNDER_REVIEW` | `approvedAmount` required, > 0, ≤ claimed amount and ≤ coverage amount |
| `REJECTED` | `UNDER_REVIEW` | `remarks` required |
| `SETTLED` | — | rejected with `400`: settle through `POST /api/payments` |

Returns the updated `ClaimResponse`. The reviewer is the authenticated user.

### `GET /api/policies/{policyId}/claims` — owner or staff

Returns all claims on the policy as `ClaimResponse[]`, newest first.

## Payments

### `POST /api/payments` — any authenticated user (role rules per type) (201)

```json
{
  "paymentType": "PREMIUM",
  "policyId": 9,
  "amount": 11534.50,
  "method": "UPI",
  "notes": "First year premium",
  "paymentDate": "2026-12-23"
}
```

| Field | Rules |
|-------|-------|
| `paymentType` | required: `PREMIUM` or `CLAIM_SETTLEMENT` |
| `policyId` | required; own policy for customers |
| `claimId` | required for `CLAIM_SETTLEMENT`, must be `null` for `PREMIUM` |
| `amount` | required, ≥ 1; must equal the annual premium (`PREMIUM`) or the approved claim amount (`CLAIM_SETTLEMENT`) |
| `method` | required |
| `notes` | optional, ≤ 255 |
| `paymentDate` | optional, defaults to today, not in the future |

- `PREMIUM`: customers (own policy) and staff. Policy must be `ACTIVE` or `LAPSED`. A `LAPSED` policy becomes `ACTIVE`; `nextDueDate` becomes `min(paymentDate + 1 year, endDate)`.
- `CLAIM_SETTLEMENT`: staff only (`403` for customers). The claim must belong to the policy and be `APPROVED`; the claim becomes `SETTLED`.

The payment gets a generated `receiptReference` and status `SUCCESS`.

`PaymentResponse`: `id`, `receiptReference`, `paymentType`, `policyId`, `policyNumber`, `claimId`, `claimNumber`, `amount`, `method`, `status`, `paymentDate`, `notes`, `recordedById`, `recordedByName`, `createdAt`.

### `GET /api/payments` — any authenticated user, *paged*

Filters: `type` (`PREMIUM`/`CLAIM_SETTLEMENT`), `policyId`. Customers see only payments on their own policies; staff see all.

### `GET /api/payments/{id}` — owner or staff

Returns `PaymentResponse`.

## Dashboard (ADMIN)

### `GET /api/dashboard/summary`

```json
{
  "asOfDate": "2026-12-23",
  "renewalWindowDays": 30,
  "totalPolicies": 9,
  "activePolicies": 6,
  "lapsedPolicies": 1,
  "cancelledPolicies": 1,
  "expiredPolicies": 1,
  "totalCustomers": 3,
  "premiumCollected": 433953.68,
  "claimsSettled": 48000.00,
  "totalClaims": 6,
  "pendingClaims": 2,
  "claimsByStatus": { "SUBMITTED": 1, "UNDER_REVIEW": 1, "APPROVED": 0, "REJECTED": 1, "SETTLED": 3 },
  "policyMix": [
    { "category": "LIFE", "policyCount": 3, "annualisedPremium": 322097.52 },
    { "category": "HEALTH", "policyCount": 4, "annualisedPremium": 88135.80 },
    { "category": "MOTOR", "policyCount": 2, "annualisedPremium": 26488.64 }
  ],
  "upcomingRenewals": [
    {
      "policyId": 1, "policyNumber": "POL-2026-1001", "customerName": "Priya Sharma",
      "planName": "Life Shield Term Plan", "category": "LIFE", "status": "ACTIVE",
      "nextDueDate": "2027-01-17", "annualPremium": 59925.12
    }
  ]
}
```

`premiumCollected` is the sum of all `PREMIUM` payments; `claimsSettled` is the sum of all `CLAIM_SETTLEMENT` payments; `pendingClaims` = `SUBMITTED` + `UNDER_REVIEW`. Figures above are from the seeded demo data plus one test purchase/claim. `upcomingRenewals` lists `ACTIVE` policies due within `renewalWindowDays`.

## Reports (ADMIN)

### `GET /api/reports/monthly?months=12`

`months` is 1–24 (default 12). Returns every month in the range, including zero months.

```json
{
  "months": 12,
  "fromMonth": "2026-01",
  "toMonth": "2026-12",
  "points": [
    { "month": "2026-01", "premiumCollected": 59925.12, "claimsSettled": 0.00 }
  ],
  "totalPremiumCollected": 387238.95,
  "totalClaimsSettled": 48000.00
}
```

### `GET /api/reports/claims`

```json
{
  "totalClaims": 6,
  "claimsByStatus": { "SUBMITTED": 1, "UNDER_REVIEW": 1, "APPROVED": 0, "REJECTED": 1, "SETTLED": 3 },
  "totalClaimedAmount": 143000.00,
  "totalApprovedAmount": 48000.00,
  "totalSettledAmount": 48000.00,
  "claimsRatioPercent": 33.57,
  "decidedClaims": 4,
  "approvedOrSettledClaims": 3,
  "rejectedClaims": 1,
  "approvalRatePercent": 75.00
}
```

- `totalApprovedAmount` = approved amount of claims in `APPROVED` or `SETTLED`.
- `totalSettledAmount` = approved amount of claims in `SETTLED`.
- `claimsRatioPercent` = settled ÷ claimed × 100 (2 decimals).
- `approvalRatePercent` = (approved + settled) ÷ (approved + settled + rejected) × 100 (2 decimals, 0 when no claim is decided).

### `GET /api/reports/policy-mix`

```json
{
  "totalPolicies": 9,
  "annualisedPremium": 436721.96,
  "mix": [
    { "category": "LIFE", "policyCount": 3, "annualisedPremium": 322097.52 },
    { "category": "HEALTH", "policyCount": 4, "annualisedPremium": 88135.80 },
    { "category": "MOTOR", "policyCount": 2, "annualisedPremium": 26488.64 }
  ]
}
```

## Audit logs (ADMIN)

### `GET /api/audit-logs?page=0&size=20`

Newest first (`created_at` desc, then `id` desc). Fixed sort; no filters.

```json
{
  "content": [
    {
      "id": 42,
      "actorId": 2,
      "actorName": "Neha Agent",
      "actorEmail": "agent@insurance.local",
      "action": "CLAIM_SETTLED",
      "entityType": "CLAIM",
      "entityId": 6,
      "details": "Claim CLM-2026-YFKSL3 settled for amount 18000.00",
      "createdAt": "2026-12-23T06:21:55"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 15,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

Actions: `USER_REGISTERED`, `POLICY_ISSUED`, `POLICY_STATUS_CHANGED`, `NOMINEE_ADDED`, `NOMINEE_UPDATED`, `NOMINEE_REMOVED`, `CLAIM_SUBMITTED`, `CLAIM_UNDER_REVIEW`, `CLAIM_APPROVED`, `CLAIM_REJECTED`, `CLAIM_SETTLED`, `PREMIUM_PAYMENT_RECORDED`, `CLAIM_SETTLEMENT_RECORDED`, `PLAN_CREATED`, `PLAN_UPDATED`.

## Permission summary

| Endpoint | Public | CUSTOMER | AGENT | ADMIN |
|----------|:------:|:--------:|:-----:|:-----:|
| `POST /api/auth/register`, `POST /api/auth/login` | yes | — | — | — |
| `GET /api/auth/me` | — | own | own | own |
| `GET /api/plans`, `GET /api/plans/{id}` | — | yes | yes | yes |
| `POST /api/plans`, `PUT /api/plans/{id}` | — | — | — | yes |
| `POST /api/premium/quote` | — | yes | yes | yes |
| `POST /api/policies` | — | own only | for a customer (`customerId`) | for a customer (`customerId`) |
| `GET /api/policies` | — | own only | all | all |
| `GET /api/policies/{id}` | — | own | all | all |
| `PATCH /api/policies/{id}/status` | — | — | yes | yes |
| Nominees: `GET`, `POST`, `PUT`, `DELETE` | — | own policy | all | all |
| `POST /api/claims` | — | own policy | — | — |
| `GET /api/claims`, `GET /api/claims/{id}` | — | own only | all | all |
| `PATCH /api/claims/{id}/status` | — | — | yes | yes |
| `GET /api/policies/{policyId}/claims` | — | own policy | all | all |
| `POST /api/payments` (`PREMIUM`) | — | own policy | any | any |
| `POST /api/payments` (`CLAIM_SETTLEMENT`) | — | — | yes | yes |
| `GET /api/payments`, `GET /api/payments/{id}` | — | own only | all | all |
| `/api/dashboard/**`, `/api/reports/**`, `/api/audit-logs` | — | — | — | yes |

## Quick curl walkthrough

```bash
BASE=http://localhost:8080

# Login as the seeded customer
TOKEN=$(curl -s -X POST $BASE/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"customer@insurance.local","password":"Customer@123"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')

# Quote a premium
curl -s -X POST $BASE/api/premium/quote -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"planId":3,"age":32,"coverageAmount":500000,"termYears":1,"riskLevel":"LOW"}'

# List my policies
curl -s "$BASE/api/policies?page=0&size=10&sort=createdAt,desc" -H "Authorization: Bearer $TOKEN"

# Login as the seeded agent and list claims to review
AGENT=$(curl -s -X POST $BASE/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"agent@insurance.local","password":"Agent@123"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
curl -s "$BASE/api/claims?status=SUBMITTED" -H "Authorization: Bearer $AGENT"
```
