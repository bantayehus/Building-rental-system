"use client";

import Link from "next/link";
import { useAuth } from "@/components/auth";
import { DataTable, Loading, PageHeader, StatCard, StatusBadge } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Invoice, Lease, Renter } from "@/lib/types";

interface Summary { renter: Renter; outstanding: number; activeLeases: Lease[] }

export default function PortalHome() {
  const { currency } = useAuth();
  const { data } = useApi<Summary>("/portal/summary");
  const { data: invoices } = useApi<Invoice[]>("/portal/invoices");
  if (!data) return <Loading />;
  const open = (invoices ?? []).filter((i) => i.status !== "PAID" && i.status !== "VOID");
  return (
    <>
      <PageHeader title={`Hello, ${data.renter.fullName}`} description="Your rental at a glance." />
      <div className="grid gap-4 sm:grid-cols-3" data-testid="portal-summary">
        <StatCard label="Amount due" value={money(data.outstanding, currency)} tone={Number(data.outstanding) > 0 ? "red" : undefined} />
        <StatCard label="Open invoices" value={open.length} />
        <StatCard label="Active leases" value={data.activeLeases.length} />
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <div className="card">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">My leases</h2>
          <DataTable<Lease> rows={data.activeLeases} empty="No active lease" columns={[
            { header: "Space", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
            { header: "Period", cell: (l) => `${date(l.startDate)} – ${date(l.endDate)}` },
            { header: "Rent", cell: (l) => money(l.monthlyRent, currency) },
            { header: "Next payment", cell: (l) => date(l.nextPaymentDate) },
            { header: "", cell: (l) => <Link className="link" href={`/portal/agreements/${l.id}`}>Agreement</Link> },
          ]} />
        </div>
        <div className="card">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">To pay</h2>
          <DataTable<Invoice> rows={invoices ? open : undefined} empty="You're all paid up" columns={[
            { header: "Invoice", cell: (i) => <Link className="link" href={`/portal/invoices/${i.id}`}>{i.invoiceNumber}</Link> },
            { header: "Due", cell: (i) => date(i.dueDate) },
            { header: "Balance", cell: (i) => money(i.balance, currency) },
            { header: "Status", cell: (i) => <StatusBadge status={i.status} /> },
          ]} />
        </div>
      </div>
      <p className="mt-6 text-sm text-zinc-500">To pay, use the methods your landlord accepts and keep the reference. The office records your payment and the receipt appears under <Link href="/portal/payments" className="link">My payments</Link>.</p>
    </>
  );
}
