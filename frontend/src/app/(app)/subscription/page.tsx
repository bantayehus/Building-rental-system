"use client";

import { useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { CheckCircle2, Clock, FileText, Upload } from "lucide-react";
import { useAuth } from "@/components/auth";
import { useToast } from "@/components/toast";
import { DataTable, DetailList, ErrorBox, Loading, PageHeader, Spinner, StatusBadge } from "@/components/ui";
import { api, ApiError, fileUrl } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { date, dateTime, money, today } from "@/lib/format";
import type { OrganizationSummary, Plan, SubscriptionPayment } from "@/lib/types";

interface Overview {
  organization: OrganizationSummary;
  plans: Plan[];
  payments: SubscriptionPayment[];
  hasPendingPayment: boolean;
  paymentOptions: { instructions: string; methods: string[]; allowedMonths: number[] };
}

export default function SubscriptionPage() {
  const { data, reload } = useApi<Overview>("/subscription");
  const { reload: reloadMe } = useAuth();
  if (!data) return <Loading />;
  const org = data.organization;
  return (
    <>
      <PageHeader title="Subscription" description="Pay the system owner, upload the receipt with its transaction ID, and your organization opens once the payment is approved." />
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="card p-5 lg:col-span-1">
          <div className="flex items-center justify-between">
            <h2 className="font-semibold">Current status</h2>
            <StatusBadge status={org.status} />
          </div>
          <div className="mt-4">
            <DetailList items={[
              ["Organization", org.name],
              ["Plan", org.plan?.name],
              ["Paid until", org.subscriptionEndsAt ? date(org.subscriptionEndsAt) : "Not paid yet"],
              ["Days left", org.daysLeft ?? "—"],
            ]} />
          </div>
          {org.operational ? (
            <p className="mt-4 flex items-center gap-2 text-sm text-emerald-700 dark:text-emerald-400"><CheckCircle2 className="h-4 w-4" /> All features are available.</p>
          ) : data.hasPendingPayment ? (
            <p className="mt-4 flex items-center gap-2 text-sm text-amber-700 dark:text-amber-400"><Clock className="h-4 w-4" /> Your payment is waiting for approval.</p>
          ) : null}
        </div>
        <div className="lg:col-span-2">
          {data.hasPendingPayment ? (
            <div className="card p-5">
              <h2 className="font-semibold">Payment submitted</h2>
              <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">The system owner is reviewing your receipt. You will get access as soon as it is approved. You can submit another payment after this one is reviewed.</p>
            </div>
          ) : (
            <PaymentForm data={data} onDone={async () => { await reload(); await reloadMe(); }} />
          )}
        </div>
      </div>
      <div className="card mt-6">
        <h2 className="border-b border-slate-200 px-5 py-4 font-semibold dark:border-slate-800">Payment history</h2>
        <DataTable<SubscriptionPayment>
          rows={data.payments}
          empty="No payments submitted yet"
          columns={[
            { header: "Submitted", cell: (p) => dateTime(p.createdAt) },
            { header: "Plan", cell: (p) => `${p.plan.name} × ${p.months} mo` },
            { header: "Amount", cell: (p) => money(p.amount, p.currency) },
            { header: "Transaction ID", cell: (p) => <span className="font-mono text-xs">{p.transactionId}</span> },
            { header: "Receipt", cell: (p) => p.receiptFileId ? <a className="inline-flex items-center gap-1 text-brand" href={fileUrl(p.receiptFileId)} target="_blank" rel="noreferrer"><FileText className="h-4 w-4" />View</a> : "—" },
            { header: "Status", cell: (p) => <StatusBadge status={p.status} /> },
            { header: "Review note", cell: (p) => p.reviewNote ?? (p.periodEnd ? `Covers until ${date(p.periodEnd)}` : "—") },
          ]}
        />
      </div>
    </>
  );
}

function PaymentForm({ data, onDone }: { data: Overview; onDone: () => Promise<void> }) {
  const toast = useToast();
  const router = useRouter();
  const opts = data.paymentOptions;
  const [planId, setPlanId] = useState(data.organization.plan?.id ?? data.plans[0]?.id ?? "");
  const [months, setMonths] = useState(opts.allowedMonths[0] ?? 1);
  const [method, setMethod] = useState(opts.methods[0] ?? "");
  const [transactionId, setTransactionId] = useState("");
  const [payerName, setPayerName] = useState("");
  const [paymentDate, setPaymentDate] = useState(today());
  const [note, setNote] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const plan = useMemo(() => data.plans.find((p) => p.id === planId), [data.plans, planId]);
  useEffect(() => { if (!opts.allowedMonths.includes(months)) setMonths(opts.allowedMonths[0] ?? 1); }, [opts.allowedMonths, months]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(undefined);
    if (!file) return setError("Attach the payment receipt (image or PDF).");
    if (transactionId.trim().length < 4) return setError("Enter the transaction ID shown on your receipt.");
    const form = new FormData();
    form.set("planId", planId);
    form.set("months", String(months));
    form.set("transactionId", transactionId.trim());
    form.set("paymentMethod", method);
    if (payerName) form.set("payerName", payerName);
    if (paymentDate) form.set("paymentDate", paymentDate);
    if (note) form.set("note", note);
    form.set("receipt", file);
    setBusy(true);
    try {
      await api("/subscription/payments", { method: "POST", body: form });
      toast.success("Payment submitted. The system owner will review it.");
      await onDone();
      router.refresh();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Could not submit the payment");
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} className="card space-y-4 p-5" data-testid="subscription-payment-form">
      <h2 className="font-semibold">{data.organization.subscriptionEndsAt ? "Renew or upgrade" : "Pay the subscription"}</h2>
      {opts.instructions && (
        <div className="whitespace-pre-line rounded-lg bg-slate-50 p-4 text-sm dark:bg-slate-800/60" data-testid="payment-instructions">{opts.instructions}</div>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="planId">Plan</label>
          <select id="planId" className="input" value={planId} onChange={(e) => setPlanId(e.target.value)}>
            {data.plans.map((p) => <option key={p.id} value={p.id}>{p.name} — {money(p.monthlyPrice, p.currency)} / month</option>)}
          </select>
        </div>
        <div>
          <label className="label" htmlFor="months">Length</label>
          <select id="months" className="input" value={months} onChange={(e) => setMonths(Number(e.target.value))}>
            {opts.allowedMonths.map((m) => <option key={m} value={m}>{m} month{m === 1 ? "" : "s"}</option>)}
          </select>
        </div>
        <div className="sm:col-span-2 rounded-lg border border-dashed border-slate-300 p-3 text-sm dark:border-slate-700">
          Amount to pay: <strong data-testid="amount-due">{plan ? money(plan.monthlyPrice * months, plan.currency) : "—"}</strong>
        </div>
        <div>
          <label className="label" htmlFor="method">Payment method</label>
          <select id="method" className="input" value={method} onChange={(e) => setMethod(e.target.value)}>
            {opts.methods.map((m) => <option key={m}>{m}</option>)}
          </select>
        </div>
        <div>
          <label className="label" htmlFor="transactionId">Transaction ID <span className="text-red-500">*</span></label>
          <input id="transactionId" className="input font-mono" value={transactionId} onChange={(e) => setTransactionId(e.target.value)} placeholder="e.g. FT26350ABCD" />
        </div>
        <div>
          <label className="label" htmlFor="payerName">Paid by (name on receipt)</label>
          <input id="payerName" className="input" value={payerName} onChange={(e) => setPayerName(e.target.value)} />
        </div>
        <div>
          <label className="label" htmlFor="paymentDate">Payment date</label>
          <input id="paymentDate" type="date" className="input" value={paymentDate} max={today()} onChange={(e) => setPaymentDate(e.target.value)} />
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="receipt">Receipt (image or PDF, max 10 MB) <span className="text-red-500">*</span></label>
          <label htmlFor="receipt" className="flex cursor-pointer items-center gap-3 rounded-lg border border-dashed border-slate-300 p-4 text-sm hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800/50">
            <Upload className="h-5 w-5 text-slate-400" />
            <span>{file ? file.name : "Choose a file"}</span>
          </label>
          <input id="receipt" type="file" accept="image/png,image/jpeg,image/webp,image/gif,application/pdf" className="sr-only" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="note">Note (optional)</label>
          <textarea id="note" rows={2} className="input" value={note} onChange={(e) => setNote(e.target.value)} />
        </div>
      </div>
      <ErrorBox message={error} />
      <div className="flex justify-end">
        <button className="btn-primary" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Submit payment</button>
      </div>
    </form>
  );
}
