"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { CheckCircle2, Clock, FileText, Upload } from "lucide-react";
import { useAuth } from "@/components/auth";
import { useToast } from "@/components/toast";
import { DataTable, DetailList, ErrorBox, Loading, PageHeader, Spinner, StatusBadge, Tabs } from "@/components/ui";
import { api, ApiError, apiGet, fileUrl } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { date, dateTime, money, today } from "@/lib/format";
import { months as monthsLabel, periodLabel } from "@/lib/options";
import type { Contract, PaymentKind, SubscriptionOverview, SubscriptionPayment } from "@/lib/types";

type Overview = SubscriptionOverview;

export default function SubscriptionPage() {
  const { data, reload } = useApi<Overview>("/subscription");
  const { data: contracts } = useApi<Contract[]>("/subscription/contracts");
  const { reload: reloadMe } = useAuth();
  if (!data) return <Loading />;
  const org = data.organization;
  const contract = contracts?.find((c) => c.status === "SIGNED") ?? contracts?.[0];
  const licensed = org.licensedBuildings ?? null;
  return (
    <>
      <PageHeader title="Subscription" description="Your agreement with the system owner, what you pay, and payments you have made." />
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-1">
          <div className="card p-5">
            <div className="flex items-center justify-between">
              <h2 className="font-semibold">Status</h2>
              <StatusBadge status={org.status} />
            </div>
            <div className="mt-4">
              <DetailList items={[
                ["Paid until", org.subscriptionEndsAt ? date(org.subscriptionEndsAt) : "Not paid yet"],
                ["Days left", org.daysLeft ?? "—"],
                ["Plan", org.plan?.name],
                ["You pay", `${money(org.periodCharge, org.currency)} ${periodLabel(org.billingPeriodMonths).toLowerCase()}`],
                ["Monthly fee", money(org.monthlyCharge, org.currency)],
                ["Buildings", licensed ? `${data.buildingsUsed} of ${licensed} used` : `${data.buildingsUsed} (no limit)`],
                ["Extra building", Number(org.extraBuildingFee) > 0 ? `${money(org.extraBuildingFee, org.currency)} / month each` : "—"],
              ]} />
            </div>
            {org.operational ? (
              <p className="mt-4 flex items-center gap-2 text-sm"><CheckCircle2 className="h-4 w-4" /> Everything is available.</p>
            ) : data.hasPendingPayment ? (
              <p className="mt-4 flex items-center gap-2 text-sm"><Clock className="h-4 w-4" /> Your payment is waiting for approval.</p>
            ) : null}
          </div>
          <div className="card p-5">
            <h2 className="font-semibold">Service agreement</h2>
            {!contracts ? <Loading /> : !contract ? <p className="mt-2 text-sm text-zinc-500">The system owner has not prepared your agreement yet.</p> : (
              <>
                <p className="mt-2 text-sm text-zinc-500">No. {contract.contractNumber} · <StatusBadge status={contract.status} />{contract.signedOn ? ` · signed ${date(contract.signedOn)}` : ""}</p>
                <Link className="btn-secondary mt-4" href={`/subscription/contract?id=${contract.id}`}><FileText className="h-4 w-4" /> View and print</Link>
              </>
            )}
          </div>
        </div>
        <div className="lg:col-span-2">
          {data.hasPendingPayment ? (
            <div className="card p-5">
              <h2 className="font-semibold">Payment submitted</h2>
              <p className="mt-2 text-sm text-zinc-600 dark:text-zinc-300">The system owner is reviewing your receipt. You can submit another payment after this one is reviewed.</p>
            </div>
          ) : (
            <PaymentForm data={data} onDone={async () => { await reload(); await reloadMe(); }} />
          )}
        </div>
      </div>
      <div className="card mt-6">
        <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">Payment history</h2>
        <DataTable<SubscriptionPayment>
          rows={data.payments}
          empty="No payments yet"
          columns={[
            { header: "Date", cell: (p) => dateTime(p.createdAt) },
            { header: "For", cell: (p) => (p.kind === "EXTRA_BUILDINGS" ? `${p.extraBuildings} extra building${p.extraBuildings === 1 ? "" : "s"}` : `Subscription, ${monthsLabel(p.months)}`) },
            { header: "Amount", cell: (p) => money(p.amount, p.currency) },
            { header: "Transaction ID", cell: (p) => <span className="font-mono text-xs">{p.transactionId}</span> },
            { header: "Receipt", cell: (p) => p.receiptFileId ? <a className="link inline-flex items-center gap-1" href={fileUrl(p.receiptFileId)} target="_blank" rel="noreferrer">View</a> : p.recordedByAdmin ? "Recorded by system owner" : "—" },
            { header: "Status", cell: (p) => <StatusBadge status={p.status} /> },
            { header: "Note", cell: (p) => p.reviewNote ?? (p.periodEnd ? `Covers until ${date(p.periodEnd)}` : "—") },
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
  const org = data.organization;
  const canBuyBuildings = org.licensedBuildings != null && Number(org.extraBuildingFee) > 0 && org.operational;
  const [kind, setKind] = useState<PaymentKind>("SUBSCRIPTION");
  const [months, setMonths] = useState(opts.allowedMonths[0] ?? org.billingPeriodMonths);
  const [extra, setExtra] = useState(1);
  const [quote, setQuote] = useState<{ amount: number; currency: string }>();
  const [method, setMethod] = useState(opts.methods[0] ?? "");
  const [transactionId, setTransactionId] = useState("");
  const [payerName, setPayerName] = useState("");
  const [paymentDate, setPaymentDate] = useState(today());
  const [note, setNote] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let live = true;
    apiGet<{ amount: number; currency: string }>("/subscription/quote", kind === "SUBSCRIPTION" ? { kind, months } : { kind, extraBuildings: extra })
      .then((q) => live && setQuote(q)).catch(() => live && setQuote(undefined));
    return () => { live = false; };
  }, [kind, months, extra]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(undefined);
    if (!file) return setError("Attach the payment receipt (image or PDF).");
    if (transactionId.trim().length < 4) return setError("Enter the transaction ID shown on your receipt.");
    const form = new FormData();
    form.set("kind", kind);
    if (kind === "SUBSCRIPTION") form.set("months", String(months)); else form.set("extraBuildings", String(extra));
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
      <h2 className="font-semibold">Make a payment</h2>
      {canBuyBuildings && <Tabs active={kind} onChange={(k) => setKind(k as PaymentKind)} tabs={[{ key: "SUBSCRIPTION", label: org.subscriptionEndsAt ? "Renew subscription" : "Pay subscription" }, { key: "EXTRA_BUILDINGS", label: "Add buildings" }]} />}
      {opts.instructions && (
        <div className="whitespace-pre-line rounded-lg bg-zinc-50 p-4 text-sm dark:bg-zinc-950" data-testid="payment-instructions">{opts.instructions}</div>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        {kind === "SUBSCRIPTION" ? (
          <div>
            <label className="label" htmlFor="months">Pay for</label>
            <select id="months" className="input" value={months} onChange={(e) => setMonths(Number(e.target.value))}>
              {opts.allowedMonths.map((m) => <option key={m} value={m}>{monthsLabel(m)}</option>)}
            </select>
            <p className="mt-1 text-xs text-zinc-500">Your agreement: pay {periodLabel(org.billingPeriodMonths).toLowerCase()}</p>
          </div>
        ) : (
          <div>
            <label className="label" htmlFor="extra">Extra buildings</label>
            <input id="extra" type="number" min={1} max={100} className="input" value={extra} onChange={(e) => setExtra(Math.max(1, Number(e.target.value) || 1))} />
            <p className="mt-1 text-xs text-zinc-500">{money(org.extraBuildingFee, org.currency)} per building per month, for the {monthsLabel(data.remainingMonths)} left in your paid period</p>
          </div>
        )}
        <div className="flex items-end">
          <div className="w-full rounded-lg border border-zinc-300 p-3 text-sm dark:border-zinc-700">
            Amount to pay: <strong className="text-base" data-testid="amount-due">{quote ? money(quote.amount, quote.currency) : "—"}</strong>
          </div>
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
          <label htmlFor="receipt" className="flex cursor-pointer items-center gap-3 rounded-lg border border-dashed border-zinc-300 p-4 text-sm hover:bg-zinc-50 dark:border-zinc-700 dark:hover:bg-zinc-800/50">
            <Upload className="h-5 w-5 text-zinc-400" />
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
