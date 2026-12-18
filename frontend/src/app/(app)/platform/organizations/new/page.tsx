"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { Building2, CheckCircle2, FileSignature, KeyRound, Send, UserRound } from "lucide-react";
import { Field, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { Card, ErrorBox, Loading, PageHeader, Spinner } from "@/components/ui";
import { ApiError, apiPost } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money, today } from "@/lib/format";
import { PERIODS, periodLabel } from "@/lib/options";
import type { OrganizationDetail, Plan } from "@/lib/types";

type V = Record<string, unknown>;
interface Setting { key: string; value: string }

/**
 * The system owner registers a building owner once they agree to use the system.
 * Only the agreement is recorded here (fee, buildings, billing period, trial); no payment is asked for.
 * The agreement is shared with the owner, who pays later to the system owner's bank or mobile money account.
 */
export default function RegisterOwnerPage() {
  const toast = useToast();
  const { data: plans } = useApi<Plan[]>("/platform/plans");
  const { data: settings } = useApi<Setting[]>("/platform/settings");
  const [v, setV] = useState<V>({ billingPeriodMonths: "1", contractStartDate: today(), signed: false, contractSignedOn: today(), share: true, trialDays: "" });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<{ detail: OrganizationDetail; phone: string; password: string }>();
  const plan = plans?.find((p) => p.id === v.planId);
  const setting = (k: string) => settings?.find((s) => s.key === k)?.value ?? "";
  const defaultExtraFee = setting("subscription.default_extra_building_fee");
  const defaultTrial = setting("subscription.trial_days");

  // Choosing a plan fills in its standard terms; everything can then be changed to what was agreed.
  useEffect(() => {
    if (plan) setV((o) => ({
      ...o, monthlyFee: plan.monthlyPrice, includedBuildings: plan.maxBuildings ?? 1, licensedBuildings: o.licensedBuildings || (plan.maxBuildings ?? 1),
      extraBuildingFee: defaultExtraFee !== "" ? defaultExtraFee : plan.extraBuildingFee ?? 0,
    }));
  }, [plan, defaultExtraFee]);
  if (!plans || !settings) return <Loading />;

  const set = (k: string, x: unknown) => setV((o) => ({ ...o, [k]: x }));
  const n = (x: unknown) => (x === "" || x == null ? null : Number(x));
  const period = Number(v.billingPeriodMonths) || 1;
  const buildings = n(v.licensedBuildings) ?? 1;
  const included = n(v.includedBuildings) ?? buildings;
  const extra = Math.max(0, buildings - included);
  const extraFee = n(v.extraBuildingFee) ?? 0;
  const monthly = (n(v.monthlyFee) ?? 0) + extra * extraFee;
  const currency = plan?.currency;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true); setErrors({}); setMessage(undefined);
    const body = {
      owner: {
        organizationName: v.organizationName, ownerName: v.ownerName, phone: v.phone, email: v.email || null, address: v.address || null,
        tin: v.tin || null, password: v.password, planId: v.planId, monthlyFee: n(v.monthlyFee), includedBuildings: n(v.includedBuildings),
        extraBuildingFee: n(v.extraBuildingFee), licensedBuildings: n(v.licensedBuildings), billingPeriodMonths: period,
        contractStartDate: v.contractStartDate || null, trialDays: n(v.trialDays), paidUntil: v.paidUntil || null, specialTerms: v.specialTerms || null,
      },
      contractSignedOn: v.signed ? v.contractSignedOn : null,
      ownerSignatory: v.signed ? v.ownerSignatory || null : null,
      shareWithOwner: Boolean(v.share),
    };
    try {
      const d = await apiPost<OrganizationDetail>("/platform/organizations", body);
      toast.success(`${d.organization.name} registered`);
      setDone({ detail: d, phone: String(v.phone), password: String(v.password) });
      window.scrollTo({ top: 0 });
    } catch (err) {
      if (err instanceof ApiError) {
        const fe: Record<string, string> = {};
        Object.entries(err.fieldErrors).forEach(([k, x]) => { fe[k.replace(/^owner\./, "")] = x; });
        setErrors(fe);
        setMessage(Object.keys(fe).length ? "Please correct the highlighted fields." : err.message);
      } else setMessage("Something went wrong");
    } finally { setBusy(false); }
  };

  if (done) return <Registered {...done} />;

  const grid = (fields: FieldDef[]) => (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
      {fields.filter((f) => !f.hidden).map((f) => (
        <div key={f.name} className={f.full || f.type === "textarea" ? "sm:col-span-2" : ""}>
          <Field field={f} value={v[f.name]} onChange={(x) => set(f.name, x)} error={errors[f.name]} />
        </div>
      ))}
    </div>
  );

  return (
    <>
      <PageHeader title="Register a building owner" description="Record what you agreed with the owner. No payment is needed now: the agreement is shared with them and they pay later to your bank or Telebirr account." />
      <form onSubmit={submit} className="grid gap-6 lg:grid-cols-3" noValidate>
        <div className="space-y-6 lg:col-span-2">
          <Card title="Building owner" icon={UserRound}>
            {grid([
              { name: "organizationName", label: "Business or owner name", required: true, full: true },
              { name: "ownerName", label: "Owner's full name", required: true },
              { name: "email", label: "Email", type: "email", help: "Optional, for the agreement and reminders" },
              { name: "tin", label: "TIN" },
              { name: "address", label: "Address" },
            ])}
          </Card>
          <Card title="Agreement" icon={FileSignature}>
            <p className="mb-4 text-sm text-zinc-500">Start from a package, then change anything you negotiated: the fee and number of buildings differ from owner to owner.</p>
            {grid([
              { name: "planId", label: "Package", type: "select", required: true, full: true, options: plans.filter((p) => p.active).map((p) => ({ value: p.id, label: `${p.name} — ${money(p.monthlyPrice, p.currency)} / month` })) },
              { name: "monthlyFee", label: "Agreed monthly fee", type: "number", min: 0, required: true, help: "For the buildings included below" },
              { name: "billingPeriodMonths", label: "Pays", type: "select", required: true, options: PERIODS },
              { name: "licensedBuildings", label: "Number of buildings", type: "number", min: 1, required: true, help: "How many buildings the owner will manage" },
              { name: "includedBuildings", label: "Buildings included in the fee", type: "number", min: 1 },
              { name: "extraBuildingFee", label: "Monthly fee per additional building", type: "number", min: 0, help: defaultExtraFee !== "" ? `Default from settings: ${money(Number(defaultExtraFee), currency)}` : "Set a default in System settings" },
              { name: "trialDays", label: "Free trial days", type: "number", min: 0, help: defaultTrial ? `Empty = default (${defaultTrial} days); 0 = no trial` : "0 = no trial" },
              { name: "contractStartDate", label: "Agreement starts", type: "date" },
              { name: "paidUntil", label: "Already paid until", type: "date", help: "Only if the owner already paid you; the account is active until then" },
              { name: "specialTerms", label: "Special terms", type: "textarea", help: "Added to the agreement letter" },
            ])}
          </Card>
          <Card title="Owner login" icon={KeyRound}>
            {grid([
              { name: "phone", label: "Phone (used to sign in)", type: "tel", required: true },
              { name: "password", label: "Temporary password", type: "password", required: true, help: "At least 8 characters; they can change it" },
            ])}
          </Card>
          <Card title="Signing and sharing" icon={Send}>
            {grid([
              { name: "signed", label: "The paper agreement is already signed", type: "checkbox", full: true },
              { name: "contractSignedOn", label: "Signed on", type: "date", required: true, hidden: !v.signed },
              { name: "ownerSignatory", label: "Signed by (for the owner)", hidden: !v.signed, help: "Empty = the owner's name" },
              { name: "share", label: "Share the agreement with the owner now (SMS and email, and in their account)", type: "checkbox", full: true },
            ])}
            {!v.signed && <p className="mt-3 text-xs text-zinc-500">If not signed now, the owner can read and accept the agreement online after signing in.</p>}
          </Card>
        </div>
        <aside className="lg:sticky lg:top-24 lg:self-start">
          <div className="card overflow-hidden">
            <div className="bg-brand-gradient px-5 py-4 text-white">
              <p className="text-xs font-medium uppercase tracking-wider text-white/80">Fee preview</p>
              <p className="mt-1 text-3xl font-bold tabular-nums" data-testid="monthly-charge">{money(monthly, currency)}</p>
              <p className="text-sm text-white/80">per month</p>
            </div>
            <div className="space-y-2 p-5 text-sm">
              <Row k="Agreed fee" v={money(n(v.monthlyFee) ?? 0, currency)} />
              <Row k={`Extra buildings (${extra} × ${extraFee.toLocaleString()})`} v={money(extra * extraFee, currency)} />
              <Row k="Buildings" v={`${buildings} (${Math.min(included, buildings)} included)`} />
              <div className="border-t border-zinc-200 pt-2 dark:border-zinc-800">
                <Row k={`Each payment (${periodLabel(period).toLowerCase()})`} v={<strong data-testid="period-amount">{money(monthly * period, currency)}</strong>} />
              </div>
              <ErrorBox message={message} />
              <button className="btn-primary mt-2 w-full" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Register owner</button>
            </div>
          </div>
        </aside>
      </form>
    </>
  );
}

function Row({ k, v }: { k: string; v: React.ReactNode }) {
  return <div className="flex justify-between gap-3"><span className="text-zinc-500">{k}</span><span className="text-right tabular-nums">{v}</span></div>;
}

function Registered({ detail, phone, password }: { detail: OrganizationDetail; phone: string; password: string }) {
  const org = detail.organization;
  return (
    <div className="mx-auto max-w-2xl">
      <div className="card overflow-hidden" data-testid="registered">
        <div className="bg-brand-gradient px-6 py-6 text-white">
          <CheckCircle2 className="h-8 w-8" />
          <h1 className="mt-3 text-2xl font-bold">{org.name} is registered</h1>
          <p className="text-white/85">Status: {org.status === "ACTIVE" ? (org.trialEndsOn ? `free trial until ${org.trialEndsOn}` : `active until ${org.subscriptionEndsAt?.slice(0, 10)}`) : "waiting for the first payment"}</p>
        </div>
        <div className="space-y-4 p-6">
          <div className="rounded-xl border border-zinc-200 bg-zinc-50 p-4 dark:border-zinc-800 dark:bg-zinc-950/50">
            <p className="text-xs font-semibold uppercase tracking-wider text-zinc-400">Give these to the owner</p>
            <p className="mt-2 text-sm">Sign-in phone: <strong>{phone}</strong></p>
            <p className="text-sm">Temporary password: <strong>{password}</strong></p>
          </div>
          <div className="grid gap-2 text-sm sm:grid-cols-2">
            <Row k="Monthly charge" v={money(org.monthlyCharge, org.currency)} />
            <Row k="Buildings" v={org.licensedBuildings ?? "Unlimited"} />
          </div>
          <div className="flex flex-wrap gap-2 pt-2">
            <Link className="btn-primary" href={`/platform/organizations/${org.id}`}><Building2 className="h-4 w-4" /> Open owner &amp; agreement</Link>
            <Link className="btn-secondary" href="/platform/organizations/new" onClick={() => window.location.reload()}>Register another</Link>
          </div>
        </div>
      </div>
    </div>
  );
}
