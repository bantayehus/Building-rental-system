"use client";

import { useRouter } from "next/navigation";
import { useAuth } from "@/components/auth";
import { DataTable, PageHeader, StatusBadge } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Invoice } from "@/lib/types";

export default function PortalInvoices() {
  const { currency } = useAuth();
  const router = useRouter();
  const { data } = useApi<Invoice[]>("/portal/invoices");
  return (
    <>
      <PageHeader title="My invoices" />
      <div className="card">
        <DataTable<Invoice> rows={data} onRowClick={(i) => router.push(`/portal/invoices/${i.id}`)} empty="No invoices yet" columns={[
          { header: "Invoice", cell: (i) => <span className="font-medium">{i.invoiceNumber}</span> },
          { header: "Unit", cell: (i) => (i.unitNumber ? `${i.buildingName} / ${i.unitNumber}` : "—") },
          { header: "Issued", cell: (i) => date(i.issueDate) },
          { header: "Due", cell: (i) => date(i.dueDate) },
          { header: "Total", cell: (i) => money(i.total, currency) },
          { header: "Balance", cell: (i) => money(i.balance, currency) },
          { header: "Status", cell: (i) => <StatusBadge status={i.status} /> },
        ]} />
      </div>
    </>
  );
}
