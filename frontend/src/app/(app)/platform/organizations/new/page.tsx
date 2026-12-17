"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Field, type FieldDef } from "@/components/form";
import { usePublicSettings } from "@/components/public-shell";
import { useToast } from "@/components/toast";
import { ErrorBox, Loading, PageHeader, Spinner } from "@/components/ui";
import { ApiError, apiPost } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money, today } from "@/lib/format";
import { PERIODS } from "@/lib/options";
import type { OrganizationDetail, Plan } from "@/lib/types";

type V = Record<string, unknown>;

/**
 * The system owner registers a building owner after they agree to use the system:
 * account, agreed terms (plan, fee, buildings, billing period), contract signing and the first payment.
 */
export default function RegisterOwnerPage() {
  const router = useRouter();
  const toast = useToast();
  const settings = usePublicSettings();
  const { data: plans } = useApi<Plan[]>("/platform/plans");
  const [v, setV] = useState<V>({ billingPeriodMonths: "1", contractStartDate: today(), signed: true, contractSignedOn: today(), paid: true, paymentDate: today() });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string>();
  const [busy, setBusy] = useState(false);
  const plan = plans?.find((p) => p.id === v.planId);
  const methods = (settings["subscription.payment_methods"] ?? "").split(",").map((m) => m.trim()).filter(Boolean);

  // Choosing a plan fills in its standard terms; they can be negotiated.
  useEffect(() => {
    if (plan) setV((o) => ({ ...o, monthlyFee: plan.monthlyPrice, includedBuildings: plan.maxBuildings ?? "", licensedBuildings: plan.maxBuildings ?? "", extraBuildingFee: plan.extraBuildingFee ?? 0 }));
  }, [plan]);
  useEffect(() => { setV((o) => (o.months ? o : { ...o, months: Number(o.billingPeriodMonths) || 1 })); }, [v.billingPeriodMonths]);
  if (!plans) return <Loading />;

  const set = (k: string, x: unknown) => setV((o) => ({ ...o, [k]: x, ...(k === "billingPeriodMonths" ? { months: Number(x) } : {}) }));
  const n = (x: unknown) => (x === "" || x == null ? null : Number(x));
  const period = Number(v.billingPeriodMonths) || 1;
  const extraLicences = Math.max(0, (n(v.licensedBuildings) ?? 0) - (n(v.includedBuildings) ?? 0));
  const monthly = (n(v.monthlyFee) ?? 0) + extraLicences * (n(v.extraBuildingFee) ?? 0);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true); setErrors({}); setMessage(undefined);
    const body = {
      owner: {
        organizationName: v.organizationName, ownerName: v.ownerName, phone: v.phone, email: v.email || null, address: v.address || null,
        tin: v.tin || null, password: v.password, planId: v.planId, monthlyFee: n(v.monthlyFee), includedBuildings: n(v.includedBuildings),
        extraBuildingFee: n(v.extraBuildingFee), licensedBuildings: n(v.licensedBuildings), billingPeriodMonths: period,
        contractStartDate: v.contractStartDate || null,
      },
      contractSignedOn: v.signed ? v.contractSignedOn : null,
      ownerSignatory: v.signed ? v.ownerSignatory || null : null,
      initialPayment: v.signed && v.paid ? { months: n(v.months), paymentMethod: v.paymentMethod, transactionId: v.transactionId, paymentDate: v.paymentDate || null, payerName: v.payerName || null } : null,
    };
    try {
      const d = await apiPost<OrganizationDetail>("/platform/organizations", body);
      toast.success(`${d.organization.name} registered`);
      router.push(`/platform/organizations/${d.organization.id}`);
    } catch (err) {
      if (err instanceof ApiError) {
        const fe: Record<string, string> = {};
        Object.entries(err.fieldErrors).forEach(([k, x]) => { fe[k.replace(/^(owner|initialPayment)\./, "")] = x; });
        setErrors(fe);
        setMessage(Object.keys(fe).length ? "Please correct the highlighted fields." : err.message);
      } else setMessage("Something went wrong");
    } finally { setBusy(false); }
  };

  const block = (title: string, hint: string, fields: FieldDef[]) => (
    <section className="card p-5">
      <h2 className="font-semibold">{title}</h2>
      <p className="mb-4 text-xs text-zinc-500">{hint}</p>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        {fields.filter((f) => !f.hidden).map((f) => (
          <div key={f.name} className={f.full || f.type === "textarea" ? "sm:col-span-2" : ""}>
            <Field field={f} value={v[f.name]} onChange={(x) => set(f.name, x)} error={errors[f.name]} />
          </div>
        ))}
      </div>
    </section>
  );

  return (
    <>
      <PageHeader title="Register a building owner" description="After the owner agrees to use the system: create their account, record the agreed terms, the signed contract and the first payment." />
      <form onSubmit={submit} className="grid gap-6 lg:grid-cols-3" noValidate>
        <div className="space-y-6 lg:col-span-2">
          {block("1. Owner and business", "The owner signs in with this phone number and password.", [
            { name: "organizationName", label: "Business or owner name", required: true, full: true },
            { name: "ownerName", label: "Owner's full name", required: true },
            { name: "phone", label: "Phone (login)", type: "tel", required: true },
            { name: "password", label: "Temporary password", type: "password", required: true, help: "At least 8 characters; they can change it" },
            { name: "email", label: "Email", type: "email", help: "Optional, for reminders" },
            { name: "tin", label: "TIN" },
            { name: "address", label: "Address" },
          ])}
          {block("2. Agreed terms", "Start from a plan, then change the price or number of buildings if you negotiated different terms.", [
            { name: "planId", label: "Plan", type: "select", required: true, full: true, options: plans.filter((p) => p.active).map((p) => ({ value: p.id, label: `${p.name} — ${money(p.monthlyPrice, p.currency)} / month` })) },
            { name: "monthlyFee", label: "Monthly fee", type: "number", min: 0, required: true },
            { name: "billingPeriodMonths", label: "Pays", type: "select", required: true, options: PERIODS },
            { name: "includedBuildings", label: "Buildings included in the fee", type: "number", min: 1, help: "Empty = unlimited" },
            { name: "extraBuildingFee", label: "Fee per extra building (monthly)", type: "number", min: 0 },
            { name: "licensedBuildings", label: "Buildings allowed now", type: "number", min: 1, help: "More than included = extra buildings paid from the start" },
            { name: "contractStartDate", label: "Contract start", type: "date" },
          ])}
          {block("3. Contract", "The contract is generated from your template with these terms. You can edit and print it from the owner's page.", [
            { name: "signed", label: "The contract is already signed", type: "checkbox", full: true },
            { name: "contractSignedOn", label: "Signed on", type: "date", required: true, hidden: !v.signed },
            { name: "ownerSignatory", label: "Signed by (for the owner)", hidden: !v.signed, help: "Empty = the owner's name" },
          ])}
          {Boolean(v.signed) && block("4. First payment", "If the owner paid when signing, record it here. Their account opens immediately.", [
            { name: "paid", label: "The owner has paid", type: "checkbox", full: true },
            { name: "months", label: "Months paid", type: "number", min: period, step: String(period), required: true, hidden: !v.paid, help: `A multiple of ${period}` },
            { name: "paymentMethod", label: "Method", type: "select", options: methods, required: true, hidden: !v.paid },
            { name: "transactionId", label: "Transaction ID / receipt no.", required: true, hidden: !v.paid },
            { name: "paymentDate", label: "Paid on", type: "date", hidden: !v.paid },
            { name: "payerName", label: "Paid by", hidden: !v.paid },
          ])}
        </div>
        <aside className="lg:sticky lg:top-20 lg:self-start">
          <div className="card space-y-2 p-5 text-sm">
            <h2 className="mb-2 font-semibold">Summary</h2>
            <div className="flex justify-between"><span className="text-zinc-500">Monthly charge</span><span className="tabular-nums">{money(monthly, plan?.currency)}</span></div>
            <div className="flex justify-between"><span className="text-zinc-500">Per billing period</span><span className="tabular-nums">{money(monthly * period, plan?.currency)}</span></div>
            {Boolean(v.signed && v.paid) && <div className="flex justify-between border-t border-zinc-200 pt-2 font-semibold dark:border-zinc-800"><span>Paid now</span><span className="tabular-nums" data-testid="initial-amount">{money(monthly * (n(v.months) ?? 0), plan?.currency)}</span></div>}
            <ErrorBox message={message} />
            <button className="btn-primary mt-2 w-full" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Register owner</button>
          </div>
        </aside>
      </form>
    </>
  );
}
