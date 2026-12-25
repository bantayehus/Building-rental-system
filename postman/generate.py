#!/usr/bin/env python3
"""Generates the RentEase Postman collection and environment.

Run:  python3 postman/generate.py
Writes postman/RentEase.postman_collection.json and postman/RentEase.postman_environment.json.

The requests are ordered so the whole collection can run top to bottom in the
Collection Runner (or newman): each request saves the ids and tokens it gets
back into collection variables that later requests use.
"""
import json
import os
import uuid

HERE = os.path.dirname(os.path.abspath(__file__))


def script(lines):
    return lines.strip("\n").split("\n")


def tests(*extra, status="pm.response.code < 300"):
    body = f"pm.test('Status is OK', () => pm.expect({status}).to.be.true);\n"
    body += "let json = {}; try { json = pm.response.json(); } catch (e) {}\n"
    body += "\n".join(extra)
    return {"listen": "test", "script": {"type": "text/javascript", "exec": script(body)}}


def pre(body):
    return {"listen": "prerequest", "script": {"type": "text/javascript", "exec": script(body)}}


def url(path, query=None):
    raw_path = path.lstrip("/")
    u = {
        "raw": "{{baseUrl}}/" + raw_path,
        "host": ["{{baseUrl}}"],
        "path": raw_path.split("?")[0].split("/"),
    }
    if query:
        u["query"] = [
            {"key": k, "value": v, **({"disabled": True} if dis else {}), **({"description": d} if d else {})}
            for (k, v, dis, d) in query
        ]
        enabled = [f"{k}={v}" for (k, v, dis, _) in query if not dis]
        if enabled:
            u["raw"] += "?" + "&".join(enabled)
    return u


def q(key, value="", disabled=True, desc=None):
    return (key, value, disabled, desc)


def req(name, method, path, body=None, query=None, events=None, desc=None, form=None, auth=None, accept=None):
    r = {"method": method, "header": [], "url": url(path, query)}
    if body is not None:
        r["header"].append({"key": "Content-Type", "value": "application/json"})
        r["body"] = {"mode": "raw", "raw": json.dumps(body, indent=2), "options": {"raw": {"language": "json"}}}
    if form is not None:
        r["body"] = {"mode": "formdata", "formdata": form}
    if accept:
        r["header"].append({"key": "Accept", "value": accept})
    if auth is not None:
        r["auth"] = auth
    if desc:
        r["description"] = desc
    item = {"name": name, "request": r}
    if events is None:
        events = [tests()]
    item["event"] = events
    return item


def folder(name, items, desc=None, token=None):
    f = {"name": name, "item": items}
    if desc:
        f["description"] = desc
    if token:
        f["auth"] = bearer(token)
    return f


def bearer(var):
    return {"type": "bearer", "bearer": [{"key": "token", "value": "{{" + var + "}}", "type": "string"}]}


NOAUTH = {"type": "noauth"}


def ftext(key, value, disabled=False, desc=None):
    d = {"key": key, "value": value, "type": "text"}
    if disabled:
        d["disabled"] = True
    if desc:
        d["description"] = desc
    return d


def ffile(key, desc):
    return {"key": key, "type": "file", "src": [], "description": desc}


# ---------------------------------------------------------------- shared bodies

RENTER_INLINE = {
    "renterType": "INDIVIDUAL",
    "fullName": "Hana Tesfaye",
    "phone": "{{renterPhone}}",
    "email": "hana@example.com",
    "idType": "National ID",
    "idNumber": "ID-{{runId}}",
    "address": "Bole, Addis Ababa",
    "emergencyContact": "Kebede +251911000111",
    "notes": "Registered from Postman",
}

COLLECTION_PRE = r"""
// Values that must be unique on every run, plus today's dates.
function pad(n) { return String(n).padStart(2, '0'); }
function iso(d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }
// New unique phones each time the owner is registered, so the collection can be run again and again.
if (!pm.collectionVariables.get('runId') || pm.info.requestName.startsWith('Register building owner')) {
    const id = String(Date.now()).slice(-8);
    pm.collectionVariables.set('runId', id);
    pm.collectionVariables.set('ownerPhone', '091' + id.slice(-7));
    pm.collectionVariables.set('staffPhone', '092' + id.slice(-7));
    pm.collectionVariables.set('renterPhone', '093' + id.slice(-7));
    pm.collectionVariables.set('renter2Phone', '094' + id.slice(-7));
    pm.collectionVariables.set('companyPhone', '095' + id.slice(-7));
    pm.collectionVariables.set('customerPhone', '096' + id.slice(-7));
    pm.collectionVariables.set('selfSignupPhone', '097' + id.slice(-7));
}
const now = new Date();
const plus = (days) => { const d = new Date(now); d.setDate(d.getDate() + days); return iso(d); };
pm.collectionVariables.set('today', iso(now));
pm.collectionVariables.set('in30Days', plus(30));
pm.collectionVariables.set('in3Days', plus(3));
pm.collectionVariables.set('in45Days', plus(45));
pm.collectionVariables.set('in1Year', plus(365));
pm.collectionVariables.set('in2Years', plus(730));
pm.collectionVariables.set('monthStart', now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-01');
pm.collectionVariables.set('month', now.getFullYear() + '-' + pad(now.getMonth() + 1));
"""

# ---------------------------------------------------------------- 0. public

public = folder("0. Public (no login)", [
    req("List plans", "GET", "/api/v1/public/plans", auth=NOAUTH, events=[tests(
        "pm.test('Has plans', () => pm.expect(json.length).to.be.above(0));",
        "if (json.length) pm.collectionVariables.set('planId', json[0].id);")],
        desc="Active subscription plans with price, limits and extra-building fee. Saves the first plan as {{planId}}."),
    req("Public settings", "GET", "/api/v1/public/settings", auth=NOAUTH,
        desc="Non-secret platform settings used by the web app: system name, support contacts, allowed subscription periods, warning days, payment instructions, whether self-service registration is on."),
], desc="Endpoints anyone can call.")

# ---------------------------------------------------------------- 1. system owner

admin_login = req("Login as system owner", "POST", "/api/v1/auth/login", auth=NOAUTH,
                  body={"phone": "{{adminPhone}}", "password": "{{adminPassword}}"},
                  events=[tests(
                      "pm.test('Has token', () => pm.expect(json.token).to.be.a('string'));",
                      "pm.collectionVariables.set('adminToken', json.token);",
                      "pm.test('Is SUPER_ADMIN', () => pm.expect(json.me.user.role).to.eql('SUPER_ADMIN'));")],
                  desc="Login is by **phone and password**. A local number (0900000000) or international (+251900000000) both work. Saves {{adminToken}}.")

platform_setup = folder("2. System owner – register building owner & agreement", [
    req("Platform dashboard", "GET", "/api/v1/platform/dashboard",
        desc="Counts of owners by status, pending payments, revenue, owners expiring soon."),
    req("List plans (admin)", "GET", "/api/v1/platform/plans"),
    req("Create plan", "POST", "/api/v1/platform/plans", body={
        "name": "Postman Plan {{runId}}", "description": "Created from Postman",
        "monthlyPrice": 2000, "currency": "ETB", "maxBuildings": 3, "maxUnits": 150, "maxUsers": 8,
        "extraBuildingFee": 400, "features": "Floors, event spaces, rent alerts and email reminders", "active": True, "sortOrder": 9},
        events=[tests("pm.collectionVariables.set('newPlanId', json.id);")],
        desc="maxBuildings / maxUnits / maxUsers: leave null for unlimited. extraBuildingFee is the monthly price of each building above the included number."),
    req("Update plan", "PUT", "/api/v1/platform/plans/{{newPlanId}}", body={
        "name": "Postman Plan {{runId}}", "description": "Updated from Postman",
        "monthlyPrice": 2200, "currency": "ETB", "maxBuildings": 3, "maxUnits": 200, "maxUsers": 10,
        "extraBuildingFee": 450, "features": "Floors, event spaces, rent alerts and email reminders", "active": True, "sortOrder": 9}),
    req("Delete plan", "DELETE", "/api/v1/platform/plans/{{newPlanId}}",
        desc="Only a plan no owner uses can be deleted; otherwise make it inactive."),
    req("Register building owner (agreement only, no payment)", "POST", "/api/v1/platform/organizations", body={
        "owner": {
            "organizationName": "Sunrise Properties {{runId}}",
            "ownerName": "Abebe Kebede",
            "phone": "{{ownerPhone}}",
            "email": "abebe{{runId}}@example.com",
            "address": "Bole Road, Addis Ababa",
            "tin": "0012345678",
            "password": "{{ownerPassword}}",
            "planId": "{{planId}}",
            "monthlyFee": 1500,
            "includedBuildings": 1,
            "extraBuildingFee": 500,
            "licensedBuildings": 2,
            "billingPeriodMonths": 3,
            "contractStartDate": "{{today}}",
            "trialDays": 0,
            "paidUntil": "{{in1Year}}",
            "specialTerms": "The first month after signing is free of charge.",
        },
        "contractSignedOn": "{{today}}",
        "ownerSignatory": "Abebe Kebede",
        "shareWithOwner": True,
    }, events=[tests(
        "pm.collectionVariables.set('orgId', json.organization.id);",
        "pm.test('Owner created with phone', () => pm.expect(json.owner.phone).to.include(pm.collectionVariables.get('ownerPhone').slice(-9)));",
        "pm.test('Contract signed', () => pm.expect(json.contracts[0].status).to.eql('SIGNED'));",
        "pm.test('Agreement shared with owner', () => pm.expect(json.contracts[0].sharedAt).to.be.a('string'));",
        "pm.test('Monthly charge = fee + 1 extra building', () => pm.expect(Number(json.organization.monthlyCharge)).to.eql(2000));",
        "pm.test('No payment recorded', () => pm.expect(json.payments.length).to.eql(0));",
        "pm.test('Owner active (already paid until)', () => pm.expect(json.organization.status).to.eql('ACTIVE'));")],
        desc="""The system owner registers a building owner with the **agreement only** – no receipt or transaction ID:
* agreed monthly fee (differs per owner) and **billing period** (`billingPeriodMonths`: 1, 3, 6, 12 …),
* `licensedBuildings` = number of buildings agreed; `includedBuildings` are covered by the fee and each extra one costs `extraBuildingFee` per month (empty = the default from `subscription.default_extra_building_fee`, else the plan's fee),
* `trialDays` (empty = system default, 0 = none) or `paidUntil` if the owner already paid; with neither the owner starts as PENDING_PAYMENT and pays later by uploading a receipt,
* `specialTerms` are added to the agreement letter,
* `contractSignedOn` (optional) records a signed paper copy; otherwise the owner accepts online,
* `shareWithOwner` (default true) sends the agreement by email and shows it in the owner's account."""),
    req("List building owners", "GET", "/api/v1/platform/organizations",
        query=[q("status", "ACTIVE", desc="PENDING_PAYMENT, PENDING_APPROVAL, ACTIVE, EXPIRED, SUSPENDED"),
               q("q", "Sunrise", desc="Search by name, phone, email"), q("page", "0"), q("size", "20")]),
    req("Building owner detail", "GET", "/api/v1/platform/organizations/{{orgId}}",
        desc="Organization, owner user, payments, contracts, buildings and units used."),
    req("Update agreed terms", "PUT", "/api/v1/platform/organizations/{{orgId}}/terms", body={
        "name": "Sunrise Properties {{runId}}", "address": "Bole Road, Addis Ababa", "tin": "0012345678",
        "email": "abebe{{runId}}@example.com", "planId": "{{planId}}", "monthlyFee": 1500,
        "includedBuildings": 1, "extraBuildingFee": 500, "licensedBuildings": 2,
        "billingPeriodMonths": 3, "unlimitedBuildings": False}),
    req("Update owner login", "PUT", "/api/v1/platform/organizations/{{orgId}}/owner", body={
        "fullName": "Abebe Kebede", "phone": "{{ownerPhone}}", "email": "abebe{{runId}}@example.com", "password": None},
        desc="Change the owner's name, phone or email. Set `password` to reset it."),
    req("Quote a payment for this owner", "GET", "/api/v1/platform/organizations/{{orgId}}/quote",
        query=[q("kind", "SUBSCRIPTION", False, "SUBSCRIPTION or EXTRA_BUILDINGS"), q("months", "3", False),
               q("extraBuildings", "1")]),
    req("List contracts", "GET", "/api/v1/platform/organizations/{{orgId}}/contracts", events=[tests(
        "if (json.length) pm.collectionVariables.set('contractId', json[0].id);")]),
    req("Get contract (agreement letter)", "GET", "/api/v1/platform/contracts/{{contractId}}",
        desc="The owner ↔ system owner agreement letter, filled in from the agreed terms (point 11)."),
    req("Generate new draft contract", "POST", "/api/v1/platform/organizations/{{orgId}}/contracts/generate",
        body={"startDate": "{{today}}"}, events=[tests("pm.collectionVariables.set('draftContractId', json.id);",
                                                       "pm.test('Draft', () => pm.expect(json.status).to.eql('DRAFT'));")],
        desc="Creates a draft from the current terms, e.g. after the terms changed."),
    req("Edit draft contract wording", "PUT", "/api/v1/platform/contracts/{{draftContractId}}", body={
        "title": "Subscription agreement", "body": "This agreement is made between the system owner and Sunrise Properties.\n\n1. Fee and period as agreed.\n2. Extra buildings are charged per building."}),
    req("Sign contract (paper copy)", "POST", "/api/v1/platform/organizations/{{orgId}}/contracts/sign", body={
        "signedOn": "{{today}}", "ownerSignatory": "Abebe Kebede", "platformSignatory": "RentEase Admin"},
        desc="Signs the latest draft; the previous signed contract becomes SUPERSEDED. A signed contract is always visible to the owner."),
    req("Prepare a new draft for online acceptance", "POST", "/api/v1/platform/organizations/{{orgId}}/contracts/generate",
        body={"startDate": "{{today}}"}, events=[tests("pm.test('Draft', () => pm.expect(json.status).to.eql('DRAFT'));")]),
    req("Share agreement with owner", "POST", "/api/v1/platform/organizations/{{orgId}}/contracts/share",
        events=[tests("pm.test('Shared', () => pm.expect(json.sharedAt).to.be.a('string'));",
                      "pm.test('Includes payment accounts', () => pm.expect(json.body).to.include('Telebirr'));")],
        desc="Shares the latest agreement with the owner: it appears in their account and is sent by email (texts in `contract.share_*` settings). The owner can then accept a draft online."),
    req("Record a payment for owner (cash / bank at office)", "POST", "/api/v1/platform/organizations/{{orgId}}/payments", form=[
        ftext("kind", "SUBSCRIPTION", desc="SUBSCRIPTION or EXTRA_BUILDINGS"),
        ftext("months", "3", desc="Whole billing periods"),
        ftext("extraBuildings", "1", disabled=True, desc="For EXTRA_BUILDINGS"),
        ftext("transactionId", "TX-OFFICE-{{runId}}"),
        ftext("paymentMethod", "Cash"),
        ftext("payerName", "Abebe Kebede"),
        ftext("paymentDate", "{{today}}"),
        ftext("note", "Paid at the office"),
        ffile("receipt", "Optional receipt image or PDF"),
    ], desc="Recorded by the system owner and approved straight away; extends the paid-until date."),
    req("Change owner status (suspend)", "PATCH", "/api/v1/platform/organizations/{{orgId}}/status",
        body={"status": "SUSPENDED"}),
    req("Change owner status (reactivate)", "PATCH", "/api/v1/platform/organizations/{{orgId}}/status",
        body={"status": "ACTIVE"}),
    req("Set paid-until date", "POST", "/api/v1/platform/organizations/{{orgId}}/extend",
        body={"subscriptionEndsOn": "{{in1Year}}"}),
], token="adminToken", desc="The system owner registers a building owner with the agreed terms only (no payment), then signs or shares the agreement.")

platform_settings = folder("1. System owner – settings, payment accounts & notifications", [
    admin_login,
    req("Get platform settings", "GET", "/api/v1/platform/settings",
        desc="All configurable keys. Secrets (mail.password) come back masked."),
    req("Update platform settings", "PUT", "/api/v1/platform/settings", body={
        "system.name": "RentEase",
        "system.support_phone": "+251900000000",
        "system.support_email": "support@example.com",
        "phone.country_code": "251",
        "registration.self_service": "false",
        "subscription.allowed_months": "1,3,6,12",
        "subscription.warning_days": "14",
        "subscription.reminder_days": "14,7,1",
        "subscription.trial_days": "0",
        "subscription.payment_methods": "Bank transfer,Telebirr,CBE Birr,Cash",
        "subscription.payment_instructions": "Pay to one of the accounts shown, then upload the receipt and transaction ID.",
        "subscription.default_extra_building_fee": "300",
        "payment.accounts": "[{\"type\":\"BANK\",\"provider\":\"Commercial Bank of Ethiopia\",\"accountName\":\"RentEase PLC\",\"accountNumber\":\"1000123456789\"},{\"type\":\"MOBILE_MONEY\",\"provider\":\"Telebirr\",\"accountName\":\"RentEase PLC\",\"accountNumber\":\"0911000111\"}]",
        "contract.required": "true",
        "contract.platform_signatory": "RentEase Admin",
    }, desc="""Send only the keys you want to change. Main keys:

| Key | Meaning |
|---|---|
| subscription.warning_days | Days before paid-until when the owner sees the renewal warning (point 13) |
| subscription.reminder_days | Days before paid-until to email the owner |
| subscription.allowed_months | Periods an owner may pay for (the agreed period is always offered) |
| payment.accounts | JSON list of the system owner's bank / mobile money accounts: type (BANK or MOBILE_MONEY), provider, accountName, accountNumber, note. Shown to owners and in the agreement |
| subscription.default_extra_building_fee | Default monthly fee per additional building at registration |
| contract.share_email_subject / contract.share_email | Messages sent when an agreement is shared |
| registration.self_service | Let owners sign up themselves (false = system owner registers them) |
| mail.* | SMTP (Gmail: smtp.gmail.com, 587, App Password). All notifications are by email; there is no SMS |
| contract.template / contract.title | Owner ↔ system owner agreement wording |"""),
    req("Send test email", "POST", "/api/v1/platform/notifications/test",
        body={"to": "you@example.com"},
        events=[tests(status="pm.response.code < 300 || pm.response.code === 400")],
        desc="Sends a test email with the saved SMTP settings. 400 EMAIL_OFF until `mail.enabled` is true and a server is set."),
    req("Platform email log", "GET", "/api/v1/notifications",
        query=[q("status", "", desc="SENT or FAILED"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Run daily jobs now", "POST", "/api/v1/platform/jobs/run-daily",
        desc="Runs what normally runs every night: invoices, overdue status, late fees, renter reminders, owner subscription reminders and expiry."),
], token="adminToken")

# ---------------------------------------------------------------- 3. owner

owner_login = req("Login as building owner", "POST", "/api/v1/auth/login", auth=NOAUTH,
                  body={"phone": "{{ownerPhone}}", "password": "{{ownerPassword}}"},
                  events=[tests("pm.collectionVariables.set('ownerToken', json.token);",
                                "pm.test('Is OWNER', () => pm.expect(json.me.user.role).to.eql('OWNER'));")])

owner_account = folder("3. Building owner – account & subscription", [
    owner_login,
    req("Me", "GET", "/api/v1/me", desc="Current user, organization (status, paid-until, licensed buildings) and settings."),
    req("Change my password", "POST", "/api/v1/me/password",
        body={"currentPassword": "{{ownerPassword}}", "newPassword": "{{ownerPassword}}"}),
    req("Subscription overview", "GET", "/api/v1/subscription",
        events=[tests("pm.test('Shows where to pay', () => pm.expect(json.paymentOptions.accounts.length).to.be.above(0));",
                      "pm.test('Agreed monthly charge', () => pm.expect(Number(json.paymentOptions.monthlyCharge)).to.eql(2000));")],
        desc="Agreed fee, period, paid-until, days left, the system owner's bank / Telebirr accounts (`paymentOptions.accounts`), payments."),
    req("My contracts", "GET", "/api/v1/subscription/contracts",
        desc="Agreements the system owner shared; the owner reads and prints them."),
    req("Accept agreement online", "POST", "/api/v1/subscription/contracts/accept",
        events=[tests("pm.test('Signed online', () => { pm.expect(json.status).to.eql('SIGNED'); pm.expect(json.acceptedOnline).to.eql(true); });")],
        desc="Signs the latest shared draft with the owner's name; counts as their signature."),
    req("Quote renewal", "GET", "/api/v1/subscription/quote",
        query=[q("kind", "SUBSCRIPTION", False), q("months", "3", False)]),
    req("Quote extra building", "GET", "/api/v1/subscription/quote",
        query=[q("kind", "EXTRA_BUILDINGS", False), q("extraBuildings", "1", False)],
        desc="Price of one more building for the rest of the paid period (point 3)."),
    req("Submit payment with receipt (renewal)", "POST", "/api/v1/subscription/payments", form=[
        ftext("kind", "SUBSCRIPTION"),
        ftext("months", "3"),
        ftext("transactionId", "TX-RENEW-{{runId}}"),
        ftext("paymentMethod", "Telebirr"),
        ftext("payerName", "Abebe Kebede"),
        ftext("paymentDate", "{{today}}"),
        ftext("note", "Renewal for next period"),
        ffile("receipt", "REQUIRED – choose a receipt image (PNG/JPG) or PDF"),
    ], events=[tests("pm.collectionVariables.set('subPaymentId', json.id);",
                     "pm.test('Pending', () => pm.expect(json.status).to.eql('PENDING'));")],
        desc="Point 2: the owner pays outside the system, then uploads the receipt and transaction ID. **Choose a file for `receipt` before sending.**"),
], token="ownerToken")

platform_review = folder("4. System owner – review payments", [
    req("Pending subscription payments", "GET", "/api/v1/platform/subscription-payments",
        query=[q("status", "PENDING", False, "PENDING, APPROVED, REJECTED"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Approve payment", "POST", "/api/v1/platform/subscription-payments/{{subPaymentId}}/approve",
        body={"note": "Receipt checked"},
        desc="Extends the paid-until date by the months paid (or adds the licensed buildings)."),
    req("Submit payment with receipt (extra building)", "POST", "/api/v1/subscription/payments", form=[
        ftext("kind", "EXTRA_BUILDINGS"),
        ftext("extraBuildings", "1"),
        ftext("transactionId", "TX-XB-{{runId}}"),
        ftext("paymentMethod", "Bank transfer"),
        ftext("payerName", "Abebe Kebede"),
        ftext("paymentDate", "{{today}}"),
        ffile("receipt", "REQUIRED – choose a receipt image or PDF"),
    ], auth=bearer("ownerToken"), events=[tests("pm.collectionVariables.set('extraPaymentId', json.id);")],
        desc="Point 3: pay for one more building. Only one payment can wait for approval at a time, so this comes after the renewal was approved. **Choose a file for `receipt`.**"),
    req("Reject payment", "POST", "/api/v1/platform/subscription-payments/{{extraPaymentId}}/reject",
        body={"note": "Transaction ID not found in bank statement"},
        desc="A note is required; the owner sees it and can submit again."),
], token="adminToken")

# ---------------------------------------------------------------- 5. property

property_f = folder("5. Buildings, floors & units", [
    req("Create building", "POST", "/api/v1/buildings", body={
        "name": "Sunrise Tower", "code": "ST", "address": "Bole Road", "city": "Addis Ababa",
        "floors": 4, "description": "Mixed use: shops, offices, event hall", "active": True},
        events=[tests("pm.collectionVariables.set('buildingId', json.id);")],
        desc="`floors: 4` creates Ground, 1st, 2nd and 3rd floor automatically."),
    req("List buildings", "GET", "/api/v1/buildings", query=[q("q", ""), q("page", "0"), q("size", "20")]),
    req("All buildings (for drop-downs)", "GET", "/api/v1/buildings/all"),
    req("Get building", "GET", "/api/v1/buildings/{{buildingId}}"),
    req("Update building", "PUT", "/api/v1/buildings/{{buildingId}}", body={
        "name": "Sunrise Tower", "code": "ST", "address": "Bole Road, near Edna Mall", "city": "Addis Ababa",
        "floors": 4, "description": "Mixed use", "active": True}),
    req("List floors", "GET", "/api/v1/buildings/{{buildingId}}/floors", events=[tests(
        "pm.test('Has floors', () => pm.expect(json.length).to.be.above(1));",
        "pm.collectionVariables.set('floorId', json[0].id);",
        "pm.collectionVariables.set('floor2Id', json[1].id);",
        "pm.collectionVariables.set('topFloorId', json[json.length - 1].id);")]),
    req("Add floor", "POST", "/api/v1/floors", body={
        "buildingId": "{{buildingId}}", "floorNumber": 10, "name": "Rooftop", "description": "Event terrace"},
        events=[tests("pm.collectionVariables.set('extraFloorId', json.id);")]),
    req("Rename floor", "PUT", "/api/v1/floors/{{extraFloorId}}", body={
        "buildingId": "{{buildingId}}", "floorNumber": 10, "name": "Roof terrace", "description": "Event terrace"}),
    req("Delete floor", "DELETE", "/api/v1/floors/{{extraFloorId}}", desc="Only an empty floor can be deleted."),
    req("Create unit (shop)", "POST", "/api/v1/units", body={
        "floorId": "{{floorId}}", "unitNumber": "G-01", "kind": "UNIT", "unitType": "Shop",
        "areaSqm": 45, "bedrooms": None, "monthlyRent": 15000, "deposit": 30000,
        "status": "VACANT", "description": "Street-facing shop"},
        events=[tests("pm.collectionVariables.set('unitId', json.id);")],
        desc="`monthlyRent` is the **asking price**; the real price is agreed per renter in the rental (point 4)."),
    req("Create many units on a floor", "POST", "/api/v1/units/bulk", body={
        "floorId": "{{floor2Id}}", "prefix": "1-", "from": 1, "to": 6, "unitType": "Office",
        "areaSqm": 30, "monthlyRent": 9000, "deposit": 18000},
        events=[tests("if (json.length) pm.collectionVariables.set('unit2Id', json[0].id);")],
        desc="Creates units 1-01 … 1-06."),
    req("Create whole-floor unit", "POST", "/api/v1/units", body={
        "floorId": "{{topFloorId}}", "unitNumber": "Floor 3", "kind": "WHOLE_FLOOR", "unitType": "Office",
        "areaSqm": 400, "monthlyRent": 120000, "deposit": 240000, "status": "VACANT",
        "description": "Rented as one floor"}, events=[tests("pm.collectionVariables.set('floorUnitId', json.id);")]),
    req("Create event space (wedding / meeting hall)", "POST", "/api/v1/units", body={
        "floorId": "{{topFloorId}}", "unitNumber": "Grand Hall", "kind": "EVENT_SPACE", "unitType": "Hall",
        "areaSqm": 350, "eventPrice": 25000, "eventPriceUnit": "DAY", "capacity": 300,
        "status": "VACANT", "description": "Weddings, meetings, ceremonies"},
        events=[tests("pm.collectionVariables.set('eventSpaceId', json.id);")],
        desc="Point 7: an event space is booked, not leased monthly. eventPriceUnit: EVENT, DAY, HALF_DAY, HOUR."),
    req("List units", "GET", "/api/v1/units", query=[
        q("buildingId", "{{buildingId}}", False), q("floorId", "{{floorId}}"),
        q("status", "VACANT", desc="VACANT, OCCUPIED, RESERVED, MAINTENANCE"),
        q("kind", "UNIT", desc="UNIT, WHOLE_FLOOR, EVENT_SPACE"), q("q", ""), q("page", "0"), q("size", "50")]),
    req("Building layout (floors with units)", "GET", "/api/v1/buildings/{{buildingId}}/layout"),
    req("Get unit", "GET", "/api/v1/units/{{unitId}}"),
    req("Update unit (any field)", "PUT", "/api/v1/units/{{unitId}}", body={
        "floorId": "{{floorId}}", "unitNumber": "G-01", "kind": "UNIT", "unitType": "Shop",
        "areaSqm": 48, "monthlyRent": 16000, "deposit": 32000, "status": "VACANT",
        "description": "Street-facing shop, renovated"}, desc="Point 12."),
], token="ownerToken", desc="Point 4: floors, units under floors, whole floors and event spaces.")

# ---------------------------------------------------------------- 6. renters & rentals

renters_f = folder("6. Renters & rentals", [
    req("Rental quote (3 months in advance)", "POST", "/api/v1/rentals/quote", body={
        "unitId": "{{unitId}}", "startDate": "{{today}}", "leaseMonths": 12,
        "monthlyRent": 14000, "deposit": 28000, "collectDeposit": True,
        "initialMonths": 3, "billingCycleMonths": 1},
        events=[tests("pm.collectionVariables.set('totalAtSigning', json.totalAtSigning);",
                      "pm.test('Total is calculated', () => pm.expect(Number(json.totalAtSigning)).to.be.above(0));")],
        desc="Point 5: works out the total to pay at signing (3 months rent + tax + deposit), paid-until date, next payment date and amount. Nothing is saved."),
    req("New rental (register renter + agreement + first payment)", "POST", "/api/v1/rentals", body={
        "renter": RENTER_INLINE,
        "unitId": "{{unitId}}", "startDate": "{{today}}", "leaseMonths": 12,
        "monthlyRent": 14000, "deposit": 28000, "collectDeposit": True,
        "initialMonths": 3, "billingCycleMonths": 1, "signedOn": "{{today}}",
        "terms": "Negotiated price 14,000 instead of 16,000.",
        "payment": {"amount": "{{totalAtSigning}}", "method": "Bank transfer",
                    "reference": "CBE-{{runId}}", "paidOn": "{{today}}"}},
        events=[tests(
            "pm.collectionVariables.set('leaseId', json.lease.id);",
            "pm.collectionVariables.set('renterId', json.lease.renterId);",
            "if (json.invoices.length) pm.collectionVariables.set('invoiceId', json.invoices[0].id);",
            "if (json.payments.length) pm.collectionVariables.set('paymentId', json.payments[0].id);",
            "pm.test('Lease active', () => pm.expect(json.lease.status).to.eql('ACTIVE'));",
            "pm.test('Fully paid at signing', () => pm.expect(Number(json.balanceDue)).to.eql(0));")],
        desc="""One step for a walk-in renter (point 5):
* registers the renter (or pass `renterId` for an existing one),
* creates and activates the agreement on the unit at the **negotiated** price,
* issues the invoice for the months paid in advance, records the payment and receipt,
* the unit becomes OCCUPIED; monthly invoices and reminders follow automatically.

`payment` is optional (pay later). The amount can be less than the total (partial)."""),
    req("Create renter", "POST", "/api/v1/renters", body={**RENTER_INLINE, "fullName": "Dawit Alemu",
                                                         "phone": "{{renter2Phone}}", "email": "dawit@example.com",
                                                         "idNumber": "ID2-{{runId}}"},
        events=[tests("pm.collectionVariables.set('renter2Id', json.id);")]),
    req("Create company renter", "POST", "/api/v1/renters", body={
        "renterType": "COMPANY", "fullName": "Blue Nile Trading PLC", "phone": "{{companyPhone}}",
        "email": "info@bluenile.example", "tin": "0098765432", "address": "Piassa",
        "emergencyContact": "Manager +251911222333"}, events=[tests("pm.collectionVariables.set('companyRenterId', json.id);")]),
    req("List renters", "GET", "/api/v1/renters", query=[q("q", "Hana"), q("page", "0"), q("size", "20")]),
    req("All renters (drop-down)", "GET", "/api/v1/renters/all"),
    req("Get renter", "GET", "/api/v1/renters/{{renterId}}"),
    req("Update renter", "PUT", "/api/v1/renters/{{renterId}}", body={**RENTER_INLINE, "address": "CMC, Addis Ababa"}),
    req("Give renter a portal login", "PUT", "/api/v1/renters/{{renterId}}/portal-account",
        body={"phone": "{{renterPhone}}", "password": "{{renterPassword}}"},
        desc="The renter signs in with this phone and password to see invoices, agreement and requests."),
    req("Delete renter", "DELETE", "/api/v1/renters/{{companyRenterId}}", desc="Only a renter with no leases or invoices."),
], token="ownerToken")

# ---------------------------------------------------------------- 7. leases

leases_f = folder("7. Leases (agreements)", [
    req("List leases", "GET", "/api/v1/leases", query=[
        q("status", "ACTIVE", desc="DRAFT, ACTIVE, EXPIRED, TERMINATED"), q("renterId", "{{renterId}}"),
        q("buildingId", "{{buildingId}}"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Get lease", "GET", "/api/v1/leases/{{leaseId}}"),
    req("Agreement letter (renter ↔ owner)", "GET", "/api/v1/leases/{{leaseId}}/agreement",
        desc="Point 11: filled-in agreement letter from the owner's template (Settings → Agreement letter)."),
    req("Mark agreement signed", "POST", "/api/v1/leases/{{leaseId}}/sign", body={"signedOn": "{{today}}"}),
    req("Edit active lease (price, end date, terms)", "PUT", "/api/v1/leases/{{leaseId}}", body={
        "unitId": "{{unitId}}", "renterId": "{{renterId}}", "startDate": "{{today}}", "endDate": "{{in1Year}}",
        "monthlyRent": 14500, "deposit": 28000, "billingCycleMonths": 1, "initialMonths": 3,
        "collectDeposit": True, "signedOn": "{{today}}", "terms": "Rent raised to 14,500 by agreement."},
        desc="On an active lease the renter, unit, start date and initial months are locked; the rest can change."),
    req("Create draft lease (classic way)", "POST", "/api/v1/leases", body={
        "unitId": "{{unit2Id}}", "renterId": "{{renter2Id}}", "startDate": "{{today}}", "endDate": "{{in1Year}}",
        "monthlyRent": 8500, "deposit": 17000, "billingCycleMonths": 1, "initialMonths": 2,
        "collectDeposit": True, "terms": "Office 1-01"}, events=[tests("pm.collectionVariables.set('lease2Id', json.id);")]),
    req("Activate lease", "POST", "/api/v1/leases/{{lease2Id}}/activate",
        desc="Issues the first invoice (initial months + deposit) and marks the unit OCCUPIED."),
    req("Renew lease", "POST", "/api/v1/leases/{{lease2Id}}/renew", body={"endDate": "{{in2Years}}", "monthlyRent": 9000},
        events=[tests("pm.collectionVariables.set('renewedLeaseId', json.id);")],
        desc="Creates a draft lease that continues after the current one."),
    req("Delete draft lease", "DELETE", "/api/v1/leases/{{renewedLeaseId}}"),
    req("End agreement (unit becomes vacant)", "POST", "/api/v1/leases/{{lease2Id}}/terminate",
        body={"terminationDate": "{{today}}", "reason": "Renter moved out"},
        events=[tests("pm.test('Terminated', () => pm.expect(json.status).to.eql('TERMINATED'));")],
        desc="Point 5 (second): the unit returns to VACANT at once and unpaid future invoices are cancelled."),
], token="ownerToken")

# ---------------------------------------------------------------- 8. billing

billing_f = folder("8. Invoices & payments", [
    req("List invoices", "GET", "/api/v1/invoices", query=[
        q("status", "ISSUED", desc="ISSUED, PARTIALLY_PAID, PAID, OVERDUE, VOID"), q("renterId", "{{renterId}}"),
        q("leaseId", "{{leaseId}}"), q("buildingId", "{{buildingId}}"), q("from", "{{monthStart}}"), q("to", "{{in30Days}}"),
        q("q", ""), q("page", "0"), q("size", "20")]),
    req("Get invoice", "GET", "/api/v1/invoices/{{invoiceId}}"),
    req("Create manual invoice", "POST", "/api/v1/invoices", body={
        "renterId": "{{renterId}}", "leaseId": "{{leaseId}}", "dueDate": "{{in30Days}}",
        "items": [{"description": "Water bill – shared meter", "amount": 650},
                  {"description": "Generator fuel share", "amount": 400}],
        "applyTax": False, "notes": "Utilities"},
        events=[tests("pm.collectionVariables.set('manualInvoiceId', json.id);",
                      "pm.collectionVariables.set('manualInvoiceTotal', json.total);")]),
    req("Email a payment reminder now", "POST", "/api/v1/invoices/{{manualInvoiceId}}/remind",
        events=[tests(status="pm.response.code < 300 || pm.response.code === 400")],
        desc="Emails the renter a reminder for this invoice now. 400 NO_EMAIL if the renter has no email, EMAIL_OFF if email is not set up."),
    req("Generate due rent invoices now", "POST", "/api/v1/invoices/generate", query=[q("asOf", "{{in45Days}}", False)],
        desc="Normally runs every night. `asOf` lets you preview what would be issued by a date."),
    req("Record payment", "POST", "/api/v1/payments", body={
        "invoiceId": "{{manualInvoiceId}}", "amount": "{{manualInvoiceTotal}}", "method": "Cash",
        "reference": "RCPT-{{runId}}", "paidOn": "{{today}}", "notes": "Paid at office"},
        events=[tests("pm.collectionVariables.set('payment2Id', json.id);",
                      "pm.test('Receipt number', () => pm.expect(json.receiptNumber).to.be.a('string'));")]),
    req("List payments", "GET", "/api/v1/payments", query=[
        q("renterId", "{{renterId}}"), q("from", "{{monthStart}}"), q("to", "{{today}}"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Get payment (receipt)", "GET", "/api/v1/payments/{{payment2Id}}"),
    req("Delete payment (undo)", "DELETE", "/api/v1/payments/{{payment2Id}}", desc="Reverses a wrong payment; the invoice balance goes back up."),
    req("Void invoice", "POST", "/api/v1/invoices/{{manualInvoiceId}}/void", desc="Only an invoice with no payments."),
], token="ownerToken")

# ---------------------------------------------------------------- 8b. alerts (the bell)

alerts_f = folder("8b. Notifications – rent due alerts (the bell)", [
    req("Create a charge due in 3 days", "POST", "/api/v1/invoices", body={
        "renterId": "{{renterId}}", "leaseId": "{{leaseId}}", "dueDate": "{{in3Days}}",
        "items": [{"description": "Water bill", "amount": 350}], "applyTax": False},
        desc="Inside the alert window (5 days by default), so an alert appears."),
    req("Alert summary (bell count)", "GET", "/api/v1/alerts/summary",
        events=[tests("pm.test('At least one open alert', () => pm.expect(json.open).to.be.above(0));")],
        desc="open = needs action (the bell number), unread, rentDue, overdue, leaseEnding. Alerts are rebuilt on every call."),
    req("List alerts", "GET", "/api/v1/alerts",
        query=[q("view", "open", False, desc="open (needs action), done or all"),
               q("type", "", desc="RENT_DUE, RENT_OVERDUE or LEASE_ENDING"), q("page", "0"), q("size", "20")],
        events=[tests("const a = json.content.find(x => x.type === 'RENT_DUE');",
                      "pm.test('A rent due alert', () => pm.expect(a).to.be.an('object'));",
                      "pm.collectionVariables.set('alertId', a.id);",
                      "pm.test('Shows days left', () => pm.expect(a.daysLeft).to.be.a('number'));")]),
    req("Get alert", "GET", "/api/v1/alerts/{{alertId}}"),
    req("Mark alert read", "POST", "/api/v1/alerts/{{alertId}}/read"),
    req("Email draft for the alert", "GET", "/api/v1/alerts/{{alertId}}/email",
        events=[tests("pm.collectionVariables.set('alertSubject', json.subject);",
                      "pm.collectionVariables.set('alertBody', json.body);")],
        desc="The email \"Send email\" will send, filled in from the templates in Settings. emailEnabled tells if email is set up."),
    req("Send email to the renter", "POST", "/api/v1/alerts/{{alertId}}/email",
        body={"to": None, "subject": "{{alertSubject}}", "body": "{{alertBody}}"},
        events=[tests(status="pm.response.code < 300 || pm.response.code === 400")],
        desc="`to` is optional (defaults to the renter's email). The alert becomes EMAILED. 400 NO_EMAIL / EMAIL_OFF / EMAIL_FAILED explain why nothing was sent."),
    req("Leave (dismiss) the alert", "POST", "/api/v1/alerts/{{alertId}}/dismiss",
        desc="Closes the alert without emailing (status DISMISSED). Already-done alerts are left as they are."),
    req("Reopen the alert", "POST", "/api/v1/alerts/{{alertId}}/reopen"),
    req("Mark all read", "POST", "/api/v1/alerts/read-all"),
    req("Rebuild alerts now", "POST", "/api/v1/alerts/refresh",
        desc="Also runs every night with the daily jobs; paid invoices close their alerts automatically (RESOLVED)."),
], token="ownerToken", desc="Point: the owner is told N days before a renter's payment is due, then emails the renter or leaves it. Roles: OWNER, MANAGER, ACCOUNTANT.")

# ---------------------------------------------------------------- 9. bookings

bookings_f = folder("9. Event bookings", [
    req("Price quote for an event", "GET", "/api/v1/bookings/quote", query=[
        q("unitId", "{{eventSpaceId}}", False), q("eventDate", "{{in30Days}}", False),
        q("endDate", "{{in30Days}}"), q("startTime", "09:00"), q("endTime", "18:00"), q("quantity", "1")]),
    req("Book event space (wedding)", "POST", "/api/v1/bookings", body={
        "unitId": "{{eventSpaceId}}",
        "customer": {"renterType": "INDIVIDUAL", "fullName": "Selam & Yonas", "phone": "{{customerPhone}}",
                     "email": "selam@example.com"},
        "eventType": "Wedding", "title": "Selam & Yonas wedding",
        "eventDate": "{{in30Days}}", "endDate": "{{in30Days}}", "startTime": "10:00", "endTime": "22:00",
        "guests": 250, "quantity": 1, "price": 23000, "applyTax": True, "notes": "Negotiated from 25,000",
        "payment": {"amount": 10000, "method": "Telebirr", "reference": "TB-{{runId}}", "paidOn": "{{today}}"}},
        events=[tests("pm.collectionVariables.set('bookingId', json.id);")],
        desc="Point 7: checks the hall is free, issues an invoice and records the advance. Pass `renterId` instead of `customer` for a known customer."),
    req("List bookings", "GET", "/api/v1/bookings", query=[
        q("unitId", "{{eventSpaceId}}"), q("buildingId", "{{buildingId}}"), q("status", "CONFIRMED", desc="CONFIRMED, COMPLETED, CANCELLED"),
        q("from", "{{today}}"), q("to", "{{in45Days}}"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Get booking", "GET", "/api/v1/bookings/{{bookingId}}"),
    req("Update booking", "PUT", "/api/v1/bookings/{{bookingId}}", body={
        "unitId": "{{eventSpaceId}}", "renterId": None,
        "eventType": "Wedding", "title": "Selam & Yonas wedding", "eventDate": "{{in30Days}}", "endDate": "{{in30Days}}",
        "startTime": "11:00", "endTime": "23:00", "guests": 280, "quantity": 1, "price": 23000,
        "applyTax": True, "notes": "More guests"}),
    req("Complete booking", "POST", "/api/v1/bookings/{{bookingId}}/complete"),
    req("Book another (to cancel)", "POST", "/api/v1/bookings", body={
        "unitId": "{{eventSpaceId}}", "renterId": "{{renterId}}", "eventType": "Meeting", "title": "Board meeting",
        "eventDate": "{{in45Days}}", "endDate": "{{in45Days}}", "startTime": "09:00", "endTime": "12:00",
        "guests": 20, "quantity": 1, "price": 8000, "applyTax": False},
        events=[tests("pm.collectionVariables.set('booking2Id', json.id);")]),
    req("Cancel booking", "POST", "/api/v1/bookings/{{booking2Id}}/cancel", body={"reason": "Customer postponed"}),
    req("Delete booking", "DELETE", "/api/v1/bookings/{{booking2Id}}", desc="Only a cancelled booking without payments."),
], token="ownerToken")

# ---------------------------------------------------------------- 10. operations

ops_f = folder("10. Maintenance & expenses", [
    req("Create maintenance request", "POST", "/api/v1/maintenance-requests", body={
        "unitId": "{{unitId}}", "renterId": "{{renterId}}", "title": "Leaking tap",
        "description": "Kitchen tap leaks", "category": "Plumbing", "priority": "HIGH"},
        events=[tests("pm.collectionVariables.set('maintenanceId', json.id);")],
        desc="priority: LOW, MEDIUM, HIGH, URGENT"),
    req("List maintenance requests", "GET", "/api/v1/maintenance-requests", query=[
        q("status", "OPEN", desc="OPEN, IN_PROGRESS, RESOLVED, CLOSED, CANCELLED"), q("priority", "HIGH"),
        q("buildingId", "{{buildingId}}"), q("q", ""), q("page", "0"), q("size", "20")]),
    req("Get maintenance request", "GET", "/api/v1/maintenance-requests/{{maintenanceId}}"),
    req("Resolve maintenance request", "PUT", "/api/v1/maintenance-requests/{{maintenanceId}}", body={
        "status": "RESOLVED", "priority": "HIGH", "assignedToId": None, "cost": 350,
        "resolution": "Replaced washer", "category": "Plumbing"}),
    req("Delete maintenance request", "DELETE", "/api/v1/maintenance-requests/{{maintenanceId}}"),
    req("Upload file (expense receipt, logo)", "POST", "/api/v1/files",
        form=[ffile("file", "Choose an image or PDF")],
        events=[tests("pm.collectionVariables.set('fileId', json.id);")],
        desc="Returns a file id to use as `receiptFileId` (expense) or `logoFileId` (settings). Choose a file before sending."),
    req("Download file", "GET", "/api/v1/files/{{fileId}}"),
    req("Create expense", "POST", "/api/v1/expenses", body={
        "buildingId": "{{buildingId}}", "category": "Cleaning", "amount": 4200, "expenseDate": "{{today}}",
        "vendor": "CleanCo", "description": "Monthly cleaning", "receiptFileId": None},
        events=[tests("pm.collectionVariables.set('expenseId', json.id);")],
        desc="buildingId null = general expense. Set receiptFileId from Upload file to attach a receipt."),
    req("List expenses", "GET", "/api/v1/expenses", query=[
        q("buildingId", "{{buildingId}}"), q("category", "Cleaning"), q("from", "{{monthStart}}"), q("to", "{{today}}"),
        q("q", ""), q("page", "0"), q("size", "20")]),
    req("Update expense", "PUT", "/api/v1/expenses/{{expenseId}}", body={
        "buildingId": "{{buildingId}}", "category": "Cleaning", "amount": 4500, "expenseDate": "{{today}}",
        "vendor": "CleanCo", "description": "Monthly cleaning + windows", "receiptFileId": None}),
    req("Delete expense", "DELETE", "/api/v1/expenses/{{expenseId}}"),
], token="ownerToken")

# ---------------------------------------------------------------- 11. reports

reports_f = folder("11. Dashboard, collection & reports", [
    req("Dashboard", "GET", "/api/v1/dashboard", query=[q("buildingId", "{{buildingId}}", desc="Leave out for all buildings")]),
    req("Monthly collection (paid / not paid)", "GET", "/api/v1/reports/collection", query=[
        q("month", "{{month}}", False, "yyyy-MM"), q("buildingId", "{{buildingId}}"),
        q("status", "UNPAID", desc="PAID, PARTIAL, UNPAID, OVERDUE, NOT_INVOICED")],
        desc="Point 9: every renter for the month – billed, paid, balance and status, with totals."),
    req("Income statement", "GET", "/api/v1/reports/income", query=[q("from", "{{monthStart}}", False), q("to", "{{today}}", False)]),
    req("Arrears", "GET", "/api/v1/reports/arrears"),
    req("Rent roll", "GET", "/api/v1/reports/rent-roll"),
], token="ownerToken")


def export(name, type_, extra, desc=None):
    return req(name, "GET", f"/api/v1/exports/{type_}",
               query=[q("format", "xlsx", False, "xlsx or csv")] + extra,
               events=[tests("pm.test('Is a file', () => pm.expect(pm.response.headers.get('Content-Disposition')).to.include('attachment'));")],
               desc=(desc or "") + "\n\nIn Postman use **Send and Download** to save the file.")


exports_f = folder("12. Exports (Excel / CSV)", [
    export("Units – not rented", "UNITS", [q("status", "NOT_RENTED", False, "RENTED, NOT_RENTED, or empty for all"),
                                          q("buildingId", "{{buildingId}}"), q("kind", "UNIT")], "Point 8."),
    export("Units – rented", "UNITS", [q("status", "RENTED", False), q("buildingId", "{{buildingId}}")]),
    export("Units – by building", "UNITS", [q("buildingId", "{{buildingId}}", False)]),
    export("Leases (rented)", "LEASES", [q("status", "ACTIVE", False), q("buildingId", "{{buildingId}}")]),
    export("Renters", "RENTERS", []),
    export("Invoices", "INVOICES", [q("status", ""), q("buildingId", "{{buildingId}}"), q("from", "{{monthStart}}"), q("to", "{{in30Days}}")]),
    export("Payments", "PAYMENTS", [q("from", "{{monthStart}}"), q("to", "{{today}}")]),
    export("Monthly collection", "COLLECTION", [q("month", "{{month}}", False), q("buildingId", "{{buildingId}}"), q("status", "")]),
    export("Arrears", "ARREARS", [q("buildingId", "{{buildingId}}")]),
    export("Expenses", "EXPENSES", [q("buildingId", "{{buildingId}}"), q("from", "{{monthStart}}"), q("to", "{{today}}")]),
    export("Bookings", "BOOKINGS", [q("buildingId", "{{buildingId}}"), q("status", ""), q("from", "{{today}}"), q("to", "{{in45Days}}")]),
    export("Income statement", "INCOME", [q("from", "{{monthStart}}"), q("to", "{{today}}")]),
    export("Rent roll (CSV)", "RENT_ROLL", [q("buildingId", "{{buildingId}}")]),
], token="ownerToken")
exports_f["item"][-1]["request"]["url"]["query"][0]["value"] = "csv"
exports_f["item"][-1]["request"]["url"]["raw"] = exports_f["item"][-1]["request"]["url"]["raw"].replace("format=xlsx", "format=csv")

# ---------------------------------------------------------------- 13. settings

settings_f = folder("13. Owner settings, drop-down lists & staff", [
    req("Get settings", "GET", "/api/v1/settings"),
    req("Default letter & message wording", "GET", "/api/v1/settings/template-defaults",
        desc="The built-in agreement letter and reminder texts, to restore them."),
    req("Update settings", "PUT", "/api/v1/settings", body={
        "currency": "ETB", "taxRate": 15, "invoicePrefix": "INV-", "receiptPrefix": "RCT-",
        "paymentDueDays": 5, "graceDays": 3, "lateFeeType": "PERCENT", "lateFeeValue": 2,
        "autoGenerateInvoices": True, "leaseExpiryAlertDays": 30, "logoFileId": None,
        "invoiceFooter": "Pay to CBE 1000999888777 – Sunrise Properties",
        "invoiceLeadDays": 5,
        "alertsEnabled": True, "alertDaysBefore": 5, "alertOverdue": True, "alertLeaseEnding": True,
        "emailOwnerAlerts": False,
        "remindersEnabled": False, "reminderDaysBefore": "3,1", "overdueReminderDays": "1,7",
        "reminderEmailSubject": "Rent reminder: {{currency}} {{amount}} due on {{due_date}}",
        "reminderEmailTemplate": None,
        "overdueEmailSubject": "Overdue rent: {{currency}} {{amount}} was due on {{due_date}}",
        "overdueEmailTemplate": None,
        "leaseEndingEmailSubject": "Your lease for {{unit}}, {{building}} ends on {{end_date}}",
        "leaseEndingEmailTemplate": None,
        "leaseAgreementTemplate": None, "agreementPrefix": "AGR-",
        "defaultLeaseMonths": 12, "defaultInitialMonths": 3},
        desc="""Leave a template null to keep the current wording. lateFeeType: NONE, FIXED, PERCENT.

Notifications (email only):
* alertsEnabled / alertDaysBefore (1-60, default 5): the owner gets an alert under the bell this many days before a renter's payment is due.
* alertOverdue, alertLeaseEnding (uses leaseExpiryAlertDays): other alert types.
* emailOwnerAlerts: also email the owner a daily list of new alerts.
* remindersEnabled (default false): email renters automatically on reminderDaysBefore / overdueReminderDays without asking the owner.
* reminderEmail*, overdueEmail*, leaseEndingEmail*: the email the renter gets when the owner clicks Send email on an alert."""),
    req("List drop-down values", "GET", "/api/v1/lookups",
        query=[q("category", "EVENT_TYPE", desc="UNIT_TYPE, EXPENSE_CATEGORY, MAINTENANCE_CATEGORY, PAYMENT_METHOD, ID_TYPE, EVENT_TYPE")]),
    req("Add drop-down value", "POST", "/api/v1/lookups", body={
        "category": "EVENT_TYPE", "label": "Graduation {{runId}}", "code": None, "active": True, "sortOrder": 50},
        events=[tests("pm.collectionVariables.set('lookupId', json.id);")]),
    req("Update drop-down value", "PUT", "/api/v1/lookups/{{lookupId}}", body={
        "category": "EVENT_TYPE", "label": "Graduation party {{runId}}", "code": None, "active": True, "sortOrder": 50}),
    req("Delete drop-down value", "DELETE", "/api/v1/lookups/{{lookupId}}"),
    req("List staff", "GET", "/api/v1/users"),
    req("Add staff (accountant)", "POST", "/api/v1/users", body={
        "phone": "{{staffPhone}}", "fullName": "Sara Accountant", "email": None, "role": "ACCOUNTANT",
        "password": "{{staffPassword}}"}, events=[tests("pm.collectionVariables.set('staffId', json.id);")],
        desc="role: MANAGER, ACCOUNTANT, MAINTENANCE. Staff sign in with phone and password."),
    req("Update staff (role / disable / reset password)", "PUT", "/api/v1/users/{{staffId}}", body={
        "fullName": "Sara Accountant", "phone": "{{staffPhone}}", "email": None, "role": "ACCOUNTANT",
        "active": True, "password": None}),
    req("Owner email log (Emails sent)", "GET", "/api/v1/notifications",
        query=[q("status", "", desc="SENT or FAILED"), q("q", ""), q("page", "0"), q("size", "20")],
        desc="Every email sent to renters, with its status."),
], token="ownerToken")

staff_f = folder("14. Staff login", [
    req("Login as staff", "POST", "/api/v1/auth/login", auth=NOAUTH,
        body={"phone": "{{staffPhone}}", "password": "{{staffPassword}}"},
        events=[tests("pm.collectionVariables.set('staffToken', json.token);")]),
    req("Staff can list invoices", "GET", "/api/v1/invoices", auth=bearer("staffToken")),
    req("Staff cannot change settings (403)", "PUT", "/api/v1/settings", auth=bearer("staffToken"),
        body={"currency": "USD"}, events=[tests(status="pm.response.code === 403 || pm.response.code === 400")],
        desc="An accountant may not change settings."),
])

# ---------------------------------------------------------------- 15. portal

portal_f = folder("15. Renter portal", [
    req("Login as renter", "POST", "/api/v1/auth/login", auth=NOAUTH,
        body={"phone": "{{renterPhone}}", "password": "{{renterPassword}}"},
        events=[tests("pm.collectionVariables.set('renterToken', json.token);",
                      "pm.test('Is RENTER', () => pm.expect(json.me.user.role).to.eql('RENTER'));")]),
    req("Summary (balance, next payment)", "GET", "/api/v1/portal/summary"),
    req("My leases", "GET", "/api/v1/portal/leases"),
    req("My agreement letter", "GET", "/api/v1/portal/leases/{{leaseId}}/agreement"),
    req("My invoices", "GET", "/api/v1/portal/invoices"),
    req("My invoice", "GET", "/api/v1/portal/invoices/{{invoiceId}}"),
    req("My payments", "GET", "/api/v1/portal/payments"),
    req("My maintenance requests", "GET", "/api/v1/portal/maintenance-requests"),
    req("Report a problem", "POST", "/api/v1/portal/maintenance-requests", body={
        "leaseId": "{{leaseId}}", "title": "Door lock broken", "description": "Front door lock is stuck",
        "category": "Carpentry", "priority": "MEDIUM"}),
], token="renterToken")

# ---------------------------------------------------------------- 16. self-service registration

register_f = folder("16. Self-service registration (optional)", [
    req("Register as building owner", "POST", "/api/v1/auth/register", auth=NOAUTH, body={
        "organizationName": "Self Signup {{runId}}", "ownerName": "Meron Tadesse", "phone": "{{selfSignupPhone}}",
        "email": None, "address": "Adama", "password": "Owner@12345", "planId": "{{planId}}",
        "billingPeriodMonths": 1, "acceptTerms": True},
        events=[tests(status="pm.response.code < 300 || pm.response.code === 403")],
        desc="Works only when the system owner turns on `registration.self_service`; otherwise 403. The new owner then pays by uploading a receipt."),
])

collection = {
    "info": {
        "_postman_id": str(uuid.uuid5(uuid.NAMESPACE_URL, "rentease-postman")),
        "name": "RentEase – Building Rental Management API",
        "description": """Full API of the RentEase multi-tenant building rental system (Spring Boot).

**How to use**
1. Import this collection and the *RentEase Local* environment; select the environment.
2. Start the API (`docker compose up` or `java -jar`) – default `http://localhost:8080`.
3. Run folders in order (or the whole collection in the Runner). Each request saves ids/tokens into collection variables for the next ones.
4. Requests with a file field (`receipt`, `file`) need you to choose a file first. In the Runner they are skipped if no file is chosen – the approve/reject requests then need a pending payment id.

**Auth**: login is by phone + password and returns a JWT. Each folder uses the right token: `adminToken` (system owner), `ownerToken` (building owner), `staffToken`, `renterToken`.

**Errors** come back as `{ "status", "code", "message", "fields" }`. While an owner's subscription is not active, the business endpoints return **402** with code `SUBSCRIPTION_INACTIVE`.

Dates are `yyyy-MM-dd`, times `HH:mm`, months `yyyy-MM`. Lists are paged: `page` (from 0) and `size`.""",
        "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    "auth": bearer("ownerToken"),
    "event": [pre(COLLECTION_PRE)],
    "variable": [{"key": k, "value": "", "type": "string"} for k in [
        "runId", "ownerPhone", "staffPhone", "renterPhone", "renter2Phone", "companyPhone", "customerPhone", "selfSignupPhone", "today", "in30Days", "in45Days", "in1Year",
        "in2Years", "monthStart", "month", "adminToken", "ownerToken", "staffToken", "renterToken", "planId",
        "newPlanId", "orgId", "contractId", "draftContractId", "subPaymentId", "extraPaymentId", "buildingId",
        "floorId", "floor2Id", "topFloorId", "extraFloorId", "unitId", "unit2Id", "floorUnitId", "eventSpaceId",
        "totalAtSigning", "leaseId", "lease2Id", "renewedLeaseId", "renterId", "renter2Id", "companyRenterId",
        "invoiceId", "alertId", "alertSubject", "alertBody", "in3Days", "manualInvoiceId", "manualInvoiceTotal", "paymentId", "payment2Id", "bookingId", "booking2Id",
        "maintenanceId", "fileId", "expenseId", "lookupId", "staffId"]],
    "item": [public, platform_settings, platform_setup, owner_account, platform_review, property_f, renters_f,
             leases_f, billing_f, alerts_f, bookings_f, ops_f, reports_f, exports_f, settings_f, staff_f, portal_f, register_f],
}

environment = {
    "id": str(uuid.uuid5(uuid.NAMESPACE_URL, "rentease-postman-env")),
    "name": "RentEase Local",
    "values": [
        {"key": "baseUrl", "value": "http://localhost:8080", "type": "default", "enabled": True},
        {"key": "adminPhone", "value": "0900000000", "type": "default", "enabled": True},
        {"key": "adminPassword", "value": "Admin@12345", "type": "secret", "enabled": True},
        {"key": "ownerPassword", "value": "Owner@12345", "type": "secret", "enabled": True},
        {"key": "staffPassword", "value": "Staff@12345", "type": "secret", "enabled": True},
        {"key": "renterPassword", "value": "Renter@12345", "type": "secret", "enabled": True},
    ],
    "_postman_variable_scope": "environment",
}

with open(os.path.join(HERE, "RentEase.postman_collection.json"), "w") as f:
    json.dump(collection, f, indent=2, ensure_ascii=False)
with open(os.path.join(HERE, "RentEase.postman_environment.json"), "w") as f:
    json.dump(environment, f, indent=2)

count = sum(len(fl["item"]) for fl in collection["item"])
print(f"{count} requests in {len(collection['item'])} folders")
