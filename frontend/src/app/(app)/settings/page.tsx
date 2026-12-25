"use client";

import { useState } from "react";
import { Plus, Trash2 } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, Loading, PageHeader, Tabs } from "@/components/ui";
import { ApiError, apiDelete, apiPost, apiPut, fileUrl, uploadFile } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import type { Lookup, LookupCategory, OrgSettings } from "@/lib/types";

const BILLING: FieldDef[] = [
  { name: "currency", label: "Currency code", required: true, help: "e.g. ETB, USD, KES" },
  { name: "taxRate", label: "Tax rate (%)", type: "number", required: true, min: 0, step: "0.01", help: "Added to rent invoices. 0 for none." },
  { name: "invoicePrefix", label: "Invoice number prefix", required: true },
  { name: "receiptPrefix", label: "Receipt number prefix", required: true },
  { name: "invoiceLeadDays", label: "Issue the invoice this many days before the period starts", type: "number", min: 0 },
  { name: "paymentDueDays", label: "Payment due (days after the invoice date)", type: "number", required: true, min: 0 },
  { name: "graceDays", label: "Grace period (days after due)", type: "number", required: true, min: 0 },
  { name: "lateFeeType", label: "Late fee", type: "select", required: true, options: [{ value: "NONE", label: "No late fee" }, { value: "FIXED", label: "Fixed amount" }, { value: "PERCENT", label: "Percent of invoice" }] },
  { name: "lateFeeValue", label: "Late fee value", type: "number", required: true, min: 0, step: "0.01" },
  { name: "defaultLeaseMonths", label: "Default lease length (months)", type: "number", min: 1 },
  { name: "defaultInitialMonths", label: "Default months paid at signing", type: "number", min: 1 },
  { name: "autoGenerateInvoices", label: "Issue rent invoices automatically every day", type: "checkbox", full: true },
];

const EMAIL_HELP = "Placeholders: {{renter_name}} {{amount}} {{currency}} {{due_date}} {{invoice_number}} {{period}} {{unit}} {{building}} {{organization}} {{organization_phone}} {{days_overdue}}";

/** In-app alerts for the owner and office staff; from each alert they email the renter or leave it. */
const ALERTS: FieldDef[] = [
  { name: "alertsEnabled", label: "Show alerts under the bell at the top of the page", type: "checkbox", full: true },
  { name: "alertDaysBefore", label: "Alert me this many days before a renter's payment is due", type: "number", min: 1, help: "1 to 60 days. The default is 5." },
  { name: "leaseExpiryAlertDays", label: "Alert me this many days before a lease ends", type: "number", required: true, min: 1 },
  { name: "alertOverdue", label: "Alert me when rent is overdue", type: "checkbox" },
  { name: "alertLeaseEnding", label: "Alert me when a lease is ending", type: "checkbox" },
  { name: "emailOwnerAlerts", label: "Also email me a short list of new alerts each day", type: "checkbox", full: true },
  { name: "remindersEnabled", label: "Email renters automatically (without asking me)", type: "checkbox", full: true },
  { name: "reminderDaysBefore", label: "Automatic emails: days before the due date", placeholder: "3,1", help: "Only when automatic emails are on. Comma separated, e.g. 3,1" },
  { name: "overdueReminderDays", label: "Automatic emails: days after the due date", placeholder: "1,7", help: "e.g. 1,7,14" },
];

const EMAILS: FieldDef[] = [
  { name: "reminderEmailSubject", label: "Rent due soon: subject", full: true, help: EMAIL_HELP },
  { name: "reminderEmailTemplate", label: "Rent due soon: email", type: "textarea" },
  { name: "overdueEmailSubject", label: "Overdue rent: subject", full: true },
  { name: "overdueEmailTemplate", label: "Overdue rent: email", type: "textarea" },
  { name: "leaseEndingEmailSubject", label: "Lease ending: subject", full: true, help: "Also: {{end_date}} {{days_left}}" },
  { name: "leaseEndingEmailTemplate", label: "Lease ending: email", type: "textarea" },
];

const AGREEMENT: FieldDef[] = [
  { name: "agreementPrefix", label: "Agreement number prefix", help: "e.g. AGR gives AGR-00001" },
  { name: "leaseAgreementTemplate", label: "Agreement letter", type: "textarea",
    help: "Placeholders: {{agreement_number}} {{signed_on}} {{organization}} {{organization_address}} {{organization_phone}} {{renter_name}} {{renter_phone}} {{renter_id}} {{renter_address}} {{space}} {{building}} {{building_address}} {{start_date}} {{end_date}} {{duration}} {{monthly_rent}} {{currency}} {{initial_months}} {{initial_rent}} {{initial_total}} {{deposit_clause}} {{billing_cycle}} {{cycle_amount}} {{due_days}} {{terms}}" },
];

const BRANDING: FieldDef[] = [
  { name: "invoiceFooter", label: "Invoice footer", type: "textarea", help: "Bank details, thank-you note, terms…" },
];

const CATEGORIES: { key: LookupCategory; label: string; help: string }[] = [
  { key: "UNIT_TYPE", label: "Unit types", help: "Shown when adding units." },
  { key: "EVENT_TYPE", label: "Event types", help: "Shown when booking event spaces (wedding, meeting…)." },
  { key: "PAYMENT_METHOD", label: "Payment methods", help: "Shown when recording rent payments." },
  { key: "EXPENSE_CATEGORY", label: "Expense categories", help: "Used to group expenses in reports." },
  { key: "MAINTENANCE_CATEGORY", label: "Maintenance categories", help: "Used to sort repair requests." },
  { key: "ID_TYPE", label: "ID types", help: "Identity documents accepted from renters." },
];

const TABS = [
  { key: "billing", label: "Billing" }, { key: "notifications", label: "Notifications" }, { key: "emails", label: "Email wording" }, { key: "agreement", label: "Agreement letter" },
  { key: "branding", label: "Logo & invoice" }, { key: "lists", label: "Drop-down lists" },
];

export default function SettingsPage() {
  const [tab, setTab] = useState("billing");
  return (
    <>
      <PageHeader title="Settings" description="Make the system work the way your business does. Every change applies from now on." />
      <Tabs active={tab} onChange={setTab} tabs={TABS} />
      <div className="mt-4">
        {tab === "billing" && <SettingsForm fields={BILLING} />}
        {tab === "notifications" && <SettingsForm fields={ALERTS}
          note="You get an alert under the bell when a renter's payment is near, when rent is late and when a lease is ending. Open the alert to email the renter or leave it. Notifications are by email only; the system owner sets up the email server." />}
        {tab === "emails" && <SettingsForm fields={EMAILS} templates
          note="The email the renter receives when you click Send email on an alert. You can still change the text before each email is sent. Every email is listed under Emails sent." />}
        {tab === "agreement" && <SettingsForm fields={AGREEMENT} templates note="This text becomes the printable agreement for each rental. Edit it freely; the placeholders are filled in for each renter." />}
        {tab === "branding" && <Branding />}
        {tab === "lists" && <Lookups />}
      </div>
    </>
  );
}

function useSave() {
  const auth = useAuth();
  const toast = useToast();
  return async (data: OrgSettings, v: Record<string, unknown>) => {
    await apiPut("/settings", { ...data, ...v });
    toast.success("Settings saved");
    auth.reload();
  };
}

function SettingsForm({ fields, note, templates }: { fields: FieldDef[]; note?: string; templates?: boolean }) {
  const { data, reload } = useApi<OrgSettings>("/settings");
  const { data: defaults } = useApi<Record<string, string>>(templates ? "/settings/template-defaults" : null);
  const owner = useAuth().can("OWNER");
  const save = useSave();
  const [reset, setReset] = useState(0);
  const [initial, setInitial] = useState<OrgSettings>();
  if (!data) return <Loading />;
  const shown = initial ?? data;
  const restorable = templates && defaults ? fields.filter((f) => defaults[f.name] !== undefined) : [];
  return (
    <div className="card max-w-4xl p-6">
      {note && <p className="mb-4 text-sm text-zinc-500">{note}</p>}
      {!owner && <p className="mb-4 text-sm text-zinc-500">Only the owner can change these settings.</p>}
      <DynamicForm key={reset} fields={fields.map((f) => ({ ...f, disabled: !owner }))} initial={shown as unknown as Record<string, unknown>}
        submitLabel="Save" onSubmit={async (v) => { await save(data, v); setInitial(undefined); reload(); }} />
      {owner && restorable.length > 0 && (
        <div className="mt-4 border-t border-zinc-200 pt-4 dark:border-zinc-800">
          <button className="btn-ghost text-sm" onClick={() => {
            const next = { ...data } as unknown as Record<string, unknown>;
            restorable.forEach((f) => { next[f.name] = defaults![f.name]; });
            setInitial(next as unknown as OrgSettings); setReset((n) => n + 1);
          }}>Restore the default wording (then Save)</button>
        </div>
      )}
    </div>
  );
}

function Branding() {
  const { data, reload } = useApi<OrgSettings>("/settings");
  const auth = useAuth();
  const toast = useToast();
  const save = useSave();
  const [logoBusy, setLogoBusy] = useState(false);
  if (!data) return <Loading />;
  const owner = auth.can("OWNER");
  return (
    <div className="grid max-w-4xl gap-6 lg:grid-cols-3">
      <div className="card p-6 lg:col-span-2">
        <DynamicForm fields={BRANDING.map((f) => ({ ...f, disabled: !owner }))} initial={data as unknown as Record<string, unknown>} submitLabel="Save"
          onSubmit={async (v) => { await save(data, v); reload(); }} />
      </div>
      <div className="card h-fit p-6">
        <h3 className="mb-1 font-semibold">Logo</h3>
        <p className="mb-4 text-sm text-zinc-500">Printed on invoices and agreements. PNG or JPG.</p>
        {data.logoFileId
          // eslint-disable-next-line @next/next/no-img-element
          ? <img src={fileUrl(data.logoFileId)} alt="Logo" className="mb-4 max-h-24 rounded border border-zinc-200 bg-white p-2 dark:border-zinc-700" />
          : <div className="mb-4 rounded border border-dashed border-zinc-300 p-6 text-center text-sm text-zinc-500 dark:border-zinc-700">No logo</div>}
        {owner && (
          <div className="flex flex-wrap gap-2">
            <label className="btn-secondary cursor-pointer">
              {logoBusy ? "Uploading…" : "Upload logo"}
              <input type="file" accept="image/png,image/jpeg,image/webp" className="hidden" disabled={logoBusy} onChange={async (e) => {
                const f = e.target.files?.[0];
                if (!f) return;
                setLogoBusy(true);
                try { const up = await uploadFile(f); await save(data, { logoFileId: up.id }); reload(); }
                catch (err) { toast.error(err instanceof ApiError ? err.message : "Upload failed"); }
                finally { setLogoBusy(false); }
              }} />
            </label>
            {data.logoFileId && <button className="btn-ghost" onClick={async () => { await save(data, { logoFileId: null }); reload(); }}>Remove</button>}
          </div>
        )}
      </div>
    </div>
  );
}

function Lookups() {
  const [cat, setCat] = useState<LookupCategory>("UNIT_TYPE");
  const { data, reload } = useApi<Lookup[]>("/lookups", { category: cat });
  const toast = useToast();
  const [label, setLabel] = useState("");
  const run = async (fn: () => Promise<unknown>, ok?: string) => {
    try { await fn(); if (ok) toast.success(ok); reload(); }
    catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
  };
  const meta = CATEGORIES.find((c) => c.key === cat)!;
  return (
    <div className="grid gap-6 lg:grid-cols-4">
      <nav className="card h-fit p-2">
        {CATEGORIES.map((c) => (
          <button key={c.key} onClick={() => setCat(c.key)} className={`block w-full rounded-lg px-3 py-2 text-left text-sm ${c.key === cat ? "bg-brand-gradient text-white" : "hover:bg-zinc-100 dark:hover:bg-zinc-800"}`}>{c.label}</button>
        ))}
      </nav>
      <div className="card p-6 lg:col-span-3">
        <h3 className="font-semibold">{meta.label}</h3>
        <p className="mb-4 text-sm text-zinc-500">{meta.help} Turn off a value to hide it without losing history.</p>
        <form className="mb-4 flex gap-2" onSubmit={(e) => {
          e.preventDefault();
          if (!label.trim()) return;
          run(async () => { await apiPost("/lookups", { category: cat, label: label.trim(), sortOrder: (data?.length ?? 0) + 1 }); setLabel(""); }, "Added");
        }}>
          <input className="input" placeholder={`New ${meta.label.toLowerCase().replace(/s$/, "")}`} value={label} onChange={(e) => setLabel(e.target.value)} />
          <button className="btn-primary shrink-0"><Plus className="h-4 w-4" /> Add</button>
        </form>
        {!data ? <Loading /> : (
          <ul className="divide-y divide-zinc-100 dark:divide-zinc-800" data-testid="lookup-list">
            {data.map((l) => (
              <li key={l.id} className="flex items-center gap-3 py-2">
                <input className="input flex-1" defaultValue={l.label} onBlur={(e) => {
                  const v = e.target.value.trim();
                  if (v && v !== l.label) run(() => apiPut(`/lookups/${l.id}`, { ...l, label: v }), "Renamed");
                }} />
                <label className="flex items-center gap-2 text-sm">
                  <input type="checkbox" checked={l.active} onChange={(e) => run(() => apiPut(`/lookups/${l.id}`, { ...l, active: e.target.checked }))} /> Active
                </label>
                <ConfirmButton label={<Trash2 className="h-4 w-4" aria-label="Delete" />} className="btn-ghost" danger confirm={`Delete "${l.label}"?`} onConfirm={() => run(() => apiDelete(`/lookups/${l.id}`), "Deleted")} />
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
