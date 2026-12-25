# Postman collection

| File | What it is |
|---|---|
| `RentEase.postman_collection.json` | Every API endpoint (163 requests in 18 folders), with example bodies, filters and checks |
| `RentEase.postman_environment.json` | `baseUrl` and the logins used by the collection |
| `generate.py` | Rebuilds both files (`python3 postman/generate.py`) after the API changes |

## Use it

1. In Postman: **Import** → choose both JSON files. Select the **RentEase Local** environment (top right).
2. Start the API (`docker compose up --build`, or `java -jar backend/target/rentease-backend-1.0.0.jar`). Default `http://localhost:8080`; change `baseUrl` if yours differs.
3. Run the folders in order, or the whole collection with **Run collection**. Each request saves the ids and tokens it gets (owner, building, unit, lease, invoice …) for the next requests, and new phone numbers are made for every run, so it can be run again and again.
4. Three requests upload a file (`receipt` for subscription payments, `file` for uploads). Choose any image or PDF in their **Body** tab before sending; in the Runner, select a file for them first.

| Folder | Covers |
|---|---|
| 0 Public | Plans and public settings |
| 1 System owner – settings | Login, settings incl. bank / Telebirr payment accounts and the default fee per additional building, test email, daily jobs |
| 2 System owner – owners | Plans, register a building owner with the agreement only (no payment), terms, contracts, share agreement, status |
| 3 Building owner | Login by phone, subscription with where to pay, accept agreement online, quotes, upload receipt |
| 4 Review | System owner approves / rejects payments; extra-building payment |
| 5 Property | Buildings, floors, units, bulk units, whole floors, event spaces |
| 6 Renters & rentals | Quote and one-step rental with months paid in advance, renters, portal login |
| 7 Leases | Agreement letter, sign, edit, activate, renew, end agreement |
| 8 Billing | Invoices, email reminder, payments, receipts |
| 8b Notifications | Alerts under the bell: rent due within N days, overdue, lease ending; email draft, send email, leave, reopen, read |
| 9 Bookings | Event space quotes, bookings, complete, cancel |
| 10 Operations | Maintenance, expenses, file upload |
| 11 Reports | Dashboard, monthly collection, income, arrears, rent roll |
| 12 Exports | Excel/CSV: rented / not-rented units, by building, leases, invoices, payments, collection … (use **Send and Download**) |
| 13 Settings | Owner settings incl. alert days and email wording, drop-down lists, staff |
| 14 Staff | Staff login and role limits |
| 15 Renter portal | Renter login, balance, agreement, invoices, report a problem |
| 16 Self-service | Owner self-registration (only when enabled) |

From the command line: `npx newman run postman/RentEase.postman_collection.json -e postman/RentEase.postman_environment.json` (file-upload requests need a file chosen first).
