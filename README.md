# RentEase — Building Rental Management System

A multi-tenant system for building owners. The **system owner** signs a service agreement with each building owner,
agrees the subscription period (every month, 3 months, a year…) and registers them. The building owner then manages
buildings, floors, units, event halls, renters, agreements, rent collection, reminders and reports. Renters get their
own portal. Everyone signs in with **phone number and password**.

- **Backend:** Spring Boot 3.5 (Java 19 or newer), Spring Security with JWT, Spring Data JPA / Hibernate 6, Flyway, PostgreSQL 16
- **Frontend:** Next.js 16 (App Router, React 19, TypeScript), Tailwind CSS 4; an indigo-to-violet design (the same
  style family as the pharmacy management system) with light, dark and system themes

![Sign in](docs/screenshots/01-login.png)

| Light | Dark |
|---|---|
| ![Dashboard, light](docs/screenshots/13-dashboard-light.png) | ![Dashboard, dark](docs/screenshots/14-dashboard-dark.png) |

The look uses an indigo → violet gradient for buttons, the active menu item and highlights, on softly tinted neutrals,
with pill tabs, cards with icon headers and fade-in dialogs. The signed-in user's name, account menu and **Sign out**
are at the top right. To change the colours, edit `--brand`, `--brand-from` and `--brand-to` at the top of
`frontend/src/app/globals.css`.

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
- **Register building owners** after they agree to use the system, with the **agreement only — no receipt or
  transaction ID**: owner login (phone), business details and the agreed terms — package, **monthly fee for this owner**
  (it differs from owner to owner), **number of buildings**, buildings included in the fee, **fee per additional
  building** (default from System settings, changeable per owner), billing period (every 1, 2, 3, 4, 6 or 12 months),
  free trial days, "already paid until" and special terms. A live fee preview shows the monthly charge and the amount
  of each payment.
- **Service agreement (contract)** generated from an editable template with the agreed terms, the system owner's
  payment accounts and the special terms. **Share it with the owner** (by email and in their account); the owner
  **accepts it online**, or the system owner marks a paper copy as signed. Changing the terms prepares a new draft; the
  signed one is kept.
- **Payment accounts:** the system owner's bank accounts and Telebirr / mobile money numbers, set in System settings →
  Payment accounts. Owners see them under **Where to pay** on their Subscription page, with copy buttons.
- **Payments:** owners pay to those accounts, then upload the receipt and transaction ID; the system owner approves or
  rejects with a reason, and the owner continues working. A payment made in person can also be recorded directly.
  Payments must cover whole billing periods.
- **Extra buildings:** owners pay for more buildings; the fee is per building per month for the rest of the paid period.
- Suspend / re-activate an owner, extend a subscription for free, plans and prices.
- **System settings** in groups: general (self sign-up on/off, country code), payment accounts, subscription (payment
  instructions, default fee per additional building,
  methods, lengths, renewal warning days, reminder days and wording), contract template, **email (SMTP, e.g. Gmail)**
  (all notifications are by email; there is no SMS). The password is never shown back. Send a test email.
- A log of every email sent.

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
- **Notifications (the bell) — email only.** The owner and office staff get an alert at the top right when a renter's
  payment is due within *N* days (default **5**, configurable), when rent is overdue and when a lease is ending.
  Clicking an alert shows the renter, space, amount and due date with two choices: **Send email** (the reminder is
  filled in from the wording in Settings and can be edited before sending) or **Leave** (close it without emailing).
  Alerts close themselves when the rent is paid; done alerts can be reopened. The dashboard shows how many need
  attention, and the owner can also get a daily email listing new alerts. Emailing renters automatically, without
  asking, is optional (off by default).
- **Reports page = download only.** Choose a report, set the filters (building, status, space type, month or date
  range), pick Excel or CSV and download: units (rented / not rented / event spaces), event bookings, leases by
  status, rent roll, renters, monthly collection (paid / partly paid / not paid / overdue), arrears, invoices, payments,
  expenses and income by building. One-click **quick downloads** cover the common cases.
- **Dashboard with charts:** occupancy donut, this month's rent (renters paid / not paid), income and expenses by
  building, the last 6 months, and leases ending soon — for all buildings or one.
- Invoices, receipts, payments, expenses and maintenance.
- **Staff** with roles; each signs in with their own phone and password.
- **Settings:** currency, tax, numbering, invoice lead days, due and grace days, late fee, default lease length and
  months paid in advance, alert days and email wording, agreement template and number prefix, logo, invoice footer and
  every drop-down list (unit types, event types, payment methods, expense and maintenance categories, ID types).

**Renter portal:** amount due, leases with next payment date, the agreement letter, invoices, receipts and maintenance
requests.

## How it works, step by step

1. **Payment accounts (once).** The system owner adds their bank and Telebirr accounts and the default fee per
   additional building in **System settings**.
   ![Payment accounts](docs/screenshots/02-payment-accounts.png)
2. **Agreement.** The building owner agrees with the system owner. The system owner opens **Register owner** and
   enters the owner's details, the agreed monthly fee, the number of buildings, the fee per additional building, the
   billing period, any free trial and special terms, and the owner's phone and password. **No payment is asked for.**
   ![Register a building owner](docs/screenshots/03-register-owner.png)
3. **Sharing.** The agreement is generated with those terms and the payment accounts and shared with the owner by
   email and in their account. It can be printed; a signed paper copy can be recorded.
   ![Service agreement](docs/screenshots/04-platform-agreement.png)
4. **Accept and pay.** The owner signs in, reads and **accepts the agreement online**, sees **Where to pay** (bank and
   Telebirr accounts, the monthly fee and the amount per period), pays, then uploads the receipt and transaction ID.
   ![Owner's subscription page](docs/screenshots/05-owner-subscription.png)
5. **Approval.** The system owner approves the payment and the owner continues working. If the owner paid 4 months,
   no warning is shown until the last *N* days (`subscription.warning_days`, default 14); reminders go out on the days
   in `subscription.reminder_days`.
   ![Renewal warning near the end date](docs/screenshots/16-renewal-warning.png)
6. **More buildings.** The agreement sets the number of buildings. To add another, the owner pays the additional
   building fee on the Subscription page; once approved, the next building can be added.
7. **Floors and units.** Add a building; its floors appear. Add units one by one or many at once, a whole floor, or an
   event hall.
   ![Floors and units](docs/screenshots/06-building-floors.png)
8. **Renting.** *New rental*: renter, space, agreed price, months paid now and the payment received. The unit becomes
   rented and the agreement is numbered.
   ![New rental](docs/screenshots/07-new-rental.png)
   ![Agreement letter](docs/screenshots/08-lease-agreement.png)
9. **Monthly rent.** Invoices are issued automatically a few days before each period. Five days (configurable) before
   a renter's payment is due, the owner gets an alert under the bell and chooses **Send email** or **Leave**; the
   office records payments and receipts are numbered.
   ![Alert settings](docs/screenshots/11a-alert-settings.png)
   ![Alert bell](docs/screenshots/11-alert-bell.png)
   ![Send email from an alert](docs/screenshots/11c-alert-compose.png)
   ![Monthly collection](docs/screenshots/10-collection.png)
10. **Events.** Halls are booked per event at a negotiated price.
   ![Event bookings](docs/screenshots/09-bookings.png)
11. **Reports.** Pick a report and filters and download it as Excel or CSV. Charts are on the dashboard.
   ![Reports](docs/screenshots/12-reports-export.png)
12. **Moving out.** *End agreement* frees the unit (or floor).

Statuses of a building owner's account:

```
registered ──► PENDING_PAYMENT ──(receipt uploaded and approved, or payment recorded)──► ACTIVE
registered with a free trial or "already paid until" ──────────────────────────────────► ACTIVE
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

Everything else is configured in the app itself: plans and prices, the system owner's bank and Telebirr accounts, the
default fee per additional building, the contract template and the messages sent when it is shared, payment instructions,
renewal warning and reminder days, the email server (SMTP), self sign-up, the phone country code, and
for each building owner their currency, tax, numbering, late fees, alert days and email wording, agreement template, logo and drop-down
lists.

**Phone numbers** are stored in international form: `0911 223 344` becomes `+251911223344` using the country code in
System settings, so people can sign in with either form.

**Email through Gmail:** in System settings → Email set host `smtp.gmail.com`, port `587`, STARTTLS `true`, your Gmail
address as user name and an **App Password** (Google account → Security → App passwords), then turn on *Send emails*.

## Testing

**API tests** (JUnit + MockMvc against a real PostgreSQL database `rentease_test`; GreenMail as the mail server):

```bash
createdb -O rentease rentease_test
cd backend && mvn test -DskipTests=false   # tests are skipped by default
```

74 tests cover the agreement and contract, registration by the system owner, phone login, billing periods, extra
building licences, the subscription gate (402), receipt upload and approval, floors and the three kinds of space,
whole-floor rules, rentals with months paid in advance and deposits, editing active leases, ending agreements, event
bookings, the monthly collection report, owner alerts (rent due in N days, overdue, lease ending; send email or leave; auto-close when paid), email reminders, Excel/CSV exports, roles, cross-organization
isolation, invoices, payments, late fees, maintenance, expenses, reports and the renter portal.

**End-to-end browser test** (42 steps in Chromium, one screenshot per step, plus an HTML report):

```bash
# with the API on :8080 and the web app on :3000 (npm run build && npm start)
cd frontend && npm run test:e2e
```

It needs the `playwright` package and Chromium (`npm i -D playwright && npx playwright install chromium`). It starts its
own small mail server on port 2525 to check the emails, saves `e2e/screenshots/step-NN.png` for every step and writes
`e2e/report.html` (each step with PASS/FAIL and its screenshot). It walks
through: self sign-up closed → system owner sets up email and sends a test email → adds bank and Telebirr accounts and the default fee per
additional building → registers an owner with a negotiated fee and a 4-month period and **no payment fields** →
agreement shared and printed with the payment accounts → owner signs in by phone, sees where to pay, accepts the
agreement online, pays 4 months with receipt and transaction ID → system owner approves → no renewal warning, Sign out
at the top right → building with 3 floors → bulk
units, whole floor, event hall → unit edited → second building blocked → extra building paid and approved → new
rental with negotiated rent, 3 months in advance and deposit → agreement printed → next payment date → active lease
edited → wedding booked with advance, double booking refused → monthly collection → alert settings (5 days, no SMS) → two
charges due in 2 and 3 days appear under the bell and on the dashboard → alert opened → **Send email** with edited text,
received by the renter → **Leave** the other alert, no email sent → Emails sent log → reports page has no charts; Excel and CSV downloads with filters checked → accountant added (owner row not editable) → renter portal by phone with
agreement → agreement ended, unit free → light and dark mode → renewal warning near the end date.

**Test report with screenshots:** [`docs/test-report/index.html`](docs/test-report/index.html) shows every step of the
last run with its result and screenshot. After a run, `python3 frontend/e2e/publish-report.py` refreshes it.

**CI:** `.github/workflows/ci.yml` runs the API tests and the frontend type-check and build on every push.

## API overview

A ready-to-use **Postman collection** of every endpoint is in [`postman/`](postman/README.md).


All endpoints are under `/api/v1`. Full details are in Swagger UI.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/login` (phone + password), `POST /auth/register` (only if self sign-up is on), `GET /me`, `POST /me/password` |
| Public | `GET /public/plans`, `GET /public/settings` |
| Subscription (owner) | `GET /subscription`, `GET /subscription/quote`, `GET /subscription/contracts`, `POST /subscription/contracts/accept`, `POST /subscription/payments` (multipart: kind, months or extraBuildings, receipt, transactionId, …) |
| Platform (system owner) | `/platform/dashboard`, `POST /platform/organizations` (register owner with the agreed terms; no payment), `/platform/organizations/{id}[/terms|/owner|/status|/extend|/quote|/payments|/contracts[/generate|/sign|/share]]`, `/platform/contracts/{id}`, `/platform/subscription-payments[/{id}/approve|reject]`, `/platform/plans`, `/platform/settings`, `/platform/notifications/test`, `/platform/jobs/run-daily` |
| Properties | `/buildings`, `/buildings/{id}/floors`, `/buildings/{id}/layout`, `/floors`, `/units`, `/units/bulk` |
| Rentals | `POST /rentals/quote`, `POST /rentals` (renter + lease + invoices + payment in one step) |
| Event bookings | `/bookings`, `/bookings/quote`, `/bookings/{id}/cancel|complete` |
| Notifications | `GET /alerts[?view=open\|done\|all&type=]`, `GET /alerts/summary`, `POST /alerts/refresh`, `GET /alerts/{id}`, `GET\|POST /alerts/{id}/email`, `POST /alerts/{id}/dismiss\|reopen\|read`, `POST /alerts/read-all`, `GET /notifications` (emails sent), `POST /invoices/{id}/remind` |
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
    alert/          owner alerts under the bell (send email / leave)
    notification/   email sending, reminders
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
