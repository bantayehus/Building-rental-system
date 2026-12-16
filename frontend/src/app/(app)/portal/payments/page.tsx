"use client";

import { useAuth } from "@/components/auth";
import { DataTable, PageHeader } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { RentPayment } from "@/lib/types";

export default function PortalPayments() {
  const { currency } = useAuth();
  const { data } = useApi<RentPayment[]>("/portal/payments");
  return (
    <>
      <PageHeader title="My payments" description="Receipts for every payment the office has recorded." />
      <div className="card">
        <DataTable<RentPayment> rows={data} empty="No payments yet" columns={[
          { header: "Receipt", cell: (p) => <span className="font-medium">{p.receiptNumber}</span> },
          { header: "Date", cell: (p) => date(p.paidOn) },
          { header: "Invoice", cell: (p) => p.invoiceNumber },
          { header: "Method", cell: (p) => p.method },
          { header: "Reference", cell: (p) => p.reference ?? "—" },
          { header: "Amount", cell: (p) => money(p.amount, currency) },
        ]} />
      </div>
    </>
  );
}
