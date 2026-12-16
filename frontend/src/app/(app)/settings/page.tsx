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

const FIELDS: FieldDef[] = [
  { name: "currency", label: "Currency code", required: true, help: "e.g. ETB, USD, KES" },
  { name: "taxRate", label: "Tax rate (%)", type: "number", required: true, min: 0, step: "0.01", help: "Added to rent invoices. 0 for none." },
  { name: "invoicePrefix", label: "Invoice number prefix", required: true },
  { name: "receiptPrefix", label: "Receipt number prefix", required: true },
  { name: "paymentDueDays", label: "Payment due (days after issue)", type: "number", required: true, min: 0 },
  { name: "graceDays", label: "Grace period (days after due)", type: "number", required: true, min: 0 },
  { name: "lateFeeType", label: "Late fee", type: "select", required: true, options: [{ value: "NONE", label: "No late fee" }, { value: "FIXED", label: "Fixed amount" }, { value: "PERCENT", label: "Percent of invoice" }] },
  { name: "lateFeeValue", label: "Late fee value", type: "number", required: true, min: 0, step: "0.01" },
  { name: "autoGenerateInvoices", label: "Issue rent invoices automatically every day", type: "checkbox", full: true },
  { name: "leaseExpiryAlertDays", label: "Warn about leases ending within (days)", type: "number", required: true, min: 1 },
  { name: "primaryColor", label: "Brand colour", type: "color", required: true },
  { name: "invoiceFooter", label: "Invoice footer", type: "textarea", help: "Bank details, thank-you note, terms…" },
];

const CATEGORIES: { key: LookupCategory; label: string; help: string }[] = [
  { key: "UNIT_TYPE", label: "Unit types", help: "Shown when adding units." },
  { key: "PAYMENT_METHOD", label: "Payment methods", help: "Shown when recording rent payments." },
  { key: "EXPENSE_CATEGORY", label: "Expense categories", help: "Used to group expenses in reports." },
  { key: "MAINTENANCE_CATEGORY", label: "Maintenance categories", help: "Used to sort repair requests." },
  { key: "ID_TYPE", label: "ID types", help: "Identity documents accepted from renters." },
];

export default function SettingsPage() {
  const [tab, setTab] = useState("general");
  return (
    <>
      <PageHeader title="Settings" description="Make the system work the way your business does." />
      <Tabs active={tab} onChange={setTab} tabs={[{ key: "general", label: "Billing & branding" }, { key: "lists", label: "Drop-down lists" }]} />
      <div className="mt-4">{tab === "general" ? <GeneralSettings /> : <Lookups />}</div>
    </>
  );
}

function GeneralSettings() {
  const { data, reload } = useApi<OrgSettings>("/settings");
  const auth = useAuth();
  const toast = useToast();
  const [logoBusy, setLogoBusy] = useState(false);
  if (!data) return <Loading />;
  const owner = auth.can("OWNER");
  const save = async (v: Record<string, unknown>) => {
    await apiPut("/settings", v);
    toast.success("Settings saved");
    reload();
    auth.reload();
  };
  return (
    <div className="grid gap-6 lg:grid-cols-3">
      <div className="card p-6 lg:col-span-2">
        {!owner && <p className="mb-4 text-sm text-amber-600">Only the owner can change these settings.</p>}
        <DynamicForm fields={FIELDS.map((f) => ({ ...f, disabled: !owner }))} initial={data as unknown as Record<string, unknown>} submitLabel="Save settings" onSubmit={save} />
      </div>
      <div className="card h-fit p-6">
        <h3 className="mb-1 font-semibold">Logo</h3>
        <p className="mb-4 text-sm text-slate-500">Printed on invoices. PNG or JPG.</p>
        {data.logoFileId
          // eslint-disable-next-line @next/next/no-img-element
          ? <img src={fileUrl(data.logoFileId)} alt="Logo" className="mb-4 max-h-24 rounded border border-slate-200 bg-white p-2 dark:border-slate-700" />
          : <div className="mb-4 rounded border border-dashed border-slate-300 p-6 text-center text-sm text-slate-500 dark:border-slate-700">No logo</div>}
        {owner && (
          <div className="flex flex-wrap gap-2">
            <label className="btn-secondary cursor-pointer">
              {logoBusy ? "Uploading…" : "Upload logo"}
              <input type="file" accept="image/png,image/jpeg,image/webp" className="hidden" disabled={logoBusy} onChange={async (e) => {
                const f = e.target.files?.[0];
                if (!f) return;
                setLogoBusy(true);
                try { const up = await uploadFile(f); await save({ ...data, logoFileId: up.id }); }
                catch (err) { toast.error(err instanceof ApiError ? err.message : "Upload failed"); }
                finally { setLogoBusy(false); }
              }} />
            </label>
            {data.logoFileId && <button className="btn-ghost text-red-600" onClick={() => save({ ...data, logoFileId: null })}>Remove</button>}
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
          <button key={c.key} onClick={() => setCat(c.key)} className={`block w-full rounded-md px-3 py-2 text-left text-sm ${c.key === cat ? "bg-brand text-brand-fg" : "hover:bg-slate-100 dark:hover:bg-slate-800"}`}>{c.label}</button>
        ))}
      </nav>
      <div className="card p-6 lg:col-span-3">
        <h3 className="font-semibold">{meta.label}</h3>
        <p className="mb-4 text-sm text-slate-500">{meta.help} Turn off a value to hide it without losing history.</p>
        <form className="mb-4 flex gap-2" onSubmit={(e) => {
          e.preventDefault();
          if (!label.trim()) return;
          run(async () => { await apiPost("/lookups", { category: cat, label: label.trim(), sortOrder: (data?.length ?? 0) + 1 }); setLabel(""); }, "Added");
        }}>
          <input className="input" placeholder={`New ${meta.label.toLowerCase().replace(/s$/, "")}`} value={label} onChange={(e) => setLabel(e.target.value)} />
          <button className="btn-primary shrink-0"><Plus className="h-4 w-4" /> Add</button>
        </form>
        {!data ? <Loading /> : (
          <ul className="divide-y divide-slate-100 dark:divide-slate-800" data-testid="lookup-list">
            {data.map((l) => (
              <li key={l.id} className="flex items-center gap-3 py-2">
                <input className="input flex-1" defaultValue={l.label} onBlur={(e) => {
                  const v = e.target.value.trim();
                  if (v && v !== l.label) run(() => apiPut(`/lookups/${l.id}`, { ...l, label: v }), "Renamed");
                }} />
                <label className="flex items-center gap-2 text-sm">
                  <input type="checkbox" checked={l.active} onChange={(e) => run(() => apiPut(`/lookups/${l.id}`, { ...l, active: e.target.checked }))} /> Active
                </label>
                <ConfirmButton label={<Trash2 className="h-4 w-4" aria-label="Delete" />} className="btn-ghost text-red-600" danger confirm={`Delete "${l.label}"?`} onConfirm={() => run(() => apiDelete(`/lookups/${l.id}`), "Deleted")} />
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
