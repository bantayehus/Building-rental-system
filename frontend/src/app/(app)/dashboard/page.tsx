"use client";

import Link from "next/link";
import { useState } from "react";
import { BarChart3, Building2, CalendarDays, CalendarClock, CircleDollarSign, Gauge, Hourglass, PieChart, Receipt, Users, Wrench } from "lucide-react";
import { useAuth } from "@/components/auth";
import { Card, DataTable, Loading, PageHeader, StatCard } from "@/components/ui";
import { TrendChart, type TrendRow } from "@/components/trend-chart";
import { BuildingBars, Donut } from "@/components/dash-charts";
import { useApi } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Building, Lease } from "@/lib/types";
import { AttentionStrip } from "@/components/attention-strip";

interface Collection { counts: Record<string, number>; totalDue: number; totalPaidInMonth: number; totalBalance: number }

const STATUS_COLORS: [string, string, string][] = [
  ["PAID", "Paid", "#4f46e5"], ["PARTIAL", "Partly paid", "#a78bfa"], ["UNPAID", "Not paid", "#f0abfc"],
  ["OVERDUE", "Overdue", "#f43f5e"], ["NOT_INVOICED", "Not invoiced", "#cbd5e1"],
];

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
  const month = new Date().toISOString().slice(0, 7);
  const { data: col } = useApi<Collection>("/reports/collection", { month, buildingId });
  const { data: income } = useApi<{ buildings: { building: string; income: number; expenses: number }[] }>("/reports/income", { from: `${month}-01`, to: new Date().toISOString().slice(0, 10) });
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
      <AttentionStrip />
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
      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <Card title="Occupancy" icon={PieChart}>
          <div data-testid="occupancy-chart">
            <Donut center={`${data.occupancyRate}%`} sub="rented"
              slices={[{ name: "Rented", value: data.occupiedUnits, color: "#4f46e5" }, { name: "Not rented", value: data.vacantUnits, color: "#c7d2fe" }]} />
          </div>
        </Card>
        <Card title="This month's rent" icon={CalendarClock} actions={<Link className="link text-sm" href="/collection">Details</Link>}>
          <div data-testid="collection-chart">
            {!col ? <Loading /> : (
              <Donut center={`${Number(col.counts?.PAID ?? 0)} / ${Object.values(col.counts ?? {}).reduce((a, b) => a + Number(b), 0)}`} sub={`renters paid · ${money(col.totalPaidInMonth, c)} received`}
                slices={STATUS_COLORS.map(([k, name, color]) => ({ name, color, value: Number(col.counts?.[k] ?? 0) }))} />
            )}
          </div>
        </Card>
        <Card title="By building this month" icon={Building2}>
          {!income ? <Loading /> : <BuildingBars currency={c} rows={income.buildings.map((r) => ({ building: String(r.building), income: Number(r.income), expenses: Number(r.expenses) }))} />}
        </Card>
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-5">
        <Card title="Last 6 months" icon={BarChart3} className="lg:col-span-3">
          <p className="-mt-1 mb-4 text-sm text-zinc-500 dark:text-zinc-400">Invoiced, collected and spent per month</p>
          <TrendChart rows={data.monthlyTrend} currency={c} />
        </Card>
        <Card title="Leases ending soon" icon={CalendarDays} className="lg:col-span-2" bodyClassName="">
          <DataTable<Lease>
            rows={data.expiringLeases}
            empty="No leases end soon"
            columns={[
              { header: "Renter", cell: (l) => <Link href={`/leases/${l.id}`} className="font-medium link">{l.renterName}</Link> },
              { header: "Unit", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
              { header: "Ends", cell: (l) => date(l.endDate) },
            ]}
          />
        </Card>
      </div>
    </>
  );
}
