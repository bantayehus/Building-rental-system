"use client";

import Link from "next/link";
import { useState } from "react";
import { Printer } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DataTable, Loading, PageHeader, StatCard, StatusBadge, Tabs } from "@/components/ui";
import { CYCLES } from "@/components/lease-form";
import { useApi } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";

type Row = Record<string, string | number | null> & { id?: string };

interface Income { from: string; to: string; buildings: Row[]; totalIncome: number; totalExpenses: number; net: number; expensesByCategory: Row[] }
interface Arrears { buckets: Record<string, number>; total: number; items: Row[] }

export default function ReportsPage() {
  const [tab, setTab] = useState("income");
  const first = today().slice(0, 8) + "01";
  const [from, setFrom] = useState(first);
  const [to, setTo] = useState(today());
  return (
    <>
      <PageHeader title="Reports" actions={<button className="btn-secondary" onClick={() => window.print()}><Printer className="h-4 w-4" /> Print</button>} />
      <div className="no-print"><Tabs active={tab} onChange={setTab} tabs={[{ key: "income", label: "Income statement" }, { key: "arrears", label: "Arrears" }, { key: "rentroll", label: "Rent roll" }]} /></div>
      <div className="mt-4">
        {tab === "income" && (
          <>
            <div className="no-print mb-4 flex flex-wrap items-center gap-3">
              <label className="flex items-center gap-2 text-sm">From <input type="date" className="input w-auto" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
              <label className="flex items-center gap-2 text-sm">To <input type="date" className="input w-auto" value={to} onChange={(e) => setTo(e.target.value)} /></label>
            </div>
            <IncomeReport from={from} to={to} />
          </>
        )}
        {tab === "arrears" && <ArrearsReport />}
        {tab === "rentroll" && <RentRoll />}
      </div>
    </>
  );
}

function IncomeReport({ from, to }: { from: string; to: string }) {
  const { currency } = useAuth();
  const { data } = useApi<Income>("/reports/income", { from, to });
  if (!data) return <Loading />;
  const cats = data.expensesByCategory.map((r) => [String(r.category), Number(r.amount)] as const);
  return (
    <div className="space-y-6" data-testid="income-report">
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Income (collected)" value={money(data.totalIncome, currency)} tone="green" />
        <StatCard label="Expenses" value={money(data.totalExpenses, currency)} />
        <StatCard label="Net" value={money(data.net, currency)} tone={Number(data.net) < 0 ? "red" : "green"} />
      </div>
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="card lg:col-span-2">
          <h2 className="border-b border-slate-200 px-5 py-4 font-semibold dark:border-slate-800">By building · {date(data.from)} – {date(data.to)}</h2>
          <DataTable<Row> rows={data.buildings} rowKey={(r) => String(r.building)} empty="No income or expenses in this period" columns={[
            { header: "Building", cell: (r) => r.building },
            { header: "Income", cell: (r) => money(r.income, currency) },
            { header: "Expenses", cell: (r) => money(r.expenses, currency) },
            { header: "Net", cell: (r) => <span className={Number(r.net) < 0 ? "text-red-600" : ""}>{money(r.net, currency)}</span> },
          ]} />
        </div>
        <div className="card">
          <h2 className="border-b border-slate-200 px-5 py-4 font-semibold dark:border-slate-800">Expenses by category</h2>
          <ul className="divide-y divide-slate-100 text-sm dark:divide-slate-800">
            {cats.length === 0 && <li className="px-5 py-4 text-slate-500">No expenses</li>}
            {cats.map(([k, v]) => <li key={k} className="flex justify-between px-5 py-3"><span>{k}</span><span>{money(v, currency)}</span></li>)}
          </ul>
        </div>
      </div>
    </div>
  );
}

function ArrearsReport() {
  const { currency } = useAuth();
  const { data } = useApi<Arrears>("/reports/arrears");
  if (!data) return <Loading />;
  const label = (k: string) => (k === "current" ? "Not yet overdue" : `${k} days`);
  return (
    <div className="space-y-6" data-testid="arrears-report">
      <div className="grid gap-4 sm:grid-cols-5">
        <StatCard label="Total outstanding" value={money(data.total, currency)} tone="red" />
        {Object.entries(data.buckets).filter(([k]) => k !== "current").map(([k, v]) => <StatCard key={k} label={label(k)} value={money(v, currency)} />)}
      </div>
      <div className="card">
        <DataTable<Row> rows={data.items} rowKey={(r) => String(r.invoiceId)} empty="Nobody owes anything 🎉" columns={[
          { header: "Invoice", cell: (r) => <Link className="text-brand" href={`/invoices/${r.invoiceId}`}>{r.invoiceNumber}</Link> },
          { header: "Renter", cell: (r) => r.renterName },
          { header: "Phone", cell: (r) => r.renterPhone },
          { header: "Unit", cell: (r) => r.unit ?? "—" },
          { header: "Due", cell: (r) => date(String(r.dueDate)) },
          { header: "Days overdue", cell: (r) => r.daysOverdue },
          { header: "Balance", cell: (r) => money(r.balance, currency) },
          { header: "Status", cell: (r) => <StatusBadge status={String(r.status)} /> },
        ]} />
      </div>
    </div>
  );
}

function RentRoll() {
  const { currency } = useAuth();
  const { data } = useApi<Row[]>("/reports/rent-roll");
  if (!data) return <Loading />;
  const total = data.reduce((s, r) => s + Number(r.monthlyRent ?? 0), 0);
  return (
    <div className="card" data-testid="rent-roll">
      <div className="flex justify-between border-b border-slate-200 px-5 py-4 dark:border-slate-800">
        <h2 className="font-semibold">Active leases ({data.length})</h2>
        <span className="text-sm">Monthly rent total: <b>{money(total, currency)}</b></span>
      </div>
      <DataTable<Row> rows={data} rowKey={(r) => String(r.leaseId)} empty="No active leases" columns={[
        { header: "Building", cell: (r) => r.building },
        { header: "Unit", cell: (r) => r.unit },
        { header: "Renter", cell: (r) => <Link className="text-brand" href={`/leases/${r.leaseId}`}>{r.renter}</Link> },
        { header: "Phone", cell: (r) => r.phone },
        { header: "Lease", cell: (r) => `${date(String(r.startDate))} – ${date(String(r.endDate))}` },
        { header: "Billing", cell: (r) => CYCLES.find((c) => c.value === String(r.billingCycleMonths))?.label },
        { header: "Rent", cell: (r) => money(r.monthlyRent, currency) },
        { header: "Balance", cell: (r) => <span className={Number(r.balance) > 0 ? "text-red-600" : ""}>{money(r.balance, currency)}</span> },
      ]} />
    </div>
  );
}
