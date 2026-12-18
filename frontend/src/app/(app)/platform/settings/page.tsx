"use client";

import { useEffect, useMemo, useState } from "react";
import { useToast } from "@/components/toast";
import { Building, Plus, Smartphone, Trash2 } from "lucide-react";
import { ErrorBox, Loading, PageHeader, Spinner, Tabs } from "@/components/ui";
import type { PaymentAccount } from "@/lib/types";
import { ApiError, apiPost, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";

interface Setting { key: string; value: string; description?: string; secret: boolean }

const GROUPS: { key: string; label: string; prefixes: string[]; note?: string }[] = [
  { key: "general", label: "General", prefixes: ["system.", "registration.", "phone."] },
  { key: "payment", label: "Payment accounts", prefixes: ["payment."], note: "Your bank and mobile money (e.g. Telebirr) accounts. Building owners see them on their Subscription page and in the agreement letter, and pay the monthly fee there." },
  { key: "subscription", label: "Subscription", prefixes: ["subscription."], note: "Payment instructions and methods are shown to building owners when they pay. The warning appears inside the app only when this many days or fewer are left, however far ahead the owner paid." },
  { key: "contract", label: "Contract", prefixes: ["contract."], note: "The agreement with building owners. Placeholders like {{organization}}, {{monthly_fee}} and {{billing_period}} are filled in for each owner." },
  { key: "email", label: "Email", prefixes: ["mail."], note: "For Gmail: host smtp.gmail.com, port 587, STARTTLS true, your Gmail address as user name and an App Password (Google account → Security → App passwords)." },
  { key: "sms", label: "SMS", prefixes: ["sms."], note: "Use provider LOG to only record messages while testing. For a real gateway, set provider HTTP and fill in the URL, body and API key from your SMS provider." },
];

const LABELS: Record<string, string> = {
  "system.name": "System name", "system.support_email": "Support email", "system.support_phone": "Support phone",
  "registration.self_service": "Owners may register themselves", "phone.country_code": "Country calling code",
  "subscription.trial_days": "Free trial days", "subscription.default_extra_building_fee": "Default monthly fee per additional building",
  "contract.share_sms": "Agreement shared SMS", "contract.share_email_subject": "Agreement shared email subject", "contract.share_email": "Agreement shared email", "subscription.payment_instructions": "Payment instructions",
  "subscription.payment_methods": "Payment methods", "subscription.allowed_months": "Lengths owners can pay for (months)",
  "subscription.warning_days": "Show renewal warning when days left ≤", "subscription.reminder_days": "Send renewal reminders on these days before the end",
  "subscription.reminder_sms": "Renewal reminder SMS", "subscription.reminder_email_subject": "Renewal reminder email subject", "subscription.reminder_email": "Renewal reminder email",
  "contract.required": "Signed contract required before approving payment", "contract.platform_signatory": "Signs for the system owner",
  "contract.title": "Contract title", "contract.template": "Contract text",
  "mail.enabled": "Send emails", "mail.host": "SMTP server", "mail.port": "Port", "mail.username": "User name", "mail.password": "Password",
  "mail.from": "Sender address", "mail.starttls": "Use STARTTLS",
  "sms.enabled": "Send SMS", "sms.provider": "Provider", "sms.url": "Gateway URL", "sms.method": "HTTP method", "sms.content_type": "Content type",
  "sms.body_template": "Request body", "sms.auth_header": "Auth header", "sms.auth_prefix": "Auth prefix", "sms.api_key": "API key", "sms.sender": "Sender name",
  "sms.success_text": "Success text",
};

const BOOL = new Set(["registration.self_service", "contract.required", "mail.enabled", "mail.starttls", "sms.enabled"]);
const LONG = (k: string) => /instructions|template|reminder_sms|reminder_email$|share_sms|share_email$|body_template/.test(k);
const SELECT: Record<string, string[]> = { "sms.provider": ["LOG", "HTTP"], "sms.method": ["POST", "GET"] };

export default function PlatformSettingsPage() {
  const { data, reload } = useApi<Setting[]>("/platform/settings");
  const [values, setValues] = useState<Record<string, string>>({});
  const [tab, setTab] = useState("general");
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  useEffect(() => { if (data) setValues(Object.fromEntries(data.map((s) => [s.key, s.value ?? ""]))); }, [data]);
  const group = GROUPS.find((g) => g.key === tab)!;
  const shown = useMemo(() => (data ?? []).filter((s) => group.prefixes.some((p) => s.key.startsWith(p))), [data, group]);
  if (!data) return <Loading />;
  const set = (k: string, v: string) => setValues((x) => ({ ...x, [k]: v }));
  return (
    <>
      <PageHeader title="System settings" description="Changes take effect immediately for every building owner." />
      <Tabs active={tab} onChange={setTab} tabs={GROUPS.map((g) => ({ key: g.key, label: g.label }))} />
      <div className="grid gap-6 lg:grid-cols-3">
        <form className="card space-y-5 p-5 lg:col-span-2" onSubmit={async (e) => {
          e.preventDefault();
          setBusy(true);
          // Send only this tab's values; a masked secret that was not changed keeps the stored value.
          const body = Object.fromEntries(shown.map((s) => [s.key, values[s.key] ?? ""]));
          try { await apiPut("/platform/settings", body); toast.success("Settings saved"); reload(); }
          catch (err) { toast.error(err instanceof ApiError ? err.message : "Failed"); }
          finally { setBusy(false); }
        }}>
          {group.note && <p className="text-sm text-zinc-500">{group.note}</p>}
          {shown.map((s) => (
            <div key={s.key}>
              {s.key === "payment.accounts" ? (
                <PaymentAccountsEditor value={values[s.key] ?? "[]"} onChange={(x) => set(s.key, x)} />
              ) : BOOL.has(s.key) ? (
                <label className="flex items-center gap-2 text-sm font-medium">
                  <input type="checkbox" className="h-4 w-4 accent-indigo-600" checked={values[s.key] === "true"} onChange={(e) => set(s.key, String(e.target.checked))} />
                  {LABELS[s.key] ?? s.key}
                </label>
              ) : (
                <>
                  <label className="label" htmlFor={s.key}>{LABELS[s.key] ?? s.key}</label>
                  {SELECT[s.key] ? (
                    <select id={s.key} className="input" value={values[s.key] ?? ""} onChange={(e) => set(s.key, e.target.value)}>{SELECT[s.key].map((o) => <option key={o}>{o}</option>)}</select>
                  ) : LONG(s.key) ? (
                    <textarea id={s.key} rows={s.key.includes("template") && s.key.startsWith("contract") ? 14 : 4} className="input font-mono text-xs" value={values[s.key] ?? ""} onChange={(e) => set(s.key, e.target.value)} />
                  ) : (
                    <input id={s.key} type={s.secret ? "password" : "text"} autoComplete="off" className="input" value={values[s.key] ?? ""} onChange={(e) => set(s.key, e.target.value)}
                      onFocus={(e) => s.secret && e.target.select()} />
                  )}
                </>
              )}
              {s.description && s.key !== "payment.accounts" && <p className="mt-1 text-xs text-zinc-500">{s.description}{s.secret ? " · stored securely; type a new value to replace it" : ""}</p>}
            </div>
          ))}
          <div className="flex justify-end"><button className="btn-primary" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Save</button></div>
        </form>
        {(tab === "email" || tab === "sms") && <TestMessage channel={tab === "email" ? "EMAIL" : "SMS"} />}
      </div>
    </>
  );
}

function TestMessage({ channel }: { channel: "EMAIL" | "SMS" }) {
  const toast = useToast();
  const [to, setTo] = useState("");
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  return (
    <div className="card h-fit p-5">
      <h2 className="font-semibold">Send a test {channel === "SMS" ? "SMS" : "email"}</h2>
      <p className="mt-1 text-sm text-zinc-500">Save first, then check the settings work.</p>
      <input className="input mt-3" placeholder={channel === "SMS" ? "0911…" : "you@example.com"} value={to} onChange={(e) => setTo(e.target.value)} aria-label="Send test to" />
      <ErrorBox message={error} />
      <button className="btn-secondary mt-3 w-full" disabled={!to || busy} onClick={async () => {
        setBusy(true); setError(undefined);
        try {
          const r = await apiPost<{ status: string; error?: string }>("/platform/notifications/test", { channel, to });
          if (r?.status === "FAILED") setError(r.error ?? "Sending failed");
          else toast.success(r?.status === "LOGGED" ? "Recorded only (sending is off or provider is LOG)" : "Sent");
        } catch (e) { setError(e instanceof ApiError ? e.message : "Failed"); }
        finally { setBusy(false); }
      }}>Send test</button>
    </div>
  );
}

const EMPTY: PaymentAccount = { type: "BANK", provider: "", accountName: "", accountNumber: "", note: "" };

function parse(json: string): PaymentAccount[] {
  try { const x = JSON.parse(json || "[]"); return Array.isArray(x) ? x : []; } catch { return []; }
}

/** Edits the list of bank and mobile money accounts, stored as JSON in the "payment.accounts" setting. */
function PaymentAccountsEditor({ value, onChange }: { value: string; onChange: (json: string) => void }) {
  const rows = parse(value);
  const save = (next: PaymentAccount[]) => onChange(JSON.stringify(next));
  const update = (i: number, k: keyof PaymentAccount, v: string) => save(rows.map((r, j) => (j === i ? { ...r, [k]: v } : r)));
  return (
    <div className="space-y-3" data-testid="payment-accounts">
      {rows.length === 0 && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800 dark:border-amber-900/60 dark:bg-amber-500/10 dark:text-amber-300">
          No accounts yet. Add at least one so building owners know where to pay.
        </div>
      )}
      {rows.map((r, i) => (
        <div key={i} className="rounded-xl border border-zinc-200 p-4 dark:border-zinc-800">
          <div className="mb-3 flex items-center justify-between">
            <span className="flex items-center gap-2 text-sm font-semibold">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-soft text-brand">{r.type === "BANK" ? <Building className="h-4 w-4" /> : <Smartphone className="h-4 w-4" />}</span>
              Account {i + 1}
            </span>
            <button type="button" className="btn-ghost text-red-600" onClick={() => save(rows.filter((_, j) => j !== i))} aria-label={`Remove account ${i + 1}`}><Trash2 className="h-4 w-4" /></button>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor={`acc-type-${i}`}>Type</label>
              <select id={`acc-type-${i}`} className="input" value={r.type} onChange={(e) => update(i, "type", e.target.value)}>
                <option value="BANK">Bank account</option>
                <option value="MOBILE_MONEY">Mobile money (Telebirr, M-Pesa…)</option>
              </select>
            </div>
            <div>
              <label className="label" htmlFor={`acc-provider-${i}`}>{r.type === "BANK" ? "Bank" : "Provider"}</label>
              <input id={`acc-provider-${i}`} className="input" placeholder={r.type === "BANK" ? "Commercial Bank of Ethiopia" : "Telebirr"} value={r.provider} onChange={(e) => update(i, "provider", e.target.value)} />
            </div>
            <div>
              <label className="label" htmlFor={`acc-name-${i}`}>Account name</label>
              <input id={`acc-name-${i}`} className="input" value={r.accountName ?? ""} onChange={(e) => update(i, "accountName", e.target.value)} />
            </div>
            <div>
              <label className="label" htmlFor={`acc-number-${i}`}>{r.type === "BANK" ? "Account number" : "Phone / merchant number"}</label>
              <input id={`acc-number-${i}`} className="input font-mono" value={r.accountNumber} onChange={(e) => update(i, "accountNumber", e.target.value)} />
            </div>
            <div className="sm:col-span-2">
              <label className="label" htmlFor={`acc-note-${i}`}>Note (optional)</label>
              <input id={`acc-note-${i}`} className="input" placeholder="e.g. Write your business name as the reason" value={r.note ?? ""} onChange={(e) => update(i, "note", e.target.value)} />
            </div>
          </div>
        </div>
      ))}
      <div className="flex flex-wrap gap-2">
        <button type="button" className="btn-secondary" onClick={() => save([...rows, { ...EMPTY }])}><Plus className="h-4 w-4" /> Add bank account</button>
        <button type="button" className="btn-secondary" onClick={() => save([...rows, { ...EMPTY, type: "MOBILE_MONEY", provider: "Telebirr" }])}><Plus className="h-4 w-4" /> Add Telebirr / mobile money</button>
      </div>
    </div>
  );
}
