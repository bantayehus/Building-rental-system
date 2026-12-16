"use client";

import Link from "next/link";
import { useAuth } from "@/components/auth";
import { DataTable, Loading, PageHeader, StatCard } from "@/components/ui";
import { TrendChart, type TrendRow } from "@/components/trend-chart";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Lease } from "@/lib/types";

interface Dashboard {
  currency: string;
  buildings: number; units: number; occupiedUnits: number; vacantUnits: number; occupancyRate: number;
  renters: number; activeLeases: number;
  invoicedThisMonth: number; collectedThisMonth: number; expensesThisMonth: number; outstanding: number;
  overdueInvoices: number; openMaintenance: number;
  expiringLeases: Lease[];
  monthlyTrend: TrendRow[];
}

export default function DashboardPage() {
  const { me } = useAuth();
  const { data } = useApi<Dashboard>("/dashboard");
  if (!data) return <Loading />;
  const c = data.currency;
  return (
    <>
      <PageHeader title={`Welcome, ${me?.user.fullName.split(" ")[0] ?? ""}`} description={`${me?.organization?.name} at a glance`} />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="dashboard-stats">
        <StatCard label="Occupancy" value={`${data.occupancyRate}%`} hint={`${data.occupiedUnits} of ${data.units} units occupied · ${data.vacantUnits} vacant`} />
        <StatCard label="Collected this month" value={money(data.collectedThisMonth, c)} hint={`Invoiced ${money(data.invoicedThisMonth, c)}`} tone="green" />
        <StatCard label="Outstanding" value={money(data.outstanding, c)} hint={<Link href="/invoices?status=OVERDUE" className="text-brand">{data.overdueInvoices} overdue invoice(s)</Link>} tone={data.overdueInvoices ? "red" : undefined} />
        <StatCard label="Expenses this month" value={money(data.expensesThisMonth, c)} />
        <StatCard label="Buildings" value={data.buildings} />
        <StatCard label="Renters" value={data.renters} hint={`${data.activeLeases} active lease(s)`} />
        <StatCard label="Open maintenance" value={<Link href="/maintenance" className="text-brand">{data.openMaintenance}</Link>} />
        <StatCard label="Leases ending soon" value={data.expiringLeases.length} />
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-5">
        <div className="card p-5 lg:col-span-3">
          <h2 className="mb-4 font-semibold">Last 6 months</h2>
          <TrendChart rows={data.monthlyTrend} currency={c} />
        </div>
        <div className="card lg:col-span-2">
          <h2 className="border-b border-slate-200 px-5 py-4 font-semibold dark:border-slate-800">Leases ending soon</h2>
          <DataTable<Lease>
            rows={data.expiringLeases}
            empty="No leases end soon"
            columns={[
              { header: "Renter", cell: (l) => <Link href={`/leases/${l.id}`} className="font-medium text-brand">{l.renterName}</Link> },
              { header: "Unit", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
              { header: "Ends", cell: (l) => date(l.endDate) },
            ]}
          />
        </div>
      </div>
    </>
  );
}
