"use client";

import { ExportButton } from "@/components/export-button";
import Link from "next/link";
import { useAuth } from "@/components/auth";
import { DataTable, PageHeader, Pagination, SearchBox } from "@/components/ui";
import { useList } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { RentPayment } from "@/lib/types";

export default function PaymentsPage() {
  const list = useList<RentPayment>("/payments");
  const { currency } = useAuth();
  const set = (k: string) => (e: React.ChangeEvent<HTMLInputElement>) => list.setFilter(k, e.target.value);
  return (
    <>
      <PageHeader title="Payments" description="Every rent payment received. Record payments from an invoice." actions={<ExportButton type="payments" />} />
      <div className="card">
        <div className="flex flex-wrap items-center gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Receipt, reference or renter" />
          <label className="flex items-center gap-2 text-sm">From <input type="date" className="input w-auto" value={list.filters.from ?? ""} onChange={set("from")} /></label>
          <label className="flex items-center gap-2 text-sm">To <input type="date" className="input w-auto" value={list.filters.to ?? ""} onChange={set("to")} /></label>
        </div>
        <DataTable<RentPayment>
          rows={list.data?.content}
          empty="No payments found"
          columns={[
            { header: "Receipt", cell: (p) => <span className="font-medium">{p.receiptNumber}</span> },
            { header: "Date", cell: (p) => date(p.paidOn) },
            { header: "Renter", cell: (p) => <Link href={`/renters/${p.renterId}`} className="link">{p.renterName}</Link> },
            { header: "Invoice", cell: (p) => <Link href={`/invoices/${p.invoiceId}`} className="link">{p.invoiceNumber}</Link> },
            { header: "Method", cell: (p) => p.method },
            { header: "Reference", cell: (p) => p.reference ?? "—" },
            { header: "Amount", cell: (p) => money(p.amount, currency) },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
    </>
  );
}
