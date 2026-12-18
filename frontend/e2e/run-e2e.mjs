// End-to-end walkthrough of RentEase in a real browser.
//
// Needs the API (default http://localhost:8080) and the Next.js app (default http://localhost:3000) running,
// with the default system-owner account. Run with:  npm run test:e2e
// Screenshots go to e2e/screenshots/.
import { createRequire } from "node:module";
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const { chromium } = require("playwright");

const BASE = process.env.APP_URL ?? "http://localhost:3000";
const ADMIN_PHONE = process.env.ADMIN_PHONE ?? "0900000000";
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD ?? "Admin@12345";
const HERE = dirname(fileURLToPath(import.meta.url));
const SHOTS = join(HERE, "screenshots");
mkdirSync(SHOTS, { recursive: true });

const run = Date.now().toString(36);
const owner = { org: `Sunrise Towers ${run}`, name: "Abebe Kebede", phone: `091${String(Date.now()).slice(-7)}`, password: "Owner@12345" };
const renter = { name: "Hana Tesfaye", phone: `092${String(Date.now()).slice(-7)}`, password: "Renter@12345" };
const accountant = { name: "Sara Alemu", phone: `093${String(Date.now()).slice(-7)}`, password: "Acct@123456" };

// A small PNG used as the uploaded payment receipt.
const receiptPath = join(SHOTS, "receipt.png");
writeFileSync(receiptPath, Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64"));

const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1360, height: 900 } });
const page = await context.newPage();
const problems = [];
page.on("pageerror", (e) => problems.push(`page error: ${e.message}`));
page.on("console", (m) => {
  // Expected 4xx responses (e.g. the 402 while unpaid) are logged by the browser as failed loads; ignore those.
  if (m.type() === "error" && !/Failed to load resource/.test(m.text())) problems.push(`console: ${m.text()}`);
});

let passed = 0;
let n = 0;
async function step(name, fn) {
  n += 1;
  const label = `${String(n).padStart(2, "0")}. ${name}`;
  try {
    await fn();
    passed += 1;
    console.log(`  ✓ ${label}`);
  } catch (e) {
    console.log(`  ✗ ${label}\n      ${String(e.message).split("\n").slice(0, 6).join("\n      ")}`);
    await page.screenshot({ path: join(SHOTS, `FAILED-${n}.png`), fullPage: true }).catch(() => {});
    await browser.close();
    process.exit(1);
  }
}
const shot = (name) => page.screenshot({ path: join(SHOTS, `${name}.png`), fullPage: true });
const dialog = () => page.getByRole("dialog").last();
const field = (name, scope = page) => scope.locator(`#f-${name}`);
async function selectFirst(locator) {
  await locator.locator("option").nth(1).waitFor({ state: "attached" });
  const value = await locator.locator("option").nth(1).getAttribute("value");
  await locator.selectOption(value);
}
async function selectByText(locator, text) {
  await locator.locator("option", { hasText: text }).first().waitFor({ state: "attached" });
  await locator.selectOption(await locator.locator("option", { hasText: text }).first().getAttribute("value"));
}
async function toast(text) {
  await page.getByText(text, { exact: false }).first().waitFor({ timeout: 10000 });
}
async function login(phone, password) {
  await page.goto(`${BASE}/login`);
  await page.locator("#phone").fill(phone);
  await page.locator("#password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 15000 });
}
async function logout() {
  await page.getByTestId("logout").click();
  await page.waitForURL(/\/login|\/$/, { timeout: 10000 });
}
async function expectText(text, scope = page) {
  await scope.getByText(text, { exact: false }).first().waitFor({ timeout: 10000 });
}
function assert(cond, msg) { if (!cond) throw new Error(msg); }
async function setTheme(theme) {
  await page.getByTestId(`theme-${theme}`).first().click();
  await page.waitForTimeout(150);
}

console.log(`RentEase end-to-end test against ${BASE}\n`);
const today = new Date().toISOString().slice(0, 10);
let total = "";

console.log("1. Agreement with the system owner");
await step("Public site shows plans; owners cannot sign themselves up", async () => {
  await page.goto(BASE);
  await expectText("Starter");
  assert(await page.getByRole("link", { name: /register your business/i }).count() === 0, "self sign-up should be hidden");
  await page.goto(`${BASE}/register`);
  await expectText("Registration is done by the system owner");
  await shot("01-landing-register-closed");
});
await step("System owner signs in with phone and password", async () => {
  await login(ADMIN_PHONE, ADMIN_PASSWORD);
  await page.waitForURL(/\/platform/);
  await expectText("Overview");
});
await step("System owner turns on SMS (log only) so reminders can be checked", async () => {
  await page.goto(`${BASE}/platform/settings`);
  await page.getByRole("tab", { name: "SMS" }).click();
  await page.getByLabel("Send SMS").check();
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await page.getByLabel("Send test to").fill("0911223344");
  await page.getByRole("button", { name: "Send test" }).click();
  await toast("Recorded only");
  await page.getByRole("tab", { name: "Email" }).click();
  assert(await page.locator("#mail\\.password").getAttribute("type") === "password", "SMTP password must be masked");
});
await step("System owner adds bank and Telebirr accounts and a default fee per extra building", async () => {
  await page.goto(`${BASE}/platform/settings`);
  await page.getByRole("tab", { name: "Payment accounts" }).click();
  await page.getByRole("button", { name: "Add bank account" }).click();
  await page.locator("#acc-provider-0").fill("Commercial Bank of Ethiopia");
  await page.locator("#acc-name-0").fill("RentEase PLC");
  await page.locator("#acc-number-0").fill("1000123456789");
  await page.getByRole("button", { name: /Add Telebirr/ }).click();
  await page.locator("#acc-name-1").fill("RentEase PLC");
  await page.locator("#acc-number-1").fill("0911000111");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await page.getByRole("tab", { name: "Subscription" }).click();
  await page.locator("#subscription\\.default_extra_building_fee").fill("300");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await shot("02-payment-accounts");
});
await step("System owner registers the owner with the agreement only: no receipt or transaction ID", async () => {
  await page.goto(`${BASE}/platform/organizations/new`);
  assert(await page.locator("#f-transactionId").count() === 0, "registration must not ask for a transaction ID");
  await field("organizationName").fill(owner.org);
  await field("ownerName").fill(owner.name);
  await selectByText(field("planId"), "Starter");
  await page.waitForFunction(() => document.querySelector("#f-monthlyFee")?.value === "500");
  await page.waitForFunction(() => document.querySelector("#f-extraBuildingFee")?.value === "300");
  await field("monthlyFee").fill("450"); // negotiated fee for this owner
  await field("billingPeriodMonths").selectOption("4");
  await field("licensedBuildings").fill("1");
  await field("trialDays").fill("0");
  await field("phone").fill(owner.phone);
  await field("password").fill(owner.password);
  await page.getByTestId("period-amount").getByText("ETB 1,800.00").waitFor(); // 450 x 4 months
  await shot("03-register-owner");
  await page.getByRole("button", { name: "Register owner" }).click();
  await page.getByTestId("registered").waitFor();
  await expectText("waiting for the first payment");
  await page.getByRole("link", { name: /Open owner/ }).click();
  await page.waitForURL(/\/platform\/organizations\/[0-9a-f-]{36}$/);
  await expectText("Every 4 months");
});
await step("The agreement is shared with the owner and lists where to pay", async () => {
  await page.getByRole("tab", { name: "Contract" }).click();
  await page.getByTestId("share-agreement").click();
  await toast("Agreement shared");
  await page.getByRole("link", { name: /^C-\d{4}-/ }).first().click();
  await page.getByTestId("letter").waitFor();
  await expectText(owner.org);
  await expectText("Commercial Bank of Ethiopia");
  await expectText("Telebirr");
  await shot("04-platform-agreement");
  await logout();
});

console.log("2. Building owner: agreement, payment and buildings");
await step("Owner signs in, sees where to pay and accepts the agreement online", async () => {
  await login(owner.phone, owner.password);
  await page.waitForURL(/\/subscription/);
  await page.getByTestId("pay-accounts").getByText("1000123456789").waitFor();
  await page.getByTestId("pay-accounts").getByText("0911000111").waitFor();
  await page.getByTestId("agreed-monthly").getByText("ETB 450.00").waitFor();
  await page.getByTestId("accept-agreement").click();
  await toast("Agreement accepted");
  await page.getByTestId("accept-agreement").waitFor({ state: "detached" });
});
await step("Owner pays the first 4 months and uploads the receipt with the transaction ID", async () => {
  await page.locator("#months").selectOption("4");
  await page.getByTestId("amount-due").getByText("ETB 1,800.00").waitFor();
  await page.locator("#transactionId").fill(`FT${run}A`);
  await page.locator("#receipt").setInputFiles(receiptPath);
  await shot("05-owner-subscription");
  await page.getByRole("button", { name: "Submit payment" }).click();
  await toast("Payment submitted");
  await logout();
});
await step("System owner approves the payment; the owner continues working", async () => {
  await login(ADMIN_PHONE, ADMIN_PASSWORD);
  await page.goto(`${BASE}/platform/payments`);
  await page.getByRole("row", { name: new RegExp(owner.org) }).first().click();
  await dialog().getByRole("button", { name: "Approve" }).click();
  await toast("is now active");
  await logout();
});
await step("Owner signs in, sees no renewal warning and the logout is at the top right", async () => {
  await login(owner.phone, owner.password);
  await page.waitForURL(/\/dashboard/);
  await page.getByTestId("dashboard-stats").waitFor();
  await page.getByTestId("occupancy-chart").waitFor();
  assert(await page.getByTestId("subscription-banner").count() === 0, "no warning while 4 months are paid");
  const box = await page.getByTestId("logout").boundingBox();
  assert(box && box.y < 70 && box.x > 1000, `sign out should be top right, got ${JSON.stringify(box)}`);
  await page.getByRole("button", { name: "Account menu" }).click();
  await page.getByRole("menuitem", { name: "Sign out" }).waitFor();
  await page.keyboard.press("Escape");
  await page.goto(`${BASE}/subscription`);
  await expectText("ETB 1,800.00 every 4 months");
  await expectText("0 of 1 used");
});
await step("Owner adds a building with 3 floors; floors are created automatically", async () => {
  await page.goto(`${BASE}/buildings`);
  await page.getByRole("button", { name: "Add building" }).click();
  await field("name", dialog()).fill("Block A");
  await field("city", dialog()).fill("Addis Ababa");
  await field("floors", dialog()).fill("3");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await page.waitForURL(/\/buildings\/[0-9a-f-]{36}$/);
  for (const f of ["Ground floor", "Floor 1", "Floor 2"]) await expectText(f);
});
await step("Owner adds units 101-103 on Floor 1 in one go", async () => {
  await page.getByTestId("floor-1").getByRole("button", { name: "Many units" }).click();
  await field("prefix", dialog()).fill("1");
  await field("from", dialog()).fill("1");
  await field("to", dialog()).fill("3");
  await field("monthlyRent", dialog()).fill("5000");
  await field("deposit", dialog()).fill("5000");
  await dialog().getByRole("button", { name: "Create units" }).click();
  await toast("3 units created");
  for (const u of ["101", "102", "103"]) await page.getByTestId("floor-1").getByText(u, { exact: true }).waitFor();
});
await step("Floor 2 is offered as a whole floor with its own price", async () => {
  await page.getByTestId("floor-2").getByRole("button", { name: "Unit", exact: true }).click();
  await field("kind", dialog()).selectOption("WHOLE_FLOOR");
  await field("unitNumber", dialog()).fill("Floor 2 (whole)");
  await field("monthlyRent", dialog()).fill("30000");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Saved");
  await page.getByTestId("floor-2").getByText("Floor 2 (whole)").waitFor();
});
await step("Ground floor hall is an event space priced per event", async () => {
  await page.getByTestId("floor-0").getByRole("button", { name: "Unit", exact: true }).click();
  await field("kind", dialog()).selectOption("EVENT_SPACE");
  await field("unitNumber", dialog()).fill("Main hall");
  await field("eventPrice", dialog()).fill("20000");
  await field("eventPriceUnit", dialog()).selectOption("EVENT");
  await field("capacity", dialog()).fill("300");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Saved");
  await page.getByTestId("floor-0").getByText("Main hall").waitFor();
  await shot("06-building-floors");
});
await step("A unit's fields can be edited (rent and area)", async () => {
  await page.getByTestId("floor-1").getByRole("button", { name: /^103/ }).click();
  await field("monthlyRent", dialog()).fill("5200");
  await field("areaSqm", dialog()).fill("48");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Saved");
  await page.getByTestId("floor-1").getByText("ETB 5,200.00 / month").waitFor();
});
await step("A second building is blocked until it is paid for", async () => {
  await page.goto(`${BASE}/buildings`);
  await page.getByRole("button", { name: "Add building" }).click();
  await field("name", dialog()).fill("Block B");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await expectText("building", dialog());
  await dialog().getByRole("alert").waitFor();
  await dialog().getByRole("button", { name: "Cancel" }).click();
});
await step("Owner pays for one extra building with receipt and transaction ID", async () => {
  await page.goto(`${BASE}/subscription`);
  await page.getByRole("tab", { name: "Add buildings" }).click();
  await page.waitForFunction(() => /ETB [1-9]/.test(document.querySelector('[data-testid="amount-due"]')?.textContent ?? ""));
  await page.locator("#transactionId").fill(`FT${run}B`);
  await page.locator("#receipt").setInputFiles(receiptPath);
  await page.getByRole("button", { name: "Submit payment" }).click();
  await toast("Payment submitted");
  await logout();
});
await step("System owner approves the extra-building payment", async () => {
  await login(ADMIN_PHONE, ADMIN_PASSWORD);
  await page.goto(`${BASE}/platform/payments`);
  await page.getByRole("row", { name: new RegExp(`${owner.org}.*extra building`) }).first().click();
  await dialog().getByRole("button", { name: "Approve" }).click();
  await toast("is now active");
  await logout();
});
await step("Owner can now add the second building", async () => {
  await login(owner.phone, owner.password);
  await page.goto(`${BASE}/buildings`);
  await page.getByRole("button", { name: "Add building" }).click();
  await field("name", dialog()).fill("Block B");
  await field("floors", dialog()).fill("1");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await page.waitForURL(/\/buildings\/[0-9a-f-]{36}$/);
  await expectText("Ground floor");
});

console.log("3. Renting a unit");
await step("New rental: renter, unit, negotiated price, 3 months paid in advance, deposit", async () => {
  await page.goto(`${BASE}/rentals/new`);
  await field("fullName").fill(renter.name);
  await field("phone").fill(renter.phone);
  await selectByText(field("buildingId"), "Block A");
  await selectByText(field("floorId"), "Floor 1");
  await selectByText(field("unitId"), "101");
  await page.waitForFunction(() => document.querySelector("#f-monthlyRent")?.value === "5000");
  await field("monthlyRent").fill("4500");
  await field("deposit").fill("4500");
  await field("initialMonths").fill("3");
  await field("method").selectOption("Cash");
  await field("reference").fill("CASH-001");
  // 3 x 4,500 rent + 4,500 deposit = 18,000
  await page.getByTestId("total-at-signing").getByText("ETB 18,000.00").waitFor();
  await page.waitForFunction(() => document.querySelector("#f-amount")?.value === "18000");
  await shot("07-new-rental");
  await page.getByTestId("save-rental").click();
  await page.getByTestId("rental-done").waitFor();
  await page.getByTestId("balance-due").getByText("ETB 0.00").waitFor();
});
await step("The agreement letter is generated and printable", async () => {
  await page.getByRole("link", { name: "Print agreement" }).click();
  await page.getByTestId("letter").waitFor();
  await expectText(renter.name);
  await expectText("AGR-00001");
  await expectText("4,500.00");
  await shot("08-lease-agreement");
});
await step("Lease shows 3 months prepaid and the next payment date", async () => {
  await page.getByRole("link", { name: "Back to lease" }).click();
  await expectText("Paid at signing");
  await expectText("3 months");
  const next = new Date(); next.setMonth(next.getMonth() + 3);
  await expectText(next.toLocaleDateString("en-GB", { day: "2-digit", month: "short", year: "numeric" }));
});
await step("An active lease can be edited (agreed rent changed)", async () => {
  await page.getByRole("button", { name: "Edit" }).click();
  await field("monthlyRent", dialog()).fill("4800");
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Saved");
  await expectText("ETB 4,800.00");
});
await step("Unit 101 now shows as rented; the whole floor and 102 are still free", async () => {
  await page.goto(`${BASE}/units?status=OCCUPIED`);
  await page.getByRole("row", { name: /101.*Block A/ }).waitFor();
  assert(await page.getByRole("row", { name: /102/ }).count() === 0, "102 should not be rented");
});

console.log("4. Event spaces");
await step("Wedding booked in the main hall at a negotiated price with an advance", async () => {
  await page.goto(`${BASE}/bookings`);
  await page.getByRole("button", { name: "Book an event" }).click();
  await selectFirst(field("unitId", dialog()));
  await field("eventType", dialog()).selectOption("Wedding");
  await field("title", dialog()).fill("Hana & Dawit wedding");
  const d = new Date(); d.setDate(d.getDate() + 20);
  await field("eventDate", dialog()).fill(d.toISOString().slice(0, 10));
  await page.waitForFunction(() => document.querySelector("#f-price")?.value === "20000");
  await field("price", dialog()).fill("18000");
  await field("customerName", dialog()).fill("Dawit Bekele");
  await field("customerPhone", dialog()).fill(`094${String(Date.now()).slice(-7)}`);
  await dialog().getByLabel(/paid now/).check();
  await field("amount", dialog()).fill("5000");
  await field("method", dialog()).selectOption("Cash");
  await dialog().getByRole("button", { name: "Book" }).click();
  await toast("Event booked");
  await page.getByRole("row", { name: /Hana & Dawit wedding.*ETB 18,000\.00.*ETB 13,000\.00/ }).waitFor();
  await shot("09-bookings");
});
await step("The same hall cannot be double-booked on that day", async () => {
  await page.getByRole("button", { name: "Book an event" }).click();
  await selectFirst(field("unitId", dialog()));
  await field("title", dialog()).fill("Clash test");
  const d = new Date(); d.setDate(d.getDate() + 20);
  await field("eventDate", dialog()).fill(d.toISOString().slice(0, 10));
  await field("customerName", dialog()).fill("Someone");
  await field("customerPhone", dialog()).fill(`095${String(Date.now()).slice(-7)}`);
  await page.waitForFunction(() => document.querySelector("#f-price")?.value !== "");
  await dialog().getByRole("button", { name: "Book" }).click();
  await dialog().getByRole("alert").waitFor();
  await dialog().getByRole("button", { name: "Cancel" }).click();
});

console.log("5. Money, reminders and reports");
await step("Monthly collection shows the renter as paid this month", async () => {
  await page.goto(`${BASE}/collection`);
  await page.getByRole("row", { name: new RegExp(`${renter.name}.*Paid`) }).waitFor();
  await shot("10-collection");
});
await step("Owner turns on SMS reminders and edits the wording", async () => {
  await page.goto(`${BASE}/settings`);
  await page.getByRole("tab", { name: "Reminders" }).click();
  await field("remindersEnabled").check();
  await field("remindBySms").check();
  await field("reminderDaysBefore").fill("3, 1");
  await field("reminderSmsTemplate").fill("Hi {{renter_name}}, {{currency}} {{amount}} is due on {{due_date}}. Thank you.");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await page.reload();
  await page.getByRole("tab", { name: "Reminders" }).click();
  assert(await field("reminderDaysBefore").inputValue() === "3,1", "days list should be cleaned to 3,1");
});
await step("A reminder is sent for an open invoice and appears in the log", async () => {
  await page.goto(`${BASE}/invoices`);
  await page.getByRole("button", { name: "New invoice" }).click();
  await selectByText(dialog().locator("#inv-renter"), renter.name);
  await dialog().getByPlaceholder(/description/i).first().fill("Water bill");
  await dialog().getByPlaceholder(/amount/i).first().fill("350");
  await dialog().getByRole("button", { name: /save|create/i }).click();
  await page.waitForURL(/\/invoices\/[0-9a-f-]{36}$/);
  await page.getByRole("button", { name: "Send reminder" }).click();
  await dialog().getByRole("button", { name: "Confirm" }).click();
  await toast("Reminder sent");
  await page.goto(`${BASE}/notifications`);
  await page.getByRole("row", { name: /SMS.*Rent reminder/ }).first().waitFor();
});
await step("Reports only download: rented units (Excel) and units not rented (CSV) for Block A", async () => {
  await page.goto(`${BASE}/reports`);
  await page.getByTestId("export-center").waitFor();
  assert(await page.locator(".recharts-wrapper").count() === 0, "reports page should have no charts");
  await page.getByTestId("report-units").click();
  await selectByText(page.locator("#f-building"), "Block A");
  const [x] = await Promise.all([page.waitForEvent("download"), page.getByTestId("dl-Rented units").click()]);
  assert(x.suggestedFilename().endsWith(".xlsx"), `xlsx expected, got ${x.suggestedFilename()}`);
  await page.locator("#f-status").selectOption("NOT_RENTED");
  await page.getByRole("radio", { name: "CSV" }).click();
  await page.getByTestId("filter-summary").getByText("Block A · Not rented").waitFor();
  const [c] = await Promise.all([page.waitForEvent("download"), page.getByTestId("download-report").click()]);
  const csv = (await (await import("node:fs/promises")).readFile(await c.path(), "utf8"));
  assert(csv.includes("102") && csv.includes("Floor 2 (whole)") && !/\b101\b/.test(csv), "CSV should list 102 and the whole floor but not 101");
  await shot("12-reports-export");
});
await step("Reports: not paid this month and the monthly collection as Excel", async () => {
  const [u] = await Promise.all([page.waitForEvent("download"), page.getByTestId("dl-Not paid this month").click()]);
  assert(/^collection-unpaid.*\.xlsx$/.test(u.suggestedFilename()), u.suggestedFilename());
  await page.getByTestId("report-collection").click();
  await page.getByRole("radio", { name: "Excel" }).click();
  const [x] = await Promise.all([page.waitForEvent("download"), page.getByTestId("download-report").click()]);
  assert(/^collection.*\.xlsx$/.test(x.suggestedFilename()), x.suggestedFilename());
});

console.log("6. Staff and renter portal");
await step("Owner adds an accountant who signs in by phone; the owner row is not editable", async () => {
  await page.goto(`${BASE}/users`);
  await page.getByRole("row", { name: new RegExp(owner.name) }).click();
  await page.waitForTimeout(300);
  assert(await page.getByRole("dialog").count() === 0, "owner row should not open an editor");
  await page.getByRole("button", { name: "Add staff" }).click();
  await field("fullName", dialog()).fill(accountant.name);
  await field("phone", dialog()).fill(accountant.phone);
  await field("role", dialog()).selectOption("ACCOUNTANT");
  await field("password", dialog()).fill(accountant.password);
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Saved");
});
await step("Owner gives the renter portal access (login defaults to their phone)", async () => {
  await page.goto(`${BASE}/renters`);
  await page.getByRole("row", { name: new RegExp(renter.name) }).click();
  await page.getByRole("button", { name: /portal access/i }).click();
  await field("password", dialog()).fill(renter.password);
  await dialog().getByRole("button", { name: "Save", exact: true }).click();
  await toast("Portal access saved");
  await logout();
});
await step("Accountant sees money pages but not settings or staff", async () => {
  await login(accountant.phone, accountant.password);
  await expectText("Monthly collection");
  assert(await page.getByRole("link", { name: "Settings" }).count() === 0, "no settings link");
  await page.goto(`${BASE}/settings`);
  await page.waitForURL(/\/dashboard/);
  await logout();
});
await step("Renter signs in by phone and opens their agreement", async () => {
  await login(renter.phone, renter.password);
  await page.waitForURL(/\/portal/);
  await page.getByTestId("portal-summary").waitFor();
  await page.getByRole("link", { name: "Agreement" }).click();
  await page.getByTestId("letter").waitFor();
  await expectText("AGR-00001");
  await logout();
});

console.log("7. Ending an agreement and renewal warning");
await step("Owner ends the agreement; the unit becomes not rented", async () => {
  await login(owner.phone, owner.password);
  await page.goto(`${BASE}/leases`);
  await page.getByRole("row", { name: new RegExp(renter.name) }).click();
  await page.getByRole("button", { name: "End agreement" }).click();
  await dialog().getByRole("button", { name: "End agreement" }).click();
  await toast("Lease terminated");
  await page.goto(`${BASE}/units?status=VACANT`);
  await page.getByRole("row", { name: /101.*Block A/ }).waitFor();
});
await step("Light and dark mode both work and are remembered", async () => {
  await page.goto(`${BASE}/dashboard`);
  await page.getByTestId("dashboard-stats").waitFor();
  await shot("13-dashboard-light");
  await setTheme("dark");
  assert(await page.evaluate(() => document.documentElement.classList.contains("dark")), "dark class expected");
  await page.reload();
  await page.getByTestId("dashboard-stats").waitFor();
  assert(await page.evaluate(() => document.documentElement.classList.contains("dark")), "dark mode should persist");
  await shot("14-dashboard-dark");
  await page.goto(`${BASE}/rentals/new`);
  await expectText("Summary");
  await shot("15-new-rental-dark");
  await setTheme("light");
  await logout();
});
await step("Renewal warning appears only when the end date is near (system owner shortens it)", async () => {
  await login(ADMIN_PHONE, ADMIN_PASSWORD);
  await page.goto(`${BASE}/platform/organizations`);
  await page.getByRole("row", { name: new RegExp(owner.org) }).click();
  const soon = new Date(); soon.setDate(soon.getDate() + 5);
  await page.getByLabel("New end date").fill(soon.toISOString().slice(0, 10));
  await page.getByRole("button", { name: "Extend" }).click();
  await toast("Subscription extended");
  await logout();
  await login(owner.phone, owner.password);
  await page.getByTestId("subscription-banner").getByText(/days? left/).waitFor();
  await shot("16-renewal-warning");
  await logout();
});
void today; void total;

await browser.close();
if (problems.length) {
  console.log(`\nBrowser errors (${problems.length}):\n  ${[...new Set(problems)].join("\n  ")}`);
  process.exit(1);
}
console.log(`\nAll ${passed} steps passed. Screenshots: ${SHOTS}`);
