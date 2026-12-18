"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { FileText, Pencil, RefreshCw, Send } from "lucide-react";
import { DynamicForm } from "@/components/form";
import { usePublicSettings } from "@/components/public-shell";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, DetailList, ErrorBox, Loading, Modal, PageHeader, StatCard, StatusBadge, Tabs } from "@/components/ui";
import { api, ApiError, apiGet, apiPatch, apiPost, apiPut, fileUrl } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { date, dateTime, money, today } from "@/lib/format";
import { months as monthsLabel, PERIODS, periodLabel } from "@/lib/options";
import type { Contract, OrganizationDetail, Plan, SubscriptionPayment } from "@/lib/types";

export default function OrganizationDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { data, reload } = useApi<OrganizationDetail>(`/platform/organizations/${id}`);
  const { data: plans } = useApi<Plan[]>("/platform/plans");
  const settings = usePublicSettings();
  const toast = useToast();
  const [tab, setTab] = useState("overview");
  const [modal, setModal] = useState<"terms" | "owner" | "pay" | "sign" | null>(null);
  const [extendTo, setExtendTo] = useState("");
  const [error, setError] = useState<string>();
  if (!data) return <Loading />;
  const o = data.organization;
  const draft = data.contracts.find((c) => c.status === "DRAFT");
  const signed = data.contracts.find((c) => c.status === "SIGNED");
  const methods = (settings["subscription.payment_methods"] ?? "").split(",").map((m) => m.trim()).filter(Boolean);

  const run = async (fn: () => Promise<unknown>, msg: string) => {
    setError(undefined);
    try { await fn(); toast.success(msg); setModal(null); reload(); } catch (e) { setError(e instanceof ApiError ? e.message : "Failed"); toast.error(e instanceof ApiError ? e.message : "Failed"); }
  };

  return (
    <>
      <PageHeader title={o.name} description={[data.owner?.fullName, o.phone, o.email].filter(Boolean).join(" · ")} actions={
        <>
          <button className="btn-secondary" onClick={() => setModal("pay")}>Record payment</button>
          {o.status === "SUSPENDED"
            ? <button className="btn-primary" onClick={() => run(() => apiPatch(`/platform/organizations/${id}/status`, { status: "ACTIVE" }), "Re-activated")}>Re-activate</button>
            : <ConfirmButton label="Suspend" danger className="btn-danger" confirm={`Suspend ${o.name}? They cannot use the system until re-activated.`}
                onConfirm={() => run(() => apiPatch(`/platform/organizations/${id}/status`, { status: "SUSPENDED" }), "Suspended")} />}
        </>
      } />
      <ErrorBox message={error} />
      <div className="mb-6 grid gap-4 sm:grid-cols-4">
        <StatCard label="Status" value={<StatusBadge status={o.status} />} />
        <StatCard label="Paid until" value={o.subscriptionEndsAt ? date(o.subscriptionEndsAt) : "—"} hint={o.daysLeft != null ? `${o.daysLeft} days left` : undefined} />
        <StatCard label="Buildings" value={`${data.buildingsUsed} / ${o.licensedBuildings ?? "∞"}`} hint={`${data.unitsUsed} units`} />
        <StatCard label="Charge" value={money(o.periodCharge, o.currency)} hint={periodLabel(o.billingPeriodMonths)} />
      </div>
      <Tabs active={tab} onChange={setTab} tabs={[{ key: "overview", label: "Terms & owner" }, { key: "contract", label: "Contract" }, { key: "payments", label: `Payments (${data.payments.length})` }]} />

      {tab === "overview" && (
        <div className="grid gap-6 lg:grid-cols-3">
          <div className="card p-5 lg:col-span-2">
            <div className="mb-4 flex items-center justify-between"><h2 className="font-semibold">Agreed terms</h2><button className="btn-ghost" onClick={() => setModal("terms")}><Pencil className="h-4 w-4" /> Edit</button></div>
            <DetailList items={[
              ["Plan", o.plan?.name], ["Monthly fee", money(o.monthlyFee, o.currency)],
              ["Buildings included", o.includedBuildings ?? "Unlimited"], ["Buildings allowed", o.licensedBuildings ?? "Unlimited"],
              ["Fee per extra building", `${money(o.extraBuildingFee, o.currency)} / month`], ["Monthly charge", money(o.monthlyCharge, o.currency)],
              ["Pays", periodLabel(o.billingPeriodMonths)], ["Contract signed", o.contractSignedOn ? date(o.contractSignedOn) : "Not yet"],
              ["Free trial", o.trialEndsOn ? `until ${date(o.trialEndsOn)}` : "—"], ["Special terms", o.specialTerms],
              ["Address", o.address], ["TIN", o.tin], ["Registered", dateTime(o.createdAt)],
            ]} />
          </div>
          <div className="space-y-6">
            <div className="card p-5">
              <div className="mb-4 flex items-center justify-between"><h2 className="font-semibold">Owner login</h2><button className="btn-ghost" onClick={() => setModal("owner")}><Pencil className="h-4 w-4" /> Edit</button></div>
              <DetailList items={[["Name", data.owner?.fullName], ["Phone", data.owner?.phone], ["Email", data.owner?.email], ["Last sign-in", data.owner?.lastLoginAt ? dateTime(data.owner.lastLoginAt) : "Never"]]} />
            </div>
            <div className="card p-5">
              <h2 className="font-semibold">Extend for free</h2>
              <p className="mt-1 text-sm text-zinc-500">Set a new end date, e.g. a complimentary month.</p>
              <input type="date" className="input mt-3" value={extendTo} onChange={(e) => setExtendTo(e.target.value)} aria-label="New end date" />
              <button className="btn-secondary mt-3 w-full" disabled={!extendTo}
                onClick={() => run(() => apiPost(`/platform/organizations/${id}/extend`, { subscriptionEndsOn: extendTo }), "Subscription extended")}>Extend</button>
            </div>
          </div>
        </div>
      )}

      {tab === "contract" && (
        <div className="card">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 px-5 py-4 dark:border-zinc-800">
            <p className="text-sm text-zinc-500">{signed ? `Signed agreement ${signed.contractNumber} on ${date(signed.signedOn)}.` : "No signed agreement yet."} {draft ? `Draft ${draft.contractNumber} is waiting to be signed.` : ""}</p>
            <div className="flex flex-wrap gap-2">
              <button className="btn-secondary" onClick={() => run(() => apiPost(`/platform/organizations/${id}/contracts/generate`, {}), draft ? "Draft refreshed from the current terms" : "New draft prepared")}>
                <RefreshCw className="h-4 w-4" /> {draft ? "Refresh draft from terms" : "Prepare new agreement"}
              </button>
              {data.contracts.length > 0 && (
                <button className="btn-secondary" data-testid="share-agreement" onClick={() => run(() => apiPost(`/platform/organizations/${id}/contracts/share`, {}), "Agreement shared with the owner")}>
                  <Send className="h-4 w-4" /> Share with owner
                </button>
              )}
              {draft && <button className="btn-primary" onClick={() => setModal("sign")}>Mark draft as signed</button>}
            </div>
          </div>
          <DataTable<Contract> rows={data.contracts} empty="No agreements yet" columns={[
            { header: "Number", cell: (c) => <Link className="link" href={`/platform/contracts/${c.id}`}>{c.contractNumber}</Link> },
            { header: "Terms", cell: (c) => `${c.planName ?? ""} · ${money(c.monthlyCharge ?? c.monthlyFee, c.currency)} / month · ${periodLabel(c.billingPeriodMonths).toLowerCase()}` },
            { header: "Buildings", cell: (c) => c.licensedBuildings ?? "Unlimited" },
            { header: "Shared", cell: (c) => (c.sharedAt ? dateTime(c.sharedAt) : "Not yet") },
            { header: "Signed", cell: (c) => (c.signedOn ? `${date(c.signedOn)}${c.acceptedOnline ? " (accepted online)" : ""}` : "—") },
            { header: "Status", cell: (c) => <StatusBadge status={c.status} /> },
            { header: "", cell: (c) => <Link className="btn-ghost text-xs" href={`/platform/contracts/${c.id}`}><FileText className="h-3.5 w-3.5" /> {c.status === "DRAFT" ? "Edit / print" : "Print"}</Link> },
          ]} />
        </div>
      )}

      {tab === "payments" && (
        <div className="card">
          <DataTable<SubscriptionPayment> rows={data.payments} empty="No payments yet" columns={[
            { header: "Date", cell: (p) => dateTime(p.createdAt) },
            { header: "For", cell: (p) => (p.kind === "EXTRA_BUILDINGS" ? `${p.extraBuildings} extra building(s)` : monthsLabel(p.months)) },
            { header: "Amount", cell: (p) => money(p.amount, p.currency) },
            { header: "Transaction ID", cell: (p) => <span className="font-mono text-xs">{p.transactionId}</span> },
            { header: "Receipt", cell: (p) => p.receiptFileId ? <a href={fileUrl(p.receiptFileId)} target="_blank" rel="noreferrer" className="link">View</a> : p.recordedByAdmin ? "Recorded by you" : "—" },
            { header: "Status", cell: (p) => <StatusBadge status={p.status} /> },
            { header: "Covers", cell: (p) => (p.periodEnd ? `until ${date(p.periodEnd)}` : p.reviewNote ?? "—") },
          ]} />
        </div>
      )}

      <Modal open={modal === "terms"} onClose={() => setModal(null)} title="Edit agreed terms" wide>
        {modal === "terms" && (
          <>
            <p className="mb-4 text-sm text-zinc-500">New terms apply to the next payments. Refresh the draft agreement afterwards so the contract matches.</p>
            <DynamicForm fields={[
              { name: "name", label: "Business name", required: true },
              { name: "email", label: "Email", type: "email" },
              { name: "address", label: "Address" },
              { name: "tin", label: "TIN" },
              { name: "planId", label: "Plan", type: "select", required: true, options: (plans ?? []).map((p) => ({ value: p.id, label: p.name })) },
              { name: "monthlyFee", label: "Monthly fee", type: "number", min: 0 },
              { name: "billingPeriodMonths", label: "Pays", type: "select", required: true, options: PERIODS },
              { name: "extraBuildingFee", label: "Fee per extra building (monthly)", type: "number", min: 0 },
              { name: "includedBuildings", label: "Buildings included", type: "number", min: 1 },
              { name: "licensedBuildings", label: "Buildings allowed", type: "number", min: 1 },
              { name: "unlimitedBuildings", label: "Unlimited buildings", type: "checkbox" },
              { name: "specialTerms", label: "Special terms", type: "textarea" },
            ]} initial={{ name: o.name, email: o.email, address: o.address, tin: o.tin, planId: o.plan?.id, monthlyFee: o.monthlyFee, billingPeriodMonths: String(o.billingPeriodMonths),
              extraBuildingFee: o.extraBuildingFee, includedBuildings: o.includedBuildings, licensedBuildings: o.licensedBuildings, unlimitedBuildings: o.licensedBuildings == null, specialTerms: o.specialTerms }}
              onCancel={() => setModal(null)}
              onSubmit={async (v) => { await apiPut(`/platform/organizations/${id}/terms`, { ...v, billingPeriodMonths: Number(v.billingPeriodMonths) }); toast.success("Terms saved"); setModal(null); reload(); }} />
          </>
        )}
      </Modal>
      <Modal open={modal === "owner"} onClose={() => setModal(null)} title="Owner login">
        {modal === "owner" && (
          <DynamicForm fields={[
            { name: "fullName", label: "Full name", required: true, full: true },
            { name: "phone", label: "Phone (login)", type: "tel", required: true },
            { name: "email", label: "Email", type: "email" },
            { name: "password", label: "New password", type: "password", help: "Leave empty to keep the current password", full: true },
          ]} initial={{ fullName: data.owner?.fullName, phone: data.owner?.phone, email: data.owner?.email }} onCancel={() => setModal(null)}
            onSubmit={async (v) => { await apiPut(`/platform/organizations/${id}/owner`, v); toast.success("Owner saved"); setModal(null); reload(); }} />
        )}
      </Modal>
      <Modal open={modal === "sign"} onClose={() => setModal(null)} title="Agreement signed">
        {modal === "sign" && (
          <DynamicForm fields={[
            { name: "signedOn", label: "Signed on", type: "date", required: true },
            { name: "ownerSignatory", label: "Signed by (owner)", help: "Empty = the owner's name" },
            { name: "platformSignatory", label: "Signed by (system owner)", full: true, help: "Empty = the default signatory in settings" },
          ]} initial={{ signedOn: today() }} onCancel={() => setModal(null)}
            onSubmit={async (v) => { await apiPost(`/platform/organizations/${id}/contracts/sign`, v); toast.success("Agreement signed"); setModal(null); reload(); }} />
        )}
      </Modal>
      <Modal open={modal === "pay"} onClose={() => setModal(null)} title="Record a payment" wide>
        {modal === "pay" && <RecordPayment orgId={id} period={o.billingPeriodMonths} methods={methods} onDone={() => { setModal(null); reload(); }} />}
      </Modal>
    </>
  );
}

/** A payment the owner made directly to the system owner (cash, bank). It is approved straight away. */
function RecordPayment({ orgId, period, methods, onDone }: { orgId: string; period: number; methods: string[]; onDone: () => void }) {
  const toast = useToast();
  const [kind, setKind] = useState("SUBSCRIPTION");
  const [months, setMonths] = useState(period);
  const [extra, setExtra] = useState(1);
  const [quote, setQuote] = useState<{ amount: number; currency: string }>();
  const [form, setForm] = useState({ transactionId: "", paymentMethod: methods[0] ?? "", payerName: "", paymentDate: today(), note: "" });
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    let live = true;
    apiGet<{ amount: number; currency: string }>(`/platform/organizations/${orgId}/quote`, kind === "SUBSCRIPTION" ? { kind, months } : { kind, extraBuildings: extra })
      .then((q) => live && setQuote(q)).catch((e) => { if (live) { setQuote(undefined); setError(e instanceof ApiError ? e.message : undefined); } });
    return () => { live = false; };
  }, [orgId, kind, months, extra]);
  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(undefined); setBusy(true);
    const fd = new FormData();
    fd.set("kind", kind);
    if (kind === "SUBSCRIPTION") fd.set("months", String(months)); else fd.set("extraBuildings", String(extra));
    Object.entries(form).forEach(([k, v]) => v && fd.set(k, v));
    if (file) fd.set("receipt", file);
    try { await api(`/platform/organizations/${orgId}/payments`, { method: "POST", body: fd }); toast.success("Payment recorded and approved"); onDone(); }
    catch (err) { setError(err instanceof ApiError ? err.message : "Failed"); }
    finally { setBusy(false); }
  };
  const f = (k: keyof typeof form) => ({ value: form[k], onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setForm({ ...form, [k]: e.target.value }) });
  return (
    <form onSubmit={submit} className="space-y-4">
      <Tabs active={kind} onChange={setKind} tabs={[{ key: "SUBSCRIPTION", label: "Subscription" }, { key: "EXTRA_BUILDINGS", label: "Extra buildings" }]} />
      <div className="grid gap-4 sm:grid-cols-2">
        {kind === "SUBSCRIPTION"
          ? <label className="text-sm"><span className="label">Months</span><input type="number" className="input" min={period} step={period} value={months} onChange={(e) => setMonths(Number(e.target.value))} /><span className="text-xs text-zinc-500">A multiple of {period}</span></label>
          : <label className="text-sm"><span className="label">Extra buildings</span><input type="number" className="input" min={1} value={extra} onChange={(e) => setExtra(Number(e.target.value))} /></label>}
        <div className="flex items-end"><div className="w-full rounded-lg border border-zinc-300 p-3 text-sm dark:border-zinc-700">Amount: <b>{quote ? money(quote.amount, quote.currency) : "—"}</b></div></div>
        <label className="text-sm"><span className="label">Method</span><select className="input" {...f("paymentMethod")}>{methods.map((m) => <option key={m}>{m}</option>)}</select></label>
        <label className="text-sm"><span className="label">Transaction ID / receipt no. *</span><input className="input" {...f("transactionId")} /></label>
        <label className="text-sm"><span className="label">Paid by</span><input className="input" {...f("payerName")} /></label>
        <label className="text-sm"><span className="label">Paid on</span><input type="date" className="input" {...f("paymentDate")} /></label>
        <label className="text-sm sm:col-span-2"><span className="label">Receipt (optional)</span><input type="file" className="input" onChange={(e) => setFile(e.target.files?.[0] ?? null)} /></label>
      </div>
      <ErrorBox message={error} />
      <div className="flex justify-end gap-2"><button type="button" className="btn-secondary" onClick={onDone}>Cancel</button><button className="btn-primary" disabled={busy}>Record payment</button></div>
    </form>
  );
}
