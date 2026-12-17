"use client";

import Link from "next/link";
import { useState } from "react";
import { Building2, CalendarDays, CircleDollarSign, Gauge, Hourglass, Receipt, Users, Wrench } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DataTable, Loading, PageHeader, StatCard } from "@/components/ui";
import { TrendChart, type TrendRow } from "@/components/trend-chart";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Building, Lease } from "@/lib/types";

interface Dashboard {
  currency: string;
  buildings: number; units: number; occupiedUnits: number; vacantUnits: number; occupancyRate: number;
  renters: number; activeLeases: number;
  invoicedThisMonth: number; collectedThisMonth: number; expensesThisMonth: number; outstanding: number;
  overdueInvoices: number; openMaintenance: number; eventSpaces: number; upcomingEvents: number;
  expiringLeases: Lease[];
  monthlyTrend: TrendRow[];
}

export default function DashboardPage() {
  const { me } = useAuth();
  const [buildingId, setBuildingId] = useState("");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { data } = useApi<Dashboard>("/dashboard", { buildingId });
  if (!data) return <Loading />;
  const c = data.currency;
  return (
    <>
      <PageHeader title={`Welcome, ${me?.user.fullName.split(" ")[0] ?? ""}`} description={`${me?.organization?.name} at a glance`}
        actions={(buildings?.length ?? 0) > 1 && (
          <select className="input w-auto" value={buildingId} onChange={(e) => setBuildingId(e.target.value)} aria-label="Building">
            <option value="">All buildings</option>
            {buildings!.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
          </select>
        )} />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="dashboard-stats">
        <StatCard icon={Gauge} label="Occupancy" value={`${data.occupancyRate}%`} hint={<><Link className="link" href="/units?status=OCCUPIED">{data.occupiedUnits} rented</Link> · <Link className="link" href="/units?status=VACANT">{data.vacantUnits} not rented</Link></>} />
        <StatCard icon={CircleDollarSign} label="Collected this month" value={money(data.collectedThisMonth, c)} hint={<Link className="link" href="/collection">Invoiced {money(data.invoicedThisMonth, c)}</Link>} />
        <StatCard icon={Hourglass} label="Outstanding" value={money(data.outstanding, c)} hint={<Link href="/invoices?status=OVERDUE" className="link">{data.overdueInvoices} overdue invoice(s)</Link>} tone={data.overdueInvoices ? "red" : undefined} />
        <StatCard icon={Receipt} label="Expenses this month" value={money(data.expensesThisMonth, c)} />
        <StatCard icon={Building2} label="Buildings" value={data.buildings} hint={`${data.units} units · ${data.eventSpaces} event space(s)`} />
        <StatCard icon={Users} label="Renters" value={data.renters} hint={`${data.activeLeases} active lease(s)`} />
        <StatCard icon={Wrench} label="Open maintenance" value={<Link href="/maintenance" className="link">{data.openMaintenance}</Link>} />
        <StatCard icon={CalendarDays} label="Upcoming events" value={<Link href="/bookings" className="link">{data.upcomingEvents}</Link>} hint={`${data.expiringLeases.length} lease(s) ending soon`} />
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-5">
        <div className="card p-5 lg:col-span-3">
          <h2 className="font-semibold">Last 6 months</h2>
          <p className="mb-4 text-sm text-zinc-500 dark:text-zinc-400">Invoiced, collected and spent per month</p>
          <TrendChart rows={data.monthlyTrend} currency={c} />
        </div>
        <div className="card lg:col-span-2">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">Leases ending soon</h2>
          <DataTable<Lease>
            rows={data.expiringLeases}
            empty="No leases end soon"
            columns={[
              { header: "Renter", cell: (l) => <Link href={`/leases/${l.id}`} className="font-medium link">{l.renterName}</Link> },
              { header: "Unit", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
              { header: "Ends", cell: (l) => date(l.endDate) },
            ]}
          />
        </div>
      </div>
    </>
  );
}
