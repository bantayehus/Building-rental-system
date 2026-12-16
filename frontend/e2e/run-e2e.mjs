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
const ADMIN_EMAIL = process.env.ADMIN_EMAIL ?? "admin@rentease.local";
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD ?? "Admin@12345";
const HERE = dirname(fileURLToPath(import.meta.url));
const SHOTS = join(HERE, "screenshots");
mkdirSync(SHOTS, { recursive: true });

const run = Date.now().toString(36);
const owner = { org: `Sunrise Towers ${run}`, name: "Abebe Kebede", email: `owner-${run}@example.com`, password: "Owner@12345", phone: "+251911000001" };
const renter = { name: "Hana Tesfaye", phone: "+251911000002", email: `renter-${run}@example.com`, password: "Renter@12345" };
const accountant = { name: "Sara Alemu", email: `acct-${run}@example.com`, password: "Acct@123456" };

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
async function toast(text) {
  await page.getByText(text, { exact: false }).first().waitFor({ timeout: 10000 });
}
async function login(email, password) {
  await page.goto(`${BASE}/login`);
  await page.locator("#email").fill(email);
  await page.locator("#password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 15000 });
}
async function logout() {
  await page.getByRole("button", { name: /sign out/i }).click();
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

console.log("Public site and sign-up");
await step("Landing page shows the subscription plans", async () => {
  await page.goto(BASE);
  await expectText("Starter");
  await expectText("Growth");
  await shot("01-landing-light");
});
await step("Building owner registers an organization", async () => {
  await page.goto(`${BASE}/register`);
  await field("organizationName").fill(owner.org);
  await field("ownerName").fill(owner.name);
  await field("phone").fill(owner.phone);
  await field("email").fill(owner.email);
  await field("password").fill(owner.password);
  await field("address").fill("Bole Road, Addis Ababa");
  await selectFirst(field("planId"));
  await page.getByRole("button", { name: "Create account" }).click();
  await page.waitForURL(/\/subscription/, { timeout: 15000 });
});

console.log("Subscription is required before the owner can operate");
await step("Unpaid organization is held on the subscription page", async () => {
  await expectText("PENDING PAYMENT".toLowerCase());
  await page.goto(`${BASE}/buildings`);
  await page.waitForURL(/\/subscription/, { timeout: 10000 });
  await shot("02-subscription-required");
});
await step("Owner uploads a receipt with a wrong transaction ID", async () => {
  await page.locator("#months").selectOption("3");
  await page.getByTestId("amount-due").filter({ hasText: "1,500.00" }).waitFor(); // Starter 500 × 3
  await page.locator("#transactionId").fill(`WRONG-${run}`);
  await page.locator("#payerName").fill(owner.name);
  await page.locator("#receipt").setInputFiles(receiptPath);
  await page.getByRole("button", { name: "Submit payment" }).click();
  await toast("Payment submitted");
  await expectText("pending approval");
});
await step("Owner still cannot use the system while the payment is pending", async () => {
  await page.goto(`${BASE}/dashboard`);
  await page.waitForURL(/\/subscription/, { timeout: 10000 });
  await logout();
});

console.log("System owner reviews payments");
await step("System owner signs in to the platform console", async () => {
  await login(ADMIN_EMAIL, ADMIN_PASSWORD);
  await page.waitForURL(/\/platform/);
  await expectText("Overview");
});
await step("System owner rejects the payment with a reason", async () => {
  await page.goto(`${BASE}/platform/payments`);
  await page.getByRole("row", { name: new RegExp(`WRONG-${run}`) }).click();
  await expectText(`WRONG-${run}`, dialog());
  await dialog().getByRole("img", { name: /Receipt/ }).waitFor();
  await shot("03-admin-review-receipt");
  await dialog().getByRole("button", { name: "Reject" }).click();
  await expectText("reason", dialog()); // a reason is required
  await dialog().locator("#review-note").fill("Transaction ID not found on our statement");
  await dialog().getByRole("button", { name: "Reject" }).click();
  await toast("Payment rejected");
  await logout();
});
await step("Owner sees the rejection reason and pays again", async () => {
  await login(owner.email, owner.password);
  await page.waitForURL(/\/subscription/);
  await expectText("Transaction ID not found on our statement");
  await page.locator("#months").selectOption("3");
  await page.locator("#transactionId").fill(`FT${run}OK`);
  await page.locator("#receipt").setInputFiles(receiptPath);
  await page.getByRole("button", { name: "Submit payment" }).click();
  await toast("Payment submitted");
  await logout();
});
await step("System owner approves the payment", async () => {
  await login(ADMIN_EMAIL, ADMIN_PASSWORD);
  await page.goto(`${BASE}/platform/payments`);
  await page.getByRole("row", { name: new RegExp(`FT${run}OK`) }).click();
  await dialog().getByRole("button", { name: "Approve" }).click();
  await toast("is now active");
});
await step("Organization shows as active in the platform console", async () => {
  await page.goto(`${BASE}/platform/organizations`);
  await page.getByRole("row", { name: new RegExp(owner.org) }).getByText(/active/i).first().waitFor();
  await shot("04-admin-organizations");
  await logout();
});

console.log("Building owner runs the business");
await step("Owner lands on the dashboard once approved", async () => {
  await login(owner.email, owner.password);
  await page.waitForURL(/\/dashboard/);
  await page.getByTestId("dashboard-stats").waitFor();
});
await step("Owner adds a building", async () => {
  await page.goto(`${BASE}/buildings`);
  await page.getByRole("button", { name: "Add building" }).click();
  await field("name", dialog()).fill("Sunrise Block A");
  await field("code", dialog()).fill("SBA");
  await field("city", dialog()).fill("Addis Ababa");
  await field("floors", dialog()).fill("5");
  await dialog().getByRole("button", { name: "Save" }).click();
  await page.waitForURL(/\/buildings\/[0-9a-f-]{36}/);
  await expectText("Sunrise Block A");
});
await step("Owner adds two units from the building page", async () => {
  for (const [no, floor, rent] of [["101", "1", "12000"], ["102", "1", "9000"]]) {
    await page.getByRole("button", { name: "Add unit" }).click();
    await field("unitNumber", dialog()).fill(no);
    await field("floor", dialog()).fill(floor);
    await selectFirst(field("unitType", dialog()));
    await field("monthlyRent", dialog()).fill(rent);
    await field("deposit", dialog()).fill("24000");
    await dialog().getByRole("button", { name: "Save" }).click();
    await toast("Unit saved");
    await page.getByRole("button", { name: new RegExp(`^${no}`) }).waitFor();
  }
  await shot("05-building-units");
});
await step("Owner adds a renter", async () => {
  await page.goto(`${BASE}/renters`);
  await page.getByRole("button", { name: "Add renter" }).click();
  await field("fullName", dialog()).fill(renter.name);
  await field("phone", dialog()).fill(renter.phone);
  await field("email", dialog()).fill(renter.email);
  await selectFirst(field("idType", dialog()));
  await field("idNumber", dialog()).fill("ID-778899");
  await dialog().getByRole("button", { name: "Save" }).click();
  await page.waitForURL(/\/renters\/[0-9a-f-]{36}/);
  await expectText(renter.name);
});
await step("Owner gives the renter portal access", async () => {
  await page.getByRole("button", { name: "Give portal access" }).click();
  await field("password", dialog()).fill(renter.password);
  await dialog().getByRole("button", { name: "Save" }).click();
  await toast("Portal access saved");
  await expectText(renter.email);
});
await step("Owner creates a lease for unit 101 (draft)", async () => {
  await page.getByRole("button", { name: "New lease" }).click();
  const unit = field("unitId", dialog());
  await unit.locator("option", { hasText: "/ 101" }).waitFor({ state: "attached" });
  await unit.selectOption({ label: (await unit.locator("option", { hasText: "/ 101" }).textContent()).trim() });
  await field("monthlyRent", dialog()).fill("12000");
  await field("deposit", dialog()).fill("24000");
  await dialog().getByRole("button", { name: "Save" }).click();
  await page.waitForURL(/\/leases\/[0-9a-f-]{36}/);
  await expectText("draft");
});
await step("Activating the lease occupies the unit and issues the first invoice", async () => {
  await page.getByRole("button", { name: "Activate" }).click();
  await dialog().getByRole("button", { name: "Confirm" }).click();
  await toast("Lease activated");
  await page.getByRole("row", { name: /INV-/ }).first().waitFor();
  await shot("06-lease-active");
});
await step("Owner records a full payment against the invoice", async () => {
  await page.getByRole("row", { name: /INV-/ }).first().click();
  await page.waitForURL(/\/invoices\/[0-9a-f-]{36}/);
  await page.getByTestId("invoice-document").waitFor();
  await page.getByRole("button", { name: "Record payment" }).click();
  await field("reference", dialog()).fill(`BANK-${run}`);
  await dialog().getByRole("button", { name: "Record payment" }).click();
  await toast("Payment recorded");
  await page.getByTestId("invoice-status").getByText(/^paid$/i).waitFor();
  await shot("07-invoice-paid");
});
await step("Payment appears in the payments list with a receipt number", async () => {
  await page.goto(`${BASE}/payments`);
  await page.getByRole("row", { name: new RegExp(`BANK-${run}`) }).getByText(/RCT-/).waitFor();
});
await step("Owner raises a manual invoice for utilities", async () => {
  await page.goto(`${BASE}/invoices`);
  await page.getByRole("button", { name: "New invoice" }).click();
  const d = dialog();
  await selectFirst(d.locator("select").first());
  await d.getByPlaceholder("Description").fill("Water bill – March");
  await d.getByPlaceholder("Amount").fill("450");
  await d.getByRole("button", { name: "Create invoice" }).click();
  await toast("created");
  await page.waitForURL(/\/invoices\/[0-9a-f-]{36}/);
  await expectText("Water bill – March");
});
await step("Owner records an expense with a receipt", async () => {
  await page.goto(`${BASE}/expenses`);
  await page.getByRole("button", { name: "Add expense" }).click();
  await selectFirst(field("category", dialog()));
  await field("amount", dialog()).fill("3200");
  await field("vendor", dialog()).fill("Abay Cleaning");
  await dialog().locator('input[type="file"]').setInputFiles(receiptPath);
  await dialog().getByRole("button", { name: "Save" }).click();
  await toast("Expense saved");
  await page.getByRole("row", { name: /Abay Cleaning/ }).waitFor();
});
await step("Owner opens and assigns a maintenance request", async () => {
  await page.goto(`${BASE}/maintenance`);
  await page.getByRole("button", { name: "New request" }).click();
  await selectFirst(field("unitId", dialog()));
  await field("title", dialog()).fill("Broken window in lobby");
  await dialog().getByRole("button", { name: "Save" }).click();
  await toast("Request created");
  await page.getByRole("row", { name: /Broken window/ }).click();
  await field("status", dialog()).selectOption("IN_PROGRESS");
  await dialog().getByRole("button", { name: "Update" }).click();
  await toast("Request updated");
  await page.getByRole("row", { name: /Broken window/ }).getByText(/in progress/i).waitFor();
});
await step("Reports show income, arrears and the rent roll", async () => {
  await page.goto(`${BASE}/reports`);
  await page.getByTestId("income-report").waitFor();
  await expectText("Sunrise Block A");
  await page.getByRole("tab", { name: "Arrears" }).click();
  await page.getByTestId("arrears-report").waitFor();
  await expectText("Total outstanding");
  await page.getByRole("tab", { name: "Rent roll" }).click();
  await page.getByTestId("rent-roll").waitFor();
  await expectText(renter.name);
  await shot("08-reports");
});
await step("Dashboard reflects occupancy and collections", async () => {
  await page.goto(`${BASE}/dashboard`);
  await expectText("50%"); // 1 of 2 units occupied
  await expectText("12,000.00");
});

console.log("Configuration");
await step("Owner changes the brand colour and invoice settings", async () => {
  await page.goto(`${BASE}/settings`);
  await field("primaryColor").fill("#16a34a");
  await field("taxRate").fill("15");
  await field("invoiceFooter").fill("Pay to CBE account 1000123456789");
  await page.getByRole("button", { name: "Save settings" }).click();
  await toast("Settings saved");
  await page.waitForFunction(() => getComputedStyle(document.documentElement).getPropertyValue("--brand").trim() === "#16a34a");
});
await step("Owner adds a custom unit type to the drop-down lists", async () => {
  await page.getByRole("tab", { name: "Drop-down lists" }).click();
  await page.getByPlaceholder(/New unit type/i).fill("Rooftop Restaurant");
  await page.getByRole("button", { name: "Add" }).click();
  await toast("Added");
  await page.getByTestId("lookup-list").locator('input[value="Rooftop Restaurant"]').waitFor();
});
await step("Owner adds an accountant to the staff", async () => {
  await page.goto(`${BASE}/users`);
  await page.getByRole("button", { name: "Add staff" }).click();
  await field("fullName", dialog()).fill(accountant.name);
  await field("email", dialog()).fill(accountant.email);
  await field("role", dialog()).selectOption("ACCOUNTANT");
  await field("password", dialog()).fill(accountant.password);
  await dialog().getByRole("button", { name: "Save" }).click();
  await toast("Saved");
  await page.getByRole("row", { name: new RegExp(accountant.email) }).waitFor();
});

console.log("Dark and light mode");
await step("Switching to dark mode changes the whole interface", async () => {
  await page.goto(`${BASE}/dashboard`);
  await page.getByTestId("dashboard-stats").waitFor();
  await setTheme("dark");
  assert(await page.evaluate(() => document.documentElement.classList.contains("dark")), "html should have the dark class");
  const bg = await page.evaluate(() => getComputedStyle(document.body).backgroundColor);
  assert(bg !== "rgb(248, 250, 252)", `body should be dark, got ${bg}`);
  await shot("09-dashboard-dark");
});
await step("Dark mode is remembered after reloading", async () => {
  await page.reload();
  await page.getByTestId("dashboard-stats").waitFor();
  assert(await page.evaluate(() => document.documentElement.classList.contains("dark")), "dark mode should persist");
  await page.goto(`${BASE}/buildings`);
  await expectText("Sunrise Block A");
  await shot("10-buildings-dark");
});
await step("Switching back to light mode", async () => {
  await setTheme("light");
  assert(!(await page.evaluate(() => document.documentElement.classList.contains("dark"))), "html should not have the dark class");
  await page.goto(`${BASE}/dashboard`);
  await page.getByTestId("dashboard-stats").waitFor();
  await shot("11-dashboard-light");
  await logout();
});

console.log("Roles and the renter portal");
await step("Accountant sees finance pages but not settings or staff", async () => {
  await login(accountant.email, accountant.password);
  await page.waitForURL(/\/dashboard/);
  const nav = page.locator("aside");
  await nav.getByRole("link", { name: "Invoices" }).waitFor();
  assert(await nav.getByRole("link", { name: "Settings" }).count() === 0, "accountant must not see Settings");
  assert(await nav.getByRole("link", { name: "Staff" }).count() === 0, "accountant must not see Staff");
  await logout();
});
await step("Renter signs in to the portal and sees their invoices", async () => {
  await login(renter.email, renter.password);
  await page.waitForURL(/\/portal/);
  await page.getByTestId("portal-summary").waitFor();
  await expectText("450.00"); // the unpaid water bill
  await page.goto(`${BASE}/portal/invoices`);
  await page.getByRole("row", { name: /INV-/ }).first().waitFor();
  await page.goto(`${BASE}/portal/payments`);
  await page.getByRole("row", { name: new RegExp(`BANK-${run}`) }).waitFor();
});
await step("Renter reports a maintenance problem", async () => {
  await page.goto(`${BASE}/portal/maintenance`);
  await page.getByRole("button", { name: "Report a problem" }).click();
  await field("title", dialog()).fill("Kitchen tap is leaking");
  await dialog().getByRole("button", { name: "Send request" }).click();
  await toast("Request sent");
  await page.getByRole("row", { name: /Kitchen tap/ }).waitFor();
  await setTheme("dark");
  await shot("12-portal-dark");
  await setTheme("light");
});
await step("Renter cannot open the owner's console", async () => {
  await page.goto(`${BASE}/buildings`);
  await page.waitForURL(/\/portal/, { timeout: 10000 });
  await logout();
});
await step("Owner sees the renter's request in maintenance", async () => {
  await login(owner.email, owner.password);
  await page.goto(`${BASE}/maintenance`);
  await page.getByRole("row", { name: new RegExp(`Kitchen tap.*${renter.name}`) }).waitFor();
  await logout();
});

await browser.close();
if (problems.length) {
  console.log(`\nBrowser errors (${problems.length}):\n  ${[...new Set(problems)].join("\n  ")}`);
  process.exit(1);
}
console.log(`\nAll ${passed} steps passed. Screenshots: ${SHOTS}`);
