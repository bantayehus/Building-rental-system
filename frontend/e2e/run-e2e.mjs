// End-to-end walkthrough of RentEase in a real browser.
//
// Needs the API (default http://localhost:8080) and the Next.js app (default http://localhost:3000) running,
// with the default system-owner account. Run with:  npm run test:e2e
// Every step saves a screenshot to e2e/screenshots/ and the results go to e2e/report.html.
// The test starts its own small mail server (port 2525) so the emails the system sends can be checked.
import { createRequire } from "node:module";
import { createServer } from "node:net";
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
const renter = { name: "Hana Tesfaye", phone: `092${String(Date.now()).slice(-7)}`, password: "Renter@12345", email: `hana.${run}@example.test` };
const accountant = { name: "Sara Alemu", phone: `093${String(Date.now()).slice(-7)}`, password: "Acct@123456" };

// A small PNG used as the uploaded payment receipt.
const receiptPath = join(SHOTS, "receipt.png");
writeFileSync(receiptPath, Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64"));

// ---------- A tiny SMTP server that keeps every email it receives ----------
const SMTP_PORT = Number(process.env.E2E_SMTP_PORT ?? 2525);
const inbox = [];
function decodeMail(raw) {
  const [head, ...rest] = raw.split(/\r?\n\r?\n/);
  let body = rest.join("\n\n");
  if (/quoted-printable/i.test(head)) {
    body = body.replace(/=\r?\n/g, "");
    body = Buffer.from(body.replace(/=([0-9A-F]{2})/gi, (_, h) => String.fromCharCode(parseInt(h, 16))), "latin1").toString("utf8");
  } else if (/base64/i.test(head)) body = Buffer.from(body.replace(/\s+/g, ""), "base64").toString("utf8");
  const header = (name) => (head.match(new RegExp(`^${name}:\\s*(.*(?:\\r?\\n[ \\t].*)*)`, "im"))?.[1] ?? "").replace(/\r?\n[ \t]+/g, " ");
  let subject = header("Subject");
  subject = subject.replace(/=\?UTF-8\?([QB])\?([^?]*)\?=/gi, (_, enc, t) => enc.toUpperCase() === "B"
    ? Buffer.from(t, "base64").toString("utf8")
    : Buffer.from(t.replace(/_/g, " ").replace(/=([0-9A-F]{2})/gi, (__, h) => String.fromCharCode(parseInt(h, 16))), "latin1").toString("utf8"));
  return { to: header("To"), subject: subject.replace(/\s+/g, " ").trim(), body };
}
const smtp = createServer((sock) => {
  let buf = "", data = false;
  sock.write("220 e2e-mail ready\r\n");
  sock.on("data", (chunk) => {
    buf += chunk.toString("latin1");
    while (true) {
      if (data) {
        const end = buf.indexOf("\r\n.\r\n");
        if (end < 0) return;
        inbox.push(decodeMail(Buffer.from(buf.slice(0, end), "latin1").toString("latin1")));
        buf = buf.slice(end + 5); data = false;
        sock.write("250 OK queued\r\n");
        continue;
      }
      const i = buf.indexOf("\r\n");
      if (i < 0) return;
      const line = buf.slice(0, i); buf = buf.slice(i + 2);
      const cmd = line.slice(0, 4).toUpperCase();
      if (cmd === "EHLO" || cmd === "HELO") sock.write("250-e2e-mail\r\n250 8BITMIME\r\n");
      else if (cmd === "DATA") { data = true; sock.write("354 End with .\r\n"); }
      else if (cmd === "QUIT") { sock.end("221 Bye\r\n"); return; }
      else sock.write("250 OK\r\n");
    }
  });
  sock.on("error", () => {});
});
await new Promise((res) => smtp.listen(SMTP_PORT, "127.0.0.1", res));
async function waitForMail(pred, what) {
  for (let i = 0; i < 50; i++) {
    const m = inbox.find(pred);
    if (m) return m;
    await new Promise((r) => setTimeout(r, 200));
  }
  throw new Error(`no email received: ${what}`);
}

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
let section = "";
let stepShot = null;
const results = [];
const STEP_PREFIX = () => `step-${String(n).padStart(2, "0")}`;
/** The screenshot for the current step, taken once (before signing out, or at the end of the step). */
/** Whole page, except while a popup is open (then the visible screen, so the popup is in view). */
const fullPage = async () => (await page.getByRole("dialog").count()) === 0;
async function snap() {
  if (stepShot) return;
  await page.waitForTimeout(400); // let fade-in animations finish
  stepShot = `${STEP_PREFIX()}.png`;
  await page.screenshot({ path: join(SHOTS, stepShot), fullPage: await fullPage() });
}
async function step(name, fn) {
  n += 1;
  stepShot = null;
  const label = `${String(n).padStart(2, "0")}. ${name}`;
  const started = Date.now();
  try {
    await fn();
    await snap();
    passed += 1;
    results.push({ n, section, name, ok: true, ms: Date.now() - started, shot: stepShot });
    console.log(`  ✓ ${label}`);
  } catch (e) {
    console.log(`  ✗ ${label}\n      ${String(e.message).split("\n").slice(0, 6).join("\n      ")}`);
    stepShot = `${STEP_PREFIX()}-FAILED.png`;
    await page.screenshot({ path: join(SHOTS, stepShot), fullPage: true }).catch(() => {});
    results.push({ n, section, name, ok: false, ms: Date.now() - started, shot: stepShot, error: String(e.message).split("\n").slice(0, 6).join("\n") });
    writeReport();
    await browser.close();
    smtp.close();
    process.exit(1);
  }
}
function heading(title) { section = title; console.log(title); }
const shot = async (name) => {
  await page.waitForTimeout(400);
  const full = await fullPage();
  await page.screenshot({ path: join(SHOTS, `${name}.png`), fullPage: full });
  if (!stepShot) { stepShot = `${STEP_PREFIX()}.png`; await page.screenshot({ path: join(SHOTS, stepShot), fullPage: full }); }
};
const esc = (t) => String(t).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
/** A self-contained HTML page: one card per step with its result and screenshot. */
function writeReport() {
  const ok = results.filter((r) => r.ok).length;
  const groups = [...new Set(results.map((r) => r.section))];
  const html = `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>RentEase end-to-end test report</title>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
:root{color-scheme:light dark;--bg:#f6f7fb;--card:#fff;--text:#18181b;--muted:#71717a;--line:#e4e4e7;--ok:#059669;--bad:#dc2626;--brand:linear-gradient(135deg,#4f46e5,#7c3aed)}
@media (prefers-color-scheme:dark){:root{--bg:#09090b;--card:#18181b;--text:#fafafa;--muted:#a1a1aa;--line:#27272a}}
*{box-sizing:border-box}body{margin:0;font:15px/1.5 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:var(--bg);color:var(--text)}
header{background:var(--brand);color:#fff;padding:32px 24px}header h1{margin:0 0 4px;font-size:26px}header p{margin:0;opacity:.85}
.sum{display:flex;gap:12px;flex-wrap:wrap;margin-top:16px}.pill{background:rgba(255,255,255,.18);border-radius:999px;padding:6px 14px;font-weight:600}
main{max-width:1200px;margin:0 auto;padding:24px}h2{font-size:18px;margin:28px 0 12px}
.step{background:var(--card);border:1px solid var(--line);border-radius:16px;margin:0 0 16px;overflow:hidden}
.step summary{display:flex;gap:12px;align-items:center;padding:14px 18px;cursor:pointer;list-style:none}
.step summary::-webkit-details-marker{display:none}.n{font-weight:700;color:var(--muted);min-width:28px}
.badge{border-radius:999px;padding:2px 10px;font-size:12px;font-weight:700;color:#fff}.pass{background:var(--ok)}.fail{background:var(--bad)}
.name{flex:1;font-weight:600}.ms{color:var(--muted);font-size:12px}.step img{display:block;width:100%;border-top:1px solid var(--line)}
pre{margin:0;padding:12px 18px;color:var(--bad);white-space:pre-wrap;border-top:1px solid var(--line)}
</style></head><body><header><h1>RentEase end-to-end test report</h1>
<p>Run ${esc(new Date().toLocaleString("en-GB"))} against ${esc(BASE)} · one screenshot per step (click a step to hide or show it)</p>
<div class="sum"><span class="pill">${ok} of ${results.length} steps passed</span><span class="pill">${results.length - ok} failed</span></div></header><main>
${groups.map((g) => `<h2>${esc(g)}</h2>` + results.filter((r) => r.section === g).map((r) => `<details class="step" open><summary><span class="n">${r.n}</span><span class="badge ${r.ok ? "pass" : "fail"}">${r.ok ? "PASS" : "FAIL"}</span><span class="name">${esc(r.name)}</span><span class="ms">${(r.ms / 1000).toFixed(1)} s</span></summary>${r.error ? `<pre>${esc(r.error)}</pre>` : ""}${r.shot ? `<img loading="lazy" src="screenshots/${esc(r.shot)}" alt="Screenshot of step ${r.n}">` : ""}</details>`).join("")).join("")}
</main></body></html>`;
  writeFileSync(join(HERE, "report.html"), html);
  writeFileSync(join(HERE, "results.json"), JSON.stringify(results, null, 2));
}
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
  await snap();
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

heading("1. Agreement with the system owner");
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
await step("System owner sets up email (no SMS any more) and sends a test email", async () => {
  await page.goto(`${BASE}/platform/settings`);
  assert(await page.getByRole("tab", { name: "SMS" }).count() === 0, "there must be no SMS settings");
  await page.getByRole("tab", { name: "Email" }).click();
  await page.locator("#mail\\.host").fill("127.0.0.1");
  await page.locator("#mail\\.port").fill(String(SMTP_PORT));
  await page.locator("#mail\\.username").fill("");
  await page.locator("#mail\\.from").fill("noreply@rentease.test");
  await page.getByLabel("Use STARTTLS").uncheck();
  await page.getByLabel("Send emails").check();
  assert(await page.locator("#mail\\.password").getAttribute("type") === "password", "SMTP password must be masked");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await page.getByLabel("Send test to").fill("owner-test@example.test");
  await page.getByRole("button", { name: "Send test" }).click();
  await toast("Sent");
  const m = await waitForMail((x) => x.to.includes("owner-test@example.test"), "test email");
  assert(/test message/i.test(m.subject), `unexpected subject ${m.subject}`);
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

heading("2. Building owner: agreement, payment and buildings");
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

heading("3. Renting a unit");
await step("New rental: renter, unit, negotiated price, 3 months paid in advance, deposit", async () => {
  await page.goto(`${BASE}/rentals/new`);
  await field("fullName").fill(renter.name);
  await field("phone").fill(renter.phone);
  await field("email").fill(renter.email);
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

heading("4. Event spaces");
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

heading("5. Rent due alerts, emails and reports");
await step("Monthly collection shows the renter as paid this month", async () => {
  await page.goto(`${BASE}/collection`);
  await page.getByRole("row", { name: new RegExp(`${renter.name}.*Paid`) }).waitFor();
  await shot("10-collection");
});
await step("Owner's notification settings: alert 5 days before a payment is due (by email only)", async () => {
  await page.goto(`${BASE}/settings`);
  await page.getByRole("tab", { name: "Notifications" }).click();
  assert(await field("alertDaysBefore").inputValue() === "5", "the default should be 5 days");
  assert(await field("alertsEnabled").isChecked(), "alerts are on by default");
  assert(!(await field("remindersEnabled").isChecked()), "renters are not emailed automatically by default");
  assert(await page.locator("#f-remindBySms").count() === 0, "no SMS option");
  await field("alertDaysBefore").fill("5");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await toast("Settings saved");
  await shot("11a-alert-settings");
  await page.getByRole("tab", { name: "Email wording" }).click();
  await field("reminderEmailSubject").waitFor();
  assert((await field("reminderEmailTemplate").inputValue()).includes("{{renter_name}}"), "default wording shown");
});
await step("Two charges fall due within 5 days: the bell and the dashboard show them", async () => {
  for (const [what, amount, days] of [["Water bill", "350", 3], ["Generator fuel share", "600", 2]]) {
    await page.goto(`${BASE}/invoices`);
    await page.getByRole("button", { name: "New invoice" }).click();
    await selectByText(dialog().locator("#inv-renter"), renter.name);
    await selectFirst(dialog().locator("#inv-lease"));
    const due = new Date(); due.setDate(due.getDate() + days);
    await dialog().locator("#inv-due").fill(due.toISOString().slice(0, 10));
    await dialog().getByPlaceholder(/description/i).first().fill(what);
    await dialog().getByPlaceholder(/amount/i).first().fill(amount);
    await dialog().getByRole("button", { name: /save|create/i }).click();
    await page.waitForURL(/\/invoices\/[0-9a-f-]{36}$/);
  }
  await page.goto(`${BASE}/dashboard`);
  await page.getByTestId("attention-strip").getByText("2 notifications need your attention").waitFor();
  await page.getByTestId("alert-count").getByText("2", { exact: true }).waitFor();
  await page.getByTestId("alert-bell").click();
  await page.getByTestId("alert-list").waitFor();
  assert(await page.getByTestId("alert-item").count() === 2, "two alerts in the bell");
  await page.getByTestId("alert-item").first().getByText("due in 2 days").waitFor();
  await page.getByTestId("alert-item").nth(1).getByText("due in 3 days").waitFor();
  await shot("11-alert-bell");
});
await step("Owner opens the alert: renter, unit, amount and due date, with Send email or Leave", async () => {
  await page.getByTestId("alert-item").nth(1).click();
  const d = page.getByTestId("alert-dialog");
  await d.waitFor();
  await d.getByText(renter.name).first().waitFor();
  await d.getByText("ETB 350.00").first().waitFor();
  await d.getByText("Unit 101, Block A").first().waitFor();
  await d.getByText(renter.email).waitFor();
  await page.getByTestId("alert-email").waitFor();
  await page.getByTestId("alert-leave").waitFor();
  await shot("11b-alert-dialog");
});
await step("Send email: the reminder is filled in from the template, edited and sent to the renter", async () => {
  await page.getByTestId("alert-email").click();
  await page.getByTestId("alert-compose").waitFor();
  await page.waitForFunction(() => document.querySelector("#alert-subject")?.value.startsWith("Rent reminder"));
  assert(await page.locator("#alert-to").inputValue() === renter.email, "to = the renter's email");
  const body = await page.locator("#alert-body").inputValue();
  assert(body.includes(`Dear ${renter.name}`) && body.includes("350.00"), "body filled in from the template");
  await page.locator("#alert-body").fill(body + "\n\nYou can also pay by Telebirr to 0911000111.");
  await shot("11c-alert-compose");
  await page.getByTestId("alert-send").click();
  await toast(`Email sent to ${renter.email}`);
  const m = await waitForMail((x) => x.to.includes(renter.email), "reminder to the renter");
  assert(m.subject.startsWith("Rent reminder: ETB 350.00"), `subject was ${m.subject}`);
  assert(m.body.includes("You can also pay by Telebirr"), "the edited text reached the renter");
  await page.getByTestId("alert-count").getByText("1", { exact: true }).waitFor();
});
await step("Leave: the other alert is closed without emailing", async () => {
  const before = inbox.length;
  await page.goto(`${BASE}/alerts`);
  await page.getByTestId("alerts-table").getByRole("row", { name: /Generator|600\.00/ }).first().click();
  await page.getByTestId("alert-leave").click();
  await toast("Alert closed");
  await page.getByTestId("alerts-table").getByText("No alerts. You're all caught up.").waitFor();
  await page.getByTestId("alert-count").waitFor({ state: "detached" }); // the bell count is gone
  assert(inbox.length === before, "leave must not send an email");
  await page.getByRole("tab", { name: "Done" }).click();
  await page.getByTestId("alerts-table").getByRole("row", { name: /Emailed/ }).waitFor();
  await page.getByTestId("alerts-table").getByRole("row", { name: /Dismissed/ }).waitFor();
  await shot("11d-notifications-done");
});
await step("The email appears under Emails sent (all by email, no SMS)", async () => {
  await page.goto(`${BASE}/notifications`);
  await page.getByRole("row", { name: new RegExp(`${renter.email.replace(/\./g, "\\.")}.*Rent reminder.*Sent`) }).first().waitFor();
  assert(await page.getByText("SMS", { exact: true }).count() === 0, "no SMS anywhere");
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

heading("6. Staff and renter portal");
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

heading("7. Ending an agreement and renewal warning");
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
smtp.close();
writeReport();
if (problems.length) {
  console.log(`\nBrowser errors (${problems.length}):\n  ${[...new Set(problems)].join("\n  ")}`);
  process.exit(1);
}
console.log(`\nAll ${passed} steps passed. Screenshots: ${SHOTS}\nReport: ${join(HERE, "report.html")}`);
