# RentEase — Building Rental Management System

A multi-tenant SaaS for building owners and property managers. Each building owner registers an **organization**, pays the
subscription to the **system owner** by uploading a receipt and transaction ID, and starts operating once the system owner
approves the payment. Inside their organization, owners manage buildings, units, renters, leases, invoices, payments,
maintenance, expenses and reports. Renters get their own self-service portal.

- **Backend:** Spring Boot 3.5 (Java 21), Spring Security with JWT, Spring Data JPA / Hibernate 6, Flyway, PostgreSQL 16
- **Frontend:** Next.js 16 (App Router, React 19, TypeScript), Tailwind CSS 4, light / dark / system theme

| Light | Dark |
|---|---|
| ![Dashboard, light](docs/screenshots/11-dashboard-light.png) | ![Dashboard, dark](docs/screenshots/09-dashboard-dark.png) |

---

## Contents

1. [Features](#features)
2. [Subscription flow](#subscription-flow)
3. [Roles](#roles)
4. [Architecture and multi-tenancy](#architecture-and-multi-tenancy)
5. [Running it](#running-it)
6. [Configuration](#configuration)
7. [Testing](#testing)
8. [API overview](#api-overview)
9. [Project layout](#project-layout)

---

## Features

**System owner (platform console)**
- Overview of organizations, pending payments and subscription revenue
- Review each uploaded receipt next to its transaction ID, then **approve** or **reject with a reason**
- Organizations: details, payment history, suspend / re-activate, extend a subscription by hand
- Subscription plans: price, currency and limits (buildings, units, users); add, edit, retire
- System settings: name, support contacts, payment instructions shown to owners, payment methods, allowed
  subscription lengths, free-trial days
- Run the daily jobs on demand (expire subscriptions, issue due invoices, mark overdue, expire ended leases)

**Building owner and staff (organization console)**
- Dashboard: occupancy, collections, outstanding balance, expenses and a 6-month trend chart
- Buildings with a floor-by-floor unit grid, coloured by status
- Units with type, area, rent, deposit and status (vacant / occupied / reserved / maintenance)
- Renters (individuals or companies) with ID details and optional renter-portal login
- Leases: draft → activate → renew or terminate; billing every 1, 2, 3, 4, 6 or 12 months
- Invoices issued automatically from leases (with proration), plus one-off invoices with any lines; tax and late
  fees from settings; printable invoices with the organization's logo and footer; void
- Payments with numbered receipts; reversing a payment
- Maintenance requests: priority, assignment to staff, cost and resolution
- Expenses per building with receipt upload
- Reports: income statement per building, arrears ageing, rent roll (all printable)
- Staff accounts with roles
- **Everything configurable** per organization: currency, tax rate, invoice and receipt number prefixes, due days,
  grace days, late fee (none / fixed / percent), automatic invoicing, lease-expiry warning, brand colour, logo,
  invoice footer, and every drop-down list (unit types, payment methods, expense categories, maintenance
  categories, ID types)

**Renter portal**
- Amount due, active leases, invoices (printable) and payment receipts
- Report a maintenance problem and follow its status

**Everyone:** light, dark or system theme (remembered per browser), responsive layout, printable documents.

## Subscription flow

```
Owner registers ──► PENDING_PAYMENT ──(uploads receipt + transaction ID)──► PENDING_APPROVAL
                                                                              │
                         ┌──────── system owner rejects with a reason ◄───────┤
                         ▼                                                    │
             owner sees the reason, pays again                 system owner approves
                                                                              ▼
                       EXPIRED ◄── end date passes (daily job) ───────────── ACTIVE ──► SUSPENDED (by system owner)
```

- Until the organization is **ACTIVE**, every business API call answers **402 SUBSCRIPTION_INACTIVE**, and the web
  app keeps the owner on the subscription page (staff see a "not active" page).
- Approval adds the paid months to any time still left, so renewing early never loses days.
- The amount is the plan's monthly price × the months chosen; the allowed lengths, payment methods and instructions
  come from the system settings.
- Optional free trial: set `subscription.trial_days` in System settings.

![The system owner reviewing a receipt](docs/screenshots/03-admin-review-receipt.png)

## Roles

| Role | Can do |
|---|---|
| **Super admin** (system owner) | Platform console only: payments, organizations, plans, system settings |
| **Owner** | Everything in their organization, including staff, settings and the subscription |
| **Manager** | Properties, renters, leases, invoices, payments, maintenance, expenses, reports; edit drop-down lists |
| **Accountant** | Invoices, payments (incl. reversals), expenses, reports |
| **Maintenance** | Buildings and units (read), maintenance requests assigned to them |
| **Renter** | Their own portal only |

Roles are enforced by the API (`@PreAuthorize`) and mirrored in the web app's navigation and route guards.

## Architecture and multi-tenancy

```
Browser ──► Next.js (UI + /api/backend proxy, JWT in an httpOnly cookie) ──► Spring Boot REST API ──► PostgreSQL
                                                                                   └─► file storage (receipts, logos)
```

- **One database, shared schema.** Every tenant table has an `org_id` column mapped with Hibernate's `@TenantId`.
  The tenant comes from the signed-in user's JWT, so every query, insert and update is automatically limited to that
  organization: one organization can never read or change another's rows, and IDs from another organization
  answer 404. The API test suite checks this across organizations.
- Platform tables (organizations, plans, subscription payments, platform settings) are only reachable by the
  system owner's endpoints.
- The browser never sees the JWT: Next.js keeps it in an httpOnly cookie and forwards calls to the API.
- Uploaded files are checked by type (images and PDF) and size, and can only be downloaded by the same organization
  or the system owner.
- A daily job (cron configurable) expires subscriptions and leases, issues due invoices and applies late fees.

> **Note:** isolation is enforced in the application layer (Hibernate tenant filter). PostgreSQL Row-Level Security,
> described in the proposal as a second layer, is not enabled yet.

## Running it

### With Docker (simplest)

```bash
docker compose up --build
```

Open <http://localhost:3000>. Sign in as the system owner with `admin@rentease.local` / `Admin@12345`
(change these with `ADMIN_EMAIL` / `ADMIN_PASSWORD`), or click **Get started** to register a building owner.

### Without Docker

Requirements: Java 21, Maven 3.9+, Node.js 22+, PostgreSQL 16.

```bash
# 1. Database
createuser -P rentease            # password: rentease
createdb -O rentease rentease

# 2. API on http://localhost:8080 (tables are created by Flyway on start)
cd backend
mvn spring-boot:run

# 3. Web app on http://localhost:3000
cd ../frontend
cp .env.example .env.local
npm install
npm run dev
```

API documentation (Swagger UI): <http://localhost:8080/swagger-ui.html>.

## Configuration

**Backend** (environment variables):

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/rentease` | Database |
| `DB_USERNAME` / `DB_PASSWORD` | `rentease` / `rentease` | Database login |
| `JWT_SECRET` | dev value | **Set a long random value in production** |
| `JWT_EXPIRATION_MINUTES` | `720` | Session length |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@rentease.local` / `Admin@12345` | System owner account created on first start |
| `STORAGE_DIR` | `./data/uploads` | Where receipts and logos are stored |
| `CORS_ORIGINS` | `http://localhost:3000` | Allowed browser origins |
| `DAILY_JOB_CRON` | `0 0 1 * * *` (01:00 daily) | When the daily job runs (`-` to disable) |

**Frontend:** `BACKEND_URL` (default `http://localhost:8080`); `INSECURE_COOKIES=true` only when serving over plain
http on a host other than localhost.

Everything else — plans, prices, payment instructions, currency, tax, numbering, late fees, branding and drop-down
lists — is configured in the app itself.

## Testing

**API tests** (JUnit + MockMvc against a real PostgreSQL database `rentease_test`):

```bash
createdb -O rentease rentease_test
cd backend && mvn test
```

42 tests cover registration, the subscription gate (402), receipt upload, approve / reject / stacking, plan limits,
roles, cross-organization isolation, leases, proration, invoices, payments and reversals, late fees, maintenance,
expenses, reports and the renter portal.

**End-to-end browser test** (35 steps in Chromium, with screenshots in light and dark mode):

```bash
# with the API on :8080 and the web app on :3000 (npm run build && npm start)
cd frontend && npm run test:e2e
```

It needs the `playwright` package and Chromium (`npm i -D playwright && npx playwright install chromium`). It walks
through: registration → blocked until paid → receipt upload → system owner rejects → owner pays again → system owner
approves → building, units, renter, portal access, lease, activation, invoice, payment, manual invoice, expense,
maintenance, reports, settings, custom drop-down values, staff → dark/light mode → accountant permissions → renter
portal and maintenance request.

**CI:** `.github/workflows/ci.yml` runs the API tests and the frontend type-check and build on every push.

## API overview

All endpoints are under `/api/v1`. Full details are in Swagger UI.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/register`, `POST /auth/login`, `GET /me`, `POST /me/password` |
| Public | `GET /public/plans`, `GET /public/settings` |
| Subscription (owner) | `GET /subscription`, `POST /subscription/payments` (multipart: receipt, transactionId, …) |
| Platform (system owner) | `/platform/dashboard`, `/platform/organizations[/{id}][/status|/extend]`, `/platform/subscription-payments[/{id}/approve|reject]`, `/platform/plans`, `/platform/settings`, `/platform/jobs/run-daily` |
| Properties | `/buildings`, `/buildings/all`, `/units` |
| Renters | `/renters`, `/renters/all`, `/renters/{id}/portal-account` |
| Leases | `/leases`, `/leases/{id}/activate|terminate|renew` |
| Billing | `/invoices`, `/invoices/generate`, `/invoices/{id}/void`, `/payments` |
| Operations | `/maintenance-requests`, `/expenses`, `/files` |
| Insight | `/dashboard`, `/reports/income`, `/reports/arrears`, `/reports/rent-roll` |
| Configuration | `/settings`, `/lookups`, `/users` |
| Renter portal | `/portal/summary`, `/portal/leases`, `/portal/invoices[/{id}]`, `/portal/payments`, `/portal/maintenance-requests` |

Errors use RFC 7807 problem details with a machine-readable `code` (e.g. `SUBSCRIPTION_INACTIVE`, `PLAN_LIMIT_REACHED`)
and per-field `errors` for validation failures.

## Project layout

```
backend/
  src/main/java/com/rentease/
    tenancy/        tenant context and Hibernate tenant resolver
    security/       JWT, subscription gate, security config
    organization/   organizations, provisioning, plan limits
    platform/       plans, subscription payments, system-owner console
    user/           users, roles, auth
    property/ renter/ lease/ billing/ maintenance/ expense/
    dashboard/      dashboard and reports
    setting/ lookup/ file/ portal/ jobs/
  src/main/resources/db/migration/   Flyway SQL
  src/test/                          API tests
frontend/
  src/app/          pages (App Router); (app)/ holds the signed-in area
  src/components/   shell, forms, tables, theme toggle, invoice document
  src/lib/          API client, hooks, formatting, types
  src/proxy.ts      route protection
  e2e/run-e2e.mjs   browser walkthrough
docker-compose.yml
```
