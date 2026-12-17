# RentEase — Building Rental Management System

A multi-tenant system for building owners. The **system owner** signs a service agreement with each building owner,
agrees the subscription period (every month, 3 months, a year…) and registers them. The building owner then manages
buildings, floors, units, event halls, renters, agreements, rent collection, reminders and reports. Renters get their
own portal. Everyone signs in with **phone number and password**.

- **Backend:** Spring Boot 3.5 (Java 19 or newer), Spring Security with JWT, Spring Data JPA / Hibernate 6, Flyway, PostgreSQL 16
- **Frontend:** Next.js 16 (App Router, React 19, TypeScript), Tailwind CSS 4; a plain black-and-white design with
  light, dark and system themes

![Sign in](docs/screenshots/01-login.png)

| Light | Dark |
|---|---|
| ![Dashboard, light](docs/screenshots/10-dashboard-light.png) | ![Dashboard, dark](docs/screenshots/11-dashboard-dark.png) |

The look is a neutral base with one teal accent. To use another accent colour, change `--brand` (and its `-strong`, `-soft`, `-muted` shades) at the top of `frontend/src/app/globals.css`.

---

## Contents

1. [Features](#features)
2. [How it works, step by step](#how-it-works-step-by-step)
3. [Roles](#roles)
4. [Architecture and multi-tenancy](#architecture-and-multi-tenancy)
5. [Running it](#running-it)
6. [Configuration](#configuration)
7. [Testing](#testing)
8. [API overview](#api-overview)
9. [Project layout](#project-layout)

---

## Features

**System owner**
- **Register building owners** after they agree to use the system: owner login (phone), business details and the
  agreed terms — plan, monthly fee, buildings included, fee per extra building, buildings allowed and billing period
  (every 1, 2, 3, 4, 6 or 12 months).
- **Service agreement (contract)** generated from an editable template with the agreed terms; edit the draft, print it,
  mark it signed. Changing the terms prepares a new draft; the signed one is kept.
- **Payments:** record a payment made in person (approved at once), or review receipts and transaction IDs that owners
  upload, then approve or reject with a reason. Payments must cover whole billing periods.
- **Extra buildings:** owners pay for more buildings; the fee is per building per month for the rest of the paid period.
- Suspend / re-activate an owner, extend a subscription for free, plans and prices.
- **System settings** in groups: general (self sign-up on/off, country code), subscription (payment instructions,
  methods, lengths, renewal warning days, reminder days and wording), contract template, **email (SMTP, e.g. Gmail)**
  and **SMS gateway** (any HTTP gateway). Passwords and API keys are never shown back. Send a test SMS or email.
- A log of every SMS and email sent.

**Building owner and staff**
- **Buildings and floors:** floors are created from the number of floors (Ground floor, Floor 1, …) and can be renamed,
  added or removed. A floor-by-floor layout shows what is rented.
- **Three kinds of space:** units rented monthly, a **whole floor** rented monthly, and **event spaces** (wedding or
  meeting halls) priced per event, day, half day or hour, with capacity. Add many numbered units at once.
- Every price is a **list price**; the price for each renter is **negotiated** in the agreement.
- **New rental in one screen:** renter details, building → floor → unit (or whole floor), agreed rent, deposit, length,
  **months paid in advance** (e.g. 3), then monthly (or every N months). The total to pay now, the paid-until date and
  the next payment date are calculated live. Record the payment received; the rest stays as an open balance.
- **Agreement letter** for each rental, from an editable template, numbered (AGR-00001…), printable, and visible to the
  renter in the portal.
- **Ending an agreement** marks the unit — or the whole floor and every unit on it — as not rented, and cancels unpaid
  future invoices. A whole floor cannot be rented while any unit on it is rented, and vice versa.
- **Edit anything:** buildings, floors, units, renters, and active leases (price, end date, billing, terms).
- **Event bookings:** date or date range, times, guests, negotiated price, advance payment; double booking and
  over-capacity are refused; an invoice is created for each booking.
- **Monthly collection:** for any month, each renter's amount due, paid in the month, balance and paid-until date, with
  filters **Paid / Partly paid / Not paid yet / Overdue / Not billed yet**.
- **Reminders by SMS and email** a configurable number of days before the due date (e.g. 3,1) and after it if unpaid
  (e.g. 1,7), with editable wording; or send a reminder now from an invoice.
- **Export to Excel or CSV:** rented units, units not rented, all units, active / all leases, renters, rent roll,
  monthly collection, not paid this month, arrears, invoices, payments, expenses, income by building, event bookings —
  filtered by building, month or date range.
- Invoices, receipts, payments, expenses, maintenance, income statement, arrears ageing, dashboard per building.
- **Staff** with roles; each signs in with their own phone and password.
- **Settings:** currency, tax, numbering, invoice lead days, due and grace days, late fee, default lease length and
  months paid in advance, reminder days and wording, agreement template and number prefix, logo, invoice footer and
  every drop-down list (unit types, event types, payment methods, expense and maintenance categories, ID types).

**Renter portal:** amount due, leases with next payment date, the agreement letter, invoices, receipts and maintenance
requests.

## How it works, step by step

1. **Agreement.** The building owner agrees with the system owner. The system owner opens **Register owner**, enters
   the owner's phone and password and the agreed terms, and (if already done) the signing date and the first payment.
   ![Register a building owner](docs/screenshots/02-register-owner.png)
2. **Contract.** The agreement is generated with those terms and can be printed and signed.
   ![Service agreement](docs/screenshots/03-platform-contract.png)
3. **Subscription.** A recorded payment opens the account at once. Later payments are uploaded by the owner (receipt +
   transaction ID) and approved by the system owner. If the owner paid 4 months, no warning is shown until the last
   *N* days (`subscription.warning_days`, default 14); reminders go out on the days in `subscription.reminder_days`.
   ![Renewal warning near the end date](docs/screenshots/13-renewal-warning.png)
4. **More buildings.** The plan includes a number of buildings. To add another, the owner pays the extra-building fee
   on the Subscription page; once approved, the next building can be added.
5. **Floors and units.** Add a building; its floors appear. Add units one by one or many at once, a whole floor, or an
   event hall.
   ![Floors and units](docs/screenshots/04-building-floors.png)
6. **Renting.** *New rental*: renter, space, agreed price, months paid now and the payment received. The unit becomes
   rented and the agreement is numbered.
   ![New rental](docs/screenshots/05-new-rental.png)
   ![Agreement letter](docs/screenshots/06-lease-agreement.png)
7. **Monthly rent.** Invoices are issued automatically a few days before each period; reminders are sent before the
   due date and when late; the office records payments and receipts are numbered.
   ![Monthly collection](docs/screenshots/08-collection.png)
8. **Events.** Halls are booked per event at a negotiated price.
   ![Event bookings](docs/screenshots/07-bookings.png)
9. **Reports.** Export any list to Excel or CSV.
   ![Export](docs/screenshots/09-reports-export.png)
10. **Moving out.** *End agreement* frees the unit (or floor).

Statuses of a building owner's account:

```
registered ──► PENDING_PAYMENT ──(payment recorded, or receipt uploaded and approved)──► ACTIVE
                     ▲                                                                   │
                     └── owner uploads receipt ──► PENDING_APPROVAL ── rejected ─────────┘ (pays again)
ACTIVE ──► EXPIRED (end date passes)     ACTIVE ──► SUSPENDED (by the system owner)
```

Until the account is ACTIVE, every business API call answers **402 SUBSCRIPTION_INACTIVE** and the web app keeps the
owner on the Subscription page. Approval adds the paid months to any time still left.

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

Get the code:

```bash
git clone https://github.com/bantayehus/building-rental-system.git
cd building-rental-system
```

The Spring Boot API is in `backend/` (open `backend/pom.xml` in IntelliJ, JDK 19+), the Next.js web app is in `frontend/`.

### With Docker (simplest)

```bash
docker compose up --build
```

Open <http://localhost:3000> and sign in as the system owner with phone **0900000000** and password **Admin@12345**
(change them with `ADMIN_PHONE` / `ADMIN_PASSWORD`). Then use **Register owner** to add a building owner.

### Without Docker

Requirements: Java 19 or newer (JDK 19+), Maven 3.9+, Node.js 22+, PostgreSQL 16.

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
| `ADMIN_PHONE` / `ADMIN_PASSWORD` | `+251900000000` / `Admin@12345` | System owner account created on first start (sign in with `0900000000`) |
| `STORAGE_DIR` | `./data/uploads` | Where receipts and logos are stored |
| `CORS_ORIGINS` | `http://localhost:3000` | Allowed browser origins |
| `DAILY_JOB_CRON` | `0 0 1 * * *` (01:00 daily) | When the daily job runs (`-` to disable) |

**Frontend:** `BACKEND_URL` (default `http://localhost:8080`); `INSECURE_COOKIES=true` only when serving over plain
http on a host other than localhost.

Everything else is configured in the app itself: plans and prices, the contract template, payment instructions,
renewal warning and reminder days, the email server (SMTP) and SMS gateway, self sign-up, the phone country code, and
for each building owner their currency, tax, numbering, late fees, reminders, agreement template, logo and drop-down
lists.

**Phone numbers** are stored in international form: `0911 223 344` becomes `+251911223344` using the country code in
System settings, so people can sign in with either form.

**Email through Gmail:** in System settings → Email set host `smtp.gmail.com`, port `587`, STARTTLS `true`, your Gmail
address as user name and an **App Password** (Google account → Security → App passwords), then turn on *Send emails*.
**SMS:** set provider `HTTP` and your gateway's URL, body template and API key; provider `LOG` only records messages.

## Testing

**API tests** (JUnit + MockMvc against a real PostgreSQL database `rentease_test`; GreenMail and a fake SMS gateway
for messages):

```bash
createdb -O rentease rentease_test
cd backend && mvn test
```

68 tests cover the agreement and contract, registration by the system owner, phone login, billing periods, extra
building licences, the subscription gate (402), receipt upload and approval, floors and the three kinds of space,
whole-floor rules, rentals with months paid in advance and deposits, editing active leases, ending agreements, event
bookings, the monthly collection report, SMS and email reminders, Excel/CSV exports, roles, cross-organization
isolation, invoices, payments, late fees, maintenance, expenses, reports and the renter portal.

**End-to-end browser test** (35 steps in Chromium, screenshots in light and dark mode):

```bash
# with the API on :8080 and the web app on :3000 (npm run build && npm start)
cd frontend && npm run test:e2e
```

It needs the `playwright` package and Chromium (`npm i -D playwright && npx playwright install chromium`). It walks
through: self sign-up closed → system owner turns on SMS → registers an owner with a 4-month period, signed contract
and first payment → contract printed → owner signs in by phone, no renewal warning → building with 3 floors → bulk
units, whole floor, event hall → unit edited → second building blocked → extra building paid and approved → new
rental with negotiated rent, 3 months in advance and deposit → agreement printed → next payment date → active lease
edited → wedding booked with advance, double booking refused → monthly collection → reminder settings → reminder sent
and logged → Excel and CSV exports checked → accountant added (owner row not editable) → renter portal by phone with
agreement → agreement ended, unit free → light and dark mode → renewal warning near the end date.

**CI:** `.github/workflows/ci.yml` runs the API tests and the frontend type-check and build on every push.

## API overview

A ready-to-use **Postman collection** of every endpoint is in [`postman/`](postman/README.md).


All endpoints are under `/api/v1`. Full details are in Swagger UI.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/login` (phone + password), `POST /auth/register` (only if self sign-up is on), `GET /me`, `POST /me/password` |
| Public | `GET /public/plans`, `GET /public/settings` |
| Subscription (owner) | `GET /subscription`, `GET /subscription/quote`, `GET /subscription/contracts`, `POST /subscription/payments` (multipart: kind, months or extraBuildings, receipt, transactionId, …) |
| Platform (system owner) | `/platform/dashboard`, `POST /platform/organizations` (register owner + contract + first payment), `/platform/organizations/{id}[/terms|/owner|/status|/extend|/quote|/payments|/contracts[/generate|/sign]]`, `/platform/contracts/{id}`, `/platform/subscription-payments[/{id}/approve|reject]`, `/platform/plans`, `/platform/settings`, `/platform/notifications/test`, `/platform/jobs/run-daily` |
| Properties | `/buildings`, `/buildings/{id}/floors`, `/buildings/{id}/layout`, `/floors`, `/units`, `/units/bulk` |
| Rentals | `POST /rentals/quote`, `POST /rentals` (renter + lease + invoices + payment in one step) |
| Event bookings | `/bookings`, `/bookings/quote`, `/bookings/{id}/cancel|complete` |
| Reminders | `GET /notifications`, `POST /invoices/{id}/remind` |
| Export | `GET /exports/{type}?format=xlsx|csv&buildingId&status&kind&month&from&to` — units, leases, renters, rent-roll, collection, arrears, invoices, payments, expenses, income, bookings |
| Renters | `/renters`, `/renters/all`, `/renters/{id}/portal-account` |
| Leases | `/leases`, `/leases/{id}/activate|terminate|renew|sign|agreement` |
| Billing | `/invoices`, `/invoices/generate`, `/invoices/{id}/void`, `/payments` |
| Operations | `/maintenance-requests`, `/expenses`, `/files` |
| Insight | `/dashboard?buildingId`, `/reports/collection?month`, `/reports/income`, `/reports/arrears`, `/reports/rent-roll` |
| Configuration | `/settings`, `/settings/template-defaults`, `/lookups`, `/users` |
| Renter portal | `/portal/summary`, `/portal/leases[/{id}/agreement]`, `/portal/invoices[/{id}]`, `/portal/payments`, `/portal/maintenance-requests` |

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
    contract/       service agreements with building owners
    user/           users, roles, phone login
    property/       buildings, floors, units, whole floors, event spaces
    lease/          leases, rentals, agreement letters
    booking/        event bookings
    notification/   SMS and email sending, reminders
    export/         Excel and CSV exports
    renter/ billing/ maintenance/ expense/
    dashboard/      dashboard and reports
    setting/ lookup/ file/ portal/ jobs/
  src/main/resources/db/migration/   Flyway SQL
  src/test/                          API tests
frontend/
  src/app/          pages (App Router); (app)/ holds the signed-in area
  src/components/   shell, forms, tables, theme toggle, invoice document, printable letter, export button
  src/lib/          API client, hooks, formatting, types
  src/proxy.ts      route protection
  e2e/run-e2e.mjs   browser walkthrough
docker-compose.yml
```
