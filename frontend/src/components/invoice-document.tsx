"use client";

import { useAuth } from "./auth";
import { StatusBadge } from "./ui";
import { fileUrl } from "@/lib/api";
import { date, money } from "@/lib/format";
import type { Invoice } from "@/lib/types";

/** The printable invoice, shared by the console and the renter portal. */
export function InvoiceDocument({ invoice: i }: { invoice: Invoice }) {
  const { me, currency } = useAuth();
  const org = me?.organization;
  const s = me?.settings;
  return (
    <div className="card p-8 print:border-0 print:shadow-none" data-testid="invoice-document">
      <div className="flex flex-wrap items-start justify-between gap-6">
        <div>
          {s?.logoFileId
            // eslint-disable-next-line @next/next/no-img-element
            ? <img src={fileUrl(s.logoFileId)} alt="" className="mb-2 h-12" />
            : <div className="mb-2 text-xl font-bold text-brand">{org?.name}</div>}
          {s?.logoFileId && <p className="font-semibold">{org?.name}</p>}
          <p className="text-sm text-slate-500">{org?.address}</p>
          <p className="text-sm text-slate-500">{[org?.phone, org?.email].filter(Boolean).join(" · ")}</p>
        </div>
        <div className="text-right">
          <p className="text-2xl font-bold">INVOICE</p>
          <p className="font-mono text-sm">{i.invoiceNumber}</p>
          <div className="mt-2" data-testid="invoice-status"><StatusBadge status={i.status} /></div>
        </div>
      </div>
      <div className="mt-8 grid gap-6 sm:grid-cols-2">
        <div>
          <p className="text-xs uppercase text-slate-500">Billed to</p>
          <p className="font-semibold">{i.renterName}</p>
          <p className="text-sm">{i.renterPhone}</p>
          {i.unitNumber && <p className="text-sm">{i.buildingName} / Unit {i.unitNumber}</p>}
        </div>
        <div className="text-sm sm:text-right">
          <p><span className="text-slate-500">Issued:</span> {date(i.issueDate)}</p>
          <p><span className="text-slate-500">Due:</span> {date(i.dueDate)}</p>
          {i.periodStart && <p><span className="text-slate-500">Period:</span> {date(i.periodStart)} – {date(i.periodEnd)}</p>}
        </div>
      </div>
      <table className="mt-8 w-full text-sm">
        <thead><tr className="border-b border-slate-200 text-left dark:border-slate-700"><th className="py-2">Description</th><th className="py-2 text-right">Amount</th></tr></thead>
        <tbody>
          {i.items.map((it, n) => (
            <tr key={n} className="border-b border-slate-100 dark:border-slate-800"><td className="py-2">{it.description}</td><td className="py-2 text-right">{money(it.amount, currency)}</td></tr>
          ))}
        </tbody>
      </table>
      <div className="ml-auto mt-4 w-full max-w-xs space-y-1 text-sm">
        <Row label="Subtotal" value={money(i.subtotal, currency)} />
        {Number(i.taxAmount) > 0 && <Row label="Tax" value={money(i.taxAmount, currency)} />}
        {Number(i.lateFee) > 0 && <Row label="Late fee" value={money(i.lateFee, currency)} />}
        <Row label="Total" value={money(i.total, currency)} bold />
        <Row label="Paid" value={money(i.paidAmount, currency)} />
        <Row label="Balance due" value={money(i.balance, currency)} bold />
      </div>
      {i.notes && <p className="mt-6 whitespace-pre-line text-sm text-slate-500">{i.notes}</p>}
      {s?.invoiceFooter && <p className="mt-8 border-t border-slate-200 pt-4 text-center text-xs text-slate-500 dark:border-slate-700">{s.invoiceFooter}</p>}
    </div>
  );
}

function Row({ label, value, bold }: { label: string; value: string; bold?: boolean }) {
  return <div className={`flex justify-between ${bold ? "border-t border-slate-200 pt-1 font-semibold dark:border-slate-700" : ""}`}><span>{label}</span><span>{value}</span></div>;
}
